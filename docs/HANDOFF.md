# SQuartor 交接板（唯一动态交接文档 · 2026-12-19）

> 静态规范、真机纪律、签名流程与提交前自检门禁统一见 [AGENTS.md](../AGENTS.md) 与根级 [DESIGN.md](../DESIGN.md)（v2.1.0，一层深度专题契约见 `docs/design-references/patterns/`），本文只维护当前基线、阶段交接、防回归护栏与活跃待办。

## 1. 当前基线与分支状态
- 仓库：`/home/Uranu_QS/workspace/squartor`（WSL2 Ubuntu），Android 工程根在 `android/`。
- 主开发分支：`main`（已完成 2026-12-19 液态玻璃 Glasmio 物理升级、预测性返回双引擎、标注墙一镜到底 Zoom、子页 Hero/底栏零突变精修与 Design System v2.1.0 全面加固）。
- 沙盒与归档分支：
  - `ai/gemini`（保留作为外部 App 经 MCP 接入的受限开发分支；每次本地收尾后执行 `git branch -f ai/gemini main` 保持平齐）。
  - `legacy/minsdk-26` + Tag `archive/minsdk-26-v1.1.2`（基于 `d6c65b6` 冻结的 Android 8–12 兼容版本快照）。
  - 早期未合入实验分支 `refactor/glasmio-ui` 已归档为 Tag `archive/refactor-glasmio-ui-20261213`。
- 单测与构建基线：**58 套件 / 561 用例 / 0 failures / 0 errors / 0 skipped / 0 Kotlin 编译警告**（`squartor.fastDev=false`，含 10 项 `GlassArchitectureGuardrailTest` 自动化设计规范与架构守门）。
- 正式包验签：`:app:assembleRelease`（全量 R8 + `lintVitalRelease` 通过，23 MB，仅 `arm64-v8a`），`apksigner` V2 SHA-256 指纹与正式密钥 100% 匹配（`40:29:8F:...:8E:47:CF`）。
- 版本号：`1.1.2`（`versionCode = 7`，`compileSdk = 37` / `targetSdk = 36` / `minSdk = 33`，ABI 仅 `arm64-v8a`）。
- 目标真机：魅族 20（`MEIZU_20`，Android 16 / API 36，144Hz），已静默覆装最新完整 R8 正式签名包（`app-release.apk`）。

## 2. 本轮已完成里程碑（2026-12-18–19）
1. **Glasmio 液态玻璃物理与主/小 Dock 光学全面对齐 iOS 26**
   - 新增 `GlasmioControlPhysics.kt`，全站核心玻璃控件升级尺寸自适应向外充水膨胀（`44.dp` 圆球 `~1.24×`、`85ms` 轻点保形、方向拉伸 `<= 7.5%`）+ 单趟 AGSL 双层 `BigGlow + LittleGlow` 触点照明与涟漪消散。
   - 主导航 Dock 实现整条按压向外膨胀 + 与右侧动作球自然 `smin` 液态融桥 + 轻点切页弹性膨胀脉冲 + 拖移 `4.dp` 底座视差 + 下滑贴边缩为 `44.dp` 等高胶囊；Mini-Dock 与主 Dock 实现手指抬起 7 波段彩虹色散、松手严格归零无紫雾残留。
   - 书架与标注页批量多选模式统一收敛为 `44.dp` 纯图标小 Dock + 独立 `44.dp` `[×]` 球，保留中置小 Dock 与墨水小宠。
2. **双引擎预测性返回与标注墙 App Store Today 一镜到底 Zoom**
   - 新增 `PredictiveBackSubpageHost.kt`（原生 `PredictiveBackHandler` + 页内 144Hz 跟手右滑，保留左右 `36.dp` 系统手势区、`-33%` 视差、`ω = 38 rad/s` 临界阻尼消除 60/80Hz 跨进程抖动、进场未落位锁定禁侧滑）。
   - 标注墙重构为 Scrapbook + Today 视图，移除深色彩色大底块与点击选中阴影闪烁，漫画收藏按真实 `pageIndex` 高清渲染，点击支持 `z = 68f` 一镜到底 Zoom 展开（`StatsAnnotationsZoomEngine` / `StatsAnnotationsItemZoomModal`）。
