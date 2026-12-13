# Diagnosing a fault on the phone

A container is state, not a build product. Its files survive reinstalls, are written by several
components at different times, and are only partly refreshed by the APK. That makes a used device
the worst possible place to judge whether the code is right — and the easiest place to destroy the
evidence. These rules exist because a sign-in report was chased for a day across the device instead
of being settled with one clean install.

## Rules

1. **Diagnose read-only.** Reading the container, the prefix, the logs and `logcat` is free. Writing
   to `/data/data/<pkg>` or the Wine prefix is not diagnosis: it changes the subject. Anything that
   writes is proposed first, is reversible in one command, and the user runs it. A probe that has to
   write into the container is replaced by a probe that reads, or by `chroot` into a copy.
2. **State the preconditions before the conclusion.** A sample is valid only if the run asserts, in
   its own output, that the world is as assumed: the process is alive, the path exists, the
   interpreter resolves, the shell has the builtins the script uses. Without that, an empty result
   says nothing. Four invalid samples cost more than the bug did:
   - the container's scripts start with `#!/usr/bin/python3`, so running them from the device's own
     root namespace fails with `ENOENT` even though the file is there;
   - the container rootfs has no `timeout`, `sleep` or `cat`, so a probe dies before the step it was
     written to observe;
   - `chroot` into the container needs `LD_LIBRARY_PATH=/lib:/usr/lib`, otherwise nothing starts;
   - after `chroot` the container's own absolute paths apply (`/root/...`), not the device's
     (`/data/data/<pkg>/files/linuxfs/root/...`).
3. **Judge product behaviour on a clean install only.** Uninstall the app (or `pm clear`) before an
   A/B run. Files written by earlier builds stay in `files/linuxfs/usr/local/bin` and in each Wine
   prefix, and a container that mixes two APKs answers for neither.
4. **One variable per round, moved through the UI.** Proton choice, component, game settings: change
   them where a user changes them. Editing `config.vdf`, `user.reg` or a symlink by hand produces a
   result that no user can reproduce and that the next session may silently revert.
5. **Never patch upstream code on a hypothesis.** A patch needs a cause proven by evidence, the
   smallest form that merges, an allowlist entry and the reason. See `upstream-sync.md`.
6. **Cite the output.** Every claim in a report quotes the line it came from. A claim without a line
   is an inference and is written as one.
7. **Leave nothing behind.** Temporary scripts, backups and half-applied edits are removed when the
   investigation ends. A backup that is not needed is itself state to explain later.

## The case that produced these rules

Symptom: in Battle.net, "sign in with browser" did nothing. `winebrowser.exe` and `iexplore.exe`
started and exited, `stores/req` stayed empty, and Android was never handed a URL.

What the evidence said, once it was read correctly:

| Observation | Reading |
| :--- | :--- |
| `usr/local/bin/droiddeck-open-url` run under `chroot` wrote `stores/req/url-*.json`, the app answered `{"ok":true}`, the phone opened the page | the hand-off works end to end when the container is coherent |
| the APK's `droiddeck-open-url`, `droiddeck-battlenet`, `droiddeck-store-launch`, `droiddeck-proton-run` were byte-identical to upstream's own release | the fork's code was not the difference |
| the same content after uninstall and reinstall opened the browser | the difference was the container's accumulated files, not the code |

The investigation went wrong in the opposite order: the device was patched first (container scripts
deleted, a `WineBrowser` registry value added and later removed, `winebrowser.exe` repointed at
another component's copy, diagnostic scripts dropped in `/sdcard/Download`), and only afterwards was
clean state tried. Every conclusion drawn in between was made on a device that no longer answered for
either build. Rule 1 and rule 3 alone would have ended it in one round.
