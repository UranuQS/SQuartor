# SQuartor UI 与交互设计规范（UI Design Spec）

> **使用方式**：新建或修改任意页面/控件前，先扫一遍 **§0 一屏速查总表**；需要像素级对照 iOS 26 实机样式时，优先查纯文本索引 [docs/design-references/ios26/INDEX.md](design-references/ios26/INDEX.md)，再按需打开对应 1–2 张 `.webp`。
>
> **规范沉淀铁律**：凡用户在对话中明确拍板「统一成某处样式 / 新增视觉红线」，改完代码必须同步更新本文对应章节（勿在段落末尾无限堆长句，优先维护表格与分点清单）。

---

## 0. 一屏速查总表（Design Tokens & 原语选型）

### 0.1 表面层级与色值表（与当前源码 1:1 同步）

| 层级 / 场景 | 浅色模式 | 深色模式 | 描边规则 | 典型页面与组件 |
| :--- | :--- | :--- | :--- | :--- |
| **L0 开放画布** (`palette.unifiedCanvasBackground`) | `#FFFFFF`（Apple 纯白画廊） | `#000000`（Apple OLED 纯黑） | 无 | 书架、在读下区、标注墙、在线发现/详情、追更、最近阅读 |
| **L0 分组画布** (`iosSettingsCanvasBackground`) | `#F2F2F7`（`systemGroupedBackground`） | `#000000` | 无 | 设置主页与全部二级设置子页 |
| **L1 画布分组卡** (`SettingsTonalGroupCard`) | `#FFFFFF` | `White 6%` | `0.5.dp` 极细发丝描边（浅 `#10131C 5.5%` / 深 `White 6.5%`） | 设置分组、纯色画布静态配置块（**严禁大框套小框、严禁 MD3 混色**） |
| **L1 玻璃内分组卡**（iOS 26 Inset Grouped） | `#FFFFFF`（`alpha = 1f` 实心） | `#25252A`（圆球 `#2C2C32`） | **绝对 0 描边**；同组多行仅用 `0.5.dp` 内缩发丝线（浅 `Black 6.5%` / 深 `White 8%`） | 阅读目录、搜索结果、排版面板、书籍信息、底部编辑抽屉内部行与输入槽 |
| **L2 实时液态玻璃** (`ui/glass/` 5 原语) | 通透折射 + Apple 柔光投影（`Blur 15dp, Y 2dp, Black 4.4%`） | 微提亮深炭熏色（`#1E1E28` / `#1F1E2A`），浮动条 0 外投影 | 仅由单趟 AGSL 光学菲涅尔高光呈现，严禁多层亮白线框 | 全站顶栏、底部 Dock、Mini-Dock、阅读器 HUD、弹出菜单、形变面板、底部抽屉 |

### 0.2 核心尺度与排版表

| 维度 | 统一标准 | 说明 |
| :--- | :--- | :--- |
| **左右外墙与同轴** | `20.dp`（阅读器顶栏 `16.dp`） | 评论头像圆心（`start = 24.dp, size = 36.dp`）与 `44.dp` 返回/回顶球严格同轴 |
| **顶栏高度** | `44.dp`（全站顶栏 / 阅读器顶栏 / Mini-Dock） | 底栏主 Dock `62.dp`，阅读器底栏胶囊 `54.dp` |
| **圆角梯度** | 封面/小格 `10.dp` · 摘录卡 `18.dp` · Inset Grouped 卡 `18–20.dp` · 设置组卡 `22.dp` · 形变浮层 `26.dp` · 底部抽屉 `30.dp` · 胶囊/圆球 `CircleShape` | 内层圆角与外层容器保持同心比例 |
| **行高与触控热区** | 设置/表单行 `56.dp` · 书源行 `60.dp` · 底部主操作胶囊 `48.dp` · 最小可点击高度 `44.dp` | 行内水平边距 `16.dp`，严禁 `weight()` 纵向硬拉成空心大砖 |
| **数字与强调色** | 所有动态数字/百分比/时长/页码/容量/时间强制 `fontFeatureSettings = "tnum"` | 一屏仅取 **1 个低饱和强调色**，严格限用于「主按钮 / 选中态 / 数据进度」 |

### 0.3 液态玻璃 5 个唯一对外原语选型表（Phase B3 架构铁律）

