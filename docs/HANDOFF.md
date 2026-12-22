# SQuartor 交接板（唯一动态交接文档 · 2026-12-22）

> 静态规范、真机纪律、签名流程与提交前自检门禁统一见 [AGENTS.md](../AGENTS.md) 与根级 [DESIGN.md](../DESIGN.md)（v2.2.0，一层深度专题契约见 `docs/design-references/patterns/`），本文只维护当前基线、阶段交接、防回归护栏与活跃待办。

## 1. 当前基线与分支状态
- 仓库：`/home/Uranu_QS/workspace/squartor`（WSL2 Ubuntu），Android 工程根在 `android/`。
- 主开发分支：`main`（已完成 2026-12-20–22 全站视觉与交互深度打磨：统一纯净画布与白瓷分组卡、可变字体 `fvar` 字重校准、书源沉浸式网页登录与登录态彻底清理、瀑布流滤镜收敛与 45° 漫画网点统一、书架精简与返顶形态过渡、存储页方案 A、系列弹窗固定右侧 `×` 与左侧 `··· → ✓` 回缩形变、加入/移入书架过渡动画与双 IME 边距根治、设置二级侧滑返回防退应用护栏，以及听书 UI 入口单开关封存）。
- 沙盒与归档分支：
  - `ai/gemini`（保留作为外部 App 经 MCP 接入的受限开发分支；每次本地收尾后执行 `git branch -f ai/gemini main` 保持平齐）。
  - `legacy/minsdk-26` + Tag `archive/minsdk-26-v1.1.2`（基于 `d6c65b6` 冻结的 Android 8–12 兼容版本快照）。
  - 早期未合入实验分支 `refactor/glasmio-ui` 已归档为 Tag `archive/refactor-glasmio-ui-20261213`。
- 单测与构建基线：**62 套件 / 623 用例 / 0 failures / 0 errors / 0 skipped / 0 Kotlin 编译警告**（`squartor.fastDev=false`，含 16 项 `GlassArchitectureGuardrailTest` + Wave 1–5 & Round 1–4 性能、R8 `VerifyError` 防回归及真机突变守卫）。
- 正式包验签：`:app:assembleRelease`（全量 R8 + `lintVitalRelease` 通过，仅 `arm64-v8a`，`23 MB`），`apksigner` V2 SHA-256 指纹与正式密钥 100% 匹配（`40:29:8F:...:8E:47:CF`），真机 `logcat` 验证 **0 崩溃 / 0 `VerifyError`**。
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
7. **设置页「精装白瓷 Bento 仪表盘」重设计、全量规范对齐与标注页底栏上浮物理曲线根治**
   - **四页统一纯白/纯黑画布 + 精装白瓷 Bento 仪表盘**：彻底移除 `SettingsHeroTheme` 粉色劫持（覆盖设置页及主壳 `MainAppShell` / `MainSubpagesLayer` / `MainTopLeftCapsule`）与无效静态位图预模糊管线；设置主页与全部二/三级子页统一使用浅色纯白 `#FFFFFF` / 深色纯黑 `#000000` 画布，分组卡 `SettingsTonalGroupCard` 升级为浅色纯白 `#FFFFFF` + 极轻 `PrebakedOuterShadow` 柔影（与标注页同源白瓷层次，0 发灰）/ 深色 `#1C1C1E` **0 外描边 `24.dp` 大圆角**；设置主页重构为 4 段 Bento 仪表盘——① 顶部焦点主角卡 `外观与材质`（跟随全局主题色极轻径向光晕 + 双色主题珠 + 内联 `浅色 / 深色 / 跟随系统` 弹簧快切）；② 中段 2 列等高 Bento 瓷砖（`扩展与书源` | `听书与语音` + 倍速胶囊）；③ 数据卡（`WebDAV 同步` 状态胶囊 + `存储空间` 与 4 色 `6.dp` 真实容量微条）；④ 底部 `关于 SQuartor` 卡；配 `34.dp / 10.dp` 低饱和 Apple 协调色实底徽章与 `settingsSecondaryTextColor` 原生灰阶，并恢复 Tab 3 实时双带 `rootBackdrop` 折射、顶部 `StatusBarEdgeVeil(36.dp)` 与垂直滚动。
   - **存储分段占比条与 `LiquidGlassSheet` 统一**：删除 `HyperOs3DStorageCylinder` 与已废弃的 `SettingsAboutCanopy.kt`，新增 iOS 26 风格 `AppleStorageBreakdownCard`（`已使用` `PageHero` `tnum` + 4 段圆角横条 + 4 条可交互联动图例行）；长单选（`> 7` 项）与不可逆危险操作（`清理缓存`、`仅上传覆盖云端`、`仅下载覆盖本机`）统一标红并经 `SettingsConfirmActionSheet`（`LiquidGlassSheet`）二次确认；`SubPageScaffold` 新增 `overlays` 插槽并接入 `LocalRootModalHost` 全帧预模糊判定，同步将 `SettingsAboutSubPage` 全量迁入 `SubPageScaffold`。
   - **标注页底栏上浮速率曲线修复**：将标注页 Zoom（`StatsAnnotationsItemZoomModal` / `MainModalsAndHelpers.kt`）的底部 Mini-Dock + Main Dock 退场/上浮从 `computeHeroBottomDockRetreatSlide` 的 `[0.002f, 0.16f]` 窄窗解耦，改为独立物理弹簧（退场 `1.0 / 420f`，上浮 `0.92 / 220f`，在 `depth <= 0.62f` 时平滑接棒并按 `slide ∈ [0.98, 0.78]` 柔化显隐），彻底根除欠阻尼关窗零穿越把 `176.dp` 上浮压缩成 ~45ms 硬撞墙的僵硬感。
   - **书源子页模块化拆分与第 16 项守卫**：将 `SettingsComicSourcesSubPage.kt`（1,880 → 1,014 行）中的已安装书源与仓库子页拆出至 `SettingsComicSourcesChildPages.kt`（959 行），全站 Settings/Legado 文件清零 `.glassPressable(`、`InWindowVitroBottomSheet(`、`InWindowVitroModal(`、`IosSettingsSection`、`HyperOsUnifiedGlassSheet` 与 `BlendMode.DstIn`；新增 `settingsRedesign_retiresLegacyThemesCylindersAndDirectModals` 与 `annotationZoomBottomDockRetreat_usesDedicatedCushionedSpringCurve` 回归测试。
