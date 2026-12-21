# Install and update Radio+

Radio+ requires **Android 8.1 or newer** and a compatible stock radio service.
Check the [test results and experimental support](COMPATIBILITY.md) for your
model and firmware. Two head units with the same model name can use different
radio services.

**Keep the original radio app installed and enabled.**
Radio+ uses the head unit's built-in tuner; it does not add a tuner to a phone or tablet.
Install and configure only while parked.

## Install

1. Download `RadioPlus-0.16.1-community-beta20.apk` from [Community Beta 20](https://github.com/edman01/radio-plus-open/releases/tag/v0.16.1-community-beta20).
   The same release includes the [SHA-256 checksum](https://github.com/edman01/radio-plus-open/releases/download/v0.16.1-community-beta20/SHA256SUMS.txt).
2. Copy the APK to the head unit, for example using a USB drive. Open it in
   Android's file manager and allow installation from that source.
3. Open **Radio+ → Tuning** to scan for stations, where supported, or enter a frequency manually.
   **Stations** shows the station list; **Favorites** shows your saved favorites.
4. Hold a station card to manage favorites, rename it, reorder it or
   [change its logo](LOGOS.md). The Community APK includes no station logos.
   You can import your own PNG or JPEG files from the head unit or a USB drive.

In **Settings → General → Language**, choose **Automatic** to follow Android
or select one of [40 offline languages](LOCALIZATION.md).

Open [Settings → Appearance](HOW_IT_WORKS.md#display-settings) to choose
**Classic**, **Simple** or **Split**, adjust text and logo sizes, or change the colors
and station arrows. Turn on **Full screen** to hide the status and navigation bars.

Station names and RDS text depend on reception and the stock radio service.
You can rename a station if its name is missing.

## Steering-wheel buttons

On the [Junsun V7](COMPATIBILITY.md#tested-and-working), the Next and Previous
buttons on the steering wheel work without enabling the accessibility service.

On other head units, the options under **Settings → General → Troubleshooting →
Steering-wheel buttons** depend on the radio service.
[How media controls work](HOW_IT_WORKS.md#media-controls).

## Update

Install the new community APK over the existing community app. Do not uninstall
or clear app data: that removes your saved stations, logos and settings.
Updates must use the same package and signing key.

The community package is `fi.radioplus.app.play`. It is separate from the stock
radio app; the `play` suffix is an existing package identifier.

Community Beta 20 includes the [experimental profiles](EXPERIMENTAL.md) for
additional radio implementations; a separate experimental APK is not needed.
Hardware results and feature limits vary by profile.
Check the exact supported service/firmware before installing.

Beta 20 is version `0.16.1-community-beta20` (version code `148`). You can install
it directly over Community Betas 2–19. There is no need to install intermediate versions.

## Problems?

Check [known issues](TESTING.md#known-issues) or [report a bug](../CONTRIBUTING.md).
Radio+ is free and ad-free. Do not post personal information or full device logs.

[Back to Radio+](../README.md)
