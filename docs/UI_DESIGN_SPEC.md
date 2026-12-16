# SQuartor UI 与交互设计规范（UI Design Spec）

本文档记录 SQuartor 的视觉、动效与交互红线。所有新功能与性能优化均须严格对照本规范执行，未经用户确认不得擅自降级视觉效果或偏离统一风格。

> **规范沉淀铁律（必读）**：凡用户在对话中明确要求「统一设计 / 统一成某处样式」的视觉、动效或交互组件，在完成代码改动的同时，**必须同步将该统一规范及标准代码/参数示范补充写入本文档**，确保后续会话自动遵守，无需用户反复提醒。
>
> **本地 iOS 26 实机视觉参考素材库**：已归档至 [docs/design-references/ios26/INDEX.md](design-references/ios26/INDEX.md)（11 张 iOS 26 原生实机参考图 + 2 张 Squartor 实机基准图）。日常开发优先查阅纯文本 `INDEX.md`，仅需像素级对齐单个组件时按需读取对应 1–2 张 `.webp`，避免无关图片膨胀会话上下文。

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
  - 书源设置中的漫画源与轻小说源统一采用单行 `60.dp` 列表项：左侧展示书源名 + 能力副标题与内联登录态（已登录显示 `6.dp` 翡翠绿点 `emeraldCol` + `已登录`，未登录显示 `· 未登录`），右侧统一为 `30.dp` `[···]` 圆形操作球 + `Ios27GlassToggle`；点击整行或 `[···]` 弹出 `VitroGlassPopoverMenu` 统一承接「登录账号 / 账号管理」「修改源地址 / 源设置」「移除书源」，严禁在书源行下方另起一行堆叠静态登录按钮。
- **居中封面光晕区（涉书操作适用）**：
  - 在顶栏下方居中展示书籍/系列封面缩略预览，底层叠加柔和主题色径向光晕（Radial Aura），封面带轻阴影与细描边；若支持更换封面，点击封面或下方轻胶囊即可直接调起系统选图并即时预览。
- **全宽圆角磨砂输入槽与主行动按钮**：
  - 输入槽与列表行在液态玻璃抽屉内部统一采用**实心高对比表面**（浅色 `#FFFFFF`、深色 `#1F2026 92%` / `#242428`），聚焦时浮现 `1.dp` 主题强调色描边；输入非空时右侧内置 `24.dp` 圆形 `[×]` 清空按钮。
  - 底部主行动按钮（如「标注为已读完」）统一采用与顶栏右侧「保存」按钮一致的**大块主题实色胶囊**（`palette.primary` 94%/90% + 纯白图标与文字 `Color.White`，高 `48.dp`），确保浅/深色液态玻璃上均清晰醒目。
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

## 3. 液态玻璃架构统一与动效防倒退红线

1. 底部导航 Dock、顶栏胶囊与悬浮抽屉在滑入/滑出过渡期间保持实时玻璃质感，不得在动画中途切换为不透明色块闪屏。
2. 开书/关书 Hero 封面过渡必须保持 Frame-0 目标框确定性与单调轨迹，冷开书不得被后台初始化阻塞动画或过早露白框。
3. 任何性能优化均须执行「帧率数据 + 真机深/浅色逐帧画面」双验收。
4. **全站液态玻璃统一收口（Phase B3 架构铁律）**：
   - 正式材质唯一收敛为实时 `Liquid Glass`（`minSdk = 33`，已彻底移除 `LocalPowerSaveMode` 系统省电降级与 `SurfaceMaterialMode` 多档材质分支；仅内部快速弹窗硬件贴图与 Robolectric 测试保留兼容兜底）。
   - `ui/screens/` 与 `ui/reader/` 业务代码严禁直接 import `io.github.itshedimisawi.vitro.*`、`com.kyant.backdrop.*` 或玻璃 UI `RuntimeShader`，也严禁手写 `dockRubberBand`、`if (useAgslLiquid) ... else if (useLiveVitro)` 分叉或自定义线性缩放弹窗；统一通过 `ui/glass/` 门面（`GlassSceneBackdrop` 等）与 5 个唯一对外原语构建：`LiquidGlassOrb`、`LiquidGlassCapsule`、`LiquidGlassCard`、`LiquidGlassPopover` / `LiquidGlassSheet`、`LiquidGlassSegmentedDock`（+ `LiquidGlassToggle` / `LiquidGlassSlider`）。
   - **光学与交互原子绑定**：所有悬浮液态玻璃圆球与胶囊（包括阅读器顶栏关闭球、搜索快跳胶囊、融合三键胶囊、书签球与底栏目录/书名/Aa/章节听书条）统一复用 `LiquidGlassOrb` / `LiquidGlassCapsule`，天然具备 `0%..100%` 单趟 AGSL 真折射、按压膨胀、2D 双曲阻尼拖拽回弹（`dampingRatio = 0.62f, stiffness = 460f`）、触控流光与实时偏移 `liveBoundsInRoot()` 弹窗交接。
   - **阅读器大卡片收起回弹保护**：`ReaderMorphingSheetHost` / `GlasmioLiquidMenuMorph` 的 `largeSheetMode` 独立低惯性收起阻尼必须长期保留，防止大面积面板收起时惯性过大发跳。

---

## 4. 弹出菜单与形变浮层统一展开/收起规范（Glasmio `Grow` 原位融合，严禁原地震一下）

