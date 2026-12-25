---
name: "SQuartor Design System"
version: "2.2.0"
spec: "google-stitch-9-section+w3c-3-tier"
platform: "Android 13–16 (API 33–36) · Jetpack Compose · Apple iOS 26 Liquid Glass"
kotlin_tokens: "android/app/src/main/kotlin/com/squartor/reader/ui/theme/SquartorDesignTokens.kt"
surfaces:
  l0_open_canvas: { light: "#FFFFFF", dark: "#000000" }
  l0_grouped_canvas: { light: "#FFFFFF", dark: "#000000" }
  l1_tonal_card: { light: "#FFFFFF", light_shadow: "PrebakedOuterShadow spread 15dp, #0A0D16 @ 9.5%", dark: "#17181E", dark_shadow: "none", border_dp: 0 }
  l1_inset_grouped: { light: "#FFFFFF", dark: "#25252A", orb_dark: "#2C2C32", border_dp: 0 }
  l2_glass_chrome: { light_shadow: "blur 15dp, y 2dp, black 4.4%", dark_tint: "#1E1E28", dark_shadow: "none" }
  hairline_divider: { width_dp: 0.5, light: "rgba(0,0,0,0.065)", dark: "rgba(255,255,255,0.08)" }
typography:
  ui_latin_digits: "System Default (unified with CJK; switches together on custom UI font)"
  ui_cjk_default: "System Default + optional Settings custom local UI font import (.ttf/.otf/.ttc)"
  tabular_numerals: "tnum (mandatory for all dynamic numbers)"
  scale_sp:
    page_hero: { size: 30, line_height: 36, weight: 700 }
    top_bar_title: { size: 19.5, line_height: 24, weight: 700 }
    sheet_title: { size: 17, line_height: 22, weight: 700 }
    card_title: { size: 15.5, line_height: 21, weight: 600 }
    body: { size: 15, line_height: 22, weight: 400 }
    subhead: { size: 13.5, line_height: 19, weight: 500 }
    caption: { size: 12, line_height: 16, weight: 400 }
    micro_badge: { size: 11, line_height: 14, weight: 500 }
icons:
  family: "Framework7 Icons (MIT, iOS-native optical weight, via SquartorIcons)"
  main_dock_style: "iOS 26 all-filled Fill (unselected neutral gray -> selected accent)"
  sizes_dp: { micro: 11, inline: 16, menu: 18, bar: 20, dock: 23, empty_badge: 26 }
spacing_dp:
  xxs: 4
  xs: 8
  sm: 12
  md: 16
  screen_horizontal: 16
  reader_top_horizontal: 16
  section_gap: 18
  grid_column_gap: 10.5
  lg: 24
  xl: 32
dimensions_dp:
  top_bar: 44
  top_bar_offset: 10
  mini_dock: 44
  reader_dock: 54
  main_dock: 62
  main_dock_orb: 58
  primary_cta: 48
  min_touch_target: 44
  system_edge_reserve: 36
  row_compact: 48
  row_standard: 56
  row_source: 60
  sheet_top_bar: 36
  sheet_action_orb: 34
radii_dp:
  cover_series_list: 12
  cover_small: 8
  cover_grid: 10
  cover_list: 12
  cover_hero: 13
  cover_detail: 16
  card: 18
  inset_group: 20
  settings_group: 26
  popover: 26
  bottom_sheet: 30
  deck_sheet: 32
motion_springs:
  glasmio_press_puff: { formula: "size-adaptive 16dp..4dp lift (44dp orb ~1.24x)", attack_damping: 0.625, release_damping: "0.375..0.56" }
  glasmio_press_glow: { attack_stiffness: 3947.84, release_stiffness: 157.91, damping: 1.0 }
  micro_press: { damping: 0.62, stiffness: 460 }
  segmented_switch: { damping: 0.78, stiffness: 440 }
  list_reorder: { damping: 0.86, stiffness: 420 }
  curtain_expand: { damping: 0.86, stiffness: 420 }
  curtain_collapse: { damping: 0.90, stiffness: 460 }
  subpage_push: { damping: 0.88, stiffness: 380 }
  subpage_pop: { damping: 1.0, stiffness: 420 }
  overscroll_rebound: { damping: 0.62, stiffness: 420 }
  hero_open: { damping: 0.96, stiffness: 230 }
  hero_close: { damping: 0.96, stiffness: 280, close_visibility_threshold: 0.0005 }
  annotation_zoom_close: { damping: 0.72, stiffness: 235, close_visibility_threshold: 0.0005 }
  dock_retreat: { down_damping: 1.0, down_stiffness: 420, up_damping: 0.92, up_stiffness: 220, rise_depth_threshold: 0.62, travel_dp: 176, visibility_threshold: 0.0005 }
  reader_large_sheet: { open_s: 0.364, close_s: 0.448, damping: "0.92..0.96", kick: 0 }
  predictive_back: { enter_settle_threshold: 0.985, smooth_omega: 38.0, parallax_ratio: 0.33 }
  skeleton_crossfade_ms: { out: 160, in: 240 }
z_layers:
  content_base: 0
  series_inner: 24
  subpage: 28
  reader_footnote: 30
  online_detail: 65
  reader_hero_book: 65.5
  main_dock: 66
  folder_import: 67.5
  annotation_zoom: 68
  popover: 69
  popover_confirm: 69.5
  popover_prompt: 69.8
  reader_hero_annotation: 70
  audiobook_mini_bar: 72
  detail_sheet: 84
  root_modal: 85
  reader_detail_overlay: 88
  audiobook_full_screen: 92
  perf_hud: 98
  theme_reveal_prewarm: 999
---

# SQuartor 设计规范（DESIGN.md）

> **单一事实源**：本文是全站 UI、动效与交互参数的唯一视觉法典，与强类型代码 Token [SquartorDesignTokens.kt](android/app/src/main/kotlin/com/squartor/reader/ui/theme/SquartorDesignTokens.kt) 保持 **1:1 同步**（由 `GlassArchitectureGuardrailTest` 自动校验 YAML 头与代码常量一致）。
>
> **使用原则（渐进式披露）**：新建或修改任意 UI 前必读本文；涉及底层 AGSL/HWUI/预模糊、手势转场与零突变工程律、或具体页面/设置页/阅读器契约时，必须打开 §9 列出的**一层深度**专题文档；需像素级对照 iOS 26 实机样张时，先查 [docs/design-references/ios26/INDEX.md](docs/design-references/ios26/INDEX.md) 再按需打开目标 1–2 张 `.webp`。

---

## 1. 视觉基调与 Apple iOS 26 核心理念（Visual Theme & Atmosphere）

- **审美定位**：Apple iOS 26 Liquid Glass × Apple Books 精装画廊感。追求通透光学质感、清晰层次、同心几何与克制留白，拒绝厚重卡片堆叠与 Material Design 3 灰蒙混色。
- **核心设计原则（对齐 WWDC25 Apple HIG）**：
  1. **一屏一主角**：单屏仅保留 **1 个视觉主角 + 1 个核心交互区**，其余空间自然呼吸。
  2. **层级分离，严禁 Glass-on-Glass**：Liquid Glass 严格专属于**悬浮导航与控制层（L2）**；内容层（书封、列表、设置分组、表单输入）使用 L0 开放画布或 L1 实心分组表面，绝不把玻璃卡片叠进玻璃容器或拿假玻璃包裹纯静态配置。
  3. **有形开放、无形装盒**：书封网格/列表、漫画章节、摘录卡片直接铺陈在 L0 开放画布上（不外包大框、不在封面常驻叠字或黑底角标、**全站书封常态 0 外围描边线**，仅多选/拖拽高亮时按需浮现主题色选框）；纯文字配置/开关/表单行装入 L1 分组卡。
  4. **同源一致性红线**：全站所有页面（含二级推进页、详情页、设置页、导入页）的同级控件必须走**完全相同的渲染链路（单趟 AGSL + `SharedPreBlurredVitroBackdrop`）、完全相同的 `tint` / 物理弹簧 / 边距基线**，严禁「页面 A 跑新引擎、页面 B 静默降级旧引擎」或「修 A 漏 B」。
  5. **全应用绝对零边界线红线（Zero Borders）**：全站任何胶囊、按钮、卡片、封面、阅读器页脚角标、上拉/下拉切章进度条、输入槽及浮层均**绝对禁止添加任何外描边或边界线**（严禁手绘 `.border(...)` 或 `Stroke` 外轮廓框；仅在明确进入多选/拖拽高亮或当前选中指示的极个别交互态下允许浮现主题色选框）。一切视觉层级一律依靠表面明度对比、柔光弥散影或实时液态玻璃折射区分。

