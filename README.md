# Find It! – Phase 2

Independent Android hidden-object game.

## Phase 2 additions
- Main menu with Arabic and English translations.
- Menu language follows the Android device language automatically.
- Play button launches the libGDX runtime in landscape mode.
- Settings dialog explains the system-language behavior.
- App version updated to 0.2.0.

## Technology
- Kotlin
- libGDX 1.13.1
- Android Gradle Plugin 8.7.3
- Kotlin 2.0.21
- JDK 17
- compileSdk 35

## Build
Run `gradle :android:assembleDebug` in an environment with Android SDK installed.
The first build downloads libGDX and Gradle dependencies from Maven repositories.

## Next phase
Create the level-selection screen and the first hidden-object level.