3. **全站 Hero 封面过渡、阅读器底栏与追更页防突变精修**
   - `GlassBackdropFacade.kt` / `MainAppShell.kt` / `RecentReadingFullScreenPage.kt` / `OnlineComicUpdatesComponents.kt`：新增 `HeroBackdropPatchOverlayHost` 与 `Modifier.glassSceneBackdropWithHeroPatchFreeze` + `SubpageBottomMiniDockPortal (z=66f)`，彻底根治最近阅读/追更子页 Hero 封面归位穿过底栏小 Dock 时的白洞突变；收紧封面 Hero 关闭阈值至 `0.0005f`（`<= 1px`）；`readerTransitionFreezeLayer` 改为 `1:1` 原生分辨率录制消除落地清晰度跳变。
   - `LiquidGlassContactGroup.kt`：新增 `computeTrimmedContactGroupBox` 按物理背景视口裁切阴影外扩框，根除阅读器底栏胶囊收起交接时的 ~26px 折射横跳。
   - `OnlineComicDetailPage.kt` / `OnlineComicDetailBodyAndOverlays.kt`：无封面在线临时轻小说退出飞行传入完整 `sourceBookForAmbient`（含 `recentTransientBooks`），1:1 对齐 `TypographicCoverPlaceholder` 排版；详情页吸顶跑马灯接入 `AGSL_HORIZONTAL_SCROLL_EDGE_VEIL` 水平软渐隐，目录骨架→内容接入交叉溶出。
   - `OnlineComicUpdatesComponents.kt` / `HeroMotionSpec.kt`：新增 `HeroLandingSlotKind.UpdatesList` 锁定 `8.dp` 圆角与静态阴影，消除落地阴影闪现；移除追更页「已追平」栏与多余按钮文字；新增 `PendingUpdateSyncBaseline` 真实阅读门槛（仅预览详情或 `< 3s` 0 翻页误触不再误消 `+N` 未读标）。
4. **Design System v2.1.0 规范体系与机检护栏全面加固**
   - 确立单一事实源根级 [DESIGN.md](../DESIGN.md)（YAML 机读 Token 头 + 9 段分级矩阵）与 3 份一层深度专题契约（`patterns/glass-and-hwui.md`、`patterns/motion-and-back.md`、`patterns/screens-and-reader.md`），定稿：**全站 `16.dp` 统一外墙**、**设置页重构方案 B（统一 `PredictiveBackSubpageHost` iOS 横向 Push）**、**Framework7 Icons（iOS 26 主 Dock 全实心）+ Inter Variable + 自定义本地 UI 字体导入**。
   - 1:1 同步 [SquartorDesignTokens.kt](../android/app/src/main/kotlin/com/squartor/reader/ui/theme/SquartorDesignTokens.kt)，扩展 [GlassArchitectureGuardrailTest.kt](../android/app/src/test/kotlin/com/squartor/reader/ui/glass/GlassArchitectureGuardrailTest.kt)至 10 项自动守门（含 `DESIGN.md` YAML ↔ Kotlin Token 机检、拦截裸 `Dialog`/`ModalBottomSheet`、`preferOpaqueIosSheet = true` 与玻璃反向按缩）。

## 3. 防回归护栏（继续开发时勿破坏）
- **子页预模糊同源**：所有独立全屏子页必须提供 `SharedPreBlurredVitroBackdrop`（严禁写 `LocalPreBlurredVitroBackdrops provides emptyList()` 清空预模糊），含底栏小 Dock 的子页必须走 `SubpageBottomMiniDockPortal (z=66f)` + `glassSceneBackdropWithHeroPatchFreeze`。
- **Modifier 与坐标顺序**：`.onGloballyPositioned` 必须在按压缩放 `.graphicsLayer` 之前；Hero/Zoom 坐标一律用 `unclippedBoundsInRoot()`；封面关闭阈值锁死 `<= 0.0005f`；冻结层保持 `1:1` 原生分辨率。
- **阴影与 Popover 交接**：带外投影的 `Chrome` 玻璃显隐必设 `CompositingStrategy.ModulateAlpha + wrapContentSize(unbounded = true)`；非玻璃触发源复用 `SettingsPickerRow` 模板且必传 `anchorContent`；阅读器 `largeSheetMode` 低惯性收起阻尼长期保留。
- **系统栏与详情直达**：布局边距用 `statusBarsIgnoringVisibility` / `navigationBarsIgnoringVisibility` / `displayCutout`；详情页解除物理 R 角阈值锁死 `0.998f`；详情「继续阅读」统一走 `LocalDirectBookLaunchTracker`。

