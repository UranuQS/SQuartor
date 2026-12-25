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

- **书架与少书 Mini-Dock**：外墙 `16.dp`；界面保持极简，去除书架列表/头部多余装饰图标；第二行通宽发丝线 + `2.2.dp` 弹簧主题下划线，下方滚动网格紧贴发丝线 `clipRect(top = hairlineYPx)` 裁切；三列网格封面洁净无常驻 `···`；瀑布流头图完全滚出视口后，底部右侧 `+` 动作球平滑过渡为主题色 `↑` 返顶按钮（点击平滑回顶）；少书书架与瀑布流间支持根壳 `UnifiedFloatingBottomMiniDock` 双向零闪跨屏飞行与墨水小宠（`ShelfMiniDockInkPet`）连续落位变形。
- **批量多选态（书架 & 标注统一规范）**：
  - 顶栏左显示 `已选 N 本 / N 条`（`tnum`）胶囊、右保持 `···` 圆球；中置小 Dock 与墨水小宠保留不消失；
  - 底部主 Dock 连续缩形为与 Mini-Dock **等高 `44.dp` 的纯图标胶囊** + 右侧独立 `44.dp` `[ × ]` 关闭球（去文字、留 `20.dp` 图标，单选/多选上下文图标如编辑笔平滑显隐，删除经二次确认并带统一 `ListReorder` 消失过渡）。
- **书籍系列弹窗（`ShelfSeriesModal`, `z = 24f`）**：方向 A 纯书盒（浅 `#FFFFFF` / 深 `#1C1C1E`、0 顶栏、四边 `16.dp` 留白）+ 底层纯压暗无模糊遮罩；卡外底部左置纯白大标题与 `N 本` 副标题，右置 `LiquidGlassContactGroup` 暗舞台融合双圆球且**右侧球全态常驻 `×`**（常规关闭 / 多选退出 / 调序取消并恢复原序），**左侧球**常态为 `···`（弹窗内全部菜单走系列复合画布 `SharedPreBlurredVitroBackdrop` 实时模糊）、多选态为全选切键、进入拖动调序时由 `···` 弹出菜单无缝液态缩回为 `✓`（未改动 `0.34f` 禁用，拖动产生变更后点亮主题色 `.glassProminent` 保存）；每本分卷在网格进度行右端 / 列表眉标行右端挂载无背景 `···`（`编辑信息 / 从头阅读 / 移出系列` 3 项），长按直进批量选择；支持直线线性缩放开合（关闭阈值 `<= 0.001f`）与下拉关闭。

---

## 5. Tab 2：统计海报墙 & 标注墙

- **统计海报墙（`StatsScreen`）**：外墙 `16.dp`、`topInset` 补齐 `displayCutout`；**浅色模式极性统一红线（方案 B）**：浅色模式下顶栏左右胶囊、底部小 Dock、主导航 Dock 及导出弹窗**严禁强制黑化**，统一保持浅色液态玻璃 + 深色字图标，海报墙上下**不铺白雾或黑雾遮盖封面**（零边缘雾化），由 `Ios26AdaptiveGlassPhysics.computeLightPhotoWallFrostedVeilColor` 按实时分区封面亮度自适应调节乳霜浅色玻璃浓度并抬升柔和外影（`shadowScale = 1.5f`）保障全覆盖场景可读性，状态栏图标按顶区亮度迟滞（`0.40 / 0.48`）自适应切换；深色模式维持深色熏黑液态玻璃与顶栏保护渐隐。左胶囊纯展示 `• 统计 | 本期 · 时长`（`tnum`，无下拉箭头，保留 2D 果冻拖拽；系列钻取呈 `‹ 系列名 | N卷`）；右胶囊精简 `单本 / 系列` + 导出菜单（严禁在玻璃胶囊外手画 `.border()` 硬描边）；动态条带 `ratio^0.82`、纯画布 `2.dp` 实心暗缝、双线性滤波抗摩尔纹、焦点放大 `wallTargetZ = min(scaleX, scaleY)`；系列钻取保留 `SeriesCardFlip`；外围陪衬画格「漫画黑白（`mangaBw`）」经 `StatsMangaHalftoneCache` 在后台线程池（2 并发上限 + 28 MB LRU + Mipmap）保留封面原生清晰分辨率（最高 600px、0 模糊降采），直接叠加细腻 **45° 日式单行本调幅（AM）网点（短边约 `104` 格）+ 轻度 3×3 DoG 墨线锐化**（`#11141B` 墨黑 → `#DADDE2` 克制单行本纸底），144Hz 缩放平移 0 相位游动/0 频闪且聚焦时丝滑交叉溶出至全彩原封。
- **标注墙（`StatsAnnotationsWall`）**：
  - 外墙 `16.dp`；顶栏状态栏渐隐与全站统一（`36.dp`）；搜索栏与 Zoom 弹窗均须接入 `SharedPreBlurredVitroBackdrop` 走单趟 AGSL；底部采用 `44.dp` 时间段小 Dock（`周 / 月 / 年 / 全部`），切至 `全部` 时保持干净简洁，切时段卡片不得上顶跳位；
  - 深色模式下**严禁**把彩色铺成方块大底色，仅以强调色呈现语义标记；全部卡片（Scrapbook 与 Today）非多选态关闭点击按缩且使用 `unclippedBoundsInRoot()`，点击触发 App Store Today 风格一镜到底 Zoom 展开（`z = 68f`，关闭与双连返回统一 `0.72 / 235` iOS 26 顺向 GPU 惯性过冲回弹 + 阈值 `0.0005f`，`BookZoomModal` 与 `ItemZoomModal` 均支持交互退出途中 0ms 重入不瞬移，并严格保留 `36.dp` 系统返回边缘区）；
  - 漫画收藏页按精确 `pageIndex` 高清渲染真实收藏页（严禁模糊缩略图/封面回退/黑底角标）；长按进入与书架统一的 `44.dp` 纯图标多选小 Dock（全选、单选态编辑、确认删除 + `[ × ]` 球）。

