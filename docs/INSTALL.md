# Install and update Radio+

Radio+ requires **Android 8.1 or newer** and a compatible stock radio service.
Radio+ was developed and tested on the **Junsun V7**. Community Beta 5 added
support for V7 firmware `MQ001_2026.09.18.19.50`.
Other models remain experimental; see [compatibility](COMPATIBILITY.md).

**Keep the original radio app installed and enabled.**
Radio+ uses the head unit's built-in tuner; it does not add a tuner to a phone or tablet.
Install and configure only while parked.

## Install

1. Download `RadioPlus-0.16.1-community-beta9.apk` from [Community Beta 9](https://github.com/edman01/radio-plus-open/releases/tag/v0.16.1-community-beta9).
   Its SHA-256 checksum is in `SHA256SUMS.txt` in the same release.
2. Copy the APK to the head unit, for example using a USB drive. Open it in
   Android's file manager and allow installation from that source.
3. Open **Radio+ → Tuning** to scan for stations, where supported, or enter a frequency manually.
   **Stations** shows the station list; **Favorites** shows your saved favorites.
4. Hold a station card to manage favorites, rename it, reorder it or
   [change its logo](LOGOS.md).

In **Settings → General → Language**, choose **Automatic** to follow Android
or select one of [40 offline languages](LOCALIZATION.md).
In Community Beta 9, **Text size** in the same menu adjusts Radio+ from 90% to 110% of the Android
text size. Turn on **Full screen** to hide the status and navigation bars.
If you build from the latest source, see [Settings → Appearance](HOW_IT_WORKS.md#appearance-in-the-source-after-beta-9).

Station names and RDS text depend on reception and the stock radio service.
You can rename a station if its name is missing.

## Steering-wheel buttons

Next/previous worked without an accessibility service on the originally tested
Junsun V7 firmware. If Next skips stations, see the [V7 test result and parked
retest](TESTING.md#junsun-v7-steering-wheel-next-skips-stations).
For other compatible head units, **Steering-wheel buttons** offers an optional
fallback. Enable it only if the buttons do not already work. It cannot receive
commands that the firmware does not expose to Android.

## Update

Install the new community APK over the existing community app. Do not uninstall
or clear app data: that removes your saved stations, logos and settings.
Updates must use the same package and signing key.

The community package is `fi.radioplus.app.play`. It is separate from the stock
radio app; the `play` suffix is an existing package identifier.

Community Beta 9 includes the [experimental profiles](EXPERIMENTAL.md) for
additional radio implementations; a separate experimental APK is not needed.
Hardware results and feature limits vary by profile.
Check the exact supported service/firmware before installing.

Beta 9 is version `0.16.1-community-beta9` (version code `131`). You can install
it directly over Community Betas 2–8. There is no need to install intermediate versions.

## Problems?

Check [known issues](TESTING.md#known-issues) or [report a bug](../CONTRIBUTING.md).
Radio+ is free and ad-free. Do not post personal information or full device logs.

[Back to Radio+](../README.md)
