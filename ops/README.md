# ops

The operator commands for this fork. Every script sources `env.sh`, which resolves the repository root, the Android SDK,
adb and build-tools, so none of them needs a hand-set environment beyond `ANDROID_HOME`.

Run `ops/doctor.sh` first on a new machine or after a toolchain change.

## Commands

| Command | What it does |
| :--- | :--- |
| `ops/build.sh` | Full runtime and Gradle build. Minutes; needs Docker, Java 17, the Android SDK and NDK. Reuses the components a CI run prepared when their inputs match. |
| `ops/deploy.sh [APK]` | Install an APK on the device `ADB_SERIAL` names (else the one resolver in `tools/adb_device.py` picks). Default APK: `app/build/outputs/apk/release/app-release.apk`. |
| `ops/deploy-quick.sh` | Build without lint, sign with the signing env, install. About 30 s for the install-and-look loop. Needs `.signing.env` or `DROIDDECK_SIGNING_ENV`. |
| `ops/release.sh [--skip-build]` | Build (unless skipped), copy the APK to `dist/DroidDeck-v<version>-wowtouch-<sha7>.apk`, write its `.sha256`, and copy both to the phone's `Download` folder. |
| `ops/push.sh` | Refuse a dirty tree, run the drift guard, push `HEAD` to the fork, wait for the `Compile APK` job, download its APK into `dist/` as `…-ci.apk`, and copy it to the phone's `Download` folder. |
| `ops/push-gitea.sh` | Same as `ops/push.sh`, but pushes `HEAD` to the local Gitea remote first and waits for Gitea's webhook forwarder to update the GitHub fork before waiting for `Compile APK` and fetching the APK. |
| `ops/doctor.sh` | Report java, adb, build-tools, NDK, Docker, `gh`, the command-line tools, the submodule, the drift guard and, when remote `gitea` exists, the Gitea and forwarder services. Exits 1 on any `FAIL`. |
| `ops/check-drift.sh` | Fail when the tree differs from the upstream base outside `.github/wowtouch-allowlist.txt`. Runs in the `Upstream drift` workflow; `ops/push.sh` runs it too. |

Every step that talks to GitHub — the `git push`, the run lookup, the `Compile APK` check and the artifact download —
retries with a growing delay (5 s, 10 s, 20 s, …) through `ops_retry` in `env.sh`: a dropped TLS connection or a 502 from
`api.github.com` on a national network is common rather than exceptional. Repeating `git push` is safe, because a dropped
upload leaves the branch where it was, and `--wait-timeout` still bounds how long the run itself is waited for.

## Environment

| Variable | Used by | Effect |
| :--- | :--- | :--- |
| `ANDROID_HOME`, `ANDROID_SDK_ROOT` | all | The SDK. When neither is set, `sdk.dir` from `local.properties` is used, then `~/Library/Android/sdk`. |
| `ADB` | `ops/deploy.sh`, `ops/doctor.sh` | adb binary. Default `<sdk>/platform-tools/adb`. |
| `ADB_SERIAL`, `ANDROID_SERIAL` | `ops/deploy.sh` | Pick the device; the resolver fails rather than guess between several. |
| `JAVA_HOME` | all | Never set here: the JDK 17 is the caller's choice. `ops/doctor.sh` reports what `java` resolves to. |
| `DROIDDECK_APK` | `ops/release.sh` | Package an APK other than the default release build. |
| `DROIDDECK_PACKAGE` | `ops/deploy.sh` | Package name to read back after installing. Default `com.droiddeck.launcher`. |
| `DROIDDECK_PUSH_REMOTE` | `ops/push.sh` | Remote to push. Default `mine`. |
| `DROIDDECK_PUSH_BRANCH` | `ops/push.sh`, `ops/push-gitea.sh` | Branch on that remote. Default `main`. |
| `DROIDDECK_GITEA_REMOTE` | `ops/push-gitea.sh` | Remote of the local Gitea repository to push to. Default `gitea`. |
| `DROIDDECK_GITHUB_REMOTE` | `ops/push-gitea.sh` | GitHub fork the forwarder updates and the Build APK run is looked up on. Default `mine`. |
| `DROIDDECK_GITEA_FORWARD_URL` | `ops/push-gitea.sh` | Base URL of the forwarder whose `POST /sync` re-queues a push that the webhook missed or that failed. Default `http://127.0.0.1:3100`. |
| `DROIDDECK_FORWARD_TIMEOUT` | `ops/push-gitea.sh` | Seconds to wait for the forwarder to update the GitHub fork. Default 300. |
| `DROIDDECK_RETRY_ATTEMPTS`, `DROIDDECK_RETRY_DELAY` | `ops/push.sh`, `ops/push-gitea.sh` via `env.sh` | Override the per-step retry count and first delay of `ops_retry`. |
| `DROIDDECK_GITHUB_MIRROR` | `ops/push.sh`, `ops/push-gitea.sh` | Prefix of the mirror URL the CI APK is downloaded through. Default `https://gh-proxy.com/`; set it empty to download through `gh` only. |
| `DROIDDECK_PUBLISH_WAIT` | `ops/push.sh`, `ops/push-gitea.sh` | Seconds to wait for the Publish workflow to put this commit's APK on the `wowtouch-apk` release before falling back to the run artifact. Default 90. |
| `DROIDDECK_SHARE_DIR` | `ops/release.sh`, `ops/push.sh`, `ops/push-gitea.sh` | Where the finished APK and its `.sha256` are copied at the end. Default `/storage/emulated/0/Download`. A host without that directory gets a `warn:` line and keeps the copy in `dist/`. |
| `DROIDDECK_SIGNING_ENV` | `ops/deploy-quick.sh` | Path to the file that exports the keystore variables. Default `.signing.env`. |
| `GH_TOKEN` | `ops/push.sh`, `ops/push-gitea.sh` | `gh`'s own authentication for the run lookup and the artifact download. Not read by these scripts, never printed. A retried step reuses it as it is. |

