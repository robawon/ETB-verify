# Bundle & Test the Real DenseNet121 TFLite Model

Deliver a complete offline banknote verification experience by bundling the DenseNet121 TFLite model inside the app, adding real-time capture guidance (lighting, blur, and model readiness), upgrading the Result Details sheet with visual probability bars and diagnostics, and backing the pipeline with automated unit tests.

## User Review & Critical Decisions

> [!IMPORTANT]
> The model weights file (`Dense121_best_weights_mixed-III.tflite`) is not currently stored inside this cloud workspace. All code, quality checks, diagnostics, and tests will be built so the app operates safely right away and activates real inference the moment you place the model file into the app's offline assets folder on your machine (and re-bundle).

- **Confirmed Decision — Delivery**: Bundle the DenseNet121 TFLite model inside the app's offline assets folder (`noCompress` already configured) so banknote verification works completely offline.
- **Confirmed Decision — Borderline Threshold**: Keep the strict **80% minimum confidence threshold** so predictions below 80% always route safely to **Scan Again** rather than risking a false Genuine or Suspect verdict.
- **Confirmed Decision — Scanner & Result Upgrades**:
  - Live **lighting and blur quality check** before capture
  - Live **model readiness status badge** on the Scanner screen
  - **Full class probability breakdown** with visual bars inside the Result Details sheet
- **Confirmed Decision — Testing**: Include both **automated preprocessing/threshold unit tests** and an **in-app model diagnostics readout** inside the Result Details sheet.

> [!NOTE]
> Verify during your first real-model test whether your trained model expects **RGB `[0..1]`** normalization (the current implementation) or **ImageNet mean/std** normalization. The in-app diagnostics panel will show raw class scores and inference latency so any mismatch is immediately obvious.

## 1. Overview & Core Concept

- **What It Does**: Lets merchants and everyday users scan 100 and 200 ETB notes completely offline with live camera guidance that catches dark or blurry frames *before* taking a photo, shows when the AI model is loaded and ready, explains every prediction with a ranked class probability chart, and surfaces timing/tensor diagnostics for real-world model tuning.
- **Target Audience / Persona**: Ethiopian merchants, cashiers, and app maintainers testing the real DenseNet121 weights in real-world lighting on handheld Android phones.
- **Key Value**: Cuts wasted "Scan Again" retries with instant pre-capture feedback, guarantees honest uncertainty below 80%, and turns field testing into fast, transparent diagnostics instead of guesswork.

## 2. User Experience & Visual Design

### Key User Flows

1. **Opening the Scanner**:
   - At the top of the viewfinder, a compact pill badge reflects the real model lifecycle: **Warming up…** (subtle neutral spinner), **AI Ready** (crisp lime/green check), **Model Missing** (amber warning with tap-to-view setup hint), or **Model Error** (red warning).
   - If the model is missing, tapping the badge opens a clear bottom sheet explaining how to place the `.tflite` file into offline assets—zero silent failures or fake verdicts.
2. **Pre-Capture Guidance (Live Viewfinder)**:
   - A throttled background frame analyzer checks brightness and edge sharpness roughly 2–3 times per second.
   - A calm floating guidance pill directly above the shutter reflects the highest-priority condition: **Good light & focus** (green check), **Too dark — turn on flash** (amber, with quick hint), **Hold steady — blurry** (amber), or **Overexposed — tilt note** (amber).
3. **Capturing & Analyzing**:
   - Capture runs the full pipeline on a background thread: image quality snapshot → DenseNet121 TFLite inference (measuring exact latency in milliseconds) → bundled ML Kit serial OCR (skipped when uncertain) → compressed local photo save.