凡由液态玻璃按钮、胶囊或底栏 Mini-Dock 触发的弹出菜单（`VitroGlassPopoverMenu`）与形变浮层（`VitroGlassMorphingPanel`），全应用统一采用 **Glasmio V2 `Grow` + `CoverAnchor` 双叶液态玻璃融合动效**，并严格遵守以下红线：

- **统一展开锚定模式**：液态玻璃胶囊/球触发的菜单必须使用 `placement = VitroPopoverPlacement.CoverAnchor` + `opening = LiquidGlassPopupOpening.Grow`，让菜单直接从触发胶囊本体原位液态膨胀生长、收起时顺滑融合回原胶囊；**严禁**对液态玻璃胶囊使用脱离原位的 `AdjacentVertical` 悬浮框或硬切换显隐。
- **零闪现原子交接与材质 1:1 一致**：
  - 触发源必须挂载在提供 `SharedPreBlurredVitroBackdrop`（`LocalPreBlurredVitroBackdrops`）的同级上下文中，确保菜单与触发源共同走单通道真折射 `SinglePassAgslPopoverGlassLayer`（禁止落入单盒 fallback 造成收起时 `openProgress = 0.08f` 突变）；
  - 展开首帧必须通过 `withFrameNanos { }` 延迟 1 帧再隐藏原生触发胶囊，同时通过实时 GPU `PopoverAnchorPortal` 把触发胶囊前景移交给浮层绘制，保证展开与收起全程 0 帧空白闪烁；
  - 若触发源叠加了特定磨砂面纱（如浅色 Mini-Dock 的 `cleanLightVeil`），必须通过 `anchorTintOverride` 传入与静止态 1:1 等价的复合材质参数，杜绝收起交接瞬间亮度与模糊度突变。
- **严禁落位“原地震一下”二次回弹（已彻底废除）**：Glasmio `Grow` 本身已具备自然的玻璃收口阻尼，**绝对禁止**在浮层收起落位后对触发按钮再追加二次缩放/位移回弹（严禁 `snapTo(0.84f..0.86f)`、`dampingRatio = 0.36f` 或 `initialVelocity = -1.35f / 1.6f` 等遗留“抖一下/震一下”逻辑）。
- **大面板低惯性收起曲线**：阅读器大尺寸形变面板（目录/搜索/插图/排版/书籍信息等）继续保留 `GlasmioLiquidMenuMorph` 的 `largeSheetMode` 独立低惯性阻尼曲线，不与小菜单混用高弹曲线。

---

## 5. 全应用统一视觉语言总纲（三级表面 × 材质跟背景走 × 单强调色克制）

SQuartor 的全站统一视觉语言由 **「一个视觉主角 + 一种克制强调色 + 三级表面层级（L0 / L1 / L2）」** 构成，兼顾 iOS 26 悬浮液态玻璃的通透折射感与纯净内容画布的清晰层级，**严禁传统 Android Material Design 大标题栏、原生居中 `Dialog` 方框或 MD3 surface tint 灰蒙混色**：

1. **三级表面层级与「材质跟背景走」原则（消除玻璃/实体割裂）**：
   - **L0 统一画布**：浅色保持 `#F5F5F7`（严禁擅自改纯白 `#FFFFFF` 导致浅色液态玻璃失重发灰）；深色采用温润炭墨 `#0C0C11`（避免死黑硬反差），顶部叠加克制主题色天幕渐变。
   - **深色玻璃材质与底部压暗红线**：深色顶栏胶囊与底部 Dock 使用微提亮深炭熏色玻璃（`#1E1E28` / `#1F1E2A`）配克制柔光边缘，**严禁**多层白边叠加成空心亮白线框；书架/在读/标注深色底部必须开启 9 段抖动暗幕压暗（`MainListBottomScrollEdgeFadeHost`），杜绝第 4 行亮书封透穿污染 Dock 图标可读性。
   - **书架开放画布发丝线栏与严格零模糊裁切红线**：书架页第二行去重双层胶囊，改为屏幕通宽 `0.8.dp` 极暗发丝线 + 居中 `2.2.dp` 弹簧主题色短下划线（与左上圆点、底栏激活色三处统一）；其下方滚动容器（网格/分页/列表）**严禁**叠加顶部模糊渐隐（`scrollEdgeVeil` top blur）或实心顶栏遮罩（会吃掉顶部氛围光），必须在 `overscroll` 位移之前直接用零 FBO `clipRect(top = hairlineYPx)` 紧贴发丝线干净裁切，保证静止与滑动全程 0 漏图、0 糊边。
   - **L1 Tonal 实体内容面**（纯色画布上的静态内容统一使用）：浅色纯白 `#FFFFFF`（`0.5.dp` `Color(0xFF10131C) 5.5%` 极细描边）；深色 `White 5.5%~6.5%` 叠加在 L0 画布上（统一组件为 `6%`）+ `0.5.dp` `White 6%~6.5%` 发丝描边。用于设置分组容器（`SettingsTonalGroupCard` / `SettingsTonalSection`）、详情页章节单元、标注 Bento 摘录卡等纯画布静态内容；**严禁往 L1 中性表面掺入强调色（MD3 surface tint）**，**严禁在 L1 内部嵌套第二层圆角底框（大框套小框）**。
   - **L2 实时液态玻璃层（`ios27GlassSurface` / `vitroInteractiveCard`）**：**材质跟背景走，不跟静态/动态角色走**——凡背后存在可折射内容（封面拼贴背景、模糊天幕、滚动内容流）的浮层与卡片，统一使用实时液态玻璃（包括全站顶栏、底部 Dock、底部抽屉、弹出菜单、以及在读页背后有书封拼贴的周统计卡与续读卡）；纯色静态画布上的配置卡片与空状态**严禁**强行套无折射对象的假玻璃。
