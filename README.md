# Radio+

Radio+ is a free, open-source FM/AM radio app for the Junsun V7 and other compatible Android head units. It uses the built-in tuner, so you can listen without an internet connection.

I originally built Radio+ because I wasn’t happy with the stock radio app on my V7. Since then, I’ve added support for several other models with help from the community.

![Radio+ has three built-in themes. Classic shows stations in a row, Simple uses a carousel, and Split shows the station list beside the current station.](docs/images/radio-plus-three-themes-en.png)

[Check compatibility](#compatibility) · [Install or update](#install-or-update) · [What’s new in Beta 16](https://github.com/edman01/radio-plus-open/releases/tag/v0.16.1-community-beta16)

## Features

### Listening and controls

- Switch between the full station list and your favorites.
- Save favorites, rename stations and drag them into your preferred order.
- Switch stations in your chosen order using steering-wheel buttons or Android media controls.
- Keep listening while using navigation or other apps.
- Add a station list or favorites widget to your home screen.
- Start Radio+ automatically when the head unit starts or wakes up.

### Tuning and station information

- Scan automatically, adjust scan sensitivity or tune manually. Tap the progress indicator to stop an automatic scan.
- Show or hide RDS RadioText, including song titles and artists when broadcast.
- Enable [Alternative Frequencies (AF)](docs/TESTING.md#experimental-fm-alternative-frequencies-af) to follow the same FM station as you travel. AF is experimental.

### Appearance and language

- In **Settings → Appearance → Theme**, choose [Classic](docs/images/radio-plus-classic-en.png) (the default), [Simple](docs/images/radio-plus-simple-en.png) or [Split](docs/HOW_IT_WORKS.md#split).
- In Simple, swipe to browse while listening. The station name appears above the centered logo. Tap a card to tune in.
- Split shows the current station on the right while you browse stations or favorites on the left.
- [Customize each theme](docs/HOW_IT_WORKS.md#display-settings) with its own colors, text and logo sizes, station arrows and center glow. Choose whether to show the frequency.
- Use custom station logos from your head unit or a USB drive.<br>
  *For copyright reasons, the APK doesn’t include station logos, but you can [import your own](docs/LOGOS.md).*
- Hide the Android status and navigation bars with **Full screen**.
- Choose from [40 languages](docs/LOCALIZATION.md) or follow Android’s language setting.

## How it works

When you select a station, Radio+ uses the factory radio service to tune your head unit’s built-in FM/AM receiver and play the audio.

You can use Radio+ for everyday listening, but **keep the original radio app installed and enabled**. No internet connection, root access or firmware changes are needed.

[How the tuner works](docs/HOW_IT_WORKS.md)

## Compatibility

Radio+ requires **Android 8.1 or later**. Compatibility and available features depend on your head unit’s radio software, tuner, firmware and launcher.

**Tested and reported working**

- [Junsun V7](docs/COMPATIBILITY.md#tested-and-working) — FM playback and station switching with the steering-wheel buttons
- [Junsun V1 Pro (2 GB RAM)](https://www.reddit.com/r/Androidheadunits/comments/1wxcagw/comment/19tr7ja0pe90g/) — stations work (firmware unspecified)
- [Junsun V1 PRO.C (MT8163)](https://github.com/edman01/radio-plus-open/issues/6#issuecomment-7476569612) — stations work on the September 2024 firmware
- CMZX65-U1 — FM, tuning and favorites on [Reglink S6.02](https://github.com/edman01/radio-plus-open/issues/4#issuecomment-7066907001), playback and station switching on [S6.18](https://github.com/edman01/radio-plus-open/issues/4#issuecomment-7370474360)
- [Unbranded MT8163 (2 GB / 32 GB)](https://github.com/edman01/radio-plus-open/issues/1#issuecomment-6001729683) — automatic scanning

**Experimental support**

See [firmware versions added in Beta 14](docs/COMPATIBILITY.md#new-in-community-beta-14). These configurations still need [test results from owners](docs/COMPATIBILITY.md#report-your-results).

- Junsun MT8163 AJ, V1 Pro (AC8259), 8259P, 825X Pro (8257p), 8667Q and V9 Plus (SPD)
- Reglink S5.74 with a supported external tuner
- K4811, G5 and HIZPO/ASSURET QS8 with an MCU type 0 tuner
- [Junsun 10.6″](docs/COMPATIBILITY.md#junsun-106-inch) with SYU MainServer `25.0613` and [QF 7862S](docs/COMPATIBILITY.md#qf-7862s) with the matching factory FM app

**New in Community Beta 16** — [DUDUOS 7862](docs/COMPATIBILITY.md#duduos-7862) gains FM tuning and automatic scanning on firmware `261118`. [ATOTO A5L](docs/COMPATIBILITY.md#atoto-a5l) gets startup and RDS improvements with AutoRadio `V.1.0.2504251037`. Both profiles are experimental and need testing in a car.

[Check firmware versions and feature limits](docs/COMPATIBILITY.md). Two units sold under the same name can use different radio services.

## An easy way to bring Radio+ to more head units

I want to keep Radio+ open source and give as many people as possible the opportunity to use, modify and improve the code for their own head units.

One of the biggest challenges is the wide variety of Android head units, radio hardware and firmware versions. Even a firmware update on the same device can change how the radio operates and affect compatibility. Testing every possible combination myself simply isn’t feasible.

AI coding tools such as **OpenAI Codex** and **Claude Code** can make it easier to develop new hardware support and resolve compatibility issues, even with limited programming experience.

You can connect your computer directly to your head unit via **USB or Wi-Fi using Android Debug Bridge (ADB)**. This generally requires access to **Android Developer options** on your head unit to enable USB debugging or Wireless debugging, depending on your device’s capabilities.

Once connected, you can ask the AI to analyze your factory radio application, inspect diagnostic logs, identify compatibility issues, modify the Radio+ source code and build a new APK for you to test.

If Developer options are unavailable, you can alternatively provide the factory radio APK, related service APKs or the original firmware manually.

If you successfully add support for your device or improve existing compatibility, I would greatly appreciate a [Pull Request](CONTRIBUTING.md#before-a-pull-request) so that other users can benefit from your work as well.

Every contribution helps make Radio+ accessible to more people.

**[Learn how to add hardware support using AI →](docs/AI_SUPPORT.md)**

## Install or update

Set up Radio+ while parked.

- **First install** — Open the APK in the head unit’s file manager. In Radio+, open **Tuning** to find stations. Press and hold a station to add it to **Favorites**.
- **Update** — Install over your existing Community version to keep your stations, favorites, logos and settings.

[![Download Community Beta 16 APK](docs/images/download-apk-beta16.svg)](https://github.com/edman01/radio-plus-open/releases/download/v0.16.1-community-beta16/RadioPlus-0.16.1-community-beta16.apk)

[Installation guide](docs/INSTALL.md) · [SHA-256 checksums](https://github.com/edman01/radio-plus-open/releases/download/v0.16.1-community-beta16/SHA256SUMS.txt) · [Known issues](docs/TESTING.md#known-issues)

If Android shows **“App not installed”**, check for a separate Google Play Protect message. [Troubleshoot installation and verify the APK](docs/TESTING.md#google-play-protect-blocks-the-apk-during-installation).

## Support Radio+

[Report a test result or request support](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml) with your model and firmware version.

If available, link to your exact firmware. You can also attach the factory radio APK and any separate radio service APK in a ZIP file (up to 25 MB). Only share files you can post publicly. [Device support details](docs/COMPATIBILITY.md#request-support).

Want to [build a theme](CONTRIBUTING.md#build-a-theme) for Radio+? You can start with a sketch or share a working design.

[Leave an optional tip on Ko-fi](https://ko-fi.com/edman01) · [Build from source](docs/BUILD.md)

## Report a bug

[Open a bug report](https://github.com/edman01/radio-plus-open/issues/new?labels=bug) and include your Radio+ version, your head unit model, and the steps to reproduce the problem.

If Radio+ closes on startup, open **Radio+ report** in the app list to [save the app’s own support log](docs/TESTING.md#radio-closes-on-startup-or-audio-cuts-out). If you use ADB, you can also share a short crash excerpt from the Android system log (`adb logcat`). Review both before sharing.

Spotted a translation mistake? [Suggest a correction](CONTRIBUTING.md#report-a-translation-error).

---

Radio+ is independent of Junsun. [MIT license](LICENSE) · [Privacy](docs/PRIVACY.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)