---

## 6. Tab 3：设置页（方案 B）、书源管理与导入

> **设置页唯一准绳（已落地）**：设置主页与全部二级/三级子页 100% 统一为 **纯净画布 + 瓷感轻浮分组卡样式**（浅色纯白 `#FFFFFF` 画布与在读/书架/统计无缝一致 + `#FFFFFF` `26.dp` 连续圆角 0 描边 + 柔和漫射 `PrebakedOuterShadow` 分组卡；深色 `#000000` OLED 画布 + `#17181E` 冷调曜石 `26.dp` 0 描边 0 外影分组卡，与标注墙深色卡片 1:1 统一；组内 `0.5.dp` 发丝线对齐正文起点 `52.dp` / `16.dp`；裸 `21.dp` 单色线性 `SquartorIcons`；满幅单元格按压高亮），配合 `SubPageScaffold` 录制层内铺实底 `canvasBg` 保真折射、`LiquidGlassSheet` 确认与长单选、接入 `PredictiveBackSubpageHost`（含同步 `SideEffect` 防误退兜底）、系统默认字体与自定义本地 UI 字体统一切换，后续新增设置项必须 100% 遵循本节。

### 6.1 页面结构、画布与导航转场（方案 B）
- **画布、强调色与外墙**：全部设置主页与二级/深层子页统一使用 **纯净画布**（浅 `#FFFFFF` / 深 `#000000`，主壳 Tab 3 顶/底滚动边缘消融同步取 `iosSettingsCanvasBackground` 自动衔接）+ **`16.dp` 统一左右外墙**（与主壳 `16.dp` 顶/底栏垂直严丝合缝）；全页及主壳 Tab 3（Dock / 顶栏圆点）严格跟随用户全局主题色（`palette.primary` / `palette.primarySoft`），严禁局部粉色覆写或静态平色预模糊短路。
- **主页滚动与边缘消融**：设置主页取消固定高度锁屏，统一启用垂直滚动与 `shelfTanhVerticalOverscroll`；落稳于 Tab 3 时保持实时双带 `rootBackdrop` 折射，顶部挂载 `StatusBarEdgeVeil(36.dp)`，底部对齐主画布底色做滚动边缘消融（浅色轻遮罩、深色纯黑渐隐无灰带）。
- **导航转场（方案 B · 标准 iOS 横向 Push）**：
  - **设置主页 → 全部二级设置子页（外观 / 阅读与排版默认 / 字体与图标 / 存储 / WebDAV 同步 / 听书 / 书源与账号 / 渲染实验室 / 关于），以及二级 → 三级子页，全部统一走 `PredictiveBackSubpageHost` 标准 iOS 横向 Push**（底层 `-33%` 视差、左右 `36.dp` 系统边缘保留区、`ω = 38` 平滑、进场 `0.88/380`、退场 `1.0/420`、取消回弹 `0.86/460` 保留松手速度、进场 `progress < 0.985f` 期间严格禁用侧滑）；
  - 已彻底退役旧版 `SettingsFastPropertyMorphOverlay` 与 `SettingsNestedChildMorphController` 卡片离屏录制形变（由 `GlassArchitectureGuardrailTest` 自动守门禁回流），根除离屏黑帧、进场侧滑跳大与跨卡打断硬切风险；
  - 离开设置 Tab（切其他 Tab 或进阅读器）时同步状态与宿主 `settingsSubPageOpenState`，杜绝子页残留卡在主顶栏/底栏之下。