8. **全站质感收敛、书源沉浸式登录、动效过渡精修与听书暂封存（2026-12-20–22）**
   - **设置页极简收敛与存储空间方案 A**：设置主页收敛为 3 组纯净白瓷列表卡（浅 `#FFFFFF` + 轻柔外影 / 深 `#17181E` 铺 `#000000`）；存储空间落地极简方案 A（保留 4 色占比条与核心清理/释放行，移除冗长零字节清单）。
   - **字体体系与字重层级校准**：全站 UI 英文/数字/中文统一走系统默认字体（取消硬嵌 Inter 造成的中英字重割裂），自研 `VariableAxisFileFont` 解析 OpenType `fvar` `wght` 轴与命名实例（支持 MiSansVF 等压缩字重轴可变字体精准映射，并避免静态 `Semibold` 二次伪粗）。
   - **书源沉浸式网页登录与彻底清态**：新增 `SafariImmersiveWebLoginOverlay.kt` 与 `SettingsSourceDetailChildPage.kt`；所有书源默认以支持系统自动填充的网页方式登录，底部双悬浮液态玻璃球最大化网页面积；清除登录态收口至书源详情页，彻底清理 WebView `CookieManager` + `WebStorage` + 内部 CookieStore 并同步重置状态。
   - **瀑布流滤镜收敛、书架精简与返顶胶囊**：收敛低对比浅色滤镜，统一落地与统计页同源的高清晰 45° 日式 AM 漫画网点滤镜（`WaterfallCoverBackdropEffect.kt`）；精简书架页冗余装饰图标，并实现在瀑布流完全滑出屏幕后右下角 `+` 球平滑过渡为主题色 `↑` 返顶按钮；清理目录/标注页重复切换与过渡衔接，阅读器底栏全态亮度同步消除突变。
   - **系列弹窗双球直觉重构 & 加入书架过渡动画**：系列展开页右下角右侧圆球全态钉死为 `×`（关闭 / 退出多选 / 取消排序），左侧 `···` 菜单在进入拖动排序时直接沿 Glasmio 曲线缩回为 `✓`（末帧 `0.34f` 透明度无缝交接，改动后点亮主题色 `.glassProminent`）；修复加入/移入书架抽屉（`OnlineComicDetailShelfAndChapters.kt` / `ShelfDialogs.kt`）的「保存↔移出」/勾选/新建书架原地形变过渡，并移除内层重复 `.imePadding()` 根治弹键盘顶飞顶栏问题。
   - **设置二级侧滑防误退护栏 & 听书功能单开关封存**：`PredictiveBackSubpageHost.kt` 增加前置同步 `SideEffect` `BackHandler` 兜底与退场飞行期返回吸收，并消除 L3 `retainedChild` 退场尾帧的 350ms 盲区，彻底根治设置二级页侧滑偶发直接退出应用；在 `TtsEngineRegistry.kt` 引入 `SQUARTOR_AUDIOBOOK_FEATURE_ENABLED = false` 单总开关完整封存设置项、阅读器章节条耳机钮、划词朗读及全局听书浮层（底层引擎与 WebDAV 同步结构 100% 完整保留，未来重做播放器时一行可解封）。
