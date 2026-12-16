# iOS 26 Liquid Glass & Apple Books 实机视觉参考素材库索引

> **上下文防膨胀使用铁律（Text-First）**：
> 1. 日常设计对齐与代码评审**优先阅读本纯文本索引**与 [UI_DESIGN_SPEC.md](../../UI_DESIGN_SPEC.md)，无需把整库图片加载到主会话上下文。
> 2. 仅在对单个组件做像素级对齐时，按下方「组件映射表」按需 `read_file` **1–2 张**目标 `.webp`；若需批量核查多张图，委派只读子代理看图并返回纯文本结论。
> 3. 所有图片均经过实机画面内容核验并压缩为 Retina 级 `.webp`（全库 13 张合计约 695 KB）。

---

## 1. 按 Squartor 组件快速查图

| Squartor 对应场景 | 首选参考图 | 核心视觉铁律（纯文本速查） |
| :--- | :--- | :--- |
| **阅读设置 / 版式浮层（半高液态玻璃）** | `01-sheet-form-partial-light-dark.webp`<br>`03-sheet-form-subpage-light-dark.webp` | 外层为通透实时折射液态玻璃 + 抓手条 + 顶角圆钮（`×` / `✓` / `<` 对称）；内部控件统一为**0 描边实心白卡 `#FFFFFF`（浅色）/ `#25252A`~`#2C2C2E`（深色）**，严禁透明卡片叠玻璃，二级页底部严禁额外糊幕遮挡末行控件。 |
| **全高表单 / 设置主页 / 展开态大 Sheet** | `02-sheet-form-full-light-dark.webp`<br>`05-sheet-detents-partial-vs-full-light.webp` | 展开至全高 `.large` 时从半高折射玻璃收敛为纯净分组底色（浅色 `#F2F2F7` / 深色 `#1C1C1E`），保留顶部父页面露边层次与无描边实心分组卡。 |
| **多行分组列表 / 选项 Picker / 阅读目录** | `04-sheet-form-picker-dark.webp`<br>`07-tabbar-search-books-dark.webp` | 同组多行合并进**一整张 0 外描边 Inset Grouped 圆角卡片**，行间仅以细内缩发丝线分隔；选中项用尾部主题色 `✓` 勾选（或主题色字重），严禁逐行拆碎描边方框或拦腰全宽色带。 |
| **注释气泡 / 词典 / 轻量阅读小浮层** | `06-sheet-close-orb-dark.webp` | 简洁低高度深色液态玻璃浮层，右上角半透圆底 `×` 球，正文直接铺陈在清晰玻璃表面上，不套多余内框。 |
| **顶部 `···` 菜单 / 分卷菜单 / 设置下拉 Popover** | `08-toolbar-overflow-popover-dark.webp` | 紧凑高磨砂液态玻璃弹出菜单，边缘仅柔和光学高光、无粗硬描边，项间简洁分隔，从锚点原位融合展开/收起。 |
| **底部悬浮液态玻璃 Dock + 独立搜索球（深色）** | `09-apple-games-floating-dock-dark.webp`<br>`07-tabbar-search-books-dark.webp` | 底部 3–4 槽主胶囊 Dock + 右侧独立正圆搜索球悬浮在彩色封面网格/列表上方，激活项为胶囊内嵌微透高亮胶囊，实时折射下层滚动内容。 |
| **底部悬浮液态玻璃 Dock / 悬浮搜索栏（浅色）** | `11-apple-phone-unified-dock-light.webp`<br>`10-apple-maps-glass-sheet-light.webp` | 浅色高通透折射玻璃胶囊配柔和投影与胶囊内激活胶囊；顶栏操作按钮（如 `Edit` / 筛选球）与底栏同源圆润玻璃造型。 |
| **Squartor 既有高质感基准浮层（移动书架 / 编辑信息）** | `squartor-01-move-shelf-light.webp`<br>`squartor-02-book-meta-edit-light.webp` | 实机已验收的 Squartor 本地实现基准：柔和磨砂外玻璃 + 0 描边纯白输入卡/操作行 + 右上实心主色白字 `保存` 胶囊。 |

---

## 2. 逐图视觉解剖档案

### A. Apple / SwiftUI iOS 26 原生实机图（11 张）

1. **`01-sheet-form-partial-light-dark.webp`**（1264×976 · Light+Dark · 来源：`nilcoalescing.com`）
   - **画面内容**：半高 Liquid Glass `Form` 表单（浅色 / 深色双屏对照）。
   - **关键细节**：顶部抓手条、居中标题、右上角圆形确认球；内部单行 Inset Grouped 胶囊卡片采用 **0 描边高对比纯白/深灰实心底**，与外层实时折射玻璃自然拉出层级；说明文字位于卡片外下方（次级灰）。
2. **`02-sheet-form-full-light-dark.webp`**（1264×976 · Light+Dark · 来源：`nilcoalescing.com`）
   - **画面内容**：同一表单拉至 `.large` 全高态（浅色 / 深色双屏对照）。
   - **关键细节**：背景过渡为纯净分组画布（`#F2F2F7` / `#1C1C1E`），顶部保留下层页面露角景深，右上确认球呈实心微浮圆球，行卡依旧 0 描边。
