# 交接说明（从 AGY 会话 9cc60953 交接给 Codex）

> 先读 `AGENTS.md` 和 `docs/UI_DESIGN_SPEC.md`，其中的验收铁律必须遵守。本文只补充当前进度。

## 当前基线
- 分支 `main`，HEAD 为 v1.1.2 (versionCode 7)，工作区有大量未提交修改（约 91 个文件），**不要 reset/clean**。
- 工程根在 `android/`，构建与单测命令见 `AGENTS.md`。
- **用户长期授权（2026-12-04）**：修复完成并通过构建后，直接安装到当前魅族 20 真机并启动应用，无需再次询问安装确认。仍只执行 `adb install -r` 与确定性启动，不自动点击、录屏或长时间占用手机；用户明确表示正在使用手机或暂停操作时，仍禁止任何 `adb` 命令。

## 今天（12-04）这条会话做了什么
1. 新增「最近阅读」全屏页：全屏、无 dock，入口是首页「最近阅读」胶囊右侧的小箭头。
2. 右上角胶囊改成「切换网格/列表」+「搜索」+「清除阅读历史」三个按钮。
3. 登录按钮亮起时的颜色突变，要求加过渡。
4. 已实现从 Venera `.venera` 备份导入书源脚本、收藏文件夹/书架、收藏漫画、每源 `.data`、登录状态与 Cookie。

## Venera 数据导入（本轮 Codex）
- 入口：设置 → 书源与账号 → 快捷操作 → 导入 Venera 数据。
- 使用现有 `InWindowVitroBottomSheet`；先预览，再选择书源脚本、书架与收藏、登录数据与 Cookie。
- 登录数据与 Cookie 默认关闭，打开时需要单独二次确认；默认只补充缺失项，不覆盖已有进度、Cookie、账号或登录状态。
- 历史记录只显示数量，不导入；本地漫画和缺少对应书源的收藏会明确提示并跳过。
- 导入支持阶段进度与取消；取消后已完成项保留，再次导入仍只补充缺失项。
- 核心实现：`android/app/src/main/kotlin/com/squartor/reader/comic/VeneraBackupImporter.kt`。
- 自动化测试：`android/app/src/test/kotlin/com/squartor/reader/comic/VeneraBackupImporterTest.kt`。

## 12-04 五项反馈修复（待真机复测）
1. 统计页小封面书名不再使用省略号：预测量阶段自动缩小字号并增加行数，完整标题优先；标题超过 3 行时隐藏时长副标题，避免小封面底部拥挤。
2. Venera 导入页「导入」按钮始终保留同一液态玻璃交互节点，启用/禁用通过 `enabled` 切换；背景与文字统一为 260ms `FastOutSlowInEasing` 过渡。账号登录/校验按钮同步采用相同方式。
3. 浅色设置页 Hero 头图不再使用离屏烘焙位图，避免浅色玻璃层读回成白板；实时玻璃层上保留 94% 清晰原图，深色模式继续沿用烘焙优化。
4. 书库卡片点击在线漫画（书架、在读、最近阅读、统计）统一先进入在线漫画详情页；只有详情页内明确点击章节才进入阅读器。统计页即使瞬时拿不到封面坐标也保持该路由，不会退回直达阅读器。详情页仍使用原有封面 Hero 过渡，返回阅读器后仍回到详情页。
5. 统计「全部」纯展示模式不再保留覆盖底部区域的透明触摸盾，降低后的周/月/年/全部迷你 Dock 可正常点击；系统返回会回到最近一次非「全部」粒度，相机聚焦时仍先退出聚焦。

### 12-04 真机复测反馈修正
- 浅色设置页头图空白：浅色模式不再录制/回放 Hero `GraphicsLayer`，改为完整实时绘制；此前异步图片尚未就绪时录到的空白层会被持续回放，导致品牌文字正常但图片与玻璃轮廓缺失。
- 在线漫画点击无响应：从书架/在读/最近阅读/统计发起详情请求时，若在线搜索背面从未挂载，详情请求消费者不会运行。现在有待处理详情请求时仅在屏外挂载该消费端，不翻转当前可见页面、不跳到搜索页。

