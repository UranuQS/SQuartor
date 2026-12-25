# SQuartor 交接板（唯一动态交接文档 · v1.2.0）

> 静态规范、真机纪律、签名流程与提交前自检门禁统一见 [README.dev.md](../README.dev.md) 与根级 [DESIGN.md](../DESIGN.md)（v2.2.0，一层深度专题契约见 `docs/design-references/patterns/`）；本文只维护当前基线、阶段里程碑摘要、防回归护栏与活跃待办。

## 1. 当前基线与分支状态
- **Android 工程根**：`android/`（推荐在 Linux / WSL2 原生文件系统直接执行 `git` 与 `./gradlew`）。
- **版本与目标环境**：`versionName = "1.2.0"`、`versionCode = 8`、`compileSdk = 37`、`targetSdk = 36`、`minSdk = 33`（Android 13+），ABI 仅 `arm64-v8a`（Android 8–12 兼容快照永久归档于分支 `legacy/minsdk-26` + Tag `archive/minsdk-26-v1.1.2`）。
- **分支策略**：
  - `main`：主开发与发版分支。
  - `ai/gemini`：辅助开发分支，每次本地收尾执行 `git branch -f ai/gemini main` 保持平齐。
  - `archive/refactor-glasmio-ui-20261213`：早期实验归档 Tag。
- **质量与发版门禁**：
  - `squartor.fastDev = false`；**0 硬编码第三方书源域名或站点分支**；**0 Kotlin 编译警告**；
  - 单元测试 **64 套件 / 698 用例全绿**（含 `GlassArchitectureGuardrailTest` 17 项架构门禁）；
  - 全量 R8 `:app:assembleRelease` + `lintVitalRelease` 通过（`24 MB`，V2 SHA-256 指纹 `40:29:8F:...:8E:47:CF`）。

## 2. v1.1.2 → v1.2.0 核心里程碑摘要
1. **iOS 26 液态玻璃架构封口与 Design System v2.2.0**：
   - 将 Vitro / Kyant0 严格封装于 `ui/glass/` 五原语与 `GlassBackdropFacade` 之后，全站落地单趟 AGSL 光学折射、双带共享预模糊（`SharedPreBlurredVitroBackdrop`）、主/小 Dock 液态融桥与 7 波段色散、阅读器大卡片 `largeSheetMode` 高阻尼单实体收起，以及 17 项 `GlassArchitectureGuardrailTest` 自动化防漂移守门。
   - 统一深浅纯黑/纯白画布、设置页白瓷重设计、Framework7 实心/线框图标（`SquartorIcons`）、OpenType `fvar` 可变字体字重校准、全站零外描边红线（Zero Borders），以及全子页双引擎预测性返回（`PredictiveBackSubpageHost`）。
   - 统计海报墙浅色模式统一为自适应清透浅霜液态玻璃（Plan B，0 暗黑切页突兀感）；标注墙升级 Scrapbook + Today 视图与可打断 Zoom 展开。
2. **S3 / Cloudflare R2 / OSS / COS 云同步（阶段 2A–2C）**：
   - 新增统一后端抽象与零依赖 AWS SigV4（`CloudSyncBackend.kt`），支持流式 64 KB 内容寻址同步本地书籍（`books/<sha256>.<ext>`）、封面（`covers/<sha256>.jpg`）与自定义字体（`fonts/<sha256>.<ext>`），含仅云端书目重建、按需下载水合、仅删本地保留云端、云端存储占用统计与孤儿对象清理。
   - 补全删书 / 最近阅读 / 标注三套持久化删除墓碑与防复活合并逻辑，完善 Cloudflare R2 `Accept-Encoding: identity` 强 ETag 保护与 412 退避重试，支持跨端发现页偏好、追更已看水位与书源 WebView 登录态同步。
