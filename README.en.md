<!-- Language: en | Audience: user -->

<div align="center">

<img src="docs/media/logo.png" alt="SQuartor Logo" width="120" />

# SQuartor

<h3>A native Android local e-reader crafted with real-time Liquid Glass</h3>
<p><strong>EPUB (Reflowable & Fixed-Layout) · TXT · PDF · MOBI · CBZ Manga · Audiobook TTS</strong></p>

<p>
  <a href="https://github.com/UranuQS/SQuartor/releases/latest"><strong>Download Latest</strong></a> ·
  <a href="#-screenshots">Screenshots</a> ·
  <a href="#-highlights">Highlights</a> ·
  <a href="#-supported-formats">Formats</a> ·
  <a href="#-privacy--local-first">Privacy</a> ·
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

<br />

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/home-dark.webp" alt="Reading Now · Dark Liquid Glass" width="100%" /><br />
      <sub><strong>Reading Now · Dark Glass</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/shelf-series-light.webp" alt="Bookshelf · Series Glass Modal" width="100%" /><br />
      <sub><strong>Bookshelf · Series Modal</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/reader-aa-dark.webp" alt="Reader · Liquid Glass Typography Panel" width="100%" /><br />
      <sub><strong>Reader · Glass Typography</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/stats-poster-wall.webp" alt="Stats · Uncropped Poster Wall" width="100%" /><br />
      <sub><strong>Stats · Uncropped Wall</strong></sub>
    </td>
  </tr>
</table>

</div>

---

**SQuartor** is a native Android local e-reader built from the ground up with **Kotlin** and **Jetpack Compose**. Crafted around **120Hz–185Hz real-time Liquid Glass motion**, **fast multi-format streaming engines**, and **tailored experiences for light novels, CJK vertical writing, illustrated books, and manga**, SQuartor keeps your library strictly on your device — **open-source, free, ad-free, and tracker-free**.

## ✨ Highlights

### 🫧 Real-Time Liquid Glass & High-Refresh Motion
- **Three Surface Materials**: Switch seamlessly between **Liquid Glass (real-time AGSL curved refraction)**, **Hardware Frosted Glass**, and **Clean Minimal**, with adjustable blur and translucency.
- **Continuous Spatial Transitions**: Spring-driven Hero cover flights and depth-blur transitions from Reading Now, Bookshelf, Series modal, or Annotations directly into the reader, paired with elastic morphing glass capsules.
- **True OLED Dark & Paper Light**: Adaptive cover-color ambient background filters, dynamic wallpaper colors, and curated palettes.
- **Broad Android Support**: Full AGSL Liquid Glass on Android 13+, hardware frosted glass on Android 12, and crisp fallback styling on Android 8.0–11.

### 📖 Multi-Format Reading & True Vertical Typography
- **Fast Local Streaming Engines**: Custom streaming parsers for EPUB, MOBI, and TXT with automatic encoding detection (UTF-8 / GB18030) and nested table of contents.
- **Horizontal & True CJK Vertical Writing**: Native vertical layout with **right-to-left pagination, tate-chu-yoko (縦中横), rotated vertical punctuation, RTL progress bar**, plus full support for slide, cover, **realistic page curl**, and **RTL continuous scroll**.
- **Precision Typography**: Bundled variable-weight `Noto Sans SC` + custom TTF/OTF font import, 3-tab Liquid Glass `Aa` panel (Font / Layout / Paging), lossless Traditional/Simplified Chinese conversion, and per-book or global profiles.
- **Annotations, Illustration Gallery & Search**: Multi-color highlights with custom semantic labels, notes, bookmarks, footnote popups, dictionary & character note cards, **in-book illustration gallery**, and full-book streaming search.

### 🎨 Illustrated Books, Manga & PDF
- **Fixed-Layout EPUB**: Dual-worker parallel rasterization and direction-aware prefetching preserve original graphic layouts for art books, illustrated guides, and magazines with fast page turning.
- **Dedicated Manga & PDF Reader**: Automatic detection for image-first EPUB manga, CBZ archives, and PDFs, featuring a thumbnail grid TOC, whole-book wheel scrubber, RTL manga mode, single/double-page fit, **interactive loupe magnifier**, and shader-based image enhancement.

### 📚 Smart Bookshelf & Series Management
- **Automatic Series Grouping**: Automatically groups multi-volume CJK and English series with remembered Grid/List view modes, drag-and-drop reordering, batch move/merge, and cover/metadata editing.
- **Custom Shelves & Flexible Import**: Create and rename custom shelves with automatic shelf assignment on import, multi-file picker, recursive folder scan preview with deduplication, and system "Open with" integration.