> **黑盒隔离红线**（由 `GlassArchitectureGuardrailTest` 自动守门）：`ui/screens/` 与 `ui/reader/` **严禁**直接 import `io.github.itshedimisawi.vitro.*`、`com.kyant.backdrop.*`、玻璃 UI `RuntimeShader`，也严禁手写 `dockRubberBand` 或 `if (useAgslLiquid) ... else if (useLiveVitro)` 分叉。背景采集与极性统一经 `ui/glass/GlassBackdropFacade.kt`（`GlassSceneBackdrop`、`rememberGlassSceneBackdrop`、`Modifier.glassSceneBackdrop`、`LocalGlassSurfaceDark` 等）调用。

| 场景 | 唯一标准原语 | 位置与内置能力 |
| :--- | :--- | :--- |
| **单按钮悬浮圆球**（关闭/书签/目录/Aa 等） | `LiquidGlassOrb` | `ui/glass/LiquidGlassPrimitives.kt`：原子绑定单趟 AGSL 折射（0%–100%）+ 按压膨胀 + 2D 双曲阻尼拖拽回弹（`damping=0.62, stiffness=460`）+ 流光 + `liveBoundsInRoot()` |
| **单点击或多按钮悬浮胶囊** | `LiquidGlassCapsule`（含 `FusedGlassCapsule`） | `ui/glass/LiquidGlassPrimitives.kt`：单点击模式或 `PointerEventPass.Initial` 多子项容器模式（轻点穿透子按钮、拖过 `0.7×touchSlop` 接管整条 2D 阻尼拖拽并拦截误触） |
| **液态玻璃卡片 / 面板容器** | `LiquidGlassCard` | `ui/glass/LiquidGlassPrimitives.kt`：统一静态折射或可拖拽卡片（仅在背后有可折射内容时使用） |
| **弹出菜单 / 形变浮层 / 底部抽屉** | `LiquidGlassPopover` / `LiquidGlassSheet`（及 `VitroGlassMorphingPanel`） | `ui/glass/LiquidGlassPrimitives.kt`：统一 `Glasmio Grow` 原位融合展开与根级托举；**严禁手写自定义线性缩放弹窗或 MD 居中方框 `Dialog`** |
| **分段彩虹水滴小 Dock / 开关 / 滑块** | `LiquidGlassSegmentedDock` / `LiquidGlassToggle` / `LiquidGlassSlider` | `ui/glass/LiquidGlassSegmentedDock.kt` & `LiquidGlassPrimitives.kt`：底层 7 波段棱镜水滴折射完全封在 `ui/glass/` 内部 |

---

## 1. 视觉总纲与 Anti-AI-Slop 黑名单

1. **材质跟背景走**：背后有可折射内容（封面拼贴、模糊天幕、滚动流）的浮层与卡片用 L2 实时液态玻璃；纯色静态画布上的配置块与空状态用 L1 实体表面，严禁强套无折射对象的假玻璃。
2. **一屏一主角 + 有形开放、无形装盒**：
   - 单屏仅保留 **1 个视觉主角 + 1 个核心交互区**，其余空间自然留白呼吸；
   - **有形内容开放铺陈**：书封网格/列表、漫画章节格、标注摘录卡直接铺在 L0 开放画布上，不外包大框、不在封面常驻叠字或黑底角标；
   - **无形内容装盒收拢**：设置页纯文字/开关/选项行统一收进 `SettingsTonalSection` / `SettingsTonalGroupCard`（组名 `13.sp` 次级色置于容器外上方）；二级页仅在存在真实功能主角（外观预览 / 存储用量 / WebDAV 状态）时放顶部区，无天然主角不硬造装饰头卡。
3. **单强调色与文字对比度**：
   - 次级信息保持清晰层次（约 `55%~65%` 对比度），非语义图标底统一用纯中性底（深色 `White 8%` / 浅色 `Black 5%` + 单色图标）；数据状态点（如 WebDAV 绿点、划线 `3.dp` 左侧色条）不属于装饰。
