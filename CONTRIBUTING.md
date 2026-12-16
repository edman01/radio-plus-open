# Contributing to Radio+

Please open a focused issue or pull request against this community repository.
Changes to original project code are contributed under the MIT license. Do not
submit third-party code or assets without the necessary rights and attribution.

[Add head unit support](#add-head-unit-support) · [Check your changes](#before-you-submit-a-pull-request) · [Open your first pull request](#open-your-first-pull-request)

## Add head unit support

A pull request (PR) lets you propose a change to Radio+. If you only have test
results, [report device compatibility](#report-device-compatibility) instead.
You can [use Codex or Claude Code](docs/AI_SUPPORT.md) to work through these steps.

1. **Start with your own copy.** [Fork Radio+](https://github.com/edman01/radio-plus-open/fork)
   to your GitHub account. [Clone your fork](https://docs.github.com/en/desktop/adding-and-cloning-repositories/cloning-a-repository-from-github-to-github-desktop)
   to your computer and create a branch from the latest `main`. In GitHub Desktop,
   choose **Current Branch → New Branch**. If you already have local changes,
   keep that folder and move only the relevant changes to your branch.
2. **Check for existing support.** Look up the [model and firmware](docs/COMPATIBILITY.md)
   and try the matching profile first. A profile identifies the factory software
   that Radio+ can control. Two units with the same model name may need different profiles.
3. **Limit the change to verified software.** Check the factory app, its services,
   their interfaces and the relevant APK fingerprints from the same firmware.
   See [RadioBackendProfile](app/src/main/java/fi/radioplus/app/RadioBackendProfile.java)
   and [RadioApiFactory](app/src/main/java/fi/radioplus/app/RadioApiFactory.java).
   Keep existing checks in place. If required components are missing or don’t
   match, leave the new controls disabled. Never modify the factory software.
4. **Test both outcomes.** Add a test that accepts the matching configuration
   and one that rejects an unknown or mismatched one. Check that existing
   profiles still work. [This example](app/src/test/java/fi/radioplus/app/ReglinkS618ProfileTest.java)
   tests a set of three factory apps without including any APKs.

### Test on the head unit

Park before testing. Listen to two different FM stations in the factory app.
Keep that app and its services installed and enabled. Use the
[debug build](docs/BUILD.md#test-a-hardware-change) for the checks below.

Test the features relevant to your change. In the [PR template](.github/pull_request_template.md),
use **Works**, **Partially works**, **Does not work** or **Not tested** for each row.
Leave untried features as **Not tested** and note any limits of the device or broadcast.
Report what you heard separately from what the screen showed. For example,
“The frequency changed on screen, but the speakers kept playing the first station.”
Mention whether the factory app had to be running.

If you don’t have the device, say so and list the checks an owner can run.
Keep unconfirmed features **experimental**.

#### Reception and station information

| Check | What to verify |
| --- | --- |
| FM playback | Play a known FM station. Listen for clear sound through the speakers. |
| AM playback | If available, tune to a known AM station, listen, then switch back to FM. |
| Manual tuning | Tune between two known FM stations. Check that the programme changes with the displayed frequency. |
| RDS station name | Compare the name on a station you haven’t renamed with the name in the factory app. |
| RadioText | Enable **Show RDS RadioText**. Compare the song or programme text with the factory app on a station that broadcasts it. |
| AF controls | Check which [AF controls](docs/TESTING.md#experimental-fm-alternative-frequencies-af) are available and whether the tuner confirms the setting. |
| AF handover | Only report success if you observed the frequency change automatically while the same programme continued. Otherwise record what you observed. |

#### Stations, favorites and logos

Keep the replacement logo on one favorite for the theme checks. Use your second favorite to test removal.

| Check | What to verify |
| --- | --- |
| Save and recall a station | Save a station, tune away, then select the saved station and listen. |
| Favorite order | Add two favorites, reorder them and reopen Radio+. Check that both the favorites and their order remain. |
| Add a custom logo | [Import a PNG or JPEG](docs/LOGOS.md) from the device or USB. Check the same station in **Stations** and **Favorites**. |
| Replace a logo | Choose a different image. Check that both lists update and other stations keep their logos. |
| Rename a station | Rename the station and check that its frequency, logo and favorite status stay intact. |
| Automatic scan | Check that the scan finds and saves stations. Play a result, repeat the scan and check for duplicates. |
| Logo after a rescan | Check that the same frequency still has its custom logo and name. Verify the favorite order again. |
| Logo after restart | If you imported from USB, eject it first. Restart Radio+ and check that the replacement logo still appears on the right station. |
| Remove a logo | Add a logo to the second favorite, then [remove it](docs/LOGOS.md#change-or-remove). Check that the name or frequency appears and the favorite and original image remain. |

#### Themes and widgets

| Check | What to verify |
| --- | --- |
| Classic theme | Switch stations. Check the selected card, logo and station name. |
| Simple theme | Swipe between logos without changing the audio. Tap a different station to tune in. |
| Split theme | Scroll the list, then select a station. Check its logo in the list and the current station pane. |
| Station list widget | Add the station list widget to the home screen and play a station from it. |
| Favorites widget | Add the favorites widget, check the saved order and play a favorite. |

#### Controls, startup and settings

| Check | What to verify |
| --- | --- |
| Steering-wheel buttons | Press Next and Previous once each. Check for one station change per press in the selected list. |
| Android media controls | Try Next, Previous and Play/Pause from Android or the launcher. Check the sound and displayed station. |
| Audio source switching | Play audio in another app, then return to Radio+. Check that only the selected source is audible. |
| Mute and unmute | Use the available mute control. Check for silence, then sound from the same station. |
| Pause and resume | Pause Radio+ and resume playback. Confirm that live audio returns on the same station. |
| Auto-start after a cold start | Enable **Settings → Radio → Auto-start**. After a full restart of the head unit, check whether Radio+ starts without a tap. |
| Sleep and wake | Let the head unit enter standby, then wake it. Note which station and playback state return. |
| Settings after restart | Change a theme setting and a shared setting such as **Full screen**. Reopen Radio+ and check that both choices persist. |

[Review the PR checklist](#before-you-submit-a-pull-request) before submitting.

## Build a theme

Have a layout in mind? [Share a sketch or screenshot](https://github.com/edman01/radio-plus-open/issues/new?title=Theme%20idea%3A%20)
and describe how you’d browse stations and favorites. If you already have
a working theme, open a pull request with screenshots.

Themes are part of the Android app. To add one, start with the
[emulator preview](docs/BUILD.md#emulator-preview).

1. Add a `Theme` entry in [DisplayPreferences](app/src/main/java/fi/radioplus/app/DisplayPreferences.java)
   with its own preference key, label and view ID. The picker in
   [RadioSettingsDialog](app/src/main/java/fi/radioplus/app/RadioSettingsDialog.java)
   lists these entries. Keep the existing `classic`, `theme2` and `split` keys intact.
2. Use [RadioPalette](app/src/main/java/fi/radioplus/app/RadioPalette.java) for colors. See how
   [MainActivity](app/src/main/java/fi/radioplus/app/MainActivity.java) switches layouts in `attachPanel()`
   and `switchPanel()`. [CarouselPanel](app/src/main/java/fi/radioplus/app/CarouselPanel.java)
   and [SplitPanel](app/src/main/java/fi/radioplus/app/SplitPanel.java) both extend
   [StationPanel](app/src/main/java/fi/radioplus/app/StationPanel.java).
3. Switch between themes, restart the app and check that each theme keeps
   its settings. Try long station names, missing logos and large text.
   Check that browsing leaves the playing station unchanged.

## Report a translation error

[Open an issue](https://github.com/edman01/radio-plus-open/issues/new?title=Translation%3A%20) with the language, where the
text appears, the current wording and your suggested correction. A screenshot
can help if the text is cut off. Hide personal details first.

To submit the change yourself, follow the
[translation guide](docs/LOCALIZATION.md#translation-contributions).

## Report device compatibility

Use the [device compatibility form](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml)
to share physical head-unit results, including partial or unsuccessful tests.
Check [existing reports](https://github.com/edman01/radio-plus-open/issues?q=is%3Aissue%20label%3Acompatibility)
first and add a comment for the same model and firmware. Mark untested features
as Not tested and distinguish audible playback from UI or RDS updates. Community
reports are not maintainer verification or guarantees for other devices.

If available, link to the manufacturer’s download page for your exact firmware.
You can also attach the factory radio app APK. If the radio service runs in a
separate app, include its APK from the same firmware. Only share files you
can post publicly. Put the APKs in a ZIP file (up to 25 MB).
See [requesting support](docs/COMPATIBILITY.md#request-support).

## Report a bug

Include the release version, Android version, non-unique head-unit model/firmware
version, whether the stock radio works, reproduction steps, expected/actual
behavior and whether the issue occurs after sleep or switching audio sources.
For tuner problems distinguish UI changes/RDS updates from actual speaker audio.

Two optional logs can help diagnose a problem.

- **Radio+ support log** — Radio+ records its own diagnostic events. In Community Beta 10 or later, open **Settings → General → Troubleshooting → Export support log**. If the app closes on startup, open **Radio+ report** from the app list to export the same log.
- **Android system log (`adb logcat`)** — [Save a filtered ADB log](docs/ADB_LOG.md) if you can reproduce a crash, audio or tuning problem. Share only the relevant Radio+ lines after removing personal information and device identifiers.

Do not post serial numbers, VINs, device/account identifiers, email addresses,
home/work locations, passwords or complete device dumps. Redact screenshots and
log snippets. Do not upload firmware files to this repository.

<a name="before-a-pull-request"></a>

## Before you submit a pull request

Use the checks that apply to your change. For documentation alone, check the
wording and links. You can skip the Android tests.

- [ ] Review the changed files, including anything an AI tool generated. Keep the PR focused on one change.
- [ ] For code changes, run the [unit tests, lint and logo packaging check](docs/BUILD.md#build-and-test). Add a regression test for changes in behavior. List the commands, results and any checks you skipped.
- [ ] For changes affecting stations or artwork, [test custom logos](#stations-favorites-and-logos) on the head unit. Check import, replacement, removal and whether the correct logo survives a rescan and restart.
- [ ] For hardware support, [test the relevant build options](docs/BUILD.md#test-a-hardware-change). Check matching and mismatched factory software. Preserve existing profiles, station names, logos and favorite order.
- [ ] For device changes, include the model, firmware build, MCU and Android versions, tuner if known, factory app and service versions, and the Radio+ build or commit tested. Use **Unknown** for missing details.
- [ ] Record [in-car results](#test-on-the-head-unit) separately from emulator tests. An emulator cannot verify reception, speaker audio, CAN commands, physical buttons or ACC sleep/wake.
- [ ] Update [compatibility](docs/COMPATIBILITY.md) and [testing notes](docs/TESTING.md) for new support or limitations.
- [ ] For UI changes, include the screen size and font scale tested.
- [ ] Use synthetic test data. Keep APKs, firmware, proprietary code, signing keys, local SDK paths, full logs and personal information out of Git. [Redact any excerpts](#report-a-bug) before sharing.

## Open your first pull request

1. Review the files on your branch. In GitHub Desktop, select only the files
   you want to share, write a short summary and commit to your branch.
   Choose **Publish branch** or **Push origin** to send it to **your fork**.
2. Open [New pull request](https://github.com/edman01/radio-plus-open/compare)
   and choose **compare across forks**. Set the base to `edman01/radio-plus-open`
   on `main`. Select your fork and branch as the source.
3. Check the changes, choose **Create pull request** and fill in the
   [template](.github/pull_request_template.md). Link the relevant issue if one
   exists. Explain what worked, what failed and what still needs testing.
4. Submit when ready, or choose **Create draft pull request** if you want
   early feedback or need a device owner to test. Push follow-up fixes to
   the same branch so the discussion stays together.

The maintainer builds and signs official Community releases after review.
You only need to share your source changes and test results.

## What goes where

- **Commits:** Keep each commit to one change. Name the result (e.g. `Keep favorites in order when switching stations`). Squash work-in-progress commits when merging a PR; leave published history intact.
- **Issues and pull requests:** Keep test-build attempts and follow-up results in the same thread. Link to it from the test guide for the current result. If a log helps, follow the [bug-report guidelines](#report-a-bug).
- **Release notes:** Write one bullet per user-visible change. Call hardware support experimental until a physical test confirms the specific feature on the named model and firmware.
