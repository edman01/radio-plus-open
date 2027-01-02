# Station logos

Radio+ does not include station logos or a list of places to find them. Import
images through Android's file picker, or [download them from a logo
repository](#from-a-logo-repository) you add yourself. Use images you are allowed
to use; these features do not grant copyright or trademark permissions.

![Illustration of the logo import and removal menu](images/logo-import-menu.png)

*AI-edited illustration with fictional station data, not an unedited screenshot.*

## From a USB drive

1. Obtain a PNG or JPEG logo and extract any ZIP/RAR archive on your computer.
2. Copy the image files to a USB drive that your head unit can read.
3. Open Radio+ and hold the station card to open its editing menu.
4. Choose **Change logo → Add custom logo from device…**.
5. In the Android document picker, select the USB storage and the image.
6. Wait for the updated card. Repeat for other stations.

If USB storage is missing from the picker, use the device's file manager to copy
the image to **Downloads**, then select it there. The file manager/document
provider is part of your head unit, not Radio+. There is no bulk archive import
or automatic filename-to-station matching. To match many logos at once, use a
[logo repository](#from-a-logo-repository).

The app keeps a normalized copy in its private storage. Removing the USB drive
after a successful import does not remove the logo. Images selected from a cloud
provider are fetched by that provider under its own account and privacy rules.

## From a logo repository

A logo repository is a web address with a list of logos and their station names.
Use a repository for your country or region. Different stations can share an RDS
name, so check the previews before saving. Images may come from other servers.
Saved logos work offline.

1. Run an automatic scan first. Radio+ matches logos by station name, so name any
   stations that only show a frequency.
2. Open **Settings → General → Online station logos → Add repository** and enter
   the address. You can add several repositories.
3. Choose **Find logos** and check the matches. Clear matches are already selected.
   If several logos fit or Radio+ is unsure, tap the station and choose one.
4. Choose **Save logos** to apply your selections to the station list and favorites.

For stations without a logo, Radio+ remembers your selection for the next search,
including **Don’t change the logo**, even if you leave before saving. Importing or
removing a logo by hand clears that choice.

Radio+ keeps existing logos unless you explicitly select a replacement. If a
repository updates an image at the same address, choose **Find logos**, select
that image again and save. A failed download leaves the existing logo in place.
Removing a repository clears its remembered image choices and keeps saved logos.

### Create a repository

Put the images and a JSON index on any web server that supports HTTPS, such as
GitHub Pages. If the address ends with `/`, Radio+ looks for `index.json` there.

```json
{
  "name": "My logos",
  "logos": [
    { "name": "Radio Example", "url": "logos/radio-example.png" },
    { "name": "Example Hits", "aliases": ["EX HITS"], "url": "https://example.org/hits.png" }
  ]
}
```

| Field | Meaning |
| --- | --- |
| `name` | Optional. The repository name shown in Radio+. |
| `logos[].name` | Required. The station name to match. |
| `logos[].aliases` | Optional. Up to 15 other names, such as a former name or the RDS name. |
| `logos[].url` | Required. A PNG, JPEG or WebP image, either as a full `https://` address or relative to the index. |

Matching ignores case, accents and most punctuation. It treats `+` as part of the
station name and distinguishes stations with different numbers. Shortened RDS
names such as `FR INTER` and small typos can still match. Include the exact
RDS name in `aliases` to distinguish a station from similar names.

An index can be up to 4 MB with 20,000 logos, and each image up
to 5 MB. Entries with SVG images or `http://` addresses are skipped.

Only publish images you have permission to share.

## Size and quality

| Source image | Import behavior |
| --- | --- |
| 160×120 or 168×126 | Original pixel dimensions are preserved |
| 400×240 or 500×500 | Original pixel dimensions are preserved |
| Long side above 512 pixels | Reduced to a maximum long side of 512, keeping aspect ratio |

Prefer a clean PNG with a transparent background when available. JPEG also works.
Radio+ fits the visible artwork to the card without stretching the logo. It ignores
transparent margins and fills spare space with the image's background when it
detects a solid colour or smooth gradient. Small images may look soft on large
cards. The original file stays unchanged. SVG, PDF and ZIP/RAR are not logo
formats for this workflow. Use PNG or JPEG for reliable importing.

## Change or remove

- Replace: hold the card → **Change logo → Add custom logo from device…**.
- Remove: hold the card → **Change logo → Remove logo**.
- Rename: hold the card → **Rename** (wording may include “station”).

Removing an imported logo does not delete the source file on USB. The station
name/frequency and favorite remain. Without a logo the name or frequency is shown.
Uninstalling/clearing app data removes its private image copies and saved settings.

## If the image does not appear

Check that you selected an actual PNG/JPEG, not an HTML download page, archive or
shortcut. Try opening the image in the device's gallery. Try a reasonably sized
file in Downloads. Re-select the station and inspect its long-press menu. Report
the source dimensions and format, not personal files or copyrighted logo bundles.
