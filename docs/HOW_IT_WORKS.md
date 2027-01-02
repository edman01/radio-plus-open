# How Radio+ works

Radio+ uses your head unit’s built-in FM/AM tuner. The factory radio service
handles reception and audio, so you can listen offline. **Keep the factory
radio app installed and enabled.** You can use Radio+ without root access
or firmware changes.

## Connection to the stock radio

On the Junsun V7, Radio+ connects to `com.hcn.autoradio.service.FMPlugService`
through Android’s Binder interface. It asks the service to tune a frequency,
switch bands, scan for stations and play audio. The factory app can stay in
the background.

[RadioBackendContract](../app/src/main/java/fi/radioplus/app/RadioBackendContract.java)
defines the service connections. The V7 uses the
[HCN service interface](../app/src/main/aidl/com/hcn/autoradio/IRadioServiceAPI.aidl).

Community Beta 12 also includes profiles for older HCN radios, TS, Reglink,
NWD and SPD. Each profile depends on the factory software and tuner.
For example, on supported NWD units, `com.nwd.radio.service` controls tuning
and `com.nwd.kernel` selects the audio source. Check the
[firmware requirements and available features](COMPATIBILITY.md) for your unit.

## Tuning and audio playback

On the V7, Radio+ asks the factory service to tune the station and route the
audio to the speakers. The tuner can report a frequency and RDS text even
while muted or while another app is playing.

When you press Play, Radio+ requests the radio source and audio focus and
tries to unmute the tuner. Changing stations reuses the active audio source.
Opening the app by itself doesn’t send a Play command.

Pause silences the live broadcast. When you resume, you hear what’s on air
at that moment. Radio+ doesn’t record the broadcast.