### 12-04 在线漫画详情显示修复（已构建，待安装与逐帧验收）
- 用户反馈：从首页最近阅读等书库卡片打开在线漫画详情时，源封面与 Hero 飞行封面短暂重叠；详情页打开初期整体近黑，封面区域可能短暂显示深色空白块。
- 真机复现：魅族 20（`adb -t 920`，1080×2400），从首页最近阅读第一本在线漫画封面发起打开，录屏约 54fps、270 帧；约 `f13–f18` 明确看到双封面、近黑首段和飞行封面空白，随后约 170ms 正常落位。
- 根因 1：详情 Hero 飞行层启动时，详情页的 `onHeroSlotStateChanged` 只隐藏在线搜索卡片，没有同步隐藏书架/在读/最近阅读/统计中的 `LocalHeroBookSlotAlpha` 源封面。
- 根因 2：`OnlineComicDetailPage` 在 `originContainerRect == null` 时，详情画布按 `heroProgress / 0.68` 渐显，前约 100ms 会透出底层首页并显得近黑；内容透明度也出现过晚。
- 根因 3：从书库卡片发起详情时，没有把卡片已显示的封面位图直接传给详情页；Venera 封面缓存未命中时，飞行层只剩深色占位块。
- 修复：详情请求现在携带源书籍 ID，并优先从 `CoverAssetCache` 传递缩略图、兜底传递原图；详情 Hero 飞行期间同步隐藏所有书库入口的对应源封面，落位后恢复；详情主画布打开阶段改为 `p / 0.16`，内容在 `p = 0.02–0.40` 提前显现，关闭阶段保持原有节奏。
- 二次真机反馈：安装上一版后，关闭详情返回首页的飞行末段，原位置封面仍会提前残留。截图显示飞行封面尚未回到「最近阅读」源卡片，源封面已经以较暗透明度出现。
- 二次根因：详情页关闭飞行最后 22% 会把在线卡片氛围光透明度从 0 拉回 1；上一版误把同一数值用于 `LocalHeroBookSlotAlpha` 的书库源封面，导致飞行封面到达前源封面提前淡入。
- 二次修复：书库源封面在整个详情 Hero 打开/关闭飞行期间固定为 `0f`，不再跟随落位氛围光；仅在飞行封面到达准确落位矩形、`detailHeroBookIdState` 被释放后恢复为 `1f`。在线搜索卡片原有的氛围光渐显保持不变。
- 涉及文件：`MainAppShell.kt`、`MainReaderHeroCoordinator.kt`、`ReadingNowOnlineComicSearchFace.kt`、`OnlineComicDetailPage.kt`。
- 本地验证（2026-12-04）：`git diff --check` 通过；`:app:compileDebugKotlin :app:testDebugUnitTest :app:assembleRelease` 成功；382 项单测，0 failures / 0 errors / 0 skipped。
- 新 APK：`/home/Uranu_QS/workspace/squartor/build/app/outputs/apk/release/app-release.apk`
- APK SHA-256：`cf8591a3685a135b34d58aa0d77d63bfc8f640ae536cd0085feb7a22e6d05bfa`
- 发布签名证书 SHA-256：`40298f4755453a471bc53d7f2870e8787930d474a2dae30d8eddf1712f8e47cf`
- **尚未安装到真机，尚未完成修复后的录屏逐帧验收**：安装后需重新录制同一入口，确认 0 双封面、0 近黑帧、0 空白飞行封面、0 重影/裁切/错位，并检查落位后的延迟帧稳定。