4. **视觉黑名单（硬红线）**：
   - 严禁廉价蓝紫/青紫霓虹渐变、无意义发光圆球、装饰性同心圆环与背景网格、黑金 VIP 配色、黑底黄字按钮、孤立彩色图标底或用低精度 `Canvas` 硬画假拟物（立体/插画主体优先用高质感透明静态资源 + 硬件层物理动效）；
   - 严禁**卡片套卡片（大框套小框）**与 MD3 surface tint 灰蒙混色；
   - 严禁**假专业小字**（装饰性无用英文标签如 `SYSTEM CONFIG`、编造编号、冗余括号注解、冗长教学文案）；
   - 严禁在整行可点击列表的**每一行右侧重复堆叠相同按钮**（如逐行放 `继续`/`阅读`/`登录`），常态行尾保持留白或克制 `›`，仅展示差异化动态徽标（如 `+N 话`）或多选框。

---

## 2. 抽屉、弹窗与液态玻璃表单规范

### 2.1 底部液态玻璃抽屉（`LiquidGlassSheet` / `InWindowVitroBottomSheet`）
以「合并为系列 / 编辑书籍信息」抽屉为视觉基准（见素材库 `squartor-01/02`）：
- **容器**：圆角 `30.dp`、底部留白 `12.dp`、顶部居中 `36.dp × 5.dp` 抓手条（`showGrabber = true`），支持下拉关闭；禁止新增旧式居中方框弹窗。
- **Apple iOS 26 三段式顶栏（`36.dp`）**：使用 `Row(spacedBy(10.dp))` 弹性排布——左 `34.dp` 中性圆球 `[×]`、中 `weight(1f)` 居中 `16.5~17.sp` Bold 单行标题、右 `34.dp` 主题实色胶囊主操作（2~3 字如 `保存`/`登录`/`合并`，无效态柔和置灰）。
- **涉书封面光晕区**：顶栏下居中展示封面缩略预览 + 主题色径向光晕 + 轻阴影细描边，点击直接换封即时预览。
- **实心高对比输入槽与主行动按钮**：
  - 抽屉内输入槽与行项采用 **0 描边实心表面**（浅 `#FFFFFF` / 深 `#1F2026 92%` 或 `#25252A`），聚焦浮现 `1.dp` 主题描边，非空右侧内置 `24.dp` 圆形 `[×]` 清空钮；
  - 底部主行动按钮（如「标注为已读完」）统一采用高 `48.dp` 主题实色胶囊 + 纯白图标文字（与右上「保存」一致）。
- **内嵌 WebView 网页登录抽屉**：网页页签下启用 `fillHeightSymmetric = true, enableDragToDismiss = false`，上下对称留白 `14.dp`，`WebView` 占 `weight(1f)`，并注入 `dvh/dialog` 视口兜底。
- **强制实时背景采样**：严禁写死 `backdrop = null` 或 `preferOpaqueIosSheet = true` 做裸灰底假弹窗；所在页必须在同级外层挂载 `.glassSceneBackdrop(...)` 传给外部弹窗层（同级隔离、杜绝自引用环）。

### 2.2 液态玻璃大列表与 Apple Books 级 Inset Grouped 规范
- **外层与压暗**：外层为通透实时折射玻璃（浅色微凉银透底 `#E3E5ED` → 全高收敛 `#F2F2F7`；深色 `#13141B`），大浮层展开叠加柔和压暗幕布（浅 `Black 14%` / 深 `Black 30%`；排版滑块预览期间淡出至 `0%`）。
- **内部 0 描边 Inset Grouped 卡片**：
  - 同组多行（目录、按章归组搜索结果、`版式精调 + 文本与交互`）合并成**整块 0 描边圆角实心卡片（`18~20.dp`）**，行间用 `0.5.dp` 内缩发丝线分隔，严禁把每行拆成带描边的零碎方框，严禁给 `[×]`/`[‹]`/`[-]`/`[+]`/开关行/翻页瓷砖套硬边框；
  - 分段轨道采用 Apple `quaternarySystemFill`（浅 `0x1F767680` / 深 `0x3D767680`，0 描边）配纯白轻影滑块；选中态用无描边柔和主题实底（浅色混入 `12%` / 深色 `24%`）或尾部主题色 `✓`。
