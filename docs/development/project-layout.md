# Project layout

Where each part of the repository lives, and where a new file belongs. The operator commands have their own reference
in [ops/README.md](../../ops/README.md).

```
.
├── app/            the Android app: Kotlin sources, Compose UI, assets, jniLibs, tests, build.gradle
├── shortcuts/      the launcher shortcut resources shared by the app and the frontend launch links
├── xr-core/        the separate Android XR module
├── gradle/         the version catalog and the Gradle wrapper
├── build.gradle    root build script
├── settings.gradle modules included in the build
├── keystore/       the AOSP testkey a release build is signed with
├── dist/           local build artifacts, gitignored: release and CI APKs with their digests
├── artwork/        icons and store artwork
├── external/       git submodules the runtime and bridge builds need (MaliBridge, syncthing)
├── tools/          component build recipes, the Linux runtime payload, agent and device tooling, upstream-owned scripts
├── ops/            the operator surface: build, deploy, release, push, doctor, drift guard
├── docs/           this documentation, indexed in docs/README.md
└── .github/        workflows, the upstream base commit and the fork allowlist
```

## The fork rule

This repository is upstream DroidDeck plus the ForeverGo WoW touch stack. It may differ from the upstream commit named in
`.github/upstream-base.txt` only in:

- `app/src/main/{java,assets,res}/…wowtouch/…` — the feature itself;
- the four hooks it mounts into a session (allowlisted one by one in `.github/wowtouch-allowlist.txt`);
- `ops/*`, this fork's operator commands, and the documents that describe them.

Everything else is upstream's, so an edit there becomes a merge conflict. `ops/check-drift.sh` fails when the diff leaves
the list; run it before pushing, or let `ops/push.sh` run it.

## Where a new file goes

| The file is | It goes in |
| :--- | :--- |
| An operator command (`build`, `deploy`, `release`, `push`, a check an operator runs) | `ops/`, with a row in `ops/README.md` |
| A component build recipe, a runtime or payload script, device and agent tooling | `tools/` |
| A script upstream already ships | `tools/`, untouched; wrap it from `ops/` if a documented entry point is needed |
| A user-facing document | `docs/` |
| Engineering detail, research, a runbook | `docs/development/` |
| A device test procedure | `docs/testing/` |
| Release notes | `docs/releases/<version>.md` |
| A third-party licence or notice | `docs/third-party/<component>/` |

Every new document also gets a line in `docs/README.md`, and a new path outside the WoW touch package needs its own entry
in `.github/wowtouch-allowlist.txt` with the reason it cannot live inside the package.
