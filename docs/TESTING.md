# Beta testing and known limitations

For results on real head units, see [tested firmware and owner reports](COMPATIBILITY.md#tested-and-working). A result applies to the reported feature, firmware and Radio+ build, not every unit sold under the same name.

## Known issues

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
   and whether you changed stations or opened another app. If available, ADB
   can also show the buffered audio events with
   `adb logcat -d -v time -s RadioPlusAudio:I`.

The audio events describe changes in source, reported mute state and tuner
connection during playback. The regular check runs about every 1.5 seconds.
Short gaps can go undetected. A change in the reported state cannot establish
what came through the speakers. The log records no sound.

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

AF lets the factory tuner follow the same FM programme to another frequency; it does not select the next favorite. Beta 11 offers direct AF control only on matching V7 HCN, TS, NWD MCU or SPD profiles when the required factory state is available. On older recognized HCN and stock-assisted Reglink profiles, Radio+ can instead offer a shortcut to the factory app. A shortcut is not an AF switch, and a switch changing state is not proof of an on-air handover. See the [firmware-specific limits](COMPATIBILITY.md#experimental-support).

### Junsun V7: steering-wheel Next skips stations

Next/Previous worked on the [originally tested V7](COMPATIBILITY.md#tested-and-working), but skipping was reported on a later test build. Beta 7 changed how Radio+ follows the active list. **Restore steering-wheel controls** asks Android to send media keys to Radio+; the confirmation does not prove which app received the next press.

**Compare the two inputs while parked:**

1. With FM playing, open **Favorites** and select a station whose next neighbor you know. For a trace, open **Settings → General → Troubleshooting → Test steering-wheel buttons** and confirm the 60-second button test.
2. Press Next on the wheel once. Note which tile is highlighted and which station you hear five seconds later.
3. Select the same starting station again. Tap the on-screen right arrow once and compare. Both should select the same neighbor, exactly once, and keep playing. If only one input skips or goes silent, say which one.
4. If you recorded a trace, choose **Export support log** in Troubleshooting before closing Radio+. Include the app version and firmware with your [bug report](../CONTRIBUTING.md#report-a-bug). Do not post full device logs or personal identifiers.

## Testing another head unit

While parked, check that the factory radio plays first. In Radio+, tune to a known FM station and listen. Try a favorite, pause/resume, then leave and reopen the app. Note separately if the frequency or highlight changed but the speakers stayed silent. Test AM, scanning, physical controls and sleep/wake separately, only where supported.

[Report compatibility](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml) with the model, firmware, stock radio version, Radio+ version, and what you actually tried. If the same unit and firmware already have an issue, reply there.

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

To run the instrumentation suite on an emulator or test device:

```sh
gradle :app:assemblePlayDebug :app:assemblePlayDebugAndroidTest
adb install -r app/build/outputs/apk/play/debug/app-play-debug.apk
adb install -r app/build/outputs/apk/androidTest/play/debug/app-play-debug-androidTest.apk
adb shell am instrument -w -r fi.radioplus.app.play.debug.test/androidx.test.runner.AndroidJUnitRunner
```

If several devices are connected, select one with `adb -s <serial>`. The debug package is separate from the release app.
