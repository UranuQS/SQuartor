# SQuartor UI 与交互设计规范（UI Design Spec）

本文档记录 SQuartor 的视觉、动效与交互红线。所有新功能与性能优化均须严格对照本规范执行，未经用户确认不得擅自降级视觉效果或偏离统一风格。

> **规范沉淀铁律（必读）**：凡用户在对话中明确要求「统一设计 / 统一成某处样式」的视觉、动效或交互组件，在完成代码改动的同时，**必须同步将该统一规范及标准代码/参数示范补充写入本文档**，确保后续会话自动遵守，无需用户反复提醒。

---

## 1. 统一表单与弹窗规范（Apple iOS 26 底部液态玻璃抽屉）

以「合并为系列」抽屉为视觉基准，全应用所有**书籍信息编辑、系列重命名/合并、新建书架、确认提示**等轻量表单与弹窗，统一遵循以下规范：

- **容器形态**：必须使用底部悬浮液态玻璃抽屉（`InWindowVitroBottomSheet`），圆角 `30.dp`，底部留白 `12.dp`，顶部居中保留 `36.dp × 5.dp` 胶囊抓手条（`showGrabber = true`），支持下拉手势关闭。
  - **禁止**再新增旧式居中方框弹窗（`InWindowVitroModal` + 右下角「取消 / 保存」双按钮）。
- **Apple iOS 26 三段式顶栏（`36.dp`）**：
  - **左侧**：`34.dp` 圆形中性玻璃关闭按钮 `[×]`（取消/收起）。
  - **居中**：`17.sp` Bold 标题文字（单行不换行）。
  - **右侧**：`34.dp` 高度主题主色胶囊操作按钮（如 `保存`、`合并`、`创建`），无效状态下自动柔和降噪置灰。
- **居中封面光晕区（涉书操作适用）**：
  - 在顶栏下方居中展示书籍/系列封面缩略预览，底层叠加柔和主题色径向光晕（Radial Aura），封面带轻阴影与细描边；若支持更换封面，点击封面或下方轻胶囊即可直接调起系统选图并即时预览。
- **全宽圆角磨砂输入槽**：
  - 最小高度 `48.dp`、圆角 `16.dp`，浅色下 `Black 5.5%`、深色下 `White 8.8%` 底色；聚焦时浮现 `1.dp` 主题强调色描边；输入非空时右侧内置 `24.dp` 圆形 `[×]` 清空按钮。
- **键盘抬升与玻璃折射坐标锁定**：
  - 软键盘弹出时通过 `imePadding()` 顺滑上移，**玻璃/磨砂背景折射采样层必须随屏幕坐标变更实时失效重绘**，严禁携带抬升前的旧坐标缓存导致“窗内透出下方错位残影”。

---

## 2. 书架底部多选操作栏上下文互斥规范

- 底部液态玻璃多选操作栏固定 4 槽位：`全选 / 取消全选`、`移至书架`、`上下文主操作`、`删除 / 确认删除`。
- **第 3 槽位上下文互斥规则**：
  - 仅选中 **1 本单书**（`selectedBookIds.size == 1`）时，显示 **`编辑信息`**（铅笔图标），点击直接弹出统一底部抽屉修改书名、作者与封面。
  - 选中 **2 本及以上书籍**（含选中整个多卷系列）时，平滑弹簧过渡切换为 **`合并系列`**（叠册图标）。
  - 两种状态切换必须带有平滑的图标与文字淡入淡出 + 弹性缩放过渡动画，禁止生硬跳变。
- 书架三列网格封面保持海报级洁净观感，不在网格封面上常驻叠加 `···` 按钮；列表模式行尾与系列展开页保留快捷 `···` 入口，阅读器「书籍信息」面板右上角（关闭按钮左侧）提供 `38.dp` 圆形铅笔编辑入口，全部汇聚到同一套底部编辑抽屉。

---

## 3. 液态玻璃与动效防倒退红线

1. 底部导航 Dock、顶栏胶囊与悬浮抽屉在滑入/滑出过渡期间保持实时玻璃质感，不得在动画中途切换为不透明色块闪屏。
2. 开书/关书 Hero 封面过渡必须保持 Frame-0 目标框确定性与单调轨迹，冷开书不得被后台初始化阻塞动画或过早露白框。
3. 任何性能优化均须执行「帧率数据 + 真机深/浅色逐帧画面」双验收。

---

## 4. 按钮弹出层回收惯性回弹规范（Close-Landing Elastic Rebound）

凡触发液态玻璃弹出菜单（`VitroGlassPopoverMenu`）、形变浮层（`VitroGlassMorphingPanel`）或抽屉/浮窗的圆形/胶囊触发按钮（包括底部 Dock `+` 球、顶栏胶囊按钮、阅读器目录/Aa/听书球、系列展开页单卷 `···` 按钮等），在浮层关闭回收归位至原按钮时，**必须执行统一的落位惯性回弹（“抖一下”物理回弹）**：

