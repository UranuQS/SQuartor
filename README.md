<!-- Language: zh-CN | Audience: user -->

<div align="center">

<img src="docs/media/logo.png" alt="SQuartor Logo" width="120" />

# SQuartor

<h3>采用实时液态玻璃设计的 Android 原生本地阅读器</h3>
<p><strong>EPUB（流式 & 图文固定版式） · TXT · PDF · MOBI · CBZ 漫画 · 内置听书</strong></p>

<p>
  <a href="https://github.com/UranuQS/SQuartor/releases/latest"><strong>下载最新版</strong></a> ·
  <a href="#-界面预览">界面预览</a> ·
  <a href="#-核心亮点">核心亮点</a> ·
  <a href="#-支持格式">支持格式</a> ·
  <a href="#-隐私与本地优先">隐私说明</a> ·
  <a href="https://github.com/UranuQS/SQuartor/issues">问题反馈</a>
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
  <strong>简体中文</strong> · <a href="README.en.md">English</a>
  &nbsp;&nbsp;|&nbsp;&nbsp;
  <strong>用户版</strong> · <a href="README.dev.md">开发者文档</a>
</p>

<br />

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/home-dark.webp" alt="在读 · 深色液态玻璃" width="100%" /><br />
      <sub><strong>在读 · 深色液态玻璃</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/shelf-series-light.webp" alt="书架 · 系列液态玻璃弹窗" width="100%" /><br />
      <sub><strong>书架 · 系列折射弹窗</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/reader-aa-dark.webp" alt="阅读 · 液态玻璃版式面板" width="100%" /><br />
      <sub><strong>阅读 · 液态玻璃版式</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/stats-poster-wall.webp" alt="统计 · 无裁切藏书海报墙" width="100%" /><br />
      <sub><strong>统计 · 无裁切海报墙</strong></sub>
    </td>
  </tr>
</table>

</div>

---

**SQuartor** 是一款基于 **Kotlin + Jetpack Compose** 从零打造的 Android 原生本地阅读器。它围绕 **120Hz–185Hz 高刷实时液态玻璃动效**、**全格式高速本地引擎** 与 **为轻小说 / 竖排 / 漫画 / 图文画册深度打磨的阅读体验** 设计。所有书籍与阅读记录完全保存在你的设备本地，**开源、免费、无广告、无埋点**。

## ✨ 核心亮点

### 🫧 实时液态玻璃与高刷物理动效
- **三种视觉材质随心切换**：支持 **液态玻璃（AGSL 实时曲面折射）**、**原生硬件毛玻璃** 与 **纯净质感**，可在设置中自由调节通透度与模糊强度。
- **一镜到底空间过渡**：从在读页、书架网格、系列合集弹窗或标注卡片打开/退出书籍，全程物理弹簧 Hero 封面直飞与退让景深虚化；顶部胶囊与弹窗支持流畅的双弹簧液态形变。
- **深浅双模与氛围滤镜**：纯黑 OLED 深色模式与纸感浅色模式无缝切换，支持跟随当前在读书籍封面的多款背景滤镜、动态壁纸取色及精选主题色。
- **广泛系统兼容**：Android 13+ 完整呈现 AGSL 实时液态玻璃，Android 12 支持原生毛玻璃，Android 8.0–11 自动优雅降级保持清晰流畅。

### 📖 全格式阅读与真·文字竖排
- **高速流式文本引擎**：自研 EPUB / MOBI / TXT 流式解析器，自动识别 UTF-8 / GB18030 等常见编码与原生多级目录，大文件秒开不卡顿。
- **横排与真·竖排精排**：原生硬件排版支持**横排 / 竖排**自由切换——竖排完整支持**右起左翻、纵中横、竖排标点旋转、从右向左阅读进度条**，并同步适配覆盖、平移、**仿真卷页**与**右向连续滚动**。
- **精细化排版与字体**：内置可变字重字体（`Noto Sans SC`）并支持自定义 TTF/OTF 字体导入；提供三标签液态玻璃 `Aa` 面板微调字号、字重、行距、段距、字距、页边距，支持词级无损简繁互转、独立单书版式覆盖与通用版式同步。
- **沉浸批注、插图库与检索**：支持划词多色高亮（自定义色义）、笔记、书签、脚注弹窗、词典与人物笔记卡、**书内彩页/插图网格画廊**以及全书流式关键词检索。

### 🎨 图文画册、漫画与 PDF 专属体验
- **固定版式图文 EPUB**：内置双路并行光栅化引擎与智能预热，精准还原精装画册、绘本与杂志书的原始图文坐标排版，快速翻页流畅跟手。
- **漫画与 PDF 深度适配**：自动识别纯图集 EPUB 漫画、CBZ 压缩包与 PDF，提供缩略图网格目录、整书滚轮进度条、日漫右翻模式、双页/适应浏览、**长按局部放大镜**与着色器画质增强。

