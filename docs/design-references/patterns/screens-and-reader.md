# 全站页面、设置页（方案 B）与阅读器/听书专属结构契约

> 本文件为 [DESIGN.md](../../../DESIGN.md) 的一层深度专题参考，汇集全站 7 大业务表面、设置页（方案 B）、阅读器与听书播放器的专属结构约定。所有页面均须服从 `DESIGN.md` 的 **`16.dp` 统一外墙**、`0.5.dp` 发丝线、`AppleEmptyStateView` 空态与 `SquartorTypography` 字阶铁律。

---

## 1. 全站共享顶栏、底栏与滚动边缘约定

- **共享顶栏（`SharedTopChromeBar`）**：左右外墙统一 **`16.dp`**、顶距 `topInset + 10.dp`（含 `displayCutout`）、高度 `44.dp`；左胶囊 + 右圆球/融合胶囊统一采用 Glasmio 尺寸自适应膨胀与 `16.dp` 2D 果冻拖拽（纯展示胶囊设 `enabled = true, clickEnabled = false`）。
- **胶囊副标题按需显示**：有真实信息呈 `[ • 标题 | 副标题 ]`（数字必带 `tnum`），空/冗余数据时隐去分隔线收敛为 `[ • 标题 ]`；设置页版本号全页**唯一**留存在顶栏左胶囊 `• 设置 | vX.Y.Z`。
- **二级全屏页左上角**：需标明来源的钻取页用 `44.dp` `[ ‹ ]` 独立圆球 + `8.dp` + 标题胶囊；内容自明身份页（最近阅读、追更）仅保留独立 `44.dp` `[ ‹ ]` 球；全部使用 `LiquidGlassOrb`（`Color.Unspecified` 统一 Chrome 染层，禁硬写高白底色）。
- **主底栏下滑收缩（iOS 26 贴边对齐）**：在书架/发现等长列表下滑收起底栏时，主 Dock 与右侧 `+` 球同步缩至 `44.dp`（与 Mini-Dock **1:1 等高**）并分别贴左右 `16.dp` 外墙对齐，严禁做普通居中线性缩放。
- **统一滚动边缘渐隐**：所有可滚主 Tab（含 Tab 0 背面发现页）与二级推进页（含设置二级页）必须挂载顶部 `StatusBarEdgeVeil` / `scrollEdgeVeil`；所有带底部悬浮小 Dock 的子页（含最近阅读、追更、在线详情页）必须挂载 `BottomMiniDockScrollEdgeFade` 并使用 `computeMainDockBottomDp(navBottom)` 对齐底距。

---

## 2. Tab 0：在读页 & 在线发现页

- **在读页（`ReadingNowScreen`）**：
  - 外墙 `16.dp`；顶部采用水洗色/封面氛围天幕 + 瀑布流（深色 `waterfallSlideLayer` 裁切至 `0.68h`）；深色模式 `最近阅读 >` 胶囊须与浅色同源接入预模糊宿主；右上融合胶囊有在线扩展时 3 图标 `[ 追更 | 同步 | 昼夜 ]`，无扩展时 2 图标 `[ 同步 | 昼夜 ]`（追更提醒为 `5.5.dp` 主题微点，同步中形变为 `17.dp` 进度圈）。
  - 视觉主角为在读大 Hero 书封卡（`13.dp` 圆角 + `PrebakedOuterShadow`），下方开放画布横滑最近阅读轨（`10.dp` 圆角），阅读返回重排序与消失条目保持统一 `ListReorder` 连续动画；周时长与相对时间等所有动态数字强制开启 `tnum`。
