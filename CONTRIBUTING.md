# Contributing to Radio+

Please open a focused issue or pull request against this community repository.
Changes to original project code are contributed under the MIT license. Do not
submit third-party code or assets without the necessary rights and attribution.

## Report device compatibility

Use the [device compatibility form](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml)
to share physical head-unit results, including partial or unsuccessful tests.
Check [existing reports](https://github.com/edman01/radio-plus-open/issues?q=is%3Aissue%20label%3Acompatibility)
first and add a comment for the same model and firmware. Mark untested features
as Not tested and distinguish audible playback from UI or RDS updates. Community
reports are not maintainer verification or guarantees for other devices.

To request support for another model, include an official firmware download
link if available, or mention whether you have the original radio APK.
See [requesting support](docs/COMPATIBILITY.md#request-support).

## Report a bug

Include the release version, Android version, non-unique head-unit model/firmware
version, whether the stock radio works, reproduction steps, expected/actual
behavior and whether the issue occurs after sleep or switching audio sources.
For tuner problems distinguish UI changes/RDS updates from actual speaker audio.

If possible, include the Radio+ diagnostic log recorded right after the problem
occurs. If the app crashes, a short Logcat excerpt from the time of the crash is
especially helpful. Remove personal information and device identifiers before
sharing. Please don't upload a full device log.

Do not post serial numbers, VINs, device/account identifiers, email addresses,
home/work locations, passwords or complete device dumps. Redact screenshots and
log snippets. Do not upload the stock radio APK or firmware to this repository.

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
