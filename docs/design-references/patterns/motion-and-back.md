# 转场引擎、预测性返回与全站 10 条零突变工程法典

> 本文件为 [DESIGN.md](../../../DESIGN.md) 的一层深度专题参考，凡修改页面切换、Hero 飞行、预测性返回、Zoom 展开、列表重排、骨架屏或滚动渐隐时必读。

---

## 1. T1 竖向 Sheet Deck（主 Tab 正/背面切换 · 整页 3D 翻转已彻底废除）

> **历史澄清**：在读 ↔ 发现、统计海报 ↔ 标注墙的旧版整页 3D Y 轴翻转已彻底删除（`DualFace3DFlipPrimitives.kt` 与 `MainSharedTopBarComponents.kt` 均锁定 `rotationY = 0f, rotationX = 0f`）。仅统计海报墙内部点击系列磁贴钻取保留单块 `SeriesCardFlip`。

- **物理运动模型（`DualFace3DFlipPrimitives.kt`）**：
  - 统一弹簧 `spring(0.92f, 340f, visibilityThreshold = 0.0004f)`；
  - **背面（发现 / 标注墙）**：100% 不透明物理 Sheet 从底部 `height → 0` 竖直滑入，顶部动态圆角 `32.dp → 0.dp`；Tab 0 与 Tab 2 的顶部压暗与高光边**必须同步做浅/深色自适应**（禁止在浅色模式下写死深色白边）；
  - **正面（在读 / 统计海报）**：保持 100% 不透明退后（缩放 `1.0 → 0.95`、上移 `12.dp`、裁切 `24.dp` 圆角），0 双层叠影。
- **顶栏零快照交接与零冻结红线**：`t < 0.9996f` 时 `SharedTopChromeBar` 随正面卡片退后被升起圆角拱顶自然裁切，背面自带 1:1 过渡顶栏胶囊，待 `t >= 0.9996f` 原子交接；全程**严禁冻结 `rootPreBlur` 或停录 `rootBackdrop`**。

---

## 2. Hero 封面飞行与快速连续重入可打断协议（`HeroMotionSpec.kt`）

- **Frame-0 目标框确定性 & 预热缓存 Key 一致性**：本地书籍与在线详情 1:1 共用 `HeroFrameGeometry`、`HeroDynamicCoverRectShape`、预烘焙 9-patch 投影（`PrebakedOuterShadow`，128×128 内部 `CLEAR` 挖空零堆分配）与 1/4 分辨率 3 级预模糊 + `5.5%` 景深退后。开书在 `t = 0ms` 必须获得确定性目标矩形（缓存命中或零 I/O `predictInitialCoverTargetForPage0`），严禁起飞后再因异步分页切框折线；`ReaderPreloadCache` 在预热写入、Frame-0 查询与 `ReaderScreen` 读写两端必须经 `normalizeSignature` 保持 Key 100% 一致，防止附加色值/版本号分段错位导致缓存 100% 穿透。
- **防深色四角闪白**：详情页与阅读器解除物理 R 角裁切阈值严格锁定 `HeroMotionSpec.FULLY_EXPANDED_THRESHOLD`（`0.998f`），并同步 `window.decorView` 深浅背景色。
- **非无缝正文页平滑溶出**：开书封面溶出 `0.22 → 0.68`（冷分页未就绪时由 loading-aware cover 托底），关书文字溶出 `0.88 → 0.48`、封面回显 `0.72 → 0.36`、纸底消退 `0.36 → 0.12`，全程 0 空纸闪白、0 裁切黑边。
- **同步退场池 & 快速连续进出可打断**：
  - 严禁任何点击冷却锁（如 `if (isClosing) return` 阻塞重新打开）或在组合阶段读 `isClosing` 引发关闭首帧整树重组；
  - 支持 `MAX_RETIRING_HERO_FLIGHTS = 2` 退场飞行池；退出途中重点击同一目标**必须同步回收退场进度与速度**（对标 `HomeSearchFlipHost.reclaimRetiringDetailFlight` 直接返回 `(progress, velocity)`，**严禁另起异步 `launch { snapTo(...) }` 与 `LaunchedEffect` 竞争 `MutatorMutex` 导致画面冻死半空**）；
  - 所有打开在线详情的入口（书架 / 在读 / 发现 / 最近阅读 / 追更）在点击瞬间**同步**写入 `activeDetailBackdropCoverPatchState` 与预热模糊头图，杜绝底栏补丁延迟 1 帧。