- **触发时机**：监听 `onOrbVisibilityChanged` / `orbVisibilityProvider`；当触发按钮在浮层展开期间隐身（`< 0.15f`）并重新显形归位（`>= 0.15f`）时触发。
- **物理参数基准**：`orbLandScale` 先 `snapTo(0.84f ~ 0.86f)`，随后以欠阻尼弹簧 `spring(dampingRatio = 0.36f, stiffness = 460f)`、`initialVelocity = 1.6f` 回弹至 `1.0f`。
- **省电模式兼容**：`LocalPowerSaveMode.current == true` 时自动跳过回弹，直接落位 `1.0f`。
- **渲染约束**：缩放必须施加在 `graphicsLayer` 或 `drawWithContent` 中心缩放阶段，严禁改变外层布局尺寸或导致玻璃 `GlassBackdrop` 坐标重算闪烁。

---

## 5. 全应用统一 Apple iOS 26 液态玻璃页面架构规范（禁止 Android Material Design 扁平风格）

SQuartor 的视觉语言严格遵循 **Apple iOS 26 悬浮液态玻璃（Liquid Glass）**，**严禁在任何新增页面、翻转背面、二级设置页或弹窗中使用扁平不透明灰底卡片、传统 Android Material Design 标题栏或原生居中 `Dialog` 方框**：

1. **统一顶栏原位液态形变（`SharedTopChromeBar`）**：
   - 所有主 Tab 页面及其 3D 翻转背面（例如：`在读 ↔ 搜漫`、`统计 ↔ 标注`），**必须共用顶部常驻液态玻璃 `SharedTopChromeBar`**（左侧 `44.dp` `[ • 标题 | 副标题 ]` 液态玻璃胶囊 + 右侧 `44.dp` 液态玻璃功能球/胶囊），翻转时顶栏在原位丝滑形变文字与图标，**严禁在翻转背面自绘 MD 大标题栏并隐藏/撞车顶栏**。
2. **统一悬浮液态玻璃控件**：
   - 页面内的搜索栏、来源/分类筛选胶囊、空状态卡片、功能按钮与分段控制器，**必须**采用 `ios27GlassSurface` / `vitroInteractiveCard`（真实 `GlassBackdrop` 折射 + 光学描边 + `vitroFingerSpotlight` 手指点亮高光 + `glassPressable` 按压弹性缩放），圆角统一遵循全胶囊（`CircleShape`，搜索/操作按钮 `44.dp`）或大圆角卡片（`22.dp ~ 26.dp`）。
3. **统一底部悬浮抽屉（禁止原生 `Dialog`）**：
   - 所有书籍/漫画详情、书源配置、账号登录与确认弹窗，统一采用 `InWindowVitroBottomSheet`（`30.dp` 圆角、`36.dp × 5.dp` 抓手条、三段式顶栏），彻底杜绝 Android MD 居中对话框。
4. **进度条与状态文字连续过渡**：
   - 书架九宫格、列表视图与系列展开页中的阅读进度条宽度、出现/消失以及「未读 / 已读 XX% / 已读完」文案变化，均须使用弹簧/淡入淡出过渡，禁止无动画瞬变。
5. **严禁「大框套小框」嵌套卡片**：
   - 漫画详情页章节目录、搜索历史胶囊、书源列表、发现流网格等均须直接铺陈在开放画布上，通过留白、字重层级、发丝分隔线与轻盈的半透明液态玻璃独立单元建立视觉秩序；**严禁**在圆角胶囊、章节按钮或列表外再套一层不透明或半透明白色大圆角底框。
   - 封面卡片保持海报级洁净，严禁在封面上常驻叠加黑底不透明来源角标。
6. **克制精简文案（禁止多余说明文字）**：
   - 弹窗与抽屉标题、按钮保持极简干练（如 `加入书架` 而非 `加入书架（可多选）`），不堆叠多余的括号注解或冗长教学提示语。

---

## 6. 列表越界回弹、下拉文字惯性与顶栏二级胶囊统一规范

1. **全应用列表/网格统一 `tanh` 阻尼拉动回弹（严禁使用 Android 原生拉伸）**：
   - 书架页、漫画探索/搜索页等主滚动列表与网格，统一使用与书架页一致的 `tanh` 阻尼位移回弹（`maxPullDp = 36.dp`，松手以 `spring(dampingRatio = 0.62f, stiffness = 420f)` 回弹归位），**禁止**使用系统默认的 `rememberPlatformOverscrollFactory()` 拉伸形变。
