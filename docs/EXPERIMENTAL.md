# Experimental APK builds

Community Beta 18 adds experimental support for the
[Junsun V1 Plus (UIS8581A)](COMPATIBILITY.md#junsun-v1-plus-ze) running
`UIS8581_ZE_2026.03.17.12_6` with the matching AutoRadio APK.
[Check playback, tuning, scanning and RDS on the head unit](TESTING.md#junsun-v1-plus-ze-checks).

It retains the Beta 17 startup and RDS changes for the
[Junsun V1 PRO.C](COMPATIBILITY.md#owner-reports-on-other-units) with AutoRadio
`V.1.0.2409121625`. Radio+ leaves AF to the factory app on this firmware.
These changes still need [testing on a physical unit](TESTING.md#junsun-v1-proc-startup).

Community Beta 18 retains experimental FM tuning and automatic scanning for
[DUDUOS 7862](COMPATIBILITY.md#duduos-7862) with the matching MainServer,
Radio and CarFM apps from firmware `261118`. It also retains the Beta 16 changes
for [ATOTO A5L](COMPATIBILITY.md#atoto-a5l) with AutoRadio `V.1.0.2504251037`.
Both profiles still need [in-car testing](TESTING.md#testing-another-head-unit).

Experimental support for [Junsun 10.6″ with SYU MainServer 25.0613](COMPATIBILITY.md#junsun-106-inch)
and [QF 7862S with the matching factory FM app](COMPATIBILITY.md#qf-7862s) continues.
Keep the original radio app and its services installed and enabled.

## Current download — Community Beta 18

[Download Community Beta 18](https://github.com/edman01/radio-plus-open/releases/tag/v0.16.1-community-beta18).
It includes the [nine experimental firmware versions added in Beta 14](COMPATIBILITY.md#new-in-community-beta-14)
and retains the earlier HCN, TS, Reglink, K4811, QS8, G5 and SPD profiles.
See [physical test results](COMPATIBILITY.md#tested-and-working) for the V7,
Reglink S6.02/S6.18 and September 2024 V1 PRO.C. These reports predate Beta 8.

- APK: `RadioPlus-0.16.1-community-beta18.apk`, without bundled station logos.
- Installed version `0.16.1-community-beta18` (version code `146`).
- Package: `fi.radioplus.app.play`; Android 8.1+ and a recognized stock backend required.
- Install directly over Community Betas 2–17 without uninstalling.

See [compatibility](COMPATIBILITY.md) for details on individual profiles.
The older Experimental 3 download is retained [below](#download) for reference;
it does not include G5 or SPD support.

## Reglink device-test preview — S5.74, S6.02 and S6.18

The [S6.18 update reported in issue #4](https://github.com/edman01/radio-plus-open/issues/4#issuecomment-7353639909)
replaced all three factory APKs. The S6.18 tester recognizes that exact set;
mixed versions, the onboard tuner and an unverified audio route remain blocked.
It uses the same inspected external 4754 tuning and stock-owned audio contract as S6.02.
Start FM in the factory app, press Home, then open Radio+. Check audible FM tuning,
scan, and recall from Favorites before trying AM/FM while parked at low volume.
The [S6.18 owner](https://github.com/edman01/radio-plus-open/issues/4#issuecomment-7370474360)
confirmed radio playback and station switching; recovery after a call was not confirmed.

To reproduce the tester: `gradle -I tools/reglink-s618.gradle -PreglinkStockAssisted=true :app:assemblePlayRelease`.

**Included in Community Beta 18. Disabled in default source builds.** See the opt-in build command in
[BUILD.md](BUILD.md#reglink-device-test-build).

For **Experimental Test Build 6** use `-PexperimentalTestBuild6=true`. Its
logo-free APK reports `0.16.1-experimental-testbuild6-play` (version code 106)
in **Settings → General → About Radio+**. It includes the FM/AM, AGAMA and
optional steering-wheel changes below. This is a hardware test build, not a
new community beta; the wheel still needs confirmation on the target unit.

This stock-assisted experiment requires the exact inspected combination of
`com.reglink.services`, `com.reglink.apps.radio` and `com.reglink.apps.mtkradio`.
The runtime tuner must be an external MCU implementation (4754, 4755 or 7786).
The native MTK FM implementation and other firmware combinations remain blocked.

Dev38 adds a separate profile for the inspected S6.02 files. On the external
4754 tuner it also recognizes the stock radio's explicit, unmixed radio route
after audio focus returns. Radio+ only observes the route: it does not switch
back from a call or navigation app. The extra route is not accepted on S5.74,
4755 or 7786. A tester [reported working reception and favorites on S6.02](https://github.com/edman01/radio-plus-open/issues/4),
but presets stopped responding after a round trip through AM.

Dev40 changes band switching on **S6.02 with external tuner 4754 only**. It
recalls the last station on the new band and waits for the tuner before setting
a different preset. In dev41, AGAMA Car Launcher 6.1.3's on-screen arrows
follow the list used to play a station: **Stations** follows the saved station
list and **Favorites** follows favorites in saved order. Browsing the other tab
does not switch lists. Until the first confirmed list selection, AGAMA uses
favorites as in dev40. An empty list does not trigger a tuner seek.
Select **Any active player** in AGAMA's music
integration. On Android 8.1 AGAMA checks its own notification access and storage
permission before sending the arrows; Radio+ does not request either. Both
changes need confirmation on the head unit. S5.74, other tuner modules and the
Junsun V7 do not use these changes.

**Test Build 11 — follow-up to the [public dev38 test report](https://github.com/edman01/radio-plus-open/issues/4#issuecomment-7078315497) (S6.02 / 4754).**
To reproduce the tester's version code (112) and experimental flags from the
project root, use `gradle -I tools/testbuild11.gradle -PexperimentalTestBuild6=true :app:assemblePlayDebug`.
A self-built debug APK is not an in-place update for the signed tester APK.

The FM/AM button now recalls the station remembered by the stock tuner with one
command. It no longer forces 531 kHz or 87.5 MHz afterwards. A repeat tap on
the same displayed band cannot queue a switch back. An explicitly chosen preset
can still fine-tune after the firmware's mute interval and stable, unmuted
readback. Radio+ never forces a phone or mixed route back to radio.

After a Reglink scan, Radio+ keeps the found frequencies immediately, without
retuning every unnamed station for 20 seconds. On S6.02/4754 it can also read
FM programme names from the verified, already-running optional stock RDS
service. Only a matching frequency with a valid name is used. A missing,
different, stopped or empty service leaves the frequency available for manual
naming; existing user names are preserved. Radio+ does not start an RDS scan
or enable AF. The long-press station menu now resizes if the host display
changes during opening; its actions remain scrollable on short screens.
Physical FM/AM recovery, speaker transients and availability of RDS on the
reported head unit still need a device test. If a pop occurs, stop band tests
in Radio+ and use the stock radio for band changes.

**Dev42: optional steering-wheel list navigation (S6.02 / external 4754 only).**
Stock seek remains the default. In Beta 18, open **Settings → General →
Troubleshooting → Steering-wheel buttons** and choose **Follow selected Radio+
list (experimental)** to try it. With Radio+ on
screen, short Previous/Next presses follow the highlighted **Favorites** or
**Stations** tab in saved order. If the list is empty, Radio+ does not seek.
In AGAMA, the arrows still follow the list the playing station came from.
The experiment only handles presses the firmware offers to Radio+. If the
stock radio or CAN decoder has already handled the press, its seek continues;
Radio+ does not retune a second time or change factory mappings. The new
wheel behavior has been tested with simulated events, not on a physical car.

- Start the stock radio, press Home, then open Radio+. Leave the stock radio
  running in the background: it retains audio-source and focus ownership.
- Implements FM/AM frequency tuning, manual steps, scan-result collection and
  Radio+'s station/favorites storage using confirmed tuner readback. Frequency
  commands are not retried automatically. Reception and actual scan results
  still require a physical-device test.
- Does not replace the stock MediaHub client, select an audio source, request
  audio focus, change volume or send its own power/global-mute commands.
- A missing, changed, mixed or externally muted source blocks new commands.
  Source loss during a scan discards its results rather than stopping another
  owner's tuner. Restart Radio+ before another scan after that interruption.
- No independent cold-start audio, Radio+ pause/resume, station seek, LOCAL/DX
  or control of the stock RDS decoder. On other profiles, native wheel keys retain their
  usual behavior.
- Closing or reclaiming the stock radio can stop
  audio. An accepted tuner command may itself have OEM audio side effects;
  readback and simulated protocol tests do not prove audible output or safe
  behavior through phone calls, navigation prompts or ACC sleep/wake.

This is a limited device-test preview, not full Junsun V7-equivalent support.
Do not install replacement stock APKs or change factory settings to force it.

The opt-in test APK includes a bounded, persistent technical log. To send it:
reproduce the issue, open **Settings → General → Troubleshooting → Export support log**
(**General → About app** on Community Beta 6),
then save the text file and attach it to your report. The report includes detected
APK fingerprints, tuner/source states, tuning/scan outcomes, sanitized app crash
locations and suggested next checks. For a wheel test, try the keys in the
first 45 seconds after returning to the radio screen. The log distinguishes a
firmware key notice from a list change actually requested by Radio+. It cannot
verify audible sound, events kept inside the CAN decoder or the MCU firmware
version. No serial number, VIN, IMEI or MAC address is needed. Logs stay
private until you export and send them; nothing is uploaded automatically.

## Development build 0.16.1-dev34 — SPD / Junsun V9 Plus

Adds a separately recognized SPD profile for firmware
`19449.2730.4FBC6B6.5CC38CB.20260130.191936`. **Not tested on a real head unit.**

- Requires the exact inspected `com.spd.radio` APK and matching system framework.
  A matching package, Android version or V9 Plus model name alone is insufficient.
- Manual FM/AM tuning, station saving and Radio+'s own favorites use the tuner's
  reported frequency grid. FM and AM values are handled separately in kHz.
- Explicit play/pause uses the stock service and checks the audio-source owner.
  It does not launch the stock interface, change its saved source identity,
  reset radio settings or automatically reclaim another app's audio.
- Band and frequency are read together. Unconfirmed commands are not replayed;
  station saving uses observed service state, not an optimistic app update.
- The existing interface is unchanged. This service exposes one FM group and
  one AM group, not separate FM1/FM2/FM3 tuner banks.

Limitations:

- No automatic scanning, station seek or preset preview in Radio+ yet. Native
  search and stop commands were identified, but a complete scan/cancel/result
  import flow has not been implemented or device-tested for this profile.
- LOCAL/DX is read-only. Native steering buttons remain controlled by the stock
  firmware and may use its presets rather than Radio+'s stations/favorites.
  Radio+ does not send a second tune command for the same physical press.
- Unknown audio ownership, an active stock search, unsupported regional data
  or an unresolved tune blocks new control requests. A new explicit Play can
  replace an unresolved play/pause request after fresh ownership checks;
  reconnecting or polling never retries it automatically.
- Removing the stock radio task from Android Recents can make the firmware
  switch away from radio audio. Radio+ does not override that source change.
- Commands already accepted by the stock service cannot be withdrawn from its
  queue. A changed or unknown source can prevent safe cleanup; such a request
  stays unresolved rather than being reported as a completed cancellation.
- A service-state acknowledgement is **not proof of reception or audible output**.
  Sound, pause/resume, source handoff and sleep/wake need physical device testing.

The work consulted
[OpenRadioFM's SPD implementation](https://github.com/kapi21/OpenRadioFM/blob/7e83df8493f8a926f8d4ced05505623081f25341/app/src/main/java/com/example/openradiofm/data/source/SpdEngine.java)
and independently checked the stock-service contract. The two contracts use
different transaction and command numbers and are not interchangeable.
See [source acknowledgement](../THIRD_PARTY_NOTICES.md#openradiofm).

## Development build 0.16.1-dev33 — G5 MCU

Added in dev33, the separately recognized **G5 MCU / tuner type 0** profile
requires RadioService **2.4.2** and KernelService **2.6.2**, inspected in
`G5_NWD_S212851.20260916.201422`. This profile has not been verified on a physical head unit.

- Both installed service APK fingerprints must match the inspected pair.
  The runtime tuner type is checked before tuner or audio commands are sent.
  A matching version number, radio UI or Hizpo/Asuret QS model name alone is
  not enough to identify a supported device.
- Includes manual FM tuning, conditional AM, Radio+ stations/favorites,
  LOCAL/DX readback and source-based play/pause. The existing interface is unchanged.
- Uses one-way tuning with frequency/band confirmation, without replaying an
  unconfirmed command or reopening audio after every channel change.
- Manual Tune also confirms and saves an already-current frequency. Tests cover
  confirmed FM/AM saves, repeated tuning without duplicate entries, and station-list
  reload when reopening the app screen. Names, imported logo references and favorites
  are preserved; unconfirmed targets are not saved.
- The same [MCU limitations](#k4811-limitations) apply: no automatic scan,
  station seek, preset preview or Radio+ favorites navigation from native wheel keys.
  Firmware wheel actions remain with the stock service; Radio+ reads the resulting
  frequency/band without sending a second tune command.
- ARM/SI47925 type 1 and Allwinner type 2 remain blocked. Their inspected services
  can complete delayed initialization/unmute work after an audio-source change;
  a safe cancellation mechanism has not been established. Other types are blocked too.
- In Beta 18, check **Settings → General → Troubleshooting → Radio information**
  for the detected tuner type. Keep the original firmware and stock services installed.

This is limited experimental touch-control support, **not full Junsun V7-equivalent
support** or confirmation for all Hizpo units. Speaker audio, reception, physical
wheel behavior and sleep/wake still need testing on the exact matching device.

## Changes in 0.16.1-dev31 — Experimental 3

- Added touch-control support for the inspected **K4811 MCU implementation**:
  RadioService 2.3.0 and KernelService 2.5.0, runtime tuner type 0.
  Includes manual FM tuning, AM when the device reports a valid AM grid,
  Radio+ stations/favorites, LOCAL/DX readback and source-based play/pause.
- Checks both installed service APKs and the runtime tuner implementation.
  Different K4811 service versions or tuner types remain blocked, not guessed.
- Uses the K4811 asynchronous tuning protocol and waits for frequency/band
  readback. An unresolved command is not replayed. Old commands cannot resume
  after reconnection, and finishing a tune does not reclaim another app's audio.
- Other NWD implementations, including the investigated K2401 Allwinner profile,
  remain disabled in this build. The earlier HCN and TS profiles are retained.
- NWD raw media-key handling is disabled: the stock firmware can otherwise
  handle the same press too, or send a Stop key during radio-source selection.
  Radio+'s on-screen controls and explicit media transport controls remain.
- Preserved the existing interface, layouts, themes and translations.
  Unavailable tuner features are disabled in their existing controls.

K4811 is **experimental touch-control support**, not Junsun V7-equivalent
support. Protocol and app-side tests do not establish reception, audible playback,
physical steering controls or reliable wake-from-sleep on a head unit.

## K4811 limitations

The May firmware (`K4811_NWD_S212851.20260507.044024`, KernelService 2.5.0)
and the November firmware (`K4811_NWD_S212851-20261117_192459`, KernelService
2.6.3) share the same RadioService 2.3.0 APK. Community Beta 18 recognizes
both pairs. Radio+ enables only **MCU / type 0**. ARM type 1,
Allwinner type 2 and SPRD/MTK type 3 remain unsupported in this service version.
A K4811 model name, processor, package name or version string alone is insufficient.

- **No Radio+ steering-wheel integration.** Native buttons may still seek or
  tune through the stock radio instead of following Radio+'s selected list.
  Enabling the accessibility helper does not provide NWD wheel support.
- **No automatic scanning, station seek or preset preview.** A safe cancel
  operation has not been established for this MCU contract. Radio+ will not
  interrupt an existing stock-radio search by issuing competing tune commands.
- **AM is conditional:** an actual valid AM grid and band confirmation are required.
  Unavailable or incomplete tuner data is rejected rather than replaced with defaults.
- **Start playback from Android audio or an already selected radio source.**
  Direct takeover from Bluetooth/other dedicated hardware sources, or from an
  unknown source, is blocked. Select Android audio in the head unit first.
- Pause/resume requests use the stock source-switching service. Source readback
  is not proof of audible sound. Delayed firmware replies, audio gaps, source
  handoff and ACC/sleep recovery still require a matching physical device test.
- A command without confirmation is left unresolved. Wait for the tuner to
  respond; do not treat an unchanged display as a successful tune.

No firmware replacement, root access, manufacturer APK installation or system
service removal is requested. Do not install another device's stock apps to force a match.

## Other experimental profiles

See [new firmware versions in Beta 14](COMPATIBILITY.md#new-in-community-beta-14)
for the other 8667Q, 8259P and MT8163 AJ versions. The additional MainUI
profiles also lack automatic scan and LOCAL/DX. On the July 2026 AJ firmware,
the factory service can request audio when a client connects. Check source
switching and pause on the head unit. V7-specific wheel handling stays disabled.

| Head unit / platform | Inspected firmware / service | Limits |
| --- | --- | --- |
| Junsun V1 Pro C / MT8163 | AJ `2023.12.18.16_3`, older HCN | Hardware audio and buttons unverified |
| Junsun V1 Pro / AC8259 | UI02 V115 `20240307` | No automatic scan or LOCAL/DX |
| Junsun 825X Pro (reported as 8257p) | UI02 V27 `20211201` | No automatic scan or LOCAL/DX |
| Junsun / 8667Q | UI02 V23 `20221121` | No automatic scan or LOCAL/DX |

The NWD UI package `com.nwd.radio` is not the tuner service. The matching
`com.nwd.radio.service` and `com.nwd.kernel` APKs are both required for recognition.
RadioService 2.1.8, the Allwinner 2.2.2 profile and other unrecognized NWD
variants are not enabled. The ATOTO A5L uses HCN on the inspected firmware.
Xtrons and other ATOTO models remain unverified.

The app's supported range remains FM 87.5–108.0 MHz in 100 kHz steps and AM
522–1620 kHz in 9 kHz steps. Targets must also exist on the stock tuner's grid;
MCU stepping visits their shared valid frequencies. Other regional ranges are
not supported. The same UI on two devices does not prove the same tuner contract.

## Additional OpenRadioFM-based investigation

[OpenRadioFM](https://github.com/kapi21/OpenRadioFM) is also a technical reference
for NWD/QS6 and other tuner implementations. Its device list is not Radio+'s
compatibility list: each stock-service contract needs separate verification.
The G5 profile above remains limited to the inspected MCU service pair.
The [Junsun SYU profile](COMPATIBILITY.md#junsun-106-inch) is limited to one verified APK pair.
The [DUDUOS profile](COMPATIBILITY.md#duduos-7862) checks a separate set of three apps.
Other G5 tuner types, FYT variants and Xtrons units remain unverified.

## Download

### Older release — Experimental 3 (dev31)

[Download older Experimental 3](https://github.com/edman01/radio-plus-open/releases/tag/v0.16.1-experimental3)

This is an older build. For current V7 support and the latest released experimental
profiles, use [Community Beta 18](#current-download--community-beta-18).
Experimental 3 includes older HCN, TS and K4811 MCU profiles, but not G5 or SPD.

- `RadioPlus-0.16.1-experimental3.apk`: signed APK without bundled station logos.
- `SHA256SUMS.txt`: checksum for the APK.

Installed version: `0.16.1-dev31-play` · version code: `93`.
Package: `fi.radioplus.app.play`. Requires Android 8.1+ and a recognized stock backend.

These builds update the same community app. Beta 18 has version code 146.
Android normally blocks installation of
the older Experimental 3 APK over it. Do not uninstall merely to downgrade: uninstalling removes
saved stations, logos and settings.

## Earlier changes

Experimental 2 (`0.16.1-dev29`) corrected TS frequency-to-step conversion,
band-change cancellation, older HCN pause/resume and capability detection.
It restricted the V7 input-gain workaround to HCN and added translated detection
messages. **Do not use Experimental 1 for TS testing:** it used the wrong tuning parameter.

## Test and report

Test while parked, at low volume. Start with manual FM tuning and sound, then
on-screen favorites, pause/resume, FM/AM selection and switching audio sources.
Stop if controls behave unexpectedly. **Settings → General → About app** shows
the app version. In Beta 18, find the detected radio under
**Settings → General → Troubleshooting → Radio information**.

[Report your results](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml)
with the model, firmware, app version and what works or does not.
Do not post personal information, device identifiers, full logs or firmware files.
See [compatibility](COMPATIBILITY.md) and [test coverage](TESTING.md).