### 📚 智能书架与多卷系列管理
- **自动系列收纳**：智能识别中日英多卷轻小说与漫画系列，支持网格/列表双视图自动记忆、长按拖拽排序、批量移动/合并系列以及元信息/封面编辑。
- **自定义书架分类**：自由新建与重命名书架，空书架及悬浮 `+` 导入书籍自动归入当前书架；支持系统多选导入、文件夹递归扫描预览（自动去重）以及系统「打开方式」直接导入。

### 📊 无裁切藏书海报墙 & 标注墙
- **全周期阅读统计**：按周 / 月 / 年 / 全部维度追踪每日阅读时长、连续打卡与柱状趋势，支持单书聚焦卡片查看阅读占比并一键继续阅读。
- **无裁切 2D 海报墙**：保留每本书原始封面比例自动排布的沉浸式藏书海报墙，支持按单本/按系列切换、缩放漫游与一键导出高清分享海报。
- **3D 翻转标注墙**：一键 3D 翻转进入全书标注与书签聚合墙，支持筛选、定位原文与 Markdown 一键导出。

### 🎧 内置听书与 ☁️ WebDAV 同步
- **前台听书服务**：支持后台持续朗读、语速调节、定时关闭、进度高亮跟随与锁屏媒体控制；兼容 Android 系统 TTS 与自定义 OpenAI 兼容语音接口，支持底部迷你听书条平滑展开为全屏液态玻璃听书页。
- **本地备份与云同步**：支持一键导出/恢复本地完整归档备份，也可接入坚果云等标准 WebDAV 服务同步阅读进度、书签、书架分类与阅读时长。

---

## 🖼️ 界面预览

<div align="center">
<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/home-light.webp" alt="在读 · 浅色氛围滤镜" width="100%" /><br />
      <sub><strong>在读 · 浅色氛围滤镜</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/shelf-grid-light.webp" alt="书架 · 三列网格封面墙" width="100%" /><br />
      <sub><strong>书架 · 三列封面墙</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/reader-toc-dark.webp" alt="阅读 · 液态玻璃目录与标注" width="100%" /><br />
      <sub><strong>阅读 · 目录与标注浮层</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/media/screenshots/stats-focus-dark.webp" alt="统计 · 单书聚焦卡片" width="100%" /><br />
      <sub><strong>统计 · 单书聚焦与占比</strong></sub>
    </td>
  </tr>
</table>
</div>

---

## 📂 支持格式

| 格式 | 引擎特性 |
| :--- | :--- |
| **EPUB（流式）** | 原生流式解析、多级目录、彩页插图库、横/竖排精排、仿真卷页、批注与听书 |
| **EPUB（固定版式）** | 完整还原画册/绘本原始图文排版，双路并行渲染与提前预热 |
| **TXT** | 流式分章与自动编码识别（UTF-8 / GB18030 等）、大文件秒开 |
| **MOBI** | 原生流式解析、封面与元数据提取、内嵌插图与精排阅读 |
| **PDF** | 缩略图网格目录、漫画式 `Aa` 面板、画质增强与长按放大镜 |
| **CBZ / 漫画 EPUB** | 整书滚轮进度条、日漫右翻、适应/双页浏览、局部放大镜与画质增强 |

---

## 🔒 隐私与本地优先

- **100% 本地优先**：书籍文件、阅读进度、书签、笔记与统计数据默认仅保存在你的设备本地。
- **零广告、零追踪**：不包含任何广告联盟、行为分析、推送或第三方统计 SDK。
- **按需联网**：平时完全离线运行，仅在你主动配置 **WebDAV 云同步** 或 **自定义在线 TTS 接口** 时才会发起对应网络请求。

---

## 📥 下载与安装

前往 **[GitHub Releases](https://github.com/UranuQS/SQuartor/releases/latest)** 下载最新的 `SQuartor-*.apk` 直接安装即可。

- **系统要求**：Android 8.0（API 26）及以上，支持 `arm64-v8a`（主流真机）与 `x86_64`（模拟器）。
- **推荐体验**：Android 13+ 及 120Hz 以上高刷屏幕设备可获得完整的实时 AGSL 液态玻璃折射与高刷动效。

---

## 📜 开源协议与致谢

本项目原创代码基于 **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)** 协议开源。

感谢以下优秀开源项目与字体的支持：
- [Vitro](https://github.com/itshedimisawi/vitro) & [AndroidLiquidGlass / Backdrop](https://github.com/Kyant0/AndroidLiquidGlass) — 实时液态玻璃与光学折射组件
- [Jsoup](https://jsoup.org/) — HTML / XHTML 解析支持
- [Noto Sans SC](https://fonts.google.com/noto/specimen/Noto+Sans+SC) — 内置思源黑体可变字体
- [Jetpack Compose](https://developer.android.com/compose) — 现代 Android 声明式 UI 框架

> 如需从源码自行编译、运行单元测试或了解项目架构，请查阅 **[开发者文档 (README.dev.md)](README.dev.md)**。
