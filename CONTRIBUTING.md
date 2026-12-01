# Contributing to Sada

Thanks for helping. Bug reports, device reports, translations and code are all welcome.

## Build and test

Requirements:

- JDK 21
- Android SDK (compileSdk 36)
- NDK `27.0.12077973`
- CMake `3.22.1`

A fresh clone doesn't know where your SDK is. Either export `ANDROID_HOME`, or create `local.properties` in the project root (it is git-ignored):

```bash
# Option 1: tell Gradle where the SDK is for this terminal session
export ANDROID_HOME="$HOME/Android/Sdk"
# Option 2: write the SDK path into local.properties once
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
```

Use your own SDK path if it differs (Android Studio shows it under Settings > Languages & Frameworks > Android SDK).

Run the same checks CI runs:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`. Please make sure this command passes before opening a pull request.

## Demo data for screenshots

Debug builds can fill the app with fake calls (names, numbers `0500000xxx`, stereo speech-like audio, one call over an hour) so screenshots show no real data. None of this exists in release builds.

Keep Sada open on screen while seeding; it takes a minute or two because the hour-long call is encoded for real.

```bash
# Seed ten fake recordings with English contact names (use lang ar for Arabic names)
adb shell am broadcast -a app.sada.DEBUG_SEED_DEMO -n com.yousefaman.sada/app.sada.debug.demo.DemoDebugReceiver --es lang en

# Watch progress; "Demo seed finished" means done
adb logcat -s SadaDemo

# Switch the names of the current demo set to Arabic without re-encoding
adb shell am broadcast -a app.sada.DEBUG_RELABEL_DEMO -n com.yousefaman.sada/app.sada.debug.demo.DemoDebugReceiver --es lang ar

# Seed the demo a few days in the past, below your own recent recordings
adb shell am broadcast -a app.sada.DEBUG_SEED_DEMO -n com.yousefaman.sada/app.sada.debug.demo.DemoDebugReceiver --es lang en --ei days_back 2

# Remove exactly the demo rows and files, nothing else
adb shell am broadcast -a app.sada.DEBUG_CLEAR_DEMO -n com.yousefaman.sada/app.sada.debug.demo.DemoDebugReceiver

# Switch the app language (Android 13+), then reopen the app; "en-US" or "ar" ("" restores system)
adb shell cmd locale set-app-locales com.yousefaman.sada --locales ar
```

Demo files are named `Sada_<date>_<time>-59.m4a` (seconds always 59), and their URIs are tracked in a debug-only prefs file, so clearing never touches real recordings. Seeding again replaces the previous demo set.

## Code style

- Kotlin, following the existing code style.
- Keep comments minimal. Do not restate what the code says; at most one short line where the "why" is not obvious.
- Add unit tests for logic. UI-only changes do not need tests.
- Keep pull requests focused: one change per PR.

## Translations

User-visible strings live in `app/src/main/res/values/` (English) and `app/src/main/res/values-ar/` (Arabic). Every new string needs both. To add another language, copy `values/strings.xml` to `values-<code>/strings.xml`, translate it, and mention it in the pull request.

## Device reports

Call-audio capture depends on the phone vendor. If you tried Sada on a device, please open a [device report](https://github.com/yousef-aman/sada-call-recorder/issues/new?template=device_report.yml), whether it works or not. Reports for failures are as useful as successes.

## Security

Do not report vulnerabilities in public issues. See [SECURITY.md](SECURITY.md).

## License

By contributing you agree that your contributions are licensed under the [Apache License 2.0](LICENSE).
