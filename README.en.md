<!-- Language: en | Audience: user -->

<div align="center">

<img src="docs/media/logo.png" alt="SQuartor Logo" width="128" />

# SQuartor

<h3>A native Android EPUB, TXT, Manga & Audiobook reader crafted with Liquid Glass UI</h3>

<p>
  <a href="https://github.com/UranuQS/SQuartor/releases/latest"><strong>Download Latest</strong></a> ·
  <a href="#-highlights">Highlights</a> ·
  <a href="#-privacy--local-first">Privacy</a> ·
  <a href="https://github.com/UranuQS/SQuartor/releases">Changelog</a> ·
  <a href="https://github.com/UranuQS/SQuartor/issues">Issues</a>
</p>

<p>
  <a href="https://github.com/UranuQS/SQuartor/releases/latest">
    <img src="https://img.shields.io/github/v/release/UranuQS/SQuartor?display_name=tag&style=flat-square&color=5B8DEF" alt="Latest Release" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/license-GPL--3.0-blue?style=flat-square" alt="License GPL-3.0" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <a href="https://github.com/UranuQS/SQuartor/stargazers">
    <img src="https://img.shields.io/github/stars/UranuQS/SQuartor?style=flat-square&color=F59E0B" alt="GitHub Stars" />
  </a>
  <a href="https://github.com/UranuQS/SQuartor/releases">
    <img src="https://img.shields.io/github/downloads/UranuQS/SQuartor/total?style=flat-square&color=10B981" alt="GitHub Downloads" />
  </a>
</p>

<p>
  <a href="README.md">简体中文</a> · <strong>English</strong>
  &nbsp;&nbsp;|&nbsp;&nbsp;
  <strong>User Guide</strong> · <a href="README.dev.md">Developer Docs</a>
</p>

</div>

---

**SQuartor** is a native Android e-reader built from the ground up with **Kotlin** and **Jetpack Compose**. Designed for **120Hz–185Hz Liquid Glass animations**, fast streaming EPUB/TXT pagination, dedicated Manga reading, and built-in Audiobook TTS, SQuartor keeps all your books and reading data strictly on your device — **open-source, free, ad-free, and tracker-free**.

## ✨ Highlights

### 📖 Immersive Reading (EPUB & TXT)
- **Fast Streaming Engines**: Custom streaming EPUB/SAF ZIP and TXT parsers with automatic encoding detection (UTF-8 / GB18030) and nested TOC support.
- **High-Refresh-Rate Pagination**: Hardware-accelerated `StaticLayout` paging and smooth continuous scroll with slide, realistic page curl, tap, and volume-key navigation.
- **Rich Typography**: Horizontal & vertical layouts, bundled variable `Noto Sans SC` + custom TTF/OTF font import, fine-grained spacing/margins, Traditional/Simplified Chinese conversion, and per-book or global layout profiles.
- **Annotations & Search**: Highlights, notes, bookmarks, footnote popups, dictionary & character note cards, plus full-book streaming search.

### 🎨 Dedicated Manga Mode
- **Smart Manga Detection**: Automatically recognizes image-first / 1-page-per-chapter EPUB manga and switches to a whole-book wheel scrubber.
- **Viewing Enhancements**: Single/double-page fit modes, interactive loupe magnifier, and shader-based image upscaling.

### 📚 Smart Bookshelf & Series Management
- **Automatic Series Grouping**: Groups multi-volume CJK/EN series automatically, with custom shelves, drag-and-drop reordering, batch actions, and cover/metadata editing.
- **Seamless Hero Transitions**: Spring-driven cover flights and depth-blur backdrop transitions from Reading Now, Bookshelf, Series modal, or Annotations directly into the reader.
- **Flexible Import**: Multi-file picker, recursive folder scan preview with smooth cover fade-in and automatic deduplication, and system "Open with" integration.

### 🎧 Built-in Audiobook & TTS
- **Foreground Media Service**: Background narration, playback speed, sleep timer, active sentence highlighting, and lock-screen media controls.
- **Flexible Speech Engines**: Supports Android System TTS as well as custom OpenAI-compatible TTS endpoints.
- **Morphing Player**: Floating mini playback bar that morphs smoothly into a full-screen Liquid Glass audiobook player.

### 📊 Reading Statistics & Uncropped Poster Wall
- **Multi-Period Analytics**: Track daily reading time, trends, and session history across Week / Month / Year / All-time views.
- **Uncropped Poster Wall & Annotations Wall**: Interactive 2D cover poster wall preserving original aspect ratios, poster export, and a 3D-flipping unified Annotations Wall with Markdown export.

### 🫧 Liquid Glass & Adaptive Themes
- **Three Surface Materials**: Switch between **Liquid Glass (AGSL real-time curved refraction)**, **Hardware Frosted Glass**, and **Clean Minimal**, with adjustable blur/translucency.
- **True OLED Dark & Paper Light**: Adaptive cover-color ambient themes, wallpaper dynamic color, and curated palettes.
- **Broad Android Support**: Full AGSL Liquid Glass on Android 13+, hardware frosted glass on Android 12, and crisp fallback styling on Android 8.0–11.

### ☁️ Backup & WebDAV Sync
- **Local Archive Backup**: Export and restore your library metadata and reading state locally.
- **WebDAV Sync**: Sync reading progress and data with any standard WebDAV server.

---

## 🔒 Privacy & Local-First

- **Local by Default**: Books, reading progress, bookmarks, annotations, and statistics stay strictly on your device.
- **Zero Ads & Zero Telemetry**: No ad SDKs, analytics, push trackers, or crash-reporting telemetry.
- **Network Only on Demand**: Works completely offline unless you explicitly configure **WebDAV sync** or an external **OpenAI-compatible TTS endpoint**.

---

## 📥 Download & Install

Download the latest `SQuartor-*.apk` from **[GitHub Releases](https://github.com/UranuQS/SQuartor/releases/latest)**.

- **Requirements**: Android 8.0 (API 26)+, supporting `arm64-v8a` and `x86_64`.
- **Recommended**: Android 13+ with a 120Hz+ display for full real-time AGSL Liquid Glass refraction and smooth high-refresh-rate motion.

---

## 📈 Star History

<p align="center">
  <a href="https://star-history.com/#UranuQS/SQuartor&Date">
    <img src="https://api.star-history.com/svg?repos=UranuQS/SQuartor&type=Date" alt="Star History Chart" width="600" />
  </a>
</p>

---

## 📜 License & Acknowledgements

Original source code in this repository is licensed under the **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)**.

Built with gratitude for these open-source projects:
- [Vitro](https://github.com/itshedimisawi/vitro) & [AndroidLiquidGlass / Backdrop](https://github.com/Kyant0/AndroidLiquidGlass)
- [Jsoup](https://jsoup.org/)
- [Noto Sans SC](https://fonts.google.com/noto/specimen/Noto+Sans+SC)
- [Jetpack Compose](https://developer.android.com/compose)

> For source build instructions, unit tests, and architecture details, see **[Developer Docs (README.dev.md)](README.dev.md)**.