---

## 3. 双引擎预测性返回协议（`PredictiveBackSubpageHost.kt`）

所有全屏二级推进页（最近阅读、追更、在线详情、**搜索页与搜索详情页**、导入页、以及**全部设置二级与深层子页 — 方案 B**）统一接入 `PredictiveBackSubpageHost` 或同源 `PredictiveBackHandler`：

1. **引擎一（原生 Android 14+/16 系统侧滑）**：对接 `PredictiveBackHandler` + `MainActivity.syncPredictiveBackWindowFrame`，在屏幕左、右双侧触发 iOS 横向 Push + 底层 `-33%` 视差（`IOS_PUSH_PARALLAX_RATIO = 0.33f`）。
2. **引擎二（页内 144Hz 跟手右滑）**：在左右各保留 **`SYSTEM_EDGE_RESERVE_DP = 36.dp`** 严禁截胡系统侧滑箭头的前提下，支持页内任意区域跟手右滑返回；提交与取消均应保留松手速度，统一弹簧（进 `0.88/380`、退 `1.0/420`、取消回弹 `0.86/460`，阈值 `<= 0.001f`）。**撤回侧滑取消时（含 `CancellationException`），必须立即平滑回弹归零并清理手势态，严禁页面卡死在松手半空。**
3. **跨进程 Binder 抖动平滑**：强制经精确解析临界阻尼弹簧（`PredictiveBackSpringTracker`, `ω = 38 rad/s`）平滑 60/80Hz SystemUI `BackEventCompat.progress` 量化抖动，保证 144Hz 0 抽搐、0 过冲。
4. **进场期强制锁定红线**：页面入场动画未落位前（`progress < 0.985f` 或 `!openSettled`）**必须禁用系统与页内两侧返回感应**，杜绝进场途中侧滑引发画面突跳放大；往复拉动侧滑时严禁触发底层重烘或顶栏/遮罩闪烁。
5. **层级冲突隔离与防穿透退应用护栏**：当子页之上打开了详情页或阅读器时，子页自身 `backEnabled` 必须为 `false`，仅最顶层宿主消费返回事件；`PredictiveBackSubpageHost` 在 `PredictiveBackHandler` 之前同步挂载低优先级 `SideEffect` `BackHandler` 安全网，并在 L2 退场可视飞行段（`absorbBackDuringExit = true`）吸收连按/连滑返回，L3 嵌套子页同步通知父级 `hasNestedChild`（严禁以 `retainedChild != null` 制造 350ms 盲区），根治二级页快速侧滑直接退出应用。

---

## 4. App Store Today 一镜到底 Zoom 物理规范（`StatsAnnotationsZoomEngine.kt`）

- **推进 / iOS 26 顺向惯性过冲收起**：
  - 打开严格临界阻尼 `ω = 19 rad/s`（`kZoomPushSpring`, `1.0 / 440f`），**统一纯直线缩放展开（`verticalLead = false`，直来直去，禁止弧形曲线上拱）**，同步宽高比例与圆角（Scrapbook `18.dp → 26.dp` / Bento `10.dp → 22.dp`），头图、正文与分隔线同轴锚定**真正一镜到底**，严禁靠粗糙淡入淡出缩放冒充，严禁文字上下飘移；
  - **纯压暗无模糊背景红线（书架系列弹窗 & 标注浮卡）**：书架系列弹窗与标注墙 `BookZoomModal` / `ItemZoomModal` 展开后一律保持底层书架/标注墙**清晰锐利无模糊**，仅叠加 Apple 压暗遮罩（`DIMMING_LIGHT_ALPHA = 0.42f` / `DIMMING_DARK_ALPHA = 0.58f`），严禁将液态玻璃球压在 22dp 灰浊高斯模糊背景上（3 级背景模糊金字塔仅限阅读器 Hero、退场飞行与在线详情使用）；
  - **标注关闭与快速二连返回统一 iOS 26 缓冲回弹（仅限标注，书架书封保持无回弹）**：`popCloseSpringSpec()` 采用真实 iOS 26 `landingSpring` 手感（**`stiffness = 235f, dampingRatio = 0.72f, visibilityThreshold = 0.0005f`**）；过冲段（`t < 0` 或双连 `retarget > 1`）底层布局尺寸锁死在 `sourceRect`（**0 文字重排**），通过纯 GPU `graphicsLayer` 的 **`translationX/Y + scaleX/Y` 精确 $C^1$ 连续外推未截断 `Rect.lerp`**，让卡片顺着飞行矢量轻轻冲过槽位约 `3.8%` 再柔和弹回对齐（严禁把位置截断在 `sourceRect` 仅原地缩缩放造成「撞墙发抖」）；双连返回共享同源单实体 `morphT` 代理卡，杜绝底栏双字重影。
