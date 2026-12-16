# AI-assisted hardware integration

I want to keep Radio+ open source and give as many people as possible the opportunity to use, modify and improve the code for their own head units.

One of the biggest challenges in developing Radio+ is the wide variety of Android head units, tuners and firmware versions. Even a firmware update on the same device can change how the radio operates and affect compatibility.

Full firmware packages are not always publicly available, which can make it difficult to investigate how a particular head unit communicates with its radio hardware.

While AI tools and emulators can help with development and testing, some functionality can only be verified on physical hardware. Features such as FM reception, audio routing, station scanning, RDS and steering-wheel controls require real-world testing on the actual head unit.

As I don’t have physical access to every device, community contributions are essential. Even if you have no programming experience, testing Radio+ on your own head unit and sharing your findings can make a significant difference.

AI coding tools such as [OpenAI Codex](https://developers.openai.com/codex/cli/) and [Claude Code](https://code.claude.com/docs/en/overview) can make it easier to develop new hardware support and resolve compatibility issues, even with limited programming experience.

You can connect your computer directly to your head unit via **USB or Wi-Fi using Android Debug Bridge (ADB)**. This generally requires access to **Android Developer options** on your head unit to enable USB debugging or Wireless debugging, depending on your device’s capabilities.

Once connected, you can ask the AI to analyze your factory radio application, inspect diagnostic logs, identify compatibility issues, modify the Radio+ source code and build a new APK for you to test.

If Developer options are unavailable, you can alternatively provide the factory radio APK, related service APKs or the original firmware manually.

If you successfully add support for your device or improve existing compatibility, I would greatly appreciate a [Pull Request](../CONTRIBUTING.md#before-a-pull-request) so that other users can benefit from your work as well.

Every contribution helps make Radio+ accessible to more people.

You can also [request support](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml) without building the app yourself.

## 1. Check your radio

While parked, confirm you can hear two different FM stations in the factory app. Keep it and its services installed and enabled.

On many head units, the factory radio app mainly provides the on-screen controls. Separate system services may handle tuning, audio routing and communication with the head unit’s microcontroller (MCU). Examples include `RadioService`, `KernelService` and `MainServer`.

The factory radio APK alone may not be enough to add support. Use the radio app and any related service APKs from the **same firmware build**.

We recommend trying the [latest Community release](https://github.com/edman01/radio-plus-open/releases) first. Check **Settings → General → Troubleshooting → Radio information** to see what Radio+ detects. Installing Radio+ is optional for device inspection.

## 2. Connect your head unit

Download or clone [Radio+](https://github.com/edman01/radio-plus-open). Open the project folder in Codex or Claude Code on your computer with access to the local terminal.

**With ADB (recommended)**

1. Install [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) on your computer.
2. Enable **Developer options → USB debugging** on the head unit. Connect through an ADB-capable USB port and authorize your computer. [Wireless debugging](https://developer.android.com/tools/adb) is another option on supported units.
3. [Check the ADB connection](ADB_LOG.md#2-check-the-connection), then open the factory radio app. The assistant can now look for the relevant APKs and copy them if accessible.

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

Identify the factory radio app and any services it uses for tuning,
audio routing or MCU communication. Look for vendor-specific names
such as MainServer or KernelService. Inspect their dependencies and
interfaces. Do not assume the radio APK alone is enough.
Check that the APKs come from the same firmware build. If a required
component is missing, give its package name if known and explain
how to obtain it.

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

If your model and firmware already have an [issue](https://github.com/edman01/radio-plus-open/issues), reply there. Otherwise, [open a compatibility report](https://github.com/edman01/radio-plus-open/issues/new?template=compatibility.yml). If something goes wrong, you can [save an ADB log](ADB_LOG.md) and share a short excerpt after removing personal details and device identifiers.

To contribute code, follow the [pull request guidelines](https://github.com/edman01/radio-plus-open/blob/main/CONTRIBUTING.md#before-a-pull-request). Keep APKs, firmware, proprietary code and signing keys out of Git.
