# SQuartor 交接板（唯一动态交接文档 · 2026-12-18）

> 静态规范、真机纪律、签名流程与提交前自检门禁统一见 [AGENTS.md](../AGENTS.md) 与 [UI_DESIGN_SPEC.md](UI_DESIGN_SPEC.md)，本文只维护当前基线、阶段交接、防回归护栏与活跃待办。

## 1. 当前基线与分支状态
- 仓库：`/home/Uranu_QS/workspace/squartor`（WSL2 Ubuntu），Android 工程根在 `android/`。
- 主开发分支：`main`（已完成 12 月 16 日 Rounds 1–4 视觉与动效精修、`minSdk = 33` / 纯 `arm64-v8a` 收敛、Phase B2 三轮瘦身、Phase B3 液态玻璃架构大统一，并已合入 `48a7567` 标注页 Bento/Zoom + 顶部冷黑 + 全站 iOS HIG Popover 图标、`6c3daa3` 少书书架底部 Mini-Dock 双向零闪飞行与墨水小宠落地连续变形及后续精简清理）。
- 沙盒与归档分支：
  - `ai/gemini`（保留作为外部 App 经 MCP 接入的受限开发分支；每次本地收尾后执行 `git branch -f ai/gemini main` 保持平齐）。
  - `legacy/minsdk-26` + Tag `archive/minsdk-26-v1.1.2`（基于 `d6c65b6` 冻结的 Android 8–12 兼容版本快照）。
  - 早期未合入实验分支 `refactor/glasmio-ui` 已归档为 Tag `archive/refactor-glasmio-ui-20261213`。
- 单测基线：**51 套件 / 499 用例 / 0 failures / 0 errors / 0 skipped / 0 Kotlin 编译警告**（`squartor.fastDev=false`，含 `LiquidGlassPrimitivesTest` 与 `GlassArchitectureGuardrailTest` 自动化防乱写守门）。
- 正式包验签：`:app:assembleRelease`（全量 R8 + `lintVitalRelease` 通过，22 MB，仅 `arm64-v8a`），`apksigner` V2 SHA-256 指纹与正式密钥 100% 匹配（`40:29:8F:...:8E:47:CF`）。
- 版本号：`1.1.2`（`versionCode = 7`，`compileSdk = 37` / `targetSdk = 36` / `minSdk = 33`，ABI 仅 `arm64-v8a`）。
- 目标真机：魅族 20（`MEIZU_20`，序列号 `381QYFER225QE`，Android 16 / API 36，144Hz）。
- 真机最新包：已静默覆装最新完整 R8 正式签名包（`app-release.apk`）。

## 2. 本轮已完成改动（2026-12-16 · Rounds 1–4 实机全验收）
1. **阅读器 Apple iOS 26 无描边 Inset Grouped 列表、目录与搜索收起修整（Round 1 / 1.5）**
   - `ReaderTocPanel.kt` / `ReaderTocBookmarkAndAnnotationRows.kt` / `ReaderSearchPanel.kt` / `ReaderBookInfoPanel.kt` / `ReaderImagesGalleryPanel.kt` / `LiquidGlassModifierHelpers.kt`：阅读目录对标 Apple Books iOS 26 重构为单张连续无描边 Inset Grouped 卡片（多卷展开/收起不拆卡、不透明淡出、不提前插入尾段），当前项保持纯白卡面 + 主题色标题/勾选；搜索跳转收起至纯阅读态时冻结顶部胶囊坐标等待浮层完整落位后再滑出顶栏；搜索态仅图标变色不加按钮底色；书籍信息「标注为已读完」统一为主色实心白字按钮。
   - `ReaderSettingsSheets.kt` / `ReaderFlowSettingsComponents.kt` / `ReaderLayoutAndFlowSettingsTab.kt` / `ReaderFontAndMangaSettingsTab.kt`：设置二级页分组统一为无描边 Inset Grouped 卡片，并移除二级页底部延迟闪现遮挡控件的渐进模糊幕布。
   - `MainHeroBackdropAndReveal.kt`：修复从书籍系列内阅读退出时顶栏残留 `···` 圆钮。
2. **排版滑块透视预览、注释气泡与划词标注浮层重构（Round 2）**
   - `ReaderMorphingSheetHost.kt`：拖动排版滑块透视预览时仅淡出外层玻璃壳/阴影/压暗幕布与底栏，不再误隐当前拖动的滑块与进度条。
   - `ReaderFootnotePopup.kt` / `ReaderSelectionAndDictOverlay.kt` / `ReaderSelectionActionMenu.kt` / `BookRepository.kt`：注释气泡与划词标注全面升级至 `rememberLiquidGlassPopupDriver(Grow)` + `SinglePassAgslPopoverGlassLayer` 单层真折射（零双层外框、支持 2D `tanh` 微拖回弹，注释气泡展开零页面变暗）；修复首次写入划线后 `panelMode` 被重置的 bug；样式行精简为纯图标独立胶囊（去除冗余文字与重复「想法」按钮），5 颗莫兰迪色珠统一精简为 2 字语义标签（`金句 / 共鸣 / 伏笔 / 喜爱 / 存疑`）并兼容历史别名。
