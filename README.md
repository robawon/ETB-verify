<div align="center">

# ETB verify

**Bilingual (English & አማርኛ) Ethiopian currency screening, digital payment receipt verification, and counterfeit awareness platform for Android.**

![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![TensorFlow Lite](https://img.shields.io/badge/TensorFlow%20Lite-On--Device-FF6F00?style=flat-square&logo=tensorflow&logoColor=white)
![ML Kit](https://img.shields.io/badge/ML%20Kit-OCR%20%26%20QR-34A853?style=flat-square&logo=google&logoColor=white)
![Firebase](https://img.shields.io/badge/Firebase-Auth%20%26%20Firestore-FFCA28?style=flat-square&logo=firebase&logoColor=black)
![Min SDK](https://img.shields.io/badge/minSdk-26%2B-3DDC84?style=flat-square&logo=android&logoColor=white)

</div>

---

> **Important Notice:** ETB verify's banknote screening models are experimental screening aids—always pair scan results with physical security-feature checks or official bank verification before rejecting or accepting disputed currency.

## Features

- **Banknote Scanner (100 & 200 ETB):** Real-time CameraX capture with on-device TensorFlow Lite (`DenseNet121`) classification, batch scanning session summary, and optional Cloud AI screening for uncertain notes.
- **Digital Payment Receipt Check:** Verify **Telebirr** and **CBE** payment receipts via photo OCR, QR scanning, or pasted link/text against official provider pages, flagging mismatches and unofficial URLs.
- **Scan History & Visual Breakdown:** Interactive donut chart (genuine vs. suspect share and ETB value totals), `100 / 200 ETB` split bar, 7-day stacked activity bar chart, search by note value/place/serial/defect, status and denomination filters, `Today / Yesterday / Earlier` date grouping, and CSV export.
- **Alerts & Risk Overview:** Animated semi-circle severity gauge (`Low / Medium / High`), top affected areas bar chart, search and risk/denomination filters, offline-friendly fallback tools, and one-tap shareable English/Amharic warning summaries for messaging apps.
- **Fraud Map & Insights:** Sub-city hotspot map (`osmdroid`), location search, risk filtering, and repeated serial number duplicate tracking.
- **Serial Lookup & Incident Reporting:** Manual serial search across local scans and live community alerts, anonymous incident reporting with optional GPS coordinates, and shareable PDF report export.
- **Inspection Guide & Policy Center:** Visual front/back reference guides for genuine `100` and `200 ETB` banknotes, security-feature explanations, and privacy/awareness modules.
- **Bilingual & Accessible UI:** Instant **English / አማርኛ** toggle, Light & Dark themes, spoken verdicts via Android `TextToSpeech`, and tabular numeric typography.

## Screenshots

| Home | Scan History | Alerts | Payment Check |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home.png?v=2" width="210" alt="ETB verify Home screen" /> | *Add screenshot* | *Add screenshot* | *Add screenshot* |

> Drop the remaining screenshots into `docs/screenshots/` and replace the placeholders above.

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **UI & Design** | Kotlin, Jetpack Compose, Material 3, Custom Canvas Charts, Navigation Compose, Coil |
| **Architecture** | MVVM (`ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`), Repository pattern |
| **On-Device ML & Vision** | CameraX, TensorFlow Lite (`2.16.1`), ML Kit Text Recognition & Barcode Scanning |
| **Local Storage** | Room Database, SharedPreferences, Local File Store (`FileProvider`) |
| **Cloud & Auth** | Firebase Auth (Google Sign-In via Credential Manager), Cloud Firestore, Firebase AI Logic, App Check |
| **Maps & Networking** | `osmdroid`, Play Services Location, Retrofit, OkHttp, Moshi |
| **Testing** | JUnit 4, Kotlin Coroutines Test, Robolectric |

## Project Structure

```text
app/src/main/
├── assets/                          # TFLite models, labels.txt, model_config.json
├── java/com/example/
│   ├── data/
│   │   ├── firebase/                # Firestore models, error handler, sync repository
│   │   ├── local/                   # Room DB, DAOs, entities, preference stores
│   │   └── repository/              # App repositories
│   ├── domain/
│   │   ├── classifier/              # On-device TFLite & optional Cloud AI screening
│   │   ├── export/                  # CSV history exporters
│   │   ├── model/                   # Core domain models & security/policy catalogs
│   │   ├── ocr/                     # Banknote serial number OCR
│   │   ├── payment/                 # Telebirr & CBE receipt reader & verifier
│   │   ├── report/                  # PDF report builder
│   │   └── storage/                 # Local scan photo manager
│   ├── presentation/
│   │   ├── auth/                    # Google Sign-In UI components
│   │   ├── components/              # Shared navigation, badges, map & permission UI
│   │   ├── localization/            # English / Amharic strings & manager
│   │   ├── navigation/              # Navigation graph & route definitions
│   │   ├── screens/                 # Home, Scanner, Result, History, Alerts, Map,
│   │   │                            # Payment Check, Serial Lookup, Report, Guide,
│   │   │                            # Insights, Policy Center, Settings, Splash
│   │   ├── viewmodel/               # CloudSyncViewModel
│   │   └── voice/                   # VerdictSpeaker (TTS)
│   └── ui/theme/                    # Colors, Typography, Spacing, Shapes, Theme
└── res/                             # Drawables, bundled fonts, XML configs, values

app/src/test/java/com/example/       # Local JVM unit tests (analytics, helpers, logic)
```

## Getting Started

### Prerequisites
- [Android Studio](https://developer.android.com/studio) (recent version with AGP 9.x / JDK 21 support)
- Android device or emulator running **Android 8.0 (API 26)** or higher

### Run Locally
1. **Clone the repository:**
   ```bash
   git clone https://github.com/robawon/ETB-verify.git
   cd ETB-verify
   ```
2. **Open in Android Studio** and let Gradle sync all dependencies.
3. **Optional — Environment configuration:**
   - Copy `.env.example` to `.env`.
   - `TOMTOM_API_KEY` is optional and only needed if re-enabling TomTom map tiles in the Fraud Map screen.
4. **Optional — Firebase sync:**
   - The app works in **Local Mode** (on-device Room storage, scanning, history, and manual serial lookup) even without signing in.
   - To enable live community alerts and Google Sign-In sync, connect your own Firebase project with `app/google-services.json`, enable Authentication + Firestore, and deploy `firestore.rules`.
5. **Run on a device or emulator:**
   - Select the `app` run configuration and click **Run** (physical device recommended for CameraX scanning and OCR).
   - If building locally without the AI Studio debug keystore, update or remove the `debugConfig` signing assignment in `app/build.gradle.kts`.

## Running Tests

Run the local JVM unit test suite:

```bash
./gradlew :app:testDebugUnitTest
```

Run a specific test class:

```bash
./gradlew :app:testDebugUnitTest --tests "com.example.ScanHistoryAnalyticsTest"
./gradlew :app:testDebugUnitTest --tests "com.example.AlertsAnalyticsTest"
```

## Permissions

| Permission | Purpose |
| :--- | :--- |
| `CAMERA` | Live banknote scanning and payment receipt QR/photo capture |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Official Telebirr/CBE receipt lookup, map tiles, and optional Firebase sync |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Optional GPS tagging for incident reports and nearby hotspot display |

## Contributing

1. Fork or clone the repository and create a feature branch:
   ```bash
   git checkout -b feat/your-feature-name
   ```
2. Make focused changes and add unit tests for pure logic/analytics helpers where applicable.
3. Verify the project compiles and tests pass (`./gradlew :app:testDebugUnitTest`).
4. Commit with a clear message and open a Pull Request against `main`.

## Credits

- Bundled experimental banknote classification models referenced in `app/src/main/assets/model_config.json` are adapted from `yaredcomp/Ethiopian-Genuine-and-Counterfeit-Banknotes-Classification`.
