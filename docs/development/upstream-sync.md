# Syncing upstream DroidDeck

This fork adds the ForeverGo WoW touch stack to DroidDeck; it does not develop DroidDeck. Upstream moves quickly, so
the fork stays mergeable by keeping its own edits inside `app/src/main/java/com/droiddeck/wowtouch` and a handful of
hooks, and by pulling upstream often.

## The rule

Change a DroidDeck file only when the feature cannot be built without it, and then in the smallest way that a
different upstream commit will still merge. Everything else lives in the `wowtouch` package.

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