- **发现页与搜索页（唯一宿主：`ReadingNowOnlineComicSearchFace.kt`）**：
  - 外墙 `16.dp`，三列网格与书架 1:1 统一（列缝 `10.5.dp`、比例 `0.714`、`10.dp` 圆角），列表行与书架 1:1 统一（比例 `0.67`、`12.dp` 圆角）；全部 3 类封面卡必须将 `.onGloballyPositioned` 置于按压缩放 `.graphicsLayer` 之前；所有空态统一用 `AppleEmptyStateView`；搜索页与搜索详情页均完整接入预测性返回（支持撤回平滑回弹），顶栏 `× ↔ 🔍` 图标色绑定 `homeSearchExpanded` 连续过渡无末帧跳色。
  - 顶栏须挂载顶部边缘渐隐（修复根面纱对 Tab 0 背面漏出 `0f` 问题）；分页模式整页对齐（`9k / 3k / k×rows`），末屏有下一页时，底部小 Dock 右侧以单趟 AGSL 融合浮现 `44.dp` `[ › ]` 球并整体左移居中；直达 ID 搜索与分类抽屉加载必配 `160/240ms` 骨架交叉溶出。
  - **分类与筛选浮层（`AppleCategorySheet`）**：外层 `.regular` 液态玻璃（无抓手条、无不透明顶栏底板），内层 0 描边纯实心 Inset Grouped 2 列卡（`20.dp` 同心圆角 + `0.5.dp` 发丝线）+ 全高 `Box` + `ScrollEdgeTokens.TocSheet`。

---

## 3. 全屏在线详情页、追更页与最近阅读页

- **全屏详情页（唯一宿主：`OnlineComicDetailPage.kt`，根级 `z = 65f` / 独立 `z = 84f` / 阅读器内 `z = 88f`）**：
  - 接入统一预模糊宿主 + `glassSceneBackdropWithHeroPatchFreeze`；外墙统一 `16.dp`；顶栏 `44.dp` 返回球、吸顶标题胶囊（溢出挂载 `AGSL_HORIZONTAL_SCROLL_EDGE_VEIL` 水平软渐隐跑马灯）、回顶球与复制提示 Toast 统一走 `LiquidGlassOrb` / `LiquidGlassCapsule`（`Color.Unspecified` 自适应染层 + `ModulateAlpha` 防投影灰框）；底部悬浮小 Dock 下方挂载 `BottomMiniDockScrollEdgeFade`；书签球与排序胶囊严禁反向按缩或 `backdrop = null`。
  - 上半区 `138.dp × 0.71` `16.dp` 圆角封面（目标框使用 `unclippedBoundsInRoot()`）、左 `48.dp` 书签球 + 右 `48.dp` 主题主按钮、开放画布折叠简介（`rememberTextMeasurer()` 首帧同步测高 + `0.90/340` 弹簧 + 省略号交叉溶出 + 深滚收起防触底瞬移）。
  - 下半区顶行 `章节目录` + `22.dp` + `吐槽/评论` + 右对齐 `⇅ 正序/倒序`，仅顶行保留唯一弹簧跟手主题下划线；双页签在头部已滚动（`scrollOffset > 2px`）时切换必须临时锚定底部占位防止 `LazyColumn` 夹断回跳，评论行与加载更多移除二次 `animateItem` 淡入；漫画目录采用 0 描边双栏 `0.5.dp` 发丝线排版（当前话左侧 `3.dp` 主题竖条 + `在读` 轻标），目录与评论两个 Tab 均须具备骨架屏交叉溶出；轻小说采用默认全收起无框单列折叠分卷；评论行左 `36.dp` 头像与顶栏圆球垂直同轴、无描边气泡（`5/15/15/15.dp` 圆角、`Body 15.sp/22.sp` 正文、时间戳与点赞数开启 `tnum`）。
- **全屏列表页（最近阅读 / 追更，`z = 28f`）**：
  - 统一接入 `PredictiveBackSubpageHost` + `glassSceneBackdropWithHeroPatchFreeze` + `SharedPreBlurredVitroBackdrop` + `SubpageBottomMiniDockPortal (z = 66f)`（底栏严禁裸 `AnimatedVisibility` 裁切投影；底部辅助筛选胶囊必须向外膨胀，严禁 `0.94f` 按缩）；
  - 外墙统一 `16.dp`（与展开搜索栏对齐零凸出）；列表行 `58×78.dp` `8.dp` 圆角封面 + `0.968f` 按缩 + `0.5.dp` 缩进发丝线；最近阅读不放进度条与百分比，其 Popover 必传 `anchorContent`；追更页仅保留「有新章节 / 追更中」（不展示已追平栏目），点开详情同步写入底栏封面补丁，无封面行与飞行详情 1:1 复用 `TypographicCoverPlaceholder`，且仅当真实进入阅读器并达成有效停留/翻页/切章后才清除 `+N` 更新标并平滑消融条目。

