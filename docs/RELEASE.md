# Radio+ v0.16.1 – Community Beta 20

### Improvements
- Improved automatic scanning, RDS station names and physical button controls on Junsun V1 Plus.
- Improved startup reliability on ATOTO A5L.
- Improved RDS handling on FYT/SYU head units.

### New experimental support
- Junsun XTDA72SC-F EU – AJ 2026.10.16.18
- Junsun V1 Pro 8259P – UI02 V113
- Roadanvi 8667Q – UI01 V15
- Roadanvi 8259P – UI01 V13
- UIS8581A – ZA July, August and September 2025, ZE November 2025

Experimental support requires further testing on real head units. Please [report any issues on GitHub](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml).

---

# Radio+ v0.16.1 – Community Beta 19

- Improved Radio+ compatibility with the **Junsun V1 PRO.C** running firmware `AJ_2024.09.28.12_3_2424`.

---

# Radio+ v0.16.1 – Community Beta 18

- Added experimental support for the **Junsun V1 Plus (UIS8581A)** running firmware `UIS8581_ZE_2026.03.17.12_6`.

**Note:** FM/AM playback, station tuning, automatic scanning and RDS still need to be tested on a physical head unit.

---

# Radio+ v0.16.1 – Community Beta 17

- Improved startup and RDS handling for the experimental [Junsun V1 PRO.C](https://github.com/edman01/radio-plus-open/issues/6) profile with AutoRadio `V.1.0.2409121625`.
- Disabled experimental Alternative Frequencies (AF) controls in Radio+ for this specific Junsun firmware while we investigate reported startup crashes. AF support on other head units remains unchanged.

These changes still need to be tested on a physical Junsun V1 PRO.C.

---

# Radio+ v0.16.1 – Community Beta 16

- Added experimental FM tuning and automatic scanning for [DUDUOS 7862](COMPATIBILITY.md#duduos-7862) on firmware `261118` with MainServer `26.1113D`.
- Improved startup and RDS handling for the experimental [ATOTO A5L](https://github.com/edman01/radio-plus-open/issues/16) profile with AutoRadio `V.1.0.2504251037`.

Both changes still need testing in a car.

---

# Radio+ v0.16.1 – Community Beta 15

- Added experimental FM tuning for the [QF 7862S with TDA7708](COMPATIBILITY.md#qf-7862s). Keep the matching factory radio app (`com.android.fmradio.ext`) running in the background.
- Added experimental FM support for the [Junsun 10.6″](https://github.com/edman01/radio-plus-open/issues/14) with SYU MainServer `25.0613` and Radio `1.0` (build `25031409`).
- Added experimental automatic FM scanning for Junsun SYU and QF 7862S. Start with FM playing in the factory app.
- Added experimental support for the [ATOTO A5L](COMPATIBILITY.md#atoto-a5l) with AutoRadio `V.1.0.2504251037`.
- Fixed an issue on HCN radios where the previous station could start playing after a failed switch between FM and AM.

All three new profiles need testing in a car. Please check FM sound and station changes while parked. Try [automatic scanning](TESTING.md#automatic-fm-scan) on Junsun and QF, and RDS on Junsun.

---

# Radio+ v0.16.1 – Community Beta 14

## Experimental radio support

**These nine firmware versions still need testing on physical head units installed in cars.** Software tests cannot confirm reception, sound through the speakers, or automatic AF switching.

- **K4811 NWD** — `K4811_NWD_S212851-20261117_192459`, RadioService 2.3.0 with KernelService 2.6.3. MCU tuner type 0 only.
- **Junsun 8667Q UI02** — V22 (`20221029`), V28 (`20230302`) and V48 (`20231201`).
- **Junsun 8667Q UI05** — V36 (`20220825`) and V45 (`20230103`).
- **Junsun 8259P UI02** — V94 (`20230729`).
- **Junsun MT8163 AJ** — `20251011` with AutoRadio `V.1.0.2509191511` and `20260715` with AutoRadio `V.1.0.202606171039-mt8163-beta`.

K4811, 8667Q and 8259P support manual tuning. Automatic station scanning is unavailable on these versions.

## Alternative frequencies (AF)

- **Junsun V1 PRO.C / MT8163** — [AJ `2024.09.28.12_3_2424`](https://github.com/edman01/radio-plus-open/issues/6#issuecomment-7476569612) with AutoRadio `V.1.0.2409121625` gains experimental AF On and Off commands for the current FM session when the device allows them. Open **Settings → Radio → Alternative frequencies (AF)** on FM. The radio cannot report the current AF setting to Radio+. Use the factory radio to save your preference.

Install the APK over your existing Community version while parked. Keep the factory radio installed and enabled. Please [report your results](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml) with the exact firmware version and whether you heard audio through the speakers.
