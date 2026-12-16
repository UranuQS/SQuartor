# SQuartor 交接板（唯一动态交接文档 · 2026-12-16）

> 静态规范、真机纪律、签名流程与提交前自检门禁统一见 [AGENTS.md](../AGENTS.md) 与 [UI_DESIGN_SPEC.md](UI_DESIGN_SPEC.md)，本文只维护当前基线、阶段交接、防回归护栏与活跃待办。

## 1. 当前基线与分支状态
- 仓库：`/home/Uranu_QS/workspace/squartor`（WSL2 Ubuntu），Android 工程根在 `android/`。
- 主开发分支：`main`（已合入 `37662ef` 并完成 12 月 16 日阅读器大卡片收起 144Hz 去卡顿、顶底栏常驻同步与低惯性阻尼校准，真机实测验收满意）。
- 沙盒分支：`ai/gemini`（保留作为外部 App 经 MCP 接入的受限开发分支；已同步至最新 `main`，每次本地收尾后执行 `git branch -f ai/gemini main` 保持平齐）。历史已合入冗余分支已清理，早期未合入实验分支 `refactor/glasmio-ui` 已归档为 Tag `archive/refactor-glasmio-ui-20261213`。
- 单测基线：**49 套件 / 490 用例 / 0 failures / 0 errors / 0 Kotlin 编译警告**（`squartor.fastDev=false`）。
- 配置文件：`android/gradle.properties` 保持 `squartor.fastDev=false`。
- 版本号：`1.1.2`（`versionCode = 7`，`compileSdk = 37` / `targetSdk = 36` / `minSdk = 26`）。
- 目标真机：魅族 20（`MEIZU_20`，序列号 `381QYFER225QE`，Android 16 / API 36，144Hz）。
- 真机最新包：已静默安装包含本轮阅读器大卡片收起修整的正式签名迭代包（`app-devRelease.apk`）。

## 2. 本轮已完成改动（2026-12-16 · `ai/gemini`）
1. **顶栏返回球分离与 2D 橡皮筋拖拽规范化**
   - `MainSharedTopBar.kt` / `MainSharedTopBarComponents.kt` / `MainTopLeftCapsule.kt` / `MainTopLeftCapsuleSlots.kt` / `MainTopRightCapsule.kt`：为 `sharedTopRightCapsuleInteractive` 增加 `clickEnabled`，恢复 `[ ‹ ]` 与展示态标题胶囊的 2D 橡皮筋拖拽；`追更` 与 `最近阅读` 顶栏统一拆分为 `44×44dp` 返回圆球 + `8.dp` 间距 + 非点击可拖拽标题胶囊；`[ ‹ ]` 显隐改用 `animateFloatAsState` + `wrapContentSize(unbounded = true)` + `CompositingStrategy.ModulateAlpha` + `shadowScale = clampedReveal` 消除阴影裁剪突变；同步写入 `docs/UI_DESIGN_SPEC.md` §6.7。
2. **最近阅读 / 追更底栏与标题精简**
   - `RecentReadingFullScreenPage.kt`：底部小 Dock 选项改为 `全部 | 本地 | 在线`。
   - `OnlineComicUpdatesComponents.kt`：页面标题精简为 `追更`；剥离 `StandaloneFloatingSegmentedMiniDock` 自带的 `MINI_DOCK_OVERFLOW_PAD`（`18.dp`）外包 `Box(width = segPillWidthDp, height = MINI_DOCK_HEIGHT)` + `wrapContentSize(unbounded = true)`，使底部双 Dock 作为整体严格水平居中。
3. **书架居中过滤胶囊与瀑布流取色锚定**
   - `FloatingBottomMiniDockStandalone.kt` / `ShelfStraddlingFilterPill.kt`：`[ 在读 | 未读 | 全部 | N 本 ]` 样式统一为顶部胶囊同款白灰字与浅色玻璃。
   - `ShelfScreen.kt`：书架瀑布流取色锚定当前书架「在读」第一本书且不再跳过无封面书（切换 在读/未读/全部 不再跳色，仅切书架时变更；无封面时自动回退主题色与 Tab 0 一致）。
