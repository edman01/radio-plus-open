# Beta testing and known limitations

For results on real head units, see [tested firmware and owner reports](COMPATIBILITY.md#tested-and-working). A result applies to the reported feature, firmware and Radio+ build, not every unit sold under the same name.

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

AF lets the factory tuner follow the same FM programme to another frequency; it does not select the next favorite. Beta 7 offers direct AF control only on matching V7 HCN, TS, NWD MCU or SPD profiles when the required factory state is available. On older recognized HCN and stock-assisted Reglink profiles, Radio+ can instead offer a shortcut to the factory app. A shortcut is not an AF switch, and a switch changing state is not proof of an on-air handover. See the [firmware-specific limits](COMPATIBILITY.md#experimental-support).

### Junsun V7: steering-wheel Next skips stations

Next/Previous worked on the [originally tested V7](COMPATIBILITY.md#tested-and-working), but skipping was reported on a later test build. Beta 7 changes how Radio+ follows the active list. **Restore steering-wheel controls** asks Android to send media keys to Radio+; the confirmation does not prove which app received the next press.

**Compare the two inputs while parked:**

1. With FM playing, open **Favorites** and select a station whose next neighbor you know. For a trace, open **Settings → General → Troubleshooting → Steering button test** and start the 60-second recording.
2. Press Next on the wheel once. Note which tile is highlighted and which station you hear five seconds later.
3. Select the same starting station again. Tap the on-screen right arrow once and compare. Both should select the same neighbor, exactly once, and keep playing. If only one input skips or goes silent, say which one.
4. If you recorded a trace, choose **Export support log** in Troubleshooting before closing Radio+. Include the app version and firmware with your [bug report](../CONTRIBUTING.md#report-a-bug). Do not post full device logs or personal identifiers.

## Testing another head unit

While parked, check that the factory radio plays first. In Radio+, tune to a known FM station and listen. Try a favorite, pause/resume, then leave and reopen the app. Note separately if the frequency or highlight changed but the speakers stayed silent. Test AM, scanning, physical controls and sleep/wake separately, only where supported.

[Report compatibility](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml) with the model, firmware, stock radio version, Radio+ version, and what you actually tried. If the same unit and firmware already have an issue, reply there.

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