2. **「一屏一主角 + 有形开放、无形装盒」构图原则**：
   - **视觉重心克制与留白铁律**：一屏只保留 **1 个视觉主角 + 1 个核心交互区**，严禁因担心界面“显得空”而堆砌冗余列表、装饰统计卡或多重心抢戏；剩余空间自然留白呼吸。
   - **有形内容开放铺陈**：书封网格/列表、漫画章节格、标注 Bento 摘录卡片自带实体几何形态，直接铺陈在 L0 开放画布上，通过留白、字重、缩进发丝线与统一圆角（封面/小格 `10.dp`、摘录卡 `18.dp`）建立秩序，严禁外包大框或在封面上常驻叠加黑底不透明来源角标或装饰文字。
   - **无形内容装盒收拢**：设置主页、二级设置子页中的纯文字/开关/选项行没有自身形态，严禁在开放画布上散铺，也严禁用 `weight()` 纵向拉满制造空心大砖；统一装进紧凑的 **`SettingsTonalSection` / `SettingsTonalGroupCard`（`22.dp` 圆角、行高 `56.dp`、行内水平边距 `16.dp`、组名 `13.sp` 次级色置于容器外上方）**，高度由内容自然撑开，剩余空间自然留白在底部。
   - **真实功能主角与禁止代码硬画拟物**：二级页仅在存在真实功能主角时放置顶部预览区（外观实景预览 / 存储用量大数字与用量条 / WebDAV 同步状态），无天然主角的页面（如听书）不硬造装饰性头卡；凡需呈现艺术插画、写实徽章或立体主体时，优先使用高质感透明/无边静态资源（如压缩 WebP/PNG）配合原生硬件层物理动效，**严禁用低精度 `Canvas` / SVG 渐变发光圆球或几何拼块硬画假拟物**。
3. **严格单强调色、高对比字阶、等宽数字与视觉黑名单（Anti-AI-Slop 红线）**：
   - **单强调色语义收敛**：一屏只取当前页视觉主角（书封 / 设置头图 / 背景）的单一低饱和强调色，且严格仅用于三类语义：**主操作按钮、选中指示（滑行下划线/选中态）、数据进度**。
   - **中性色零着色与 Ink 对比度**：主信息保持高对比清晰可读，次级信息维持清晰层次（约 `55%~65%` 对比度），严禁灰蒙蒙的低对比正文；所有非语义图标底统一使用纯中性底色（深色 `White 8%` / 浅色 `Black 5%` + 单色图标），数据语义色（如 WebDAV 连接态语义点、荧光划线 `3.dp` 左侧色条）不属于装饰。
   - **数字强制等宽对齐（`tnum`）**：全应用所有动态数字、百分比、阅读时长、页码、章节计数、存储容量与时间戳，均应启用 `fontFeatureSettings = "tnum"`，杜绝跳动与列错位。
   - **视觉黑名单（硬红线）**：
     - 严禁廉价蓝紫/青紫霓虹渐变、无意义发光圆球、装饰性同心圆环与背景微弱装饰网格；
     - 严禁黑金/米金「尊贵 VIP」配色、黑底黄字按钮、孤立彩色图标底、彩虹渐变条或装饰性彩点；
     - 严禁卡片套卡片（大框套小框）与 MD3 surface tint 灰蒙混色；
     - 讨论与落地方案时使用精确的真实设计流派与具体色值/参数（如 Apple iOS 26 液态玻璃、Apple 纯白画廊层级、Dieter Rams / Braun 极简工业克制感），禁止以空泛形容词替代约束。
4. **统一顶栏原位液态形变、胶囊副标题按需出现 & 版本号唯一留存**：
   - 所有主 Tab 页面及其 3D 翻转背面（`在读 ↔ 搜漫`、`统计 ↔ 标注`）必须共用顶部常驻液态玻璃 `SharedTopChromeBar`（左侧 `44.dp` 胶囊 + 右侧 `44.dp` 功能球/胶囊），翻转时原位丝滑形变文字与图标，**严禁**在翻转背面自绘 MD 大标题栏。
   - **胶囊副标题按需出现**：仅在副标题携带真实信息量时展示 `[ • 标题 | 副标题 ]`（如标注页有数据时 `• 标注 | N 条 · M 本书`）；无内容或冗余重复时直接隐去分隔线与副标题，收束为纯净 `[ • 标题 ]`。
   - **设置主页版本号唯一留存约定**：版本号全页仅保留在设置页顶栏左胶囊（`• 设置 | vX.Y.Z`）这一处；顶部晶透头图仅保留 `SQuartor` 品牌字标作为艺术封面，页脚居中呈现轻文字 `关于 SQuartor · 检查更新 ›`（最小点击高度 `44.dp`，不重复版本号）。