### 📊 Uncropped Poster Wall & Annotations Wall
- **Multi-Period Analytics**: Track reading time, daily streaks, and trend charts across Week / Month / Year / All-time views with focused book cards.
- **Uncropped 2D Poster Wall**: Interactive cover wall preserving every book's original aspect ratio, switchable between Series and Single-Book views, with one-tap HD poster export.
- **3D-Flipping Annotations Wall**: Flip into a unified wall of all highlights, notes, and bookmarks with instant filtering, jump-to-passage, and Markdown export.

### 🎧 Built-in Audiobook & ☁️ WebDAV Sync
- **Foreground Audiobook Service**: Background narration, playback speed, sleep timer, active-sentence highlighting, and lock-screen controls; supports Android System TTS and custom OpenAI-compatible TTS endpoints with a morphing Liquid Glass player.
- **Backup & Cloud Sync**: One-tap local archive backup/restore plus standard WebDAV sync for reading progress, bookmarks, custom shelves, and reading stats.

---

## 🖼️ Screenshots

<div align="center">
<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/home-light.webp" alt="Reading Now · Light Ambient Filter" width="100%" /><br />
      <sub><strong>Reading Now · Light Filter</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/shelf-grid-light.webp" alt="Bookshelf · 3-Column Cover Grid" width="100%" /><br />
      <sub><strong>Bookshelf · Cover Grid</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/reader-toc-dark.webp" alt="Reader · Glass TOC & Annotations" width="100%" /><br />
      <sub><strong>Reader · Glass TOC</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/stats-focus-dark.webp" alt="Stats · Focused Book Card" width="100%" /><br />
      <sub><strong>Stats · Book Focus Card</strong></sub>
    </td>
  </tr>
</table>
</div>

---

## 📂 Supported Formats

| Format | Key Capabilities |
| :--- | :--- |
| **EPUB (Reflowable)** | Fast streaming engine, nested TOC, illustration gallery, horizontal & vertical writing, page curl, annotations & TTS |
| **EPUB (Fixed-Layout)** | Faithful graphic/magazine layout rendering with dual-worker parallel rasterization & lookahead caching |
| **TXT** | Streaming chapter parsing, automatic encoding detection (UTF-8 / GB18030), instant load on large files |
| **MOBI** | Native streaming parser, cover & metadata extraction, inline illustrations & reflowable typography |
| **PDF** | Thumbnail grid TOC, manga-style `Aa` controls, image enhancement & long-press loupe magnifier |
| **CBZ / Manga EPUB** | Whole-book wheel scrubber, RTL manga flow, single/double-page fit, loupe magnifier & shader upscaling |

---

## 🔒 Privacy & Local-First

- **Local by Default**: Your books, reading progress, bookmarks, annotations, and statistics stay strictly on your device.
- **Zero Ads & Zero Telemetry**: No ad SDKs, analytics, push trackers, or third-party crash telemetry.
- **Network Only on Demand**: Works completely offline unless you explicitly configure **WebDAV sync** or an external **OpenAI-compatible TTS endpoint**.

---

## 📥 Download & Install

Download the latest `SQuartor-*.apk` from **[GitHub Releases](https://github.com/UranuQS/SQuartor/releases/latest)**.

- **Requirements**: Android 8.0 (API 26)+, supporting `arm64-v8a` and `x86_64`.
- **Recommended**: Android 13+ with a 120Hz+ display for full real-time AGSL Liquid Glass refraction and smooth high-refresh-rate motion.

---

## 📜 License & Acknowledgements

Original source code in this repository is licensed under the **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)**.

Built with gratitude for these open-source projects:
- [Vitro](https://github.com/itshedimisawi/vitro) & [AndroidLiquidGlass / Backdrop](https://github.com/Kyant0/AndroidLiquidGlass) — Real-time Liquid Glass & optical refraction
- [Jsoup](https://jsoup.org/) — HTML / XHTML parsing
- [Noto Sans SC](https://fonts.google.com/noto/specimen/Noto+Sans+SC) — Bundled variable CJK typeface
- [Jetpack Compose](https://developer.android.com/compose) — Modern declarative Android UI toolkit

> For source build instructions, unit tests, and architecture details, see **[Developer Docs (README.dev.md)](README.dev.md)**.
