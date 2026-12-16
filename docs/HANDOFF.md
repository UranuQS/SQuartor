# SQuartor 交接板（唯一动态交接文档 · 2026-12-16）

> 静态规范、真机纪律、签名流程与提交前自检门禁统一见 [AGENTS.md](../AGENTS.md) 与 [UI_DESIGN_SPEC.md](UI_DESIGN_SPEC.md)，本文只维护当前基线、阶段交接、防回归护栏与活跃待办。

## 1. 当前基线与分支状态
- 仓库：`/home/Uranu_QS/workspace/squartor`（WSL2 Ubuntu），Android 工程根在 `android/`。
- 主开发分支：`main`（已 fast-forward 合入 `ai/gemini` 的 `37662ef` 全部改动，并完成单测断言对齐与 0 Kotlin 编译警告修整）。
- 沙盒分支：`ai/gemini`（保留作为外部 App 经 MCP 接入的受限开发分支；每次在 `main` 收尾后执行 `git branch -f ai/gemini main` 同步基线，外部 App 开发完毕再合回 `main`）。历史已合入冗余分支已清理，早期未合入实验分支 `refactor/glasmio-ui` 已归档为 Tag `archive/refactor-glasmio-ui-20261213`。
- 单测基线：**489 用例 / 0 failures / 0 errors / 0 Kotlin 编译警告**（`squartor.fastDev=false`）。
- 配置文件：`android/gradle.properties` 保持 `squartor.fastDev=false`。
- 版本号：`1.1.2`（`versionCode = 7`，`compileSdk = 37` / `targetSdk = 36` / `minSdk = 26`）。
- 目标真机：魅族 20（`MEIZU_20`，序列号 `381QYFER225QE`，Android 16 / API 36，144Hz）。
- 真机最新包：已静默安装包含本轮全部改动（含 `largeSheetMode` 液态玻璃收起物理与阅读进度防饿死落盘）的正式 Release APK（`app-release.apk`，19.1MB）。

## 2. 本轮已完成改动（2026-12-16 · `ai/gemini`）
1. **顶栏返回球分离与 2D 橡皮筋拖拽规范化**
   - `MainSharedTopBar.kt` / `MainSharedTopBarComponents.kt` / `MainTopLeftCapsule.kt` / `MainTopLeftCapsuleSlots.kt` / `MainTopRightCapsule.kt`：为 `sharedTopRightCapsuleInteractive` 增加 `clickEnabled`，恢复 `[ ‹ ]` 与展示态标题胶囊的 2D 橡皮筋拖拽；`追更` 与 `最近阅读` 顶栏统一拆分为 `44×44dp` 返回圆球 + `8.dp` 间距 + 非点击可拖拽标题胶囊；`[ ‹ ]` 显隐改用 `animateFloatAsState` + `wrapContentSize(unbounded = true)` + `CompositingStrategy.ModulateAlpha` + `shadowScale = clampedReveal` 消除阴影裁剪突变；同步写入 `docs/UI_DESIGN_SPEC.md` §6.7。
2. **最近阅读 / 追更底栏与标题精简**
   - `RecentReadingFullScreenPage.kt`：底部小 Dock 选项改为 `全部 | 本地 | 在线`。
   - `OnlineComicUpdatesComponents.kt`：页面标题精简为 `追更`；剥离 `StandaloneFloatingSegmentedMiniDock` 自带的 `MINI_DOCK_OVERFLOW_PAD`（`18.dp`）外包 `Box(width = segPillWidthDp, height = MINI_DOCK_HEIGHT)` + `wrapContentSize(unbounded = true)`，使底部双 Dock 作为整体严格水平居中。
3. **书架居中过滤胶囊与瀑布流取色锚定**
   - `FloatingBottomMiniDockStandalone.kt` / `ShelfStraddlingFilterPill.kt`：`[ 在读 | 未读 | 全部 | N 本 ]` 样式统一为顶部胶囊同款白灰字与浅色玻璃。
   - `ShelfScreen.kt`：书架瀑布流取色锚定当前书架「在读」第一本书且不再跳过无封面书（切换 在读/未读/全部 不再跳色，仅切书架时变更；无封面时自动回退主题色与 Tab 0 一致）。