### 6.2 设置二级页统一脚手架与预模糊链（`SubPageScaffold`）
- **预模糊与单趟 AGSL 强制同源**：二级页（含 `SettingsAboutSubPage` 及其三级页）统一经 `SubPageScaffold` 提供真实可用的 `SharedPreBlurredVitroBackdrop`（随实时滚动烘焙，且**必须在 `Modifier.subpageGlassSceneBackdrop(...)` 之后紧接 `.background(canvasBg)` 录制不透明画布实底**，杜绝透明像素折射出灰暗发黑的 `<` 返回圆球），**绝对禁止写 `LocalPreBlurredVitroBackdrops provides emptyList()` 清空预模糊**，也禁止关掉 AGSL 高光改贴旧 Canvas `.vitroFingerSpotlight`；子页内弹出的 `LiquidGlassSheet` 走 `overlays` 插槽与 `LocalRootModalHost` 全帧烘焙触发，确保抽屉采样实时全屏预模糊且录制子树内保持 `LocalVitroBackdrop = null` 防 RenderNode 循环引用。
- **顶栏 Chrome（与全站 1:1 统一）**：
  - 顶距 `topInset + 10.dp`（含 `displayCutout`）、高度 `44.dp`、左右 `16.dp`；
  - 左上使用唯一原语 **`LiquidGlassOrb`**（`44.dp` `[ ‹ ]` 球、`16.dp` 拖拽、Glasmio 自适应膨胀 `~1.24×`、`tintOverride = Color.Unspecified` 随 `glassBlurLevel` 响应）；
  - 页面展开态显示左对齐 `PageHero (30.sp Bold)` 大标题，滚动超过 `42.dp` 后平滑淡出并由顶部居中 `44.dp` **`LiquidGlassCapsule`** 标题胶囊承接；该标题胶囊**必须**包裹 `CompositingStrategy.ModulateAlpha + wrapContentSize(unbounded = true)` 防投影灰方框，溢出时启用 `AGSL_HORIZONTAL_SCROLL_EDGE_VEIL` 水平软渐隐跑马灯；
  - 顶部必须挂载 `StatusBarEdgeVeil`（`36.dp`），确保内容滚过浮动返回球与标题胶囊下方时平滑渐隐不硬截断。
- **主题/深浅/字体/图标热同步**：切换深浅模式、主题强调色、玻璃模糊度、自定义 UI 字体时，纯 L0-Grouped 画布与实时双带 `rootBackdrop` / `SubPageScaffold` 预模糊必须即时重烘，页面零残留旧主题底色。

### 6.3 设置页排版与控件选型矩阵
- **主页与子页 1:1 原生 iOS 26 分组排版**：
  - **主页结构**：全页收敛为 **3 组 5 行纯净 `SettingsTonalSection` 分组卡**，一屏完整呈现、零花哨仪表组件：`常规`（外观与材质 / 扩展与书源；`听书与语音` 经 `SQUARTOR_AUDIOBOOK_FEATURE_ENABLED = false` 暂封存）、`数据与云端`（存储空间 / WebDAV 同步）、`应用`（关于 SQuartor，仅此行在 `›` 前尾显 `vX.Y.Z`）；严禁副标题、彩色状态胶囊、进度条或微标堆叠；
  - **分组卡容器**：主页与全部二级/三级子页统一使用 `SettingsTonalGroupCard`（圆角 `26.dp` = `SquartorRadius.SettingsGroup`，浅 `#FFFFFF` 铺 `#FFFFFF` 画布并配 `PrebakedOuterShadow` 漫反射柔影 / 深 `#17181E` 铺 `#000000` 画布 0 外影、与标注墙深色卡片 1:1 同色，**绝对 0 外描边**，卡内水平内距 `16.dp`，板块垂直间距 `18.dp`，严禁大框套小框）；二级页仅在有真实功能主角时置顶展示（如外观实时预览窗、存储页方案 A `AppleStorageBreakdownCard` 且不堆叠零字节书籍长清单），无天然主角严禁硬造装饰头卡；
  - **唯一组头样式**：`Caption (12.sp Medium)` + `settingsSecondaryTextColor` 柔和灰，置于卡外上方（`start = 16.dp, bottom = 8.dp`），统一使用 `SettingsTonalSection`；
  - **行高、字阶与发丝线**：单行 `56.dp`（含副标题 `64.dp`，书源行 `60.dp`）；主标签 `Body (15.sp Medium)`，副标题 `Caption (12.sp)` 与尾值 `Subhead (13.5.sp, tnum)` 统一采用 `settingsSecondaryTextColor`；行间分隔统一 `0.5.dp` 发丝线（浅 `Black 6.5%` / 深 `White 8%`，无图标行缩进 `16.dp`，含 `24.dp` 图标槽时精确对齐文字起点 `startIndent = 52.dp, endIndent = 16.dp`）；
  - **图标与按压**：全部使用 `SquartorIcons`（Framework7 MIT）；主页、书源子页与关于子页 1:1 统一采用 `21.dp` 裸无框单色线性图标（`24.dp` 光学槽 + `settingsMonochromeIconTint`），彻底禁绝多色渐变方标与多余灰底框；分组卡内可点击行统一走原生 iOS 满幅按压高亮（`settingsSolidRowPressFeedback(..., scaleOnPress = false, tintOnPress = true)`，由父卡 `26.dp` 圆角裁切 + `TextHandleMove` 触感），独立胶囊/圆球按钮保留微缩按压。
