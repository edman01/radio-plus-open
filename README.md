# Radio+

Free, open-source FM/AM radio for Android head units. Tune local stations, arrange your favorites, and import your own station logos. Radio+ uses your car’s built-in tuner, not an internet stream.

[![Download Community Beta 6 APK](docs/images/download-apk.svg)](https://github.com/edman01/radio-plus-open/releases/download/v0.16.1-community-beta6/RadioPlus-0.16.1-community-beta6.apk)

[Check compatibility](#compatibility) · [Install or update](docs/INSTALL.md) · [Release notes](https://github.com/edman01/radio-plus-open/releases/tag/v0.16.1-community-beta6) · [Support & contribute](#support-radio)

## Compatibility

You need **Android 8.1 or newer** and a supported factory radio. Keep the factory radio app installed and enabled. No root or firmware change is needed. Install and configure while parked.

| Head unit | What we know |
| --- | --- |
| **Junsun V7** | FM playback and steering-wheel station switching were confirmed on the original tested firmware. The Beta 6 change for buttons after restart still needs a car test. |
| **Reglink S6.02** | Owners [reported FM audio and favorites](https://github.com/edman01/radio-plus-open/issues/4) on an earlier tester. AM behavior varies. |
| **Reglink S6.18 · Junsun V1 PRO.C (Sept 2024)** | Beta 6 recognizes the reported factory radio versions. We’re waiting for [S6.18](https://github.com/edman01/radio-plus-open/issues/4) and [V1 PRO.C](https://github.com/edman01/radio-plus-open/issues/6) owners to confirm reception. |

**Another model?** [Find your exact firmware in the compatibility guide](docs/COMPATIBILITY.md) or [request support for a new unit](docs/COMPATIBILITY.md#request-support). A matching model name alone doesn’t guarantee support.

## Support Radio+

**☕ [Leave a tip on Ko-fi](https://ko-fi.com/edman01)**

An optional tip helps maintain Radio+. The app is free to use.

**[Contribute code](CONTRIBUTING.md#before-a-pull-request)** — Add support for another head unit. Include the model, firmware, and what you tested. Codex or Claude Code can help you explore an existing integration.

**[Report a test result](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml)** — No coding needed. Tell us whether you could tune a station and hear it through the speakers. If someone [already reported your model and firmware](https://github.com/edman01/radio-plus-open/issues?q=is%3Aissue%20label%3Acompatibility), reply there.

## Using Radio+

Open **Tuning** to find stations. Press and hold a station to rename it, reorder it, or change its logo. The interface supports 12 languages.

[Custom logo guide](docs/LOGOS.md) · [Known issues](docs/TESTING.md#known-issues) · [How the tuner works](docs/HOW_IT_WORKS.md) · [Build from source](docs/BUILD.md)

<details>
<summary>Preview the radio interface</summary>

![Illustration of the Radio+ station view on a car head unit](docs/images/radio-plus-head-unit-demo.png)

AI-assisted illustration with fictional stations and logos. Station logos are not included in the APK.

</details>

---

Independent project, not affiliated with Junsun or Škoda. [MIT license](LICENSE) · [Privacy](docs/PRIVACY.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)