5. **统一底部悬浮抽屉与连续状态过渡（禁止原生 `Dialog`）**：
   - 所有书籍/漫画详情、书源配置、账号登录与确认弹窗，统一采用 `InWindowVitroBottomSheet`（`30.dp` 圆角、`36.dp × 5.dp` 抓手条、三段式顶栏），彻底杜绝 Android MD 居中对话框。
   - 书架九宫格、列表视图与系列展开页中的阅读进度条宽度、出现/消失以及「未读 / 已读 XX% / 已读完」文案变化，均须使用弹簧/淡入淡出过渡，禁止无动画瞬变。
6. **克制精简文案、清零「假专业小字」与单页零重复冗余元素**：
   - **清理假专业小字专检**：每次页面初稿完成后必须专门清扫一遍视觉噪音——删净装饰性英文小字（如无实际用途的 `SYSTEM CONFIG` / 编造编号 / 技术参数标签）、冗余括号注解（如 `加入书架（可多选）` 应直接写 `加入书架`）、冗长教学提示语与多余模块副标题；书封与艺术头图上严禁叠印无关文字。
   - 在整行可直接点击交互的列表页（如「最近阅读」、书架列表、书源列表、在线发现列表等）中，**严禁在每一行右侧重复堆叠相同的常规操作按钮**（如逐行放置 `继续`、`阅读`、`查看`、`登录` 等无差异胶囊按钮），避免同一页面充斥重复视觉噪音；常态行尾应保持洁净留白让标题与进度信息充分舒展，仅对具有差异化动态信息的状态徽标（如追更页的新更话数 `+N 话`）或多选态选择框予以展示。

---

## 6. 列表越界回弹、下拉文字惯性与顶栏二级胶囊统一规范

1. **全应用列表/网格统一 `tanh` 阻尼拉动回弹（严禁使用 Android 原生拉伸）**：
   - 书架页、漫画探索/搜索页等主滚动列表与网格，统一使用与书架页一致的 `tanh` 阻尼位移回弹（`maxPullDp = 36.dp`，松手以 `spring(dampingRatio = 0.62f, stiffness = 420f)` 回弹归位），**禁止**使用系统默认的 `rememberPlatformOverscrollFactory()` 拉伸形变。
2. **文本/胶囊触发型下拉菜单收口零抖动规范（遵守 §4 Glasmio `Grow` 原位平滑落位）**：
   - 凡点击文字/胶囊锚点展开 `VitroGlassPopoverMenu` 或 `VitroGlassMorphingPanel`（如设置页下拉选项、在线发现页「分类 / 第 X 页」、追更页「全部书源」等），展开与收起全程交由 Glasmio V2 `Grow` 连续双叶融合完成；
   - 收起交接回原生触发控件时必须保持静态 1.0 倍几何与 1:1 光学材质平滑衔接，**严禁**再触发任何落位缩放/位移抖动回弹（`snapTo(0.84f..0.95f)`、`initialVelocity = -1.35f` 等均已废除）。
3. **顶栏二级胶囊纯净玻璃与投影完整一致性**：
   - `SharedSecondaryMorphCapsule`（漫画翻页栏 / 书架状态筛选栏）与顶栏左右胶囊统一采用无额外灰底的纯净 `Ios27GlassVariant.Chrome` 液态玻璃，不在深/浅色下叠加浑浊灰底 `tintOverride`。
   - 切页与常态下必须保持 `CompositingStrategy.ModulateAlpha`，严禁因 `alpha < 1f` 触发 `Auto` 离屏裁剪把外圈投影切掉，且严禁在 3D 翻转途中置 `suspendVitroBlur = true`。
   - **深色模式底部 Dock 氛围光一致性**：全站深色底部氛围光统一克制在 `peakAlpha = 0.085f`；设置页底部光必须跟随设置页自身 `accentColor`（樱花粉），禁止串用全局书封主色；Tab 0 切页滑动层 `waterfallSlideLayer` 在深色下裁切至 `0.68h`（瀑布流溶散线之上），防止实心黑底遮挡常驻底部氛围光引发落位骤亮。
