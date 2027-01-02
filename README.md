# Radio+

Radio+ is a free, open-source FM/AM radio app for Android head units, built with the community. It uses your head unit’s built-in tuner, so you can listen without an internet connection.

I originally built Radio+ because I wanted a better radio experience on my Junsun V7. Since then, the project has grown with help from the community.

Everyone is welcome to contribute, whether by testing Radio+ on their own head unit, adding support for new devices, creating themes or sharing ideas for new features.

![Radio+ has three built-in themes. Classic shows stations in a row, Simple uses a carousel, and Split shows the station list beside the current station.](docs/images/radio-plus-three-themes-en.png)

[Check compatibility](#compatibility) · [Install or update](#install-or-update) · [What’s new in Beta 20](https://github.com/edman01/radio-plus-open/releases/tag/v0.16.1-community-beta20)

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
- Use custom station logos from your head unit or a USB drive, or [match and download them](docs/LOGOS.md#from-a-logo-repository) from a logo repository you add.<br>
  *For copyright reasons, the APK doesn’t include station logos or repositories, but you can [import your own](docs/LOGOS.md).*
- Hide the Android status and navigation bars with **Full screen**.
- Choose from [40 languages](docs/LOCALIZATION.md) or follow Android’s language setting.

## How it works

When you select a station, Radio+ uses the factory radio service to tune your head unit’s built-in FM/AM receiver and play the audio.

You can use Radio+ for everyday listening, but **keep the original radio app installed and enabled**. No internet connection, root access or firmware changes are needed.

[How the tuner works](docs/HOW_IT_WORKS.md)

## Compatibility

Radio+ requires **Android 8.1 or later**. Compatibility and available features depend on your head unit’s radio software, tuner, firmware and launcher. Two units sold under the same name can use different radio services.

**Tested and reported working**

- [Junsun V7](docs/COMPATIBILITY.md#tested-and-working) — FM playback and station switching with the steering-wheel buttons
- [Junsun V1 Pro (2 GB RAM)](https://www.reddit.com/r/Androidheadunits/comments/1wxcagw/comment/19tr7ja0pe90g/) — stations work (firmware unspecified)
- [Junsun V1 Plus (UIS8581A)](docs/COMPATIBILITY.md#junsun-v1-plus-ze) — the owner [confirmed FM and AM audio in Beta 18](https://github.com/edman01/radio-plus-open/issues/18#issuecomment-7836513317) on firmware `UIS8581_ZE_2026.03.17.12_6`.
- [Junsun V1 PRO.C (MT8163)](docs/COMPATIBILITY.md#owner-reports-on-other-units) — the owner [confirmed the startup fix](https://github.com/edman01/radio-plus-open/issues/6#issuecomment-7891140178) in a test build on firmware `AJ_2024.09.28.12_3_2424`.
- CMZX65-U1 — FM, tuning and favorites on [Reglink S6.02](https://github.com/edman01/radio-plus-open/issues/4#issuecomment-7066907001), playback and station switching on [S6.18](https://github.com/edman01/radio-plus-open/issues/4#issuecomment-7370474360)
- [Unbranded MT8163 (2 GB / 32 GB)](https://github.com/edman01/radio-plus-open/issues/1#issuecomment-6001729683) — automatic scanning

**Experimental support — work in progress**

We still need in-car tests to confirm that Radio+ works on [these head units and firmware versions](docs/COMPATIBILITY.md#experimental-support). [Share your test results](docs/COMPATIBILITY.md#report-your-results).

## An easy way to bring Radio+ to more head units

Is your head unit currently unsupported? Use AI tools such as **OpenAI Codex** or **Claude Code** to develop and test support for your own device. Share your improvements with the community so others can benefit too.

[![Add hardware support with AI](docs/images/add-hardware-support-with-ai.svg)](docs/AI_SUPPORT.md)

## Install or update

Set up Radio+ while parked.

- **First install** — Open the APK in the head unit’s file manager. In Radio+, open **Tuning** to find stations. Press and hold a station to add it to **Favorites**.
- **Update** — Install over your existing Community version to keep your stations, favorites, logos and settings.

[![Download Community Beta 20 APK](docs/images/download-apk-beta20.svg)](https://github.com/edman01/radio-plus-open/releases/download/v0.16.1-community-beta20/RadioPlus-0.16.1-community-beta20.apk)

[Installation guide](docs/INSTALL.md) · [Known issues](docs/TESTING.md#known-issues)

If Android shows **“App not installed”**, check for a separate Google Play Protect message. [Troubleshoot installation and verify the APK](docs/TESTING.md#google-play-protect-blocks-the-apk-during-installation).

## Support Radio+

[Report a test result or request support](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml) with your model and firmware version.

If available, link to your exact firmware. You can also attach the factory radio APK and any separate radio service APK in a ZIP file (up to 25 MB). Only share files you can post publicly. [Device support details](docs/COMPATIBILITY.md#request-support).

Want to [build a theme](CONTRIBUTING.md#build-a-theme) for Radio+? You can start with a sketch or share a working design.

[Build from source](docs/BUILD.md) · [Submit a pull request](CONTRIBUTING.md#before-you-submit-a-pull-request)

## Report a bug

[Open a bug report](https://github.com/edman01/radio-plus-open/issues/new?template=bug_report.yml) and include your Radio+ version, your head unit model, and the steps to reproduce the problem.

If Radio+ closes on startup, open **Radio+ report** in the app list to [save the app’s own support log](docs/TESTING.md#radio-closes-on-startup-or-audio-cuts-out). You can also [save an Android system log with ADB](docs/ADB_LOG.md) and share a short excerpt. Both logs are optional.

Spotted a translation mistake? [Suggest a correction](CONTRIBUTING.md#report-a-translation-error).

## Contributors

[edman01](https://github.com/edman01) created Radio+. [na-ji](https://github.com/na-ji) added [online station logos](https://github.com/edman01/radio-plus-open/pull/27).

[![View all Radio+ contributors](https://contrib.rocks/image?repo=edman01/radio-plus-open)](https://github.com/edman01/radio-plus-open/graphs/contributors)

---

Radio+ is independent of Junsun. [MIT license](LICENSE) · [Privacy](docs/PRIVACY.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)
