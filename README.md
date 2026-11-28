# SQuartor

A native Android EPUB / TXT / Manga e-reader and audiobook companion crafted with **Kotlin**, **Jetpack Compose**, and a translucent **Liquid Glass** UI architecture.

## Highlights

- **Reading Now & Ambient Stage**: Full-bleed cover-adaptive ambient lighting, smooth Hero open/close transitions from shelf/series to reader, and quick continue-reading cards.
- **Smart Bookshelf & Series Grouping**: Automatic multi-volume CJK/EN series grouping, custom shelves, drag-and-drop reordering, folder/SAF import, and cover/metadata editing.
- **High-Refresh-Rate Native Reader**:
  - Hardware-accelerated `StaticLayout` pagination & seamless continuous scroll.
  - Interactive page curl, slide, and tap/volume-key navigation.
  - Vertical & horizontal typography, customizable fonts (`Noto Sans SC` bundled + custom TTF/OTF import), margins, line spacing, Traditional/Simplified Chinese conversion, ruby/footnote popups, and full-text search.
  - Dedicated **Manga Mode** with 1-page-per-chapter wheel scrubbing, double-page/fit modes, loupe magnification, and shader upscaling.
- **Built-in Audiobook & TTS**: Foreground media playback service with full-screen morphed player, sleep timer, playback speed, system TTS, and configurable OpenAI-compatible TTS endpoint.
- **Reading Statistics & Annotations**: Session tracking, daily/weekly/monthly/yearly/all-time analytics, uncropped poster wall visualization, and Markdown note/bookmark export.
- **Backup & Sync**: Local archive export/import and configurable WebDAV sync.
- **Adaptive Light / Dark Themes**: True OLED dark and paper-light themes with monochrome vector launch splash screens.

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose (`compose-bom:2026.09.00`), Material 3
- **Liquid Glass Rendering**: [Vitro](https://github.com/itshedimisawi/vitro) + [Kyant0 Backdrop](https://github.com/Kyant0/AndroidLiquidGlass) + AGSL RuntimeShaders (Android 13+ with graceful fallback on API 26–32)
- **Parsing & Storage**: Custom streaming EPUB/SAF ZIP & TXT engines, Jsoup, DocumentFile SAF storage
- **Android Targets**: `minSdk = 26`, `targetSdk = 36`, `compileSdk = 37`, JDK 17, Gradle 9.3.1

## Build & Test

### Prerequisites

- **JDK 17**
- **Android SDK** with Platform 37 (`platforms;android-37.0`) and Build-Tools `37.0.0`
- Set `ANDROID_HOME` (or create `android/local.properties` with `sdk.dir=/path/to/Android/Sdk`)

### Commands

```bash
cd android

# Run all JVM / Robolectric / Compose unit tests
./gradlew :app:testDebugUnitTest

# Build Release APK (output: build/app/outputs/apk/release/app-release.apk)
./gradlew :app:assembleRelease
```

### GitHub Actions Release

Pushing a tag matching `v*` (or triggering the workflow manually) runs [`.github/workflows/release-apk.yml`](.github/workflows/release-apk.yml), which executes `:app:testDebugUnitTest`, builds `:app:assembleRelease`, and publishes `app-release.apk` to GitHub Releases.

## Project Structure

```text
.
├── .github/workflows/       # CI build, test & release APK workflow
└── android/
    ├── app/
    │   ├── src/main/
    │   │   ├── assets/      # Bundled variable font & assets
    │   │   ├── kotlin/      # App shell, reader, shelf, stats, glass UI & data engines
    │   │   └── res/         # Adaptive launcher icons, splash vectors & themes
    │   └── src/test/        # Unit, Robolectric & Compose UI regression tests
    ├── build.gradle.kts
    ├── gradle.properties
    └── settings.gradle.kts
```