- **零前冲回弹 & 快速重入不瞬移**：
  - 触发 Zoom 的卡片在非多选模式下**必须关闭点击按缩**（`scaleOnPress = isSelectionMode`），避免起飞前 `1.0 → 0.94 → 1.0` 抽搐；
  - `BookZoomModal` 与 `ItemZoomModal` 均须以 `(visible, activeKey)` 驱动动画，在交互关闭途中重点击时从当前 `activeDeparture` 同步回填 `flightProgress`，严禁 1 帧瞬移满屏；
  - 页内横滑返回手势必须严格保留左右 **`36.dp`** 系统边缘返回区，且逐步补齐原生 `PredictiveBackHandler` 预览。

### 4.1 全站底部 Dock 统一退避与返场物理契约（强制红线）

- **唯一曲线源（`SquartorMotion.DockRetreatDown` / `DockRetreatUp`）**：全站所有会导致底部主 Dock 或悬浮小 Dock 退场与返场的入口——包括**书架 / 在读 / 统计海报墙 / 标注 / 最近阅读打开与退出阅读器**、**发现 / 追更 / 书架进入与退出在线详情页**、**标注浮卡与书架系列浮卡开合**，以及**所有二级推进子页（设置子页、最近阅读、追更、导入、统计详情）、搜索展开与统计纯享展示**——**必须 100% 共享同一套 Apple 物理弹簧**：
  - **下移避让**：`spring(dampingRatio = 1.0f, stiffness = 420f, visibilityThreshold = 0.0005f)`，行程 `176.dp`，**全程保持真·实时单趟 AGSL 世界坐标折射**（经 `LocalDockLiveSlideTickProvider` 每帧驱动并放开屏底 `Y` 截断，越过屏底区域以纯白/纯黑画布托底）+ 尾段 `[0.78..0.98]` 软淡出；
  - **返回上移**：`spring(dampingRatio = 0.92f, stiffness = 220f, visibilityThreshold = 0.0005f)`；凡由 Hero / Zoom 浮层驱动退场，**必须在关闭目标态确立且 `depth <= 0.62f`（`SquartorMotion.DockRetreatRiseDepthThreshold`）时立刻提前起步上浮**，使底栏与书封/浮卡柔和同频落位；
  - **严格禁令**：严禁再将底栏位移硬截断映射在 Hero 进度的前 `16%`（会导致开书 ~35ms 急砸下移、退书枯等 85% 时长后再僵硬爬出），严禁把退场中的底栏拍成静态离屏快照拖动冻结封面或在越过屏底时用 `computeClampedBackdropSampleOrigin` 将 `sampleY` 卡死在 `backdropH - boxH`，严禁给子页或单一 Tab 私写更硬的 `520f / 560f` 速率，严禁把已由 `MainBottomNavigationDockSlot` 托管的开书场景重复写入 `hideDockState` 导致双倍位移。

---

## 5. 全站 10 条「零突变」防回归工程法典（所有页面一律遵守）