9. **全链路零视觉降级四波性能优化（Wave 1–4 · 2026-12-22）**
   - **Wave 1（静置 144Hz 帧循环与发热止血）**：墨水小宠（`ShelfMiniDockInkPetRenderer` / `ShelfStraddlingFilterPill` / `ShelfScreen` / `FloatingBottomMiniDock`）切用 `resolvedTickActiveState` + `RESUMED` 门控；Tab 1 书架在阅读器全不透明 / 弹层期间彻底停帧（`MainTabsHost`）；`OnlineComicCoverImage` 与 `OnlineComicShimmerClock` 堵住封面加载后无限过渡泄漏并门控于发现页可见态；`rememberAmbientFlowSeconds` 切 `RESUMED` 并节流睡眠；阅读器时钟缓存 `DateTimeFormatter` 并按整分对齐休眠；`RenderPerfLab` 按生命周期摘挂 `Choreographer`；画廊解码失败立即停止微光并下沉绘制期读取。
   - **Wave 2（GPU 冗余预模糊、AGSL JNI 与重组瘦身）**：`ShelfScreen` 门控 `shelfTopPreBlur` 烘焙并在失活时 `releaseOffscreen()`，顶栏图标色切入绘制期 `liveTintProvider` 消除滚动重组；`SinglePassAgslPopoverGlass` 全量 Uniform 脏检查消除冗余 JNI/RenderEffect 重建；`GlassBackdropFacade` 消除 `subpageGlassSceneBackdrop` 二次 `drawContent()` 并在 `ReaderSettingsSheets` 无弹层时停录释放；`ReaderScreen` HUD-only 模式切双带 `bakeDualBands` 替代全屏模糊；`MainAppShell` 节流小 Dock 飞行期 `rootPreBlur`；`SinglePassAgslLiquidGlass` / `LiquidGlassContactGroup` / `ShelfSeriesModal` 消除逐帧 `Pair`、`ArrayList` 与描边对象分配。
   - **Wave 3（冷启动主线程清零与 Splash 关键路径瘦身）**：`AppViewModel` 构造期 4 处同步磁盘 XML/JSON 加载迁入后台 IO 并在 `_loading = false` 前回填；自定义字体在 `Dispatchers.IO` 并行预热；`loadTtsSettings`（KeyStore2 IPC）与 `loadReadingSessions` 移出 Splash 门控；`MainActivity` 切异步权限弹窗评估并在 `onPreDraw` 放行时上报 `reportFullyDrawn()`；`RenderPerfLabState` 与 `HomeSearchFlipHost` 偏好改后台 IO 水合；`resolveAppVersionName` 缓存 `PackageManager` IPC；`preloadStartupStage1` 复写 `bakeWaterfallTile` 消除 6 次重复 JPEG 解码；`ReadingNowScreen` 在 `t=950ms` 挂载前后台预热 Venera/Legado 单例。
   - **Wave 4（500+ MB 孤儿位图缓存内存治理与防双份常驻）**：为 `ReaderImageCache`（120 MB）、`MangaHardwareEnhancer`（64 MB）、`FixedLayoutPageBitmapCache`（104–168 MB）、`PdfPageBitmapCache`（64 MB）、`ReaderGalleryThumbCache`（升级 32 MB 字节预算）、`StatsMangaHalftoneCache`（64 MB）、`FolderScanCoverCache`（升级 24 MB 字节预算）、`OnlineComicBlurredHeaderCache`、`VeneraSourceRepository`（48 MB）与 `LegadoSourceRepository`（32 MB）补齐分级 `trimMemory(level)` 并全量接入 `MainActivity.onTrimMemory`；`CoverAssetCache.trimMemory` 纳入 112 MB `thumbCache`（`UI_HIDDEN` 保留、`BACKGROUND` 收缩至 24 MB、`MODERATE` 全清）；`CoverBitmapCache` 升级 24 MB 字节预算并移除 `AsyncBookCoverContent` 重复写入，根除书架本地封面双份常驻。
   - **真机双验收 & P0 弹窗收起闪退根治**：魅族 20 R8 正式包实测验证 `MainActivity.onCreate = 25ms`、7,255 帧重度多页交互 `Janky = 4.76%`（`GPU p50 = 6ms`）、退后台 5s 内 `TOTAL PSS 677 → 395 MB (-41.7%)` 且静置 `0` 唤醒、逐帧核查 `0` 视觉降级；同时借 R8 `mapping.txt` 抓获并根治 `LiquidGlassPopoverMorphCore.kt` 等 5 处弹窗/形变尾帧 `< 2px` 时 `coerceIn(1f, rect * 0.5f)` 空区间 `IllegalArgumentException` 闪退，以及 4 处同类型动态上界 `coerceIn(1f, dynamicMax)` 隐患。
