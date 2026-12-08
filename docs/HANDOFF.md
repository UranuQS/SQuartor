# SQuartor 交接板（唯一动态交接文档 · 2026-12-09）

> 静态规范、真机纪律、签名流程与提交前自检门禁统一见 [AGENTS.md](../AGENTS.md) 与 [UI_DESIGN_SPEC.md](UI_DESIGN_SPEC.md)，本文只维护当前基线、活跃待办与环境小抄。

## 1. 当前基线
- 仓库：`/home/Uranu_QS/workspace/squartor`（WSL2 Ubuntu），Android 工程根在 `android/`。
- 主分支：`main`（与 `ai/gemini` 同步，本地领先 `origin/main`，按需推送），工作区干净。
- 版本号：`1.1.2`（`versionCode = 7`）。
- 单测基线：**41 套件 / 440 用例 / 0 failures / 0 errors**（本地 2 进程并行）。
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
- **静默覆装模板（隔离 ADB 端口 5038，仅定位 MEIZU_20，严禁自动拉起）**：
  ```bash
  ADB=/home/Uranu_QS/Android/Sdk/platform-tools/adb
  "$ADB" -P 5038 nodaemon server </dev/null >/dev/null 2>&1 & ADB_PID=$!
  trap '"$ADB" -P 5038 kill-server >/dev/null 2>&1; kill $ADB_PID 2>/dev/null' EXIT
  sleep 1.2
  TID="$("$ADB" -P 5038 devices -l | awk '/device .*model:MEIZU_20/ { for(i=1;i<=NF;i++) if($i ~ /^transport_id:/){sub(/^transport_id:/,"",$i); print $i; exit} }')"
  "$ADB" -P 5038 -t "$TID" install -r <APK_PATH>
  ```

## 3. 活跃待办清单
### A. 真机显示收口（3 项）
1. **阅读器「书籍信息弹窗 ↔ 在线详情页」双封面重影与关闭错位**（`ReaderBookInfoPanel.kt`、`ReaderOverlayChrome.kt`、`MainAppShell.kt`、`MainModalsAndHelpers.kt`、`OnlineComicDetailPage.kt`）。
2. **退出阅读器返回在线详情页时目录块亮度跳变**（`OnlineComicDetailPage.kt`、`OnlineComicDetailShelfAndChapters.kt`、`OnlineDetailDirectorySections.kt`、`MainReaderHeroCoordinator.kt`）。
3. **探索页分页栏加载圈压线确认**（`OnlineComicBrowseChrome.kt` 已将中槽权重调至 `1.36f`，待真机复测）。

### B. 工程减肥与回归单测
1. **超大文件瘦身与横向去重（阶段已完成）**：已完成 8 个 >2600 行巨无霸文件拆分（全仓 0 个 >3000 行文件）及 3 轮无副作用横向去重（阅读器快速滚动条核心、双面 3D 翻卡原语 `DualFace3DFlipPrimitives.kt`、设置页嵌套子卡变形控制器 `SettingsNestedChildMorphController`、在线内联评论复用、目录书签/标注左滑删除容器；三轮去重净减 742 行）。后续如有余力可继续收口 `LiquidNavigationDock` 重复动作球或音视频焦点管理。
2. **补齐回归单测**：单话多页漫画目录滚动条 `totalCount`、`pendingChapterIndexByBookId`、`deferredReorderBusy` 期间延迟提交 `_books`、`StatsTypographicCoverCache`、`buildMatrixSearchUrlOverride`。

## 4. 环境小抄
- 抽视频帧与拼图：WSL 原生已装 `/usr/bin/ffmpeg`（8.0.1）与 Python `Pillow`（12.1.1），可直接在 WSL 内 `ffmpeg -i <video> ...` 原地抽帧并用 `PIL` 拼触点图，无需再跨盘拷贝至 Windows 临时目录。
- 用户上传的截图/视频位于 `~/.gemini/antigravity/brain/<conversation-id>/.user_uploaded/`。
- 如需外部测试账号凭据（切勿写入仓库），直接向用户索取。
