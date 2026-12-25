<!-- Language: en | Audience: user -->

<div align="center">

<img src="docs/media/logo.png" alt="SQuartor" width="96" />

# SQuartor

[中文](README.md) | English

<p>
  <a href="https://github.com/UranuQS/SQuartor/releases/latest">
    <img src="https://img.shields.io/github/v/release/UranuQS/SQuartor?display_name=tag&style=flat-square&color=5B8DEF" alt="Release" />
  </a>
  <a href="https://github.com/UranuQS/SQuartor/stargazers">
    <img src="https://img.shields.io/github/stars/UranuQS/SQuartor?style=flat-square&color=F59E0B" alt="Stars" />
  </a>
  <a href="https://github.com/UranuQS/SQuartor/releases">
    <img src="https://img.shields.io/github/downloads/UranuQS/SQuartor/total?style=flat-square&color=10B981" alt="Downloads" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/license-GPL--3.0-blue?style=flat-square" alt="GPL-3.0" />
  </a>
</p>

<h3>A local Android e-reader built with Kotlin and Jetpack Compose</h3>

<p>
  <img src="docs/media/showcase/card-1.webp" width="32.4%" alt="Bookshelf Waterfall and Multi-Volume Series" />
  <img src="docs/media/showcase/card-2.webp" width="32.4%" alt="Light and Dark Mode Comparison" />
  <img src="docs/media/showcase/card-3.webp" width="32.4%" alt="Typography Panel and Bottom Glass Bar" />
</p>

<p>
  <img src="docs/media/showcase/wide-light.webp" width="98.5%" alt="Light Mode: Reading Now, Series Modal, Poster Wall" />
</p>

<p>
  <img src="docs/media/showcase/wide-dark.webp" width="98.5%" alt="Dark Mode: Reading Now, List Bookshelf, TOC and Annotations" />
</p>

</div>

## Features

- **Formats**: EPUB (reflowable & fixed-layout), TXT, PDF, MOBI, CBZ
- **Typography**: Horizontal & vertical CJK layout (tate-chu-yoko, RTL, zero-drift mode switch), cover / slide / curl / scroll paging, custom local fonts (OpenType `fvar` variable-axis support), Simplified/Traditional Chinese conversion
- **Bookshelf**: Automatic series grouping, custom shelves with independent manual drag-to-reorder, grid & list views, recursive folder import
- **Reading**: Highlights, notes, bookmarks, character cards, in-book illustration gallery, full-text search
- **Manga & PDF**: Thumbnail TOC, RTL manga reading, long-press loupe magnifier, ArtCNN / AGSL image enhancement
- **Stats & Sync**: Reading analytics, uncropped cover poster wall, annotations wall (Markdown export), local backup, WebDAV & S3 / Cloudflare R2 / OSS / COS cloud sync (progress, annotations, book files & custom fonts)
- **Appearance**: iOS 26-inspired real-time AGSL Liquid Glass, pure light & dark canvas, dual-engine predictive back
- **Extension Runtime**: Optional user-imported reading extensions and rules (ships purely as a local reader with zero bundled sources)

## Download

Get the latest APK from [Releases](https://github.com/UranuQS/SQuartor/releases/latest) (**Android 13+, `arm64-v8a`**). For Android 8–12 devices, use legacy release [`v1.1.2`](https://github.com/UranuQS/SQuartor/releases/tag/v1.1.2).

## Disclaimer

SQuartor is strictly a local reader and generic extension runtime. It does not bundle, host, or provide any third-party content sources or extensions, and has no affiliation with any content provider. Users are solely responsible for any external extensions or content they import.

## License & Acknowledgements

Licensed under [GPL-3.0](LICENSE). Build and development notes are in [README.dev.md](README.dev.md).

Built with [Vitro](https://github.com/itshedimisawi/vitro), [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass), [Framework7 Icons](https://framework7.io/icons/), [Jsoup](https://jsoup.org/), [ArtCNN](https://github.com/Artoriuz/ArtCNN), and [Noto Sans SC](https://fonts.google.com/noto/specimen/Noto+Sans+SC).
