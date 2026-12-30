# ChessMind AI – Intelligent Chess Analysis Assistant

A modular, native Android (**Kotlin + Jetpack Compose**) chess-analysis companion built for post-game review, puzzles, and permitted practice environments on external platforms such as Chess.com and Lichess.

> **Fair-Play Scope:** ChessMind AI does **not** include its own playable chess game, hidden/stealth overlays, accessibility click injection, or automated move execution. Screen capture and floating overlay features are strictly user-initiated, require explicit Android permissions, and display a persistent foreground notification.

---

## Architecture

| Module | Type | Responsibility |
| --- | --- | --- |
| `:core:chess` | Pure Kotlin (JVM) | Board model, FEN/UCI/SAN/PGN codecs, complete legal move generator, attack detector, and deterministic tactical pattern analyzer (mate patterns, forks, pins, skewers, discovered attacks, hanging pieces, opponent threats, defensive ideas, material/phase). |
| `:core:engine` | Android Library | Stockfish UCI process manager (`libstockfish.so` via `ProcessBuilder` with live `Flow<AnalysisSnapshot>` streaming, MultiPV, cancellation safety, NNUE toggle) + optional NDK CMake/JNI bridge (`-PenableStockfishJni=true`). |
| `:core:vision` | Android Library | OpenCV (`org.opencv:opencv:4.12.0`) contour + checkerboard-parity board detector, perspective warp, color/occupancy classifier, Sobel-edge + NCC template matching with Chess.com/Lichess presets, and starting-position theme calibration. |
| `:core:ai` | Android Library | Optional multi-provider BYO AI API client (**Gemini**, **OpenAI-compatible**, **Anthropic Claude**) that explains *Stockfish's real calculations* in plain language. API keys are encrypted via **Android Keystore (AES-256-GCM)**. |
| `:core:data` | Android Library | Room local database (`analysis_history` with search, pin, notes, delete) and DataStore preferences for engine, vision, overlay, AI config, and visual themes. No authentication or cloud DB required. |
| `:core:ui` | Android Library | Futuristic obsidian/charcoal + neon-green design system (4 selectable visual themes), 12 crisp vector chess pieces (reused by CV as zero-shot silhouettes), interactive Compose chessboard with straight & knight-curved directional arrows, animated vertical evaluation bar, expandable analysis cards, and one-tap Board Correction Editor. |
| `:feature:overlay` | Android Library | Android 14/15/16-compliant `MediaProjectionCaptureService` (single-use consent token, single `createVirtualDisplay()`, row-stride safe `ImageReader`, `Callback.onStop()`) and draggable/resizable/collapsible `FloatingAssistantService` using `OverlayLifecycleOwner`. |
| `:app` | Android App | Single-activity Compose Navigation host (`Home`, `Analysis History`, `Settings` bottom nav + dedicated `Colour Selection` and `Analysis Session` screens), Photo Picker + `ACTION_SEND` screenshot sharing, FEN import, PGN export, and theme calibration. |

```mermaid
flowchart LR
    Shot["Screenshot / MediaProjection"] --> Vision[":core:vision (OpenCV)"]
    Vision --> Chess[":core:chess (Rules & Tactics)"]
    Chess --> Engine[":core:engine (Stockfish 18 UCI)"]
    Engine --> UI[":core:ui (Board, Arrows & Eval Bar)"]
    Engine --> AI[":core:ai (BYO LLM Explainer)"]
    Engine --> Data[":core:data (Room & DataStore)"]
    UI --> App[":app"]
    UI --> Overlay[":feature:overlay"]
```

---

## Building the APK

### Option 1: GitHub Actions CI (Recommended — no local Android Studio needed)
1. Create a GitHub repository and push the `ChessMindAI/` directory contents to `main`.
2. GitHub Actions automatically runs [`.github/workflows/android-build.yml`](.github/workflows/android-build.yml), which:
   - Installs JDK 17, Android SDK 35, and Gradle 8.10.2
   - Downloads the official **Stockfish 18 ARM64** binary via `scripts/fetch-stockfish.sh` into `app/src/main/jniLibs/arm64-v8a/libstockfish.so`
   - Runs `:core:chess:test` and `:core:engine:testDebugUnitTest`
   - Assembles `app-debug.apk` and verifies `libstockfish.so` and `libopencv_java4.so` are packaged
3. Download **`ChessMindAI-debug-apk`** from the workflow run's **Artifacts** panel.

### Option 2: Local Android Studio
1. Fetch the Stockfish ARM64 binary (requires `bash`, `curl`, `tar`):
   ```bash
   ./scripts/fetch-stockfish.sh
   ```
   *(Or manually download `stockfish-android-arm64-universal.tar.gz` from [Stockfish Releases](https://github.com/official-stockfish/Stockfish/releases) and copy the ARM64 ELF executable to `app/src/main/jniLibs/arm64-v8a/libstockfish.so`.)*
2. Open the `ChessMindAI` folder in **Android Studio Ladybug / Meerkat+** (JDK 17, Android SDK 35).
3. Sync Gradle (auto-downloads Gradle 8.10.2 and `org.opencv:opencv:4.12.0` from Maven Central) and run on an ARM64 Android 8.0+ (API 26+) device.

### Optional: Compiling Stockfish from Source via NDK
Clone official Stockfish into `core/engine/src/main/cpp/stockfish` and pass `-PenableStockfishJni=true` to Gradle (CMake 3.22.1+ and NDK required). The project is configured with `-Wl,-z,max-page-size=16384` for 16 KB page-size alignment.

---

## Improving Board Recognition Accuracy
The vision pipeline works zero-shot using rasterized vector silhouettes, **and** includes a built-in calibration workflow for ~99% accuracy on any specific Chess.com/Lichess piece set:
1. Take a screenshot of a **standard starting position** using your preferred board theme.
2. Open **Settings → Board Recognition → Calibrate Theme** and select that screenshot.
3. ChessMind AI extracts and saves 12 clean piece templates locally (`filesDir/vision_templates/<theme>/`) for normalized cross-correlation matching.
4. Any lower-confidence square is outlined in amber on the board with a one-tap **Fix Squares** editor.

---

## Third-Party Licenses & Notices
- **Stockfish** (bundled by `scripts/fetch-stockfish.sh` at build time) is licensed under **GNU GPL v3**. Source code: [official-stockfish/Stockfish](https://github.com/official-stockfish/Stockfish).
- **OpenCV Android SDK** (`org.opencv:opencv:4.12.0`) is licensed under **Apache License 2.0**.
- **OkHttp**, **Kotlinx Coroutines / Serialization**, and **AndroidX Jetpack** libraries are licensed under **Apache License 2.0**.
