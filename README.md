# Xpend

[![Download Latest APK](https://img.shields.io/badge/Download-Xpend.apk-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/arbitcoper/Xpend/releases/latest/download/Xpend.apk)
[![Latest Release](https://img.shields.io/github/v/release/arbitcoper/Xpend?style=for-the-badge&label=Release)](https://github.com/arbitcoper/Xpend/releases/latest)

An Android personal finance and expense tracking app built with Kotlin and Jetpack Compose. Xpend automatically detects transactions from bank SMS and payment notifications, lets you confirm or categorize them from a quick overlay, and keeps your financial ledger local on your device.

## Download & Installation

- **Direct Download (Latest Release):** [Download Xpend.apk](https://github.com/arbitcoper/Xpend/releases/latest/download/Xpend.apk)
- **All Releases:** [GitHub Releases](https://github.com/arbitcoper/Xpend/releases)

### Install on Android (Android 8.0 / API 26+)

1. Tap the **[Download Xpend.apk](https://github.com/arbitcoper/Xpend/releases/latest/download/Xpend.apk)** link on your Android device.
2. Open the downloaded `Xpend.apk` file from your notifications or file manager.
3. If prompted, allow your browser or file manager to **Install unknown apps**, then confirm **Install**.
4. To upgrade later, download and install the newest `Xpend.apk` directly over your existing app—official releases use consistent signing so your local data is preserved.

## Features

- **Automatic Transaction Detection**
  - **SMS & Notification Parsing + On-Device ML:** Detects bank/UPI/card debits, credits, and transfers via `SmsTransactionReceiver` and `XpendNotificationListenerService`, combining rule-based parsing with an offline TF-IDF + Logistic Regression classifier (`TxMlClassifier`) and `OnDevicePersonalizer` that learns locally from your Confirm/Trash feedback while filtering out OTPs and failed transactions.
  - **Quick-Confirm Overlay:** Pops up a floating overlay (`QuickConfirmOverlayService`)—queuing multiple back-to-back payments—or translucent sheet (`QuickConfirmActivity`) after payments so you can review, edit, or categorize a transaction right away.
  - **Optional Background Monitor:** Foreground service (`BackgroundMonitorService`) to help keep auto-detection active on devices with aggressive battery optimization.
- **Activity, Accounts, Rules & Trash**
  - Track expenses, income, and transfers across multiple accounts (`AccountsScreen`, with optional linked debit card last-4 matching for auto-detection) alongside a review badge for unconfirmed transactions (`ActivityScreen`) and swipeable bottom-tab navigation.
  - Swipe right on transactions in Activity to pin them to **Starred Transactions** (`StarredScreen`), assign primary and optional secondary categories, tags, and customizable merchant auto-categorization rules.
  - Recover deleted transactions and split records within 30 days or permanently remove them from **Trash** (`TrashScreen`).
- **Budgets, Planning & Analytics**
  - **Money Hub:** Switch between **Accounts & Cards** (`AccountsScreen`) and **Budgets** (`BudgetsScreen`) with pace tracking from a unified Money tab.
  - **People & Splits:** Dedicated **People** tab (`PeopleAndSplitsScreen`) with search, balance filters (*All*, *You'll Get*, *You'll Give*, *Settled*), and per-person split ledgers.
  - **Recurring & Subscriptions:** Schedule recurring transactions and track subscriptions (`RecurringAndSubsScreen`) via WorkManager (`RecurringAndSubscriptionWorker`), with advance reminders, on-day alerts, and an on-demand **Check Upcoming Alerts Now** action.
  - **Savings Goals & Reports:** Monitor savings targets (`GoalsScreen`) and view spending breakdowns (`ReportsScreen`) with preset and custom date ranges.
- **Home Screen Widget & Daily Summaries**
  - Home screen spending summary widget (`XpendWidgetProvider`) with a shortcut to add transactions.
  - Optional daily spending summary notifications (`DailyReportWorker`).
- **Exports, Encrypted Backups & Security**
  - Export transactions to **CSV**, **Excel (`.xlsx`)** (with primary + secondary categories, wrapped multi-line notes, and formula-injection sanitization) for preset or custom date ranges, or **PDF** statements (`ExportManager`) and share via `FileProvider`.
  - Create and restore local JSON backups with optional password-based AES-GCM encryption (`BackupManager`), plus optional restore from a Google Drive backup link.
  - Optional biometric / device-credential app lock (`BiometricPrompt`) and cleartext network traffic disabled (`usesCleartextTraffic="false"`).

## Tech Stack

- **Language:** Kotlin `2.0.21` (JVM 17)
- **UI:** Jetpack Compose (BOM `2024.12.01`), Material 3, Navigation Compose
- **Local Storage:** Room (`2.6.1`) with KSP (`2.0.21-1.0.28`)
- **Background Work:** AndroidX WorkManager (`2.10.0`), Foreground Services, `BroadcastReceiver`
- **Security:** AndroidX Biometric (`1.1.0`), `javax.crypto` (PBKDF2 + AES-GCM) for encrypted backups
- **Serialization & Async:** `kotlinx-serialization-json` (`1.7.3`), `kotlinx-coroutines-android` (`1.9.0`)
- **Build System:** Android Gradle Plugin `8.7.3`, Gradle Version Catalog (`gradle/libs.versions.toml`)
- **Android SDK:** `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`

## Project Structure

```text
app/src/
├── main/
│   ├── AndroidManifest.xml
│   ├── java/com/xpend/app/
│   │   ├── MainActivity.kt               # Entry point, biometric gate & main navigation shell
│   │   ├── XpendApplication.kt           # Application setup
│   │   ├── data/
│   │   │   ├── db/                       # Room database, entities, DAOs & type converters
│   │   │   ├── prefs/                    # App settings & preferences
│   │   │   └── repo/                     # Repository layer
│   │   ├── detection/                    # SMS receiver, notification listener, parser & monitor service
│   │   ├── ml/                           # Offline TF-IDF classifier & on-device feedback personalizer
│   │   ├── export/                       # CSV/Excel/PDF exporter & encrypted backup manager
│   │   ├── overlay/                      # Post-payment quick-confirm overlay & activity
│   │   ├── ui/
│   │   │   ├── XpendViewModel.kt         # Shared UI state & actions
│   │   │   ├── components/               # Reusable Compose UI components
│   │   │   ├── screens/                  # Activity, Accounts, Budgets, Reports, Planning & Settings
│   │   │   └── theme/                    # Material 3 theme & colors
│   │   ├── util/                         # Formatting helpers
│   │   ├── widget/                       # Home screen summary widget provider
│   │   └── worker/                       # WorkManager workers, boot receiver & notifications
│   └── res/                              # Drawables, layouts, strings, themes & XML configs
└── test/
    └── java/com/xpend/app/
        └── TransactionParserTest.kt      # Unit tests for SMS/notification parsing, budgets & backups
```

## Getting Started

### Prerequisites

- **JDK 17**
- **Android Studio** (Ladybug or newer recommended) or Android SDK with **Platform 35** installed

### Build & Run

1. Clone the repository and open it in Android Studio, or build from the command line:

   ```bash
   # Windows (PowerShell / CMD)
   .\gradlew.bat assembleDebug

   # macOS / Linux
   ./gradlew assembleDebug
   ```

2. Install and run the `debug` build on an Android device or emulator (Android 8.0 / API 26+).

### Running Tests

Run the local unit tests with:

```bash
# Windows (PowerShell / CMD)
.\gradlew.bat testDebugUnitTest

# macOS / Linux
./gradlew testDebugUnitTest
```

## Permissions & Privacy

Xpend stores your ledger locally in an on-device Room database (`allowBackup="false"` in `AndroidManifest.xml`). All detection and alert permissions are optional and can be enabled as needed:

- `RECEIVE_SMS` & Notification Listener access: Parse bank/UPI transaction alerts locally on-device.
- `SYSTEM_ALERT_WINDOW`: Show the quick-confirm floating overlay after a detected payment.
- `POST_NOTIFICATIONS`: Deliver quick-confirm prompts and daily spending summaries.
- `USE_BIOMETRIC`: Lock the app behind biometric or device credentials.
- `FOREGROUND_SERVICE` / `RECEIVE_BOOT_COMPLETED`: Keep optional background monitoring and scheduled workers active across reboots.
- `INTERNET`: Used only if you paste a Google Drive backup link to restore a backup.
