# Radio+

Free, open-source FM/AM radio for Android head units. Tune local stations, arrange your favorites, and import your own station logos. Radio+ uses your car’s built-in tuner, not an internet stream.

[![Download Community Beta 6 APK](docs/images/download-apk.svg)](https://github.com/edman01/radio-plus-open/releases/download/v0.16.1-community-beta6/RadioPlus-0.16.1-community-beta6.apk)

[Check compatibility](#compatibility) · [Install or update](docs/INSTALL.md) · [Release notes](https://github.com/edman01/radio-plus-open/releases/tag/v0.16.1-community-beta6) · [Support & contribute](#support-radio)

![Radio+ station view on a dashboard, with the current station and a row of favorites](docs/images/radio-plus-head-unit-demo.png)

*AI-assisted illustration with fictional stations and logos. The APK does not include station logos; you can [import your own](docs/LOGOS.md).*

## Compatibility

You need **Android 8.1 or newer** and a supported factory radio. Keep the factory radio app installed and enabled. No root or firmware change is needed. Install and configure while parked.

**Tested in a car: Junsun V7.** FM playback and steering-wheel station switching were confirmed on firmware `MQ001_2025.12.29.16.58_6_6826_G`. The Beta 6 steering-wheel fix after restart still needs a car test.

On the newer V7 firmware `MQ001_2026.09.18.19.50`, the owner reported that dev36 worked; individual features were not all retested. [V7 hardware and test details](docs/COMPATIBILITY.md#tested-and-working).

**Experimental in Community Beta 6:** The same APK includes profiles for selected Reglink, Junsun V1, 825X, 8667Q, K4811, G5 and SPD / Junsun V9 Plus firmware. Check your exact version below. A match does not mean every feature works.

<details>
<summary>Check experimental models and firmware versions</summary>

- **Reglink** — S5.74, S6.02 and S6.18; requires matching factory radio apps and an external MCU tuner. A [tester reported](https://github.com/edman01/radio-plus-open/issues/4) FM audio and favorites on an earlier S6.02 build, but presets stopped responding after switching to AM and back. S6.18 reception is not yet confirmed.
- **Junsun V1 Pro C / MT8163** — AJ `2023.12.18.16_3` or AJ `2024.09.28.12_3_2424`. On the [September 2024 version](https://github.com/edman01/radio-plus-open/issues/6), reception and station discovery still need a car test.
- **Junsun V1 Pro / AC8259** — UI02 V115 `20240307`.
- **Junsun 825X Pro (8257p)** — UI02 V27 `20211201`.
- **Junsun / 8667Q** — UI02 V23 `20221121`.
- **K4811** — `K4811_NWD_S212851.20260507.044024`; MCU tuner type 0 only.
- **G5** — `G5_NWD_S212851.20260916.201422`; MCU tuner type 0 only.
- **SPD / Junsun V9 Plus** — `19449.2730.4FBC6B6.5CC38CB.20260130.191936`; requires the matching factory radio app and system framework.

See [which features are available on each profile](docs/EXPERIMENTAL.md). Do not install another unit’s firmware to try Radio+.

</details>

**Not sure which radio you have?** On the head unit, open **Android Settings → Apps → your factory Radio app → App info**. Look for its package name and version (for example, `com.hcn.autoradio` on the tested V7). [How to identify your radio](docs/COMPATIBILITY.md#identify-your-stock-radio) · [Find your firmware](docs/COMPATIBILITY.md#experimental-support) · [Request support for another model](docs/COMPATIBILITY.md#request-support).

## Support Radio+

**☕ [Leave a tip on Ko-fi](https://ko-fi.com/edman01)**

An optional tip helps maintain Radio+. The app is free to use.

**[Contribute code](CONTRIBUTING.md#before-a-pull-request)** — Add support for another head unit. Include the model, firmware, and what you tested. Codex or Claude Code can help you explore an existing integration.

**[Report a test result](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml)** — No coding needed. Tell us whether you could tune a station and hear it through the speakers. If someone [already reported your model and firmware](https://github.com/edman01/radio-plus-open/issues?q=is%3Aissue%20label%3Acompatibility), reply there.

## Using Radio+

- **Stations and favorites:** Open **Tuning** to find stations. Press and hold a station to rename it, reorder it, or change its logo.
- **Your own logos:** Hold a station, then choose **Change logo → Add custom logo from device…** and select a PNG or JPEG from the head unit or a USB drive.
- **Language:** Choose one of 12 languages in **Settings → General → Language**.

[Custom logo guide](docs/LOGOS.md) · [Known issues](docs/TESTING.md#known-issues) · [How the tuner works](docs/HOW_IT_WORKS.md) · [Build from source](docs/BUILD.md)

---

Independent project, not affiliated with Junsun or Škoda. [MIT license](LICENSE) · [Privacy](docs/PRIVACY.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)