10. **真机录屏逐帧视觉突变全清零（2026-12-22）**
   - **瀑布流零瞬移与实时折射回归**：`MainChromeAndDockHost` 滑页缓存改为与 `sharedWaterfallLayer` 精确帧代数锁步（移除 1.8s 容差），`ReadingNowBackdrop` `flowTracker` 恢复重锚定与单帧步长封顶，`AmbientCoverColorCache.waterfallSharpTileCache` 扩容至 160 槽且渲染按全量稳定 `bookIds` 索引杜绝切页封面重排；全链路对齐 `DUAL_FACE_FLIP_REST_LOW` 消除发现页回落提前偷跑；撤回 `MainAppShell` 回退模糊节流与 `ShelfScreen` 切页释放 `waterfallTopPreBlur`。
   - **发现页 / 顶栏 / 小 Dock 与漫画详情主题色对齐**：发现页深色背面同步绘制顶部 `0xFF0C0C11` 冷黑渐变；顶栏双面落位新增 `syncedFaceBackRef` 消除 1 帧宽度膨胀；`MainSharedTopBarComponents` 与 `FloatingBottomMiniDock` 放行活跃双面滑升穿透切页次像素尾段，`DualFaceBackSheetTransitTopBar` 首帧改用 `LocalWindowInfo` 屏高并补 root 坐标兜底，发现页飞行期暂停前景封面预载；漫画详情章节分组芯片与重试按钮统一改用封面提取 `comicPalette.primary`。
   - **系列弹窗双第一卷根治 & 全屏子页顶层浮层驱逐**：`ShelfSeriesModal` 仅在主封面自身归属阅读器 Hero 时隐藏（消除旁卷尾段导致第一卷消失）；`MainReaderHeroCoordinator` 在系列关书尾段已落位（`<= 0.04f`）时直接收尾取消 `doubleBackRetargetAnim`，`MainHeroTransitions` 在系列弹窗仍在渲染时禁用 `doubleBackLeadBook` 杜绝双第一卷叠飞；`VitroPopoverHostState.dismissAndEvictAll()` 在全屏子页推入时即时驱逐 `z = 69f` 残留锚点门户并收紧紧凑菜单不可见尾段。