---

## 2. 色彩表面与语义角色（Color Palette & Surface Roles）

### 2.1 三级表面层级表（L0 / L1 / L2）

| 层级 | 语义角色 | 浅色模式 | 深色模式 | 描边与分隔规则 | 适用场景 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **L0-Open** | 开放画布 (`palette.unifiedCanvasBackground`) | `#FFFFFF` | `#000000` | 无 | 书架、在读下区、标注墙、发现/详情、追更、最近阅读 |
| **L0-Grouped** | 设置统一纯净画布 (`iosSettingsCanvasBackground`) | `#FFFFFF` | `#000000` | 无 | 设置主页及全部二级/三级设置子页（浅色统一纯白 `#FFFFFF` 与在读/书架/统计画布无缝一致） |
| **L1-Tonal** | 瓷感轻浮分组卡 (`SettingsTonalGroupCard`) | `#FFFFFF` + 漫反射柔影（`PrebakedOuterShadow 15dp, #0A0D16 9.5%`） | `#17181E`（0 外影） | **绝对 0 外描边**；同组内缩 `0.5.dp` 发丝线分隔 | 设置主页及全部二级/三级设置子页连续分组卡（浅色纯白瓷卡配漫反射柔影悬浮于 `#FFFFFF` 画布、深色与标注墙 `#17181E` 1:1 统一，严禁大框套小框） |
| **L1-Inset** | 玻璃内实心分组卡（iOS 26 Inset Grouped） | `#FFFFFF` (`alpha = 1f`) | `#25252A`（圆球 `#2C2C32`） | **绝对 0 外描边**；同行组内缩 `0.5.dp` 发丝线（浅 `Black 6.5%` / 深 `White 8%`） | 目录、搜索结果、排版面板、书籍信息、分类面板、底部抽屉内部行与输入槽 |
| **L2-Glass** | 实时液态玻璃（`ui/glass/` 5 原语） | 通透折射 + 柔光投影（`Blur 15dp, Y 2dp, Black 4.4%`） | 统一深炭熏色（`#1E1E28`）+ 浮动条 **0 外投影** | 仅由单趟 AGSL 菲涅尔高光呈现，**严禁手绘第二层 `Stroke` / `.border()` 线框** | 全站顶栏、主 Dock、Mini-Dock、阅读器 HUD、弹出菜单、形变面板、底部抽屉 |

### 2.2 语义色、对比度与压暗上限

| 语义角色 | 浅色模式 | 深色模式 | 约束红线 |
| :--- | :--- | :--- | :--- |
| **主强调色** (`resolveAppleSolidAccentFill` / `resolveAppleCrispAccentInk` / `resolveAppleSolidAccentOnInk`) | OKLCH 提纯主题色 | OKLCH 提纯主题色 | 全站一屏仅用 **1 套统一主题强调色**（含全部开关 `LiquidGlassToggle`、滑块 `LiquidGlassSlider`、重排确认球、阅读器选中芯片/翻页卡），严禁硬编码 iOS 绿/蓝与主题色同屏打架，严禁 MD3 浅泥色底配同色字；**暖金保色与全站纯白前景色红线**：干净的高明度暖黄/阳光黄封面（`OKLCH H 72°..114° · L >= 0.68 · C >= 0.075`，暗舞台细黄字脊仍精准抑制）在实心按钮/徽章上采用浓润蜜金琥珀实底（暗 `#D99100` / 浅 `#D28B00`，严禁压暗成暗黄/泥褐），全站全部实心主题强调容器前景色统一经 `resolveAppleSolidAccentOnInk` 锁死**纯白 `Color.White`**（杜绝黄底黑字割裂），非实底独立强调文字/图标/Dock 激活仍保持明亮日耀金（暗 `#F9CB4D` / 浅 `#A76200`）；书架多选胶囊走 **0 线框纯中性底 + 仅勾号与文字强调色**，输入框一律 **0 外线框** |
| **正文 / 次级 / 弱提示** | `palette.text` / `muted` (~60%) / `subtle` (~40%) | 同左 | 图标底用纯中性色或直接裸放单色图标（与设置页一致），禁止给列表行图标套彩色底块 |
| **分段轨道底** (`quaternarySystemFill`) | `#1F767680`（滑块 `#FFFFFF`） | `#3D767680`（滑块 `#636366`） | **0 描边、0 主题色混底**；选中文字强制高对比纯白（暗）/纯黑（浅）加粗，未选压低透明度，Dock 静止胶囊纯中性晶透 |
| **阅读器弹层锚点与纸张选择** | 贴底悬浮（遮隐底部胶囊） | 同左 | `目录与标注` 与 `阅读版式` **严格等高**并统一沉底覆盖底部胶囊（保留 `largeSheetMode` 高阻尼单实体收起）；`阅读纸张` 收折为分组行 `● 主题 ⌄` + 液态玻璃小色点列表（禁止首页摊开 5 枚大色圆造成同屏花屏） |
| **状态语义色** | 危险/删除 `#D9383A` · 成功/已登录 `#2E9E5B` | 危险 `#FF5C5C` · 成功 `#34C759` | 仅用于真实数据状态（WebDAV 绿点、删除确认、划线色标），严禁作纯装饰 |
| **压暗幕布（Scrim）** | 大浮层 `Black 14%` · 模态 `Black 24%` | 大浮层 `Black 30%` · 模态 `Black 44%` | 浅色底栏禁止糊成一片白雾；排版滑块透视预览期淡出至 `0%`；注释气泡 **0 压暗** |
| **深色底栏氛围光** | 跟随主题水洗色（OKLCH 推导，0 乳白雾） | `peakAlpha <= 0.085f` | 严禁紫雾溢出到玻璃边缘或形成明显色带断层 |

---

## 3. 字体排版与图标系统（Typography & Iconography）

### 3.1 8 级全站字阶表（`SquartorTypography`）

> 所有动态数字（百分比、时长、页码、容量、计数、时间戳、更新数、版本号）**强制**开启 `fontFeatureSettings = "tnum"`；`>= 17.sp` 标题统一配合 `appleOpticalTracking(size, isCjk = true)`。**严禁**随手发明 `11.8.sp` / `12.5.sp` / `14.5.sp` / `14.8.sp` 等散乱字号；新 UI 一律继承 `SquartorTypography`，确保默认系统字体与设置页自定义本地 UI 字体全站英文、数字、中文统一切换即时生效。

| 级别 Token | 字号 / 行高 | 字重 | 字距与特性 | 适用场景 |
| :--- | :--- | :--- | :--- | :--- |
| `PageHero` | `30.sp / 36.sp` | Bold (700) | `appleOpticalTracking` | 二级大标题（设置子页展开大标题） |
| `TopBarTitle` | `19.5.sp / 24.sp` | Bold (700) | `appleOpticalTracking` | 主壳顶栏左胶囊主标题（`• 书架` / `• 在读`） |
| `SheetTitle` | `17.sp / 22.sp` | Bold (700) | `appleOpticalTracking` | 抽屉三段式居中标题、空态主标题、详情大书名 |
| `CardTitle` | `15.5.sp / 21.sp` | SemiBold (600) | 默认 | 列表/网格主书名、分类标签、Popover 标题、卡片标题 |
| `Body` | `15.sp / 22.sp` | Regular / Medium | 默认 | 设置行主标签（Medium）、评论正文、摘录正文、简介展开文 |
| `Subhead` | `13.5.sp / 19.sp` | Medium (500) | `tnum`（含数字时） | 顶栏副标题、Mini-Dock 分段标签、设置行尾值、菜单项、辅助按钮 |
| `Caption` | `12.sp / 16.sp` | Regular / SemiBold | `tnum` | 设置组头（SemiBold）、组脚注、元数据、作者/日期、三列网格书名 |
| `MicroBadge` | `11.sp / 14.sp` | Medium (500) | `tnum` | 主 Dock 底部标签、阅读器页脚状态、极小状态标 |

