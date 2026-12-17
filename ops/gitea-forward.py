#!/usr/bin/env python3
"""Forward pushes of one Gitea branch to GitHub, pushing only that branch.

Gitea's built-in push mirror runs `git push --mirror`, which deletes every ref on the
remote that Gitea does not have. This fork keeps hundreds of upstream branches and
tags on GitHub, so the forwarder pushes only refs/heads/<branch>.
"""
import json
import os
import re
import subprocess
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import quote

REPO_PATH = os.environ["GITEA_FORWARD_REPO_PATH"]
GITHUB_USER = os.environ["GITEA_FORWARD_GITHUB_USER"]
GITHUB_REPO = os.environ["GITEA_FORWARD_GITHUB_REPO"]
GITHUB_TOKEN = os.environ["GITEA_FORWARD_GITHUB_TOKEN"]
BRANCH = os.environ.get("GITEA_FORWARD_BRANCH", "main")
LISTEN = os.environ.get("GITEA_FORWARD_LISTEN", "127.0.0.1:3100")
HOST, _, PORT = LISTEN.rpartition(":")
PORT = int(PORT)

PUSH_URL = (
    f"https://{quote(GITHUB_USER, safe='')}:{quote(GITHUB_TOKEN, safe='')}"
    f"@github.com/{GITHUB_REPO}.git"
)
SECRETS = [GITHUB_TOKEN, quote(GITHUB_TOKEN, safe=""), PUSH_URL]
SHA_RE = re.compile(r"^[0-9a-f]{40}$")
GIT = ["git", "-c", f"safe.directory={REPO_PATH}", "--git-dir", REPO_PATH]


def redact(text):
    for secret in SECRETS:
        if secret:
            text = text.replace(secret, "***")
    return text


def current_ref():
    try:
        proc = subprocess.run(
            GIT + ["rev-parse", "--verify", f"refs/heads/{BRANCH}"],
            capture_output=True, text=True, timeout=30,
        )
    except subprocess.TimeoutExpired:
        return None
    out = proc.stdout.strip()
    if proc.returncode != 0 or not SHA_RE.match(out):
        return None
    return out


def push(sha):
    try:
        proc = subprocess.run(
            GIT + ["push", PUSH_URL, f"{sha}:refs/heads/{BRANCH}"],
            env={**os.environ, "GIT_TERMINAL_PROMPT": "0"},
            capture_output=True, text=True, timeout=300,
        )
    except subprocess.TimeoutExpired:
        return "git push timed out after 300s"
    if proc.returncode == 0:
        return None
    detail = redact((proc.stderr or proc.stdout or "").strip())
    return f"git push exited {proc.returncode}: {detail}"


class State:
    def __init__(self):
        self.cond = threading.Condition()
        self.desired = None
        self.last_pushed = None
        self.last_error = ""

    def queue(self, sha):
        with self.cond:
            self.desired = sha
            self.cond.notify_all()


def worker(state):
    backoff = 5
    while True:
        with state.cond:
            while state.desired is None or state.desired == state.last_pushed:
                state.cond.wait()
            sha = state.desired
        err = push(sha)
        with state.cond:
            if err is None:
                state.last_pushed = sha
                state.last_error = ""
                backoff = 5
                print(f"pushed {sha} to {GITHUB_REPO} {BRANCH}", flush=True)
                state.cond.notify_all()
                continue
            state.last_error = err
            print(f"push {sha} failed: {err}", flush=True)
            if state.desired != sha:
                backoff = 5
                continue
        time.sleep(backoff)
        backoff = min(backoff * 2, 60)


class Handler(BaseHTTPRequestHandler):
    state = None

    def log_message(self, fmt, *args):
        pass

    def _send(self, code, payload):
        body = json.dumps(payload).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.path != "/status":
            self._send(404, {"error": "not found"})
            return
        with self.state.cond:
            self._send(200, {
                "desired": self.state.desired,
                "last_pushed": self.state.last_pushed,
                "last_error": self.state.last_error,
                "branch": BRANCH,
            })

    def do_POST(self):
        length = int(self.headers.get("Content-Length") or 0)
        if length > 1024 * 1024:
            self._send(400, {"error": "body too large"})
            return
        raw = self.rfile.read(length) if length else b""
        if self.path == "/hook":
            try:
                data = json.loads(raw or b"{}")
            except ValueError:
                self._send(400, {"error": "invalid json"})
                return
            ref = data.get("ref")
            if ref != f"refs/heads/{BRANCH}":
                self._send(200, {"skipped": ref})
                return
            sha = data.get("after", "")
        elif self.path == "/sync":
            sha = current_ref()
            if sha is None:
                self._send(503, {"error": f"cannot read Gitea refs/heads/{BRANCH}"})
                return
        else:
            self._send(404, {"error": "not found"})
            return
        if not isinstance(sha, str) or not SHA_RE.match(sha):
            self._send(400, {"error": "bad sha"})
            return
        self.state.queue(sha)
        self._send(202, {"queued": sha})


def main():
    state = State()
    threading.Thread(target=worker, args=(state,), daemon=True).start()
    Handler.state = state
    server = ThreadingHTTPServer((HOST, PORT), Handler)
    print(f"gitea-forward listening on {HOST}:{PORT} for {GITHUB_REPO} {BRANCH}", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