11. **Wave 5 + R8 `VerifyError` 根治 + Round 1–4 性能深排与魅族 20 真机实测（2026-12-22）**
   - **R8 寄存器溢位 `VerifyError` 根治**：定位并解决 `ShelfScreen` 超大 lambda（279 寄存器）经 R8 合并内联导致对象寄存器被 Boolean 覆写的闪退——聚合 `@Stable ShelfChromeUiState` / `ShelfSeriesUiState`，拆出 `ShelfTopBarOverlaySection` 与 `ShelfHeaderMenusHost`，并在 `android/app/proguard-rules.pro` 增加 `-keepclassmembers,allowobfuscation` 防内联规则（`dexdump` 扫描 + R8 真机 `logcat` 验证 **0 `VerifyError`**）。
   - **Wave 5 & Round 1（主线程卡顿与冷启动消除）**：`SharedPreBlurredBackdrop` 开放 Tab 0 底栏直采（`directBottomLayer` / `bottomBakeVersion`）、`FloatingScrollEdgeFade` 缓存带区 DisplayList 并早退 `<0.25px` 模糊、`MainTopLeftCapsule`/`MainTopRightCapsule` Child A/B 独立 `graphicsLayer()` 解耦、`ShelfSeriesModal` 与 `ShelfBookGridTiles` 惰性录制；`BookMangaDetector` 增 `WeakHashMap` O(1) 缓存；`StatsAnnotations` 跳过 0 条书籍、单趟聚合、动画 padding 延后到 `LazyColumn` 内读；`StatsTypographicCoverCache` 缓存静态 `Typeface`/`Regex` 并后台 `prewarmBatch`；`StatsPosterWallRenderer` 线性测字改精确二分；`StatsModelsAndData` 建按日倒排索引消除 `365×192` 扫描；`EpubStreamEngine.inspectFixedLayout` 后台预热并跳过热缓存 `File.exists()`；冷启动次要预热任务错峰防抢占首屏与开书。
   - **Round 2（在线漫画详情 `159ms` 与切页尖峰治理）**：`WaterfallCoverBackdropEffect` 建进程级 `WaterfallCoverAgslShaderPool` 并闲时预编译 + 脏检 `refractLayer.record`；`WebComicStreamEngine` 彻底移除阻塞 `Thread.sleep(350L)`；`OnlineComicDetailPage` 首话预取延迟 `500ms -> 80ms`；撤回 `ShelfAdaptiveHeaderCanvases` 强制 `Offscreen`；`TabPageLayerCache` 增 `recordedComicFace` 避免发现页退出误刷。
   - **Round 3（一键可回退 `0.25x` 弹窗厚玻璃降采样 + 画廊共享微光）**：`SinglePassAgslPopoverGlass.kt` 新增可一键回退总开关 `internal const val USE_DOWNSAMPLED_POPOVER_THICK_GLASS_BLUR: Boolean = true`（`0.25x` 预烘焙 `thickDsLayer -> thickBakedLayer` + `0.25x` `thickMixLayer` 跨淡入，规避飞行期全分辨率 66px `createChainEffect`）与 `prewarmPopoverAgslShader()`；`ReaderImagesGalleryPanel` 将每卡 `rememberInfiniteTransition` 收敛为单共享 `sharedShimmerPhaseState` 并在缩略图载完自动停摆。
   - **Round 4（真机 `framestats` 定位的 100% 像素等价 GPU 优化）**：`ReadingNowBackdrop` 撤回强制 `Offscreen` 并对暗色网点/黑幕天光 AGSL 增加像素等价早退（`maxCVal > 0.014` 跳过黑缝/底端渐隐 4-tap DoG，`v < 0.47` 跳过下半区天光）；`SinglePassAgslLiquidGlass` 与 `SinglePassAgslFusedDockGlass` 在几何/参数稳定后启用 post-AGSL `Offscreen` 缓存（静止期跳过 AGSL 与输入 FBO，切页/变形/光晕即时退回 `Auto`）；`SinglePassAgslPopoverGlass` 增加阴影 SDF 距离早退；`ReaderMorphingSheetHost` 仅在关闭飞行期将 `sheetContentFreezeLayer` 临时升为 `Offscreen` 单次光栅化；`ShelfMiniDockInkPetRenderer` 与 `AmbientEffects` 统一对齐 `27ms` vsync 桶消除静置 144Hz 空转（交互/眨眼/弹跳 0 延迟回满 144Hz）。
   - **魅族 20（144Hz · 深色 + 漫画网点）全量 R8 实测前后对比**：冷启动 HUD `138.5ms / 27 FPS -> 27.7ms / 136 FPS`；在线详情页 `159ms -> p50=14ms / p95=30ms / top1=27.8ms (-82%)`；统计 `周->全部` `97.0ms -> 144 FPS · max 7.0ms (p95=36ms)`；标注墙进入 `54.6ms -> p95=16ms / p99=23ms (jank 1.99%)`，切全部 `110.7ms -> p95=15ms (jank 3.25%)`；书架筛选 `34–48ms -> p95=17ms (jank 1.40%)`；发现页翻转 `p50=9ms / p95=27ms / p99=32ms`；`书内插图` 打开 `p50=14ms / p95=32ms`（展开 `145 FPS · max 6.9ms`，全分辨率截屏肉眼 0 色带/残影），关闭最差 GPU `27.1ms -> 19.1–24.0ms`；首页满频待机 GPU `10.4ms -> 7.55ms (-27%)`（0.55s 后 Adreno 740 DVFS 自主降频省电至 `10.3ms`）。

