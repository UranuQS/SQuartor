# SQuartor UI 与交互设计规范（UI Design Spec）

本文档记录 SQuartor 的视觉、动效与交互红线。所有新功能与性能优化均须严格对照本规范执行，未经用户确认不得擅自降级视觉效果或偏离统一风格。

> **规范沉淀铁律（必读）**：凡用户在对话中明确要求「统一设计 / 统一成某处样式」的视觉、动效或交互组件，在完成代码改动的同时，**必须同步将该统一规范及标准代码/参数示范补充写入本文档**，确保后续会话自动遵守，无需用户反复提醒。

---

## 1. 统一表单与弹窗规范（Apple iOS 26 底部液态玻璃抽屉）

以「合并为系列」抽屉为视觉基准，全应用所有**书籍信息编辑、系列重命名/合并、新建书架、确认提示**等轻量表单与弹窗，统一遵循以下规范：

- **容器形态**：必须使用底部悬浮液态玻璃抽屉（`InWindowVitroBottomSheet`），圆角 `30.dp`，底部留白 `12.dp`，顶部居中保留 `36.dp × 5.dp` 胶囊抓手条（`showGrabber = true`），支持下拉手势关闭。
  - **禁止**再新增旧式居中方框弹窗（`InWindowVitroModal` + 右下角「取消 / 保存」双按钮）。
- **Apple iOS 26 三段式顶栏（`36.dp`）**：
  - 必须采用 `Row(spacedBy(10.dp))` 弹性排布（严禁 `Box` 写死固定 `padding` 导致宽按钮与长标题重叠遮盖）：
  - **左侧**：`34.dp` 圆形中性玻璃关闭按钮 `[×]`（取消/收起）。
  - **居中**：`weight(1f)`、`TextAlign.Center`、`16.5.sp ~ 17.sp` Bold 标题文字（单行截断）。
  - **右侧**：`34.dp` 高度主题主色胶囊操作按钮（精炼 2~3 字如 `保存`、`登录`、`合并`、`创建`），无效状态下自动柔和降噪置灰。
- **内嵌 WebView 网页登录抽屉高度与视口规范**：
  - 含内嵌 `WebView` 的登录/过盾抽屉，在网页页签下统一启用 `InWindowVitroBottomSheet(fillHeightSymmetric = true, enableDragToDismiss = false)`，使弹窗顶部（状态栏下 `14.dp`）与底部（导航栏上 `14.dp`）对称铺展，`WebView` 占满剩余垂直空间（`weight(1f)`），并注入通用 `dvh/dialog` 视口兜底避免现代前端模态框塌缩。
- **已安装书源列表行统一规范（漫画 / 轻小说 1:1 统一）**：
  - 书源设置中的漫画源与轻小说源统一采用单行 `60.dp` 列表项：左侧展示书源名 + 能力副标题与内联登录态（已登录显示 `6.dp` 翡翠绿点 `emeraldCol` + `已登录`，未登录显示 `· 未登录`），右侧统一为 `30.dp` `[···]` 圆形操作球（带 §4 落位弹性回弹）+ `Ios27GlassToggle`；点击整行或 `[···]` 弹出 `VitroGlassPopoverMenu` 统一承接「登录账号 / 账号管理」「修改源地址 / 源设置」「移除书源」，严禁在书源行下方另起一行堆叠静态登录按钮。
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
2. **文本触发型下拉菜单统一落位回弹惯性（`C¹` 连续动量冲击，严禁 `snapTo` 瞬移与迟滞触发）**：
   - 凡点击文字/胶囊锚点展开 `VitroGlassPopoverMenu` 或 `VitroGlassMorphingPanel`（如设置页下拉选项、漫画页「分类 ⌄ / 第 X 页 ⌄」等），菜单关闭交接时必须与按钮回弹一致在 **`anchorVisibility >= 0.15f`** 瞬间立即接棒（严禁等到 `>= 0.90f` 文字已在原位停稳后再触发）；
   - 位移与微缩放必须采用 **`C¹` 连续初速度冲击**（从静止原位 `scale = 1.0f / offset = 0dp` 出发，通过 `initialVelocity` 沿收口方向自然冲过头再回吸归零：缩放 `initialVelocity = -1.35f`、`spring(dampingRatio = 0.56f, stiffness = 460f)` 柔和下压 `~3.2%`；位移 `initialVelocity = ±72~92 dp/s`、`spring(dampingRatio = 0.62f, stiffness = 460f)` 沿收口方向自然过冲 `~1.8–2.1dp` 后回吸归零），**严禁**使用 `snapTo(0.95f) / snapTo(±2dp)` 制造零初速阶跃瞬移跳变。
