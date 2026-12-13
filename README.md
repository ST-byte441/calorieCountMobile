# Calorie Tracker

Personal Android calorie tracker (Kotlin, Jetpack Compose, single module `:app`, package `app.caloriecount`).

## Requirements

- JDK 21
- Android SDK (platform 37.2, build-tools 37.0.0); set `sdk.dir` in `local.properties`

## Build and test

```
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