2. **文本触发型下拉菜单统一落位回弹惯性（iOS 方向微位移 + 克制阻尼）**：
   - 凡点击文字/胶囊锚点展开 `VitroGlassPopoverMenu` 或 `VitroGlassMorphingPanel`（如设置页下拉选项、漫画页「分类 ⌄ / 第 X 页 ⌄」等），菜单关闭归位时文字须沿收口方向执行带方向性的轻量惯性回吸：轻微缩放（`0.95f → 1.0f`，`spring(dampingRatio = 0.64f, stiffness = 460f, initialVelocity = 0.45f)`）叠加沿收口方向的 `~2.dp` 微位移回弹（如向下展开的面板缩回左上角时 `translationX: -2.dp → 0dp`、`translationY: -2.2.dp → 0dp`，`dampingRatio = 0.66f, stiffness = 460f`），杜绝原地夸张放大缩小。
3. **顶栏二级胶囊纯净玻璃一致性**：
   - `SharedSecondaryMorphCapsule`（漫画翻页栏 / 书架状态筛选栏）与顶栏左右胶囊统一采用无额外灰底的纯净 `Ios27GlassVariant.Chrome` 液态玻璃，不在深/浅色下叠加浑浊灰底 `tintOverride`。
4. **横向分段轨与章节区间轨统一滑行指示条与方向切换动效（严禁静态硬切）**：
   - 应用内所有横向分段轨与区间标签轨（包括漫画详情页章节区间轨、阅读器章节目录弹窗区间轨 `01–49 / 50–98 / …` 及所有同类分段标签），**严禁**使用静态布尔显隐下划线或无动画硬切内容；
   - **必须**统一实现：共享弹簧滑行指示条（记录各分段标签实际水平坐标与宽度，以 `spring(dampingRatio = 0.76f, stiffness = 440f)` 平滑位移并自动居中滚动轨）、标签字色平滑过渡（`animateColorAsState`），以及下方列表/网格按左右方向执行轻柔滑动淡入淡出（`AnimatedContent` + `slideInHorizontally` / `fadeIn`）。
5. **严禁在 `glassBackdrop` 录制子树内再次采样祖先 `LocalVitroBackdrop`，且严禁在 Vitro 玻璃容器上/内使用 `CompositingStrategy.Offscreen + BlendMode.DstIn/DstOut`**：
   - 凡位于 `.glassBackdrop(...)` 录制容器内部的子组件（如阅读画布内的上下话切换提示胶囊），严禁读取 `LocalVitroBackdrop.current` 传给 `ios27GlassSurface(backdrop = ...)`，避免形成 `RenderNode` 自引用环引发 `libhwui.so` 栈溢出闪退；
   - 在 `InWindowVitroBottomSheet`、`VitroGlassMorphingPanel`、`VitroGlassPopoverMenu` 等 Vitro 实时液态玻璃容器或其内部子树上，**严禁**使用 `CompositingStrategy.Offscreen` 配合 `BlendMode.DstIn` / `BlendMode.DstOut` 遮罩（Android 16 HWUI 下会导致模糊挖穿或整块内容清空变白板）；边缘渐隐必须改用普通 `SrcOver` 同色微渐变。
6. **全应用与设置页弹窗强制实时液态玻璃 + 高对比度可读性规范（严禁裸灰底无模糊假弹窗）**：
   - 设置主目录、所有二级设置子页（含书源设置、书源账号登录、WebView 登录、WebDAV 云同步、下拉选项菜单）及业务页的所有 `InWindowVitroBottomSheet`、`InWindowVitroModal`、`VitroGlassPopoverMenu`、`VitroGlassMorphingPanel`，**严禁**写死 `backdrop = null` 或 `preferOpaqueIosSheet = true`（仅省电/无实时材质模式回退）；
   - 所在页面必须在外层同级内容区挂载 `.glassBackdrop(sheetPageBackdrop)` 并将该 `backdrop` 传给同级外部的弹窗层（保持严格同级隔离、杜绝自引用环），确保弹窗背景呈现真实模糊与边缘折射，绝不允许底层锐利文字无模糊直接透出；
   - 当悬浮形变面板（如在线漫画「分类与排行」）覆盖在彩色高饱和封面网格上方时，必须采用**高磨砂柔光液态玻璃底色**（浅色约 `86%~88%` 乳白微透 + 实体微浮白胶囊、深色约 `86%` 深墨微透 + 柔光玻璃胶囊）与适度压暗幕布，兼顾液态玻璃折射质感与清晰易读性；且严禁在 3×3 漫画网格上方额外插入挤占高度的第 3 行筛选栏破坏底栏对齐。

---

## 7. 浮层与列表滚动边缘模糊渐隐遮罩统一规范（Scroll Edge Veil）

以书架系列展开页（`ShelfSeriesGridAndDragCanvas.kt`）为全应用唯一视觉基准，所有可滚动的浮层面板、底部抽屉、弹出列表与网格，统一使用 **AGSL 渐进径向模糊 + S 曲线透明淡出遮罩**：