1. **Modifier 顺序铁律（防起飞/落地 2–4px 漂移）**：`.onGloballyPositioned` / `.onPlaced` **必须写在**按压缩放 `.graphicsLayer { scaleX = pressScale }` **之前**，严禁把坐标采集放在按压缩放子树内部。
2. **未裁切坐标铁律（防滚到视口边缘压扁）**：所有 Hero / Zoom / 弹窗锚点卡片必须调用 `unclippedBoundsInRoot()` / `unclippedVisibleBoundsInRoot()`（或 `localBoundingBoxOf(clipBounds = false)`），**严禁使用会被滚动视口裁切的 `boundsInRoot()`**。
3. **关闭亚像素结算铁律（防末帧 4–14px 瞬移）**：所有封面 Hero、退场飞行池、标注 Zoom 关闭弹簧 `visibilityThreshold` 统一锁死 **`<= 0.0005f`**（2400px 屏 `<= 1px`）；所有取消回弹弹簧必须显式传 `visibilityThreshold`（严禁省略跌回 Compose 默认 `0.01f`）。
4. **Hero 落位槽 1:1 契约（防落地阴影/边框闪现）**：每类封面入口必须在 `HeroLandingSlotKind` 登记专属槽位（锁定圆角、`resolveHeroSlotShadowConfig` 静态阴影、发丝外圈与是否有书脊压痕），落地最后一帧与静止卡 100% 像素对齐。
5. **冻结层 1:1 原生分辨率铁律（防开合清晰度突跳）**：阅读器等静态过渡冻结层（`readerTransitionFreezeLayer`）必须按原生 **`1:1`** 尺寸录制，严禁 `3/4` 或 `1/2` 降采样导致落地瞬间文字由糊变锐。
6. **无封面排版 1:1 锁死律（防文字字号/换行跳变）**：静止无封面卡、主飞行层、退场飞行池必须共享完全一致的 `TypographicCoverPlaceholder` 参数（`isCompact` / `isLarge` / 字号 / 行数 / 内距 / 眉标），且必须传入完整 `sourceBook`（包含 `recentTransientBooks`）。
7. **Frame-0 同步准备律（防重排/换行闪 1 帧）**：卡片重排、`FlowRow` 换行归位或展开动画，必须在 `onPlaced` / 首帧绘制前**同步**写入 `MutableFloatState` 初值，严禁等 `LaunchedEffect` 或 `scope.launch` 到下一帧才起动画闪出 1 帧目标位。
8. **骨架屏 → 真实内容交叉溶出律（防闪现）**：全站所有异步加载区块（目录、评论、分类、直达搜索、书架/在读首屏）从骨架切到内容必须走统一交叉溶出（旧骨架 `160ms` 淡出 + 新内容 `240ms` 淡入 + `8.dp → 0.dp` 轻升），严禁裸 `if (loading) Skeleton else Content` 硬切。
9. **系统栏 Insets 稳态与状态栏恢复律（防整屏跳动与卡死隐藏）**：
   - 全站布局边距一律使用 `statusBarsIgnoringVisibility` / `navigationBarsIgnoringVisibility` / `displayCutout`；
   - 退出沉浸阅读器时，恢复状态栏的条件**仅判断阅读器是否已退出且过渡落位**，严禁绑定 `!hideDockState`（否则从最近阅读/追更/系列/设置子页退出阅读器后状态栏将永久卡死隐藏）。
10. **状态提交零误伤 & 连续显隐律**：
    - 仅预览在线详情或 `< 3s` 且 0 翻页/0 切章的阅读误触，不得清除追更未读红点或改写最近阅读重排顺序；
    - 列表重排/删除统一使用 `SquartorMotion.ListReorder`（`spring(0.86f, 420f)` + `fadeIn(200ms) / fadeOut(160ms)`）；折叠区域统一复用 `ExpandableCurtainMotion`（`0.86/420` 展开、`0.90/460` 收起、箭头单图标 `animateFloatAsState(180f)` 旋转）；主列表统一 `shelfTanhVerticalOverscroll(36.dp)` + `LocalOverscrollFactory provides null`；
    - **详情页零跳变专项**：简介展开/收起必须在 `BoxWithConstraints` 内用 `rememberTextMeasurer()` 首帧同步算清 2 行与全文高度并走弹簧过渡（`0.90/340` + 省略号交叉淡出 + 深滚收起稳锚），禁首帧 `fullHeight == 0` 爆开；章节目录 ↔ 吐槽双页签切换只要 `firstVisibleItemIndex >= 1 || firstVisibleItemScrollOffset > 2` 即临时启用底部占位锚定，根治高列表切短列表时的 `LazyColumn` 触底夹断瞬移，且评论行严禁叠落位后二次 `animateItem` 淡入；
    - **图标着色与阅读高亮同步律**：顶栏 `× ↔ 🔍` 图标色严格绑定 `homeSearchExpanded` + `180ms` 平滑着色防搜索退出末帧变色突变；阅读器划词选中高亮退出透明度必须与弹出操作菜单收起进度同步淡出，严禁窗口柔退而正文高亮 1 帧硬消。
