# Prometheus Stage 0

The first device check is to install Prometheus on the Samsung Galaxy A32 5G
and launch it. A successful launch shows **Prometheus** and **Stage 0 � App
launched**. The app ID is `com.kyawminlwin.prometheus`.

The app uses a native Android activity with Java and XML. This keeps the launch
check small and leaves later Android services in the same native app. A Kotlin
source file or another UI toolkit can be added when the app needs it.

## Build from Windows PowerShell

Use JDK 17, Gradle 8.9 and the Android SDK command-line tools. Set
`JAVA_HOME` and `ANDROID_HOME` to their installation directories and put the
Gradle `bin` directory on PATH. From the project root, run:

```powershell
& "$env:ANDROID_HOME\cmdline-tools\latest\bin\sdkmanager.bat" --licenses
& "$env:ANDROID_HOME\cmdline-tools\latest\bin\sdkmanager.bat" "platforms;android-35" "build-tools;34.0.0" "platform-tools"
gradle --no-daemon :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
See the [Android command-line tools](https://developer.android.com/tools)
and [Gradle releases](https://gradle.org/releases/) for setup.

## Build in GitHub Actions

The workflow in `.github/workflows/stage-0-apk.yml` runs on a push to
`main` and can also run manually from the Actions tab. It uses the Android
SDK on the GitHub-hosted Ubuntu 24.04 runner. It builds the debug
APK, runs Android lint, verifies the signature and uploads
`prometheus-stage-0`. Download that artifact and extract `app-debug.apk`.
Each fresh cloud runner can generate a different debug signing key, so use
this artifact for the first smoke test and configure stable signing before
using cloud builds for in-place updates.

## Install and verify

Transfer the APK to the phone and open it from My Files. If Android prompts
for permission to install from that source, allow it for the install, then
open Prometheus from the launcher. Alternatively, with USB debugging enabled
and the connection approved on the phone:

```powershell
$adb = "$env:ANDROID_HOME\platform-tools\adb.exe"
& $adb devices -l
& $adb install -r app/build/outputs/apk/debug/app-debug.apk
& $adb shell am start -W -n com.kyawminlwin.prometheus/.MainActivity
```

Record whether the launch screen appears on the Samsung. Keep the build
machine's debug signing key for repeat installs from that machine. Before
shipping versions with persistent user data, choose and securely back up a
stable signing key. Updates require the same app ID and a compatible signer.

## Progress on 9 December 2026

- Created the Android source project and checked that its XML parses.
- The Windows workspace had no installed Gradle or Android SDK on PATH.
  The shell could not resolve the Gradle or Android SDK download hosts.
- Codex Cloud environment listing failed. The connected GitHub account
  exposed no matching Prometheus repository in its installed repositories.
- Pushed Stage 0 to `main` and verified that [GitHub Actions run 1](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48222125027)
  built the debug APK, passed Android lint and verified the APK signature.
- [Download the APK ZIP](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48222125027/artifacts/16245388389).
- Stage 0 is awaiting installation and launch on the Galaxy A32 5G. Once
  the launch screen is confirmed, start Stage 1 with Chrome and one chosen
  nonessential app, and verify that essential apps and incoming calls stay usable.
