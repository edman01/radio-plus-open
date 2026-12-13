# Radio+

Radio+ is a free, open-source FM/AM app I originally developed for my Junsun V7. It gives the built-in tuner a Škoda-inspired interface.

I’ve also added [experimental support for other Android head units](#compatibility). Compatibility depends on the factory radio software and tuner.

![Radio+ FM and AM radio for Android head units. The full-screen Favorites view shows six stations with HitMix selected and the current song below the station name.](docs/images/radio-plus-hitmix-cover-en.png)

*Station logos are shown for illustration only. The APK comes without logos, but you can [import your own](docs/LOGOS.md).*

Android 8.1+ · Tested on Junsun V7 · [Check compatibility](#compatibility)

[Install or update](docs/INSTALL.md) · [Release notes](https://github.com/edman01/radio-plus-open/releases/tag/v0.16.1-community-beta9) · [Support & contribute](#support-radio)

## Features

- Listen to FM/AM radio offline using your head unit’s built-in tuner.
- Scan for stations automatically, adjust scan sensitivity or tune manually.
- Save favorites, rename stations and drag them into your preferred order.
- Import your own station logos from the head unit or a USB drive. No logos are bundled.
- Use the steering-wheel buttons or Android media controls to move through your stations or favorites in the order you set.
- Keep listening in the background while using other apps.
- Tune in from your home screen with a station list or favorites widget.
- Show or hide RDS RadioText, including song titles and artists when broadcast.
- Enable Alternative Frequencies (AF) to follow the same FM station as you travel. This feature is experimental.
- Start Radio+ automatically when the head unit starts or wakes up.
- Use full-screen mode and adjust text size from 90% to 110%.
- Choose from [40 languages](docs/LOCALIZATION.md) or follow Android’s language setting.

Feature availability depends on your head unit, firmware and launcher. [Check which features your head unit supports](docs/COMPATIBILITY.md#experimental-support).

## Compatibility

You need **Android 8.1 or newer** and a supported factory radio. Keep the factory radio app installed and enabled. No root or firmware change is needed. Install and configure while parked.

**Tested in a car: Junsun V7.** FM playback and steering-wheel station switching were confirmed on firmware `MQ001_2025.12.29.16.58_6_6826_G`.

Community Beta 5 added support for Junsun V7 firmware `MQ001_2026.09.18.19.50`. [V7 hardware and test details](docs/COMPATIBILITY.md#tested-and-working).

**Experimental support in Community Beta 9** covers selected firmware versions on these head units and platforms.

- Junsun V1 Pro C (MT8163), V1 Pro (AC8259), 825X Pro (8257p), and 8667Q
- Reglink S5.74, S6.02, and S6.18 with a supported external tuner
- K4811, G5 and HIZPO/ASSURET QS8 with an MCU type 0 tuner
- SPD / Junsun V9 Plus

Radio+ may also work on other Chinese Android head units that use the same factory radio software and a compatible tuner. Even units sold under the same model name can use different radio hardware or firmware.

<details>
<summary>Check exact firmware versions and feature limits</summary>

- **Reglink** — S5.74, S6.02 and S6.18; requires matching factory radio apps and an external MCU tuner. Owners reported FM and favorites on S6.02 and working station switching on S6.18. [Reports and limits](docs/COMPATIBILITY.md#owner-reports-on-other-units).
- **Junsun V1 Pro C / MT8163** — AJ `2023.12.18.16_3` or AJ `2024.09.28.12_3_2424`. On the September 2024 firmware the [owner confirmed that stations worked](https://github.com/edman01/radio-plus-open/issues/6#issuecomment-7476569612), but did not confirm AF.
- **Junsun V1 Pro / AC8259** — UI02 V115 `20240307`.
- **Junsun 825X Pro (8257p)** — UI02 V27 `20211201`.
- **Junsun / 8667Q** — UI02 V23 `20221121`.
- **K4811** — `K4811_NWD_S212851.20260507.044024`; MCU tuner type 0 only.
- **[HIZPO/ASSURET QS8](docs/COMPATIBILITY.md#hizpoassuret-qs8-issue-3)** — RadioService 2.3.5 and KernelService 2.5.5 with an MCU type 0 tuner. Manual tuning only.
- **G5** — `G5_NWD_S212851.20260916.201422`; MCU tuner type 0 only.
- **SPD / Junsun V9 Plus** — `19449.2730.4FBC6B6.5CC38CB.20260130.191936`; requires the matching factory radio app and system framework.

See [which features are available on each profile](docs/EXPERIMENTAL.md). Do not install another unit’s firmware to try Radio+.

</details>

### Request support for another head unit

Tell me your head unit’s make, model, and firmware build number. The most useful starting point is an official download link for the exact firmware installed on your unit. If you can’t get the firmware, start with the factory radio app’s APK and, if your unit has a separate radio service, its APK too. On some units I may also need the tuner or audio service APK from the same firmware.

Include the firmware link or list the APKs you can provide in your report. We can arrange to share the files separately. [Open a compatibility report](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml) · [Find your factory radio’s package name and version](docs/COMPATIBILITY.md#identify-your-stock-radio)

## Support Radio+

**☕ [Leave a tip on Ko-fi](https://ko-fi.com/edman01)**

An optional tip helps maintain Radio+. The app is free to use.

**[Contribute code](CONTRIBUTING.md#before-a-pull-request)** — Add support for another head unit. Include the model, firmware, and what you tested. Codex or Claude Code can help you explore an existing integration.

**[Report a test result](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml)** — No coding needed. Tell us whether you could tune a station and hear it through the speakers. If someone [already reported your model and firmware](https://github.com/edman01/radio-plus-open/issues?q=is%3Aissue%20label%3Acompatibility), reply there.

## Using Radio+

- **Stations and favorites:** Open **Tuning** to find stations. Press and hold a station to rename it, reorder it, or change its logo.
- **Your own logos:** Hold a station, then choose **Change logo → Add custom logo from device…** and select a PNG or JPEG from the head unit or a USB drive.
- **Display** — In **Settings → General**, turn on **Full screen** or adjust **Text size** from 90% to 110%.
- **Language:** Choose from [40 offline languages](docs/LOCALIZATION.md) in **Settings → General → Language**, or select **Automatic** to follow Android.

[Custom logo guide](docs/LOGOS.md) · [Known issues](docs/TESTING.md#known-issues) · [How the tuner works](docs/HOW_IT_WORKS.md) · [Build from source](docs/BUILD.md)

[![Download Community Beta 9 APK](docs/images/download-apk-beta9.svg)](https://github.com/edman01/radio-plus-open/releases/download/v0.16.1-community-beta9/RadioPlus-0.16.1-community-beta9.apk)

**Google Play Protect**

Play Protect may block Radio+ on some head units. One possible reason is the optional accessibility service for steering-wheel controls. [Google treats this permission as sensitive](https://developers.google.com/android/play-protect/warning-dev-guidance). The exact cause is still under investigation.

Radio+ is open source, digitally signed and requires no internet permission. The accessibility service is off by default.

If Android shows **“App not installed”**, check for a separate Play Protect message. The error alone doesn’t identify the cause.

**Workaround** — If Play Protect only says it can’t verify the APK and [the checksum matches the official release](docs/TESTING.md#google-play-protect-blocks-the-apk-during-installation), you can temporarily turn off Play Protect scanning while installing Radio+. **Turn it back on right away, even if installation fails.**

---

Independent project, not affiliated with Junsun or Škoda. [MIT license](LICENSE) · [Privacy](docs/PRIVACY.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)