3. **书籍系列弹窗现代极简改版与真实预模糊 Popover（Round 3 / 4）**
   - `ShelfSeriesModal.kt` / `ShelfSeriesPhysicsAndHull.kt` / `ShelfSeriesHullRenderer.kt`：升级开合 Q 弹弹簧与顶栏 2D 橡皮筋微拖/下拉关闭（`>= 74.dp`）；接入 `rememberSharedPreBlurredVitroBackdrop`（`seriesDialogPreBlur`）+ `bakeFromLayer` + `LocalPreBlurredVitroBackdrops`（关闭即释放离屏零常驻显存），确保弹窗内所有菜单走单通道 AGSL 高斯模糊。
   - `ShelfSeriesSubModals.kt` / `ShelfSeriesItems.kt` / `ShelfSeriesGridAndDragCanvas.kt` / `LiquidGlassPopover.kt` / `LiquidGlassPopoverComponents.kt`：顶栏收敛为 `···` + `×` 两颗圆钮，批量选择态顶栏 `全选` + `完成` + 底部悬浮圆角胶囊条；每本分卷右下角/行尾放无背景 `···` 触发单卷 3 项菜单（`编辑信息 / 从头阅读 / 移出系列`，不含多选），长按直接进批量选择；提升 `VitroPopoverOverlayHost` 至 `zIndex(69f)`；顶栏 `···` 与分卷 `···` 两个 `VitroGlassPopoverMenu` 与 `SettingsPickerRow` 1:1 对齐（共享 `anchorContent`、`anchorCornerDp = 16.dp`、`tintOverride = Color.Unspecified`、由 `onOrbVisibilityChanged` 直接隐藏/回切整块按钮），消除收起突变、位移与冻结圆底。
   - `ShelfScreenComposeTest.kt` / `ShelfScreenComposePart2Test.kt`：同步更新全部 5 条系列弹窗 UI 单测。
4. **暗色详情页边角防闪白、追更跳转修复与最近阅读精简（Round 4）**
   - `OnlineComicDetailPage.kt` / `OnlineComicDetailHost.kt` / `MainThemeAppearanceHelpers.kt`：对齐详情页解除物理圆角裁切阈值至 `HeroMotionSpec.FULLY_EXPANDED_THRESHOLD`（`0.998f`），并同步 `window.decorView` 背景色，根治深色模式进入详情页四角闪白。
   - `MainModalsAndHelpers.kt` / `OnlineComicUpdatesComponents.kt`：修复追更页详情点「继续阅读」误走 `LocalBookLaunchTracker` 叠开第二层详情页导致无法进阅读器且返回封面乱飞（改为 `LocalDirectBookLaunchTracker` + `HeroLandingSlotKind.ComicDetailCover`）；移除追更顶栏冗余标题胶囊；阅读返回后等待浮层退去再执行 `520ms` 主题色平滑过渡。
   - `RecentReadingFullScreenPage.kt` / `RecentReadingComponents.kt`：移除最近阅读顶栏冗余标题胶囊，网格与列表均仅保留封面与书名（去除进度条与百分比）。
   - `docs/UI_DESIGN_SPEC.md`：同步沉淀上述全部视觉与动效铁律。
5. **本地 iOS 26 实机视觉参考素材库存档**
   - 新增 `docs/design-references/ios26/`（11 张已核验 iOS 26 原生高清 `.webp` + 2 张 Squartor 实机基准 `.webp`，总计 724 KB）及纯文本优先索引 `docs/design-references/ios26/INDEX.md`，并在 `docs/UI_DESIGN_SPEC.md` 顶部关联入口。