- **阅读目录防穿帮铁律**：多卷折叠目录收容在一张连续 Inset Grouped 卡内；展开/收起采用纯实心高度展开（严禁对白卡叠透明 `fadeIn/fadeOut`，严禁幕布 `0px` 时抢先插尾段）；当前项保持纯白卡面 + 主题色 SemiBold 标题 + 微点/`✓`（严禁全宽直角色带拦腰切断白卡）；二级表单页底部严禁叠加 `ScrollEdgeTokens.SheetBottom` 模糊遮挡末行滑块。

### 2.3 弹出菜单与形变浮层统一展开/收起（`LiquidGlassPopover` / `Glasmio Grow` 零材质突变代码铁律）
- **原位融合**：液态玻璃胶囊/球触发的菜单统一 `LiquidGlassPopover` / `VitroGlassMorphingPanel` + `placement = CoverAnchor` + `opening = Grow` 原位液态生长与融回；严禁对玻璃锚点用脱离原位的 `AdjacentVertical` 或硬切显隐。
- **零材质 / 零边框突变 4 条硬编码契约（凡新建或改写玻璃弹窗必须逐条照搬）**：
  1. **`backdrop` 必须传根级预模糊 `LocalVitroBackdrop.current`**：严禁传未注册进 `LocalPreBlurredVitroBackdrops` 的局部 `tabBackdrop`（否则 `findPreBlurredBackdrop()` 返回 `null`，跌落回无 `sourceLobe` 的旧版 `VitroPopoverGlassPane`，退化成脱离原位的模糊圆球）；
  2. **`palette.isLight` 必须与静止胶囊的 `appPalette.isLight` 严格同极性**：静止胶囊在浅色模式下即使叠了暗色面纱并用白字，其底层 AGSL 仍走 `isDark = false`（浅色折射与柔光投影）；弹窗**严禁**传翻转后的 `isLight = false` 调色板，需白字时只能 `palette.copy(text = Color.White, muted = ...)` 仅改字色；
  3. **复合面纱强制走 `composeChromeVeilAnchorTint(appIsLight, blurLevel, restingVeil)`**：凡静止胶囊叠了 `washTint` 或 `computeAdaptiveVeilColor`，`anchorTintOverride` 必须调用 `ui/glass/LiquidGlassKit.kt` 的 `composeChromeVeilAnchorTint(...)`（且与静止胶囊读取同一份实时 `luminance`），严禁手写近似 alpha 或丢弃基底 RGB 预乘；
  4. **静止胶囊严禁叠第二层 `Stroke` 亮白线框**：外缘高光统一由 `SinglePassAgslLiquidGlass` 与 `SinglePassAgslPopoverGlassLayer` 同源菲涅尔着色器呈现，禁止在顶栏胶囊上额外 `drawRoundRect(style = Stroke(...))` 导致收起落位瞬间闪出硬边框。
- **原子交接 0 闪烁**：
  - 展开首帧用 `withFrameNanos { }` 延迟 1 帧隐原生胶囊并经 `PopoverAnchorPortal` 移交前景；
  - **非玻璃触发源**（如实体圆钮、无底框 `···`、设置页选项文字）统一复用 `SettingsPickerRow` 模板：传与静止态一致的 `anchorContent`、完整外框 `anchorBoundsInRoot`、`anchorCornerDp = 16.dp`、`tintOverride = Color.Unspecified`，由 `onOrbVisibilityChanged` 直接控整块静止按钮 `alpha`。
- **严禁落位“原地震一下”二次回弹**：已彻底废除收起后的 `snapTo(0.84f..0.95f)` / `initialVelocity = -1.35f` 抖动逻辑。
- **阅读器大卡片独立低惯性曲线**：`ReaderMorphingSheetHost` / `GlasmioLiquidMenuMorph` 的 `largeSheetMode` 低惯性收起阻尼必须长期保留，不与小菜单高弹曲线混用。

---

## 3. 全站顶栏、底栏与页面专属规范