## 4. 活跃待办（按已定稿路线顺序执行）
### A. 全站一致性根治与视觉焕新（下一阶段主线）
1. **Round 2 — P0 功能与防突变全站拉齐**：
   - 修复退出阅读器回到子页时状态栏因绑定 `!hideDockState` 卡死隐藏（`MainThemeAppearanceHelpers.kt:466-490`）；
   - 修复 `MainReaderHeroCoordinator.kt:705-718` 退场 Hero 回收竞态、`StatsAnnotationsZoomModal.kt:1175-1192` Book Zoom 快速重入瞬移、`OnlineComicDetailPage.kt:620,1646` 组合期读 `isClosing`；
   - 修复发现页 3 张封面卡 `.onGloballyPositioned` 顺序反置 + 7 处 `boundsInRoot()` → `unclippedBoundsInRoot()`；
   - 修复追更页无封面排版不一致 + 1 帧底栏补丁延迟 + 在读高屏 `isLarge` 差异；
   - 统一退场池/标注 ItemZoom/系列弹窗/iOS-push 取消的关闭 `visibilityThreshold`；修复 `LiquidGlassSheets.kt` 与 `MissingBookSourceOverlay.kt` 的 `IgnoringVisibility` insets；给标注 Zoom 补齐 `36.dp` 边缘保留区与 `scaleOnPress`。
2. **Round 3 — P1 玻璃材质、预模糊与滚动渐隐全站同源**：
   - 抽离统一 `SubpageGlassSceneHost`（内置 `glassSceneBackdropWithHeroPatchFreeze` + `SharedPreBlurredVitroBackdrop` + 顶/底 Scroll Edge），接入最近阅读、追更、详情、导入、标注 Zoom 与设置二级页；
   - 移除设置页清空 `LocalPreBlurredVitroBackdrops` 的历史代码；修复 `MainModalsAndHelpers.kt` 3 处 `activeDockBackdrop` 透传；
   - 全站返回球/顶栏胶囊统一收口至 `LiquidGlassOrb` / `LiquidGlassCapsule`（清零 5 套静态 `tintOverride`、8 种拉距、旧 `MotionStretch` 与 `StatsChromeCapsules` 外描边）；
   - 清零全部反向按缩（`0.94/0.90`）与 `backdrop = null` 假玻璃按钮；补齐 5 处 `AnimatedVisibility` `ModulateAlpha`、最近阅读 2 处 Popover `anchorContent` 与 7 套 Sheet 深色基色统一。
3. **Round 4 — P2 排版统一 + 图标字体焕新 + 设置页方案 B 重构**：
   - 全站外墙统一 `16.dp`、分割线 `0.5.dp`、空态 `AppleEmptyStateView`、`ListReorder` 单一弹簧、4 处骨架屏交叉溶出、15 处动态数字 `tnum` 与 `displayCutout` 补齐；
   - 落地 **Framework7 Icons（`SquartorIcons`，主 Dock 全实心）+ Inter Variable + 设置页自定义本地 UI 字体导入**，同步将 `SquartorDesignTokens` 接入生产源码并清理 0 引用旧 3D 厚板翻转代码（`UncroppedPosterCanvasLayout.kt:35-252`）；
   - 严格按 `patterns/screens-and-reader.md` §6 **方案 B**（统一 `PredictiveBackSubpageHost` 标准 iOS 横向 Push）重设计设置页。

### B. 性能与长期演进
1. **自研全适配液态玻璃弹窗形变动效**：从第一性原理统一圆球、宽胶囊、长列表与全宽分类面板形变引擎（保持阅读器 `largeSheetMode` 隔离）。
2. **冷启动首帧预热、书籍系列展开掉帧排查 & 持续使用发热掉帧优化**。
3. **底层 Vitro 纯 `GraphicsLayer` 小范围替换评估**（仅限 `ui/glass/` 内部）与 iOS 26 素材库按需补充。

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
  timeout 420s ./gradlew :app:testDebugUnitTest :app:assembleRelease --console=plain
  # 产物：../build/app/outputs/apk/release/app-release.apk
  ```
- **静默覆装模板（仅定位 MEIZU_20，严禁自动拉起或误触其它设备）**：
  ```bash
  TID="$(timeout 10s adb devices -l | awk '/device .*model:MEIZU_20/ { for(i=1;i<=NF;i++) if($i ~ /^transport_id:/){sub(/^transport_id:/,"",$i); print $i; exit} }')"
  timeout 45s adb -t "$TID" install -r /home/Uranu_QS/workspace/squartor/build/app/outputs/apk/devRelease/app-devRelease.apk
  ```
- **免 LocalSend 直拉魅族 20 最新截屏/录屏（仅在用户当轮明确要求时执行，纯只读不碰屏幕/相机相册，主会话 `ffmpeg` 拼图后直接看图）**：
  ```bash
  ./scripts/pull_review_media.sh --screenshots 2
  ./scripts/pull_review_media.sh --videos 1
  ./scripts/pull_review_media.sh --latest 3
  ./scripts/pull_review_media.sh --clear
  ```
- **环境小抄**：WSL 原生已装 `/usr/bin/ffmpeg` 与 Python `Pillow`；直拉媒体落在 gitignored 目录 `review_inbox/`，用户手工上传的附件位于 `~/.gemini/antigravity/brain/<conversation-id>/.user_uploaded/`。
