# 交接说明（最新基线 · 2026-12-09）

> 先读 `AGENTS.md` 与 `docs/UI_DESIGN_SPEC.md`，其中的渲染与真机纪律必须遵守。旧的 `docs/HANDOFF.md` 已删除，本文为唯一有效交接文档。

## 1. 当前基线
- 仓库：`/home/Uranu_QS/workspace/squartor`（WSL2 Ubuntu），Android 工程根在 `android/`。
- 当前工作分支：`ai/gemini`（基于 `main` = `origin/main` = `07f2c1c`），工作区包含未提交修改（**严禁擅自 `git reset --hard` 或清空工作区**）。
- 版本号：`1.1.2`（`versionCode = 7`），未发版。
- 单测基线：**41 套件 / 436 用例 / 0 failures / 0 errors**。
- 目标真机：魅族 20（`MEIZU_20`，序列号 `381QYFER225QE`，Android 16 / API 36，144Hz）。

## 2. 必须遵守的工作方式
### 构建与快速迭代
- **MCP 入口（Squartor Dev）**：优先调用 `job_start_release_install(build=true, runTests=false, launch=false, coldStart=false)` 做快速迭代装包；验收收尾或发版前将 `android/gradle.properties` 中的 `squartor.fastDev` 改回 `false` 再跑全量单测与 R8 正式包（`runTests=true`）。
- **本地快速迭代开关**：`android/gradle.properties` 中当前开启了 `squartor.fastDev=true`（`CI=true` 自动忽略）。开启时 `assembleRelease` 保留正式签名与 `isDebuggable=false`，跳过 R8 / `lintVital*` / `ArtProfile` 并仅打 `arm64-v8a`，增量构建+安装约 20–45 秒；**正式提交/发版前务必改回 `false`**。
- 若直接走 WSL 命令行，所有命令加 `timeout`，禁止 `find /`、`grep -r /`、交互式命令与无终点日志流。

### 验签与装包
- 正式包：`build/app/outputs/apk/release/app-release.apk`。
- V2 证书 SHA-256 必须等于 `40298f4755453a471bc53d7f2870e8787930d474a2dae30d8eddf1712f8e47cf`：
  ```bash
  APKSIGNER="$(ls -1 /home/Uranu_QS/Android/Sdk/build-tools/*/apksigner | sort -V | tail -n 1)"
  "$APKSIGNER" verify --print-certs build/app/outputs/apk/release/app-release.apk
  ```
- 签名密钥库丢失会导致用户无法覆盖升级；备份在 `C:\Users\UranuQS\keystores\squartor-release.jks`，别名 `squartor`。**不要把口令写进任何文件或提交。**

### 真机纪律（本会话约定，严格执行）
- 默认**只做静默覆装**：`adb install -r`，**不执行 `am start`、不点击、不录屏**，装完把手机还给用户。用户明确要求时才做确定性启动，且只能用 `am start -n com.squartor.reader/.MainActivity`。
- **严禁** `adb shell monkey`（会打开系统自动旋转），严禁修改任何系统设置（旋转、亮度、音量等）。
- 用户说“我在用手机/先别动手机”时，**禁止任何 adb 命令**，只做源码分析、单测、本地打包。
- 使用隔离 adb 服务，避免与别的设备/会话串扰，并用 `transport_id` 定位：
  ```bash
  ADB=/home/Uranu_QS/Android/Sdk/platform-tools/adb
  "$ADB" -P 5038 nodaemon server </dev/null >/dev/null 2>&1 & ADB_PID=$!
  trap '"$ADB" -P 5038 kill-server >/dev/null 2>&1; kill $ADB_PID 2>/dev/null' EXIT
  sleep 1.2
  TID="$("$ADB" -P 5038 devices -l | awk '/device .*model:MEIZU_20/ { for(i=1;i<=NF;i++) if($i ~ /^transport_id:/){sub(/^transport_id:/,"",$i); print $i; exit} }')"
  "$ADB" -P 5038 -t "$TID" install -r build/app/outputs/apk/release/app-release.apk
  ```