- **唯一实现入口与参数基准**：统一复用 `ScrollEdgeTokens.SheetTop`（`topFadeStart = 8.dp`、`bottomFadeInset = 6.dp`、`bottomFadeSpan = 28.dp ~ 30.dp`、`maxBlur = 9.dp`），通过 `Modifier.scrollEdgeVeil(...)` 或 `Modifier.unifiedScrollEdgeBlurFade(...)` 挂载；严禁自绘半透明颜色渐变条或使用 `CompositingStrategy.Offscreen + BlendMode.DstIn`（参见 6.5 条）。
- **边缘满载归零红线（严禁按剩余滚动距离线性衰弱强度）**：
  - 只要某侧仍有可滚动内容（`canScrollBackward` / `canScrollForward` 为 `true`，哪怕只剩几 dp），该侧遮罩强度**必须为满载 `1.0f`**，保证最贴边的 `bottomFadeInset`（`6.dp`）彻底透明归零（`alpha = 0`），严禁因剩余距离短而把强度缩放成 `< 1f` 导致半透明内容直接撞上 `clipToBounds()` 产生水平硬截断。
  - 若为了避免首次滚动挂载 AGSL 渲染层时出现闪烁，应使用 `unifiedScrollEdgeBlurFade(..., keepEffectMounted = true)`，并用 `animateFloatAsState(if (canScroll...) 1f else 0f, tween(160))` 平滑收放边缘强度，保持可滚态恒为 `1f`、滚到底/顶时丝滑归零。
- **标准调用示范**：
  ```kotlin
  // 方式 A：常规浮层 / 列表（与书架系列展开页 ShelfSeriesGridAndDragCanvas.kt 1:1 一致）
  Modifier.scrollEdgeVeil(
      spec = ScrollEdgeTokens.SheetTop,
      enableTop = canScrollBackward,
      enableBottom = canScrollForward,
      bottomFadeSpanOverride = 28.dp,
      enabled = canScrollBackward || canScrollForward,
  )

  // 方式 B：常驻 AGSL 防挂载闪烁版（如在线漫画分类形变面板）
  val topEdgeStrength by animateFloatAsState(
      targetValue = if (scrollState.canScrollBackward) 1f else 0f,
      animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
      label = "panelTopEdgeStrength",
  )
  val bottomEdgeStrength by animateFloatAsState(
      targetValue = if (scrollState.canScrollForward) 1f else 0f,
      animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
      label = "panelBottomEdgeStrength",
  )
  Modifier.unifiedScrollEdgeBlurFade(
      enableTop = true,
      topFadeStart = ScrollEdgeTokens.SheetTop.topFadeStart,
      topFadeEnd = 30.dp,
      enableBottom = true,
      bottomFadeSpan = ScrollEdgeTokens.SheetTop.bottomFadeSpan,
      bottomFadeInset = ScrollEdgeTokens.SheetTop.bottomFadeInset,
      maxBlur = ScrollEdgeTokens.SheetTop.maxBlur,
      enabled = true,
      topStrengthProvider = { topEdgeStrength },
      bottomStrengthProvider = { bottomEdgeStrength },
      keepEffectMounted = true,
  )
  ```

---

## 8. 书籍与在线漫画打开过渡统一规范（对齐本地书籍 Hero）

凡由书籍/漫画封面打开的阅读器或在线漫画详情页，**必须与本地书籍（`MainHeroTransitions.kt` + `MainHeroCoverFlightLayer.kt`）保持完全一致的过渡机制与手感**：

- **复用统一几何与投影管线**：直接复用 `HeroFrameGeometry` + `computeHeroCoverBoxFrameState`、零分配 `HeroDynamicCoverRectShape`、预烘焙 9-patch 外投影 `HeroBackdropPrebakedShadowLayer`，以及底层 `MainHeroUnifiedBlurFreezeContainer` 的 1/4 分辨率 3 级预烘焙高斯模糊 + `5.5%` 景深退后缩放 + 物理 R 角。
- **等比封面展示与独立溶出曲线**：封面按原始宽高比居中放大（禁止非等比拉伸变形），复用 `computeNonSeamlessLoadingAwareCoverAlpha` / `computeNonSeamlessHeroCoverAlpha`；内容层使用 `minOf(cardW / w, cardH / h)` 居中缩放并走独立 `revealAnim`（打开 `24ms` 延迟挂载 + `28ms` 保持 + `180ms` 溶入；关闭复用 `computeNonSeamlessReaderContentAlpha` 在 `0.88 → 0.48` 先溶出内容，再由等比封面在 `0.72 → 0.36` 溶回缩槽）。
- **动画期性能优化红线**：开合动画期间暂停实时 Vitro 离屏玻璃重录，网络/解析延后到弹簧接近落位后执行，禁止在形变卡片外缘叠加白色线框描边。