6. **主线收敛 Android 13+（`minSdk = 33` / `arm64-v8a`）与 Phase B2 代码瘦身（累计净删 3,141 行）**
   - `513518e` / `a890c40` / `c07670f`：冻结 `legacy/minsdk-26` + `archive/minsdk-26-v1.1.2` 后，将主线提升至 `minSdk = 33`、纯 `arm64-v8a`，移除全部 71 处 API 26–32 分支并拍平 91 处 `TIRAMISU` 运行时检查与 `@RequiresApi(TIRAMISU)`（净删 448 行）。
   - `7531c95`（B2-1）：清理已废弃的 Pre-Vitro 屏幕双纹理 AGSL 背景引擎（`Modifier.liquidGlassCard`、`LocalLiquidGlassBackdrop`、`AmbientShaderAndAuroraLayers` 屏幕缓存等）及无引用孤儿组件（净删 1,465 行）。
   - `817a6b9`（B2-2）：固化 6 项已定稿的 `RenderPerfLabState` 实验开关（保留 FPS 浮窗、预模糊分辨率、点按抬泡、瀑布流模式、大卡分级），移除废弃的 Dock `+` 离屏合批链（`useCompositeAddBackdrop` / `dockCaptureLayer`）与预 Kyant0 水滴着色器（`AGSL_LIQUID_DOCK_LENS_CONTENT_SHADER` / `AGSL_DOCK_LIFTED_DROPLET_SHADER`）（净删 822 行）。
   - B2-3：在 `FloatingBottomMiniDockStandalone.kt` 中抽离共享的 `MiniDockBubblePhysics`、`MiniDockLiftedPrismDropletOverlay`、`miniDockSegmentedScrubGesture` 并复用 `MiniDockSegmentedInnerTrack`，与 `FloatingBottomMiniDock.kt` 合并重复的 144Hz 弹簧、7 波段棱镜水滴与拖动手势实现（净删 406 行，保持 `ShelfMiniDockInkPet.kt` 原封不动）。
7. **Phase B3「液态玻璃架构大统一 + 废弃分支清理」（4 步闭环，累计净删 ~3,050 行）**
   - `04c5a81`（B3-1）：全仓移除 `LocalPowerSaveMode` / `ACTION_POWER_SAVE_MODE_CHANGED` 系统省电降级与已废除的 `SurfaceMaterialMode`（`frostedGlass` / `cleanMinimal`）分支（143 文件，净删 2,163 行；保留 `nativePreBlurredFrostedSurface` 快速弹窗硬件贴图兜底、`isRobolectricRuntime()` 无限动画护栏与旧配置 JSON 兼容单测）。
   - `944fc1b`（B3-2）：新增 `ui/glass/LiquidGlassPrimitives.kt`（`LiquidGlassOrb`、`LiquidGlassCapsule`）与 `LiquidGlassPrimitivesTest.kt`，将单趟 AGSL 折射、按压膨胀、2D 双曲阻尼拖拽回弹、触控流光与 `liveBoundsInRoot()` 交接原子绑定；全面接管阅读器顶栏（`FusedGlassCapsule`、关闭球、搜索快跳胶囊、书签球）与底栏（`ReaderDockActionOrb`、`ReaderAppleMusicBookCapsule`、`ReaderChapterTitleStrip`），根治顶栏无法拖动并净删 451 行生产代码（清掉未用旧 `GlassOrb44` 与 3 份重复 70 行拖拽样板）。
   - `bc2a587`（B3-3 · 方案 A）：新增 `ui/glass/GlassBackdropFacade.kt` 统一门面与 `rememberResolvedLiquidGlassSampling`（合拢 `0%` 直采与 `>0%` 预模糊入口）；在 `ui/glass/` 完整落地 5 个对外原语（`LiquidGlassOrb`、`LiquidGlassCapsule`、`LiquidGlassCard`、`LiquidGlassPopover`/`LiquidGlassSheet`、`LiquidGlassSegmentedDock` + `LiquidGlassToggle`/`LiquidGlassSlider`）；将 Kyant0 彩虹水滴胶囊迁入 `ui/glass/LiquidGlassSegmentedDock.kt` 并删除 952 行冗余 `StatsChromeBottomCapsules.kt`；`ui/screens/` 与 `ui/reader/` 全面切换至 `ui/glass` 门面，实现 **0 直接 `vitro.*` / `kyant.*` 导入**（75 文件，净删 610 行；100% 保留阅读器 `largeSheetMode` 低惯性收起阻尼）。
   - B3-4：在 `AGENTS.md` §6 与 `docs/UI_DESIGN_SPEC.md` §3/§4 固化防乱写门禁，并新增 `GlassArchitectureGuardrailTest.kt` 在单测中自动化拦截业务层 Vitro/Kyant/手写拖拽回归。