---

## 4. Tab 1：书架、系列弹窗与多选小 Dock

- **书架与少书 Mini-Dock**：外墙 `16.dp`；第二行通宽发丝线 + `2.2.dp` 弹簧主题下划线，下方滚动网格紧贴发丝线 `clipRect(top = hairlineYPx)` 裁切；三列网格封面洁净无常驻 `···`；少书书架与瀑布流间支持根壳 `UnifiedFloatingBottomMiniDock` 双向零闪跨屏飞行与墨水小宠（`ShelfMiniDockInkPet`）连续落位变形。
- **批量多选态（书架 & 标注统一规范）**：
  - 顶栏左显示 `已选 N 本 / N 条`（`tnum`）胶囊、右保持 `···` 圆球；中置小 Dock 与墨水小宠保留不消失；
  - 底部主 Dock 连续缩形为与 Mini-Dock **等高 `44.dp` 的纯图标胶囊** + 右侧独立 `44.dp` `[ × ]` 关闭球（去文字、留 `20.dp` 图标，单选/多选上下文图标如编辑笔平滑显隐，删除经二次确认并带统一 `ListReorder` 消失过渡）。
- **书籍系列弹窗（`ShelfSeriesModal`, `z = 24f`）**：顶栏常态仅留 `···` + `×` 两球，弹窗内全部菜单走系列复合画布 `SharedPreBlurredVitroBackdrop` 实时模糊；每本分卷行尾放无背景纯 `···`（`编辑信息 / 从头阅读 / 移出系列` 3 项），长按直进批量选择；支持 Q 弹开合（关闭阈值收敛至 `<= 0.001f`）与顶栏下拉关闭（`>= 74.dp`）。

---

## 5. Tab 2：统计海报墙 & 标注墙

- **统计海报墙（`StatsScreen`）**：外墙 `16.dp`、`topInset` 补齐 `displayCutout`；左胶囊纯展示 `• 统计 | 本期 · 时长`（`tnum`，无下拉箭头，保留 2D 果冻拖拽；系列钻取呈 `‹ 系列名 | N卷`）；右胶囊精简 `单本 / 系列` + 导出菜单（严禁在玻璃胶囊外手画 `.border()` 硬描边）；动态条带 `ratio^0.82`、纯画布 `2.dp` 实心暗缝、双线性滤波抗摩尔纹、焦点放大 `wallTargetZ = min(scaleX, scaleY)`；系列钻取保留 `SeriesCardFlip`。
- **标注墙（`StatsAnnotationsWall`）**：
  - 外墙 `16.dp`；顶栏状态栏渐隐与全站统一（`36.dp`）；搜索栏与 Zoom 弹窗均须接入 `SharedPreBlurredVitroBackdrop` 走单趟 AGSL；底部采用 `44.dp` 时间段小 Dock（`周 / 月 / 年 / 全部`），切至 `全部` 时保持干净简洁，切时段卡片不得上顶跳位；
  - 深色模式下**严禁**把彩色铺成方块大底色，仅以强调色呈现语义标记；全部卡片（Scrapbook 与 Today）非多选态关闭点击按缩且使用 `unclippedBoundsInRoot()`，点击触发 App Store Today 风格一镜到底 Zoom 展开（`z = 68f`，关闭与双连返回统一 `0.72 / 235` iOS 26 顺向 GPU 惯性过冲回弹 + 阈值 `0.0005f`，`BookZoomModal` 与 `ItemZoomModal` 均支持交互退出途中 0ms 重入不瞬移，并严格保留 `36.dp` 系统返回边缘区）；
  - 漫画收藏页按精确 `pageIndex` 高清渲染真实收藏页（严禁模糊缩略图/封面回退/黑底角标）；长按进入与书架统一的 `44.dp` 纯图标多选小 Dock（全选、单选态编辑、确认删除 + `[ × ]` 球）。

