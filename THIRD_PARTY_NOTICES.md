# Third-party notices

The [MIT license](LICENSE) applies to Radio+'s original code and documentation.
It does not grant rights to manufacturer software, third-party artwork,
visual designs or trademarks. Radio+ is an independent project, not an official
Junsun or Škoda product.

## Radio services

Package names, service names and AIDL interfaces identify compatible radio
services. Radio+ uses the software already installed on the head unit.
Manufacturer APKs, tuner drivers, native libraries, firmware and system signing
keys are not included. Manufacturer software remains separately licensed.

## OpenRadioFM

[OpenRadioFM](https://github.com/kapi21/OpenRadioFM), copyright 2025–2026 Jimmy80,
is licensed under the
[Apache License 2.0](https://github.com/kapi21/OpenRadioFM/blob/7e83df8493f8a926f8d4ced05505623081f25341/LICENSE).

Its SPD interfaces and implementation were consulted as a technical reference
at commit `7e83df8493f8a926f8d4ced05505623081f25341`. Radio+'s corresponding code
is independently implemented; no OpenRadioFM source files or binaries are included.
The acknowledgement does not imply endorsement or verified compatibility with
OpenRadioFM's supported devices. See [experimental profiles](docs/EXPERIMENTAL.md).

## Artwork

The public app has no bundled station-logo collection or preset logo repository.
Logos are only downloaded from [repositories the user adds](docs/LOGOS.md#from-a-logo-repository).
Use images you have permission to use when importing custom logos.

The README cover and screenshots of all three themes show station names
and logos as examples of custom favorites. Their appearance does not imply
broadcaster endorsement. The other app illustrations use fictional station data. See [project images](docs/images/README.md).

Third-party artwork, including artwork in earlier revisions, is not covered by
the project's MIT license. The code license does not grant rights to the launcher
artwork or head-unit reference image.

## Build and test dependencies

- Android Gradle Plugin and AndroidX Test Runner: Apache License 2.0.
- JUnit 4: Eclipse Public License 1.0.
- Gradle is an external build tool, not an included runtime component.
- The Android SDK is separately supplied under its own terms.

Test dependencies are not included in the release APK.
