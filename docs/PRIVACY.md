# Privacy

## Local support log

Default source builds disable the support log. Community Beta 12 uses the
Reglink device-test configuration, which keeps a bounded technical log in
app-private storage (two files, about 128 KiB total). It records the app version,
inspected radio-APK fingerprints, runtime tuner/source states, numeric tuning
commands, results and error categories. App crash records omit exception messages
and retain only limited Radio+ code locations. Suggested checks are guidance, not
proof of a diagnosis or audible reception.

No device identifiers, location, contact details, station names, typed text,
logos, document URIs or full Android logcat are collected by this logger. It does
not transmit anything. To save a copy, choose **Export support log** under
**Settings → General → Troubleshooting** in Community Beta 12,
confirm and select a location in Android's document picker. You decide whether
and where to send the file. Uninstalling or clearing app data removes the private
log. Exported copies remain where you saved them.

In Community Beta 12, **Radio+ report** reads the same saved log in a
separate process within Radio+. A private marker allows
the next launch to offer the report after a Java crash. On Android 11 and later,
the report can include Android’s last exit category for the main Radio+ process.
The app does not read the system crash dump.

The support log can include the SHA-256 fingerprint of the installed factory radio
APK (including HCN and QF), which features its radio framework exposes, and actions such as starting
a scan or importing a logo. Changes in audio source category, mute state and
radio service connection also appear under `RadioPlusAudio` in Android Logcat.
These events include no source app names or recorded audio. Nothing is sent
automatically. See [how to share a report](TESTING.md#radio-closes-on-startup-or-audio-cuts-out).

Builds with startup checks log when the radio screen opens, pauses, stops
or closes and whether two main-thread checks ran on time. On HCN radios the
log also marks the first tuner read and screen update. On the supported
Junsun V1 PRO.C radio it records playback requests and whether Radio+
skipped the silent audio track used for media buttons.
These checks record no RDS text, audio samples or names of other apps.

## Local data

Radio+ stores stations, favorites, imported logo copies, language and settings
in app-private storage. It reads tuner state and RDS information from the
installed stock radio service.

The app has no accounts or server. It includes no analytics, advertising, billing
or remote crash-reporting SDK. It uses the internet permission only for
[logo repositories](#logo-repositories) you add.

Android media controls, notifications and compatible local media clients
can display playback information and station lists. Diagnostic events may appear
in Android's local logcat. Radio+ does not automatically upload them.

## Optional steering-button service

The accessibility service is off unless you enable it in Android settings.
It handles supported next/previous/play/pause/mute keys while Radio+ is visible.
It does not request screen-content access or read typed text. You can disable it
in Android accessibility settings at any time.

## Logo repositories

Radio+ includes no repository addresses. It goes online only when you add a
repository or choose **Find logos**. It then downloads the repository index and
the logos shown or selected, over HTTPS.

Your station names are matched on the device and are not sent. As with any
download, the servers see your IP address and which files are requested. From
the requested logos they may be able to tell which stations you receive. An index
can point to images on other servers. Radio+ identifies itself only as `RadioPlus`,
without the head unit model or firmware.

The addresses you add are stored in app-private storage until you remove them.
Radio+ remembers your choices using hashes of repository and image addresses.
It does not store a separate copy of the image address in your preferences.
Removing a repository clears its image choices. Downloaded logos stay on the device.

## Imported images and deletion

You choose images through Android's document picker. A cloud storage provider
may download the chosen file according to its own policies. Radio+ keeps a local
copy, not the original document URI.

Use **Change logo → Remove logo** to delete the imported copy; the original file
is unaffected. Uninstalling or clearing app data removes saved stations, logos
and settings. Android backup is disabled for this app; manufacturer transfer
tools may behave differently.

## GitHub

GitHub hosts the repository, downloads and issue tracker under its
[privacy statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement).
Issues and their attachments are public. Remove personal information, account
details, device identifiers and credentials before posting.

For security concerns, see [private reporting instructions](../SECURITY.md).
