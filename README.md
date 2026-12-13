# Calorie Tracker

Personal Android calorie tracker (Kotlin, Jetpack Compose, single module `:app`, package `app.caloriecount`).

## Prerequisites

- JDK 21 at `~/.local/jdk-21`
- Android SDK at `~/Android/Sdk` (platform 37.2, build-tools 37.0.0); `sdk.dir` in `local.properties`

```
export JAVA_HOME=$HOME/.local/jdk-21 ANDROID_HOME=$HOME/Android/Sdk PATH=$HOME/.local/jdk-21/bin:$PATH
```

## Build and test

```
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Creating the release keystore (once, done by you)

The keystore needs your own password, so run this yourself:

```
mkdir -p ~/.calorie-keystore && keytool -genkeypair -v -keystore ~/.calorie-keystore/release.jks -alias caloriecount -keyalg RSA -keysize 4096 -validity 36500
```

Then create `~/.calorie-keystore/keystore.properties`:

```
storeFile=/home/adduser/.calorie-keystore/release.jks
storePassword=<your store password>
keyAlias=caloriecount
keyPassword=<your key password>
```

> **WARNING: back up `~/.calorie-keystore/` (both files) somewhere safe.**
> If you lose the keystore, future updates cannot be installed over the existing app
> without uninstalling it and wiping all its data.

Both files live outside the repo and must never be committed.

## Building the signed release APK

```
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk`. If `keystore.properties` is missing,
`assembleRelease` fails immediately with a message naming the missing file (debug builds and unit tests are unaffected).

Verify the signature (the signer CN should match your keystore):

```
$ANDROID_HOME/build-tools/37.0.0/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

## Installing on the phone

Either:

- Copy `app-release.apk` to the phone, open it, and allow "install unknown apps" for the app you opened it from; or
- With USB debugging on, use the Windows adb over USB: `adb.exe install -r app-release.apk`
  (`-r` keeps data when updating; the new build must be signed with the same keystore).

## First run

1. Open Settings and enter your Anthropic API key (stored encrypted on the device; never included in backups).
2. In Settings, choose a backup folder. A `calorie-tracker-auto-YYYY-MM-DD.json` file is written there and
   Settings shows "Last backup".