3. **书架、阅读器与扩展容器精修**：
   - 书架新增各书架独立手动拖拽排序（显式「调整顺序」态解除与长按多选冲突，1:1 统一系列弹窗浮卡物理）、书架排序切换统一过渡与短列表瀑布流上滑过滚同步。
   - 阅读器落地横/竖排切换零进度漂移与交叉溶出、目录标注滑动删除补位动画、翻页模式切换平滑溶出、滚动切章防拉伸回弹修复、100% 应用内更新下载安装，以及应用内 Safari 沉浸式原网页与登录页。
   - 扩展运行时（`VeneraJsBootstrap*` / `LegadoSourceRepository` / `ReadingNowBackdrop`）全面去站点化，采用纯能力鸭子类型挂钩，严守零内置第三方书源合规红线；听书 UI 入口由 `SQUARTOR_AUDIOBOOK_FEATURE_ENABLED = false` 单总开关暂封存（底层引擎与同步字段完整保留）。
4. **144Hz 零视觉降级全链路性能优化（Waves 1–60）**：
   - 落地离主线程 GPU 零拷贝 `HardwareBitmapGpuBaker`（舞台瀑布流、详情模糊头图与 `1080×1498` 波浪液态玻璃帘预烘焙），消除 Android 16 HWUI 嵌套 `RenderEffect` 逐帧重录与展开尾部 `AtlasTextOp` 字形图集震荡。
   - 重构全站四级闲时背景模糊金字塔（`MainReaderHeroTransitions`），补齐 `RESUMED` 门控、quarter FBO 预提交、~2µs 空白位图拦截守卫、动态瀑布流 `<= 0.35s` 新鲜度校验、安静窗 `AppInteractionQuietGate.awaitQuietWhile` 晋升及 500+ MB 分级 `onTrimMemory` 内存治理。
   - 精简重构「渲染与性能实验室」并内置 4 项免重启实时 A/B 性能实验开关；Wave 59–60 彻底根治详情偶发黑底、动态瀑布流退出跳变、在读封面双影、统计聚焦卡标题/时长落位序隐身闪现及无封面关窗双文字重影。