- **设置控件唯一选型表**：

| 交互类型 | 唯一标准控件 | 约束要点 |
| :--- | :--- | :--- |
| **短单选（`<= 7` 项）** | `SettingsPickerRow` → `LiquidGlassPopover` | 严格遵循非玻璃锚点模板（传 `anchorContent`、`anchorCornerDp = 16.dp`、`Color.Unspecified`、`onOrbVisibilityChanged`、`unclippedBoundsInRoot()`），尾值开 `tnum` |
| **长单选（`> 7` 项）/ 表单 / 账号配置 / 字体导入 / 危险确认** | `LiquidGlassSheet`（确认统一走 `SettingsConfirmActionSheet`） | 外层 `ReaderSheet` 玻璃 + 内层 0 描边 L1-Inset 实心卡 + `ScrollEdgeTokens.SheetTop` + `IgnoringVisibility` insets；禁居中 `AlertDialog`/`Dialog`/`InWindowVitroModal` 与 `preferOpaqueIosSheet = true` |
| **布尔开关** | `LiquidGlassToggle` | iOS 26/27 `63×28.dp` 统一 OKLCH 主题强调色（`resolveAppleSolidAccentFill`）+ `37×24.dp` 零描边纯白胶囊，支持拖移实时渐色与零色散水滴 |
| **连续数值调节** | `LiquidGlassSlider` | 统一 OKLCH 主题强调色（`resolveAppleSolidAccentFill`），标题与数值左对齐同行并排（`标题 · 数值` + `tnum`），支持端点双曲拉伸与点水滴零瞬移 |
| **步进微调** | `LiquidGlassStepper` | 原生 iOS `[ - | + ]` 融合胶囊（设置 `92×32.dp` / 阅读器紧凑 `84×28.dp`），中缝 `1.dp` 圆头竖线 + 长按加速连发 |
| **不可逆危险操作（清理缓存 / 仅上传或下载覆盖 / 删书源 / 登出）** | `SquartorSurfaces.danger` 语义红 + `SettingsConfirmActionSheet` | 必须经 `LiquidGlassSheet` 二次确认（如 `清理缓存` → `确认清理`），严禁静默执行 |

### 6.4 书源管理、网页登录与导入页
- **已安装书源管理与书源详情页（`SettingsComicSourcesSubPage` / `SettingsComicSourcesChildPages` / `SettingsSourceDetailChildPage`）**：轻小说与漫画分栏切换，单行 `60.dp`，去除冗余副信息，点击进入独立 `SettingsSourceDetailChildPage` 承接网页登录、清除登录态、配置与移除。
- **默认沉浸式网页登录（`SafariImmersiveWebLoginOverlay`）**：所有书源默认以支持系统自动填充的网页方式打开，网页占据最大显示视口，底部使用双悬浮液态玻璃球控制关闭与完成同步；清除登录态收口至书源详情页，同步彻底清理 WebView `CookieManager` + `WebStorage` + 内部 CookieStore。
- **书籍与文件夹导入（`ImportBooksScreen` `z = 28f` / `FolderImportSelectionModal` `z = 45f`）**：外墙统一 `16.dp`；顶栏 `44.dp` 使用 `LiquidGlassOrb` / `LiquidGlassCapsule` + `SharedPreBlurredVitroBackdrop` + `ModulateAlpha`（严禁 `isInteractive = true` 旧 `MotionStretch` 与 `40.dp` 标题胶囊）；复用 L1 分组卡、`48.dp` 主题主行动胶囊与 `AppleEmptyStateView`。