本轮涉及：
- `MainAppShell.kt`、`MainModalsAndHelpers.kt`
- `LiquidGlassKit.kt`
- `ReadingNowScreen.kt`、`ReadingNowOnlineComicSearchFace.kt`、`OnlineComicDetailPage.kt`
- `StatsScreen.kt`、`StatsPosterWallRenderer.kt`
- `SettingsScreen.kt`、`SettingsComicSourcesSubPage.kt`

## 用户最后一轮反馈的未解决问题
- **删除按钮点击后图标直接消失（bug）**：原因是点击时把图标瞬间淡出给弹层让位，弹层没有从图标位置形变出来。
- **网格/列表状态不保存**：只在页面内存里，退出重进就回到默认三列。

## 已给出、待用户确认的方案
设计图在 `/home/Uranu_QS/.gemini/antigravity/brain/9cc60953-a03c-439a-a90e-8cf4197e54ec/recent_reading_clear_and_select_design.svg`。**用户尚未确认，确认前不要改代码。**
- **A 清除确认卡**：点垃圾桶弹出液态玻璃确认卡，有「清除未收藏」和「全部清除」两个按钮。图标始终留在原位，只有按压光晕。
  - 「清除未收藏」：只删未加入书架的在线漫画记录。
  - 「全部清除」：把书架上的书也从「最近阅读」里隐藏，阅读进度、书架和统计都不动。
- **B 多选管理（用户已选推荐方案）**：长按封面进入多选，顶栏胶囊就地变成 `[× 已选 N]` 加 `全选 / 反选 / 移除`。选中的封面有高亮边框和对勾，0 项选中时「移除」置灰，返回手势先退出多选。
- **C 状态记忆（用户已选推荐方案）**：网格/列表和上次的分段（全部 / 书架 / 在线漫画）写入本地偏好。

## 开工前要和用户对齐的一点
「全部清除」是否连阅读进度一起重置？默认按上面「只隐藏、不动进度」处理。

## 交付要求（摘自 AGENTS.md，务必执行）
- UI 和交互改动要在真机上做「数据 + 画面」双验收：`screenrecord` 录屏，`ffmpeg` 抽帧，逐帧看图。
- 所有按钮必须是液态玻璃组件，可拖动，点击动效要符合 `docs/UI_DESIGN_SPEC.md`。
- 用户说在用手机时，禁止执行任何 adb 命令。
- 一轮只做 1~2 个问题，做完汇报再继续。

## 12-05 在线漫画主题色、分类面板与闪退修复（已构建并安装）
- **主题色统一**：在线漫画详情页、探索网格卡片和列表行不再按封面二次取色，统一使用全局 `AppPalette` 的 `resolveOnlineComicThemeAccentTokens(palette)`；同一本书在首页与详情页的强调色保持一致。
- **分类面板裁切**：移除 `OnlineComicCategoryMorphPanelContent` 列表首尾的渐隐遮罩，内容上限从 `324.dp` 放宽到 `420.dp`，保留纵向滚动和原有液态玻璃材质；截图中的首尾分类不再被遮住或切割。
- **点击在线漫画闪退根因**：旧 APK 的 `OnlineComicDetailPageKt` 在超大 Composable 中内联章节关闭回弹条件，D8 在寄存器压力下生成无效字节码，运行时抛出 `VerifyError: type Float unexpected as arg to if-eqz/if-nez`。该逻辑已拆为 `OnlineComicDetailChapterCloseRetargetRegistration` 小组件；DEX 反汇编确认详情页调用独立方法。
- **全量构建**：先执行 `clean`，再顺序执行 Debug 编译/单测与 Release 构建，避免 Debug/Release Kotlin 并行导致 JVM OOM。382 项单测，0 failures / 0 errors / 0 skipped。
- **APK**：`/home/Uranu_QS/workspace/squartor/build/app/outputs/apk/release/app-release.apk`
- **APK SHA-256**：`2bf856fbed4f06ce983e7ef360cf36efa6116227797a570340eb31f6f68e820d`
- **发布签名证书 SHA-256**：`40298f4755453a471bc53d7f2870e8787930d474a2dae30d8eddf1712f8e47cf`
- **安装状态**：已通过 `adb -t 920 install -r` 安装到魅族 20，并执行 `am start -n com.squartor.reader/.MainActivity`；安装后未自动点击或录屏，等待用户复测。