8. **标注页、书架小 Dock 与 Popover 液态光学精修（2026-12-17–18）**
   - `48a7567`：标注页 Bento 布局与缩放动画收口、顶部冷黑氛围校准，以及全站 Popover 菜单图标统一对齐 Apple iOS HIG 语义风格。
   - `6c3daa3` + `baa75e3`：少书书架切换为根壳 `UnifiedFloatingBottomMiniDock` 接管，实现瀑布流 ↔ 少书双向零闪跨屏飞行（向下由底部 Mini-Dock 承接、向上由 `ShelfStraddlingStickyFilterPill` 直接从底部起飞，消除落位玻璃材质跳变）与墨水小宠落地连续变形；随后清理旧版向上交接残留死状态、规范化 `ShelfScreen` 组合期状态派生与 `SideEffect` 提交，并校准 `FloatingBottomMiniDock` 增高小宠顶留白后的 `TransformOrigin` 缩放锚点。
   - **Popover 原版 `Glasmio` 光学散焦与前景弯月折射补齐**：保持 `GlasmioLiquidMenuMorph.kt` 曲线与阅读器 `largeSheetMode` 100% 不变；解除紧凑菜单 `2.6dp` 模糊死锁恢复原版 `contentBlur + portalBlur`（`<= 8.0dp`）叠加散焦，并在 `ui/glass/LiquidGlassPopoverGeometry.kt` 新增 `FOREGROUND_MORPH_LENS_AGSL` / `PopoverContentOpticalEffectCache` 补齐过渡期菜单前景弯月透镜折射（静止态自动返回 `null` 零开销），真机 60fps 实测对齐原版 `Glasmio` 与 FlClash。

## 3. 防回归护栏（继续开发时勿破坏）
- **非玻璃触发源（实体圆钮 / 无底框文字或图标）展开 `VitroGlassPopoverMenu` 统一复用 `SettingsPickerRow` 模板**：传入与静止态完全一致的 `anchorContent`、完整按钮外框 `anchorBoundsInRoot`、`anchorCornerDp = 16.dp`、`tintOverride = Color.Unspecified`，并用 `onOrbVisibilityChanged` 直接隐藏/回切整块静止触发 `Box`，且确保上下文提供 `SharedPreBlurredVitroBackdrop`。
- **带 alpha 动画的玻璃/阴影层必须设 `CompositingStrategy.ModulateAlpha`**，否则 HWUI 离屏 FBO 会在 `alpha < 1f` 时把外阴影裁成硬矩形（见 `docs/UI_DESIGN_SPEC.md` §6.7）。
- **详情页解除物理圆角裁切阈值必须严格等于 `HeroMotionSpec.FULLY_EXPANDED_THRESHOLD`（`0.998f`）**，并与 `window.decorView` 同步深浅背景色，防止暗色四角闪白。
- **详情页内「继续阅读」直达阅读器必须调用 `LocalDirectBookLaunchTracker`**（禁止误用会二次拦截进详情页的 `LocalBookLaunchTracker`）。
- **`GlasmioLiquidMenuMorph.kt` 的 `largeSheetMode` 收起需保持低惯性克制阻尼**，且阅读器 HUD 顶底栏在卡片切换期间保持常驻（严禁中段 `AnimatedVisibility` 卸载重挂载）。

## 4. 活跃待办
### A. 性能收尾（严格遵守「像素与时序 100% 等价 + 数据与画面双验收」）
1. **冷启动首帧交互预热**：降低冷启动首次点击大卡片/切页与热态运行之间的首帧差距。
2. **打开书籍系列掉帧排查**：定位并消除展开书籍系列时稳定掉 ~15 帧的热点（重组 / 封面解码 / 离屏合成）。
3. **持续使用与机身发热掉帧优化**：定位应用驻留一段时间后容易跌至 125–130fps 的持续性 GPU/UI 负载来源。

### B. 长期可选演进
1. **底层 Vitro 纯 `GraphicsLayer` 替换评估**：业务层已 100% 与 Vitro 解耦，后续仅在需要去除最后几处无预模糊独立兜底或轻量 AAR 时，可在 `ui/glass/` 内部小范围替换。
2. **素材库持续补充**：后续如补充未裁切高清 Apple Books iOS 26 阅读目录 / `Aa` 主题面板实机图，按 `docs/design-references/ios26/INDEX.md` §3 规范转码归档即可。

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
- **免 LocalSend 直拉魅族 20 最新截屏/录屏（仅在用户当轮明确要求时执行，纯只读不碰屏幕/相机相册，主会话 `ffmpeg` 拼图后直接看图，不再委派子代理）**：
  ```bash
  ./scripts/pull_review_media.sh --screenshots 2        # 拉最新 2 张 Squartor 截屏（加 --any-app 可含非 Squartor/涂鸦图）
  ./scripts/pull_review_media.sh --videos 1             # 拉最新 1 段系统录屏
  ./scripts/pull_review_media.sh --latest 3             # 按修改时间拉最新 3 个截屏/录屏
  ./scripts/pull_review_media.sh --clear                # 本轮排查完清空 review_inbox/
  ```
- **环境小抄**：WSL 原生已装 `/usr/bin/ffmpeg` 与 Python `Pillow`，可直接原地抽帧拼图；直拉媒体落在 gitignored 目录 `review_inbox/`，用户手工上传的附件位于 `~/.gemini/antigravity/brain/<conversation-id>/.user_uploaded/`。