- 无线调试可能出现多个重复的 `adb-XXX._adb-tls-connect._tcp` 条目，一律用 `-t <transport_id>`。
- 安装报 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`：先 `pm list packages -u | grep squartor` 确认残留，再 `pm uninstall com.squartor.reader`。

### UI 改动与验收铁律（摘要，详见 AGENTS.md §1 & §4）
- **先查代码给方案再动 UI**：改视觉/动效前先读清完整渲染链路，说明根因与方案并等用户确认后再改。
- **不主动动手机**：构建完成后仅静默 `adb install -r`（`launch=false`），由用户实测并提供截图/录屏；收到录屏后务必逐帧抽图核查，不得盲猜。
- **零视觉倒退 & 零副作用优化**：严禁为跑分冻结 `rootPreBlur` / 停录 `rootBackdrop` 或把动态圆角/特效降级为静态值；涉及渲染时序、玻璃采样链或离屏缓存策略的改动必须先向用户说明代价。
- 小步闭环：一轮只做 1~2 个独立问题。

### 其它红线
- 严禁在代码或安装包中硬编码第三方书源链接/域名/规则。
- **绝不绕过 CAPTCHA、人机验证或反爬挑战**；遇到就停下来报告。
- 用户给过一个 wenku8 测试账号，**凭据未记录在仓库**，需要时向用户索取，不要写入文件。

## 3. 本会话已完成（均已推送 `main`，436/436 单测通过，已静默装到魅族 20）
| 主题 | 结论 | 关键文件 |
|---|---|---|
| wenku8 403 | 用同源 Chromium WebView `fetch()` 桥取数；`FetchBridgeJsApi` 必须 `public @Keep` 并有 R8 keep 规则，否则 Release 下反射失败 | `novel/LegadoWebViewSessionFetcher.kt`、`novel/LegadoSourceRepository.kt`、`comic/VeneraHostBridge.kt`、`proguard-rules.pro` |
| ESJ 冷启动搜索不稳 | 搜索读超时收敛到 15s，首次尝试读超时取 `min(readTimeoutMs, 15_000)`；连续 4 次冷启动搜索 3.6~11.3s 均出 40 本 | `novel/LegadoSourceRepository.kt` |
| 内容分级筛选 | 固定 `全部 / 一般向 / R18`（移除误判的 R15）；单源筛选自动翻页最多 4 页 | `CoverlessNovelTypographyAndRefine.kt`、`OnlineBrowseFeedGrid.kt` |
| 最近阅读退出重排 | 等 Hero 落位后原位淡出 + 邻居补位重排，加滚动锚点保护 | `RecentReadingFullScreenPage.kt`、`MainChromeAndDockHost.kt`、`MainModalsAndHelpers.kt` |
| 搜索页漫画↔轻小说 | 占位/提示文案纵向形变过渡；切换时若有关键词立即重新搜索 | `OnlineBrowseSecondaryChromeBar.kt`、`OnlineSearchContentViews.kt`、`ReadingNowOnlineComicSearchFace.kt` |
| 详情页间距与阴影 | 封面→标题 18dp、标题→meta 10dp、其余 14dp；修复 Reader→Detail 封面阴影突变 | `OnlineDetailHeaderAndSynopsis.kt`、`MainHeroCoverFlightLayer.kt`、`HeroMotionSpec.kt` |
| 单话多页漫画目录无快速滚动条 | 滚动条 `totalCount` 误传章节数（=1）被隐藏，改为按 `isWebComicPageGrid` 传页数 | `ui/reader/ReaderTocPanel.kt`（约 L1257） |
| 书架筛选胶囊切页阴影突变 | 切页 `alpha<1` 触发 `Auto` 离屏层把外圈投影裁掉；补 `CompositingStrategy.ModulateAlpha` | `MainSharedTopBar.kt`（`SharedSecondaryMorphCapsule`） |
| 详情页「继续阅读」卡在 01、章节粉底不更新 | 详情页读到的是 Tab 0 在书架页被冻结的旧快照；改读实时书库 `liveLibraryBooksState` + 未提交章节覆盖层 `pendingChapterIndexByBookId` | `HomeSearchFlipHost.kt`、`OnlineComicDetailPage.kt`、`AppViewModel.kt`、`AppViewModelReaderAndAudio.kt`、`MainAppShell.kt`、`MainModalsAndHelpers.kt`、`MainReaderHeroCoordinator.kt` |
| 退出详情页回书架封面闪没、无重排 | 把「在线详情页打开/退场飞行」纳入背景 Tab 冻结与延迟重排守卫；`prepareWebComicForReading`/`prepareWebNovelForReading` 在 `deferredReorderBusy` 期间不提交 `_books` 的进度与排序，改存 `pendingBookPatches` | `MainAppShell.kt`、`AppViewModel.kt` |

## 4. 当前工作区进度与待办（2026-12-09）
### 本轮已完成并装包
1. **设置 →「关于 SQuartor」黑闪、顶栏交接与排版改版**：`SettingsScreen.kt` 改用实时 RenderNode 过渡消除 Android 16 HWUI 离屏黑闪；`SettingsAboutSubPage.kt` 按新排版改版（「日志与配置」保留在子页）；`SettingsAndStatsComposeTest.kt` 已同步更新。
2. **在读页 WebDAV 同步按钮不转圈**：`MainAppShell.kt` 改用 `LaunchedEffect` 收集 `viewModel.isSyncing` 写入 `homeSearchFlipHost.isSyncingState`；`MainTopRightCapsule.kt` 清理死代码并补齐转圈轨道样式。
3. **全局氛围光统一与 3D 翻转迭代（当前工作区处于改造版，待用户最终拍板是否保留/微调）**：涉及 `MainChromeAndDockHost.kt`、`MainTabsHost.kt`、`MainAppShell.kt`、`MainSharedTopBar.kt`、`SharedPreBlurredBackdrop.kt`、`SettingsScreen.kt`、`ReadingNowScreen.kt`、`ReadingNowBackdrop.kt`、`ReadingNowOnlineComicSearchFace.kt`、`ShelfScreen.kt`、`StatsScreen.kt`、`StatsAnnotationsWall.kt`、`StatsPosterWallHud.kt`。
4. **本地快速构建开关**：`android/gradle.properties` + `android/app/build.gradle.kts` 新增 `squartor.fastDev=true`（提交/发版前改回 `false`）。

### 尚未开始的待办项
1. **阅读器「书籍信息弹窗 ↔ 在线详情页」双封面重影与关闭错位**（`ReaderBookInfoPanel.kt`、`ReaderOverlayChrome.kt`、`MainAppShell.kt`、`MainModalsAndHelpers.kt`、`OnlineComicDetailPage.kt`）。
2. **退出阅读器返回在线详情页时章节块亮度跳变**（`OnlineComicDetailPage.kt`、`OnlineComicDetailShelfAndChapters.kt`、`OnlineDetailDirectorySections.kt`、`MainReaderHeroCoordinator.kt`）。
3. **JMComic 探索页分页栏转圈遮挡确认**（`OnlineComicBrowseChrome.kt` 已调中槽权重 `1.36f`，待用户真机确认）。
4. **收尾发版前**：将 `squartor.fastDev` 改回 `false`，跑全量 `:app:testDebugUnitTest` + R8 `:app:assembleRelease` 并验签。

## 5. 已知遗留 / 建议后续
- **本轮没有新增回归测试**：滚动条 `totalCount`、`pendingChapterIndexByBookId`、`deferredReorderBusy` 期间不提交 `_books` 这几条建议补单测。
- 编译器警告可顺手清理（本轮新增）：`AppViewModel.kt` 约 L1087、L1210 的不必要 `!!`（`prevPatch!!`），以及若干 `?.` 在非空接收者上。
- `docs/UI_DESIGN_SPEC.md` 尚未记录“次级胶囊必须 `ModulateAlpha`、详情页必须读实时书库”这两条新红线，建议补上。
- ESJ 搜索稳定性只验证了 4 次冷启动；用户希望“多测几次”，有余力可再抽样。

## 6. 环境小抄
- 抽视频帧：WSL 里没有 ffmpeg，用 Windows 的 `/mnt/d/APP-3/ffmpeg-8.1-full_build/bin/ffmpeg.exe`。直接读 `\\wsl.localhost\...` 路径会失败，要先把视频拷到 `/mnt/c/Users/UranuQS/AppData/Local/Temp/<dir>/`，用 `C:\Users\UranuQS\AppData\Local\Temp\<dir>\in.mp4` 形式的路径处理，再把输出拷回。先导出 `fps=10,scale=360:-1` 的单帧 JPG，再用小 Java 程序拼接触点图（WSL 的 Python 没有 PIL）。
- 用户上传的截图/视频在 `~/.gemini/antigravity/brain/<conversation-id>/.user_uploaded/`。
- 完整对话记录（19MB，请用 `grep` 检索，不要整份读）：
  `/home/Uranu_QS/.gemini/antigravity/brain/ab1e8fc5-2a5d-4e5d-b340-f5c1819b4739/.system_generated/logs/transcript.jsonl`
  （被截断的字段去同目录 `transcript_full.jsonl` 对应行读取）。

## 7. 接手后的第一步
1. 读 `AGENTS.md` → `docs/UI_DESIGN_SPEC.md` → 本文。
2. `git status -sb`、`git log -n 3 --oneline` 确认基线是 `main@07f2c1c`。
3. 不要主动动手机；向用户确认当前要处理的问题（通常是他发来的截图/录屏）。