---

## 6. Tab 3：设置页（方案 B）、书源管理与导入

> **设置页唯一准绳（已落地）**：设置主页与全部二级/三级子页已完成方案 B 架构统一（退役旧卡片形变控制器、接入 `PredictiveBackSubpageHost`、Framework7 `SquartorIcons`、Inter Variable 与自定义本地 UI 字体导入），后续新增设置项必须 100% 遵循本节。

### 6.1 页面结构、画布与导航转场（方案 B）
- **画布与外墙**：全部设置主页与二级/深层子页使用 **L0-Grouped 画布**（浅 `#F2F2F7` / 深 `#000000`）+ **`16.dp` 统一左右外墙**（与主壳 `16.dp` 顶/底栏垂直严丝合缝，消除旧版 `4.dp` 错轴）。
- **导航转场（方案 B · 标准 iOS 横向 Push）**：
  - **设置主页 → 全部二级设置子页（外观 / 阅读与排版默认 / 字体与图标 / 存储 / WebDAV 同步 / 听书 / 书源与账号 / 渲染实验室 / 关于），以及二级 → 三级子页，全部统一走 `PredictiveBackSubpageHost` 标准 iOS 横向 Push**（底层 `-33%` 视差、左右 `36.dp` 系统边缘保留区、`ω = 38` 平滑、进场 `0.88/380`、退场 `1.0/420`、取消回弹 `0.86/460` 保留松手速度、进场 `progress < 0.985f` 期间严格禁用侧滑）；
  - 已彻底退役旧版 `SettingsFastPropertyMorphOverlay` 与 `SettingsNestedChildMorphController` 卡片离屏录制形变（由 `GlassArchitectureGuardrailTest` 自动守门禁回流），根除离屏黑帧、进场侧滑跳大与跨卡打断硬切风险；
  - 离开设置 Tab（切其他 Tab 或进阅读器）时同步状态与宿主 `settingsSubPageOpenState`，杜绝子页残留卡在主顶栏/底栏之下。

### 6.2 设置二级页统一脚手架与预模糊链（`SubPageScaffold`）
- **预模糊与单趟 AGSL 强制同源**：二级页脚手架必须提供真实可用的 `SharedPreBlurredVitroBackdrop`（随实时滚动与主题氛围光烘焙），**绝对禁止写 `LocalPreBlurredVitroBackdrops provides emptyList()` 清空预模糊**，也禁止关掉 AGSL 高光改贴旧 Canvas `.vitroFingerSpotlight`。
- **顶栏 Chrome（与全站 1:1 统一）**：
  - 顶距 `topInset + 10.dp`（含 `displayCutout`）、高度 `44.dp`、左右 `16.dp`；
  - 左上使用唯一原语 **`LiquidGlassOrb`**（`44.dp` `[ ‹ ]` 球、`16.dp` 拖拽、Glasmio 自适应膨胀 `~1.24×`、`tintOverride = Color.Unspecified` 随 `glassBlurLevel` 响应）；
  - 页面展开态显示左对齐 `PageHero (30.sp Bold)` 大标题，滚动超过 `42.dp` 后平滑淡出并由顶部居中 `44.dp` **`LiquidGlassCapsule`** 标题胶囊承接；该标题胶囊**必须**包裹 `CompositingStrategy.ModulateAlpha + wrapContentSize(unbounded = true)` 防投影灰方框，溢出时启用 `AGSL_HORIZONTAL_SCROLL_EDGE_VEIL` 水平软渐隐跑马灯；
  - 顶部必须挂载 `StatusBarEdgeVeil`（`36.dp`），确保内容滚过浮动返回球与标题胶囊下方时平滑渐隐不硬截断。