4. **阅读器液态玻璃阴影修复与大卡片收起物理对齐 iOS 26/27**
   - `SinglePassAgslPopoverGlass.kt` / `ReaderDockBar.kt` / `ReaderDockTitleAndBookCapsule.kt`：`useOpposingGradientUnion` 路径的 `shadowT` 改为跟踪 `snap.openProgress`，并为阅读器 Dock 按钮/书名胶囊/章节条补齐 `CompositingStrategy.ModulateAlpha`，根治收起时的阴影突变。
   - `GlasmioLiquidMenuMorph.kt`：重构 `largeSheetMode = true` 的 `configureCollapse()`——恢复中段液滴成球（`width/height -> destination.width`，`radiusX/Y -> destination.width * 0.5f`）、错速弹性弹簧（`CollapseSpring` / `SheetClosePosYSpring 0.82` / `SheetCloseShapeSpring 0.84` / `SheetCloseRadiusSpring 0.86` / `SheetCloseSrcSpring 0.86`）、完整 `20dp` 双叶 `smooth-min` 粘连、克制吸附冲量（`kick -32` / `sourceKick +16`），并恢复 `portalBlur = 1.0f` 与提速 `SheetCloseContentSpring (1.0, 0.20×)`，使书籍详情/插图/搜索大卡片收起手感对齐 `PageWheel`。
5. **阅读进度防饿死后台定期落盘**
   - `AppViewModel.kt` / `AppViewModelAudioHandlers.kt`：增加非饿死后台 checkpoint（`scheduleActiveReadingDiskCheckpoint()`），避免连续翻页不断重置防抖计时器导致新包覆盖安装/进程被杀时进度回退数页。
6. **其余关联整理**
   - Apple 风格分类弹窗组件拆出 `AppleCategorySheetComponents.kt`，并同步更新 `LiquidGlass*` / `Online*` / `Shelf*` / `BugfixAndPerformanceRegressionPart3Test.kt`。

## 3. 防回归护栏（继续开发时勿破坏）
- **带 alpha 动画的玻璃/阴影层必须设 `CompositingStrategy.ModulateAlpha`**，否则 HWUI 离屏 FBO 会在 `alpha < 1f` 时把外阴影裁成硬矩形，导致收起/入场最后一帧阴影突变（见 `docs/UI_DESIGN_SPEC.md` §6.7）。
- **`StandaloneFloatingSegmentedMiniDock` 内部自带 `18.dp` `MINI_DOCK_OVERFLOW_PAD`**，放进水平 `Row` 与其他胶囊组合居中时，必须用真实可视尺寸 `Box` + `wrapContentSize(unbounded = true)` 包裹后再排布。
- **`GlasmioLiquidMenuMorph.kt` 的 `largeSheetMode` 收起不要改回同频高阻尼直线缩放**；若需微调手感，保持 `x/y/shape/radius/src` 错速与中段圆角膨胀，且 `collapsedDiameter = min(target.w, target.h) * 0.92f` 保证 `visuallyCollapsed()` 稳定收敛。

## 4. 待真机验收与后续待办
### A. 立即验收（基于 `37662ef` 已装真机包）
1. 实测阅读器**书籍详情、书内插图、全书搜索**三个大卡片的收起动效，确认是否已与翻页（`PageWheel`）的液态玻璃收起质感一致、无过冲或残影。
2. 连续翻页后覆盖安装新包，确认阅读进度不再回退到前几页。
3. 阶段定稿或发版前执行全量 R8 `:app:assembleRelease` + `apksigner` V2 SHA-256 验签。

### B. 性能收尾（沿用基线，严格遵守「像素与时序 100% 等价 + 数据与画面双验收」）
1. **冷启动首帧交互预热**：降低冷启动首次点击大卡片/切页与热态运行之间的首帧差距。
2. **打开书籍系列掉帧排查**：定位并消除展开书籍系列时稳定掉 ~15 帧的热点（重组 / 封面解码 / 离屏合成）。
3. **持续使用与机身发热掉帧优化**：定位应用驻留一段时间后容易跌至 125–130fps 的持续性 GPU/UI 负载来源。

## 5. 快速迭代与验签小抄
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
- **环境小抄**：WSL 原生已装 `/usr/bin/ffmpeg` 与 Python `Pillow`，可直接原地抽帧拼图；用户上传的截图/视频位于 `~/.gemini/antigravity/brain/<conversation-id>/.user_uploaded/`。
