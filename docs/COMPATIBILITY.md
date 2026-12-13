# Compatibility

Radio+ has been tested on the **Junsun V7**.
Compatibility with other head units depends on their stock radio software and firmware.
Keep the original radio app installed and enabled; no firmware changes are needed.

## After a firmware update

Open Radio+ once while your current firmware is supported. Radio+ stores the
signing certificate fingerprint and a digest of the installed radio code and
assets locally. It can reuse a known profile after a resource-only update if
the package, signer and payload still match. The September 2026 Junsun V7
fingerprint is also included for fresh installs. NWD and Reglink still require
matching companion packages, and SPD still requires its verified framework.

Changes to radio code, system services or the tuner can still require a new
compatibility check. If Radio+ cannot recognize the radio, it shows a notice
once per installation. Close it with **×**. You can find the information again
under **Settings → General → About app** and report your model and firmware on GitHub.

## Tested and working

**Junsun V7 / Android 13 (API 33)** — radio playback and next/previous
steering-wheel controls confirmed on the original tested firmware
`MQ001_2025.12.29.16.58_6_6826_G`.
The [original V7 test](https://github.com/edman01/radio-plus-open/issues/2) predates Beta 8.

Community Beta 5 added support for Junsun V7 firmware `MQ001_2026.09.18.19.50`
with factory radio `com.hcn.autoradio` version `V.1.0.202609181544-mt8768-beta`.
If the wheel skips a station, [compare it with the on-screen arrow](TESTING.md#junsun-v7-steering-wheel-next-skips-stations).

<details>
<summary>Maintainer’s original Junsun V7: hardware and firmware</summary>

| Detail | Reported value |
| --- | --- |
| Board / chipset | `tb8768p1_64_bsp` / MediaTek MT8768V/CX (reported as MT6765) |
| Memory / storage / display | 6 GB / 128 GB / 1280 × 720 |
| Original firmware | `MQ001_2025.12.29.16.58_6_6826_G` |
| Original MCU | `MQ001-25.08.01_499` |
| Android | Android 13 / API 33 in diagnostics; the OEM settings display Android 15. |

</details>

### Owner reports on other units

| Head unit and firmware | What the owner confirmed |
| --- | --- |
| Reglink S6.02 | [FM, tuning and favorites worked](https://github.com/edman01/radio-plus-open/issues/4#issuecomment-7066907001). On that build, presets stopped responding after switching to AM and back. |
| Reglink S6.18 | [Radio playback and station switching worked again](https://github.com/edman01/radio-plus-open/issues/4#issuecomment-7370474360) with the issue #4 test build. |
| Junsun V1 PRO.C / MT8163, AJ `2024.09.28.12_3_2424` | [The owner confirmed that stations worked](https://github.com/edman01/radio-plus-open/issues/6#issuecomment-7476569612); automatic scanning and AF were not separately confirmed. |
| Unbranded MT8163, 2 GB / 32 GB | [Automatic scanning worked after a firmware update](https://github.com/edman01/radio-plus-open/issues/1#issuecomment-6001729683) to `AJ_2026.07.15.20_3_2224`. Radio+ version not specified. |

These reports cover individual features on earlier builds.

### Identify your stock radio

Open Android **Settings → Apps**, show system apps if needed, select the factory
radio and open **App info**. Look for its package identifier and version, not
just the display name “Radio”. On the tested Junsun V7, the package is
`com.hcn.autoradio`; other platforms use different packages. If your firmware
hides the identifier, an installed app-info tool can show it. With an already
authorized ADB connection, `adb shell pm list packages com.hcn.autoradio` can
check for the HCN package. Leave the factory app installed and enabled.

## Experimental support

**Experimental support — hardware results vary by firmware and tuner.**
Included in [Community Beta 9](https://github.com/edman01/radio-plus-open/releases/tag/v0.16.1-community-beta9).
Read the [profile limitations and installation notes](EXPERIMENTAL.md) before trying them.

| Head unit / platform | Firmware version | Stock radio package |
| --- | --- | --- |
| Junsun V1 Pro C / MT8163 | AJ `2023.12.18.16_3` | `com.hcn.autoradio` |
| Junsun V1 PRO.C / MT8163 | AJ `2024.09.28.12_3_2424` | `com.hcn.autoradio` |
| Reglink (stock-assisted, external MCU only) | Matched S5.74, S6.02 or S6.18 package set | `com.reglink.services` + both stock radio packages; [setup and limits](EXPERIMENTAL.md#reglink-device-test-preview--s574-s602-and-s618) |
| Junsun V1 Pro / AC8259 | UI02 V115 `20240307` | `com.ts.MainUI` |
| Junsun 825X Pro (reported as 8257p) | UI02 V27 `20211201` | `com.ts.MainUI` |
| Junsun / 8667Q | UI02 V23 `20221121` | `com.ts.MainUI` |
| K4811, MCU tuner type 0 only | `K4811_NWD_S212851.20260507.044024`, RadioService 2.3.0 + KernelService 2.5.0 | `com.nwd.radio.service` + `com.nwd.kernel` |
| HIZPO/ASSURET QS8, MCU tuner type 0 only | [RadioService 2.3.5 + KernelService 2.5.5](#hizpoassuret-qs8-issue-3) | `com.nwd.radio.service` + `com.nwd.kernel` |
| G5, MCU tuner type 0 only | `G5_NWD_S212851.20260916.201422`, RadioService 2.4.2 + KernelService 2.6.2 | `com.nwd.radio.service` + `com.nwd.kernel` |
| SPD / Junsun V9 Plus profile | `19449.2730.4FBC6B6.5CC38CB.20260130.191936`, matching stock app and system framework | `com.spd.radio` |

Support currently covers the inspected stock radio apps from these firmware versions.
Radio+ recognizes the V1 PRO.C / MT8163 stock radio
`V.1.0.2409121625` (AJ `2024.09.28.12_3_2424`, [issue #6](https://github.com/edman01/radio-plus-open/issues/6)).
It uses the legacy 25-method HCN profile; see the [owner's test results](#owner-reports-on-other-units).
Other versions may not be recognized. A matching model or package name alone
does not guarantee compatibility.

The [AJ002-OB / XTDA72C report](https://github.com/edman01/radio-plus-open/issues/5#issuecomment-7422124414)
mentions MT8163 and AJ `2023.12.18.16_3_2224`. Its radio APK and operation
remain unconfirmed. On verified HCN radios the code after Beta 9 can read
presets independently of optional RDS fields and event callbacks.
An [exported support log](TESTING.md#radio-closes-on-startup-or-audio-cuts-out)
can help identify the installed HCN APK without sharing the APK itself.

Automatic scanning and LOCAL/DX controls are not yet available on the AC8259,
825X and 8667Q versions. Manual tuning and Radio+'s own favorites are implemented;
audio playback, pause/resume and physical steering buttons still need device testing.
Use Experimental 2 (`0.16.1-dev29`) or newer: Experimental 1 had an incorrect
TS tuning parameter. See the [changes and remaining limitations](EXPERIMENTAL.md).

The K4811 profile is a touch-control test, **not full V7-equivalent
support**. Radio+ wheel integration is unavailable; native buttons may still
operate the stock tuner. K4811 MCU automatic scan, station seek and preset preview
are unavailable. AM needs a valid device grid. K4811 starts from Android audio or
the current radio source, not Bluetooth/other dedicated hardware sources.
Read the [complete limitations](EXPERIMENTAL.md#k4811-limitations) before installing.

### G5 development profile

The G5 profile requires the inspected
`G5_NWD_S212851.20260916.201422` RadioService **2.4.2** + KernelService **2.6.2**
pair, **MCU / runtime tuner type 0 only**. Manual FM, conditional AM, Radio+ stations/favorites, LOCAL/DX and
source-based play/pause have synthetic contract tests, not physical device confirmation.
ARM/Allwinner and other runtime types remain disabled.

G5 has the same touch-control limitations as K4811 MCU. Native steering controls
remain with the stock firmware, not Radio+'s favorites order. A Hizpo/Asuret QS
name or the `com.nwd.radio` UI package alone does not establish this exact profile.
See [G5 scope and limitations](EXPERIMENTAL.md#development-build-0161-dev33--g5-mcu).

### SPD / Junsun V9 Plus development profile

The SPD profile is limited to firmware
`19449.2730.4FBC6B6.5CC38CB.20260130.191936`, with the inspected `com.spd.radio`
and matching system framework. Manual FM/AM and source-owned play/pause are
experimental, not confirmed on hardware. Automatic scan, station seek and
Radio+ steering-wheel navigation are unavailable.
See [functions, limits and OpenRadioFM source credit](EXPERIMENTAL.md#development-build-0161-dev34--spd--junsun-v9-plus).

### HIZPO/ASSURET QS8 (issue #3)

**New experimental profile in Community Beta 7.** The
[QS8 report](https://github.com/edman01/radio-plus-open/issues/3) identifies
`K4811_NWD_S212851.20260507.044024`, but the reporter's installed services
are **RadioService 2.3.5 + KernelService 2.5.5**, not the earlier K4811 pair.
Radio+ checks both exact APKs and reads the tuner type before sending commands.
Only MCU type **0** is enabled. Keep the original services installed.

Try manual tuning to a known FM station while parked; check both the frequency
and audible playback. Automatic scan/seek and Radio+ steering controls are not
implemented for this profile. If the diagnostic reports another tuner type,
report that number rather than replacing the factory apps. Physical operation
on the reporter's QS8 has not yet been confirmed.

## Under investigation

- Xtrons IAP12CTS / IA series
- ATOTO A7 / HN7
- Junsun V3 Pro / MT8768
- NWD / K2401 Allwinner: RadioService 2.2.2 + KernelService 2.2.6
- Other NWD service versions, K4811/G5 tuner types 1/2/3, and Hizpo / `com.nwd.radio` variants outside the exact pairs above

Support has not been enabled for these models or variants. Original radio APKs,
matching firmware or further device evidence may be needed to continue.
Do not install another model's firmware to try Radio+.

The inspected NWD firmware directs wheel keys to the stock radio's station search;
Radio+ does not substitute its own next/previous list navigation on that route.
The enabled functions have synthetic protocol tests, not physical hardware verification.
See [experimental support](EXPERIMENTAL.md).
The visible `com.nwd.radio` package name alone is insufficient to identify a
compatible service pair, firmware or tuner implementation.

## Request support

Open a compatibility report with your head unit’s make, model, and firmware build
number. If possible, include an official download link for that exact firmware.
Otherwise, the starting point is the factory radio app’s APK and the matching
radio service APK if it is packaged separately. Some units also need the tuner
or audio service APK from the same firmware. List the packages you can provide
in the report and arrange to share the files separately. Do not attach manufacturer
APKs, firmware, or device dumps to a public issue.

## Report your results

[Report compatibility](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml)
with your head unit model, firmware, Radio+ version, stock radio package/version,
and what works or does not. In Beta 9 the detected radio is shown under
**Settings → General → Troubleshooting → Radio information**.
Do not include device identifiers or account information.

[Back to Radio+](../README.md)