## 12-05 在线漫画详情开合、返回栈与分类面板边缘修复（已安装并逐帧验收）
- **打开首帧封面闪烁 / 原位残留**：
  - 在线漫画网格、列表与横向卡片点击时，在同一快照同步写入 `heroAirborneKey` 并把源卡氛围光置为 `0f`，不再等待离屏搜索面异步消费请求后才隐藏。
  - 书库卡片点击在发出详情 token 前同步写入 `host.detailHeroBookIdState.value = book.id`。
  - 详情页的 `onHeroSlotStateChanged` 在非空 key 时重新写入 `detailHeroBookIdState`，关闭起飞阶段也会保持源封面隐藏，直到飞行封面落位。
- **详情背景全屏闪现**：`OnlineComicDetailPage` 现在以 `launch.originRect` 作为详情画布空间起点，打开与关闭都从源封面矩形连续展开/收回；存在空间裁剪时画布 alpha 固定为 `1f`，不再先铺满全屏再透明淡入。源封面起点圆角为 `11dp`，显式卡片容器仍为 `28dp`。
- **系统返回直接退出应用**：`MainOnlineComicDetailSlot` 增加根级 `BackHandler(enabled = content != null)`，调用详情内容发布的关闭请求；详情页系统返回会先执行关闭动画并回到搜索页，不会直接结束 Activity。
- **分类面板上下硬裁切**：分类面板滚动列表改用书架系列面板同源 `scrollEdgeVeil(ScrollEdgeTokens.SheetTop)`；顶部/底部按实际可滚动状态启用，`30dp` 模糊渐隐，不再由 `420dp` 视口直接硬切。保留 `420dp` 最大高度、纵向滚动与 overscroll。
- **构建与单测**：全量 `clean` 后顺序执行 Debug 编译、`:app:testDebugUnitTest` 与 Release 构建；382 项单测，0 failures / 0 errors / 0 skipped。
- **APK**：`/home/Uranu_QS/workspace/squartor/build/app/outputs/apk/release/app-release.apk`
- **APK SHA-256**：`838b0076b0d17db813c6ee18b6233c9893a39b1d92e72f47f08224c5097e6fea`
- **发布签名证书 SHA-256**：`40298f4755453a471bc53d7f2870e8787930d474a2dae30d8eddf1712f8e47cf`
- **DEX 校验**：Release APK 的 `OnlineComicDetailPageKt` 仍调用独立 `OnlineComicDetailChapterCloseRetargetRegistration`，未重新引入旧 `VerifyError` 对应的大函数内联条件。
- **安装状态**：已通过 `adb -t 920 install -r` 安装到魅族 20，并启动 `com.squartor.reader/.MainActivity`。
- **真机逐帧验收**：
  - 暗色模式录制 `/tmp/squartor-detail-open-close-fixed.mp4`：打开首帧只有一张飞行封面，详情内容从封面矩形连续展开，无全屏背景闪现；系统返回回到搜索页；关闭全程源封面保持隐藏，飞行封面落位后才恢复。
  - 浅色模式录制 `/tmp/squartor-detail-light.mp4`：开合过渡同样无封面重影、无全屏闪现、无裁切黑块。
  - 分类面板录制 `/tmp/squartor-category-scroll-fixed2.mp4`：滚动到中段/底部时顶部出现模糊渐隐，回到顶部时底部出现模糊渐隐；上下边界均无硬裁切。
  - 验收后已将设备系统主题恢复为暗色；应用进程正常，`MainActivity` 保持前台。
