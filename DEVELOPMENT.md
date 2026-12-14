# Development

How to build, sign and release Calorie Tracker (Kotlin, Jetpack Compose, single module `:app`, package
`app.caloriecount`). For features and downloads, see the [README](README.md).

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

### Checking AI estimates against the real service

The normal tests use canned replies, so after changing the prompt or the model, also run the live check. It uses paid
API credit (a few short requests) and is skipped unless the key is set:

```
read -rs ANTHROPIC_API_KEY && export ANTHROPIC_API_KEY
./gradlew :app:testDebugUnitTest --tests '*EstimatorLiveCheck*' --rerun -i
```

## Creating the release keystore (once, done by you)

The keystore needs your own password, so run this yourself:

```
mkdir -p ~/.calorie-keystore && keytool -genkeypair -v -keystore ~/.calorie-keystore/release.jks -alias caloriecount -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=calorieCount"
```

The `-dname` value is public: anyone with the APK can read it.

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

## Publishing a release

Publishing a release offers it to everyone who has version 1.2 or newer, so publish only what they should install.
The app's updater needs the tag to be `v` followed by `versionName` (such as `v1.2`), the file to be named
`calorieCount.apk`, and the APK to be signed with the same keystore and have a higher `versionCode`. Drafts and
prereleases aren't offered.

1. Increase `versionCode` and `versionName` in `app/build.gradle.kts`, then commit and push.
2. Build and verify the signed APK as described above.
3. Publish it, keeping the filename `calorieCount.apk` so the updater and the README's download link keep working:

```
cp app/build/outputs/apk/release/app-release.apk /tmp/calorieCount.apk
gh release create v1.1 /tmp/calorieCount.apk --target main --title "Calorie Tracker 1.1" --notes "What changed"
```