3. **顶栏二级胶囊纯净玻璃与投影完整一致性**：
   - `SharedSecondaryMorphCapsule`（漫画翻页栏 / 书架状态筛选栏）与顶栏左右胶囊统一采用无额外灰底的纯净 `Ios27GlassVariant.Chrome` 液态玻璃，不在深/浅色下叠加浑浊灰底 `tintOverride`。
   - 切页与常态下必须保持 `CompositingStrategy.ModulateAlpha`，严禁因 `alpha < 1f` 触发 `Auto` 离屏裁剪把外圈投影切掉，且严禁在 3D 翻转途中置 `suspendVitroBlur = true`。
   - **深色模式底部 Dock 氛围光一致性**：全站深色底部氛围光统一克制在 `peakAlpha = 0.085f`；设置页底部光必须跟随设置页自身 `accentColor`（樱花粉），禁止串用全局书封主色；Tab 0 切页滑动层 `waterfallSlideLayer` 在深色下裁切至 `0.68h`（瀑布流溶散线之上），防止实心黑底遮挡常驻底部氛围光引发落位骤亮。
4. **开放画布无框分类条 / 横向分段轨与章节区间轨统一规范（严禁静态硬切与胶囊套框）**：
   - 应用内所有开放画布分类条、双页签栏与横向分段/区间标签轨（包括漫画详情页「章节目录 / 吐槽」双页签与章节区间轨、追更更新页书源分类条「全部 / Komiic / 禁漫天堂 / …」、阅读器章节目录弹窗区间轨 `01–49 / 50–98 / …` 及所有同类分类标签），**严禁**外包圆角灰底大框、使用静态布尔显隐下划线或无动画硬切内容；
   - **视觉与动效基准**（以漫画详情页 `章节目录 108  吐槽` 为唯一视觉模板）：
     - 直接铺陈在开放画布上，底部贯穿一条 `0.8.dp` 柔和发丝分隔线（与正文左右 `20.dp` 对齐）；
     - 标签项排布采用 `15.5.sp ~ 16.sp`（选中 Bold `palette.text`、未选中 Medium `palette.muted`）+ 紧随其后的 `12.sp` SemiBold 等宽数字计数（选中主题强调色，未选中柔和灰），若某分类含待处理新更可在计数右侧附加一颗 `5.dp` 主题色微点；
     - **共享弹簧滑行下划线**：记录各标签 `onPlaced` 实际水平坐标与宽度，在底部发丝线上绘制高 `2.6.dp` 全圆角主题色指示条（宽约标签宽的 `66%`、居中对齐），以 `spring(dampingRatio = 0.76f, stiffness = 440f)` 平滑滑移并在超宽横向滚动时自动居中活跃项；
     - **平滑过渡**：标签字色/数字色走 `animateColorAsState`，下方内容区按目标索引方向执行轻柔水平滑动 + 淡入淡出（`AnimatedContent` + `slideInHorizontally` + `fadeIn`），滚动列表顶部叠加 §7 AGSL 边缘渐隐遮罩使其在发丝线下方柔和消隐。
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

---

## 9. 全屏内容列表页与数据概览浮层统一规范（严禁大框套小框与 MD 表格堆叠）

以「最近阅读」（`RecentReadingFullScreenPage.kt`）、「追更更新」（`OnlineComicUpdatesPage.kt`）与统计页「本周阅读总览」（`StatsDashboardOverlay.kt`）为视觉基准，全应用所有**全屏内容列表页**与**液态玻璃数据概览浮岛**统一遵守以下规范：