4. **开放画布无框分类条 / 横向分段轨与章节区间轨统一规范（严禁静态硬切与胶囊套框）**：
   - 应用内所有开放画布分类条、双页签栏与横向分段/区间标签轨（包括漫画详情页「章节目录 / 吐槽」双页签与章节区间轨、追更更新页书源分类条「全部 / Komiic / 禁漫天堂 / …」、阅读器章节目录弹窗区间轨 `01–49 / 50–98 / …` 及所有同类分类标签），**严禁**外包圆角灰底/双层玻璃大框、使用静态布尔显隐下划线或无动画硬切内容；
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
   - **液态玻璃大列表与表单浮层「Apple iOS 26 无描边 Inset Grouped」铁律（对齐 `InWindowVitroBottomSheet` 与 Apple iOS 26 `Form`/`List` + `.scrollContentBackground(.hidden)`）**：
     - **外层玻璃与背景反差**：外层容器保留通透实时液态玻璃（浅色微凉银透底 `#E3E5ED` → 100% 实心收敛至 Apple `systemGroupedBackground` `#F2F2F7`；深色深邃墨透底 `#13141B`），大浮层展开时底层叠加柔和压暗幕布（浅色 `Black 14%` / 深色 `Black 30%`；排版滑块拖动实时预览期间自动淡出至 `0%`），确保哪怕背后是纯白阅读纸张，外层玻璃也能自然托起纯白卡片；
     - **内部全套「无描边」实心分组表面**：
       - **严禁**把列表项逐行包成一排排带灰色/棕色描边的零碎方框；**严禁**给 `[×]`/`[‹]`/`[-]`/`[+]`、开关行、翻页瓷砖或导航行套硬边框；
       - 浅色常规卡片/行/圆球：纯白 `#FFFFFF`（`alpha = 1f`，**0 描边**）；深色：`#25252A`（圆球 `#2C2C32`，**0 描边**）；
       - 同组多行内容（如阅读器目录、按章归组的搜索结果、`版式精调 + 文本与交互` 导航组）合并为**整块无描边 Inset Grouped 大圆角卡片（`18.dp~20.dp`）**，行间仅以 `0.5.dp` 内缩发丝线分隔（`Black 6.5%` / `White 8%`），组与组之间与四周留白透出外层液态玻璃；
       - **阅读目录实机对标（Apple Books iOS 26）与防穿帮铁律**：多卷/可折叠目录统一收容在**一整张连续 Inset Grouped 卡片**内（严禁把折叠后的每卷拆成彼此分离的圆角白胶囊）；可折叠卷头与子章节幕布包裹在同一个圆角裁切容器内，展开/收起采用纯实心卡片高度展开（**严禁**对白色卡片底色叠加 `fadeIn/fadeOut` 透明淡化，也严禁在幕布尚为 0px 时抢先插入 `tailChildren` 导致后段章节穿插闪现）；白色 Inset Grouped 列表的静止当前项**保持纯白卡面与正常细分割线**，以**主题色 SemiBold 标题 + 主题色微点 / 右侧 `✓` 勾选**标识（严禁用一整条全宽直角彩色色带拦腰切断纯白卡片，全宽灰底仅用于瞬时按压态 `glassPressable(scaleOnPress = false)`）；带固定顶栏的表单二级页（如阅读设置 `版式精调 / 文本与交互`）严禁在底部控件上叠加 `ScrollEdgeTokens.SheetBottom` 渐进模糊遮挡末行滑块或引发切页后延迟闪现；
       - 分段控件轨道采用 Apple `quaternarySystemFill`（浅色 `Color(0x1F767680)` / 深色 `Color(0x3D767680)`，**0 外描边**）配纯白轻影滑块；
       - 选中态通过**无描边不透明柔和主题底色** `solidAccentCard(accent)`（浅色 `lerp(#FFFFFF, accent, 12%)` / 深色 `lerp(#25252A, accent, 24%)`）+ 主题色图标/文字区分（仅多选胶囊标签或聚焦态输入框例外）。
   - **阅读器顶栏搜索态图标克制约定与全屏浮层跳转收起锚点铁律**：
     - 阅读器右上角三联液态玻璃胶囊内的搜索按钮在处于搜索会话态时，**仅将搜索图标变色为主题强调色**，严禁额外叠加圆形按钮底色块；
     - 凡顶部胶囊展开的浮层（搜索 / 插图 / 漫画章节目录）在点击跳转直接收起至纯阅读态（`ReaderOverlayState.None`）时，顶栏必须保持挂载直到浮层完整落位回静止态顶部胶囊后再滑出屏幕，同时冻结退出期 `onCapsulePlaced` 坐标回写并抑制侧边圆球与底栏闪现，严禁浮层追随离屏胶囊飘出屏幕上边界；
     - **阅读器内小气泡浮层（注释 `ReaderFootnoteGlassPopup`、划词标注 `ReaderSelectionToolbarOverlay`）与排版滑块透视铁律**：
       - 注释气泡与划词标注浮层必须统一接入 `rememberLiquidGlassPopupDriver(Grow)` + `SinglePassAgslPopoverGlassLayer`（API 33+ 单层真折射，严禁 `ios27GlassSurface(ReaderSheet, disableAcrossBlur)` 再叠 `postVitroVeilAlpha` 产生双层外框与飞行期硬关模糊穿底），支持 2D `tanh` 橡皮筋微拖、手指高光、拖离关闭与落地回弹；其中注释气泡展开时**页面不变暗**（零暗化幕布，仅保留透明点击外部关闭层）；
       - 划词标注 `panelMode` 严禁以 `existingAnnotation?.id` 作为 `remember` 键（否则首次点「● 划线」写入标注后下一帧会被重置回紧凑条）；样式色珠条顶行仅保留 `‹` 返回球 + 3 颗独立纯图标无文字线型胶囊（风格同插图页 `全部/彩页/插图`，无灰轨道包框、不重复放「想法」按钮）+ 删除球，底行 5 颗莫兰迪色珠标签统一 2 字精简（`金句 / 共鸣 / 伏笔 / 喜爱 / 存疑`）；
       - 书籍系列弹窗顶栏常态仅保留 **`···`（液态玻璃更多菜单，收纳视图切换/排序/批量选择/重命名）+ `×`** 两颗圆钮；系列弹窗内所有 `VitroGlassPopoverMenu`（顶栏 `···` 与单卷 `···`）必须经由系列复合画布的 `SharedPreBlurredVitroBackdrop`（`bakeFromLayer` + `LocalPreBlurredVitroBackdrops`）走单通道 `SinglePassAgslPopoverGlassLayer`（严格遵守 Apple iOS 26 实时高斯模糊，严禁落入无模糊单盒 fallback）；对于此类非实时液态玻璃触发源（实体圆钮或无底框三点图标），须与 `SettingsPickerRow` 1:1 对齐：传入与静止态完全一致的 `anchorContent`、完整按钮外框 `anchorBoundsInRoot`、`anchorCornerDp = 16.dp` 与 `tintOverride = Color.Unspecified`，并由 `onOrbVisibilityChanged` 直接控制整块静止触发按钮的 `alpha`（收起时玻璃壳顺 `openProgress` 柔和融散，同时 `anchorContent` 零像素位移回落归位，杜绝冻结圆底、针尖坍缩与光面突变）；每本分卷在网格封面下方「已读完」状态行右侧与列表行尾均放置无背景纯 `···` 图标按钮（`Icons.Rounded.MoreHoriz`），点击原位展开仅含单卷 3 项（`编辑信息 / 从头阅读 / 移出系列`，不放多选入口）的液态玻璃菜单，长按单卷与书架主网格一致直接进入批量选择；批量选择态顶栏仅留 `全选` + `完成`、底部改为卡片内悬浮圆角胶囊条；系列打开/收起采用灵动 Q 弹弹簧并支持顶栏微拖/下拉关闭；
       - 阅读版式拖动排版滑块进入实时预览时，`sheetGhostAlphaProvider` 仅淡出外层玻璃壳/阴影/压暗幕布与底栏，严禁乘到内容容器整体 `alpha` 上把当前正在拖动的滑块和进度条一并藏没。