## 3. 防回归护栏（继续开发时勿破坏）
- **子页预模糊同源**：所有独立全屏子页必须经 `rememberSubpageGlassPreBlurBundle` 提供 `SharedPreBlurredVitroBackdrop`（严禁写 `LocalPreBlurredVitroBackdrops provides emptyList()`），Hero 目标页显式 `useHeroPatchFreeze = false`，含底栏小 Dock 的子页走 `SubpageBottomMiniDockPortal (z=66f)`。
- **液态玻璃黑盒与零降级红线**：`ui/screens/` 与 `ui/reader/` 严禁直引 Vitro/Kyant、玻璃 UI `RuntimeShader`、Material `AlertDialog`/`Dialog`/`ModalBottomSheet` 或 `androidx.compose.material.icons`；严禁在 Hero/Sheet/Zoom 飞行期插入延迟挂载或同步 `toImageBitmap()`，严禁冻结实时折射。
- **Hero / 坐标 / 背景金字塔**：`.onGloballyPositioned` 必须在缩放 `.graphicsLayer` 之前；Hero/Zoom 坐标统一 `unclippedBoundsInRoot()`；封面与标注关闭阈值锁死 `<= 0.0005f`（`StatsPosterTile` `<= 0.006f`）；动态瀑布流采用闲时 L2/L3 必须满足 `canAdoptIdleL23ForWaterfall <= 0.35f` 且保留 `isCapturedBackdropSuspiciouslyBlank` 空白拦截与 `hasHiddenHeroSlotOnTab0` 槽位保护；统计聚焦卡 `FocusedTileOnCoverHud` 须保持父子双向 `syncPlacedRects()` + `layoutGeomRevision`。
- **R8 `VerifyError` 与测试门禁**：严禁将 `ShelfTopBarOverlaySection` / `ShelfHeaderMenusHost` 合并回 `ShelfScreen` 大 lambda，勿删 `android/app/proguard-rules.pro` 中的防内联 `-keepclassmembers,allowobfuscation`；单测与 R8 打包必须**串行执行**避免内存/CPU 争抢。
- **降采样烘焙坐标、书架主色隔离与封面取色同源**：`SharedPreBlurredBackdrop.bakeTopBandFromLayer` 的 `bandOverlay` 须先捕获全分辨率 `fullResVeilW/H`；`ShelfScreen` 保持 `IsolatedRecomposeScope` 隔离 `ShelfStraddlingStickyFilterPill` 144Hz 主色读取；在线详情页经 `OnlineComicCoverAccentCache.peekOrSeed` 优先继承 `CoverAssetCache` 权威 `seedColor`。
- **追更水位 & 书架显式调整顺序态**：顶栏追更图标仅由 `OnlineComicUpdateStore.countUnseenPendingUpdates` 驱动；书架手动排序保持方案 A（浏览态长按多选，排序菜单「调整顺序」进入 `isManualReorderMode` 并保留 `placementSpec` 弹簧），且筛选标签页与全书架通过 `buildShelfCanonicalKeyByBookId` + `mergeShelfManualOrderKeys` 统一映射至全书架规范键空间（避免单卷系列键不匹配丢键跳顶）。
- **重读重置与云端下载自动开书护栏**：`BookEntry.readingResetAtMillis` 在云端合并时严格压制旧纪元 `finishedAtMillis` 与旧阅读进度；仅云端书籍下载完成回调必须经 `shouldAutoOpenHydratedCloudBook` 校验上下文未切离且目标封面仍在可视视口内，离屏/已关系列弹窗时仅静默完成水合不弹出阅读器。
- **开源合规红线**：源码、测试与安装包内严禁硬编码第三方书源域名、站点名称特判或固定抓取规则；所有扩展兼容逻辑仅允许基于通用能力鸭子类型。

## 4. 活跃待办（后续演进方向）
1. **超大 Kotlin 文件渐进拆分（>1,800 行，按需随改随拆）**：优先候选为 `ReadingNowOnlineComicSearchFace.kt`、`OnlineComicDetailPage.kt`、`ShelfScreen.kt`、`MainAppShell.kt`、`LiquidNavigationDock.kt`、`FloatingBottomMiniDock.kt`、`ReaderPaginationAndPrefetchHost.kt`、`ShelfSeriesModal.kt`、`StatsScreen.kt`。
2. **阅读器冷进出与零星 UI 首帧毛刺深挖**：持续追踪冷构图首帧 `measureAndLayout` 与 Compose Compiler Metrics `@Immutable`/`@Stable` 标注。
3. **听书播放器重做（按需）**：重做完成后通过 `TtsEngineRegistry.SQUARTOR_AUDIOBOOK_FEATURE_ENABLED` 一行解封并补齐本地音色去重。
4. **底层 Vitro 纯 `GraphicsLayer` 渐进替代评估**（仅限 `ui/glass/` 内部）。

## 5. 常用构建与验签命令
```bash
# 1. 全量单元测试 + 完整无缓存 R8 正式包（串行执行）
cd android
./gradlew --console=plain :app:testDebugUnitTest && \
  ./gradlew --console=plain :app:assembleRelease --rerun-tasks

# 2. 日常极速真机迭代包（正式签名、跳过 R8，不改脏 gradle.properties）
./gradlew --console=plain :app:assembleDevRelease

# 3. 校验证书 V2 SHA-256 指纹
"$ANDROID_HOME"/build-tools/*/apksigner verify --verbose --print-certs \
  ../build/app/outputs/apk/release/app-release.apk

# 4. 静默覆装真机（按 transport_id 精确投递，不主动拉起界面）
adb devices -l
adb -t <transport_id> install -r ../build/app/outputs/apk/release/app-release.apk
```
