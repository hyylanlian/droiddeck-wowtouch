# Syncing upstream DroidDeck

This fork adds the ForeverGo WoW touch stack to DroidDeck; it does not develop DroidDeck. Upstream moves quickly, so
the fork stays mergeable by keeping its own edits inside `app/src/main/java/com/droiddeck/wowtouch` and a handful of
hooks, and by pulling upstream often.

## The rules

Two rules hold this fork together. Everything below is detail behind them.

1. **Do not develop DroidDeck here.** Change a DroidDeck file only when the feature cannot be built without it, and then
   in the smallest way that a different upstream commit will still merge. Everything else lives in the `wowtouch`
   package. Upstream ships several times a week; a fork that edits their code stops being mergeable within days.
2. **Do not develop on the phone.** Read the device, never write to it: not the container's `usr/local/bin`, not a Wine
   prefix, not a script that "just tests a theory". A patched install answers for no build and every later observation
   becomes unreadable. Judge behaviour on a clean install. Details in `device-diagnostics.md`.

The rest of this document is the first rule; `device-diagnostics.md` is the second.

The hooks that are allowed today, and the reason each cannot live in the package:

| Path | Why |
| :--- | :--- |
| `launcher/SessionActivity.kt` | attaches the overlay to a session's view tree, tells it when the game is in front, detaches it on destroy |
| `launcher/ui/SessionDrawerPage.kt` | offers the "WoW touch" drawer page only for a WoW session |
| `launcher/ui/SessionOverlay.kt` | the drawer entry that opens that page |
| `res/values*/strings.xml` | the page's labels; additive blocks only, no existing key changes |

The full list is `.github/wowtouch-allowlist.txt`, the commit the fork was cut from is `.github/upstream-base.txt`, and
`tools/check_upstream_drift.sh` fails when the diff leaves the list. The `Upstream drift` workflow runs that script on
every push and pull request, so an accidental edit to upstream code is caught before it becomes a conflict.

The feature has a second upstream: the three game addons under `app/src/main/assets/wowtouch/addons` are a vendored
copy of `racha/ForeverGo`, and they follow it by copying files, not by merging this repository. `wowtouch.md` covers
that copy, the `lockButtons`-style three-place change a new setting needs, and the Chinese localization that has to be
re-applied to every addon file an update brings back in English.

## Pulling upstream

```sh
git remote add upstream https://github.com/Droid-Deck/DroidDeck   # once
git fetch upstream
git merge upstream/main            # resolve conflicts in the hook files first: they are the only ones that can clash
tools/check_upstream_drift.sh      # confirm the merge did not drag unrelated files in
```

After a merge, update `.github/upstream-base.txt` to the upstream commit that was merged, then re-run the guard. Moving
the base forward is what keeps the report short: it only lists what this fork still adds on top of upstream.

## Fixing a bug in DroidDeck itself

Prefer reporting it upstream and waiting for their fix. If this project needs it sooner, keep the patch minimal, add the
path to the allowlist with the reason, and drop the patch once upstream ships its own fix — the guard then flags the
path again and the patch is removed instead of carried forever.

## The guard only sees the repository

`tools/check_upstream_drift.sh` compares the tree against `.github/upstream-base.txt`, so it catches an edited DroidDeck
file and nothing else. The same scripts also live on the phone, inside the running container and inside each Wine
prefix, and an edit there is invisible to the guard and to review. Patching them to test a theory is how a coherent
install turns into one that answers for no build at all. `device-diagnostics.md` covers that side: read the device,
never write to it, and judge the product on a clean install.

## What a day of that cost

A sign-in report ("Battle.net's browser sign-in does nothing") was pursued by editing the container: scripts deleted
and rewritten, a `WineBrowser` value added to a prefix that upstream never writes one for, `winebrowser.exe` repointed
at another component's copy. Each edit produced a new sample on a device that no longer matched any build, so each
sample had to be re-explained, and the conclusion that finally held — a clean uninstall and reinstall works — arrived
last. The code was never the difference: the fork's hand-off scripts were byte-identical to upstream's release
throughout. The rule that would have prevented it is the first one in `device-diagnostics.md`: diagnose read-only, and
judge on a clean install.