7. **顶栏液态玻璃胶囊与独立悬浮球标准交互及防投影裁切规范（严禁自造非标控件）**：
   - **强制复用标准顶栏交互修饰符**：`SharedTopChromeBar` 内的所有顶栏液态玻璃胶囊与独立圆形悬浮球（左侧标题胶囊、单源搜索钻取独立 `[ ‹ ]` 返回球、右侧功能胶囊），**严禁**私自用 `.glassPressable(...)` 或普通 `.clickable(...)` 替代；必须统一挂载 `Modifier.sharedTopRightCapsuleInteractive(maxPullDp = 24.dp, pressScaleTarget = 1.06f, ...)` 且严格置于 `.ios27GlassSurface(...)` **之前**，保证全站顶栏控件具备 100% 一致的 2D 橡皮筋阻尼拖拽（`24.dp`）、弹簧回弹、按压微放大（`1.06f`）与手指高光（`vitroFingerSpotlight`）。
   - **纯展示态胶囊必须保留拖拽手感（`enabled = true` + `clickEnabled = false`）**：当顶栏标题胶囊处于不可点击的纯展示态（如设置页、全源搜索页、单源搜索详情页）时，**严禁**传入 `enabled = false`（会把 2D 橡皮筋拖拽与手指高光一并禁掉）；必须保持 `enabled = true` 并设 `clickEnabled = false`，仅关闭点击回调、震动反馈与无障碍按钮语义，完整保留果冻拖拽物理手感。
   - **严禁对带外投影的液态玻璃胶囊/圆球使用 `AnimatedVisibility(fadeIn/fadeOut)` 或矩形 `clip = true`**：`AnimatedVisibility` 的 `expand*`/`shrink*` 默认 `clip = true` 会裁切外投影，更隐蔽的是其内置 `fadeIn`/`fadeOut` 使用默认 **`CompositingStrategy.Auto`** 的 `graphicsLayer(alpha < 1f)`，在 Android HWUI 下会为子树分配严格按布局框裁切的矩形离屏 FBO，导致动画全程出现灰色直角方块阴影、最后一帧 `alpha == 1f` 时突然弹回正常；凡带外投影的液态玻璃胶囊/圆球显隐过渡，必须改用 `animateFloatAsState` 驱动占位宽度与 `wrapContentSize(unbounded = true)`，并在 `graphicsLayer` 上**显式指定 `compositingStrategy = CompositingStrategy.ModulateAlpha`**（配合同步过渡 `shadowScale`）。
   - **二级全屏页顶栏左上角规范**：「单源搜索详情」等需标明来源的二级钻取页采用**左侧 `44×44.dp` 独立正圆液态玻璃返回球 `[ ‹ ]` + `8.dp` 间距 + 右侧纯展示标题胶囊**；「最近阅读」「追更」等由内容分组头即可自明身份的页面顶栏左上角**仅保留独立 `44×44.dp` 圆形返回球 `[ ‹ ]`**（去掉多余标题胶囊）；其中「最近阅读」卡片仅展示封面与书名（不展示阅读进度条与百分比），「追更」页在阅读返回主题色变化时须等待浮层退去后执行 `520ms` `animateColorAsState` 主题强调色平滑过渡，严禁瞬跳突变。
   - **底部双胶囊小 Dock 整体严格水平居中红线**：当 `StandaloneFloatingSegmentedMiniDock`（内置 `MINI_DOCK_OVERFLOW_PAD = 18.dp` 液滴溢出留白）与其他液态玻璃胶囊并排组成底部悬浮组时，**严禁**直接放进居中 `Row`（会导致左侧多出 `18.dp` 隐形留白、整体右偏且中间间距虚胖）；必须用 `Box(Modifier.width(visualPillWidth).height(MINI_DOCK_HEIGHT))` 包裹并给 `StandaloneFloatingSegmentedMiniDock` 传入 `Modifier.wrapContentSize(unbounded = true)`，确保组合体距屏幕左右边距严格相等、间距精准为 `8.dp`。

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
- **动画期性能优化与暗色边角防闪白红线**：开合动画期间暂停实时 Vitro 离屏玻璃重录，网络/解析延后到弹簧接近落位后执行，禁止在形变卡片外缘叠加白色线框描边；详情页解除物理 R 角裁切的阈值必须与 `MainHeroUnifiedBlurFreezeContainer` 隐藏底层的 `HeroMotionSpec.FULLY_EXPANDED_THRESHOLD`（`0.998f`）严格一致（严禁详情页晚于底层用 `0.9995f` 解除裁切导致深色模式下四角透出系统浅色 `windowBackground` 闪白），且 `MainSystemBarsAndThemeController` 同步将 `window.decorView` 背景色对齐当前深/浅主题画布色。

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
  - **严禁在每一行右侧重复堆叠相同动作按钮（如逐行放置 `继续` 胶囊）**：整行点击已直达阅读/详情，常态行尾保持洁净留白（或克制右箭头 `›`）；仅对具有**差异化动态信息**的高优先状态徽标（如追更页新更话数 `+N 话`）或多选态选择框予以展示；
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
  - **统一翻页与悬浮右球翻页规范**：分页切换模式下（九宫格、列表视图、无封面轻小说列表）每一屏均为纯内容铺陈（分别按 `9k`、`3k`、`k × rowsPerPage` 整页对齐），**严禁**在内容网格或列表底部插入占位的「下一页」假书封卡或独立文字胶囊；滑至当前远程页的最后一屏且存在下一页时，底部小 Dock 栏（`[ ⊞ 分类 | 第 N 页 ↕ ]`）右侧以单通道 AGSL 液态融合浮现一枚 `44.dp` 圆形液态玻璃右箭头球 `[ › ]`（间距 `8.dp`），同时整行按 `-26.dp × reveal` 向左平滑平移，确保小 Dock 栏与右球组合在每一帧都严格水平居中；加载态复用 `OnlineComicGridCardSkeleton` / `OnlineComicListRowSkeleton`；顶部复用 `topFadeOverlayBrush` 滚动渐隐遮罩；
  - **统一顶栏下拉与三槽胶囊**：左上角 `[ • 轻小说 | <当前源> ⌄ ]` 仅列出当前模式已启用书源（漫画/轻小说切换统一归右上角模式按钮）；第二行统一复用 `SharedSecondaryMorphCapsule` 三槽液态玻璃胶囊（`⊞ <分类> ⌄ | 第 N 页 ⌄ | 下一页 ›`），分类展开面板与漫画页 `OnlineComicCategoryMorphPanelContent` 1:1 对齐：顶行直接承接无框下划线分组标签（横向安全 AGSL `horizontalScrollEdgeBlurFade`，严禁 `Offscreen + DstIn`），下方采用自适应 `FlowRow` 纯文字无框 `CircleShape` 胶囊（仅选中态显示浅色胶囊底与 `0.9.dp` 主题描边，未选中态严禁堆叠深灰矩形方框）+ `shelfTanhVerticalOverscroll`（带手势取消安全回弹）+ §7 `unifiedScrollEdgeBlurFade`。
  - **在读顶栏右上角合并胶囊规范**：`Tab 0` 正面右上角采用与书架 1:1 统一的纯图标液态玻璃胶囊，启用任一在线扩展时为 3 图标 `[ 追更 | WebDAV 同步 | 昼夜切换 ]`（未启用在线扩展时收敛为 2 图标 `[ WebDAV 同步 | 昼夜切换 ]`），追更有新更时在图标右上角叠加 `5.5.dp` 主题色微点，WebDAV 同步中平滑形变为 `17.dp` 圆头转圈进度条。
  - **详情页实时书库同步红线**：在线详情页（`OnlineComicDetailPage.kt`）严禁仅读取被后台冻结的 Tab 0 快照，必须直接读取 `liveLibraryBooksState` 与未提交章节覆盖层 `pendingChapterIndexByBookId`，并同步最新拉取章节回 tracked `BookEntry`，保证「继续阅读」与章节高亮实时一致。