## 3. 防回归护栏（继续开发时勿破坏）
- **子页预模糊同源**：所有独立全屏子页必须经 `rememberSubpageGlassPreBlurBundle` 提供 `SharedPreBlurredVitroBackdrop`（严禁写 `LocalPreBlurredVitroBackdrops provides emptyList()`），Hero 目标页（如 `OnlineComicDetailPage`）显式 `useHeroPatchFreeze = false`，含底栏小 Dock 的子页走 `SubpageBottomMiniDockPortal (z=66f)`。
- **Modifier 与坐标顺序**：`.onGloballyPositioned` 必须在按压缩放 `.graphicsLayer` 之前；Hero/Zoom 坐标一律用 `unclippedBoundsInRoot()`；封面与标注关闭阈值锁死 `<= 0.0005f`；冻结层保持 `1:1` 原生分辨率。
- **阴影、Popover 与阅读器大卡片**：带外投影的 `Chrome` 玻璃显隐必设 `CompositingStrategy.ModulateAlpha + wrapContentSize(unbounded = true)`；非玻璃触发源复用 `SettingsPickerRow` 且必传 `anchorContent`；弹出列表遵循方案 B 不在列表表面叠大面积手指光斑；阅读器 `largeSheetMode` 高阻尼单实体圆球融胶囊曲线长期保留；`SinglePassAgslPopoverGlass.kt` 的 `USE_DOWNSAMPLED_POPOVER_THICK_GLASS_BLUR` 实验开关需保持一行可回退（待用户最终确认是否常驻）。
- **R8 `VerifyError` 与测试门禁**：严禁将 `ShelfTopBarOverlaySection` / `ShelfHeaderMenusHost` 合并回 `ShelfScreen` 大 lambda，勿删 `android/app/proguard-rules.pro` 中的防内联 `-keepclassmembers,allowobfuscation`；单测与 R8 打包请**串行执行**（`./gradlew :app:testDebugUnitTest && ./gradlew :app:assembleRelease`），避免 CPU 争抢引发音频单测偶发抖动。
- **图标、字体与设置页方案 B**：生产代码严禁回流 `androidx.compose.material.icons`（统一走 Framework7 `SquartorIcons`）或旧设置卡片形变控制器；布局边距用 `statusBarsIgnoringVisibility` / `navigationBarsIgnoringVisibility` / `displayCutout`。

## 4. 活跃待办（下一阶段性能与演进优先序）
1. **【P0 性能】阅读器全屏大卡（`书内插图` / 目录 / 设置）开合剩余尖峰**：
   - 真机 `framestats` 精确拆解（魅族 20 全量 R8）：① 首次打开 `书内插图` 出现 `iss=41.3ms / ui=38.7ms`（6 张高清 EPUB 彩页首次解码上传 GPU 纹理 + `LazyVerticalStaggeredGrid` 首帧挂载）；② 开合飞行中段最差 GPU `~22–24ms`（`~11–12ms` 为 `ReaderMorphingSheetHost.kt:990-995` 对 `1020×2150` 全屏内容层施加 `0..2.6dp` 全分辨率 `contentBlur` 散焦；另 `~11–12ms` 为 `SinglePassAgslPopoverGlass.kt` 在 `reserveRect` `1080×2250` 区域每帧重跑 AGSL 折射）。
   - 优化方向（凡改采样链须先征得用户同意，默认保持可回退开关）：评估飞行期 `0.5x` 降采样内容散焦（静止 1.0× 原画）、彩页分帧/缩略图预上传、以及 `SinglePassAgslPopoverGlass` 大卡内部平坦区像素填充优化。