- **主题/深浅/字体/图标热同步**：切换深浅模式、主题强调色、玻璃模糊度、自定义 UI 字体时，`SettingsThemeAtmosphereGlow` 与常驻 `SharedPreBlurredVitroBackdrop` 必须即时重烘，页面零残留旧主题底色。

### 6.3 设置页排版与控件选型矩阵
- **信息克制原则**：主页顶栏左胶囊为全页**唯一**版本号位置（`• 设置 | vX.Y.Z`）；头图仅留克制 `SQuartor` 字标，页脚仅放 `关于 SQuartor · 检查更新 ›`；二级页仅在有真实功能主角（如外观主题预览、存储占用概览）时置顶展示，无天然主角严禁硬造装饰头卡。
- **分组与行排版参数**：
  - 分组卡：`SettingsTonalGroupCard`（圆角 `22.dp`，浅 `#FFFFFF` / 深 `White 6%`，`0.5.dp` 极细边，卡内水平内距 `16.dp`，板块垂直间距 `18.dp`，严禁大框套小框）；
  - **唯一组头样式**：`Caption (12.sp SemiBold)`，置于卡外上方（`start = 12.dp, bottom = 6.dp`），彻底废除旧版 `IosSettingsSection (12.5sp)` 与 `SettingsTonalSection (13sp)` 双套组头；
  - 行高与字阶：单行 `54–56.dp`（含副标题 `64.dp`，书源行 `60.dp`）；主标签 `Body (15.sp Medium)`，副标题 `Caption (12.sp)`，尾值 `Subhead (13.5.sp, tnum)`；行间分隔统一 `0.5.dp` 发丝线（浅 `Black 6.5%` / 深 `White 8%`，统一缩进 `16.dp`，有前导图标时对齐文字起点）；
  - 图标与按压：全部使用 `SquartorIcons`（Framework7 MIT），**纯中性单色无彩底**；可点击设置行按压统一 `0.968f` 弹簧微缩 + `TextHandleMove` 触感。
- **设置控件唯一选型表**：

| 交互类型 | 唯一标准控件 | 约束要点 |
| :--- | :--- | :--- |
| **短单选（`<= 7` 项）** | `SettingsPickerRow` → `LiquidGlassPopover` | 严格遵循非玻璃锚点模板（传 `anchorContent`、`anchorCornerDp = 16.dp`、`Color.Unspecified`、`onOrbVisibilityChanged`），尾值开 `tnum` |
| **长单选（`> 7` 项）/ 表单 / 账号配置 / 字体导入 / 危险确认** | `LiquidGlassSheet` | 外层 `ReaderSheet` 玻璃 + 内层 0 描边 L1-Inset 实心卡 + `ScrollEdgeTokens.SheetTop` + `IgnoringVisibility` insets；禁居中 `AlertDialog`/`Dialog` 与 `preferOpaqueIosSheet = true` |
| **布尔开关** | `LiquidGlassToggle` | 同源液态玻璃开关，支持拖移与轻点，无多余文字标签 |
| **连续数值调节** | `LiquidGlassSlider` | 尾值必带 `tnum`；有实时视觉反馈（如玻璃模糊度）时支持透视实时预览 |
| **不可逆危险操作（清缓存 / 删书源 / 登出）** | 语义红文字/按钮 + 二次确认 | 必须经就地确认或 `LiquidGlassSheet` 确认，严禁静默执行 |

