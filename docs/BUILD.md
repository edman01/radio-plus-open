# Build Radio+ from source

Use **JDK 17**, **Gradle 8.11.1**, Android SDK **Platform 33** and [Build Tools
**34.0.0**](https://developer.android.com/build/releases/agp-8-7-0-release-notes#compatibility).
This source release has no Gradle wrapper. Install Gradle or configure
that version in Android Studio. Set `ANDROID_HOME` to your SDK directory.
The first build needs internet access to download dependencies. The app itself only goes online for [logo repositories](LOGOS.md#from-a-logo-repository).

## Build and test

Run these checks from the project folder. `verifyPlayLogoIsolation` builds the debug APK
and app bundle and checks for bundled station logos. To verify that users can import,
replace and remove their own logos, follow the [head unit checks](../CONTRIBUTING.md#stations-favorites-and-logos).

```sh
gradle :app:testPlayDebugUnitTest :app:lintPlayDebug :app:verifyPlayLogoIsolation
gradle :app:assemblePlayDebugAndroidTest
```

Debug APK: `app/build/outputs/apk/play/debug/app-play-debug.apk`.
Its package is `fi.radioplus.app.play.debug`, separate from the release app.
The historical `play` flavor name does not imply Google Play availability.

### Test a hardware change

Run the default checks above first. Then repeat them with the options for your hardware.
For example, this command uses the hardware options from Community Beta 20 on your current branch.

```sh
gradle -PafTest=true -PsyuTest=true -PqfTest=true :app:testPlayDebugUnitTest :app:lintPlayDebug :app:verifyPlayLogoIsolation :app:assemblePlayDebugAndroidTest
```

- `-PafTest=true` enables experimental AF and stock-assisted Reglink support.
- `-PsyuTest=true` enables the Junsun SYU and DUDUOS profiles.
- `-PqfTest=true` enables the QF profile.

Include any new flags your change needs. Record the command and results in your pull request.
Both builds write to the same debug APK path, so test the one you built last.
The debug APK uses your local debug key and installs alongside the Community app.
You don’t need a release key or a release build to contribute.

`assemblePlayDebugAndroidTest` builds the test package. To run it, follow the
[emulator test steps](TESTING.md#automated-tests) starting with the two
`adb install` commands. Report any skipped tests. Check actual reception and
speaker audio [on the head unit](../CONTRIBUTING.md#test-on-the-head-unit).

## Emulator preview

For UI preview without tuner hardware, install the debug build:

```sh
adb install -r app/build/outputs/apk/play/debug/app-play-debug.apk
adb shell am start -n fi.radioplus.app.play.debug/fi.radioplus.app.MainActivity --ez preview true
```

Preview station names and radio text are fixtures, not live reception. Release
builds do not enable preview mode. The public build has no bundled station logos.
See [testing](TESTING.md) for instrumentation commands and hardware limitations.

## Community Beta 20

Check out the [Beta 20 tag](https://github.com/edman01/radio-plus-open/tree/v0.16.1-community-beta20)
and use all three flags to build `0.16.1-community-beta20` (version code `148`)
without bundled station logos.

```sh
gradle -I tools/community-beta20.gradle -PafTest=true -PsyuTest=true -PqfTest=true :app:testPlayDebugUnitTest :app:testPlayReleaseUnitTest :app:assemblePlayRelease
```

See [release signing](#release-signing) and the
[firmware list and limitations](COMPATIBILITY.md#new-in-community-beta-20).

## Community Beta 19

Check out the [Beta 19 tag](https://github.com/edman01/radio-plus-open/tree/v0.16.1-community-beta19)
and use all three flags to build `0.16.1-community-beta19` (version code `147`)
without bundled station logos.

```sh
gradle -I tools/community-beta19.gradle -PafTest=true -PsyuTest=true -PqfTest=true :app:testPlayDebugUnitTest :app:testPlayReleaseUnitTest :app:assemblePlayRelease
```

See [release signing](#release-signing) and the
[Junsun V1 PRO.C test steps](TESTING.md#junsun-v1-proc-startup).

## Community Beta 18

Check out the [Beta 18 tag](https://github.com/edman01/radio-plus-open/tree/v0.16.1-community-beta18)
and use all three flags to build `0.16.1-community-beta18` (version code `146`)
without bundled station logos.

```sh
gradle -I tools/community-beta18.gradle -PafTest=true -PsyuTest=true -PqfTest=true :app:testPlayDebugUnitTest :app:testPlayReleaseUnitTest :app:assemblePlayRelease
```

See [release signing](#release-signing) and the
[Junsun V1 Plus ZE test steps](TESTING.md#junsun-v1-plus-ze-checks).

## Community Beta 17

Check out the [Beta 17 tag](https://github.com/edman01/radio-plus-open/tree/v0.16.1-community-beta17)
and run the following command with all three flags. The SYU flag enables
[DUDUOS 7862](COMPATIBILITY.md#duduos-7862) and [Junsun 10.6″](COMPATIBILITY.md#junsun-106-inch).

```sh
gradle -I tools/community-beta17.gradle -PafTest=true -PsyuTest=true -PqfTest=true :app:testPlayDebugUnitTest :app:testPlayReleaseUnitTest :app:assemblePlayRelease
```

This builds `0.16.1-community-beta17` (version code `145`) without bundled
station logos. See [release signing](#release-signing) for signing options.

## Community Beta 16

Check out the [Beta 16 tag](https://github.com/edman01/radio-plus-open/tree/v0.16.1-community-beta16)
and run the following command with all three flags. The SYU flag enables
[DUDUOS 7862](COMPATIBILITY.md#duduos-7862) and [Junsun 10.6″](COMPATIBILITY.md#junsun-106-inch).

```sh
gradle -I tools/community-beta16.gradle -PafTest=true -PsyuTest=true -PqfTest=true :app:testPlayDebugUnitTest :app:testPlayReleaseUnitTest :app:assemblePlayRelease
```

This builds `0.16.1-community-beta16` (version code `144`) without bundled
station logos. See [release signing](#release-signing) for signing options.

## Community Beta 15

To build the Community Beta 15 configuration with experimental SYU and QF support,
check out the [Beta 15 tag](https://github.com/edman01/radio-plus-open/tree/v0.16.1-community-beta15)
and run this command.

```sh
gradle -I tools/community-beta15.gradle -PafTest=true -PsyuTest=true -PqfTest=true :app:assemblePlayRelease
```

This selects `0.16.1-community-beta15` (version code `142`). All three flags are required.
The SYU profile checks the [two factory APKs](COMPATIBILITY.md#junsun-106-inch)
before enabling control. The QF profile requires the exact
[factory radio APK](COMPATIBILITY.md#qf-7862s) and a live FM update.

## Community Beta 14

To reproduce the Community Beta 14 configuration, check out the
[Beta 14 tag](https://github.com/edman01/radio-plus-open/tree/v0.16.1-community-beta14)
before running the following command.

```sh
gradle -I tools/community-beta14.gradle -PafTest=true :app:assemblePlayRelease
```

This selects `0.16.1-community-beta14` (version code `136`) with experimental AF and supported Reglink profiles enabled. The APK contains no station logos. See [release signing](#release-signing) for signing options.

## Reglink device-test build

The published Community Beta 6 APK is the unchanged S6.18 test1 build. To
reproduce its version (115) and enabled profiles, use the public project with:

```sh
gradle -I tools/reglink-s618.gradle -PreglinkStockAssisted=true :app:assemblePlayRelease
```

The stock-assisted Reglink preview is explicitly opt-in:

```sh
gradle :app:testPlayDebugUnitTest :app:assemblePlayDebug :app:assemblePlayDebugAndroidTest -PreglinkStockAssisted=true
```

For a signed release test APK, use the same property with `:app:assemblePlayRelease`
and the signing variables below. Use `-PexperimentalTestBuild6=true` instead
to build Experimental Test Build 6 with the same profile checks. The `afTest` flag
also enables stock-assisted Reglink. The default build leaves it disabled.
Enabling Reglink does not change the Junsun backend
or enable arbitrary Reglink firmware.
Read the [requirements and limitations](EXPERIMENTAL.md#reglink-device-test-preview--s574-s602-and-s618)
before testing. Never run manufacturer firmware or APKs in the emulator to claim
hardware validation; instrumentation uses synthetic protocol endpoints only.

## Release signing

Supply `RADIO_PLUS_KEYSTORE`, `RADIO_PLUS_STORE_PASSWORD`, `RADIO_PLUS_KEY_ALIAS`
and `RADIO_PLUS_KEY_PASSWORD` as environment variables, then run:

```sh
gradle :app:assemblePlayRelease
```

Without signing variables the release is unsigned. Never commit private keys or
passwords. Your own signing key cannot update the project's signed APK in place.
The source license does not grant rights to third-party artwork or manufacturer
software; see [the notices](../THIRD_PARTY_NOTICES.md).

[Back to Radio+](../README.md)