### 3.2 图标系统与 6 级尺寸表（`SquartorIconSizes`）

- **全局统一字体库（已落地）**：全站 UI 英文、数字与中文默认统一走系统默认字体（`FontFamily.Default`，数字仍启用 `tnum` 等宽特性），零外嵌字体割裂；「设置 → 外观与材质」与「阅读版式」共享同一 `AppViewModel.fonts` 全局本地字体库（切换自定义字体时全站英/数/中统一切换；可变字体经 `VariableAxisFileFont` 解析 OpenType `fvar` `wght` 轴范围与官方命名实例，将标准 `100..900` 精准映射至字体自身光学标尺如 `150..700` 杜绝压缩轴字体虚胖；静态多字重家族优先匹配 `Regular`/`Semibold` 且不对原生 `600` 叠加二次伪粗；两处各自独立选择生效字体、点击热切换、长按经 `SettingsConfirmActionSheet` 删除，0 版权风险、0 包体暴涨）。
- **图标体系（已全站落地）**：全站统一使用 **Framework7 Icons（MIT，iOS 原生光学线宽）** 纯 Kotlin `ImageVector` 映射表 `SquartorIcons`；生产代码严禁回流 `androidx.compose.material.icons`（由 `GlassArchitectureGuardrailTest` 自动守门）。
- **选中态切换规则（对齐 iOS 26）**：主导航 Dock 4 颗 Tab **未选中与选中统一采用全实心（Filled）形态**，靠中性次级灰 ↔ 主题色区分层次；顶栏/操作圆球与菜单项保持统一光学线宽。
- **视觉居中红线**：偏重心图标（播放三角、右箭头、搜索放大镜、返回箭头）必须按光学质心微调，胶囊内左右图标须对齐同一水平基线与对称内边距。

| 级别 Token | 图标尺寸 | 对应容器与场景 |
| :--- | :--- | :--- |
| `Micro` | `11.dp` | 阅读器页脚状态微标、胶囊内联小箭头 |
| `Inline` | `16.dp` | 次级胶囊按钮图标、行内状态标、清空 `[×]` 内心 |
| `Menu` | `18.dp` | `LiquidGlassPopover` 菜单项图标、设置行尾 `›` / `✓` |
| `Bar` | `20.dp` | 全站 `44.dp` 顶栏圆球/胶囊、Mini-Dock 多选纯图标按钮、阅读器顶栏 |
| `Dock` | `23.dp` | 主底栏 `62.dp` 导航 Dock Tab 图标、右侧 `58.dp` 独立动作球 |
| `EmptyBadge` | `26.dp` | `AppleEmptyStateView`（外配 `56.dp / 16.dp` 圆角浅底徽章） |

---

## 4. 按 UI 类别与级别的量化参数矩阵（Component Tier Parameter Matrix）

> **强制铁律**：新建任何组件先在下表认领唯一类别与级别，**直接照抄整行参数与原语**，严禁跨级混拼尺寸、圆角、拉距或玻璃档位。

### 4.1 L2 悬浮液态玻璃控制层（Chrome & Docks）

| 控件级别 | 唯一对外原语 | `Ios27GlassVariant` | 尺寸与圆角 | 内距 / 图标 / 字阶 | 按压与拖拽物理（统一 Glasmio） | 光学与色散规则 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **悬浮圆球（顶栏/返回/回顶/关闭/书签）** | `LiquidGlassOrb` | `Chrome`（阅读器用 `ReaderControl`） | `44.dp × 44.dp` · `CircleShape` | 图标 `20.dp` | Glasmio 尺寸自适应向外膨胀（`44.dp` 圆球峰值 `~1.24×` + `85ms` 轻点保形 + 方向拉伸 `<= 7.5%`）· 2D 拉距统一 `16.dp` | 必须命中单趟 AGSL + `BigGlow+LittleGlow`；默认 `Color.Unspecified` 随 `glassBlurLevel` 自适应，**严禁静态硬写发白底色**；静止 **0 色散** |
| **顶栏单/融合胶囊** | `LiquidGlassCapsule` / `FusedGlassCapsule` | `Chrome`（阅读器用 `ReaderControl`） | 高 `44.dp` · `CircleShape` | 水平 `14–18.dp` · 图标 `20.dp` · `TopBarTitle` / `Subhead` | Glasmio 尺寸自适应膨胀（`16 - 12*((short-44)/116)` 递减，`132×44dp → ~1.12×`）· 2D 果冻拖拽 `16.dp`；纯展示胶囊设 `enabled=true, clickEnabled=false` | 严格同极性 + `composeChromeVeilAnchorTint`；禁第二层 `Stroke`/`.border()`；显隐必带 `ModulateAlpha + wrapContentSize(unbounded=true)` |
| **分段彩虹水滴小 Dock（Mini-Dock）** | `LiquidGlassSegmentedDock` | `Chrome` | 高 `44.dp` · 内距 `4.dp` · 溢出壳 `18.dp` | 分段字 `Subhead` (`13.5.sp`) · 图标 `20.dp` | 仅手指按压/拖移抬起液泡（最少停留 `0.22s`）期间激活 7 波段棱镜色散（浅 `2.6dp` / 深 `3.0dp`）；**松手静止必须 0 色散** | 与邻球间距 `8.dp`；并排时外包精确可视宽 `Box` + `wrapContentSize(unbounded=true)`；子页底栏必须走 `SubpageBottomMiniDockPortal (z=66f)` |
| **多选批量操作小 Dock（书架 / 标注）** | `LiquidNavigationDock(batchMode)` / `LiquidGlassSegmentedDock` | `Chrome` | 高 `44.dp`（与 Mini-Dock **1:1 等高**）+ 右侧独立 `44.dp` `[×]` 球 | **纯图标无文字** · 单槽宽 `48.dp` · 水平内距 `6.dp` · 图标 `20.dp` | 从主 Dock 连续形变缩放至 `44.dp`；上下文图标（如编辑笔）走连续过渡不硬切 | 保留中置 Mini-Dock 与墨水小宠不被误隐 |
| **底部主导航 Dock + 动作球** | `LiquidNavigationDock` | `Chrome` | 主栏高 `62.dp` · 动作球 `58.dp` · 间距 `10.dp` · 底距 `computeMainDockBottomDp`（`20.dp` 或 `navBar+8.dp`） | 图标 `23.dp`（iOS 26 全实心 Filled，灰↔主题色）· 字 `MicroBadge` (`11.sp`) | **整条底座按压一律向外充水膨胀**（`62dp` 主栏 `14.14dp` 总抬升 `~1.052×`），右缘自然与右侧球拉出 `smin` 液态融桥；**轻点切页触发明显弹性膨胀脉冲**（初速 `>= 3.0..3.4`）；144Hz 滑块放大 `1.20×` + `4.dp` 底座视差；下滑收起同步缩至 `44.dp` 并左右贴边对齐；**全站所有场景（开书阅读器、在线详情、标注浮卡、书架系列浮卡、所有二级子页/搜索/纯享展示）的底部主/小 Dock 退避与返场强制 1:1 共享唯一物理弹簧 `SquartorMotion.DockRetreatDown (420f / 1.0)` 与 `DockRetreatUp (220f / 0.92, depth <= 0.62 提前起步)`，严禁任何页面硬截断前 16% 或私自提速** | 共处同一 `glassEffectContainer`，静止独立、按压融桥，松手静止 0 色散 |
| **阅读器底栏胶囊** | `LiquidGlassContactGroup` (`LiquidGlassCapsule` + `LiquidGlassOrb`) | `ReaderControl` | 高 `54.dp`（两侧圆球 `44.dp`）· `CircleShape` | 图标 `20.dp` · 书名 `Subhead` · 进度 `MicroBadge (tnum)` | 与顶栏同源 2D 阻尼拖拽 + `smin` 液态融桥 + `liveBoundsInRoot()` 交接 + `computeTrimmedContactGroupBox` 视口裁切防边缘 ~26px 偏移 | 大卡片切换期间保持常驻不卸载 |

### 4.2 L2 液态玻璃浮层与抽屉层（Popovers & Sheets）

