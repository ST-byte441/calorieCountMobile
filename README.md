# Calorie Tracker

An Android app for logging food, fasting days and weight. Describe what you ate and it estimates the calories
with AI, or enter the calories yourself. There's no account, and your log is stored on your phone.

## Download

**[Download the latest APK](https://github.com/ST-byte441/calorieCountMobile/releases/latest/download/calorieCount.apk)**
(Android 8.0 or newer)

1. Open the link on your phone and download `calorieCount.apk`.
2. Open the file. If Android asks, allow installs from the app you opened it with.
3. Tap **Install**.

To update, download the latest APK and install it over the existing app. Your data is kept. Don't uninstall first,
because that deletes your data. Older versions are on the
[Releases page](https://github.com/ST-byte441/calorieCountMobile/releases).

### First run

1. Open **Settings** and set your daily calorie goal (the default is 2,000).
2. For AI estimates, add your own [Anthropic API key](https://platform.claude.com/). Anthropic bills usage to your
   account. Everything else works without a key.
3. Choose a backup folder if you want automatic backups.

## Features

- **AI calorie estimates:** type something like "2 slices of pepperoni pizza" and review or edit each item before saving.
- **Manual entry:** enter a food and its calories yourself.
- **Suggestions:** quickly add foods you've logged before, and hide ones you don't want to see.
- **Daily goal:** see each day's food against your goal. Earlier days keep the goal they had.
- **Fast days:** mark a day as a fast so it isn't counted as a day you forgot to log.
- **Weight log:** record your weight in pounds, with an optional goal weight.
- **Trends:** weekly, monthly and 3-month charts of calories and weight, with totals, averages and days over goal.
- **Backups:** export or import your data as a JSON file, or back up weekly to a folder you choose. The five newest
  automatic backups are kept.

## Privacy

- Food descriptions are sent to Anthropic only when you use **Estimate with AI**.
- Your API key is stored encrypted on your phone and is never included in backups.
- If Android's own backup is turned on, it can include your food log and settings.
- Exported backup files aren't encrypted, so keep them somewhere private.

## File structure

```
app/
├── build.gradle.kts         App version, dependencies and release signing
├── schemas/                 Room database schema history
└── src/
    ├── main/
    │   ├── AndroidManifest.xml
    │   ├── java/app/caloriecount/
    │   │   ├── backup/      Export, import and automatic backups
    │   │   ├── data/        Repositories
    │   │   │   └── db/      Room database, entities and DAOs
    │   │   ├── domain/      Goals, day states, periods, stats and suggestions
    │   │   ├── llm/         AI calorie estimates (Anthropic API)
    │   │   ├── settings/    App settings and encrypted API key storage
    │   │   └── ui/          Compose screens and view models
    │   │       ├── addfood/
    │   │       ├── day/
    │   │       ├── format/
    │   │       ├── nav/
    │   │       ├── settings/
    │   │       ├── trends/
    │   │       └── weight/
    │   └── res/             Strings, theme and Android backup rules
    └── test/                Unit tests
gradle/                      Gradle wrapper and dependency versions
DEVELOPMENT.md               Build, signing and release steps
```

## Development

Built with Kotlin and Jetpack Compose. See [DEVELOPMENT.md](DEVELOPMENT.md) to build it yourself.