### 3.1 全站顶栏与二级页顶栏
- **主 Tab 与 3D 翻转背面统一复用 `SharedTopChromeBar`**（左 `44.dp` 胶囊 + 右 `44.dp` 球/胶囊），翻转时原位丝滑形变，严禁背面自绘 MD 标题栏。
- **顶栏交互与展示态拖拽**：主壳顶栏统一挂载 `sharedTopRightCapsuleInteractive(maxPullDp = 24.dp, pressScaleTarget = 1.06f)` 置于 `.ios27GlassSurface` 之前；不可点击的纯展示胶囊保持 `enabled = true` + `clickEnabled = false`，保留 2D 果冻拖拽手感。
- **胶囊副标题按需出现**：有真实信息量时显示 `[ • 标题 | 副标题 ]`，冗余或空数据时直接隐去分隔线收敛为 `[ • 标题 ]`；设置页版本号全页**唯一**留存在顶栏左胶囊 `• 设置 | vX.Y.Z`，头图仅保留 `SQuartor` 字标，页脚仅放 `关于 SQuartor · 检查更新 ›`。
- **二级全屏页顶栏左上角**：需标明来源的钻取页用 `[ ‹ ]` 独立圆球 + `8.dp` + 纯展示标题胶囊；内容自明身份页（「最近阅读」「追更」）左上角**仅保留独立 `44.dp` 返回球 `[ ‹ ]`**。
- **在读页（Tab 0）右上融合胶囊**：有在线扩展时 3 图标 `[ 追更 | 同步 | 昼夜 ]`，无扩展时 2 图标 `[ 同步 | 昼夜 ]`；追更小红点改为 `5.5.dp` 主题微点，同步中平滑形变为 `17.dp` 进度圈。

### 3.2 书架、系列弹窗与底部多选栏
- **书架发丝线与零模糊裁切**：第二行去重双层胶囊，用屏幕通宽 `0.8.dp` 发丝线 + `2.2.dp` 弹簧主题下划线；下方滚动网格/列表在 `overscroll` 前直接 `clipRect(top = hairlineYPx)` 紧贴发丝线裁切，严禁叠顶部模糊渐隐。
- **三列网格洁净封面**：网格封面不常驻 `···` 按钮；列表行尾、系列展开页与阅读器「书籍信息」右上角（`38.dp` 铅笔球）汇聚到同一底部编辑抽屉。
- **底部 4 槽多选栏互斥**：`全选/取消全选`、`移至书架`、`上下文主操作`（仅选 1 本为 `编辑信息`，选 ≥2 本或系列时弹簧淡变切 `合并系列`）、`删除/确认删除`。
- **书籍系列弹窗**：顶栏常态仅留 `···`（收纳视图/排序/批量/重命名）+ `×` 两圆钮；弹窗内所有菜单走系列复合画布的 `SharedPreBlurredVitroBackdrop` 实时模糊；每本分卷在「已读完」行尾放无背景纯 `···`（仅含 `编辑信息 / 从头阅读 / 移出系列` 3 项），长按直接进批量选择（顶栏 `全选 + 完成`、底部悬浮圆角胶囊条）；支持 Q 弹弹簧开合与顶栏 2D 微拖/下拉关闭。

### 3.3 阅读器 HUD、小气泡与滑块预览
- **顶/底栏全部原语化**：顶栏（关闭球、搜索快跳胶囊、融合三键胶囊、书签球）与底栏（目录球、书名进度胶囊、Aa 球、章节/听书条）100% 走 `LiquidGlassOrb` / `LiquidGlassCapsule`，统一 2D 阻尼拖拽回弹、流光与实时 `liveBoundsInRoot()`。
- **搜索态与全屏浮层收起**：搜索态仅将融合胶囊内搜索图标变主题色，不加按钮底色；顶部浮层（搜索/插图/目录）点击跳转收起至纯阅读态时，顶栏须常驻并冻结退出期坐标，待浮层落位后再滑出屏幕，杜绝飘出上边界。
- **注释气泡 & 划词标注**：统一走 `rememberLiquidGlassPopupDriver(Grow)` + `SinglePassAgslPopoverGlassLayer`（单层真折射、2D `tanh` 微拖与拖离关闭）；注释气泡**页面不变暗**；划词样式条顶行仅留 `‹` + 3 颗纯图标无字胶囊 + 删除球（无灰轨、无重复「想法」按钮），底行 5 色珠精简 2 字标签（`金句 / 共鸣 / 伏笔 / 喜爱 / 存疑`）。
- **排版滑块透视预览**：拖动滑块预览时 `sheetGhostAlphaProvider` 仅淡出外层玻璃壳/阴影/压暗幕布与底栏，严禁把正在拖动的滑块和进度条一并藏没。