2. **【P1 性能】首页 & 书架暗色漫画网点 AGSL 瀑布流 GPU 带宽削减**：
   - `ReadingNowBackdrop.kt:390-466`（`WATERFALL_DARK_HALFTONE_SKYLIGHT_AGSL` / `WATERFALL_LIGHT_HALFTONE_AGSL`）在 `1080×1620`（首页）与 `1080×950`（书架）上逐像素执行 5-tap `±rDog` DoG 边缘检测与 45° 网点计算，满频 GPU 约 `7.55ms`（DVFS 闲置降频至 `10.3ms`）。评估在 100% 视觉等价（或用户批准方案）下以 `half` 精度、低分 DoG 或预烘焙封面网点瓷砖进一步压低 GPU 功耗与发热。
3. **【P2 性能】零星 UI 线程单帧毛刺排查**：
   - 阅读器退出单帧 `ui=41.5ms`（`ReaderScreen.kt` / `MainAppShell.kt`）、`在读 -> 书架` 偶发 `p99=53ms`、在线详情页首帧 `ui=18.3ms`，以及书架小煤球眨眼/扫视阶段唤醒 144Hz 的精细节流评估。
4. **底层 Vitro 纯 `GraphicsLayer` 小范围替换评估**（仅限 `ui/glass/` 内部）与零视觉降级前提下的进一步 GPU/RenderThread 瘦身。
5. **剩余超大 Kotlin 文件渐进拆分（>1,800 行，按需随改随拆）**：本轮已完成 5 处高价值等价拆分——`OnlineComicDetailBodyAndOverlays.kt`（2,170 → 1,022，拆出 `OnlineDetailLowerTabController.kt` + `OnlineComicDetailFlightOverlays.kt`）、`ShelfMiniDockInkPet.kt`（2,107 → 933，拆出 `ShelfMiniDockInkPetRenderer.kt`）、`StatsAnnotationsWall.kt`（1,859 → 1,534，拆出 `StatsAnnotationEditSheet.kt`）、`SinglePassAgslLiquidGlass.kt`（1,839 → 1,156，拆出 `SinglePassAgslFusedDockGlass.kt`）、`ShelfAdaptiveHeader.kt`（1,812 → 1,099，拆出 `ShelfAdaptiveHeaderCanvases.kt`）。后续待按需拆分的超大文件：`ReadingNowOnlineComicSearchFace.kt`（2,702）、`OnlineComicDetailPage.kt`（2,452）、`ShelfScreen.kt`（2,413）、`MainAppShell.kt`（2,385）、`LiquidNavigationDock.kt`（2,330）、`FloatingBottomMiniDock.kt`（2,323）、`ReaderPaginationAndPrefetchHost.kt`（2,011）、`ShelfSeriesModal.kt`（1,943）、`StatsScreen.kt`（1,810）。
6. **后续功能与发版准备（按需）**：后续重做听书播放器时通过 `SQUARTOR_AUDIOBOOK_FEATURE_ENABLED` 解封并顺手修复 `AudiobookPlayerManager` 本地音色去重；待确认下个对外版本节奏时升级 `versionCode` / `versionName` 并打 Tag 触发 GitHub Actions Release。

## 5. 快速迭代与验签小抄
- **日常真机极速迭代包**（正式签名、跳过 R8/LintVital/ArtProfile、仅 `arm64-v8a`，不改脏 `gradle.properties`）：
  ```bash
  cd /home/Uranu_QS/workspace/squartor/android
  timeout 180s ./gradlew :app:assembleDevRelease --console=plain
  # 产物：../build/app/outputs/apk/devRelease/app-devRelease.apk
  ```
- **最终验收 / 发版包**（全量 R8 + 全 ABI，**串行执行**避免单测 CPU 争抢）：
  ```bash
  cd /home/Uranu_QS/workspace/squartor/android
  timeout 420s ./gradlew :app:testDebugUnitTest --console=plain && timeout 420s ./gradlew :app:assembleRelease --console=plain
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
