# How to save an ADB log for Radio+

**You can report a problem without ADB.** For the easiest option, try **Settings → General → Troubleshooting → Export support log** in Radio+. If the app closes on startup, try **Radio+ report** in the app list.

An ADB log is a separate Android system log. It can help explain a crash, silence or a station that won’t change. You’ll need a computer and a head unit that supports debugging. **Park before testing.**

## 1. Connect your head unit

1. On your computer, [download Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) for your operating system and unzip the file.
2. On the head unit, open **Settings → Developer options** and turn on **USB debugging**. If the menu is hidden, try tapping **Build number** seven times under **About device**. Some manufacturers hide this option. If you can’t access it, skip the ADB log.
3. Use a data cable and a USB port that supports debugging. Approve the connection on the head unit only for your own computer. If you already use [wireless debugging](https://developer.android.com/tools/adb#wireless), you can skip the USB setup.

## 2. Check the connection

Open the extracted **platform-tools** folder on your computer. Use the instructions for your system.

- **Windows** — In File Explorer, click the folder’s address bar, type `powershell` and press Enter. Run `.\adb.exe devices`.
- **Mac or Linux** — Open Terminal, type `cd`, press Space, drag the folder into Terminal and press Enter. Run `./adb devices`.

Look for one line ending in `device`. If it says `unauthorized`, approve the prompt on the head unit and try again. If the list is empty, check the cable and USB port. If several devices appear, disconnect the others first. Keep the device list private.

## 3. Save the log

Reproduce the problem once in Radio+ and note the time. Immediately run **one** of these commands in the same window.

**Windows (PowerShell)**

```powershell
.\adb.exe logcat -d -v time -s RadioPlusAudio:I RadioBackground:I RadioServiceClient:I AndroidRuntime:E > radio-plus-log.txt
```

**Mac or Linux**

```sh
./adb logcat -d -v time -s RadioPlusAudio:I RadioBackground:I RadioServiceClient:I AndroidRuntime:E > radio-plus-log.txt
```

The command saves **radio-plus-log.txt** in the **platform-tools** folder. It’s normal for the window to show no output. Turn off debugging when you’re done if you enabled it for this test.

## 4. Share a short excerpt

Open the file in a text editor. The filter can still include crashes from other apps. For a Radio+ crash, look for `Process: fi.radioplus.app.play`.

- Copy only the lines about Radio+ around the time of the problem. Remove names, locations, account details and device identifiers. **Never post the full log.**
- Paste those lines into the existing GitHub issue or [open a bug report](https://github.com/edman01/radio-plus-open/issues/new?template=bug_report.yml). Include the time, what you did and what you heard or saw.
- If there are no relevant lines, leave the log field blank. The [Radio+ support log](TESTING.md#radio-closes-on-startup-or-audio-cuts-out) can still help.
