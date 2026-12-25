<!-- Language: zh-CN | Audience: user -->

<div align="center">

<img src="docs/media/logo.png" alt="SQuartor" width="96" />

# SQuartor

中文 | [English](README.en.md)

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

<h3>使用 Kotlin 与 Jetpack Compose 开发的 Android 本地阅读器</h3>

<p>
  <img src="docs/media/showcase/card-1.webp" width="32.4%" alt="书架系列液态玻璃弹窗" />
  <img src="docs/media/showcase/card-2.webp" width="32.4%" alt="浅色与深色模式对比" />
  <img src="docs/media/showcase/card-3.webp" width="32.4%" alt="阅读版式与液态玻璃浮层" />
</p>

<p>
  <img src="docs/media/showcase/wide-light.webp" width="98.5%" alt="浅色模式预览：在读、书架系列弹窗、封面海报墙" />
</p>

<p>
  <img src="docs/media/showcase/wide-dark.webp" width="98.5%" alt="深色模式预览：在读、列表书架、目录与标注" />
</p>

</div>

## 功能

- **格式**：EPUB（流式 / 固定版式）、TXT、PDF、MOBI、CBZ
- **排版**：横排 / 竖排（纵中横、右起左翻、横竖切换零进度漂移）、覆盖 / 平移 / 仿真 / 滚动、自定义本地字体（支持 OpenType 可变字体 `fvar` 字重映射）、简繁转换
- **书架**：多卷系列自动归组、自定义书架与独立手动拖拽排序、网格 / 列表视图、文件夹扫描导入
- **阅读**：划词高亮、笔记、书签、人物卡、书内插图库、全书搜索
- **漫画与 PDF**：缩略图目录、日漫右翻、长按放大镜、ArtCNN / AGSL 实时画质增强
- **统计与同步**：阅读统计、无裁切封面海报墙、标注墙（导出 Markdown）、本地备份、WebDAV 与 S3 / Cloudflare R2 / OSS / COS 云同步（支持进度、标注、书籍文件与自定义字体同步）
- **外观**：iOS 26 风格实时折射液态玻璃（AGSL 预模糊管线）、深浅纯净画布与双引擎预测性返回
- **扩展容器**：可选导入第三方外部阅读扩展脚本与规则（默认纯净本地阅读器，不内置任何内容源）

## 下载

前往 [Releases](https://github.com/UranuQS/SQuartor/releases/latest) 下载安装，要求 **Android 13+（`arm64-v8a`）**。Android 8–12 设备可下载历史归档版本 [`v1.1.2`](https://github.com/UranuQS/SQuartor/releases/tag/v1.1.2)。

## 免责声明

SQuartor 仅作为本地阅读器与通用扩展容器，不内置、不提供、亦不托管任何第三方书源、图源或内容站点；所有扩展脚本与内容均由用户自行导入与管理，与本项目开发者无任何关联。

## 致谢与协议

基于 [GPL-3.0](LICENSE) 开源，编译与开发说明见 [README.dev.md](README.dev.md)。

感谢 [Vitro](https://github.com/itshedimisawi/vitro)、[AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)、[Framework7 Icons](https://framework7.io/icons/)、[Jsoup](https://jsoup.org/)、[ArtCNN](https://github.com/Artoriuz/ArtCNN)、[Noto Sans SC](https://fonts.google.com/noto/specimen/Noto+Sans+SC)。