3. **`03-sheet-form-subpage-light-dark.webp`**（1264×976 · Light+Dark · 来源：`nilcoalescing.com`）
   - **画面内容**：半高液态玻璃表单内 `NavigationStack` 推入二级设置子页（浅色 / 深色双屏对照）。
   - **关键细节**：左上角 `<` 圆形玻璃返回球与首页右上角确认球对称；外框保留折射高光边，内部开关行保持 0 描边实心白/深灰卡，底部干净无糊幕遮挡。
4. **`04-sheet-form-picker-dark.webp`**（1264×976 · Dark · 来源：`nilcoalescing.com`）
   - **画面内容**：深色半高表单中的披露项（`Weather alerts · Severe only >`）与展开后的多行单选分组列表。
   - **关键细节**：多行选项合并在一张 0 外描边深灰分组卡内，行间以柔和内缩水平发丝线分隔，选中行在右侧展示主题色 `✓` 勾选。
5. **`05-sheet-detents-partial-vs-full-light.webp`**（1264×976 · Light · 来源：`nilcoalescing.com`）
   - **画面内容**：长文本详情页在半高液态玻璃与全高实心卡片之间的形态对比。
   - **关键细节**：半高态右上为简洁无框 `×`、底部通透折射；全高态收敛为纯净画布与浮起白圆底 `×`，正文直接留白排版，不包多余内卡。
6. **`06-sheet-close-orb-dark.webp`**（1240×936 · Dark · 来源：`nilcoalescing.com`）
   - **画面内容**：无抓手条的深色低高度液态玻璃轻浮层。
   - **关键细节**：顶部柔和过渡，右上为深色半透圆底白 `×` 球，正文直接呈现于清晰磨砂玻璃之上（映射阅读器注释/词典轻浮层）。
7. **`07-tabbar-search-books-dark.webp`**（1264×976 · Dark · 来源：`nilcoalescing.com`）
   - **画面内容**：iOS 26 风格阅读/书库应用（左：双列书架 + 底部悬浮液态玻璃双 Tab 胶囊与独立搜索球；右：搜索页的分组圆角暗卡 + 底部折叠 Tab 球与胶囊搜索框）。
   - **关键细节**：纯深色画布 + `#1C1C1E` 级 0 描边圆角分组卡 + 极细内缩发丝线；底部搜索态切换为左独立圆球 + 右长搜索胶囊。
8. **`08-toolbar-overflow-popover-dark.webp`**（729×1400 · Dark · 来源：`nilcoalescing.com`）
   - **画面内容**：深色界面右上角 `···` 展开的液态玻璃溢出菜单（Popover）+ 顶部 `<` 返回球 + 底部 3 槽悬浮液态玻璃 Dock。
   - **关键细节**：Popover 菜单具明显高斯模糊与细腻边缘折射高光，无厚重边框；项间距舒展，列表项无多余嵌套底框。
9. **`09-apple-games-floating-dock-dark.webp`**（1000×1400 · Dark · 来源：Apple Newsroom iOS 26）
   - **画面内容**：高饱和彩色封面上方的 4 槽液态玻璃悬浮 Dock + 右侧独立圆形搜索球 + 顶栏圆形玻璃功能球。
   - **关键细节**：彩色封面透穿底部 Dock 时呈现真实的液态玻璃折射与边缘高光，同时保证图标与文字高对比可读。
10. **`10-apple-maps-glass-sheet-light.webp`**（1000×1400 · Light · 来源：Apple Newsroom iOS 26）
    - **画面内容**：浅色高通透液态玻璃 Sheet（抓手条、粗体标题、右上圆底 `×` 球、0 描边同心圆角图文瓷砖）与底部悬浮液态玻璃搜索胶囊。
    - **关键细节**：内层圆角与外层 Sheet 同心协调，0 硬描边，底部悬浮玻璃胶囊以柔和投影和折射从浅色列表上浮出。
11. **`11-apple-phone-unified-dock-light.webp`**（1000×1400 · Light · 来源：Apple Newsroom iOS 26）
    - **画面内容**：浅色模式下顶栏悬浮 `Edit` 玻璃胶囊 + 筛选圆球，以及底部 3 槽液态玻璃 Dock + 独立圆形搜索球。
    - **关键细节**：浅色液态玻璃的纯白柔光边缘、胶囊内选中的半透胶囊态，以及无框列表行与悬浮顶/底栏的空间层次。

### B. Squartor 实机基准对照图（2 张）

12. **`squartor-01-move-shelf-light.webp`**（460×1024 · Light · 来源：Squartor 真机实拍）
    - **画面内容**：「移动 1 本书至书架」半高液态玻璃抽屉。
    - **基准要点**：外层实时模糊书架背景，顶栏抓手条 + 居中标题 + `×` 球 + 主色实心白字 `保存` 胶囊。
13. **`squartor-02-book-meta-edit-light.webp`**（460×1024 · Light · 来源：Squartor 真机实拍）
    - **画面内容**：「编辑书籍信息」半高液态玻璃抽屉。
    - **基准要点**：半高实时液态玻璃外壳 + 0 描边纯白输入卡片（书名 / 作者）+ 底部独立状态操作行，清晰验证「外玻璃 + 内实心无描边卡」在 Android 16 魅族 20 上的落地观感。

---

## 3. 补充与维护约定
- 后续如主人提供新的 Apple Books iOS 26 真机全屏截图（如阅读目录完整未裁切图、主题排版 `Aa` 面板、标注工具条），统一转码为 `<=1400px` `.webp`（`quality=86`）放入本目录，并在本 `INDEX.md` 登记对应编号与视觉解剖摘要。
