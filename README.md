<!-- Language: zh-CN | Audience: user -->

<div align="center">

<img src="docs/media/logo.png" alt="SQuartor Logo" width="128" />

# SQuartor

<h3>一款采用液态玻璃设计的 Android 原生本地电子书、漫画与听书阅读器</h3>

<p>
  <a href="https://github.com/UranuQS/SQuartor/releases/latest"><strong>下载最新版</strong></a> ·
  <a href="#-核心功能">功能一览</a> ·
  <a href="#-隐私与本地优先">隐私说明</a> ·
  <a href="https://github.com/UranuQS/SQuartor/releases">更新日志</a> ·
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

</div>

---

**SQuartor** 是一款基于 **Kotlin + Jetpack Compose** 从零构建的 Android 原生本地阅读器。它围绕 **120Hz–185Hz 高刷液态玻璃动效**、**流式图文排版** 与 **沉浸式漫画 / 听书体验** 设计，书籍与阅读数据完全保存在你的设备本地，**开源、免费、无广告、无埋点**。

## ✨ 核心功能

### 📖 沉浸阅读（EPUB / TXT）
- **原生高速流式引擎**：自研 EPUB / SAF ZIP 与 TXT 流式解析器，自动识别 UTF-8 / GB18030 等常见编码与原生多级目录。
- **高刷硬件排版**：基于原生 `StaticLayout` 分页与无缝连续滚动，支持左右平移、仿真卷页、点按与音量键翻页。
- **精细排版自定义**：支持横排与竖排阅读、内置可变字重字体（`Noto Sans SC`）及自定义 TTF/OTF 字体导入、行距 / 段距 / 页边距微调、简繁互转、独立单书版式覆盖与通用版式一键同步。
- **批注与检索**：支持划词高亮、笔记、书签、脚注弹窗、词典与人物笔记卡，以及全书流式关键词检索。

### 🎨 漫画模式
- **自动漫画识别**：自动识别一页一章 / 纯图集 EPUB 漫画，切换专属整书滚轮进度条，快速流畅定位任意页码。
- **画质与细节增强**：支持适应/双页浏览、局部放大镜与硬件着色器画质增强。

### 📚 智能书架与系列管理
- **自动系列归组**：智能识别中日英多卷轻小说与漫画系列，支持自定义书架分组、长按拖拽排序、批量移动/合并系列与元信息/封面编辑。
- **流畅一镜到底过渡**：从在读页、书架网格、系列合集弹窗或标注卡片打开/退出书籍，全程物理弹簧 Hero 封面直飞与退让景深虚化。
- **多种导入方式**：支持系统文件多选导入、文件夹递归扫描预览（含封面异步淡入与自动去重）以及系统「打开方式」直接导入。

### 🎧 内置听书与 TTS
- **前台听书服务**：支持后台持续朗读、语速调节、定时关闭、进度高亮跟随与锁屏媒体控制。
- **多语音引擎**：支持 Android 系统语音引擎，也支持接入自定义的 OpenAI 兼容 TTS 接口。
- **灵动形变播放器**：支持底部悬浮迷你听书条与点击展开的全屏液态玻璃听书页。

### 📊 阅读统计与无裁切海报墙
- **全周期统计**：按周 / 月 / 年 / 全部维度追踪每日阅读时长、趋势分布与会话记录。
- **无裁切封面海报墙**：基于真实封面比例自动排布的 2D 沉浸式藏书海报墙，支持缩放漫游、单书聚焦、一键导出分享，并可 3D 翻转查看「全部标注墙」与 Markdown 导出。

### 🫧 液态玻璃与多材质外观
- **三种视觉材质**：支持 **液态玻璃（AGSL 实时曲面折射）**、**原生硬件毛玻璃** 与 **纯净质感**，可在设置中自由调节通透度与模糊强度。
- **深浅双模与主题取色**：支持纯黑 OLED 深色模式与纸感浅色模式，支持跟随当前在读书籍封面氛围取色、动态壁纸取色及多套精选主题色。
- **广泛系统兼容**：Android 13+ 享完整 AGSL 实时液态玻璃体验，Android 12 支持硬件毛玻璃，Android 8.0–11 自动优雅降级保持清晰流畅。

### ☁️ 备份与 WebDAV 同步
- **本地归档备份**：一键导出/恢复完整阅读数据备份。
- **WebDAV 云同步**：支持坚果云等标准 WebDAV 服务同步阅读进度与数据。

---

## 🔒 隐私与本地优先

- **100% 本地优先**：你的书籍文件、阅读进度、书签、笔记与统计数据默认仅保存在设备本地存储中。
- **零广告、零追踪**：不包含任何广告联盟、行为分析、推送或第三方崩溃上报 SDK。
- **按需联网**：应用平时完全离线运行，仅在你主动使用 **WebDAV 同步** 或 **自定义在线 TTS 接口** 时才会发起对应网络请求。

---

## 📥 下载与安装

前往 **[GitHub Releases](https://github.com/UranuQS/SQuartor/releases/latest)** 下载最新的 `SQuartor-*.apk` 直接安装即可。

- **系统要求**：Android 8.0（API 26）及以上，支持 `arm64-v8a`（主流真机）与 `x86_64`（模拟器）。
- **推荐体验**：Android 13+ 及 120Hz 以上高刷屏幕设备可获得完整的实时液态玻璃折射与高刷动效。

---

## 📈 Star History

<p align="center">
  <a href="https://star-history.com/#UranuQS/SQuartor&Date">
    <img src="https://api.star-history.com/svg?repos=UranuQS/SQuartor&type=Date" alt="Star History Chart" width="600" />
  </a>
</p>

---

## 📜 开源协议与致谢

本项目原创代码基于 **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)** 协议开源。

感谢以下优秀开源项目与字体的支持：
- [Vitro](https://github.com/itshedimisawi/vitro) & [AndroidLiquidGlass / Backdrop](https://github.com/Kyant0/AndroidLiquidGlass) — 液态玻璃与实时光学折射组件
- [Jsoup](https://jsoup.org/) — HTML / XHTML 解析支持
- [Noto Sans SC](https://fonts.google.com/noto/specimen/Noto+Sans+SC) — 内置思源黑体可变字体
- [Jetpack Compose](https://developer.android.com/compose) — 现代 Android 声明式 UI 框架

> 如需从源码自行编译、运行单元测试或了解项目架构，请查阅 **[开发者文档 (README.dev.md)](README.dev.md)**。