| 浮层级别 | 唯一对外原语 | `Ios27GlassVariant` | 圆角与布局几何 | 内部结构规则 | 展开 / 收起曲线 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **锚点弹出菜单（`···` / 排序 / 筛选 / Picker）** | `LiquidGlassPopover` | `Chrome`（预模糊 `LocalVitroBackdrop`） | `24–26.dp` · 宽 `196–220.dp` · 项高 `>= 44.dp` · 图标 `18.dp` · 字 `Subhead`/`Body` | `placement = CoverAnchor, opening = Grow`；严格遵守 `patterns/glass-and-hwui.md` 4 条零突变契约；必须传 `anchorContent` 或 `anchorPortal` 防锚点空白；**列表滑选按 iOS 26 原生方案 B 仅留滑动选中胶囊与面板弹性（禁菜单内大面积手指亮斑/整面泛白）** | `Glasmio Grow` 原位融合；**严禁落位二次抖动回弹** |
| **半高液态玻璃表单抽屉（编辑书/移书架/登录/设置表单）** | `LiquidGlassSheet` | `ReaderSheet`（厚玻璃额外散射 `9..13.dp`） | `30.dp` · 底部留白 `12.dp` · 抓手条 `36×5.dp` · 三段顶栏 `36.dp`（左 `34.dp` `[×]` 球 / 中 `SheetTitle` / 右 `34.dp` 主色胶囊） | 内部表单项用 **0 描边 L1-Inset 实心卡**；深色基色统一取 `ios27ReaderSheetTint`（禁各页私造 7 套杂色）；Insets 强制用 `IgnoringVisibility`；禁 `backdrop=null` / `preferOpaqueIosSheet=true` / 居中 `AlertDialog` / `Dialog` | `0.80/360` 进、`0.94/520` 退；下拉可关；软键盘抬升时折射坐标实时重绘 |
| **阅读器大卡片 & 分类筛选面板（目录/搜索/Aa/发现筛选）** | `ReaderMorphingSheetHost` / `AppleCategorySheet` | `ReaderSheet` | 外层 `26–30.dp` · 内部 L1-Inset 卡 `20.dp`（同心圆角） | 全高 `Box` 叠放「滚动视口 + 悬浮透明顶栏」+ `ScrollEdgeTokens.TocSheet`（二级排版页底部禁叠 `SheetBottom` 挡滑块）；阅读器内容层采用等比 cover 缩放 + `TileMode.CLAMP` 散焦模糊 | **保留 `largeSheetMode` 高阻尼单实体同频「圆球 → 20dp `smin` 水滴颈部 → 胶囊」舒展形变**（展开 `0.364s` / 收起 `0.448s`、`44dp/9dp` 原生透镜、`kick = 0`），禁混用小菜单高弹曲线或宽胶囊硬压扁 |
| **轻量阅读气泡（注释 / 划词 / 词典）** | `rememberLiquidGlassPopupDriver(Grow)` | `ReaderControl` | `20–24.dp` · 无抓手条 | 正文直铺清透玻璃面不套内框；注释气泡 **0 页面压暗**；支持 2D `tanh` 微拖与拖离关闭 | `Grow` 单层真折射 |

### 4.3 L1 实体表面与通用交互状态组件

| 组件级别 | 标准容器 / 宿主 | 尺寸与圆角 | 内部间距 / 字体 / 图标 | 状态与交互约束 |
| :--- | :--- | :--- | :--- | :--- |
| **设置分组卡** | 全站设置统一 `SettingsTonalGroupCard` / `SettingsTonalSection` | 圆角 `26.dp` · 单行 `56.dp`（含副标题 `64.dp`）· 书源行 `60.dp` | 卡内水平 `16.dp` · 板块间距 `18.dp` · 唯一组头 `Caption (12.sp Medium)` 置于卡外上方（`start 16.dp, bottom 8.dp`）· 组脚注 `Caption (12.sp)` 置于卡外下方 · 裸 `21.dp` 单色线性图标（`24.dp` 槽）+ `Body (15.sp Medium)` + 内缩 `0.5.dp` 发丝线（含图标 `start 52.dp`） | 浅色采用**纯白瓷感轻浮卡**（`#FFFFFF` 卡片 + `PrebakedOuterShadow` 柔和漫射外影 `spread 15dp, #0A0D16 9.5%` 悬浮于纯白 `#FFFFFF` 画布，与顶栏玻璃胶囊/底部 Dock 柔光投影一致）/ 深色 `#17181E` 铺 `#000000` 画布（与标注墙深色卡片 1:1 同色，0 外影），**全模式绝对 0 外描边**；行按压走原生 iOS 满幅高亮（`scaleOnPress = false`，由父卡圆角裁切），主页精简为 3 组 5 行（0 副标题/状态胶囊/进度条，仅「关于 SQuartor」尾显 `vX.Y.Z`；「听书与语音」及阅读器/全局听书入口经 `SQUARTOR_AUDIOBOOK_FEATURE_ENABLED = false` 暂封存），存储空间采用极简方案 A（顶部 4 段占比卡 + 精简管理组，不堆叠长清单），书源默认走沉浸式网页登录（`SafariImmersiveWebLoginOverlay`，清除登录态收口至书源详情页并彻底清理 Cookie/WebStorage），严禁大框套小框与多色方标 |
| **玻璃内分组卡** | Inset Grouped `Surface` | 圆角 `18–20.dp` · 行高 `48–56.dp` | 水平 `16.dp` · 行间 `0.5.dp` 内缩发丝线（浅 `Black 6.5%` / 深 `White 8%`） | **绝对 0 外描边**；选中态用尾部主题色 `✓` 或微点，禁全宽直角色带拦腰切白卡 |
| **输入槽** | 抽屉内实心输入框 | 高 `>= 48.dp` · 圆角 `16–18.dp` | 浅 `#FFFFFF` / 深 `#1F2026 92%` · 非空右侧 `24.dp` 圆形 `[×]` 清空钮 | 常态 **0 描边**，聚焦浮现 `1.dp` 主题色描边 |
| **主 / 次操作胶囊** | 实色主按钮 / 中性次按钮 | 主行动高 `48.dp`（抽屉顶栏 `34.dp`）· `CircleShape` | 主按钮：主题实底（含浓润蜜金 `#D99100` / `#D28B00`）+ 统一纯白文字（`resolveAppleSolidAccentOnInk` -> `Color.White`）`Subhead/CardTitle`；次按钮：中性柔底（浅 `Black 5%` / 深 `White 8%`） | 无效态柔化至 `alpha = 0.38f`；严禁黑底黄字或黄底黑字 |
| **空态 / 骨架 / 错误 / 危险确认** | 全站唯一 `AppleEmptyStateView` / 骨架交叉溶出 / 确认抽屉 | 空态：外距 `28.dp` · 图标底 `56.dp` (`16.dp` 圆角，0 描边) · 图标 `26.dp` · 按钮 `minHeight 40.dp` | 标题 `SheetTitle (17.sp)` · 说明 `Subhead/Caption` (`maxWidth 280.dp`) · 按钮 `Subhead (13.5.sp)` | **禁止各页面私造独立空态样式**；骨架屏→内容强制 `160ms` 淡出 + `240ms` 淡入微升；删除等不可逆操作必经二次确认 |

### 4.4 L0 开放画布内容组件

