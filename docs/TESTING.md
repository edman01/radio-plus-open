# Beta testing and known limitations

## Physical device testing

I tested Radio+ on my **Junsun V7**.
The original tested firmware is `MQ001_2025.12.29.16.58_6_6826_G`, reporting
Android 13 / API 33 despite an Android 15 label in OEM settings.
Next/previous steering-wheel controls were confirmed working with the correction
included in community beta 4. One press changes one station, and the brief audio
interruption after the new station starts has been resolved on this tested unit.
The optional accessibility service was not needed for these next/previous buttons.
On-screen station selection was also confirmed without the delayed interruption.
Community Beta 5 added support for Junsun V7 firmware `MQ001_2026.09.18.19.50`
with factory radio `com.hcn.autoradio` version `V.1.0.202609181544-mt8768-beta`.
The current beta retains the original firmware support and the fix that
avoids an extra audio handoff when opening Radio+ over an already-playing radio.
Playback continuity and individual functions should still be checked on each firmware.
Reglink S6.02 users also [reported FM audio and favorites with an earlier tester](https://github.com/edman01/radio-plus-open/issues/4).
This does not verify Beta 6 on S6.18 or on the V1 PRO.C September 2024 firmware.
Results apply to this tested unit and the firmware versions listed above;
other firmware versions may behave differently.

## Known issues

### Google Play Protect blocks the APK during installation

If Play Protect offers to scan Radio+, let the scan finish first. If it says the
app is harmful, **stop**. Leave protection on and [report the exact warning and
release version](https://github.com/edman01/radio-plus-open/issues).

If Play Protect only says it cannot verify the APK and still blocks installation:

1. Download the APK from [Radio+ Releases](https://github.com/edman01/radio-plus-open/releases) and compare its SHA-256 with `SHA256SUMS.txt` from that release. If they differ, do not install it.
2. As a last resort for that verified APK, open **Play Store → profile icon → Play Protect → Settings** and temporarily turn off **Scan apps with Play Protect**.
3. Try installing Radio+ once. **Turn scanning back on immediately, even if installation fails**, then run a Play Protect scan.

This is not a fix for a generic “App not installed” error. [Google recommends keeping Play Protect on](https://support.google.com/googleplay/answer/2812853).

### Experimental FM alternative frequencies (AF)

The opt-in `-PafTest=true` configuration exposes AF only on recognized factory
radio profiles. On supported FM tuners it reads the factory setting, changes
it on request and reads it back. The tuner, not Radio+, chooses when to move
to another frequency for the same station. AF is separate from steering-wheel
Next and does not change the order of Favorites.

- Direct control: the inspected September 2026 V7 HCN radio, supported TS
  variants, matched NWD MCU profiles (including QS8), and SPD V9. The stock
  service must report the required state; Radio+ does not enable master RDS.
- On older recognized HCN and stock-assisted Reglink variants, the settings
  screen can open the installed factory radio instead. This is not a Radio+
  AF switch. Unknown or disabled profiles do not get direct AF control.

AF-test8 includes the V7 steering-wheel list and RDS station-selection fixes.
Emulator tests use simulated tuner responses; they do not confirm a frequency
handoff or physical button delivery in a car. This is not a new community release.

### Junsun V7: steering-wheel Next skips stations

**Still reproducible on one Junsun V7 with `0.16.1-af-test7`.** The driver
reported that Next still skipped entries even after **Restore steering-wheel
controls**. The on-screen arrow had followed the displayed list in earlier
tests. Restore requests control; its confirmation does not mean Android
delivered the next physical button press to Radio+.

Manual restore helped temporarily in an earlier build, but the problem
returned after reopening the app. Emulator tests cover the remembered restore
on reopening; they cannot establish which app receives a button press in the
car. No test7 trace of the failed press has been reviewed yet.

**Parked retest (AF-test9):** With FM playing and Favorites selected, choose
**Settings → General → Help & troubleshooting → Steering button test**
and confirm to start the 60-second recording.
During that recording, use Restore, return to the radio screen, wait a couple
of seconds, then press steering-wheel Next once and tap the on-screen right
arrow once. Before closing Radio+, export the support log under **Settings →
General → Help & troubleshooting**. In AF-test8 the recording is under
**Steering-wheel buttons**, and export is under **About app**.
This compares the two inputs against the same list;
a frequency change alone does not identify which app handled the wheel press.

**AF-test10 touchscreen check (Junsun V7):** While parked with FM already playing,
tap the adjacent station tile once. Leave the screen untouched for five seconds.
The selected station should remain audible and selected. If it goes silent or
changes again, note the station you tapped and the one you heard, then export
the support log from **Settings → General → Help & troubleshooting**. There is
no need to press a steering-wheel button or restore controls for this check.

**AF-test11 (V7):** While parked, open Radio+ with FM playing. Without restoring
controls or tapping a station, press Next twice, separately. Each press should
move one entry in the displayed list and sound should continue. Tap a different
station, wait five seconds, and repeat. Export the log under **Settings →
General → Troubleshooting** if the station order or sound changes unexpectedly.

Steering-wheel mute behavior needs separate testing. Successful volume control
does not establish compatibility with every steering command. Behavior depends
on how the firmware routes button events; test while parked.

## Automated test coverage

Unit and emulator tests cover app logic, English as the default language,
custom-image import and removal, logo-resource isolation, translation coverage,
language selection and activity recreation, and translated screen layouts.
Logo-isolation checks verify that the public build has no bundled station-logo
collection. These checks do not verify radio hardware or audible playback.

Experimental radio support has automated tests for radio detection, frequency
handling and playback commands. Passing these tests does not establish physical
reception or audio. See [the compatibility guide](COMPATIBILITY.md) for the
evidence available for each profile in the current beta.
Experimental 2 adds regression tests for TS frequency-to-step conversion,
invalid or changing tuning grids, cancellation during band changes, on-screen
seek and step directions, access to manual tuning when automatic scanning is
unavailable, and older HCN frameworks with a mute setter but no getter.
NWD development adds tests for service-pair recognition, Binder reply
layout, FM/AM units, tuning-grid checks, canceled band changes, band-change
cooldown, scan-bank collection and restoration, source-request coalescing,
pause during startup, and explicit media transport next/previous without HCN workarounds.
These use synthetic services, not manufacturer code or physical radio hardware.
FM/AM checks exercise the existing band button and manual-tuning selectors,
frequency limits and step wrapping, return to FM, and an FM-only endpoint.
Audio tests cover source ownership and pending pause/play; passive polling and
post-tune completion must never take playback back from another app. K4811 MCU
starts only from Android audio or the current radio source. Additional MCU tests
cover the one-way tuning call, actual-grid stepping, unsupported feature rejection,
unresolved commands, delayed source replies and old commands after reconnection.
The inspected NWD firmware sends native wheel keys to stock station search in
FM mode. Android media-control tests do not validate or replace that route;
NWD is offered as experimental touch-control support, not Junsun V7-equivalent support.
Experimental 3 enables only K4811 MCU/type 0. Allwinner adapter tests do not mean
that its development profile is enabled in the released APK.
Development version 0.16.1-dev32 adds the separately inspected G5 MCU service pair.
G5 tests cover exact pair recognition, read-only rejection of unsupported runtime
types, one-way tuning/readback, FM/AM grids, source handoff, rapid play/pause,
unsupported scan rejection and isolation from native raw media-key events.
Development version 0.16.1-dev33 also tests manual FM/AM catalog saving, duplicate
prevention, preserved station names/logo references/favorites, and station-list
reload after reopening the Activity. Same-frequency Tune delivers fresh readback;
periodic polls remain deduplicated, and stale binding deliveries are discarded.
These are emulator tests, not proof of process-death persistence or radio reception.
They use synthetic Binder endpoints; the firmware is inspected, not
installed or executed in the emulator. These checks do not prove a device's
installed services or runtime tuner match this profile.
See [supported models and limitations](COMPATIBILITY.md).

Development version **0.16.1-dev34** adds synthetic SPD tests for exact profile
and framework recognition, the stock Binder read/command layout, coherent FM/AM
snapshots, AM 900 kHz without FM scaling, manual readback and station-store
persistence, and unchanged-frequency Tune without another hardware command.
Audio tests exercise source-owned play/pause, a delayed PLAY followed by PAUSE,
explicit-only recovery from an unresolved audio request, and stale lifecycle
guards. Manual-tuning tests cover a delayed activation timeout, safe cleanup on
the unchanged source, and preservation of an older pending playback request.
Implicit reconnection cannot acquire another source or resume a paused radio.
They also verify that passive reads, unsupported features and native
raw media keys do not submit extra commands. These tests use simulated endpoints;
they do not validate radio reception, audible sound, native queue completion,
steering-wheel operation or suspend/resume on a V9 Plus.

Media-control tests cover station-list and favorites order, single-press handling,
Android media-key routing, and avoiding a repeated audio handoff during adjacent
station changes and direct on-screen station selection. They also cover resuming
from pause, explicit audio takeover, and preserving playback or pause when
reopening the app. About-app tests cover the displayed version, project link,
and visible Back navigation between settings and its subdialogs.

Dev36 adds recognition tests for the updated V7 stock APK while retaining the
previous HCN profiles. HCN callback tests check the callback descriptor and payload
contract. The dev35 UI-open regression checks preserve the already-playing or
intentionally paused state without a redundant focus/source handoff. These tests
do not reproduce the firmware's analog audio path.

Documentation images are [illustrations](images/README.md), not hardware test evidence.

## Languages and layout

English is the default; Finnish, German, French, Spanish, Portuguese, Italian,
Swedish, Polish, Dutch, Turkish, Czech, Romanian, Greek, Hungarian, Ukrainian and Slovak are selectable. All 17 languages are
packaged for offline switching. Station names supplied by users or RDS are not
translated. Translations may contain mistakes; native-speaker corrections are
welcome. See [languages and translations](LOCALIZATION.md).

Emulator layout tests cover the main screen, radio/general settings, station
menu, language selection, reception mode, steering settings, diagnostics,
About app, tuning choice and manual tuning.
Dialogs can scroll where needed; long user-supplied station names may
intentionally ellipsize. These tests do not guarantee that every screen size,
font setting or manufacturer layout behaves identically.

Resource coverage and formatting placeholders can be checked with PowerShell:

```powershell
./tools/verify-translations.ps1
```

## Not proven by automated tests

| Area | Remaining device verification |
| --- | --- |
| FM audio | Sustained audible playback, dropouts, source routing and volume stability |
| Pause and resume | Real speaker mute/unmute, not just a changed selection outline |
| Steering controls | Physical next/previous/mute events and duplicate-event handling on each ROM |
| AM and scanning | Available bands, scan cancellation, manual tuning and weak-station sensitivity |
| RDS | Complete station names/radio text on the actual receiver and broadcast |
| Sleep and boot | Cold boot, ACC sleep/wake and firmware background restrictions |

An emulator has no analog tuner. UI tests and simulated radio data cannot verify
reception or speaker audio on a head unit.

## Suggested parked-device test

1. Confirm the stock radio works first and note firmware/version without publishing
   device identifiers. Use a low safe volume.
2. Test cold start, selecting a station, next/previous in Stations and Favorites,
   tap-to-pause/resume, and at least a 30-minute stationary playback session.
3. Switch between another audio app and Radio+, then verify which source is audible.
   Also leave and reopen Radio+ while its radio is playing, and repeat while
   intentionally paused. Reopening should preserve that state without a new
   audio interruption.
4. Test manual FM and AM tuning, saving/renaming and app restart. Test scanning
   only where enabled; experimental TS profiles intentionally disable scanning
   and LOCAL/DX controls.
5. Import a PNG/JPEG from USB, disconnect the USB drive and restart. Test removal.
6. Test physical steering buttons and ACC wake separately. Record UI state and
   actual audio separately. Do not configure or debug while driving.

## Run tests yourself

```sh
gradle :app:testPlayDebugUnitTest :app:lintPlayDebug :app:verifyPlayLogoIsolation
gradle :app:assemblePlayDebugAndroidTest
adb install -r app/build/outputs/apk/play/debug/app-play-debug.apk
adb install -r app/build/outputs/apk/androidTest/play/debug/app-play-debug-androidTest.apk
adb shell am instrument -w -r fi.radioplus.app.play.debug.test/androidx.test.runner.AndroidJUnitRunner
```

If several devices are connected, select one with `adb -s <serial>`. These
instrumentation tests use a separate debug package, not the release app.