4. **Result & Details Sheet**:
   - The main Result screen stays calm and one-second readable (Genuine / Suspect / Scan Again).
   - Tapping **See Details** opens the upgraded bottom sheet containing:
     - Ranked **horizontal probability bars** for all four classes (*Genuine 200 ETB*, *Counterfeit 200 ETB*, *Genuine 100 ETB*, *Counterfeit 100 ETB*) with a clear **80% verdict threshold marker**, color-coded green for genuine and red for counterfeit.
     - Compact **Model Diagnostics** section showing inference time (e.g., `142 ms`), model status/source, input shape & thread count, and capture light/sharpness score.
   - Full bilingual support (**English & Amharic**) and dark/light theme alignment across every badge, guidance pill, bar chart, and sheet row.

### Visual Identity & Theme

- **Aesthetic Direction**: High-contrast, utilitarian fintech clarity matching the existing ETB verify aesthetic—dark obsidian viewfinder framing crisp **Brand Lime** accents with calm semantic status colors.
- **Color Palette & Mood**: Brand Lime for active ready/primary cues, Genuine Green for passed quality checks and genuine class bars, Scan Again Amber for dark/blur/uncertain states, and Suspect Red for counterfeit class bars and errors.
- **Typography & Hierarchy**: Existing bundled Inter / Plus Jakarta Sans (English) and Noto Sans Ethiopic (Amharic) with **tabular numerals** on every percentage, latency readout, and threshold label so numbers never jitter.
- **Component Styling & Layout**: Pill status chips overlaid cleanly with generous margins respecting status/navigation safe areas; minimum 48 dp touch targets on interactive badges and sheet actions; smooth animated bar fills (`animateFloatAsState`) and subtle crossfade transitions on guidance pills.

### Interactive Feedback & Motion

- Smooth fade/color transitions on the live lighting & blur pill (debounced so it never flickers frame-to-frame).
- Animated progress bars filling from zero to exact predicted probability when the Details sheet opens.
- Friendly empty/missing-model dialog explaining offline setup clearly if the model asset is absent.
- Non-blocking error recovery routing cleanly to **Scan Again** if frame decoding or inference throws unexpectedly.

## 3. Key Product Decisions & Trade-Offs

- **Decision 1 — Keep Real Model Weights Offline in Assets**:
  - *Chosen Approach*: Load the `.tflite` file directly from app assets on a background thread using memory-mapped read-only buffers with compression disabled.
  - *Why*: Merchants frequently check cash in markets with weak or zero connectivity; local loading guarantees sub-second offline checks with zero network cost.
  - *Alternatives Considered*: Remote download from cloud storage (adds startup complexity, bandwidth cost, and offline failure modes for first-time users).
- **Decision 2 — Strict 80% Confidence Gate**:
  - *Chosen Approach*: Predictions with top class probability below `0.80f` always return **Scan Again** with the full breakdown still viewable inside Details.
  - *Why*: Prevents costly false accusations of genuine notes or false trust in counterfeits during real-world market use.
  - *Alternatives Considered*: Lowering threshold to 70% or exposing a user-facing threshold slider (higher risk of misleading verdicts in production).
- **Decision 3 — Throttled Y-Plane Camera Quality Analyzer**:
  - *Chosen Approach*: Inspect only the grayscale luma plane from CameraX `ImageAnalysis` at ~350 ms intervals using downsampled grid brightness and simple neighbor-gradient sharpness variance.
  - *Why*: Zero heavy OpenCV dependency, minimal battery/CPU load, and works smoothly alongside live camera preview and torch controls without blocking capture.
  - *Alternatives Considered*: Full-resolution bitmap sharpness calculation or external vision SDK (too slow and bloats APK size).
- **Decision 4 — Reusable Pure Kotlin Math Helpers for Testing**:
  - *Chosen Approach*: Separate preprocessing (pixel normalization), softmax, threshold verdict logic, and frame-quality scoring into pure, deterministic functions independent of the native TFLite runtime.
  - *Why*: Allows fast, reliable JVM & Robolectric unit tests to run in seconds even without the binary `.tflite` file or an Android device.

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

### Architecture & Component Diagram