### 3.4 全屏内容列表页、数据概览浮岛与书源设置
- **全屏列表页（最近阅读 / 追更 / 空海报墙）**：直接铺在 L0 开放画布 + 顶部主题天幕渐变 + 深色底部氛围光；状态提示融入首段分组头右端（不套灰横幅框）；列表行直接开放铺陈（`58×78.dp` `8.dp` 圆角封面 + `0.968f` 弹簧按缩 + 对齐文本起点的 `0.6.dp` 缩进发丝线）；「最近阅读」仅展示封面与书名（不放进度条与百分比）；「追更」阅读返回等待浮层退去后执行 `520ms` 主题色平滑过渡。
- **统计页顶栏与中心聚焦海报墙（`StatsScreen` / `UncroppedPosterCanvasLayoutCore`）**：海报墙顶栏左胶囊为纯展示态 `• 统计 | 本期 · 时长`（无下拉箭头、不点击展开统计列表面板，保留 `enabled = true` 的 2D 果冻拖拽手感；系列钻取态保持 `‹ 系列名 | N卷` 返回，背面标注墙保持 `标注 | 全部 ⌄` 筛选浮层并对齐全站 `11.dp` 分隔线 + 次级字重）；顶栏右上胶囊展示精简 `单本 / 系列`（不带「按」字）与海报导出菜单（走根级单趟 AGSL `CoverAnchor + Grow`）；中心聚焦墙面采用按真实阅读时长占比的动态条带算法（`ratio^0.82`，相近时长副主角自动解锁单本大格而非硬砍 25%），静止格采用纯画布 `2.dp` 实心暗缝（无半透明内白双框、外圈网点开双线性滤波抗摩尔纹、焦点放大 `wallTargetZ = min(scaleX, scaleY)` 杜绝露黑沟与选中退出闪烁）。
- **标注页（`StatsAnnotationsWall`，统计页 3D 翻转背面）**：顶栏右胶囊 `[ 🔍 | ≡ | 📖 ]` 的排序/书籍筛选与长按菜单统一走根级 `LiquidGlassPopover(CoverAnchor + Grow)` + 原子 0 闪烁交接；搜索栏复用书架/发现同款兄弟层悬浮实时液态玻璃胶囊（0 硬描边、无重复「收起」字样）；第二行采用 0 描边横向语义色标芯片（`全部 / ● 金句 / ● 共鸣 / ● 伏笔 / ● 喜爱 / ● 存疑`）；主体采用**按书聚合 × 双列 0 描边悬浮瀑布流**（浅色 `#FFFFFF` 画布配 Apple Books 同款纯白/微淡封面色 **0 描边弥散投影悬浮卡 `PrebakedOuterShadow`**，深色 `#000000` 配 `#16171D` 微提亮 0 描边卡）：小说书卡采用**构图 1（满宽大封面 `Alignment.TopCenter` 裁切 + 多段渐变无缝融底 + 1–2 句精选摘录）**，漫画书签卡严禁回退封面或常驻黑底角标、全格式（`epub / cbz / webComic / pdf / mobi`）按精确 `pageIndex` 渲染真实收藏页（单页直铺、多页**卡内横滑实页**）；点击书卡触发 **App Store Today 风格一镜到底 Zoom 展开浮层**（根级托管于顶/底栏之上、锚定满宽封面头图、支持下拉关闭与原位弹性缩回，小说展开完整单列书摘笔记流、漫画展开双列大实页画廊）。
- **已安装书源行（漫画 / 轻小说 1:1 统一）**：单行 `60.dp`，左书源名 + 能力副标题 + 内联登录态（`6.dp` 绿点 `已登录` / `· 未登录`），右 `30.dp` `[···]` 圆球 + `LiquidGlassToggle`，点击行或 `[···]` 弹 `LiquidGlassPopover` 承接登录/设置/移除。

