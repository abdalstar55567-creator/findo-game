# Find It! – Phase 1

Independent Android hidden-object game project.

## Included in this phase
- Kotlin application code.
- libGDX 1.13.1 engine and Android backend declared as Gradle dependencies.
- Android launcher and manifest.
- Empty first game screen in landscape orientation.
- GitHub Actions workflow to build a debug APK.

## Important
The libGDX engine binaries are **not vendored inside this ZIP**. Gradle downloads the official engine libraries from Maven Central on the first build, so an internet connection is required for the first dependency resolution. After dependencies are cached, offline builds may be possible.

## Build
This starter uses JDK 17, Android Gradle Plugin 8.7.3, Kotlin 2.0.21 and compileSdk 35.
The Android SDK must be available to build locally. In GitHub Actions, the workflow installs/configures it.

The Gradle wrapper is not included in this starter archive. In Codespaces, use the installed `gradle` command to generate it:
`gradle wrapper --gradle-version 8.9`
Then commit `gradlew`, `gradlew.bat`, and `gradle/wrapper/`.

## Next milestone
Confirm that the blank landscape screen launches on an Android device. Then add the Arabic/English start menu and the first hidden-object level.
