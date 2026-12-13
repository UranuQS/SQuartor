# SQuartor 交接板（唯一动态交接文档 · 2026-12-13）

> 静态规范、真机纪律、签名流程与提交前自检门禁统一见 [AGENTS.md](../AGENTS.md) 与 [UI_DESIGN_SPEC.md](UI_DESIGN_SPEC.md)，本文只维护当前基线、活跃待办与环境小抄。

## 1. 当前基线
- 仓库：`/home/Uranu_QS/workspace/squartor`（WSL2 Ubuntu），Android 工程根在 `android/`。
- 主分支：`main`（工作区干净；已将 12 月 10–11 日验收改动、标注页搜索自引用环闪退修复及 3 个超大文件拆分分别入库）。
- 版本号：`1.1.2`（`versionCode = 7`，`compileSdk = 37` / `targetSdk = 36` / `minSdk = 26`）。
- 代码规模：**210 个主 Kotlin 文件 / ~228.5k 行**（全仓 0 个 >2700 行文件），**43 个测试文件 / ~25.2k 行**。
- 单测基线：**42 套件 / 456 用例 / 0 failures / 0 errors**（`squartor.fastDev=false`，本地 2 进程并行）。
- 目标真机：魅族 20（`MEIZU_20`，序列号 `381QYFER225QE`，Android 16 / API 36，144Hz）。

## 2. 快速迭代与验签小抄
- **日常真机极速迭代包**（正式签名、跳过 R8/LintVital/ArtProfile、仅 `arm64-v8a`，不改脏 `gradle.properties`）：
  ```bash
  cd /home/Uranu_QS/workspace/squartor/android
  timeout 180s ./gradlew :app:assembleDevRelease --console=plain
  # 产物：../build/app/outputs/apk/devRelease/app-devRelease.apk
  ```
- **最终验收 / 发版包**（全量 R8 + 全 ABI）：
  ```bash
  cd /home/Uranu_QS/workspace/squartor/android
  timeout 360s ./gradlew :app:testDebugUnitTest :app:assembleRelease --console=plain
  # 产物：../build/app/outputs/apk/release/app-release.apk
  ```
- **静默覆装模板（仅定位 MEIZU_20，严禁自动拉起或误触其它设备）**：
  ```bash
  TID="$(timeout 10s adb devices -l | awk '/device .*model:MEIZU_20/ { for(i=1;i<=NF;i++) if($i ~ /^transport_id:/){sub(/^transport_id:/,"",$i); print $i; exit} }')"
  timeout 45s adb -t "$TID" install -r /home/Uranu_QS/workspace/squartor/build/app/outputs/apk/devRelease/app-devRelease.apk
  ```

## 3. 活跃待办清单
### A. 性能收尾（严格遵守「像素与时序 100% 等价 + 数据与画面双验收」）
1. **冷启动首帧交互预热**：降低冷启动首次点击大卡片/切页与热态运行之间的首帧差距。
2. **打开书籍系列掉帧排查**：定位并消除展开书籍系列时稳定掉 ~15 帧的热点（重组 / 封面解码 / 离屏合成）。
3. **持续使用与机身发热掉帧优化**：定位应用驻留一段时间后容易跌至 125–130fps 的持续性 GPU/UI 负载来源（如常态重绘、冗余状态订阅、Shader/阴影带宽）。

### B. 工程与测试维护
1. **大文件拆分已完成（本轮）**：
   - `OnlineComicDetailPage.kt`（3839 → 2481 行）拆出 `OnlineComicDetailBodyAndOverlays.kt`（1315 行）；
   - `LegadoSourceRepository.kt`（3027 → 2329 行）拆出 `LegadoSourceMirrorRewriter.kt`（243 行）、`LegadoSourceCloudSync.kt`（251 行）、`LegadoSourceCacheAndMedia.kt`（282 行）；
   - `StatsAnnotationsWall.kt`（2905 → 1058 行）拆出 `StatsAnnotationsModelsAndAggregation.kt`（630 行）、`StatsAnnotationsWallComponents.kt`（1289 行）。
2. **发版前收尾**：本轮迭代定稿后执行全量 R8 `:app:assembleRelease` 与 `apksigner` V2 SHA-256 证书校验，再按需推送 `origin/main` 与打版本 tag。

## 4. 环境小抄
- 抽视频帧与拼图：WSL 原生已装 `/usr/bin/ffmpeg` 与 Python `Pillow`，可直接原地抽帧拼图。
- 用户上传的截图/视频位于 `~/.gemini/antigravity/brain/<conversation-id>/.user_uploaded/`。
- 如需外部测试账号凭据（切勿写入仓库），直接向用户索取。
