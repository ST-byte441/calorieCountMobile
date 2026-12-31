# Calorie Tracker

An Android app for logging food, fasting days and weight. Describe what you ate and it estimates the calories
with AI, or enter the calories yourself. There's no account, and your log is stored on your phone.

## Download

**[Download the latest APK](https://github.com/ST-byte441/calorieCountMobile/releases/latest/download/calorieCount.apk)**
(Android 8.0 or newer)

1. Open the link on your phone and download `calorieCount.apk`.
2. Open the file. If Android asks, allow installs from the app you opened it with.
3. Tap **Install**.

### Update

The app checks for a new version once a day when you open it. When there is one, tap **Update** on the Today screen or
in **Settings**. The first time, Android asks you to allow Calorie Tracker to install updates.

Versions 1.1 and older don't have this. To update those, download the latest APK and install it over the existing app.

Either way your data is kept. Don't uninstall first, because that deletes your data. Older versions are on the
[Releases page](https://github.com/ST-byte441/calorieCountMobile/releases).

### First run

1. Open **Settings** and set your daily calorie goal (the default is 2,000).
2. For AI estimates, [add your own Anthropic API key](#add-your-anthropic-api-key). Everything else works without one.
3. Choose a backup folder if you want automatic backups.

### Add your Anthropic API key

**Estimate with AI** uses your own Anthropic account, and Anthropic bills you for the usage. This is billed separately
from a Claude subscription.

1. Sign up or sign in at the [Claude Console](https://platform.claude.com/).
2. On the [Billing page](https://platform.claude.com/settings/billing), choose **Buy credits**. If you leave auto-reload
   off, estimates stop when the credits run out instead of charging you again.
3. On the [API keys page](https://platform.claude.com/keys/api-keys), choose **Create key**. Copy the key right away,
   because it's shown only once. If you set an expiry date, you'll need a new key after that.
4. In the app, open **Settings**, tap **Add API key**, paste the key and tap **Save**. You'll see "Saved" and the last
   four characters of your key.

To replace or delete the key later, tap **Change** or **Remove** in **Settings**. Don't share your key: anyone who has
it can spend your credits. If it leaks, delete it on the API keys page and create a new one.

## Features

- **AI calorie estimates:** type something like "2 slices of pepperoni pizza" and review or edit each item before saving.
- **Manual entry:** enter a food and its calories yourself.
- **Servings:** copy the calories from a label (500 per 4) and enter how many you had. Fractions work too: for a dish shared by three, enter 1/3. The app does the math.
- **Amounts:** use + and − on an entry when you have more of the same thing.
- **Folders:** drag a food by its handle and onto another to group them, such as a restaurant dinner, and see the calories for the whole folder.
- **Reordering and sorting:** drag by the handle to put today's foods in any order. The order is kept. **Sort** by time added, category, calories or name, and Undo it.
- **Tags:** give foods an emoji category, and keep tags in groups such as Entrees and Sides, in **Settings → Manage tags**. The app remembers a food's tag, and the AI picks from your tags.
- **Left or right hand:** choose your hand in **Settings**, and the drag handle moves to the other side so your thumb doesn't pick up a food by accident.
- **Themes:** pick Light, Dark, Refined Lavender, Warm Editorial or Airy Glass in **Settings**, or match your phone.
- **Re-estimate:** correct a folder ("the pizza was 3 slices") and the AI redoes its foods. Undo restores them.
- **Suggestions:** quickly add foods you've logged before, and hide ones you don't want to see.
- **Daily goal:** see each day's food against your goal. Earlier days keep the goal they had.
- **Suggested goal:** enter your height, birthday, sex and activity in **Settings** to see your BMI and a daily goal for
  losing 0.5 to 2 lb a week, based on your latest weigh-in. Your goal only changes if you tap to use it.
- **Fast days:** mark a day as a fast so it isn't counted as a day you forgot to log.
- **Calendar:** tap the date to jump to any day, and see which days you logged, fasted or forgot.
- **Weight log:** log your weight in pounds, as many times a day as you like, each with its time. A scale shows the
  latest weigh-in, with a sun or moon for the time of day. Add past days without a time, edit a weigh-in, or delete it
  and Undo. You can set an optional goal weight.
- **Trends:** weekly, monthly and 3-month charts of calories and weight. Under the calories: average per day, plus per week (Month and 3M) and per month (3M), and days over goal, fasted and not logged. Days you forget to log don't lower the averages. Under the weight: total change since your first weigh-in, the change in the period, and how fast it's moving per week and per month.
- **Backups:** export or import your data as a JSON file, or back up weekly to a folder you choose. The five newest
  automatic backups are kept.

## Privacy

- Food descriptions are sent to Anthropic only when you use **Estimate with AI**.
- The app contacts GitHub to check for and download updates. No food, weight or API key data is sent. To stop the daily
  check, turn off **Check automatically** in **Settings**.
- Your API key is stored encrypted on your phone and is never included in backups.
- If Android's own backup is turned on, it can include your food log and settings.
- Exported backup files aren't encrypted, so keep them somewhere private. They include your birthday and other details if
  you've entered them.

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
    │   │   ├── update/      In-app updates from GitHub Releases
    │   │   └── ui/          Compose screens and view models
    │   │       ├── addfood/
    │   │       ├── common/
    │   │       ├── day/
    │   │       ├── format/
    │   │       ├── nav/
    │   │       ├── settings/
    │   │       ├── trends/
    │   │       ├── update/
    │   │       └── weight/
    │   └── res/             Strings, theme and Android backup rules
    └── test/                Unit tests
gradle/                      Gradle wrapper and dependency versions
DEVELOPMENT.md               Build, signing and release steps
```

## Development

Built with Kotlin and Jetpack Compose. See [DEVELOPMENT.md](DEVELOPMENT.md) to build it yourself.