### 3.5 在线内容发现页与详情页唯一复用管线
- **发现页与搜索页（唯一宿主：`ReadingNowOnlineComicSearchFace.kt`）**：
  - 漫画与轻小说 1:1 复用同一套 `AnimatedContent` + `LazyVerticalGrid`、`shelfTanhVerticalOverscroll`、三列第 3/4 行 `row4DockAlignSpacerDp` 底栏对齐、以及 `OnlineComicGridCard` / `OnlineComicListRow`；
  - 分页模式每屏整页对齐（`9k`/`3k`/`k×rows`），严禁底部插占位「下一页」假卡片；滑至末屏有下一页时，底部小 Dock 右侧以单趟 AGSL 融合浮现 `44.dp` `[ › ]` 球并整体左移 `-26.dp × reveal` 保持居中；
  - 分类面板使用无框下划线分组标签 + `FlowRow` 无框 `CircleShape` 胶囊（仅选中态显轻底与 `0.9.dp` 主题描边）。
- **全屏详情页（唯一宿主：`OnlineComicDetailPage.kt`，`zIndex = 65f`）**：
  - 漫画与轻小说 100% 共用上半区（`44.dp` 返回球、封面模糊头图、吸顶标题胶囊、回顶球、`138.dp × 0.71` `16.dp` 圆角封面、左 `48.dp` 书签球 + 右 `48.dp` 主题主按钮、开放画布折叠简介、全套 Hero 飞行池）并直读 `liveLibraryBooksState` + `pendingChapterIndexByBookId`；
  - 下半区守左右 `20.dp` 外墙：顶行 `章节目录` + `22.dp` + `吐槽/评论`（不堆角标）与右对齐 `⇅ 正序/倒序`，整区仅顶行发丝线保留**唯一**跟手滑移的主题下划线，支持 1:1 手指跟手横滑双屏切换；漫画分组用无描边柔底胶囊，区间紧贴左 `20.dp` 外墙按 `18.dp` 均匀步进平铺（`12.5.sp` `tnum` 纯文字高亮无第二条下划线），漫画目录采用**0 描边精装纸书双栏发丝线排版**（`20.dp` 中缝、`48.dp` 行高、`0.5.dp` 发丝底线、左侧不重复叠序号、当前话左侧 `3.dp` 主题竖条 + `在读` 轻标，骨架屏同步 2×6 无框发丝线微光条；点击目录行与轻小说目录 1:1 统一走**双轨原生 iOS 物理转场**：封面在屏内走顶部大封面 Cover Hero 一镜到底，滑过封面走 100% 实心右侧 iOS Push + 底层 `-24%` 视差左移与轻压暗，严禁堆叠带灰框小格子或半空半透明悬浮框）；轻小说用默认全收起的无框单列折叠分卷；
  - 吐槽/评论行：左 `36.dp` 头像（`start = 24.dp` 与悬浮球同轴）、右列起于 `70.dp`、双行作者/日期头 + 无描边微浮气泡（浅 `Black 3.8%` / 深 `White 5.8%`，`5/15/15/15.dp` 圆角，`14.8.sp` 正文 `lineHeight 22.sp`），无满屏横线。

---

## 4. 动效、滚动与过渡统一铁律

1. **零硬切连续过渡（Mandatory Continuous Transitions）**：
   - 严禁裸 `if (flag)` 引发 1 帧闪现或下方元素跳位；
   - **折叠/展开区域**：使用 `AnimatedVisibility` 垂直幕布（展开 `expandVertically(spring(0.86f, 420f)) + fadeIn(220ms)`，收起 `shrinkVertically(spring(0.90f, 460f)) + fadeOut(150ms)`）；超长分卷前 24 项走幕布、长尾走 `LazyColumn` + `Modifier.animateItem(...)`；
   - **方向图标**：单图标配合 `animateFloatAsState(180f)` + `graphicsLayer { rotationZ }` 旋转，严禁切两张不同图标；
   - **文案/排序/进度切换**：文案走 `AnimatedContent`，进度条宽与色值走弹簧/`animateColorAsState`。