---

## 7. 阅读器（小说 / 漫画 / PDF / 固定版式）与听书播放器

- **阅读器 HUD（`ReaderChromeTopAndFooter` / `ReaderDockBar`）**：顶栏（`44.dp`）与底栏（`54.dp` 胶囊 + `44.dp` 球）100% 走 `LiquidGlassOrb` / `LiquidGlassCapsule` / `LiquidGlassContactGroup`（含视口裁切防边缘偏移）；搜索态仅搜索图标变主题色不加按钮底色；顶部浮层跳章收起至纯阅读态时冻结顶栏坐标，待浮层落位后再滑出屏幕防上飘。
- **阅读目录与排版设置**：多卷目录收容在一张连续 **0 描边 L1-Inset 卡片**内（纯实心高度展开，禁透明淡入淡出、禁全宽直角色带拦腰切白卡）；「阅读版式」字号、「版式精调」5 条排版滑块与「文本与交互」阅读环境滑块统一收入无裁切 `drawBehind` `18.dp` L1 实心分组卡（顶行左 `标题 · 数值` + 右紧凑 `LiquidGlassStepper`，下方全宽主题色滑块），拖动排版滑块透视预览时实心底卡、分隔线、`stepper` 与 `sheetGhostAlphaProvider` 同步淡出，仅保留正在拖动的滑块与水滴浮于实时正文之上；二级排版页底禁叠 `ScrollEdgeTokens.SheetBottom`。
- **阅读器大卡片形变 & 划词标注**：阅读器大卡片（插图 / 搜索 / 书籍信息 / 目录 / 版式）统一走 `largeSheetMode` 单实体同频舒展「1:1 圆球 → `20dp smin` 水滴颈部 → 胶囊」形变（开 `0.364s` / 关 `0.448s`、`44dp/9dp` 原生透镜、`CLAMP` 等比散焦、底漆二次平滑透出玻璃折射）；注释气泡 & 划词标注走 `rememberLiquidGlassPopupDriver(Grow)` 单层真折射 + 2D `tanh` 微拖关闭，**点击空白收起划词菜单时正文高亮必须随菜单退出进度同步淡出**；注释气泡 **0 页面压暗**；划词顶行仅留 `‹` + 3 颗纯图标无字胶囊 + 删除球，底行 5 色珠使用 2 字语义标签（`金句 / 共鸣 / 伏笔 / 喜爱 / 存疑`）。
- **漫画 / PDF / 固定版式阅读器**：保持全屏洁净视口（不挂多余悬浮退出按钮，漫画页脚不显示冗余百分比）；**漫画滚动阅读底部页脚**彻底禁用全宽底部遮罩与一切边界线，挂载于 `glassSceneBackdrop` 之外作为左右两枚**0 边界线实时液态玻璃微胶囊**（`ios27GlassSurface(showContrastBorder = false, showRim = false)` + 轻烟熏/白瓷易读层，静置 0 重烘焙、滚动 60Hz 轻带区折射）；**在线漫画滚动换章**禁用 Android 默认拉伸回弹（`LocalOverscrollFactory provides null`）、不留末页静态空白占位、改用悬浮于 backdrop 外的 **0 边界线液态玻璃上拉/下拉进度胶囊**（带主题液态充能与无黑闪换章滑入）；**切换翻页方式**（覆盖/平移 ↔ 仿真 ↔ 滚动）执行平滑 `AnimatedContent` 淡入淡出过渡并实时刷新设置面板后方玻璃折射；**目录浮层顶栏**统一 `36.dp` 等高与 L1-Inset 实底分段轨道（`glass.solidCard`），单组在线漫画目录网格全幅铺至顶栏背后柔化溶解；高清解码优先于模糊缩略图；`MangaLoupeOverlay` 放大镜与 `ReaderImagesGalleryPanel` 插图画廊保持与主 HUD 一致的圆角、手势阻尼与退出连续过渡。
- **听书播放器（`AudiobookPlayerSheet`, `z = 92f`）& 全局悬浮迷你条（`z = 72f`）〔当前已封存 · `SQUARTOR_AUDIOBOOK_FEATURE_ENABLED = false`〕**：
  - 所有用户可见入口（设置「听书与语音」、阅读器章节条耳机钮、划词「从此处朗读」、阅读器无 HUD 迷你条及全局悬浮条/全屏播放器）已统一由 `TtsEngineRegistry.kt` 单总开关封存隐藏，底层引擎与 WebDAV 同步模型完整保留，待后续独立重做播放器视觉后解封。
