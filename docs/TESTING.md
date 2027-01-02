# Beta testing and known limitations

For results on real head units, see [tested firmware and owner reports](COMPATIBILITY.md#tested-and-working). A result applies to the reported feature, firmware and Radio+ build, not every unit sold under the same name.

## Known issues

### Junsun V1 PRO.C steering wheel buttons may skip favorites

With **Favorites** selected, pressing **Next** on the steering wheel may
tune to the next station in **Stations** instead of the next favorite.
An owner [reported this in issue #6](https://github.com/edman01/radio-plus-open/issues/6#issuecomment-7891140178)
on firmware `AJ_2024.09.28.12_3_2424`. This remains under investigation.

While parked, choose five favorites spaced apart in **Stations**. Start on
the third favorite, press **Next** twice, then **Previous** twice, waiting
about three seconds between presses. The expected order is **3 → 4 → 5 → 4 → 3**.
Repeat with the on-screen arrows from the same starting point. Please
[share both results](https://github.com/edman01/radio-plus-open/issues/6),
including the frequencies shown and the stations you heard.

### Radio+ closes on startup or audio cuts out

Park before testing. Keep the app installed and leave its data intact until
you have saved the log. Open **Settings → General → Troubleshooting →
Export support log**. Community Beta 10 and later let you recover the log if the
main app closes before you can open Settings.

1. If Radio+ closes too quickly, open **Radio+ report** in the app list.
   It belongs to the same installation and reads the saved log without starting
   the tuner. After an uncaught Java exception, launching Radio+ again also
   offers this screen once. Some car launchers hide secondary icons.
2. Select **Export support log**, choose a destination and review the text
   file before sharing it. If the device has no document picker, select and
   copy the relevant lines from the preview. No ADB connection is required.
3. For an audio interruption, say what you heard, roughly when it happened
   and whether you changed stations or opened another app.

**Optional Android system log** — [How to save an ADB log on Windows, Mac or Linux](ADB_LOG.md).
The Radio+ support log above works without a computer.

The audio events describe changes in source, reported mute state and tuner
connection during playback. The regular check runs about every 1.5 seconds.
Short gaps can go undetected. A change in the reported state cannot establish
what came through the speakers. The log records no sound.

### Junsun V1 PRO.C startup

On firmware `AJ_2024.09.28.12_3_2424` with AutoRadio `V.1.0.2409121625`,
the owner [confirmed that PRO.C Test 1 with AF stayed open](https://github.com/edman01/radio-plus-open/issues/6#issuecomment-7891140178).
Community Beta 19 includes the same startup fix. On this radio, Radio+
skips the silent audio track used for media buttons and the second playback
request. The support log marks this with `JUNSUN_STOCK_AUDIO`.

To check this firmware, park first and leave the factory radio enabled.

1. Open Radio+ and listen for at least ten seconds. Change stations twice
   and check that each RDS name matches the station you hear.
2. On FM, open **Settings → Radio → Alternative frequencies (AF)**.
   If available, try **On** and **Off**. These experimental commands apply
   to the current session. Radio+ cannot confirm the tuner's AF setting.
   Automatic AF switching still needs confirmation.

If Radio+ closes, open **Radio+ report** before reopening the main app.
[Export the support log](#radio-closes-on-startup-or-audio-cuts-out) and share
only the relevant lines in [issue #6](https://github.com/edman01/radio-plus-open/issues/6)
after removing personal information.

Read the events after the last `START` or `UI_CREATE`. `HCN_INFO_BEGIN` and
`HCN_INFO_END` bracket the first metadata read. `HCN_UI_DONE` means the first
screen update returned. `UI_1S` and `UI_5S` show that the main thread ran
scheduled checks. A `_LATE` event means a check was still pending 1.5 seconds
after its scheduled time. Sleep can delay a check. `UI_PAUSE` and `UI_STOP`
can occur when another app comes forward. Missing events alone cannot
establish a crash or identify what stopped the process.

### Google Play Protect blocks the APK during installation

If Play Protect offers to scan Radio+, let the scan finish. [Google recommends
keeping Play Protect on](https://support.google.com/googleplay/answer/2812853).

If Android shows **“App not installed”**, check for a separate Play Protect message.
If there’s no Play Protect message, check available storage and [update compatibility](INSTALL.md#update)
first. [Android installation errors](https://developer.android.com/reference/android/content/pm/PackageInstaller#STATUS_FAILURE) can have several causes.

Use this workaround only if Play Protect says it cannot verify the APK and shows
no other warning. It does not apply to a harmful app warning.

1. Download the APK from [Radio+ Releases](https://github.com/edman01/radio-plus-open/releases) and compare its SHA-256 with `SHA256SUMS.txt` from the same release. A match confirms that the file is identical to the published APK. It does not guarantee safety.
2. If the checksums match, you can temporarily turn off **Scan apps with Play Protect** under **Play Store → profile icon → Play Protect → Settings** while installing Radio+.
3. **Turn scanning back on right away, even if installation fails**, then run a Play Protect scan.

### Experimental FM alternative frequencies (AF)

AF lets the tuner follow the same FM programme to another frequency.
On a supported HCN, TS, NWD or SPD radio, try the [AF setting](HOW_IT_WORKS.md#alternative-frequencies-af) on FM.
Report whether you see a switch, On and Off commands or a shortcut to the factory app.
For the September 2024 V1 PRO.C, use the [startup checks](#junsun-v1-proc-startup) above.
Report an actual handover separately if the frequency changed and you heard the same programme continue.
See the [firmware-specific limits](COMPATIBILITY.md#experimental-support).

## Testing another head unit

While parked, check that the factory radio plays first. In Radio+, tune to a known FM station and listen. Try a favorite, pause/resume, then leave and reopen the app. Note separately if the frequency or highlight changed but the speakers stayed silent. Test AM, scanning, physical controls and sleep/wake separately, only where supported.

For a pull request, use the [full head unit checklist](../CONTRIBUTING.md#test-on-the-head-unit).
It includes [custom logos and saved stations](../CONTRIBUTING.md#stations-favorites-and-logos),
[all three themes and both widgets](../CONTRIBUTING.md#themes-and-widgets) and
[controls, startup and settings](../CONTRIBUTING.md#controls-startup-and-settings).

[Report compatibility](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml) with the model, firmware, stock radio version, Radio+ version, and what you actually tried. If the same unit and firmware already have an issue, reply there.

## Junsun V1 Plus ZE checks

Test Community Beta 20 while parked on a [Junsun V1 Plus with ZE
firmware](COMPATIBILITY.md#junsun-v1-plus-ze).

1. Find a strong local FM station in the factory app. Open Radio+ and
   tune to the same frequency. Wait ten seconds and check what you hear.
2. Change stations, pause, then press Play. Confirm that the sound follows
   each action. Switch to AM if available, then return to FM. Try another
   audio app, return to Radio+ and press Play. Check that FM resumes.
3. Run an [FM scan](EXPERIMENTAL.md#uis8581a-scanning). Check when the scan
   indicator stops and whether each new result plays. Listen to a station that
   shows an RDS name in the factory app and check whether Radio+ shows it too.
4. Try **Next** twice, then **Previous** with the physical buttons. Compare
   the order and sound with the on-screen arrows. [Report any difference in issue #18](https://github.com/edman01/radio-plus-open/issues/18).
5. [Export the support log](#radio-closes-on-startup-or-audio-cuts-out).
   Include the firmware and MCU versions and say which steps produced sound.
   If the app says the radio is unsupported, the log can still identify the APK.

## ATOTO A5L checks

Check the [factory AutoRadio version](COMPATIBILITY.md#atoto-a5l) first.
While parked, start Community Beta 20, wait at least ten seconds and check
whether the screen stays open. Listen for FM audio and watch for RDS updates
on a known station. Switch stations, pause, resume and reopen Radio+.
For the A5LTYB7T, share the results in [issue #16](https://github.com/edman01/radio-plus-open/issues/16).

## DUDUOS FM checks

For the [reported DUDUOS unit](https://www.reddit.com/r/Androidheadunits/comments/1ykti9c/comment/19u7lx2xexty9/),
check the [firmware and three factory apps](COMPATIBILITY.md#duduos-7862) first.
Use Community Beta 16 or later for this check.

1. While parked, open Radio+ first. Tune between two known FM stations. Check
   the sound through the speakers, the displayed frequency and any RDS text.
2. Try a saved station and an [automatic FM scan](#automatic-fm-scan). If tuning
   fails, play FM in CarFM, press **Home** and repeat the same steps in Radio+.
3. Switch to another audio source and back. Repeat after waking the unit.
   Report which steps worked and whether CarFM had to be running.

## Junsun FM checks

With the car parked, open Radio+ first. Tune to another local FM station
and listen for a change in the programme. If **Open factory radio** appears,
tap it, check the frequency in the factory app, then press **Home** and reopen
Radio+ without closing the factory app. Select a saved station in the same FM
bank and check the sound again.

Compare station names and RadioText with the factory app. In the Split theme,
turn on **Settings → Radio → Show RDS RadioText**. If tuning fails, export the
support log before closing Radio+. Review it for personal information and
[share the results in issue #14](https://github.com/edman01/radio-plus-open/issues/14).
Include the build number and whether the factory radio was already running.

## QF FM checks

For the [reported 7862S unit](https://www.reddit.com/r/Androidheadunits/comments/1wxcagw/comment/19u62uqnte90l/),
first check that the [factory app matches](COMPATIBILITY.md#qf-7862s).

1. Park the car, open Radio+ and choose **Open stock radio**. Play a local FM station.
2. Press **Home** and reopen Radio+ while the stock radio keeps running.
   Compare the displayed frequency with the stock radio.
3. Tune to a different known station in Radio+. Check that the programme changes
   through the speakers. Try a saved station, a favorite and both arrows.
4. If Radio+ reports no confirmation, note whether the sound changed anyway.
   Reopen the stock radio and check its actual frequency. Include the firmware
   version and whether the stock app was still running when reporting results.

## iMotor FM checks

These steps apply to the [iMotor GKL089 profile](COMPATIBILITY.md#imotor-gkl089-development-profile).
Park first and check that two FM stations play in the factory app.

1. Open Radio+ and listen. Switch between both stations and check that the programme changes with the frequency.
2. Pause and resume. Check for silence, then live sound from the same station.
3. Start music in another app. FM should stop. Return to Radio+ and press Play.
4. With Radio+ playing, open the factory radio. It should keep playing and Radio+ should show that it is paused.
5. Take a phone call or trigger a voice assistant. FM should return afterwards.
6. Press Next and Previous once each on the steering wheel. Check for one station change per press.
7. Seek up and down, then run an automatic scan. Check that sound returns after each one and that the factory presets are unchanged.
8. Let Radio+ collect names after the scan. Compare several with the factory radio. Start music in another app meanwhile and check that Radio+ leaves it playing.
9. Let the head unit sleep, then wake it.

The tuner plays in an Android system process. If Android ends Radio+ unexpectedly, FM can
keep playing. Open Radio+ again or use the factory radio to stop it.

## Automatic FM scan

Test Junsun SYU, QF or DUDUOS 7862 in Community Beta 20 while parked.
Start FM in the factory app, press **Home**, then open Radio+.

1. Choose **Tuning → Automatic scan**. The tuner should seek upwards, pass the
   end of the band and return to the starting area. Check that the stations
   added to Radio+ play and that existing favorites and factory presets remain.
2. Repeat the scan. Check for duplicates. Radio+ only adds frequencies it can
   tune in 0.1 MHz steps. A frequency such as 98.15 MHz can appear on the dial
   but should never be saved as 98.1 or 98.2 MHz.
3. Start another scan and tap the progress indicator to stop it. The current
   seek may finish. No further seeks should start and partial results should
   not be added. Check the same behavior when leaving Radio+ during a scan.

Report the model, firmware, starting frequency and any station the scan missed.
All three profiles still need confirmation in a car.

## Community Beta 20 checks

All 310 unit tests passed with the release settings. On an Android 13
emulator, the signed Beta 20 APK installed over Beta 19. Radio+ opened
with the same app user ID and original installation time. The debug build
passed all 142 selected Android tests on the same emulator.

In the Junsun V1 Plus simulation, a scan kept 18 stations and 8 favorites
when the factory list was unavailable. The scan saved 108.0 MHz only when
the factory radio confirmed it. The simulated buttons corrected a wrong
preset and left a correct station change alone. The ATOTO A5L simulation
sent one playback request at startup in each of three audio routing cases.

The [new firmware profiles](COMPATIBILITY.md#new-in-community-beta-20)
and these changes still need testing on physical head units. Please check
[the V1 Plus](#junsun-v1-plus-ze-checks), [ATOTO startup](#atoto-a5l-checks)
and [FYT/SYU station information](#junsun-fm-checks) while parked.

## Community Beta 19 checks

All 293 unit tests passed with the release settings. In Android 9 simulations
of the September 2024 Junsun V1 PRO.C, Radio+ requested playback once at
startup in Classic, Simple and Split. It sent AF commands only when the
tester selected **On** or **Off**. Six other simulated radio profiles kept
their previous AF controls or factory shortcuts.

On an Android 13 emulator, the signed Beta 19 APK installed over Beta 18
and opened with the same app user ID and original installation time.
The [steering wheel issue](#junsun-v1-proc-steering-wheel-buttons-may-skip-favorites)
still needs testing on the head unit.

## Community Beta 18 checks

All 292 unit tests passed with the Beta 18 release settings.
The inspected ZE APK selects profile `HCN_ZE_31` (`DETECTED a=25`).
With a simulated tuner, Classic, Simple and Split handled startup, station
changes, RDS updates, pause and resume, and switching from FM to AM and back.
These checks use simulated audio routing. [Test speaker output on the head
unit](#junsun-v1-plus-ze-checks).

## Community Beta 17 checks

All 288 unit tests passed with the Beta 17 release settings. Android 9
simulations covered seven HCN radio profiles. With the September 2024
Junsun V1 PRO.C profile, startup and station changes worked in Classic,
Simple and Split. RadioText remained available and Radio+ sent no AF commands.
The other six profiles retained their AF controls or factory shortcuts.

[Startup, RDS and FM audio](#junsun-v1-proc-startup) still need testing on a
physical Junsun V1 PRO.C with AutoRadio `V.1.0.2409121625`.

## Community Beta 16 checks

The signed Beta 16 APK installed over the published Beta 15 APK on an Android 13
emulator. Both versions launched with the same app user ID and installation
time. The fresh installation had no saved stations.

All 277 unit tests passed in both debug and release builds. The 226 selected
Android tests passed on the emulator with a debug build. Simulated radio
responses covered DUDUOS FM tuning and scanning. The ATOTO unit tests checked
that RDS updates can finish while the tuner is still answering a read request.
The [A5LTYB7T startup issue](https://github.com/edman01/radio-plus-open/issues/16)
and [DUDUOS reception](#duduos-fm-checks) still need in-car verification.

## Community Beta 15 checks

The signed Beta 15 APK installed over the published Beta 14 APK on an Android 13
emulator. Android kept the original installation time and app user ID.
Both versions launched. This check used a fresh installation with no saved stations.

All 273 unit tests and 112 selected Android tests passed. The Android tests used
a debug build with simulated radio responses. They covered the automatic scan
menus, SYU and QF tuning, interrupted scans and a failed HCN band change.
Reception, audio, RDS and automatic scanning still need testing on the head units.

## Community Beta 12 checks

The signed Beta 12 APK installed over Beta 11 on an Android 13 emulator
(1280 × 720, 160 dpi, font scale 1.0). Android kept the original installation
time and app user ID. Radio+ reopened in Simple, the theme selected before
the update. After switching to Split, the app kept Split on restart.

All 255 unit tests and 12 interface tests passed. The debug interface tests
covered Split logo and name placement, browsing in Simple, touch targets for
small logos and resizing the station arrows. These checks used simulated
stations. Tuner audio and live RDS reception require a head unit.

## Community Beta 11 checks

On an Android 13 emulator (1280 × 720, 160 dpi), the signed Beta 11 APK
installed over Community Beta 10 and opened successfully. Android kept the
original installation time and app user ID.

The Community debug build passed the carousel and arrow checks at 1280 × 720
and 800 × 480. They covered imported logos, swiping without tuning, the fade
after the last swipe, large logos and text up to 120%. The arrow tests checked
single percentage point adjustments, preview rendering, Save, Cancel and
separate settings for Classic and Simple.

These checks cover the interface and update path. They do not verify tuner
audio or hardware controls on a head unit.

## Community Beta 10 checks

On an Android 13 emulator (1280 × 720, 160 dpi), the signed Beta 10 APK
installed on a clean profile with Classic selected. Switching to Simple
opened the carousel. After the main process stopped, **Radio+ report**
opened on its own and exported a text log through Android’s file picker.

The signed Beta 10 APK also installed directly over Beta 9. Android kept the
original installation time and app user ID. Radio+ kept the Classic layout,
110% text size and full-screen mode after the update.

The separate debug build passed the appearance and troubleshooting layout
checks in all 40 languages with large text at 1280 × 720 and 800 × 480.
Tests also covered carousel browsing and reordering, arrow styles, per-theme
colors, and restoring one theme without changing the other.

These checks cover the app and update path. Tuner audio, reception, physical
steering-wheel buttons and vendor installers still need head-unit testing.

## Community Beta 9 checks

On an Android 13 emulator (1280 × 720, 160 dpi, Android font scale 1.0), the
signed Beta 9 APK installed and opened on a clean profile and as a direct update
from each Community Beta 2–8 and Experimental 1–3 APK. Android kept the original
installation time and app user ID in each update.

Android’s Files app installed the APK both on a clean profile and over Beta 8.
The update kept Finnish selected and **Show RDS RadioText** turned off. On a
fresh installation, **Full screen** was off and **Text size** was 100%. The
app switched to 110% text and full screen, and reopened in full screen.

These emulator checks do not cover Play Protect, vendor installers or tuner hardware.

## Community Beta 8 checks

On an Android 13 emulator, the signed Beta 8 APK installed and opened on a
clean device and as a direct update from each published Community Beta 2–7
and Experimental 1–3 APK. Android kept the original install time and app user
ID. Finnish selected in Betas 6 and 7 stayed selected after updating.

Opening the APK in Android’s Files app also worked for a clean install and a
Beta 7 update. The update preserved the disabled **Show RDS RadioText** setting.
The emulator did not test Play Protect or a manufacturer’s package installer.

The debug layout test checked 14 screens and dialogs in each of the 40 languages
at 1024 × 600 and 1280 × 720, with 160 dpi and default font scale (1.0).
These checks cover text fit and resource completeness. Native speakers can
[suggest wording improvements](LOCALIZATION.md#suggest-a-correction).

## Automated tests

Unit and emulator tests cover list order, tuning commands and readback, audio-source handling, language/layout and custom logos. Simulated tuners cannot verify speaker audio, real reception, AF handovers, physical wheel events or ACC sleep/wake. See the [build guide](BUILD.md#build-and-test) and [translation checks](LOCALIZATION.md).

Run the instrumentation suite on an emulator or test device. If you already
[built both APKs with hardware flags](BUILD.md#test-a-hardware-change), start
with the first `adb install` line to keep those flags enabled.

```sh
gradle :app:assemblePlayDebug :app:assemblePlayDebugAndroidTest
adb install -r app/build/outputs/apk/play/debug/app-play-debug.apk
adb install -r app/build/outputs/apk/androidTest/play/debug/app-play-debug-androidTest.apk
adb shell am instrument -w -r fi.radioplus.app.play.debug.test/androidx.test.runner.AndroidJUnitRunner
```

If several devices are connected, select one with `adb -s <serial>`. The debug package is separate from the release app.