Audio controls vary by head unit. TS and NWD use their own commands to leave
the radio source. On [supported Reglink units](EXPERIMENTAL.md#reglink-device-test-preview--s574-s602-and-s618),
start FM in the factory app, press Home, then open Radio+. The factory app
keeps control of the audio.

See [RadioPlaybackService](../app/src/main/java/fi/radioplus/app/RadioPlaybackService.java)
for playback control and
[OemFocusInteropPolicy](../app/src/main/java/fi/radioplus/app/OemFocusInteropPolicy.java)
for the audio-focus decision rules.

## Media controls

The on-screen arrows, Android media controls and supported steering-wheel
buttons follow the selected list. Choose **Stations** to step through all
saved stations or **Favorites** to follow your favorites in the order you set.
Next wraps from the last station to the first. Previous does the reverse.
Radio+ remembers your choice when it restarts.

Each press moves one station. If the list is empty, the station stays the
same. Use **Tuning** to search for frequencies. To name a station, press and
hold its card and choose **Rename**.

In AGAMA 6.1.3, select **Any active player** to use the launcher’s arrows.
A CMZX65-U1 owner [confirmed station switching on Reglink S6.18](https://github.com/edman01/radio-plus-open/issues/4#issuecomment-7370474360).

On the [tested Junsun V7](COMPATIBILITY.md#tested-and-working), Next and
Previous work through Android media controls without the accessibility
service. If the factory radio also changes presets, Radio+ uses the station
you were listening to before the press to find the next one in your list.
It skips the extra tuning command if the tuner is already there.

With **Settings → Radio → Auto-start** enabled on the V7, Radio+ asks
Android to route media button presses to the app after startup or wake.
To restore this setting manually, park first, start FM playback and choose
**Settings → General → Troubleshooting → Steering-wheel buttons → Restore
steering-wheel controls**. Radio+ remembers this choice even with Auto-start off.

On other units, the options under **Steering-wheel buttons** depend on the
firmware. The optional accessibility service can handle supported keys
while Radio+ is visible. The head unit must pass the key presses to Android.

To check what reaches Radio+, park first and open **Settings → General →
Troubleshooting → Test steering-wheel buttons**. Press Next and Previous
during the 60-second test. Before closing Radio+, return to **Troubleshooting**
and choose **Export support log**. The log distinguishes button presses from
frequency changes. [How to share a support log](../CONTRIBUTING.md#report-a-bug).

## Station information

Radio+ reads the current frequency and RDS station name from the stock service.
Additional information, such as RDS RadioText, is read through manufacturer-specific
framework interfaces when available. The app refreshes the radio state in the
background and updates its interface when that state changes.

Station names and track information depend on the broadcast, reception and
firmware. Missing information cannot always be supplied by the app.

**Settings → Radio → Show RDS RadioText** controls the line below the station
name. Classic and Simple share this setting and start with it on. Split
remembers its own choice and starts with it off. Split reserves space below
the name so the logo and station name stay in place when RadioText appears
or disappears. Hiding RadioText leaves station names, alternative frequencies
(AF) and Android media information unchanged.

See [RadioServiceClient](../app/src/main/java/fi/radioplus/app/RadioServiceClient.java)
and [RadioMetadataReader](../app/src/main/java/fi/radioplus/app/RadioMetadataReader.java).

## Alternative frequencies (AF)

On FM, open **Settings → Radio → Alternative frequencies (AF)** where
available. AF lets the tuner switch to a stronger frequency carrying the
same station. Reception and station support affect how well this works.

When the tuner reports its AF setting, Radio+ shows a switch. On the
[Junsun V1 PRO.C with the September 2024 radio app](COMPATIBILITY.md#owner-reports-on-other-units),
Radio+ offers **On** and **Off** for the current FM session
when the firmware allows it. Radio+ can send the command but cannot read
back the AF setting. To save your preference, open the factory radio from
the same menu and set AF there.

On the [Junsun V1 Plus ZE](COMPATIBILITY.md#junsun-v1-plus-ze) and the
[2025 UIS8581A ZA and ZE versions](COMPATIBILITY.md#new-in-community-beta-20),
the AF entry opens the factory app. Some older HCN and supported Reglink radios also
offer this shortcut. [AF is experimental](TESTING.md#experimental-fm-alternative-frequencies-af).

## Display settings

Open **Settings → Appearance → Theme** to pick **Classic** (the default),
**Simple** or [Split](#split).
In Simple, swipe across the cards or the
station name to browse without changing stations. Tap a card to tune in.
The border marks the station playing as you browse. In **Stations** and
**Favorites**, the name appears above the centered logo. It starts to fade
1.5 seconds after the carousel stops. Cards without a logo already show the
station name or frequency.

Hold a card in **Stations** or **Favorites** and choose the reorder option.
Drag as many cards as you like, then tap **Done** to save or **Cancel** to
discard the moves. Each list has its own order.

Each theme remembers its text size (80% to 120%), logo sizes, colors, center
glow and frequency visibility. Classic and Simple support logos from 80% to
110%. At 100%, text follows
the Android text size. Pick a preset or use **Custom color** to preview a shade
and adjust its brightness.

Open **Station arrows → Arrow style** to choose a shape and a light or dark
finish. **Default** keeps the original colors. Adjust **Edge highlight** from
0% to 100% with the slider. Tap **−** or **+** for one percentage point at a
time. The preview updates as you adjust it. Tap **Save** to apply your choices
to the current theme or **Cancel** to keep your previous settings.

Use the **Arrow size** slider to resize the entire
icon, including its frame, from 70% to 130%. The preview updates as you
drag. Tap **−** or **+** for finer adjustments, then tap **Save**. The touch
area stays the same at every size.

In the shared settings, choose the **Settings accent color** or turn
on **Full screen** to hide the Android status and navigation bars. Swipe in from
a screen edge to show them briefly. Full screen is off by default.

**Restore defaults** asks for confirmation and resets only the current theme.
It keeps shared settings, stations, favorites and imported logos.

### Split

Choose **Settings → Appearance → Theme → Split** to see your station list
and the current station side by side.

Swipe through **Stations** or **Favorites** on the left. If the list extends
beyond one screen, use the arrows above it to scroll one screen at a time.
The current station stays on the right until you tap a row or use the station
controls. To add or remove a favorite, press and hold a row, then release
it without dragging to open the station menu.

Hold a row and drag it to change the order. Hold near the top or bottom edge
to scroll farther. Lift your finger to save the move. Each list keeps its own
order.

Under **Settings → Appearance → Sizes**, adjust **List logo size** (80% to
110%) and **Current station logo size** (70% to 130%) separately. Without a
logo, Split shows the station name or frequency. Turning off **Show frequency**
hides the frequency column and the readout above the logo. Unnamed stations
keep their frequency so you can still tell them apart.

## What Radio+ provides

Radio+ implements its own interface, station and favorite management, custom logo
import, language selection and playback controls. The installed manufacturer
software remains responsible for access to the radio hardware and its audio path.

The public build does not bundle the stock radio APK, its service implementation,
tuner drivers or firmware. It ships without a station-logo collection; users can
[import their own permitted images or add a logo repository](LOGOS.md).

## Compatibility and limitations

Check the [device reports](COMPATIBILITY.md#tested-and-working) for features
people have tried on their head units. Two units with the same model name
can use different firmware. Audio routing, AM reception, steering-wheel
controls and wake behavior can vary.

Emulator tests cover app behavior and layouts, not real tuner reception or audible
radio playback. See [testing and known limitations](TESTING.md) for details, or
[report your head unit's compatibility](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml).

[Back to Radio+](../README.md)
