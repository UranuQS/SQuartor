# SQuartor 开发者文档 / Developer Guide

<p>
  <a href="README.md">← 返回用户版 README (中文)</a> ·
  <a href="README.en.md">Back to User README (English)</a>
</p>

## 技术栈 / Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose (`compose-bom:2026.09.00`), Material 3
- **Liquid Glass Rendering**:
  - [Vitro](https://github.com/itshedimisawi/vitro) (`0.1.0`) & [Kyant0 Backdrop](https://github.com/Kyant0/AndroidLiquidGlass) (`2.0.1`) — sealed strictly inside `ui/glass/`
  - Custom single-pass AGSL `RuntimeShader` & shared downsampled hardware `RenderEffect` pre-blur pipeline (`SharedPreBlurredVitroBackdrop`)
- **Typography & Icons**: Unified System Default UI typography (with optional Settings custom local `.ttf`/`.otf`/`.ttc` UI font import & OpenType `fvar` variable-axis weight mapping); Framework7 Icons (`SquartorIcons`)
- **Parsing & Storage**: Streaming EPUB / CBZ / MOBI / PDF / SAF ZIP & TXT engines, Jsoup (`1.18.3`), AndroidX DocumentFile SAF storage
- **Android Targets**: `minSdk = 33`, `targetSdk = 36`, `compileSdk = 37`, ABI `arm64-v8a`, JDK 17, Gradle `9.3.1`, AGP `9.1.1` (Android 8–12 legacy snapshot archived on `legacy/minsdk-26` / `archive/minsdk-26-v1.1.2`)

## 本地构建与测试 / Local Build & Test

### 环境要求 / Prerequisites

- **JDK 17**
- **Android SDK** with Platform 37 (`platforms;android-37.0`) and Build-Tools `37.0.0`
- Set `ANDROID_HOME`, or create an untracked `android/local.properties`:
  ```properties
  sdk.dir=/path/to/Android/Sdk
  ```

### 常用命令 / Commands

```bash
cd android

# 运行全部 JVM / Robolectric / Compose 单元测试（本地 2 进程并行）
./gradlew :app:testDebugUnitTest
./gradlew :app:testDebugUnitTest --tests "*Keyword*"

# 本地极速真机迭代包（正式签名、跳过 R8/LintVital/ArtProfile、仅 arm64-v8a；输出 ../build/app/outputs/apk/devRelease/app-devRelease.apk）
./gradlew :app:assembleDevRelease

# 正式发版 / 最终验收包（全量 R8；输出 ../build/app/outputs/apk/release/app-release.apk）
./gradlew :app:assembleRelease
```

录屏压测、复现快速双返回卡死与新旧包对比见 [真机压测操作手册](docs/PERFORMANCE.md)。仅在用户当轮明确授权后操作手机。

### WSL2 与无线真机调试小抄

- **开发环境**：仓库位于 WSL2 Ubuntu（`/home/Uranu_QS/workspace/squartor`，Windows 访问路径 `\\wsl.localhost\Ubuntu\home\Uranu_QS\workspace\squartor`）；Android 工程根在 `android/`，直接在 WSL 内执行 `git`/`./gradlew` 避免 `dubious ownership` 与 CRLF 问题。
- **目标真机**：魅族 20（`MEIZU_20`，Flyme 12.6.0.0A，Android 16 / API 36，`arm64-v8a`）。无线调试存在多条目时用 `adb -t <transport_id>` 指定；若覆装报 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`，先 `adb shell pm list packages -u | grep squartor` 确认残留再 `adb shell pm uninstall com.squartor.reader` 彻底清理。
- **构建目录瘦身**：`build/` 体积超过 1 GB 时，交接或大重构前可执行 `./gradlew clean`。
- **EPUB 压缩流读取注意**：读取 `ZipFile` 的 `InflaterInputStream` 时，单次 `.read(ByteArray)` 可能在 deflate 块边界提前返回，严禁将单次返回长度直接与 `FileInputStream.read()` 对比。

> 如需在受限网络环境下通过代理下载 Gradle 依赖，请在用户级 `~/.gradle/gradle.properties` 中配置代理，请勿提交到仓库内的 `android/gradle.properties`。

## CI / CD 自动发布

推送匹配 `v*` 的 Git 标签（或在 GitHub Actions 手动触发）将运行 [`.github/workflows/release-apk.yml`](.github/workflows/release-apk.yml)：

1. 配置 JDK 17、Android SDK 37 与 Gradle 9.3.1；
2. 执行完整 `:app:testDebugUnitTest` 单元测试；
3. 执行 `:app:assembleRelease` 构建正式包；
4. 用正式密钥签名并打印证书指纹；
5. 按标签名重命名为 `SQuartor-<tag>.apk` 并生成 `.sha256` 校验文件，自动发布到 GitHub Releases。

### 发布签名 / Release Signing

正式包**必须使用固定密钥**签名。若签名密钥每次构建都变化，已安装旧版本的设备将无法覆盖升级，安装时会提示「应用未安装」。

在仓库 `Settings → Secrets and variables → Actions` 中配置以下四项：

| Secret | 说明 |
| --- | --- |
| `SQUARTOR_KEYSTORE_BASE64` | `.jks` 密钥库文件的 Base64 编码 |
| `SQUARTOR_STORE_PASSWORD` | 密钥库口令 |
| `SQUARTOR_KEY_ALIAS` | 密钥别名 |
| `SQUARTOR_KEY_PASSWORD` | 密钥口令 |

本地构建时也可在 `android/key.properties` 中配置同名项（`storeFile` / `storePassword` / `keyAlias` / `keyPassword`），该文件已被 git 忽略，**切勿提交**。两项均未配置时自动回退 debug 签名，仅用于调试。

- **固定正式证书指纹（SHA-256）**：`40:29:8F:47:55:45:3A:47:1B:C5:3D:7F:28:70:E8:78:79:30:D4:74:A2:DA:E3:0D:8E:DD:F1:71:2F:8E:47:CF`（别名 `squartor`，离线备份 `C:\Users\UranuQS\keystores\squartor-release.jks`）。
- **发版步骤**：① 升级 `android/app/build.gradle.kts` 的 `versionCode` / `versionName` → ② 提交并推送 `main` → ③ `git tag -a v1.x.y -m "说明" && git push origin v1.x.y` 触发 GitHub Actions 自动单测、构建、验签并发布 Release。

> ⚠️ 密钥库文件务必自行离线备份。一旦丢失，后续版本将无法覆盖升级，只能让用户卸载重装。

## 项目结构 / Project Structure

```text
.
├── .github/workflows/       # CI 单元测试与 Release APK 自动发布工作流
├── AGENTS.md                # AI 协作硬性验收铁律（常驻精简版）
├── DESIGN.md                # 全站唯一 UI/动效/参数设计规范（v2.2.0）
├── docs/
│   ├── HANDOFF.md           # 唯一动态交接板（当前基线与活跃待办）
│   ├── design-references/   # iOS 26 实机样张索引与 3 份深度专题契约
│   └── media/               # README 展示资源（Logo 等）
├── scripts/                 # 只读真机媒体拉取脚本（pull_review_media.sh）
├── LICENSE                  # GNU GPL-3.0 开源协议
├── README.md                # 中文用户版主页
├── README.en.md             # English User README
├── README.dev.md            # 本文档（开发者与发版指南）
└── android/
    ├── app/
    │   ├── src/main/
    │   │   ├── kotlin/      # 应用外壳、阅读器、书架、统计、液态玻璃渲染与流式引擎
    │   │   └── res/         # 自适应图标、启动标与主题配置
    │   └── src/test/        # 单元测试、Robolectric、Compose UI 与 16 项架构守门测试
    ├── gradle/wrapper/      # Gradle Wrapper（JAR 与版本配置）
    ├── gradlew              # Unix 构建入口
    ├── gradlew.bat          # Windows 构建入口
    ├── build.gradle.kts
    ├── gradle.properties
    └── settings.gradle.kts
```
