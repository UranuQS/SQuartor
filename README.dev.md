# SQuartor 开发者文档 / Developer Guide

<p>
  <a href="README.md">← 返回用户版 README (中文)</a> ·
  <a href="README.en.md">Back to User README (English)</a>
</p>

## 技术栈 / Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose (`compose-bom:2026.09.00`), Material 3
- **Liquid Glass Rendering**:
  - [Vitro](https://github.com/itshedimisawi/vitro) (`0.1.0`)
  - [Kyant0 Backdrop](https://github.com/Kyant0/AndroidLiquidGlass) (`2.0.1`)
  - Custom single-pass AGSL `RuntimeShader` & shared downsampled hardware `RenderEffect` pre-blur pipeline (API 33+ with graceful fallback on API 26–32)
- **Parsing & Storage**: Streaming EPUB / SAF ZIP & TXT engines, Jsoup (`1.18.3`), AndroidX DocumentFile SAF storage
- **Android Targets**: `minSdk = 26`, `targetSdk = 36`, `compileSdk = 37`, JDK 17, Gradle `9.3.1`, AGP `9.1.1`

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

# 运行全部 JVM / Robolectric / Compose 单元测试
./gradlew :app:testDebugUnitTest

# 构建 Release APK（产物输出到 ../build/app/outputs/apk/release/app-release.apk）
./gradlew :app:assembleRelease
```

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

> ⚠️ 密钥库文件务必自行离线备份。一旦丢失，后续版本将无法覆盖升级，只能让用户卸载重装。

## 项目结构 / Project Structure

```text
.
├── .github/workflows/       # CI 单元测试与 Release APK 自动发布工作流
├── docs/media/              # README 展示资源（Logo 等）
├── LICENSE                  # GNU GPL-3.0 开源协议
├── README.md                # 中文用户版主页
├── README.en.md             # English User README
├── README.dev.md            # 本文档（开发者指南）
└── android/
    ├── app/
    │   ├── src/main/
    │   │   ├── assets/      # 内置 NotoSansSC-VF 可变字体
    │   │   ├── kotlin/      # 应用外壳、阅读器、书架、统计、液态玻璃渲染与流式引擎
    │   │   └── res/         # 自适应图标、深浅纯黑白启动矢量标与主题配置
    │   └── src/test/        # 单元测试、Robolectric 与 Compose UI 回归测试
    ├── gradle/wrapper/      # Gradle Wrapper（JAR 与版本配置）
    ├── gradlew              # Unix 构建入口
    ├── gradlew.bat          # Windows 构建入口
    ├── build.gradle.kts
    ├── gradle.properties
    └── settings.gradle.kts
```
