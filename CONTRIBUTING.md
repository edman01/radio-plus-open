# Contributing to Radio+

Please open a focused issue or pull request against this community repository.
Changes to original project code are contributed under the MIT license. Do not
submit third-party code or assets without the necessary rights and attribution.

## Build a theme

Have a layout in mind? [Share a sketch or screenshot](https://github.com/edman01/radio-plus-open/issues/new?title=Theme%20idea%3A%20)
and describe how you’d browse stations and favorites. If you already have
a working theme, open a pull request with screenshots.

Themes are part of the Android app. To add one, start with the
[emulator preview](docs/BUILD.md#emulator-preview).

1. Add a `Theme` entry in [DisplayPreferences](app/src/main/java/fi/radioplus/app/DisplayPreferences.java)
   with its own preference key, label and view ID. The picker in
   [RadioSettingsDialog](app/src/main/java/fi/radioplus/app/RadioSettingsDialog.java)
   lists these entries. Keep the existing `classic`, `theme2` and `split` keys intact.
2. Use [RadioPalette](app/src/main/java/fi/radioplus/app/RadioPalette.java) for colors. See how
   [MainActivity](app/src/main/java/fi/radioplus/app/MainActivity.java) switches layouts in `attachPanel()`
   and `switchPanel()`. [CarouselPanel](app/src/main/java/fi/radioplus/app/CarouselPanel.java)
   and [SplitPanel](app/src/main/java/fi/radioplus/app/SplitPanel.java) both extend
   [StationPanel](app/src/main/java/fi/radioplus/app/StationPanel.java).
3. Switch between themes, restart the app and check that each theme keeps
   its settings. Try long station names, missing logos and large text.
   Check that browsing leaves the playing station unchanged.

## Report a translation error

[Open an issue](https://github.com/edman01/radio-plus-open/issues/new?title=Translation%3A%20) with the language, where the
text appears, the current wording and your suggested correction. A screenshot
can help if the text is cut off. Hide personal details first.

To submit the change yourself, follow the
[translation guide](docs/LOCALIZATION.md#translation-contributions).

## Report device compatibility

Use the [device compatibility form](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml)
to share physical head-unit results, including partial or unsuccessful tests.
Check [existing reports](https://github.com/edman01/radio-plus-open/issues?q=is%3Aissue%20label%3Acompatibility)
first and add a comment for the same model and firmware. Mark untested features
as Not tested and distinguish audible playback from UI or RDS updates. Community
reports are not maintainer verification or guarantees for other devices.

If available, link to the manufacturer’s download page for your exact firmware.
You can also attach the factory radio app APK. If the radio service runs in a
separate app, include its APK from the same firmware. Only share files you
can post publicly. Put the APKs in a ZIP file (up to 25 MB).
See [requesting support](docs/COMPATIBILITY.md#request-support).

## Report a bug

Include the release version, Android version, non-unique head-unit model/firmware
version, whether the stock radio works, reproduction steps, expected/actual
behavior and whether the issue occurs after sleep or switching audio sources.
For tuner problems distinguish UI changes/RDS updates from actual speaker audio.

Two optional logs can help diagnose a problem.

- **Radio+ support log** — Radio+ records its own diagnostic events. In Community Beta 10 or later, open **Settings → General → Troubleshooting → Export support log**. If the app closes on startup, open **Radio+ report** from the app list to export the same log.
- **Android system log (`adb logcat`)** — [Save a filtered ADB log](docs/ADB_LOG.md) if you can reproduce a crash, audio or tuning problem. Share only the relevant Radio+ lines after removing personal information and device identifiers.

Do not post serial numbers, VINs, device/account identifiers, email addresses,
home/work locations, passwords or complete device dumps. Redact screenshots and
log snippets. Do not upload firmware files to this repository.

## Before a pull request

Run unit tests, lint and logo-isolation checks in the [build guide](docs/BUILD.md). Add a
regression test for logic changes. For UI changes describe the screen size and
font scale tested. Do not claim that emulator-only tests verify analog FM audio,
CAN commands, physical steering buttons or ACC wake-up.

Keep signing material, local SDK paths, generated APKs and real user data out of
Git. Use neutral fixtures. Contributions should preserve user-selected names,
logos and favorite ordering and must not modify the manufacturer's firmware.

## What goes where

- **Commits:** Keep each commit to one change. Name the result (e.g. `Keep favorites in order when switching stations`). Squash work-in-progress commits when merging a PR; leave published history intact.
- **Issues and pull requests:** Keep test-build attempts and follow-up results in the same thread. Link to it from the test guide for the current result. If a log helps, follow the [bug-report guidelines](#report-a-bug).
- **Release notes:** Write one bullet per user-visible change. Call hardware support experimental until a physical test confirms the specific feature on the named model and firmware.
