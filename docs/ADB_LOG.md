# How to save an ADB log for Radio+

Android Debug Bridge (ADB) lets you save Android’s system log to your computer. It can help explain why Radio+ crashes, goes silent or won’t change stations. You’ll need a head unit that supports debugging. **Park before testing.**

## 💡 Need help? Try AI

If you're unfamiliar with ADB, you can use an AI assistant such as ChatGPT, Claude or Gemini to guide you through the process step by step.

Simply share the link to this guide and tell the assistant which operating system and head unit you're using.

**Example prompt**

> Help me capture an ADB log from my Android head unit using these instructions. I'm a beginner, so guide me one step at a time.

For your privacy, avoid uploading complete system logs or sharing personal information with AI services.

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
