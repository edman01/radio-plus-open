# Compatibility

Check your head unit’s model, firmware and factory radio service against the lists below.
**Keep the original radio app installed and enabled.** No firmware changes are needed.

[Physical test results](#tested-and-working) · [Experimental support](#experimental-support) · [Request support](#request-support)

## Tested and working

These reports cover individual features on specific units and earlier builds.
Other features and firmware versions may still need testing.

**Junsun V7 / Android 13 (API 33)** — FM playback works, and you can switch
stations with the Next and Previous buttons on the steering wheel.
[Tested on firmware `MQ001_2025.12.29.16.58_6_6826_G`](https://github.com/edman01/radio-plus-open/issues/2).

Community Beta 5 added support for Junsun V7 firmware `MQ001_2026.09.18.19.50`
with factory radio `com.hcn.autoradio` version `V.1.0.202609181544-mt8768-beta`.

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
| Junsun V1 Pro, 2 GB RAM | [Stations worked](https://www.reddit.com/r/Androidheadunits/comments/1wxcagw/comment/19tr7ja0pe90g/). The owner didn’t specify the firmware or chipset. |
| [Junsun V1 Plus / UIS8581A](#junsun-v1-plus-ze), `UIS8581_ZE_2026.03.17.12_6` | [FM and AM played in Beta 18](https://github.com/edman01/radio-plus-open/issues/18#issuecomment-7836513317). The scan indicator stayed on, physical buttons sometimes selected the wrong station and RDS names were missing. |
| Junsun V1 PRO.C / MT8163, AJ `2024.09.28.12_3_2424` | [Stations worked](https://github.com/edman01/radio-plus-open/issues/6#issuecomment-7476569612). The owner [confirmed the startup fix in PRO.C Test 1 with AF](https://github.com/edman01/radio-plus-open/issues/6#issuecomment-7891140178). Automatic scanning still needs confirmation. |
| CMZX65-U1, Reglink S6.02 | [FM, tuning and favorites worked](https://github.com/edman01/radio-plus-open/issues/4#issuecomment-7066907001). On that build, presets stopped responding after switching to AM and back. |
| CMZX65-U1, Reglink S6.18 | [Playback and station switching worked, including the AGAMA launcher arrows](https://github.com/edman01/radio-plus-open/issues/4#issuecomment-7370474360). |
| Unbranded MT8163, 2 GB / 32 GB, AJ `2026.07.15.20_3_2224` | [Automatic scanning worked after a firmware update](https://github.com/edman01/radio-plus-open/issues/1#issuecomment-6001729683). |

The September 2024 V1 PRO.C uses `com.hcn.autoradio` version `V.1.0.2409121625`
with the older 25-method HCN interface. Community Beta 19 includes the
[startup fix](TESTING.md#junsun-v1-proc-startup) for this factory APK.
[AF controls](HOW_IT_WORKS.md#alternative-frequencies-af) are experimental
and apply to the current FM session. Automatic frequency switching still
needs confirmation. The [steering wheel buttons may skip favorites](TESTING.md#junsun-v1-proc-steering-wheel-buttons-may-skip-favorites).

The CMZX65-U1 reports apply to units with a supported external tuner.
Reglink requires matching versions of `com.reglink.services`,
`com.reglink.apps.radio` and `com.reglink.apps.mtkradio` from the same
firmware. [Reglink setup and limits](EXPERIMENTAL.md#reglink-device-test-preview--s574-s602-and-s618).

### Identify your stock radio

Open Android **Settings → Apps**, show system apps if needed, select the factory
radio and open **App info**. Look for its package identifier and version, not
just the display name “Radio”. On the tested Junsun V7, the package is
`com.hcn.autoradio`; other platforms use different packages. If your firmware
hides the identifier, an installed app-info tool can show it. With an already
authorized ADB connection, `adb shell pm list packages com.hcn.autoradio` can
check for the HCN package. Leave the factory app installed and enabled.

## Experimental support

[Community Beta 20](https://github.com/edman01/radio-plus-open/releases/tag/v0.16.1-community-beta20)
adds [eight firmware versions](#new-in-community-beta-20) and updates
[Junsun V1 Plus ZE](#junsun-v1-plus-ze) support. It also includes
[DUDUOS 7862](#duduos-7862), [ATOTO A5L](#atoto-a5l), [Junsun 10.6″](#junsun-106-inch),
[QF 7862S](#qf-7862s) and the [nine firmware versions added in Beta 14](#new-in-community-beta-14).
Check the [owner reports](#owner-reports-on-other-units) for results on earlier builds.
See [setup instructions and feature limits](EXPERIMENTAL.md) before testing.

| Head unit / platform | Firmware version | Stock radio package |
| --- | --- | --- |
| Junsun V1 PRO.C / MT8163 | AJ `2023.12.18.16_3` | `com.hcn.autoradio` |
| Reglink, external MCU only | S5.74 | `com.reglink.services` and [both stock radio packages](EXPERIMENTAL.md#reglink-device-test-preview--s574-s602-and-s618) |
| Junsun V1 Pro / AC8259 | UI02 V115 `20240307` | `com.ts.MainUI` |
| Junsun 825X Pro (reported as 8257p) | UI02 V27 `20211201` | `com.ts.MainUI` |
| Junsun / 8667Q | UI02 V23 `20221121` | `com.ts.MainUI` |
| K4811, MCU tuner type 0 only | `K4811_NWD_S212851.20260507.044024`, RadioService 2.3.0 + KernelService 2.5.0 | `com.nwd.radio.service` + `com.nwd.kernel` |
| HIZPO/ASSURET QS8, MCU tuner type 0 only | [RadioService 2.3.5 + KernelService 2.5.5](#hizpoassuret-qs8-issue-3) | `com.nwd.radio.service` + `com.nwd.kernel` |
| G5, MCU tuner type 0 only | `G5_NWD_S212851.20260916.201422`, RadioService 2.4.2 + KernelService 2.6.2 | `com.nwd.radio.service` + `com.nwd.kernel` |
| SPD / Junsun V9 Plus profile | `19449.2730.4FBC6B6.5CC38CB.20260130.191936`, matching stock app and system framework | `com.spd.radio` |

For the September 2024 V1 PRO.C and Reglink S6.02 or S6.18, see the
[owner reports](#owner-reports-on-other-units).

The [AJ002-OB / XTDA72C report](https://github.com/edman01/radio-plus-open/issues/5#issuecomment-7422124414)
mentions MT8163 and AJ `2023.12.18.16_3_2224`. Its radio APK and operation
remain unconfirmed. On recognized HCN profiles, Beta 14 can read
presets independently of optional RDS fields and event callbacks.
An [exported support log](TESTING.md#radio-closes-on-startup-or-audio-cuts-out)
can help identify the installed HCN APK without sharing the APK itself.

The AC8259, 825X, 8259P and 8667Q versions support manual tuning and Radio+
favorites. Automatic scanning and LOCAL/DX controls are unavailable. Audio
playback, pause/resume and steering wheel buttons still need device testing.
See the [TS profile limitations](EXPERIMENTAL.md#other-experimental-profiles).

The K4811 profile is a touch-control test, **not full V7-equivalent
support**. Radio+ wheel integration is unavailable; native buttons may still
operate the stock tuner. K4811 MCU automatic scan, station seek and preset preview
are unavailable. AM needs a valid device grid. K4811 starts from Android audio or
the current radio source, not Bluetooth/other dedicated hardware sources.
Read the [complete limitations](EXPERIMENTAL.md#k4811-limitations) before installing.

### New in Community Beta 20

Radio+ checks the installed factory APK against the files inspected for each
firmware below. The model name and version number alone cannot confirm a match.
All eight versions still need testing on physical head units.

| Head unit / platform | Firmware inspected | Factory radio |
| --- | --- | --- |
| [Junsun XTDA72SC-F EU](https://github.com/edman01/radio-plus-open/issues/12) / MT8163 | `AJ_2026.10.16.18_3_2424` | AutoRadio `V.1.0.202609152111-mt8163-beta` |
| Junsun V1 Pro / 8259P | UI02 V113 `20231122` | MainUI |
| Roadanvi HB-F10-HD-Pro-4 / 8667Q | UI01 V15 `20231130` | MainUI |
| Roadanvi HB-F10-HD-4 / 8259P | UI01 V13 `20231212` | MainUI |
| UIS8581A | `ZA_2025.07.25.10` | AutoRadio `V.1.0.2507241042` |
| UIS8581A | `ZA_2025.08.25.14` | AutoRadio `V.1.0.2508051140` |
| UIS8581A | `ZA_2025.09.03.10` | AutoRadio `V.1.0.2508051140` |
| UIS8581A | `ZE_2025.11.12.10` | AutoRadio `V.1.0.2511061418` |

- **XTDA72SC-F EU** uses the newer HCN interface. AF controls depend on the
  factory service reporting RDS support. Automatic AF handover needs a road test.
- **MainUI** (`com.ts.MainUI`) supports manual tuning and Radio+ favorites.
  Automatic scanning and LOCAL/DX are unavailable.
- **UIS8581A** uses the older 25-method AutoRadio interface (`com.hcn.autoradio`)
  on these four versions. August and September share the same APK. AF stays
  in the factory app. See [how scanning works](EXPERIMENTAL.md#uis8581a-scanning).

### New in Community Beta 14

Recognition requires a matching factory APK or service pair.
Radio reception, audible playback and steering controls still need tests on
each physical head unit.

| Platform | Firmware inspected | Radio interface and limits |
| --- | --- | --- |
| K4811 | `K4811_NWD_S212851-20261117_192459` | RadioService 2.3.0 + KernelService 2.6.3, [MCU type 0 only](EXPERIMENTAL.md#k4811-limitations) |
| Junsun 8667Q UI02 | V22 `20221029`, V28 `20230302`, V48 `20231201` | MainUI, manual tuning only |
| Junsun 8667Q UI05 | V36 `20220825`, V45 `20230103` | MainUI, manual tuning only |
| Junsun 8259P UI02 | V94 `20230729` | MainUI, manual tuning only |
| Junsun MT8163 AJ | `20251011` with AutoRadio `V.1.0.2509191511` | Older 25-method HCN interface |
| Junsun MT8163 AJ | `20260715` with AutoRadio `V.1.0.202606171039-mt8163-beta` | Updated HCN interface, AF controls when the service reports RDS support |

The MainUI profiles share the [TS limits](EXPERIMENTAL.md#other-experimental-profiles).
The two AJ radio apps use different command numbers. For October 2026,
see [Beta 20](#new-in-community-beta-20). Unlisted AJ versions need a separate APK check.

### Junsun V1 Plus ZE

Community Beta 18 recognizes the `com.hcn.autoradio` APK from the UIS8581A
firmware `UIS8581_ZE_2026.03.17.12_6`.
The installed AutoRadio APK must match the inspected file exactly. Other
head units sold as V1 Plus can use different radio services.

| AutoRadio version | APK SHA-256 |
| --- | --- |
| `V.1.0.2512171412` | `a79036a1722cda179228e56fc563682ebed9773ef883654e2d8273f3f10d3019` |

Radio+ manages its own favorites and leaves AF to the factory app.
The owner [confirmed FM and AM playback in Beta 18](#owner-reports-on-other-units).
Beta 20 changes how Radio+ finishes a scan, reads RDS names and handles physical
station buttons. [Check these changes on the head unit](TESTING.md#junsun-v1-plus-ze-checks).

### ATOTO A5L

**Experimental since Community Beta 15.**
Radio+ recognizes the factory radio APK from the [Android 9 A5L report](https://www.reddit.com/r/Androidheadunits/comments/1ykti9c/comment/19u673wivj55u/)
(`com.hcn.autoradio` version `V.1.0.2504251037`). It uses the 25-method HCN
interface. Other A5L firmware versions may use a different radio service.

After the [A5LTYB7T startup report](https://github.com/edman01/radio-plus-open/issues/16),
Beta 20 skips the silent audio track and a second playback request at startup
on this AutoRadio version.
[In-car checks](TESTING.md#atoto-a5l-checks) are still needed to confirm whether
Radio+ stays open and plays FM on this unit.

### DUDUOS 7862

**Experimental in Community Beta 16.** FM tuning and automatic scanning target DUDU5 and DUDU6
with [DUDUOS 3.8, update `261118`](https://forum.dudu-auto.com/d/4540-duduos-38-official-release-is-now-rolling-out)
(`DUDU7862_2611181128_2611061519`). Radio+ checks the exact files for MainServer
(`com.syu.ms`, `26.1113D`), Radio (`com.syu.radio`, `1.001009`) and CarFM
(`com.syu.music`, `2.004036`). Keep all three installed and enabled.

The radio shortcut opens CarFM. Radio+ needs to read tuner type 1, 3 or 4.
Types 3 and 4 may need CarFM running in the background. AF controls require
type 1 with RDS enabled and a reported AF state. [In-car checks](TESTING.md#duduos-fm-checks)
are still pending.

### Junsun 10.6-inch

**Experimental since Community Beta 15.** The [reported unit](https://github.com/edman01/radio-plus-open/issues/14)
runs `2025.06.13 14:00:17 NOR_825_F25_GB23K64P32_Ver:1.0`.
Radio+ checks both factory APKs against the files supplied for this unit.
Keep SYU MainServer (`com.syu.ms`, 25.0613) and Radio (`com.syu.radio`,
1.0, build 25031409) installed and enabled. Other versions with the same
display name may differ.

Try manual FM tuning and saved stations in the current FM bank. On tuner
types 3 and 4, Radio+ can offer to open the factory radio at the requested
frequency if the tuner does not confirm the change. The factory app may
need to stay open in the background. With FM playing, tuner types 1, 3 and 4
can also try [experimental automatic FM scanning](TESTING.md#automatic-fm-scan).
If the service rejects a request for station names or RadioText, Beta 20
retries that request once. An empty field alone does not trigger a retry.
[Check playback, tuning and RDS in the car](TESTING.md#junsun-fm-checks).

### QF 7862S

**Experimental since Community Beta 15.** The [owner](https://www.reddit.com/r/Androidheadunits/comments/1wxcagw/comment/19u62uqnte90l/)
reported a 7862S head unit with a TDA7708 tuner. The firmware version is unknown.
The supplied `Radio.apk` (`com.android.fmradio.ext`) has no version name.
Radio+ checks its full SHA-256 fingerprint before enabling control.

`a24ee7a764f0c36df14f36b048dd97afe267d5c9ea21b5cec87366308d60bda7`

Keep the factory radio running in the background. It controls the tuner and audio.
Radio+ can request FM stations from 87.5 to 108.0 MHz in 0.1 MHz steps and
display 0.05 MHz steps reported by the radio. A saved name can appear in place
of the frequency. With FM playing, try the
[experimental automatic FM scan](TESTING.md#automatic-fm-scan).
Live RDS, AF, AM and steering wheel
controls are unavailable in this profile. Use the factory app to pause playback.

[Check tuning and speaker audio in the car](TESTING.md#qf-fm-checks).

### iMotor GKL089 development profile

**Experimental.** This profile covers the RK3326 head unit that reports model
`auto_rk_t20`, Android 11 and build `RD2A.211001.002.V1.09.01-20250907`.
It is sold under the **Hikity** and **Podofo** brands. Other units from these brands
can use different radio software.

Radio+ checks the exact factory radio APK (`com.imotor.fmam`, 1.0) and the
firmware's `com.imotor.framework.jar` and `com.imotor.services.jar`. It also
requires a tuner that reports FM without AM.

Radio+ supports FM tuning, favorites, RDS station names, station seek and automatic
scanning that leaves the factory presets unchanged. It holds Android media focus while
playing, so Next and Previous follow the selected Radio+ list. AM, LOCAL/DX,
RadioText and AF controls are unavailable.

After a scan, Radio+ visits each unnamed station to collect its RDS name. This can take
several minutes. Tap the scan indicator to stop and keep the stations found so far.

Tuning, automatic scanning and station names worked on the owner's unit. Steering wheel
buttons, calls, switching between audio apps and sleep/wake still need
[in-car checks](TESTING.md#imotor-fm-checks).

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

The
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
- Other NWD service combinations, K4811/G5 tuner types 1/2/3, and Hizpo / `com.nwd.radio` variants outside the exact pairs above

Support has not been enabled for these models or variants. Original radio APKs,
matching firmware or further device evidence may be needed to continue.
Do not install another model's firmware to try Radio+.

The inspected NWD firmware directs wheel keys to the stock radio's station search;
Radio+ does not substitute its own next/previous list navigation on that route.
The enabled functions have synthetic protocol tests, not physical hardware verification.
See [experimental support](EXPERIMENTAL.md).
The visible `com.nwd.radio` package name alone is insufficient to identify a
compatible service pair, firmware or tuner implementation.

## After a firmware update

The [Junsun V1 Plus ZE](#junsun-v1-plus-ze) profile requires an exact APK
match even after a resource-only update.

For profiles that support resource-only updates, open Radio+ once while
your current firmware is supported. Radio+ stores the
signing certificate fingerprint and a digest of the installed radio code and
assets locally. It can reuse a known profile after a resource-only update if
the package, signer and payload still match. The September 2026 Junsun V7
fingerprint is also included for fresh installs. NWD and Reglink still require
matching companion packages, and SPD still requires its verified framework.

Changes to radio code, system services or the tuner can still require a new
compatibility check. If Radio+ cannot recognize the radio, it shows a notice
once per installation. Close it with **×**. You can find the information again
under **Settings → General → About app** and report your model and firmware on GitHub.

## Request support

[Open a compatibility report](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml)
with your head unit’s make, model and firmware build number. If available,
link to the manufacturer’s download page for that exact firmware.

You can also attach the factory radio app APK. If the radio service runs in
a separate app, include its APK from the same firmware. Some units also need
a matching tuner or audio service APK. Only share files you can post publicly.
Put the APKs in a ZIP file (up to 25 MB). Keep firmware files and device
dumps out of public issues.

## Report your results

[Report compatibility](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml)
with your head unit model, firmware, Radio+ version, stock radio package/version,
and what works or does not. Find the detected radio under
**Settings → General → Troubleshooting → Radio information**.
Do not include device identifiers or account information.

[Back to Radio+](../README.md)