### 10.2 全屏详情页（唯一宿主：`OnlineComicDetailPage.kt`）
- **严禁另写独立详情页文件**：在线轻小说与在线漫画必须共用同一个 `OnlineComicDetailFullScreenHost` / `OnlineComicDetailFullScreenContent`（挂载在根级 `MainOnlineComicDetailSlot`，`zIndex = 65f`，完全覆盖顶栏与底栏 Dock）：
  - **上半区与悬浮控件 100% 原样复用**：左上角 `44.dp` 返回球必须使用 `OnlineComicDetailPage.kt` 的 `.vitroInteractiveCard(shape = CircleShape, variant = Ios27GlassVariant.Chrome, tintOverride = topOrbTint, showFloatingCapsuleChrome = true, maxPullDp = 14.dp, pressScaleTarget = 1.12f)` 且严格位于 `detailBackdrop` 同级兄弟层（杜绝 §6.5 自引用环与泛紫/灰球异常）；同时原样复用封面实景模糊头图（`OnlineComicBlurredHeaderCache`）、吸顶液态玻璃标题胶囊、左下角回顶球、居中 `138.dp × 0.71`（`16.dp` 圆角）封面、标题/元信息、羽化标签行、左 `48.dp` 圆形 `[🔖]` 书签球（复用 `OnlineComicMultiShelfSheet`）+ 右通栏 `48.dp` 主题色主按钮、开放画布折叠简介，以及全套 Hero 开合/半分辨率冻结帧/平行退场飞行池；
  - **仅按内容形态差异化下半区目录与吐槽区**：
    - **苹果 HIG 外墙自然流（`OnlineDetailLowerTabHeader` + `OnlineDetailChapterFilterControls`）**：严禁把导航/筛选强行拉肥塞进 3 列内容网格居中对齐；遵循「守左右 `20.dp` 外墙、内部自然字宽呼吸、组内靠紧组间拉开」原则：
      - 顶行：`章节目录` + `22.dp` 间距 + `吐槽`（轻小说为 `评论`，**不堆叠冗余数字角标**）紧贴 `20.dp` 左墙起跑，`⇅ 正序/倒序` 保持紧凑自然宽度紧贴 `20.dp` 右墙；整区仅在顶行发丝底线上保留**唯一一条**主题色下划线，随 `章节目录 ↔ 吐槽` 连续手势 1:1 跟手滑移；
      - 漫画模式分组行（多分组时展示）：`单行本` / `连载话` 为紧贴 `20.dp` 左墙的自然宽度无描边柔底胶囊（**严禁大框套小框**），选中态给主题色柔底、未选中态轻柔浅底；
      - 漫画模式区间行（多区间时展示）：按每 2 个区间成对居中对齐下方单个章节列宽（`colW`，配 `12.dp` 对内间距与 `9.dp` 列间距），**字号与下方章节卡片数字严格统一为 `12.5.sp`**，纯文字主题色加粗高亮、无胶囊底框、无下拉展开、无第二条下划线；
      - **连续跟手横滑切换**：`章节目录 ↔ 吐槽/评论` 必须采用手指 1:1 连续跟手双屏平移（支持手指停留在中途同时展示左右两页、带方向锁不抢占纵向列表与横向区间滚动、松手按位移与速度弹簧吸附，且轻推即预加载吐槽首屏）；
    - 吐槽/评论区排版（`OnlineComicCommentRowItem`）：采用**无表格横线的轻量微浮对话气泡 + 紧凑双行作者头**——左侧 `36.dp` 圆形头像固定 `start = 24.dp`（圆心 `x = 42.dp`，与上下 `44.dp` 返回/回顶悬浮球严格同轴），右侧列起于 `70.dp`（完全避让 `64.dp` 悬浮球右缘）；顶部紧贴两行头信息（`13.5.sp` 次级色用户名 + 规范化日期 `YYYY-MM-DD`，填满头像高度），下方 `6.dp` 承接无描边柔底气泡（浅色 `Black 3.8%` / 深色 `White 5.8%`，`RoundedCornerShape(5.dp, 15.dp, 15.dp, 15.dp)`，短评自适应收紧、带引用回复时铺满宽度），正文为 `14.8.sp` 主字色（`lineHeight = 22.sp`）居视觉主角，评论间以留白自然分组、不画满屏横线；
    - 轻小说模式：沿用同一条 `章节目录` 发丝下划线头栏与 `⇅ 正序/倒序` 胶囊，下方采用**无框单列折叠分卷列表**（**所有卷/分段默认收起**，点卷头展开完整章节标题单列行，严禁外包灰框或卡片边框）。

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

