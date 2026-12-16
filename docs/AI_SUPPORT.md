# AI-assisted hardware integration

If Radio+ doesn’t recognize your head unit or a feature isn’t working, [Codex](https://developers.openai.com/codex/cli/) or [Claude Code](https://code.claude.com/docs/en/overview) can help you investigate and build a test APK. You can also [request support](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml) without building the app yourself.

## 1. Check your radio

While parked, confirm you can hear two different FM stations in the factory app. Keep it and its services installed and enabled.

We recommend trying the [latest Community release](https://github.com/edman01/radio-plus-open/releases) first. Check **Settings → General → Troubleshooting → Radio information** to see what Radio+ detects. Installing Radio+ is optional for device inspection.

## 2. Connect your head unit

Download or clone [Radio+](https://github.com/edman01/radio-plus-open). Open the project folder in Codex or Claude Code on your computer with access to the local terminal.

**With ADB (recommended)**

1. Install [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) on your computer.
2. Enable **Developer options → USB debugging** on the head unit. Connect through an ADB-capable USB port and authorize your computer. [Wireless debugging](https://developer.android.com/tools/adb) is another option on supported units.
3. Open the factory radio app. The assistant can now look for the relevant APKs and copy them if accessible.

**Without ADB**

Provide the exact model and firmware build, plus the manufacturer’s firmware link or matching factory radio and service APKs. Only share files you have permission to share.

## 3. Paste this prompt

```text
Check whether Radio+ supports my head unit. Help me add experimental
support if needed. Read AGENTS.md, CONTRIBUTING.md and the project’s
compatibility, build and testing guides. Walk me through setup.

Use ADB for read-only inspection. Check adb devices and ask which
unit to inspect if several are connected. Identify the model,
firmware, MCU and tuner where possible. Copy only relevant APKs
outside the repository. Without ADB, use the files I provide.

Check existing profiles against package names, SHA-256 fingerprints
and service interfaces. Test a matching profile before changing
code. If information is missing, tell me exactly what you need.

Start with FM playback and manual tuning. Add scanning, RDS and
other features only where the service supports them. Never guess
commands, bypass compatibility checks or modify factory software.

Preserve existing profiles and add regression tests. Run relevant
tests, lint and logo isolation checks. Build the Play debug APK
with the required flags and verify that the profile is enabled.
Give me the APK path, the test results and a short list of checks
that still require real hardware. Keep all changes local.
```

## 4. Test and share your results

The debug APK installs alongside the Community app. While parked, tune to the same two stations in the debug version. Report what you heard separately from what the screen displayed. Mark untested features as **Not tested**.

If your model and firmware already have an [issue](https://github.com/edman01/radio-plus-open/issues), reply there. Otherwise, [open a compatibility report](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml). Remove personal details and device identifiers from logs before sharing.

To contribute code, follow the [pull request guidelines](https://github.com/edman01/radio-plus-open/blob/main/CONTRIBUTING.md#before-a-pull-request). Keep APKs, firmware, proprietary code and signing keys out of Git.
