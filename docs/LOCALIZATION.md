# Languages and translations

## Choosing a language

**Community Beta 7** includes 17 languages and starts in English. The current
source includes **40 languages**. The additional translations are drafts for
the next beta and need native-speaker review.

In the new version, **Automatic** follows the first supported language in
Android’s preferred language list. If none are available, Radio+ uses English.
Under **Settings → General → Language**, choose a language to keep using it
even if Android changes languages. Select **Automatic** to follow Android
again. A previously saved selection takes priority after an update.

All translations work offline. Station names you enter and RDS text sent by
the station are displayed in their original language.

| Availability | Languages |
| --- | --- |
| Community Beta 7 and later | Czech, Dutch, English, Finnish, French, German, Greek, Hungarian, Italian, Polish, Portuguese, Romanian, Slovak, Spanish, Swedish, Turkish, Ukrainian |
| Added in source for the next beta | Albanian, Arabic, Bosnian, Bulgarian, Croatian, Danish, Estonian, Filipino, Hebrew, Hindi, Icelandic, Indonesian, Japanese, Kazakh, Korean, Latvian, Lithuanian, Malay, Norwegian Bokmål, Serbian (Latin), Slovenian, Thai, Vietnamese |

Serbian uses the Latin script. Arabic and Hebrew use a right-to-left layout.
The display language does not change the radio hardware, frequency range,
tuning steps, or device region.

## Suggest a correction

Translations may contain mistakes. Native speakers can suggest corrections
through an issue or pull request. Include the language, current text, suggested
wording and where it appears in the app.

## Translation contributions

Keep automatic scanning, seeking the next station and entering a frequency
manually distinct. Removing a favorite does not mean deleting the station.
LOCAL refers to strong-signal reception and DX to weak-signal reception.
Preserve safety instructions, privacy information, hardware limitations,
frequency ranges, formatting placeholders and intentional spaces in composed text.

Check resource coverage and formatting placeholders with:

```powershell
./tools/verify-translations.ps1
```

Run `AppLanguageDefaultsTest` and `LanguageLayoutTest` on an Android 10+
emulator. Check language selection, activity recreation, translated screens
and right-to-left controls. See the [build guide](BUILD.md#build-and-test)
for commands and [testing](TESTING.md) for hardware limitations.