### 6.4 书源管理、网页登录与导入页
- **已安装书源行（漫画 / 轻小说 1:1 统一）**：单行 `60.dp`，左书源名 + 能力副标题 + 内联登录态（`6.dp` 绿点 `已登录` / `· 未登录`），右 `30.dp` `[···]` 球 + `LiquidGlassToggle`，点击弹 `LiquidGlassPopover`（走预模糊背景）承接登录/设置/移除。
- **内嵌 WebView 网页登录抽屉**：`LiquidGlassSheet` 启用 `fillHeightSymmetric = true, enableDragToDismiss = false`，上下对称 `14.dp`，`WebView` 占 `weight(1f)`，注入 `dvh/dialog` 视口兜底，严禁 `preferOpaqueIosSheet = true`。
- **书籍与文件夹导入（`ImportBooksScreen` `z = 28f` / `FolderImportSelectionModal` `z = 45f`）**：外墙统一 `16.dp`；顶栏 `44.dp` 使用 `LiquidGlassOrb` / `LiquidGlassCapsule` + `SharedPreBlurredVitroBackdrop` + `ModulateAlpha`（严禁 `isInteractive = true` 旧 `MotionStretch` 与 `40.dp` 标题胶囊）；复用 L1 分组卡、`48.dp` 主题主行动胶囊与 `AppleEmptyStateView`。

---

## 7. 阅读器（小说 / 漫画 / PDF / 固定版式）与听书播放器

- **阅读器 HUD（`ReaderChromeTopAndFooter` / `ReaderDockBar`）**：顶栏（`44.dp`）与底栏（`54.dp` 胶囊 + `44.dp` 球）100% 走 `LiquidGlassOrb` / `LiquidGlassCapsule` / `LiquidGlassContactGroup`（含视口裁切防边缘偏移）；搜索态仅搜索图标变主题色不加按钮底色；顶部浮层跳章收起至纯阅读态时冻结顶栏坐标，待浮层落位后再滑出屏幕防上飘。
- **阅读目录与排版设置**：多卷目录收容在一张连续 **0 描边 L1-Inset 卡片**内（纯实心高度展开，禁透明淡入淡出、禁全宽直角色带拦腰切白卡）；拖动排版滑块透视预览时 `sheetGhostAlphaProvider` 仅淡出玻璃壳/投影/压暗幕布与底栏，保留正在拖动的滑块可见；二级排版页底禁叠 `ScrollEdgeTokens.SheetBottom`。
- **阅读器大卡片形变 & 划词标注**：阅读器大卡片（插图 / 搜索 / 书籍信息 / 目录 / 版式）统一走 `largeSheetMode` 单实体同频舒展「1:1 圆球 → `20dp smin` 水滴颈部 → 胶囊」形变（开 `0.364s` / 关 `0.448s`、`44dp/9dp` 原生透镜、`CLAMP` 等比散焦、底漆二次平滑透出玻璃折射）；注释气泡 & 划词标注走 `rememberLiquidGlassPopupDriver(Grow)` 单层真折射 + 2D `tanh` 微拖关闭，**点击空白收起划词菜单时正文高亮必须随菜单退出进度同步淡出**；注释气泡 **0 页面压暗**；划词顶行仅留 `‹` + 3 颗纯图标无字胶囊 + 删除球，底行 5 色珠使用 2 字语义标签（`金句 / 共鸣 / 伏笔 / 喜爱 / 存疑`）。
- **漫画 / PDF / 固定版式阅读器**：保持全屏洁净视口（不挂多余悬浮退出按钮，漫画页脚不显示冗余百分比）；高清解码优先于模糊缩略图；`MangaLoupeOverlay` 放大镜与 `ReaderImagesGalleryPanel` 插图画廊保持与主 HUD 一致的圆角、手势阻尼与退出连续过渡。
- **听书播放器（`AudiobookPlayerSheet`, `z = 92f`）& 全局悬浮迷你条（`z = 72f`）**：
  - 迷你条悬浮于底栏与阅读器之上（`z = 72f`），复用实时液态玻璃采样与封面锚点追踪；
  - 全屏听书页采用 Apple Music 式实心升起圆角曲线（封面圆角 `8.dp → 14.dp`、面板顶角收敛至 `28.dp`），主控播放按钮 `48.dp`、控制托盘（语速/定时/章节）遵循统一 `0.74/380` 弹簧、ExpandableCurtainMotion 与 Inset Grouped 0 描边卡片原则。