### 9.1 全屏内容列表页与空状态画布（最近阅读 / 追更更新 / 统计空海报墙 / 同类书单页）
- **开放画布与上下环境光**：直接铺陈在统一纯净画布（`palette.unifiedCanvasBackground`，浅色 `#F5F5F7` / 深色 `#0A0B0F`）之上，顶部叠加柔和主题色天幕渐变（`topSkylightBrush`，深色 `9.5%` / 浅色 `8.5%`）与 `StatusBarEdgeVeil`，深色模式底部统一叠加 `DitheredDockBottomThemeGlow(accentColor = palette.primary)`（严禁空状态页退化为纯黑 `#000000` 上下全黑背景）。
- **纯净液态玻璃顶栏**：顶部左右悬浮胶囊统一使用 `44.dp` 高纯净 `Ios27GlassVariant.Chrome` 液态玻璃（配合 `rememberIsolatedVitroBackdrop` 与 `syncVitroBackdropCoordinates`），**禁止**在深/浅色下叠加浑浊灰底 `tintOverride`。
- **严禁状态横幅灰框与逐行卡片套框**：
  - 状态提示（如检查时间、检查进度）直接融入首段分组标题右端，检查中仅在标题下方呈现 `2.dp` 主题色细进度线，**禁止**在列表顶部套灰色圆角横幅框；
  - 列表项直接铺陈在开放画布上，**严禁**逐行包裹圆角灰底边框卡片；
  - 左侧 `58×78.dp`（`8.dp` 圆角）海报封面附带轻投影与深色微光，按压仅执行封面微缩（`0.968f`，`spring(0.72f, 540f)`），无 Material 灰块水波纹；
  - 行间采用**严格对齐文本列起点**（`start = coverWidth + gap`，如 `72.dp`）的 `0.6.dp` 缩进发丝分隔线，不贯穿封面下方；
  - 右侧仅对高优先动作/新状态（如 `+N 话` / `继续`）使用轻量半透明强调胶囊，常态项仅保留克制右箭头 `›` 或留白；
  - 若列表页支持来源/状态横向分类（如追更更新页书源分类条 `全部 | Komiic | 禁漫天堂 | …`），**必须**直接复用 6.4 条的开放画布无框下划线分类条（`0.8.dp` 发丝线 + `2.6.dp` 弹簧滑行下划线 + 方向切换 `AnimatedContent` + §7 顶部滚动渐隐遮罩）；
  - 统一接入 `Modifier.shelfTanhVerticalOverscroll`（见 6.1 条）与封面 Hero 过渡。

### 9.2 液态玻璃数据概览浮层（统计总览及同类浮岛）
- **浮岛内部绝对零嵌套小框（严禁大框套小框）**：
  - 外层 `VitroGlassMorphingPanel`（`26.dp` 圆角）作为唯一玻璃容器；浮岛内部**严禁**再嵌套圆角胶囊分段槽、灰色圆底按钮框、数字徽章框或灰底进度条轨道；
  - 顶栏翻期箭头（`‹` `›`）与关闭（`×`）采用无底框裸轻触图标；底部周期切换采用纯文字时间轴（从左到右按时间递增，如 `11/9 · 11/16 · 上周 · 本周`）配合选中项下方一颗 `4.dp` 弹簧滑行发光微点（`spring(dampingRatio = 0.76f, stiffness = 440f)`）。
- **去 Material Design 表格化与零重复信息**：
  - **禁止**使用 3 列竖线分割的 MD KPI 表格、重复堆叠同一指标，或使用居中手风琴折叠条（`展开排行 v`）堆叠长表格；
  - 推荐采用一屏空间分栏（方案 B）：上半区左列纤细大字号主指标（`FontWeight.Light` 等宽数字）+ 精炼无重复两行辅助读数，右列紧凑交互式丝绸贝塞尔光波图（峰值直接标注在波峰上方，支持划动实时联动主指标）；
  - 下半区直接以**横向真实书封画廊带**（`LazyRow` + `horizontalScrollEdgeBlurFade` 安全 AGSL 横向边缘渐隐，封面下方仅留 `2.dp` 书脊色悬浮占比细线、无灰槽）替代垂直 MD 表格，点击封面直达海报墙定位。

---

## 10. 在线内容发现页与详情页组件强制复用规范（漫画 / 轻小说 1:1 统一）

在线漫画、在线轻小说及后续所有在线扩展内容，**严禁另起炉灶复制粘贴“表面相似”的平行 UI 页面**，必须直接复用同一套核心页面与组件管线，确保几何比例、滚动阻尼、底栏对齐、液态玻璃材质与 Hero 动效 100% 像素级一致：