`ops/push.sh` takes `--skip-checks` (skip the drift guard), `--no-download` (stop after the `Compile APK` job passes) and
`--wait-timeout SECONDS` (default 2400). `ops/push-gitea.sh` takes the same three flags.

## Local Gitea

Gitea 28.4.0 runs on `http://127.0.0.1:3000` as `gitea.service`, with its config at
`/var/lib/gitea/custom/conf/app.ini`. The private repository `wowtouch/droiddeck-wowtouch` is git remote `gitea`.

A repository webhook calls `gitea-forward.service` on `http://127.0.0.1:3100`
(`ops/gitea-forward.py`, installed at `/usr/local/lib/gitea-forward.py`, env `/etc/gitea-forward.env`) for pushes to
`main`. It pushes only `refs/heads/main` to GitHub. Gitea's built-in push mirror is deliberately not used: it runs
`git push --mirror`, which deletes every ref on GitHub that Gitea does not have. `POST /sync` re-queues a push and
`GET /status` reports the forwarder's state. `ops/push-gitea.sh` polls `/status` every 10 s and falls back to `git ls-remote`
plus `/sync` every 30 s in case the webhook was missed or the forwarder restarted.

This checkout is a shallow clone, so the Gitea repository's bare config sets `receive.shallowUpdate = true`; GitHub
already has the full history, so the forwarder's push of `refs/heads/main` still succeeds.

## Why the build scripts stay in tools/

`tools/build_local.sh`, `tools/deploy_local.sh`, `tools/quick_deploy.sh` and `tools/pre_pr.sh` come from upstream
DroidDeck, and the fork rule allows it to differ from upstream only inside the WoW touch package and the paths
`.github/wowtouch-allowlist.txt` names. Moving them would turn every upstream merge into a conflict over files upstream
owns, so `ops/build.sh` and `ops/deploy-quick.sh` only `exec` them, `ops/deploy.sh` reimplements the twelve lines of
`tools/deploy_local.sh` it needs, and `ops/*` is the single documented surface.

## CI

`Compile APK` (`.github/workflows/build.yml`, job `build`) builds `assembleRelease` with the AOSP testkey and uploads the
artifact `droiddeck-apk`. `.github/workflows/wowtouch-apk.yml` republishes that artifact to the release tag `wowtouch-apk`.

The `sign` and `packs` jobs fail in this fork: they need `RELEASE_KEYSTORE_B64` and a GitHub App token that the fork does
not carry. So a Build APK run's overall conclusion is `failure` even when it compiled, and `ops/push.sh` waits for the
`Compile APK` job's own conclusion instead of the run's. The downloaded APK is testkey-signed, so it installs over an
existing release install with `adb install -r`.

`PR Release Sweep` is an inherited scheduled workflow (every 6 h) that needs the DroidDeck-CI GitHub App; the fork has
neither the repository variable nor the secret, so the workflow is disabled in the fork's Actions settings rather than
failing every six hours. `DXVK and VKD3D-Proton releases` runs daily and succeeds.

The artifact ZIP itself is only served from `api.github.com`, which is slow or unreachable from some networks.
`.github/workflows/wowtouch-apk.yml` copies the same APK to the `wowtouch-apk` release, so `ops/push.sh` downloads
`<mirror>https://github.com/<slug>/releases/download/wowtouch-apk/<asset>` with `curl` and accepts it only when
`META-INF/version-control-info.textproto` inside the APK names this commit — the release keeps only the newest APK, so a
stale one cannot pass for the run's build. When the asset is missing, stale or the mirror is down, it falls back to
`gh run download <run> -n droiddeck-apk`.
