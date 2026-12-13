# The WoW touch stack

This fork is upstream DroidDeck plus one feature: the ForeverGo WoW touch stack. `upstream-sync.md` covers keeping
DroidDeck mergeable; this page covers the feature itself — where its parts live, where they come from, which upstream
each part follows, and how the Chinese localization is kept through an upstream merge.

## The parts

| Path | What it is |
| :--- | :--- |
| `app/src/main/java/com/droiddeck/wowtouch/` | the app side: gesture reducer, cursor/keys/voice views, the layout store, the settings model, the settings page |
| `app/src/main/assets/wowtouch/addons/` | the three game addons, copied into each WoW client's `Interface/AddOns` at launch |
| `app/src/test/java/com/droiddeck/wowtouch/` | unit tests for the app side (pure Kotlin, no Android) |
| `tools/quick_deploy.sh` | build, sign and install without lint, for looking at a change on the phone |

The addons are three folders:

- `ForeverGo` — the core: the settings table, the addon↔app settings channel, the beacon, haptics, the options page.
- `ForeverGo_Touch` — the touch interface, loaded by the core in touch mode: the spellwheel, quick buttons, HUD, the
  settings hub (`Hub.lua` and the `Hub*.lua` pages), Edit Mode, the spellbook, item menus.
- `ForeverGo_Controller` — controller mode: no touch interface, only a mover for the app's voice button.

`TouchSpec.ADDON_FOLDERS` is the list the app copies, and `WowTouchFiles.sync` is the copier. Each launch it also writes
`ForeverGo/Settings.lua` from the app's prefs (`TouchSettingsLua.render`, generated — never edit it), which is how the
app and the addon share values: the addon reads it, the app reads the addon's SavedVariables back.

## Two upstreams, two merge procedures

| Upstream | What it supplies | How it is merged |
| :--- | :--- | :--- |
| `Droid-Deck/DroidDeck` | everything outside the package and the hooks | `git merge upstream/main`, then `tools/check_upstream_drift.sh` — see `upstream-sync.md` |
| `racha/ForeverGo` | the three addon folders, and the app-side touch layer the package was ported from | copy the changed addon files, then re-apply the localization (below) |

The addon folders are a vendored copy: this fork owns them, edits them (the Chinese localization lives there), and
does not track ForeverGo with a git remote. Record the ForeverGo commit the addons were last taken from in the table
below when they are updated.

| Addons last merged from | Date |
| :--- | :--- |
| `racha/ForeverGo` `1df6973` ("Build: fetch our Turnip drivers from the components-v2 release") | 2026-12-13 |

### Updating the addons from ForeverGo

`git submodule update` does not apply; the folders are plain files. On this phone's network a plain `git fetch` of
github.com stalls, so fetch through the proxy:

```sh
git clone --depth 1 https://gh-proxy.com/https://github.com/racha/ForeverGo /tmp/forevergo
git -C /tmp/forevergo fetch --depth 1 origin main      # or the release tag being followed

# What changed in the addons since the last merge:
diff -r /tmp/forevergo/app/src/main/assets/wow/addons \
        app/src/main/assets/wowtouch/addons
```

Copy the files that differ, then:

1. Re-apply the Chinese localization (`docs/development/wowtouch.md#chinese-localization` below).
2. Syntax-check every addon file: `for f in $(find app/src/main/assets/wowtouch/addons -name '*.lua'); do luac5.1 -p "$f" || echo "FAIL $f"; done` (`apt-get install lua5.1`; the client itself is Lua 5.1).
3. Update the commit in the table above.
4. If ForeverGo also changed `app/gamenative/wow/touch/*.kt`, check whether the port in `com/droiddeck/wowtouch`
   needs the same change; the package is a port, not a copy, so read the change rather than translating it.

A new setting is a three-place change, as `lockButtons` was when it arrived:

| Place | Change |
| :--- | :--- |
| `ForeverGo/Core.lua` | the key and its default in `ns.DEFAULTS`, plus its row in `ForeverGo/Options.lua` |
| `TouchSettings.kt` | a `TouchOption` entry with the same key, side and default (`TouchSettingsLua` renders every entry) |
| `WowTouchSettingsPage.kt` | an `OptionRow` with a string from `values/strings.xml` and `values-zh-rCN/strings.xml` |

The in-game hub renders the option from `ns.OPTION_ROWS` on its own; nothing else in the app lists options by hand.

## Chinese localization

The addon UI is Chinese in place: the English literals in the addon sources were replaced with Simplified Chinese, and
the files carry no translation table to keep in sync. This was chosen over a runtime dictionary because it needs no
client API that could silently stop matching — the strings are what the client draws.

**What is translated:** everything a player reads — the hub pages and their descriptions, the options rows, Edit Mode's
prompts and buttons, the item menu, the quest-step captions, the Go actions catalogue, the HUD element names, the
confirmations and chat messages.

**What is never translated:**

- identifiers: option keys (`"lockButtons"`), element ids (`"blz:player"`), macro names (`FG:<short>`), atlas/texture
  paths, frame names, slash commands, Lua format specifiers;
- Blizzard globals used as fallbacks (`RELOADUI or "…"`, `SAVE`, `CANCEL`): the client supplies its own language, only
  the fallback after `or` is ours;
- `Spellbook.lua`'s `STRINGS` table: it is already localized by the addon from `GetLocale()`, with `zhCN` and `zhTW`
  entries of its own. Do not fold those into the in-place strings.

**Re-applying after an upstream merge:** a file that ForeverGo changed comes back in English. Diff the merge against
the commit in the table above, and restore the Chinese for the lines that came back, using the upstream English as the
lookup key; `git diff` before the merge holds the translations that were there. New lines that ForeverGo added are
translated to match their neighbours, and the syntax check above is the gate.

The wording follows the game's own Simplified Chinese client (法术书, 天赋, 背包, 队伍框架, 编辑模式, 增益/减益), so an
addon label matches the window it opens.

## Testing a change

- Addon-only change: `tools/quick_deploy.sh` builds and installs in about 30 s; the addons are copied at launch, so a
  reinstall is not needed once the app is on the phone — restart the game (or `/reload`) after the next launch sync.
- App-side change in the package: `./gradlew -PskipRust=true :app:testDebugUnitTest --tests 'com.droiddeck.wowtouch.*'`.
- Lua syntax: the `luac5.1 -p` loop above. There is no Lua test runner in the repository.
- Never edit the phone's `Interface/AddOns` or the container to test a theory; see `device-diagnostics.md`.