### 10.1 发现页与搜索页（唯一管线：`ReadingNowOnlineComicSearchFace.kt`）
- **统一网格 / 列表滚动容器**：所有在线发现与搜索结果必须直接走 `ReadingNowOnlineComicSearchFace.kt` 内的同一套 `AnimatedContent` + `LazyVerticalGrid`：
  - **统一越界拉伸回弹**：必须挂载 `Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)`（同时 `CompositionLocalProvider(LocalOverscrollFactory provides null)` 禁用 Android 原生拉伸），与书架页及漫画页保持完全一致的 `tanh` 阻尼手感（见 §6.1）；
  - **三列网格底栏精确对齐**：第 3 行（前 9 项）与第 4 行之间必须插入 `Spacer(Modifier.height(row4DockAlignSpacerDp))`（`GridItemSpan(maxLineSpan)`），确保第 4 行封面顶部与底部悬浮 Dock 对齐比例与漫画页、书架页像素级一致；
  - **统一卡片与列表行组件**：三列网格统一复用 `OnlineComicGridCard`（统一封面高宽比、`10.dp` 圆角、`ShelfBookGlowBitmapCache` 封面光晕、`drawShelfLeadCoverRestingShadow`、`0.968f` 弹簧按压缩放、`liveCoverRects` 实时归位坐标），列表模式统一复用 3-row-flush 的 `OnlineComicListRow`（严禁另写灰底圆角卡片框）；
  - **统一翻页与过渡**：翻页复用同款水平弹簧滑切与末尾 `OnlineComicNextPageDeckCard`；加载态复用 `OnlineComicGridCardSkeleton` / `OnlineComicListRowSkeleton`；顶部复用 `topFadeOverlayBrush` 滚动渐隐遮罩；
  - **统一顶栏下拉与三槽胶囊**：左上角 `[ • 轻小说 | <当前源> ⌄ ]` 仅列出当前模式已启用书源（漫画/轻小说切换统一归右上角模式按钮）；第二行统一复用 `SharedSecondaryMorphCapsule` 三槽液态玻璃胶囊（`⊞ <分类> ⌄ | 第 N 页 ⌄ | 下一页 ›`），分类展开面板与漫画页 `OnlineComicCategoryMorphPanelContent` 1:1 对齐：顶行直接承接无框下划线分组标签（横向安全 AGSL `horizontalScrollEdgeBlurFade`，严禁 `Offscreen + DstIn`），下方采用自适应 `FlowRow` 纯文字无框 `CircleShape` 胶囊（仅选中态显示浅色胶囊底与 `0.9.dp` 主题描边，未选中态严禁堆叠深灰矩形方框）+ `shelfTanhVerticalOverscroll`（带手势取消安全回弹）+ §7 `unifiedScrollEdgeBlurFade`。
  - **在读顶栏右上角合并胶囊规范**：`Tab 0` 正面右上角采用与书架 1:1 统一的纯图标液态玻璃胶囊，启用任一在线扩展时为 3 图标 `[ 追更 | WebDAV 同步 | 昼夜切换 ]`（未启用在线扩展时收敛为 2 图标 `[ WebDAV 同步 | 昼夜切换 ]`），追更有新更时在图标右上角叠加 `5.5.dp` 主题色微点，WebDAV 同步中平滑形变为 `17.dp` 圆头转圈进度条。
  - **详情页实时书库同步红线**：在线详情页（`OnlineComicDetailPage.kt`）严禁仅读取被后台冻结的 Tab 0 快照，必须直接读取 `liveLibraryBooksState` 与未提交章节覆盖层 `pendingChapterIndexByBookId`，并同步最新拉取章节回 tracked `BookEntry`，保证「继续阅读」与章节高亮实时一致。

