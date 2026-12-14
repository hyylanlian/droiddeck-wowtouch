# DroidDeck documentation

The index of every document in `docs/`. Product documentation for users lives at the top level, engineering detail
under `development/`, device procedures under `testing/`, release notes under `releases/`, and third-party licences
and attribution under `third-party/` and `openmali/`. Older records are marked `（历史记录）`: they describe a past run
and are kept for the evidence, not as instructions.

## 开始使用

- [Experimental Adreno 850 detection and driver imports](adreno-850-experimental.md) — what works on an Adreno 850 today
- [Agent control](agent-control.md) — driving a device with `tools/droiddeckctl`, command by command
- [Android apps in Steam](android-apps-in-steam.md) — adding an Android app to Steam and launching it from there
- [Steam client on ARMv8.0 CPUs](arm-v8.0-steam-client.md) — the arm64 client that stopped starting on ARMv8.0 and the workaround
- [Cardboard VR (experimental)](cardboard-vr.md) — the phone-in-a-viewer mode and what it needs
- [Compose previews](compose-previews.md) — rendering production composables without a device
- [Uninstall desktop mode](desktop-uninstall.md) — removing the desktop install
- [Shared Android devices](device-reservations.md) — reserving a device and respecting another agent's lease
- [Discord UI and session reports, 2026-10-11](discord-ui-session-reports.md) — collected user reports from that day （历史记录）
- [Launching DroidDeck games from a frontend](frontend-integration.md) — ES-DE, Daijisho, Cocoon, Beacon and iiSU launch links
- [Steam black screen with FSR 1](fsr-steam-black-screen.md) — the branch that fixed it and what it changed
- [Lab builds](lab-builds.md) — building the app on the phone with the on-device agent
- [Android's child-process limit without developer options](phantom-processes.md) — research on removing the "Restrict child processes" requirement
- [DroidDeck - Progress Log](progress-log.md) — the running engineering log （历史记录）
- [Quest presentation candidate Test 2 — 2026-10-13](quest-presentation-test.md) — one measured presentation candidate
- [Experimental Quest 2/3/3S support](quest.md) — the 2D panel, the immersive path and its limits
- [Where settings live](settings-map.md) — the generated settings index
- [Smart-glasses support](smart-glasses-support.md) — the supported glasses and what each integration covers

## 开发

- [Added games](development/added-games.md) — Windows games added to the Library as non-Steam shortcuts
- [Amazon Games module: clean-room rewrite](development/amazon-cleanroom.md) — the Rust and Kotlin Amazon integration
- [American Nightmare on Pixel: rendering workaround and remaining limits](development/american-nightmare-pixel-debug.md) — one game's rendering workaround, 2026-10-11/12
- [Android XR: build and validation](development/android-xr-runbook.md) — commands and what a hardware result must record
- [Experimental Android XR support](development/android-xr.md) — the XR entry beside the Quest runtime
- [Easy Anti-Cheat and BattlEye](development/anti-cheat.md) — how Proton's anti-cheat runtimes load
- [Native arm64 Steam client: channel and runtime](development/arm64-steam-client.md) — the default client and its SteamRT
- [Astra 2 and VITURE stereo](development/astra-viture-stereo.md) — measured on the REDMAGIC Astra 2, 2026-10-14
- [Boot movies](development/boot-movies.md) — the boot-movie settings and their tabs
- [Bottom screen: companion API for PC games](development/bottom-screen-companion-api.md) — a companion surface for PC games
- [Bottom screen: guides tab](development/bottom-screen-guides.md) — a guides tab for the second screen
- [Bottom screen: region mirror](development/bottom-screen-region-mirror.md) — mirroring a screen region
- [Bottom screen: research and proposals](development/bottom-screen.md) — what other dual-screen handhelds do
- [Cardboard VR and SteamVR on Turnip: what we learned](development/cardboard-vr-learnings.md) — findings from the AYN Thor work, 2026-10-13
- [Comet integration research and implementation plan](development/comet-integration-plan.md) — the Comet plan against 0.4.0 （历史记录）
- [DD-FG flow resources](development/dd-fg.md) — the frame-generation luminance pyramid
- [Diagnosing a fault on the phone](development/device-diagnostics.md) — read the device, never write to it
- [Discord build channels](development/discord-build-channels.md) — the update channels and their names
- [Discord Rich Presence](development/discord-presence.md) — showing the running game on Discord
- [EA store](development/ea-store.md) — EA games without the EA app
- [EA app and Ubisoft Connect as stores: research and plan](development/ea-ubisoft-stores.md) — research only, nothing implemented
- [Epic Games Store module: clean-room rewrite](development/epic-cleanroom.md) — the Rust and Kotlin Epic integration
- [Flatpak and the Store](development/flatpak.md) — the beta "Linux apps" toggle
- [Focus transitions](development/focus-glide.md) — the shared focus glide
- [Experimental spatial upscaling after frame generation](development/framegen-post-upscale.md) — upscaling the generated frame
- [Steam game environment](development/game-environment.md) — per-game environment variables in the Steam UI
- [Game Jolt store](development/gamejolt-store.md) — browsing, installing and updating Game Jolt games
- [Tracked DroidDeck menus](development/glasses-menu-tracking.md) — DroidDeck's menus inside the tracked virtual screen
- [GOG maintenance](development/gog-maintenance.md) — the checks behind a GOG update prompt
- [Compositor work whose completion is unknown](development/gpu-pending-completion.md) — why a timed-out fence wait does not cancel work
- [Hybrid hand inference benchmark](development/hand-hybrid-benchmark-2026-10-17.md) — sparse-correspondence measurements
- [Full versus Lite hand models and image preprocessing](development/hand-model-comparison-2026-10-16.md) — the model comparison and its result
- [Humble Bundle store](development/humble-store.md) — signing in, listing and installing Humble games
- [itch.io browsing](development/itch-browse.md) — the itch front page and its shelves
- [itch.io patch updates with butler](development/itch-butler.md) — applying an update as a patch
- [itch.io collections](development/itch-collections.md) — the collections of the signed-in account
- [itch.io install and version picker](development/itch-install.md) — choosing an upload before installing
- [itch.io updates](development/itch-updates.md) — checking an install against listed uploads
- [Automatic memory management](development/low-memory.md) — why there are no memory settings
- [LSFG motion estimation on the NPU](development/lsfg-hexagon-dsp.md) — motion estimation on the Hexagon DSP
- [Luma Ultra hand tracking investigation](development/luma-hand-tracking-investigation.md) — experimental, gameplay not passed
- [Luma Ultra implementation evidence](development/luma-spatial-evidence.md) — the prototype's evidence, 2026-10-15
- [Luma Ultra spatial tracking](development/luma-spatial-tracking.md) — the feature and its setup
- [DroidDeck on Mali (Pixel 9 Pro) through Venus](development/mali-venus.md) — Venus notes and prototype measurements （历史记录）
- [Keep-top guard A/B on dual screens](development/memory-guard-ab.md) — the guard that was removed
- [Pen input](development/pen.md) — a pen driving the session pointer
- [Android's child-process limit and the guest session](development/phantom-processes.md) — how phantom processes are counted
- [Opt-in producer acquire fences for Steam](development/producer-acquire-fences.md) — the fence change and its benchmark
- [proot, glibc and where the time goes](development/proot-performance.md) — the performance question and its answers
- [proroot: what it does and what DroidDeck can take from it](development/proroot-analysis.md) — static analysis of proroot v1.2.8
- [RayNeo Air / GT XR integration](development/rayneo-xr.md) — the RayNeo XR path
- [Recomps: Android ports of PC games](development/recomps.md) — the Recomps tab
- [Screen-effect pipeline creation](development/screen-effects.md) — the shared render passes of the effect chain
- [Session snapshots](development/session-snapshots.md) — saving and restoring a whole Steam session （历史记录）
- [Soundtracks](development/soundtracks.md) — the Soundtracks tab and its player
- [Steam session display sizing: research and device tests](development/steam-display-scaling.md) — the working log of display sizing
- [Steam session focus: how it works and how to debug it](development/steam-focus-debugging.md) — the "game opens behind Steam" reports
- [Steam game imports](development/steam-game-imports.md) — registering and scanning Steam libraries
- [Steam startup failures on older CPUs and non-Adreno GPUs](development/steam-launch-hardware.md) — two different startup failures
- [Steam's touch controls](development/steam-touch-controls.md) — the Steam touch pad that replaces DroidDeck's own
- [Stores: GOG, Epic Games and Amazon Games in the launcher](development/stores.md) — how the Stores section fits together
- [Themes](development/themes.md) — the palette a theme supplies
- [Steam SD allocation on Thor](development/thor-sd-storage-investigation.md) — the SD investigation of 2026-10-04 （历史记录）
- [Ubisoft launch without Ubisoft Connect](development/ubisoft-launch.md) — how a Ubisoft ticket is obtained
- [Shared input profiles and configurable control surfaces](development/unified-input-proposal.md) — the shared input routing model
- [Unified input validation](development/unified-input-validation.md) — the device results of 2026-10-24 （历史记录）
- [Syncing upstream DroidDeck](development/upstream-sync.md) — the fork rule, the allowlist and the drift guard
- [Vela NPU upscaling bridge](development/vela-npu-bridge.md) — hosting Vela's FSR4 NPU upscaler
- [VITURE Android SDK integration](development/viture-sdk.md) — what the VITURE SDK supplies
- [Windows components by source](development/windows-components-sources.md) — where a game's VC++ and DirectX DLLs come from
- [The WoW touch stack](development/wowtouch.md) — the fork's one feature: the ForeverGo addons and the app side
- [x86-64 Steam client](development/x86-64-steam-client.md) — the x86-64 client under FEX beside the arm64 one
- [Xbox / PC Game Pass on Thor](development/xbox-store.md) — MSIXVC and legacy Store packages
- [XREAL 1S / One Pro feasibility — 2026-10-14](development/xreal-investigation.md) — what supporting these would take
- [Project layout](development/project-layout.md) — what lives where, and where a new script or doc goes

## 测试

- [Android clipboard text](testing/android-clipboard.md) — copy in an Android app, paste into Steam （历史记录）
- [Chinese input](testing/chinese-input.md) — the bundled pinyin input payload
- [Game launcher shortcuts](testing/game-launcher-shortcuts.md) — the canonical launch link and who can use it
- [Strip hybrid rendering versus PR2194](testing/hud-strip-hybrid-2026-11-07.md) — the Strip flicker comparison
- [Steam desktop client in KDE](testing/steam-in-kde.md) — the Discord report and what it showed （历史记录）

## 发布

- [DroidDeck 0.8.0085](releases/0.8.0085.md) — the current release
- [DroidDeck 0.8.0](releases/0.8.0.md) — release notes
- [DroidDeck 0.7.11](releases/0.7.11.md) — release notes
- [DroidDeck 0.7.1](releases/0.7.1.md) — release notes
- [DroidDeck 0.7.0](releases/0.7.0.md) — release notes
- [DroidDeck 0.6.9](releases/0.6.9.md) — release notes
- [DroidDeck 0.6.7](releases/0.6.7.md) — release notes
- [DroidDeck 0.6.0](releases/0.6.0.md) — release notes
- [DroidDeck 0.5.0](releases/0.5.0.md) — release notes
- [DroidDeck 0.4.0](releases/0.4.0.md) — release notes
- [DroidDeck 0.3.2](releases/0.3.2.md) — release notes
- [DroidDeck 0.3.1](releases/0.3.1.md) — release notes
- [DroidDeck 0.3.0 (beta)](releases/0.3.0.md) — release notes
- [DroidDeck 0.2.0 (beta)](releases/0.2.0.md) — release notes
- [DroidDeck 0.1.6 (pre-release)](releases/0.1.6.md) — release notes
- [SteamDeck 0.1.5](releases/0.1.5.md) — release notes
- [SteamDeck 0.1.4](releases/0.1.4.md) — release notes
- [SteamDeck 0.1.3](releases/0.1.3.md) — release notes
- [SteamDeck 0.1.2](releases/0.1.2.md) — release notes
- [SteamDeck 0.1.1](releases/0.1.1.md) — release notes
- [SteamDeck 0.1](releases/0.1.0.md) — the first release, under the old name （历史记录）

## 三方与法务

- [openMali 工作区记录](openmali/README.md) — guest read and write numbers on the proot path （历史记录）
- [MaliBridge by ASEbrahim](third-party/malibridge/README.md) — the bridge's attribution
- [Camera hand tracking attribution](third-party/handtracking/README.md) — the downloaded tracking pack and its licences
- [Joy-Con VR controller attribution](third-party/joycon/README.md) — the ported arm model
- [RayNeo protocol and orientation filter attribution](third-party/rayneo/README.md) — the adapted RayNeo sources
- [Monado notice](third-party/rayneo/NOTICE_MONADO.md) — the upstream notice shipped with the RayNeo sources
- [RGB USB camera transport](third-party/uvc/README.md) — the libusb-backed diagnostic backend and its licence
- [VITURE protocol V2 attribution and scope](third-party/viture-v2/README.md) — what the protocol work is built on
- [Pro 2 direct USB validation](third-party/viture-v2/VALIDATION.md) — the glasses the protocol was validated on
