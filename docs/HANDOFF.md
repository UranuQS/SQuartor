# SQuartor 交接板（唯一动态交接文档 · 2026-12-19）

> 静态规范、真机纪律、签名流程与提交前自检门禁统一见 [AGENTS.md](../AGENTS.md) 与根级 [DESIGN.md](../DESIGN.md)（v2.2.0，一层深度专题契约见 `docs/design-references/patterns/`），本文只维护当前基线、阶段交接、防回归护栏与活跃待办。

## 1. 当前基线与分支状态
- 仓库：`/home/Uranu_QS/workspace/squartor`（WSL2 Ubuntu），Android 工程根在 `android/`。
- 主开发分支：`main`（已完成 2026-12-19 全站一致性根治 Rounds 2–4C、Framework7 图标 + Inter Variable + 自定义 UI 字体、设置页方案 B 重构、真机逐帧验收精修，以及开新窗口前的规则瘦身与超大 UI 文件拆分整理）。
- 沙盒与归档分支：
  - `ai/gemini`（保留作为外部 App 经 MCP 接入的受限开发分支；每次本地收尾后执行 `git branch -f ai/gemini main` 保持平齐）。
  - `legacy/minsdk-26` + Tag `archive/minsdk-26-v1.1.2`（基于 `d6c65b6` 冻结的 Android 8–12 兼容版本快照）。
  - 早期未合入实验分支 `refactor/glasmio-ui` 已归档为 Tag `archive/refactor-glasmio-ui-20261213`。
- 单测与构建基线：**58 套件 / 569 用例 / 0 failures / 0 errors / 0 skipped / 0 Kotlin 编译警告**（`squartor.fastDev=false`，含 15 项 `GlassArchitectureGuardrailTest` 自动化设计规范与架构守门）。
- 正式包验签：`:app:assembleRelease`（全量 R8 + `lintVitalRelease` 通过，仅 `arm64-v8a`），`apksigner` V2 SHA-256 指纹与正式密钥 100% 匹配（`40:29:8F:...:8E:47:CF`）。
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
4. **全站一致性根治（Rounds 2 / 3 / 4A–4C）与 Design System v2.2.0 全面落地**
   - **P0 防突变与预测性返回**：修复阅读器退出至子页状态栏恢复、Hero 同步退场池回收、标注 Zoom 零瞬移重入、发现页封面坐标顺序与 `unclippedBoundsInRoot()`、预测性返回撤回防卡死以及搜索页/搜索详情页完整双引擎预测性返回；顶栏 `× ↔ 🔍` 图标色严格绑定 `homeSearchExpanded` 平滑过渡；阅读器划词高亮随操作菜单同步淡出。
   - **P1 材质与预模糊同源**：落地 `rememberSubpageGlassPreBlurBundle` 全子页单趟 AGSL 预模糊同源（清零 `LocalPreBlurredVitroBackdrops provides emptyList()`、`isInteractive = true`、反向按缩与暗色锚点亮度跳变）；Popover 列表滑选按 iOS 26 原生 / Glasmio `IosMenus` 方案 B 仅保留滑动选中胶囊与面板弹性形变。
   - **P2 排版、图标字体与设置页方案 B**：落地 **Framework7 Icons（`SquartorIcons`，主 Dock 全实心）+ Inter Variable + 设置页自定义本地 UI 字体导入**；全站对齐 `16.dp` 外墙、`0.5.dp` 发丝线、`AppleEmptyStateView` 与 `tnum`；设置页完成 **方案 B** 重构（全面迁移至 `PredictiveBackSubpageHost`，彻底删除 `SettingsFastPropertyMorphOverlay` / `SettingsNestedChildMorphController`）；扩展 `GlassArchitectureGuardrailTest` 至 **15 项**自动化守门。
5. **标注顺向惯性过冲、详情页零跳变与阅读器大卡片单实体液态收起**
   - `StatsAnnotationsZoomEngine.kt` / `StatsAnnotationsItemZoomModal.kt` / `MainHeroTransitions.kt`：标注单次关闭与阅读器快速二连返回统一为真实 iOS 26 缓冲回弹（`stiffness = 235f, dampingRatio = 0.72f`）+ 零文字重排的 GPU $C^1$ 顺向位移/缩放外推（~3.8% 惯性冲过再柔和回正），双连返回共享同源单实体 `morphT` 代理卡。
   - `OnlineDetailHeaderAndSynopsis.kt` / `OnlineComicDetailBodyAndOverlays.kt` / `OnlineDetailDirectorySections.kt`：详情页简介改为 `rememberTextMeasurer()` 首帧同步测高 + `0.90/340` 弹簧 + 省略号交叉溶出 + 深滚防瞬移；目录 ↔ 吐槽切换在 `scrollOffset > 2px` 时临时锚定底部占位并移除评论行二次 `animateItem` 淡入。
   - `GlasmioLiquidMenuMorph.kt` / `LiquidGlassPopupPhysics.kt` / `SinglePassAgslPopoverGlass.kt` / `ReaderMorphingSheetHost.kt`：阅读器 `largeSheetMode` 升级为 Glasmio 原厂单实体同频舒展形变（展开 `0.364s` / 收起 `0.448s`、`kick = 0`），先快收成 1:1 饱满液态圆球再由基部铺展经 `20dp smin` 颈部融入横向胶囊，同步开启 `44dp/9dp` 原生透镜、`CLAMP` 等比散焦与高不透明底漆二次平滑透玻璃折射。