### 10.2 全屏详情页（唯一宿主：`OnlineComicDetailPage.kt`）
- **严禁另写独立详情页文件**：在线轻小说与在线漫画必须共用同一个 `OnlineComicDetailFullScreenHost` / `OnlineComicDetailFullScreenContent`（挂载在根级 `MainOnlineComicDetailSlot`，`zIndex = 65f`，完全覆盖顶栏与底栏 Dock）：
  - **上半区与悬浮控件 100% 原样复用**：左上角 `44.dp` 返回球必须使用 `OnlineComicDetailPage.kt` 的 `.vitroInteractiveCard(shape = CircleShape, variant = Ios27GlassVariant.Chrome, tintOverride = topOrbTint, showFloatingCapsuleChrome = true, maxPullDp = 14.dp, pressScaleTarget = 1.12f)` 且严格位于 `detailBackdrop` 同级兄弟层（杜绝 §6.5 自引用环与泛紫/灰球异常）；同时原样复用封面实景模糊头图（`OnlineComicBlurredHeaderCache`）、吸顶液态玻璃标题胶囊、左下角回顶球、居中 `138.dp × 0.71`（`16.dp` 圆角）封面、标题/元信息、羽化标签行、左 `48.dp` 圆形 `[🔖]` 书签球（复用 `OnlineComicMultiShelfSheet`）+ 右通栏 `48.dp` 主题色主按钮、开放画布折叠简介，以及全套 Hero 开合/半分辨率冻结帧/平行退场飞行池；
  - **仅按内容形态差异化下半区目录**：
    - 漫画模式：保持 3 列话数网格 + 单行本/连载话分组 + 区间轨 + 吐槽页签；
    - 轻小说模式：沿用同一条 `章节目录 N` 发丝下划线头栏与 `⇅ 正序/倒序` 胶囊，下方采用**无框单列折叠分卷列表**（**所有卷/分段默认收起**，点卷头展开完整章节标题单列行，严禁外包灰框或卡片边框）。

---

## 11. 全应用状态切换与展开/收起「零硬切」动效红线（Mandatory Continuous Transitions）

写任何新 UI 或新增任何交互状态切换时，**连续过渡动画是写第一行代码时的必选项，不是事后补丁**。除省电模式（`LocalPowerSaveMode.current == true`）外，全应用严禁裸 `if (flag)` 引发 1 帧闪现或下方元素瞬移跳位：

1. **折叠 / 展开区域（分卷目录、分组列表、附加面板、简介折叠等）**：
   - **严禁**在 `LazyColumn` / `Column` 中仅用 `if (isExpanded) { items(...) }` 硬插入/硬删除，导致子项一帧闪现、下方分组瞬移跳位；
   - 必须使用 `AnimatedVisibility` 配合垂直幕布展开与淡入淡出：
     - 展开：`expandVertically(animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f), expandFrom = Alignment.Top) + fadeIn(tween(220, easing = FastOutSlowInEasing))`
     - 收起：`shrinkVertically(animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f), shrinkTowards = Alignment.Top) + fadeOut(tween(150, easing = FastOutSlowInEasing))`
   - **超大列表性能兼顾（如单卷 70~500 章）**：首屏可见区（前 `24` 项）放进幕布 `AnimatedVisibility` 内保证开合丝滑平推，其余长尾项走 `LazyColumn` 虚拟化 `items` 并挂载 `Modifier.animateItem(fadeInSpec = tween(200), fadeOutSpec = tween(140), placementSpec = spring(dampingRatio = 0.86f, stiffness = 420f))`；同时给所有相邻卷头/分隔线挂 `Modifier.animateItem(placementSpec = spring(dampingRatio = 0.86f, stiffness = 420f))`，确保下方所有卷头跟手平推零跳变。
2. **展开/收起箭头与方向图标（`⌄` / `⌃`、`›` / `⌄` 等）**：
   - **严禁**用 `if (expanded) KeyboardArrowUp else KeyboardArrowDown` 硬切两个不同图标；
   - 必须使用单个图标（如 `KeyboardArrowDown`）配合 `animateFloatAsState(if (expanded) 180f else 0f, spring(dampingRatio = 0.78f, stiffness = 460f))` 施加 `graphicsLayer { rotationZ = rot }` 连续旋转；颜色同步走 `animateColorAsState`。
3. **按钮文案与排序/筛选状态切换（如 `展开 ↔ 折叠`、`正序 ↔ 倒序`、`开始阅读 ↔ 继续阅读`）**：
   - 文案切换必须使用 `AnimatedContent`（轻柔纵滑 + 淡入淡出），按钮/文字色与分隔线透明度走 `animateColorAsState` / `animateFloatAsState`；
   - 列表排序（如 `正序 ↔ 倒序`）或筛选条件切换必须携带平滑方向滑移 + 淡入淡出过渡（如详情页 `lowerBodyAlpha` / `lowerBodyOffsetX`），严禁无过渡瞬变。
4. **真机验收强制录屏抽帧（禁止用静态落位图代替）**：
   - 凡涉及展开/收起、排序切换、图标翻转或面板弹出的改动，**必须用 60fps `screenrecord` 录制完整交互过程并抽取中间过渡帧肉眼核查**，确认存在连续的高度展开、位移平推与图标旋转过程帧，严禁仅靠点击前/后两张静态截图即宣告通过。
