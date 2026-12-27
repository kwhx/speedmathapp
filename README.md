# SpeedMath

Offline Android daily mental-maths alarm & CAT calculation trainer.

- [User Manual & Product Guide](docs/USER_MANUAL.md)
- [Adding a New Module](docs/ADDING_A_MODULE.md)
- [Engineering Rules](AGENTS.md)

## Build & Install

Requirements:
- JDK 17 (or Android Studio JBR 21)
- Android SDK `platforms;android-36`, `build-tools;35.0.0` (`minSdk = 28`, `targetSdk = 36`)
- Gradle `8.13` via `./gradlew`

Commands:
```bash
# Run pure-Kotlin domain tests (generators, grading tolerances, adaptive levels, streaks)
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ./gradlew :domain:test

# Run app unit tests
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ./gradlew :app:testDebugUnitTest

# Build APK
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ./gradlew :app:assembleDebug

# Install directly to connected USB phone
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Run instrumented Room schema & JSON backup restore tests on connected phone
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ./gradlew :app:connectedDebugAndroidTest
```

## Custom Alarm Audio

Place your alarm audio file at `app/src/main/res/raw/alarm.mp3` (or `.ogg` / `.wav`, using valid Android lowercase resource name `alarm`). Until that file is added, `AlarmForegroundService` automatically falls back to the device's default alarm ringtone on `USAGE_ALARM`.

## Signing Keystore

Both debug and release builds sign with the consistent local keystore so app updates install cleanly over older versions without losing Room data:
- Keystore file: `keystore/speedmath-release.jks` (gitignored)
- Config file: `keystore.properties` (gitignored)

Keep a copy of `keystore/speedmath-release.jks` and `keystore.properties` backed up safely outside git.

## Backup & Restore

- **Automatic post-session backup:** In **Settings → Choose Auto-Backup Folder**, select any folder via Android's Storage Access Framework. After every completed routine, SpeedMath writes a timestamped `speedmath-backup-*.json` file there.
- **Manual export / import:** Use **Settings → Export JSON** and **Import JSON** to move or restore your complete history (`sessions`, `attempts`, `module_states`, `level_history`, `app_settings`).