4. **阅读器液态玻璃大卡片收起 144Hz 去卡顿、顶底栏同步与低惯性物理校准（真机已验收）**
   - `ReaderMorphingSheetHost.kt`：`sheetContentFreezeLayer` 改用轻量 `LayerCompositingStrategy.Auto` 被动保鲜 DisplayList（消除收起第 0 帧 9MB `Offscreen` FBO 分配卡顿与 draw 期状态翻转重绘），并将同排按钮显现窗口提前至 `boundsT: 0.55 -> 0.05` `smoothstep`。
   - `ReaderOverlayChrome.kt` / `ReaderChromeTopAndFooter.kt`：HUD 激活期内保持顶栏 `ChromeTopBarHost` 与底栏 `ReaderBottomDockBar` 常驻免重挂载，改由 144Hz GPU `graphicsLayer(CompositingStrategy.ModulateAlpha)` 随卡片收缩同步柔滑归位，并给顶栏侧球补齐 `ModulateAlpha`。
   - `GlasmioLiquidMenuMorph.kt` / `SinglePassAgslPopoverGlass.kt`：为 `largeSheetMode` 校准高阻尼错速收起弹簧（`PosX 0.98/0.38×`、`PosY 0.96/0.42×`、`Shape 0.94/0.42×`、`Aspect 0.94/0.40×`、`Radius 0.92/0.34×`、`Src 0.96/0.36×`）、收敛大卡片冲量（`kick = 0f`、`sourceKick = +3.5dp`）根治宿体甩飞过冲，支持横向宽胶囊（书籍详情/插图/搜索）按 `0.92×` 同心跑道胶囊收尾，并给 `shadowT` 补上几何尺寸托底 `geomShadowFloor`。
   - `LiquidGlassPopupPhysicsTest.kt`：新增横向宽胶囊大卡片收起与 `<= 14px` 过冲防回归单测。
5. **阅读进度防饿死后台定期落盘**
   - `AppViewModel.kt` / `AppViewModelAudioHandlers.kt`：增加非饿死后台 checkpoint（`scheduleActiveReadingDiskCheckpoint()`），避免连续翻页不断重置防抖计时器导致新包覆盖安装/进程被杀时进度回退数页。
6. **其余关联整理**
   - Apple 风格分类弹窗组件拆出 `AppleCategorySheetComponents.kt`，并同步更新 `LiquidGlass*` / `Online*` / `Shelf*` / `BugfixAndPerformanceRegressionPart3Test.kt`。

## 3. 防回归护栏（继续开发时勿破坏）
- **带 alpha 动画的玻璃/阴影层必须设 `CompositingStrategy.ModulateAlpha`**，否则 HWUI 离屏 FBO 会在 `alpha < 1f` 时把外阴影裁成硬矩形，导致收起/入场最后一帧阴影突变（见 `docs/UI_DESIGN_SPEC.md` §6.7）。
- **`StandaloneFloatingSegmentedMiniDock` 内部自带 `18.dp` `MINI_DOCK_OVERFLOW_PAD`**，放进水平 `Row` 与其他胶囊组合居中时，必须用真实可视尺寸 `Box` + `wrapContentSize(unbounded = true)` 包裹后再排布。
- **`GlasmioLiquidMenuMorph.kt` 的 `largeSheetMode` 收起需保持「液滴圆角塑形 + 低惯性克制阻尼」平衡**：不要改回同频直线缩放，也不要在 `300~400dp` 大位移上放回 `<=0.84` 低阻尼或大额 `kick/sourceKick`（会造成宿体砸穿底栏/冲入状态栏的过冲跳动）；宽胶囊宿体按 `0.92×` 同心跑道胶囊收尾、正圆宿体按 `0.92×` 直径收尾以保证 `visuallyCollapsed()` 稳定收敛。
- **阅读器 HUD 顶栏与底栏在卡片切换期间保持常驻**：严禁在全高卡片展开/收起飞行中通过 `AnimatedVisibility` 卸载/重挂载 `ChromeTopBarHost` 或 `ReaderBottomDockBar`（会制造中段掉帧重帧与两拍割裂感）。

## 4. 待真机验收与后续待办
### A. 阶段收尾项
1. 连续翻页后覆盖安装新包，复核阅读进度后台 checkpoint 不再回退。
2. 阶段定稿或发版前执行全量 R8 `:app:assembleRelease` + `apksigner` V2 SHA-256 验签。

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