```text
┌───────────────────────────────────────────────────────────────────┐
│                          Scanner Screen                           │
│  ┌──────────────────────┐  ┌───────────────────────────────────┐  │
│  │ CameraX Preview +    │  │ Live Overlay Controls             │  │
│  │ Throttled Analysis   │  │ • Model Status Badge (tap info)   │  │
│  │ (Brightness & Blur)  │  │ • Lighting & Focus Guidance Pill  │  │
│  └──────────┬───────────┘  └──────────────────▲────────────────┘  │
└─────────────┼─────────────────────────────────┼───────────────────┘
              │ Captured Bitmap                 │ ModelStatus Flow
              ▼                                 │ + FrameQuality
┌───────────────────────────────────────────────┴───────────────────┐
│                     On-Device Vision Pipeline                     │
│  ┌──────────────────────┐   ┌──────────────────────────────────┐  │
│  │ Preprocessing &      │──▶│ DenseNet121 TFLite Interpreter   │  │
│  │ Quality Scorer       │   │ (IO Thread, Memory-Mapped Asset) │  │
│  └──────────┬───────────┘   └─────────────────┬────────────────┘  │
│             │                                 │ Raw Logits + ms   │
│             ▼                                 ▼                   │
│  ┌─────────────────────────────────────────────────────────────┐  │
│  │ Postprocessing: Softmax → Rank Classes → Strict 80% Gate    │  │
│  └──────────────────────────┬──────────────────────────────────┘  │
└─────────────────────────────┼─────────────────────────────────────┘
                              │ Enriched ClassificationResult
                              │ (probs, latencyMs, diagnostics)
                              ▼
┌───────────────────────────────────────────────────────────────────┐
│                     Inspection Result Screen                      │
│  • Calm Primary Verdict Card (Genuine / Suspect / Scan Again)     │
│  • Details Bottom Sheet:                                          │
│      ├─ Ranked Class Probability Bars + 80% Threshold Marker      │
│      └─ Compact Model Diagnostics (latency, tensor spec, quality) │
└───────────────────────────────────────────────────────────────────┘
```

### Data Model & State

- **Model Status (`ModelLoadState`)**: Sealed/enum state emitted via `StateFlow` (`LOADING`, `READY`, `MISSING`, `ERROR`) along with diagnostic metadata (asset path, input shape, thread count, error reason).
- **Frame Quality (`FrameQualityStatus`)**: Lightweight value holding luminance score (`0..255`), sharpness score, and categorized state (`GOOD`, `TOO_DARK`, `OVEREXPOSED`, `BLURRY`).
- **Classification Diagnostics**: Optional fields added to the existing classification result model (`inferenceTimeMs`, `modelStatusLabel`, `inputSpec`, `captureQualityNote`) with safe defaults so existing Room history and Firestore sync schemas remain 100% backward-compatible with zero migrations.

### Interactive Component & State Mapping

- **Model Status Badge** observes `ModelLoadState` from the classifier; tapping it opens a compact info sheet showing readiness, expected asset location, and offline setup instructions when missing.
- **Lighting & Focus Pill** observes debounced `FrameQualityStatus` from CameraX analysis (`KEEP_ONLY_LATEST`, background executor, immediate `imageProxy.close()` to prevent camera stalls); updates gracefully without flickering or interfering with torch/shutter controls.
- **Capture Pipeline** runs on a background dispatcher, records exact wall-clock inference time, recycles temporary scaled/rotated bitmaps inside `finally` blocks to avoid memory leaks, skips serial OCR on uncertain results, and routes cleanly to the Result screen.
- **Result Details Sheet** renders sorted probability bars (color-coded by class type) with an 80% threshold guide line, plus a dedicated diagnostics block displaying inference latency, tensor dimensions, and capture quality summary.
- **Automated Test Suite** (JVM + Robolectric pinned to SDK 36) validates RGB normalization values, softmax stability/sums, strict 80% genuine/suspect/uncertain boundaries, brightness/blur classification thresholds, and graceful `MISSING` state handling when the asset is absent.