6. **规则上下文瘦身、开发文档对齐与大文件模块化拆分**
   - `AGENTS.md` 从 `13.6 KB / 101 行`（~4,520 tokens）精简至 `4.6 KB / 35 行`（约降 66%，零红线丢失），将静态签名验签、无线 ADB 排错、EPUB 解压坑点与 `ReaderPreloadCache` 键一致性契约分别沉淀至 `README.dev.md`（同步修正 `minSdk=33` 与正式 SHA-256 指纹）及 `docs/design-references/patterns/motion-and-back.md`。
   - 行为 100% 等价拆分 3 个超大 Kotlin UI 文件：`StatsAnnotationsItemZoomModal.kt`（2,562 → 1,420 行，拆出 `StatsAnnotationsItemZoomContent.kt`）、`StatsAnnotationsZoomModal.kt`（2,249 → 979 行，拆出 `StatsAnnotationsTodayHeroTheme.kt` 与 `StatsAnnotationsZoomBookBody.kt`）、`FloatingBottomMiniDock.kt`（2,430 → 2,224 行，拆出 `FloatingBottomMiniDockHelpers.kt`）；清理残留 `.mcp-trash/`，全量编译 0 警告且 569 条单测全绿。

## 3. 防回归护栏（继续开发时勿破坏）
- **子页预模糊同源**：所有独立全屏子页必须经 `rememberSubpageGlassPreBlurBundle` 提供 `SharedPreBlurredVitroBackdrop`（严禁写 `LocalPreBlurredVitroBackdrops provides emptyList()`），Hero 目标页（如 `OnlineComicDetailPage`）显式 `useHeroPatchFreeze = false`，含底栏小 Dock 的子页走 `SubpageBottomMiniDockPortal (z=66f)`。
- **Modifier 与坐标顺序**：`.onGloballyPositioned` 必须在按压缩放 `.graphicsLayer` 之前；Hero/Zoom 坐标一律用 `unclippedBoundsInRoot()`；封面与标注关闭阈值锁死 `<= 0.0005f`；冻结层保持 `1:1` 原生分辨率。
- **阴影、Popover 与阅读器大卡片**：带外投影的 `Chrome` 玻璃显隐必设 `CompositingStrategy.ModulateAlpha + wrapContentSize(unbounded = true)`；非玻璃触发源复用 `SettingsPickerRow` 且必传 `anchorContent`；弹出列表遵循方案 B 不在列表表面叠大面积手指光斑；阅读器 `largeSheetMode` 高阻尼单实体圆球融胶囊曲线长期保留。
- **图标、字体与设置页方案 B**：生产代码严禁回流 `androidx.compose.material.icons`（统一走 Framework7 `SquartorIcons`）或旧设置卡片形变控制器；布局边距用 `statusBarsIgnoringVisibility` / `navigationBarsIgnoringVisibility` / `displayCutout`。

## 4. 活跃待办（下一阶段演进）
1. **冷启动首帧预热、书籍系列展开掉帧排查 & 长时间阅读发热掉帧优化**。
2. **底层 Vitro 纯 `GraphicsLayer` 小范围替换评估**（仅限 `ui/glass/` 内部）与 iOS 26 实机参考素材按需补充。
3. **剩余超大 Kotlin 文件渐进拆分（>1,800 行，按需随改随拆）**：`ReadingNowOnlineComicSearchFace.kt`（2,625）、`OnlineComicDetailPage.kt`（2,427）、`MainAppShell.kt`（2,319）、`LiquidNavigationDock.kt`（2,266）、`FloatingBottomMiniDock.kt`（2,224）、`ShelfScreen.kt`（2,203）、`ShelfMiniDockInkPet.kt`（2,107）、`OnlineComicDetailBodyAndOverlays.kt`（2,027）、`ReaderPaginationAndPrefetchHost.kt`（1,935）、`SettingsComicSourcesSubPage.kt`（1,880）、`ShelfAdaptiveHeader.kt`（1,859）、`StatsAnnotationsWall.kt`（1,828）、`StatsScreen.kt`（1,801）。
4. **发版准备（按需）**：待确认下个对外版本节奏时升级 `versionCode` / `versionName` 并打 Tag 触发 GitHub Actions Release。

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