---

## 12. 视觉效果图与 UI 交付前五项自检红线（Visual Self-Audit）

凡产出 HTML/SVG 视觉对比方案（须先实际渲染读图确认后再交付用户）或复核用户提供的真机截图/录屏帧（真机仍严格遵守 `AGENTS.md §4` 默认静默覆装、不主动操作手机的纪律），交付前必须逐条完成以下 **5 项硬性核查**，任一项不通过即原地修正：

1. **视觉焦点与呼吸感**：单屏是否仅保留 **1 个视觉主角 + 1 个核心交互区**（无超过 2 个互相抢戏的重心），留白是否舒展、无强行塞满感？
2. **零遮挡、零裁切与零边界穿帮**：是否存在动态元素遮挡顶栏/底栏、氛围光断层边界线、文字异常换行挤压、按钮/圆角投影裁切或透明层白边/黑块？
3. **视觉黑名单与去噪复核**：是否残留任何 §5.3 黑名单元素（蓝紫霓虹、孤立彩底、大框套小框、代码硬画假拟物）、§5.6 假专业小字、封面叠字或逐行重复按钮？
4. **排版对齐与深浅双色对比度**：所有数字/百分比/时长/容量是否启用 `tnum` 等宽对齐，左右 `20.dp` 外墙与同轴控件（如 `44.dp` 悬浮球与头像）是否严格对齐，深浅双色下主/次文字对比度是否清晰无灰蒙？
5. **交互态矩阵与跨组件联动**：核心控件是否完整具备默认态（Default）、阻尼按压/拖拽态（Active，非敷衍静态变暗）与选中/空态（Selected / Empty），且跨页/跨层状态（如书架、详情、阅读器、顶栏胶囊）实时同步无硬切闪现？
