# Radio+ Community Beta 6

**[Download the signed APK](https://github.com/edman01/radio-plus-open/releases/download/v0.16.1-community-beta6/RadioPlus-0.16.1-community-beta6.apk)** · [Compatibility and setup](https://github.com/edman01/radio-plus-open/blob/v0.16.1-community-beta6/docs/COMPATIBILITY.md)

## What's new since Community Beta 5

- **Reglink (issue [#4](https://github.com/edman01/radio-plus-open/issues/4)):** The S6.18 firmware update changed the three factory radio packages, so the previous tester no longer recognized the radio. Beta 6 recognizes the matched S6.18 set and retains the S5.74 and S6.02 profiles. On supported external tuners, open the stock radio first, press Home, then open Radio+. The stock app continues to handle audio; the native MediaTek FM tuner and unrecognized package combinations remain disabled.
- **Junsun V1 PRO.C (issue [#6](https://github.com/edman01/radio-plus-open/issues/6)):** Beta 5 did not recognize the September 2024 factory radio (`com.hcn.autoradio` version `V.1.0.2409121625`), so the Tuning screen was unavailable. Beta 6 recognizes it. Please check that Tuning opens, a scan finds FM stations, and one plays through the speakers.
- **Station switching and playback:** Improved FM/AM station recall and recovery on supported Reglink 4754 configurations and handling of available RDS station names after scanning. AGAMA's arrows can follow the list the playing station came from. On supported Junsun V7 units, wheel presses are handled relative to the previous station; the app also attempts to restore button routing after startup or wake and avoids a second audio handoff when resuming.
- **Favorites and controls:** Drag a station across a page boundary without restarting reorder mode. Station actions fit short displays better, logo import has localized guidance, and Junsun-specific auto-start instructions are shown only on identified Junsun units. No settings demo or station logo pack is bundled.

## Updating

Install `RadioPlus-0.16.1-community-beta6.apk` over Beta 5 without uninstalling. This is **the exact signed APK** shared for issues #4 and #6, published under a community filename. If you already have that tester, no reinstall is needed. Android will still show `0.16.1-reglink-s618-test1-play` (version code **115**, package `fi.radioplus.app.play`). The SHA-256 checksum is in `SHA256SUMS.txt`.

Requires Android 8.1+ and a compatible factory radio installed and enabled. Install and configure only while parked. No root or firmware changes are needed. The APK has no internet permission. A bounded support log stays on the device unless you choose to export and share it.

## What has been tested?

The signed Beta 5 → Beta 6 update and app launch were checked on an Android 8.1 emulator. Earlier physical reports cover Junsun V7 and Reglink S6.02; they **do not** confirm S6.18 FM/AM audio, V1 PRO.C station discovery, or the V7 steering fix after a restart. The HIZPO/ASSURET QS8 variant in [#3](https://github.com/edman01/radio-plus-open/issues/3) is not newly supported. If testing, please report the firmware version and distinguish a change on screen from sound through the speakers.