2. **开放画布无框分类条（以详情页为基准）**：`0.8.dp` 发丝底线 + `15.5~16.sp` 标签 + `12.sp` `tnum` 计数 + 共享 `2.6.dp` 弹簧滑行下划线（宽 `66%`、`spring(0.76f, 440f)`）+ 方向性 `AnimatedContent`。
3. **列表越界阻尼回弹**：主列表与网格统一 `Modifier.shelfTanhVerticalOverscroll`（`maxPullDp = 36.dp`，回弹 `spring(0.62f, 420f)`）+ 禁用系统原生拉伸（`LocalOverscrollFactory provides null`）。
4. **滚动边缘模糊渐隐（Scroll Edge Veil）**：可滚动浮层/列表统一用 `Modifier.scrollEdgeVeil(ScrollEdgeTokens.SheetTop, ...)` 或 `unifiedScrollEdgeBlurFade(..., keepEffectMounted = true)`（`maxBlur = 9.dp`，可滚侧强度恒满载 `1.0f`，使贴边 `6.dp` 彻底归零防硬截断；滚到底/顶时 `160ms` 平滑归零）。
5. **Hero 封面打开过渡（本地书籍 & 在线详情 1:1 统一）**：复用 `HeroFrameGeometry`、`HeroDynamicCoverRectShape`、预烘焙 9-patch 投影、1/4 分辨率 3 级预模糊 + `5.5%` 景深退后与等比封面独立溶出；解除物理 R 角裁切阈值严格锁定 `HeroMotionSpec.FULLY_EXPANDED_THRESHOLD`（`0.998f`），并同步 `window.decorView` 背景色，杜绝深色四角闪白。

---

## 5. 交付前五项视觉自检（Visual Self-Audit）

> **真机核查纪律（服从 `AGENTS.md §4`）**：默认仅静默覆装（`adb install -r`，不 `am start`、不主动录屏或操作手机）；当用户上传录屏/截图或明确授权时，再按帧抽图核查全程过渡帧。

1. **视觉焦点与呼吸感**：单屏是否只有 1 个视觉主角 + 1 个核心交互区，留白舒展？
2. **零遮挡、零裁切、零穿帮**：无动态元素挡顶/底栏、无氛围光断层线、无外投影被裁成灰方块、无透明白边或四角闪白？
3. **视觉黑名单与去噪**：无霓虹紫/假拟物/大框套小框/假专业小字/封面叠字/逐行重复按钮？
4. **排版对齐与双色对比度**：数字全开 `tnum`，`20.dp` 外墙与同轴控件对齐，浅/深双色主次字清晰无灰蒙？
5. **交互态与跨层同步**：具备 Default / 阻尼按压拖拽 / Selected / Empty 完整状态，跨页切换零硬切闪现？

---

## 附录：高频工程防踩坑清单（HWUI / 渲染红线）

- **防 `RenderNode` 自引用环闪退**：位于 `.glassSceneBackdrop(...)` 录制子树内的子控件严禁再采样祖先 `LocalVitroBackdrop`。
- **防 Android 16 HWUI 模糊挖穿变白板**：实时液态玻璃容器或其子树严禁使用 `CompositingStrategy.Offscreen + BlendMode.DstIn/DstOut`；边缘渐隐改用安全 AGSL 或 `SrcOver` 同色渐变。
- **防带投影胶囊显隐出现灰矩形块**：严禁对带外投影的玻璃胶囊/球套用默认 `AnimatedVisibility(fadeIn/fadeOut)`（`CompositingStrategy.Auto` 会裁切阴影）；必须显式设 `CompositingStrategy.ModulateAlpha` + `wrapContentSize(unbounded = true)`。
- **防底部双胶囊偏移**：`LiquidGlassSegmentedDock` 内置 `MINI_DOCK_OVERFLOW_PAD = 18.dp`，与其他胶囊并排时必须用 `Box(Modifier.width(visualPillWidth).height(MINI_DOCK_HEIGHT))` 包裹并传 `Modifier.wrapContentSize(unbounded = true)`，保持整体严格水平居中、间距 `8.dp`。
- **防深色底栏亮封面透穿 & 氛围光突变**：书架/在读/标注深色底栏保持 `MainListBottomScrollEdgeFadeHost` 9 段抖动压暗；全站深色底栏氛围光克制在 `peakAlpha = 0.085f`；设置页氛围光跟随设置页自身主题色；Tab 0 `waterfallSlideLayer` 深色下裁切至 `0.68h`。
- **防软键盘抬升残影**：底部抽屉 `imePadding()` 抬升时折射采样坐标须随屏幕坐标实时失效重绘。
- **防划词首写重置**：划词标注 `panelMode` 严禁以 `existingAnnotation?.id` 为 `remember` 键。
- **防追更详情卡死循环**：详情页「继续阅读」直达阅读器统一调用 `LocalDirectBookLaunchTracker`（勿误用 `LocalBookLaunchTracker`）。