- **书封 6 档圆角梯度**（与 [HeroMotionSpec.kt](android/app/src/main/kotlin/com/squartor/reader/HeroMotionSpec.kt#L106-L130) 1:1 锁定，细边统一 `0.6.dp`）：
  - 海报墙瓷砖 `0.dp`（`2.dp` 实心暗缝） · 最近阅读/追更列表 `8.dp`（`58×78.dp`） · 三列网格/最近阅读网格 `10.dp`（缝 `10.5.dp`、比例 `0.714`） · 书架/发现/系列列表与系列网格 `12.dp`（比例 `0.67`，系列列表与书架列表 1:1 共用 `computeShelfListRowMetrics` 大封行高、`20.dp` 图文间距、右上对齐眉标操作位与零描边拖拽浮起） · 在读大 Hero 封面 `13.dp` · 详情页左跨缝封面 `16.dp`（`34.7% W × 0.71`，钳位 `126~144.dp`）。
- **书架合集 / 书叠弹窗（方向 A · iOS 26 原生文件夹纯书盒）**：上方纯净实体书盒（浅 `#FFFFFF` / 深 `#1C1C1E`，0 顶栏、0 杂色顶光、四边均匀 `16.dp` 留白，滚区上下 **0 模糊遮罩直接锐利硬截断**，长合集自然拉高、短合集紧贴自适应）纯粹装书，每本书封保持**四角一致的统一圆角（`12.dp` 主封 / `10.dp` 网格封）与 100% 零遮挡原画**，下方图注统一显示完整 2 行书名（`35.dp` 满高容错，杜绝首行即省略号或剥前缀后进度碰撞）+ 独立一行极轻等宽进度（已读完统一显示 `100%`，不再用 `✓` 勾号）；列表模式固定 `22.dp` 眉标行高（进出调序/多选 0 书名跳变），多选对齐书架列表 0 整行底框（仅强调封面微边 + 右上纯圆 `✓`），列表拖拽采用方案 A 四边对称 `10.dp` 均匀呼吸内距的微抬实心浮卡（深 `#27272D` / 浅 `#FFFFFF`，`18.dp` 同心圆角、0 外描边 + `12.dp` 物理抬升柔影 + `1.025×` 轻浮起，0 左右紧贴封面或底部怪包边）；调序模式下封面右上角拖拽徽标统一采用 **100% 不透明 L1 实心圆标（浅 `#FFFFFF` / 深 `#2C2C32`，拖起切主题实底 + 柔和微影，遵循 L1 绝对 0 外描边铁律，杜绝半透明脏透与多余边框）**；批量选择模式下仅保留对称双键「从头阅读 / 移出」，脱离不透明实底底条与分割线，以 **`42.dp` 100% 实心无描边悬浮胶囊（浅 `#FFFFFF` / `#FDECEF`、深 `#2C2C32` / `#3C2327` + 柔和 `PrebakedOuterShadow` 微影，0 液态玻璃、0 外描边、0 离屏开销；`.glassPressable` 置于背景与微影之前确保按压缩放与高亮 100% 满幅贴合胶囊）直接悬浮于可滚书盒卡内底部**；网格与列表双视图操作手势完全统一——每本分卷常态在进度行右端（网格）或眉标行右端（列表）挂载同款克制 `···` 按钮开启单书液态玻璃菜单（「编辑信息」「从头阅读」「移出系列」，点击后从 `···` 原地流体形变展开与收拢，去除重复「批量选择」），长按任意分卷在网格与列表下均直接进入批量多选模式；系列「重命名系列」与单书「编辑信息」均直接由弹出菜单列表经 `VitroGlassMorphingPanel` 原地液态形变为悬浮编辑窗（1:1 对齐顶栏「重命名书架」形变动效并联动软键盘避让；重命名保存后原地刷新系列名与外层书架锁定槽位、保持弹窗不退场，同时收拢期冻结起飞坐标并同步宽窗→圆球收敛弹簧，杜绝胶囊乱飞与旧名回闪）；底层与标注页 Zoom 弹窗统一采用**干净压暗遮罩（浅 `Black 42%` / 深 `Black 58%`、0dp 背景模糊）**，并在系列弹窗底缘叠加一层柔和暗渐晕（`60% H → 100% H` 平滑加深）压稳背景文字；卡外下方（`14.dp` 间距）左侧放**纯白不可点击大标题（配轻柔暗阴影托底）** + **仅保留总卷数（`N 本`）** 简洁副标题（重命名收口至 `···` 菜单），右侧使用唯一规范的 **`LiquidGlassContactGroup` 暗舞台通透融合双圆球（`44.dp` `darkPaperOverride = true` 真·单趟 AGSL 深色融球 `LiquidGlassOrb` + 纯白图标 / 亮主题色确认态，`fusionSpacing = 10.dp`，折射前同步叠加压暗值 `backdropScrimAlpha` 匹配底缘渐晕，并与 `···` 暗玻璃弹出菜单保持 1:1 极性无缝交接）**，全模式保持双纯图标融球且**右侧玻璃球始终常驻 `×`**（常态 `···` / `×` 关闭、批量选择 `SelectAll`↔全选态 `CheckCircle` 高亮 / `×` 退出多选、调序由左侧 `···` 菜单无缝缩回为 `✓` 延迟提交确认保存 / 右侧常驻 `×` 放弃草稿恢复原序——未改动顺序时左侧 `✓` 柔化禁用 `0.34f` 并与菜单回缩末帧透明度 1:1 对齐，改动后丝滑点亮为 iOS 26 `.glassProminent` 主题色实底液态玻璃球 + 纯白勾号，绝不缩为单球、改文字胶囊或左右互换槽位），开合轨迹统一走**苹果直线线性缩放（`verticalLead = false`，0 曲线弧度）**且底栏与书盒位移解耦；书盒主体（背景与全部子卷内容）对齐 iOS App Store Today / `UIZoomTransition` 实心卡片物理，展开、下拉拖拽与松手收拢全飞行段保持 **100% 不透明实心（`alpha = 1f`）**，仅在贴近封面槽位的最后叠合区间自然收进首卷实体封面背后（0 半透明幽灵框），从系列列表/网格进出阅读器的 Hero 归位同步还原 `12.dp` 圆角、`5.dp` 柔光外影与 `6.dp` 左侧书脊压痕（0 落位闪现）。
- **文件夹批量导入弹窗（纯实心书箱 + 主 Dock `+` 球原点展开与 Dock 行交接）**：纯实心书箱（浅 `#FFFFFF` / 深 `#1C1C1E`，`28.dp` 圆角、0 顶栏、0 顶部模糊遮罩、均匀 `16.dp` 内距、常态封面 0 外描边、选中态 `1.8.dp` 统一 OKLCH 主题色实心描边与右上纯圆 `✓`），底部悬浮双键（「取消 / 导入所选 (N) / 请选择书籍」）采用 `42.dp` 100% 实心无描边悬浮胶囊；卡片由主 Dock 右下角 `+` 球（`anchorBoundsInRoot`）原点形变展开并原路缩回 `+` 球（关闭态 `Offscreen` 冻结），主 Dock 左侧导航条平滑向下退避，文件夹名与统计（左对齐卡片）以及 `LiquidGlassContactGroup` 暗舞台双球（左 `全选` 柔滑浮现收拢、右球在 `+` 球同轴位旋转形变 `+ ↔ ×`）落于 Dock 栏同行并与卡片左右对齐；后台导入进行时主 Dock 右球在进度环内显示 `×`（点击立即取消导入），导入完成时形变为主题色 `✓`；阅读器顶栏与底部双行胶囊的显隐退场亦 1:1 复用 `SquartorMotion.DockRetreatDown / DockRetreatUp`（首帧默认离屏 `1f` 防懒挂载闪现）与 `computeUnifiedBottomDockRetreatAlpha`。
- **作品详情页顶部头图（版式 1 · 固定底图 + 在读页同源水洗色波浪整块液态玻璃幕 + 左封右文方案 A 齐底）**：清晰的 0 模糊头图插画经 `ui/glass/WaterfallCoverBackdropEffect.kt` 的 `WaterfallFixedCoverBackdrop` 抽离至 `LazyColumn` 背后 `z = 0` 固定底槽，**上滑滚动时钉死原地不动**，仅在页首静止待机时保留 **0% 左右裁剪（满宽 `1.0x`）** 的极缓纯竖向微漂（`±9.dp` 数学钳位，0px 边缘漏缝），叠加严格边界钳位的单趟 GPU 轻柔预软化 + 原生高 DPI **45° 日式调幅（AM）漫画网点（`2.9dp` 点距）+ 柔和 DoG 印刷轮廓**（全分辨率封面统一应用，浅色 1:1 沿用在读页晴光水洗 `wash.duotone/tritone` 暖象牙纸底与清透水彩墨色、深色走曜石银墨天光），同时烘培两级不透明边缘钳位轻模糊图层（`2.4~6.8dp` 晶透折射，0 黑灰脏边、滚动 0 重糊）；`LazyColumn` 内的 `WaterfallWaveLiquidGlassCurtain` 在波浪线（锚定屏高 **`30.5% H`**，由 `computeDetailLayout1HeaderMetrics` 统一驱动）上方完全透明，下方整块区域（完整覆盖封面下半段、标题/元信息/标签与收藏/CTA 行）1:1 对齐在读页主角卡 **`Ios27GlassVariant.Card` + `LightColorWashPalette` 光学内核**（`slope³` 三次方曲面折射 + 微色散、非线性 `pale`/`deep` 提亮曲线、浅色以清透琉璃水洗染层 `lerp(wash.backdropMid, wash.glassTintBase, 0.42f) @ 26%~42%` + `uSaturation = 1.22f` 彻底杜绝灰暗浑浊泥底、深色 `#1E1E28` 炭晶着色、随倾角 `dot(dir, uLight)` 流转的 `1dp` 菲涅尔彩光棱、联动全局玻璃模糊与折射滑杆），上滑时按实时滚动偏移穿透折射固定插画，并在 CTA 行上沿至 `章节目录` 底线的延展坡道内 1:1 同步瀑布流「过渡光幕」（`auroraWave` 宽幅双正弦极光丝带浪 + 在读页同源晴光过渡桥 `wash.dissolveBridge` + OKLAB 亮度补偿 / `prismCloud` 三团横漂棱镜柔云，锚点死锁 CTA 位置并预留波谷防硬切边，展开长简介绝不拉变形；API < 33 回退 Canvas 磨砂波浪幕）；玻璃幕内书名/元信息同步在读页纯净白字 + `washLegibleTextShadow`（无封面回退深字），标签胶囊同步在读页足迹内嵌柔白底（浅 `White 17%` / 深 `White 10%`、0 外投影、0 Glass-on-Glass），左封 `34.7% W × 0.71` 骑缝跨波浪、右栏 `SpaceBetween` 100% 锁齐底边，简介位于玻璃幕下方纯画布、目录 Tab 之前，详情浮层挂载自动接管状态栏深浅图标极性。
- **无封面书籍**：统一走 `UnifiedTypographicBookCover` / `TypographicCoverPlaceholder` 同源排版（常态 0 外围细边描线，避免缩放出现方框线）；任何 Hero/详情飞行必须传完整 `sourceBook`（书架 + `recentTransientBooks`）并保证静止卡与飞行卡的 `isCompact` / `isLarge` / 字号 / 行数 / 眉标 1:1 锁死，Hero 放大期通过 `contentAlphaProvider` 在前段柔滑溶出封面小字、落位前再柔滑显回，避免小字被拉伸成巨大粗糙文字压住阅读正文。
- **单行溢出跑马灯**：顶栏吸顶标题胶囊等窄容器跑马灯**必须**左右挂载水平边缘软渐隐（`AGSL_HORIZONTAL_SCROLL_EDGE_VEIL`），严禁左右硬裁切文字。
- **开放列表行**：直接铺 L0 画布，实体行按压统一 `0.968f` 弹簧微缩，行尾留白或克制 `›`，分隔线统一对齐文本起点的 **`0.5.dp`** 发丝线（浅 `Black 6.5%` / 深 `White 8%`），禁止同一页面混用多种分割线粗细。

---

## 5. 布局、间距与滚动边缘渐隐（Layout, Spacing & Scroll Edge Veil）

- **全站唯一水平外墙铁律**：**全站左右外墙统一锁死 `16.dp`**（`SquartorSpacing.ScreenHorizontal = 16.dp`），覆盖主壳 `SharedTopChromeBar`、`LiquidNavigationDock`、4 大主 Tab、以及全部二级全屏推进页（最近阅读、追更、在线详情、设置主页与所有设置子页、导入页），保证全站切页垂直对齐线 100% 严丝合缝。
- **Spacing 刻度（`SquartorSpacing`，以 `4.dp` 为原子单位）**：`Xxs = 4.dp` · `Xs = 8.dp` · `Sm = 12.dp` · `Md = 16.dp` · `ScreenHorizontal = 16.dp` · `ReaderTopHorizontal = 16.dp` · `SectionGap = 18.dp` · `Lg = 24.dp` · `Xl = 32.dp`。
- **顶栏基准与安全区铁律**：全站浮动顶栏高度统一 `44.dp`、顶距统一 `topInset + 10.dp`，且 **`topInset` 必须统一取 `maxOf(WindowInsets.statusBarsIgnoringVisibility, WindowInsets.displayCutout)`**；评论头像圆心与 `44.dp` 悬浮圆球垂直同轴。
- **同心圆角公式**：嵌套容器须满足 `R_inner = max(8.dp, R_outer - padding)`（例：`30.dp` 抽屉内距 `10–12.dp` → 内层分组卡 `18–20.dp`）。
- **统一滚动边缘渐隐（`ScrollEdgeTokens` · 对齐 iOS 26 `.soft` Scroll Edge Effect）**：
  - 所有带浮动顶栏的可滚主 Tab 与二级全屏页**必须**挂载顶部边缘渐隐（`StatusBarEdgeVeil` 或 `scrollEdgeVeil`），所有带底部悬浮小 Dock 的子页（含详情页）**必须**挂载 `BottomMiniDockScrollEdgeFade`；严禁各页私手写 4 段渐变 Box 或用 `Column { header; Box(clipToBounds) }` 拦腰硬切文字。

| Token | 顶渐隐 (`start→end`) | 底渐隐 (`span / inset`) | `maxBlur` | 适用场景 |
| :--- | :--- | :--- | :--- | :--- |
| `StatusBar` | `0 → 36.dp` | `0` | `0.dp` | 全站主 Tab 与二级全屏页顶部状态栏大气渐隐 |
| `SheetTop` | `8 → 74.dp` | `30 / 6.dp` | `9.dp` | 通用可滚液态玻璃抽屉、书籍系列网格 |
| `TocSheet` | `8 → 74.dp` | `34 / 6.dp` | `8.dp` | 阅读目录、发现页分类与筛选面板 |
| `SettingsSheet` | `8 → 104.dp` | `30 / 6.dp` | `8.dp` | 阅读器排版设置页（二级子页底禁叠 `SheetBottom`） |
| `SheetBottom` | `0` | `30 / 6.dp` | `8.dp` | 仅需底部渐隐的长列表浮层 |
| `Footnote` | `2 → 22.dp` | `22 / 2.dp` | `4.dp` | 紧凑型注释与词典轻气泡 |

---

## 6. 深度、玻璃光学档位与全局 `zIndex` 层级（Depth, Glass Optics & Z-Layers）

### 6.1 7 档 `Ios27GlassVariant` 光学参数表（与 `LiquidGlassKit.kt` 1:1 同步）

| Variant | 光学模糊上限 (`blur 0→100%`) | 折射斜面 / 深度 | 浅色投影 | 深色投影 | 典型归属 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `Chrome` | `0 → 5.6.dp`（50% ≈ `2.4.dp`） | `12.dp / 26.dp` | `Blur 15dp, Y 2dp, 4.4%` | `0` | 全站顶栏、主 Dock、Mini-Dock、Popover |
| `ReaderControl` | `0 → 5.6.dp` | `12.dp / 26.dp` | `Blur 15dp, Y 2dp, 4.4%` | `0` | 阅读器顶/底栏圆球与胶囊、轻气泡 |
| `ReaderSheet` | `0 → 6.4.dp` + 厚玻璃额外散射 `9..13.dp` | `18.dp / 36.dp` | `Blur 14dp, Y 2dp, 12%` | `Blur 12dp, Y 2dp, 22%` | 底部大抽屉、阅读器大卡片、分类筛选面板 |
| `Card` / `FusibleCard` | `0 → 4.2.dp` | `12.dp / 26.dp` | `0` | `0` | 可折射背景上的极少量媒体玻璃卡 |
| `SubtlePill` | `0 → 5.6.dp` | `12.dp / 26.dp` | `0` | `0` | 辅助轻量筛选胶囊 |
| `AccentPill` | `0 → 5.6.dp`（主题色染层） | `12.dp / 26.dp` | `0` | `0` | 激活态主题玻璃胶囊 |

### 6.2 全局 `zIndex` 层级分配表（`SquartorZLayer` · 与 YAML 头 1:1 机检同步）

| `zIndex` 区间 / 锚点 | Token 名称 | 归属层级 |
| :--- | :--- | :--- |
| `0f .. 2.5f` | `ContentBase` | 主 Tab 画布、列表项、页内局部阴影与 Hero 底层遮罩 (`0.8f / 0.9f / 2f`) |
| `24f .. 28f` | `SeriesInner` / `Subpage` | 系列弹窗内层 (`24f`)、全屏推进子页（最近阅读 / 追更 / 设置子页 / 导入页 `28f`）、阅读内注释 (`30f`) |
| `65f` | `OnlineDetail` | 根级在线作品详情页 (`65f`，位于统一模糊景深容器之上、底部 Dock 之下) |
| `65.5f` | `ReaderHeroBook` | 书封启动的阅读器 Hero 飞行层 (`65.5f`，高于详情页 `65f`、低于底部 Dock `66f`) |
| `66f` | `MainDock` | 根级主导航 Dock、统一 Mini-Dock 与 `SubpageBottomMiniDockHostOverlay` 子页提升小 Dock (`66f`) |
| `67.5f` | `FolderImport` | 文件夹批量导入纯书箱浮层 (`67.5f`，与系列弹窗统一并触发主 Dock 退避) |
| `68f` | `AnnotationZoom` | 标注页 App Store Today 一镜到底 Zoom 展开浮层 (`68f`) |
| `69f .. 69.8f` | `Popover` / `PopoverConfirm` / `PopoverPrompt` | 根级 `VitroPopoverOverlayHost` (`69f`)、确认/辅助顶层轻模态 (`69.5f / 69.8f`) |
| `70f` | `ReaderHeroAnnotation` | 标注卡片启动的阅读器 Hero 飞行层 (`70f`，高于标注 Zoom `68f` 与 Popover `69f`) |
| `72f` | `AudiobookMiniBar` | 全局听书悬浮迷你条 (`72f`) |
| `84f .. 85f` | `DetailSheet` / `RootModal` | 独立在线详情页托管 (`84f`)、`RootModalOverlayHost` 全局底部抽屉 (`85f`) |
| `88f` | `ReaderDetailOverlay` | 从阅读器内拉起的在线详情浮层 (`88f`，高于阅读器 `70f`) |
| `92f` | `AudiobookFullScreen` | 全屏听书播放器 (`92f`) |
| `98f / 999f` | `PerfHud` / `ThemeRevealPrewarm` | 渲染性能 FPS 浮窗 (`98f`)、主题圆环切换预热层 (`999f`) |

---

## 7. 红线与禁止事项（Do's and Don'ts）

### 必须做到（Do）
- **唯一 5 原语 + 统一预模糊**：所有液态玻璃控件一律复用 `ui/glass/` 5 原语（`LiquidGlassOrb`、`LiquidGlassCapsule` 含 `FusedGlassCapsule`、`LiquidGlassCard`、`LiquidGlassPopover` / `LiquidGlassSheet`、`LiquidGlassSegmentedDock` + `LiquidGlassToggle` / `LiquidGlassSlider` / `LiquidGlassStepper` / `LiquidGlassActivityIndicator`），且所有独立全屏子页必须提供 `SharedPreBlurredVitroBackdrop`（严禁清空 `LocalPreBlurredVitroBackdrops`）。
  - **小控件 iOS 26/27 统一规范**：开关 `LiquidGlassToggle` 采用 `63×28.dp` 统一 OKLCH 主题强调色（`resolveAppleSolidAccentFill`，与 §2.2 一屏一强调色铁律 1:1 一致）+ `37×24.dp` 零描边纯白胶囊滑丸（抬起 `58×38.dp` 零色散纯净光学水滴，无父 Backdrop 时垫 `TonalCard` 不透明底色，拖拽实时渐色 + 对称速度形变）；滑块 `LiquidGlassSlider` 默认统一 OKLCH 主题强调色（`resolveAppleSolidAccentFill`），支持 Glasmio `EndpointStretch` 端点双曲拉伸、`grabOffset` 点水滴零瞬移、`Initial` pass 防抢滚动与离散松手惯性投影；步进器统一使用 `LiquidGlassStepper`（`[ - | + ]` 融合胶囊，`92×32.dp` 标准 / `84×28.dp` 紧凑，支持长按加速连发）；全站加载指示器统一使用纯 Canvas 零重组 `LiquidGlassActivityIndicator`（8 瓣 `125ms` 离散步进苹果菊花，零 `Offscreen`/`DstIn`，全面替代 Material `CircularProgressIndicator`）。
- **代码 Token 驱动**：新建/改造 UI 参数直接引用 `SquartorDesignTokens`（禁止手填魔法字号、边距、分割线与 `zIndex`）。
- **零突变与可打断**：状态显隐全部走连续动画，骨架屏→内容强制交叉溶出，所有打开/退出转场支持快速重入打断且进场期禁用预测性返回。

### 绝对禁止（Don't — 含 `GlassArchitectureGuardrailTest` 自动守门）
- **视觉黑名单**：严禁蓝紫/青紫霓虹渐变、无意义发光圆球、装饰同心圆环/背景网格、黑金 VIP、黑底黄字按钮、孤立彩色图标底、低精度 `Canvas` 假拟物、**大框套小框**、**Glass-on-Glass**、MD3 surface tint 灰蒙混色、假专业装饰英文小字、封面常驻叠字、列表逐行重复相同操作按钮、玻璃控件外再画 `.border()`/`Stroke`。
- **弹窗与物理黑名单**：严禁新增 Material 居中 `AlertDialog` / 裸 `Dialog` / `ModalBottomSheet`、`backdrop = null` 或 `preferOpaqueIosSheet = true` 假灰底抽屉、脱离原位的 `AdjacentVertical` 玻璃菜单、收起落位二次抖动回弹、旧版 `.glassPressable` 灰底或 `isInteractive = true` 旧 `MotionStretch`；**严禁给任何可交互 L2 液态玻璃做「按压下陷缩小」（`scale < 1f`）反向反馈**。
- **架构隔离黑名单**：`ui/screens/` 与 `ui/reader/` 严禁直接引用 `io.github.itshedimisawi.vitro.*`、`com.kyant.backdrop.*`、玻璃 UI `RuntimeShader`（5 个媒体/氛围白名单文件除外）、手写 `dockRubberBand` 与 `androidx.compose.material.icons`（统一走 `SquartorIcons`）；全站源码严禁回流 `LocalPowerSaveMode`、`SurfaceMaterialMode`、`SettingsFastPropertyMorphOverlay` 或 `SettingsNestedChildMorphController`。

---

## 8. 动效物理、手势与触感反馈（Motion, Gestures & Haptics）

### 8.1 统一物理弹簧表（`SquartorMotion`）

| 档位 Token | 物理参数 (`dampingRatio`, `stiffness` / 曲线) | 典型场景 |
| :--- | :--- | :--- |
| `GlasmioPressPuff` | 尺寸自适应抬升（`44.dp` 球 `~1.24×`，长条 `16-12*((short-44)/116)`）· 攻 `damping 0.625, resp 0.262..0.314s` · 释 `damping 0.375..0.56, resp 0.40..0.36s` | 全部 L2 液态玻璃圆球 / 胶囊 / Dock 按压充水膨胀与松手回弹 |
| `GlasmioPressGlow` | 攻 `spring(1.0f, 3947.84f)` (`0.1s`) · 释 `spring(1.0f, 157.91f)` (`0.5s`, 半径 `1×→4×` 涟漪消散) | 单趟 AGSL 双层 `BigGlow + LittleGlow` 触点照明 |
| `GlasmioFirstFrameFling` | `rememberGlasmioFlingBehavior()`（动态采样 `display.refreshRate`，松手首帧即按 `playTime = dt + framePeriod` 推进样条，总距离与触边余速 100% 等价） | 书架、系列、发现、详情、搜索、追更、标注墙、设置与阅读器目录/插图/搜索主滚动列表 |
| `MicroPress` | `spring(0.62f, 460f)`（越界回弹 `420f`） | 2D 阻尼拖拽回弹、越界弹性回弹 |
| `SegmentedSwitch` | `spring(0.76–0.78f, 440f)` | 分类下划线滑移、分段胶囊切换、实体行按压缩放（`0.968f`） |
| `ListReorder` | `spring(0.86f, 420f)` + `fadeIn(200ms) / fadeOut(160ms)` | 全站统一 `LazyList/Grid` `animateItem` 重排与删除消失过渡 |
| `CurtainExpand / Collapse` | 展开 `spring(0.86f, 420f) + fadeIn(220ms)` · 收起 `spring(0.90f, 460f) + fadeOut(150ms)` | 简介/分卷折叠幕布、工具条切换、多选上下文图标显隐 |
| `SubpagePush / Pop` | 进 `spring(0.88f, 380f)` · 退 `spring(1.0f, 420f)`（取消回弹 `0.86f / 460f`） | 全屏子页横向 iOS Push（含最近阅读 / 追更 / 设置全二级页 / 导入页） |
| `HeroOpen / Close` | 开 `spring(0.96f, 230f)` · 关 `spring(0.96f, 280f, threshold = 0.0005f)` | 本地书籍与在线详情 Hero 封面飞行（临界无过冲，退场池同阈值） |

### 8.2 全站 6 类转场选型总表（何时必须一镜到底 vs 何时用 iOS Push）

| 交互场景 | 唯一指定转场 | 严禁做法 |
| :--- | :--- | :--- |
| **点击书封进阅读器 / 在线详情** | **Hero 封面飞行**（一镜到底，支持退场池 + 同步回收） | 禁起飞后异步换目标框、禁关闭阈值 `> 0.0005f` |
| **点击标注卡片展开全文/书内集** | **App Store Today Zoom**（一镜到底，`z=68f`，开 `1.0/440`，关/双连返回 `0.72/235` 顺向 GPU 惯性过冲 ~3.8% 零重排，文字/分割线零漂移） | 禁淡入淡出+缩放假冒一镜到底、禁撞墙原地急抖 |
| **点击顶栏/行内选项（`<= 7` 项）** | **Glasmio Grow Popover**（原位融合，`CoverAnchor`，列表内仅滑动选中胶囊无大光斑） | 禁脱离原位弹出、禁落位二次抖动、禁整面泛白手电筒光斑 |
| **表单编辑 / 长列表选择 / 确认 / 分类筛选** | **`LiquidGlassSheet`**（底部玻璃抽屉，阅读器大卡片走 `largeSheetMode` 单实体舒展圆球融胶囊） | 禁居中方框弹窗、禁不透明灰底假弹窗 |
| **主 Tab 正背面切换（在读↔发现、统计↔标注）** | **T1 竖向 Sheet Deck**（`rotationY = 0f`，正面退后 `0.95×` + 背面圆角拱顶） | 禁整页 3D 翻转、禁过渡期冻结 `rootPreBlur` |
| **所有二级全屏页（最近阅读 / 追更 / 搜索与搜索详情 / 导入 / 设置全部二级与深层子页）** | **`PredictiveBackSubpageHost` / `PredictiveBackHandler` 标准 iOS 横向 Push**（`-33%` 视差 + `36.dp` 边缘保留 + `ω=38` + 撤回必回弹 + 同步 `SideEffect` 返回兜底与退场飞行期返回吸收防穿透退应用） | 禁进场未落位就响应侧滑、禁取消侧滑卡死半空、禁因 `retainedChild` 退场尾帧致二级返回失灵、禁各页手写第二套卡片离屏形变 |

### 8.3 交互四态与触感反馈分级（Haptics）

| 交互态 / 场景 | 视觉反馈标准 | 触感等级（Haptics） |
| :--- | :--- | :--- |
| **Default** | 无额外底色与外框，静止色散 `0` | 无 |
| **Pressed / Dragging** | **全部可交互 L2 液态玻璃一律向外充水膨胀（严禁 `scale < 1f`）** + 单趟 AGSL `BigGlow+LittleGlow` + 2D 果冻微拖；主 Dock 外扩自然与右球融桥，轻点切页有明显膨胀脉冲；仅 L0/L1 实体行卡统一按压微缩 `0.968f` | `HapticFeedbackType.TextHandleMove`（轻触确认） |
| **Segmented / Tick Scrub** | 彩虹水滴随手抬起（`>= 0.22s`），跨槽弹性吸附，松手 0 色散 | `HapticFeedbackConstants.CLOCK_TICK` / `TextHandleMove` |
| **Selected / Long-Press Batch** | 实心主题勾选 / 主题字重 + 顶部 `已选 N 项` 胶囊 + `44.dp` 纯图标多选小 Dock | `HapticFeedbackType.LongPress`（进入多选） |
| **Disabled / Destructive** | 禁用态 `alpha = 0.38f`；危险按钮用语义红 + 二次确认 | 危险确认触发明显触感反馈 |

---

## 9. 交付前自检与按需扩展文档（Agent Checklist & Progressive Disclosure）

### 交付前 7 项强制验收清单
1. **焦点与层级**：单屏仅 1 主角 + 1 核心交互区，L0/L1/L2 材质严格分层、0 Glass-on-Glass？
2. **参数零漂移**：水平外墙 `16.dp`、字阶 `SquartorTypography` + 动态数字 `tnum`、分割线 `0.5.dp`、空态 `AppleEmptyStateView`、图标档位、`zIndex` 与弹簧均 1:1 来自本文与 `SquartorDesignTokens`？
3. **单趟 AGSL 全链路同源**：子页已挂载 `SharedPreBlurredVitroBackdrop`（未清空 `LocalPreBlurredVitroBackdrops`），无静态硬写发白 `tintOverride`，所有玻璃按压向外膨胀且无旧 `.glassPressable` 灰底或第二层 `.border()`？
4. **零背景/文字/阴影突变**：`.onGloballyPositioned` 位于按压缩放 `.graphicsLayer` 之前；用 `unclippedBoundsInRoot()`；Hero 关闭阈值 `<= 0.0005f`；冻结层 1:1 原生分辨率；骨架屏有 `160/240ms` 交叉溶出；带投影玻璃显隐含 `ModulateAlpha + unbounded`？
5. **零遮挡零硬切**：顶/底均已挂统一 Scroll Edge Veil；窄标题跑马灯挂 `AGSL_HORIZONTAL_SCROLL_EDGE_VEIL`；`topInset` 含 `displayCutout`；抽屉用 `IgnoringVisibility` insets？
6. **快速进出与预测性返回**：无点击冷却锁，退场池同步回收可中途反转，进场期 `backEnabled = false`（`>= 0.985f` 解锁），保留左右 `36.dp` 系统手势区，退出沉浸阅读器到子页也能正常恢复状态栏？
7. **反模式清零 & 守门全绿**：无居中 `AlertDialog`/`Dialog`/`ModalBottomSheet`、无 `preferOpaqueIosSheet = true`、无 3D 翻转化石、0 Kotlin 编译警告、`GlassArchitectureGuardrailTest` 全绿？

### 一层深度专题参考（按需查阅，不嵌套链接）
- **实机样张索引**：[docs/design-references/ios26/INDEX.md](docs/design-references/ios26/INDEX.md) — 11 张 Apple iOS 26 原生实机图 + 2 张 Squartor 基准图纯文本解剖。
- **玻璃光学、预模糊与 HWUI 防坑**：[docs/design-references/patterns/glass-and-hwui.md](docs/design-references/patterns/glass-and-hwui.md) — Glasmio 物理与 `BigGlow`、子页统一预模糊宿主、`Glasmio Grow` 4 条契约、视口阴影裁切、Scroll Edge 与 Android 16 HWUI 避坑。
- **转场引擎、预测性返回与 10 条零突变工程律**：[docs/design-references/patterns/motion-and-back.md](docs/design-references/patterns/motion-and-back.md) — T1 竖向 Sheet Deck、Hero 飞行池与同步回收、双引擎预测性返回、Today Zoom、以及全站 10 条零突变防回归铁律。
- **全站页面、设置页（方案 B）与阅读器/听书契约**：[docs/design-references/patterns/screens-and-reader.md](docs/design-references/patterns/screens-and-reader.md) — 在读 / 书架 / 发现 / 详情 / 统计与标注 / **设置页（方案 B）结构契约** / 导入 / 小说·漫画·PDF 阅读器 / 听书播放器。
