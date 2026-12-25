# 真机压测操作手册

这套脚本用同一路线比较两个正式包，默认全程录屏。规则见 [AGENTS.md](../AGENTS.md)，本轮结果和待办只写进 [HANDOFF.md](HANDOFF.md)。不上传书籍、截图、视频或系统跟踪文件。

## 流畅度验收标准（对标 Apple iOS ProMotion Hitch Time Ratio）

以 Apple 官方 WWDC（*Explore UI animation hitches*）与 MetricKit `MXAnimationMetric` 的 **Hitch Time Ratio（卡顿时间占比，`ms/s`，即每秒内超过单帧预算的累计超时毫秒数）** 为核心客观标尺，映射到魅族 20 `144Hz`（单帧预算 `6.94 ms`）与内置 350ms 滚动帧率浮窗：

| 等级 | Apple Hitch Time Ratio | 144Hz 浮窗均值（单次开合/转场） | 最慢单帧（`max`） | `>= 25 ms` 大尖峰 | 判定 |
| --- | --- | --- | --- | --- | --- |
| **S 档（Apple 绿线 / 目标）** | `< 5 ms/s`（`< 0.5%`） | `>= 140 FPS` | `<= 13.9 ms`（至多 1 帧轻微超标） | `0` 次 | 达标（丝滑无感） |
| **A 档（Apple 黄线 / 及格红线）** | `5 ~ 10 ms/s`（`0.5% ~ 1%`） | `>= 134 FPS` | `<= 20.0 ms` | `0` 次 | 最低可接受门槛 |
| **不达标（Apple 红线）** | `> 10 ms/s`（`> 1%`） | `<= 125 FPS` | `>= 21 ~ 35 ms` | `>= 1` 次 | 必须继续优化或回退 |

- **仅允许在全量 R8 + ART Baseline Profile 正式包（`:app:assembleRelease`）上判定帧率与卡顿**；日常 `devRelease` 跳过 R8 裁剪与 `compileReleaseArtProfile`，严禁拿 `devRelease` 的帧率当作流畅度结论。
- 严格遵守 [AGENTS.md](../AGENTS.md) 零视觉降级红线：所有优化必须像素与动效形态 100% 等价，禁止以砍模糊、静态圆角、停录折射或飞行中段延迟挂载换取分数。

## 先准备手机

1. 只有用户当轮明确交出手机并允许操作时才运行。用户表示在用手机或要求停操时，用 Ctrl+C 停止脚本和所有 ADB 操作。中断后可能留下限时录屏和跟踪临时文件，等再次获授权后按脚本打印的路径检查。没有授权时可以在本地复查已有报告。
2. 在 WSL 仓库根目录使用 `adb devices -l` 确认目标的 `transport_id`。脚本要求显式传入该编号及 `--control`，默认核对型号 `MEIZU 20`，每个输入前在手机侧检查当前窗口。脚本不会解锁、启动应用、清数据、修改系统设置或安装软件。
3. 使用全量 R8 正式包。先按 [AGENTS.md](../AGENTS.md) 串行过单测、正式包构建与签名验证。记录手机、系统、显示刷新率、帧率浮窗、主题、书架模式、书籍位置和联网状态。切换包时保持相同。阅读测试会增加阅读时长，也可能改变最近阅读顺序。优先用固定的测试书和测试设备。
4. 工具依赖 `uv`、`adb`、`ffmpeg` 和手机自带的 Perfetto、screenrecord。首次使用 uv 与 Perfetto 需要下载运行依赖。正式计时前先把目标页面停稳，核对页面截图与坐标。自动点击路线只按魅族 20 的竖屏 1080×2400、450 dpi 校准。布局、字号或系统导航变化后重新核对。其他机型先用只记录模式。

## 选一条路线

| 参数 | 起点与动作 | 本地参考图 |
| --- | --- | --- |
| `tabs` | 从「在读」出发，来回切换书架 12 次。四档 `normal / fast / burst / extreme` 目标间隔 900 / 350 / 180 / 125 ms | `home.png` |
| `open` | 从「在读」单击最近阅读第一本在线书，等详情稳定后点左上返回。重复四次 | `recent.png`、`detail.png`、`home.png` |
| `switch` | 从「在读」打开本地正文，返回途中点最近阅读第一本在线书，再从详情退出。用 `--reopen-ms` 调整两次输入间隔 | `home.png`、`recent.png`、`detail.png` |
| `read` | 从「在读」点继续阅读，核对正文，返回首页 | `home.png`、`reader.png` |
| `sheets` | 打开本地 EPUB 正文的工具栏，依次开合插图、目录和设置。要求工具栏有插图入口 | `controls.png` |
| `detail` | 书架三列网格前两行，点在线书、快速返回、重开同一本、继续阅读、双返回、切在读。检查原封面是否留在首页 | `shelf.png`、`detail.png`、`reader.png`、`home.png` |
| `manual` | 应用已在前台，仅采集指定时长，无自动输入。手机侧仍有录屏和性能采集负载 | 无 |

`open` 和 `switch` 默认使用「在读」，同一张起点全屏图可分别用作 `home.png` 和 `recent.png`，两者检查不同区域。也可以加 `--from-list` 从书架列表出发，第一行须为本地书，第二行为另一册在线书。这时只需 `list.png`（列表起点全屏）及 `detail.png`。两种入口分开比较。换书测试要逐帧确认确实进了第一本书、两段动画有重叠、新书放大后旧书只在新书边界外可见。再反向核对从详情进入本书正文后能缩回原详情。

把各路线的参考图分开放在被 Git 忽略的 `artifacts/refs/<路线>/`。在获得截图授权并亲自确认页面后，用 `adb -t "$tid" exec-out screencap -p > "$refs/home.png"` 保存当前全屏，其他文件用对应页面和文件名。`reader.png` 应为当前书的同一页正文，`controls.png` 是工具栏展开后的正文，`detail.png` 为章节加载完的详情。**仅 `shelf.png` 是单张封面的裁图**。例如右下格用下列命令从三列书架截图中提取。脚本根据封面自动定位，找不到或不唯一时会停止。

```bash
ffmpeg -i grid.png -vf 'scale=360:800,format=rgb24,crop=103:143:242:536' -frames:v 1 "$refs/shelf.png"
```

先设置 `tid` 为本次连接的编号，替换对应参考图目录。在根目录选一条执行。每次执行前回到表中对应起点。

```bash
uv run scripts/benchmark/run.py --control --transport "$tid" --scene tabs --refs artifacts/refs/tabs --pace extreme
uv run scripts/benchmark/run.py --control --transport "$tid" --scene open --refs artifacts/refs/open
uv run scripts/benchmark/run.py --control --transport "$tid" --scene switch --from-list --refs artifacts/refs/list --reopen-ms 250
uv run scripts/benchmark/run.py --control --transport "$tid" --scene read --refs artifacts/refs/read
uv run scripts/benchmark/run.py --control --transport "$tid" --scene sheets --refs artifacts/refs/sheets
uv run scripts/benchmark/run.py --control --transport "$tid" --scene detail --refs artifacts/refs/detail --reopen-ms 370
uv run scripts/benchmark/run.py --control --transport "$tid" --scene manual --seconds 20
```

首次联网加载可能超过检查时间。参照图不符时只检查当前画面，核实原因后从正确起点重跑。先单独记录冷开，随后在缓存已就绪时测试快速重开。若书架或最近阅读顺序变化，只更新已核实的参考图。禁止降低阈值来让失败路线通过。

## 看结果

每次生成一个 `artifacts/benchmark/<时间>-<路线>/`。保留 `run.json` 中的实际动作间隔、包哈希、电池温度和画面检查结果。系统时钟精度约 10 ms，无线延迟会改变操作间隔。脚本发出的操作数不能当作界面成功切换次数。失败路线的 `incomplete` 数据不能参与跑分。

- `screen.mp4` 是本次压测自行创建的录屏。用户自行录制的文件只用 `scripts/pull_review_media.sh` 拉取，按仓库规则阅后立即清理。
- `frames.trace` 与 `frames.json` 保存实际帧时间。Perfetto 只统计应用主窗口，用系统合成器显示时间算相邻显示间隔。自动路线每步统计输入后最多 520 ms，重叠部分归后一步，跨空闲窗口不连算。仅记录模式包含静止时间。刷新率变化、页面静止也会拉长间隔，需对照画面确认。
- `report.json` 包含每步的帧数、最慢帧、应用错过截止次数和显示间隔。应用处理时长含排队时间，不能直接换算为 FPS。每隔约 0.32 秒读取一次滚动帧表，按帧编号去重并匹配。UI、提交绘制命令、提交结束至 GPU 完成的等待时间会重叠，不能相加。后者无法单独归因到某段着色代码。对比前核对阶段数据覆盖率。
- 单击的 `displayed` 按实际显示时间计数，`frames` 按应用开始绘制时间计数。两者可能跨越动作边界。看 `longest_gap_ms` 与 `gap_start_ms` 可以找到本次最长显示间隔及相对输入的起点。屏幕降频或停在静态页时，不能把窗口内帧数和理论刷新次数的差直接算成丢帧。比较详情时分开看打开和关闭。
- `review_video` 表示等待人工验画。用 ffmpeg 抽取完整动画，主会话逐帧核对封面残留、空洞、闪现、冻结、黑块、跳变、重影、错位和误触。下面的第一条生成全程概览，第二条以原帧率展开指定窗口。确认实际开关次数和页面后才将该轮纳入对比。核实完毕后清理含个人内容的录屏、截图和系统跟踪。

```bash
ffmpeg -i "$run/screen.mp4" -vf 'fps=8,scale=144:-2,tile=8x6' -fps_mode passthrough "$run/overview-%02d.jpg"
ffmpeg -ss 0.6 -t 0.6 -i "$run/screen.mp4" -vf 'scale=160:-2,tile=8x6' -fps_mode passthrough "$run/frames-%02d.png"
python3 scripts/benchmark/frames.py "$before1" "$before2" "$after1" "$after2"
uv run --no-project --with pillow python -m unittest discover -s scripts/benchmark
```

一次只改一个变量。新旧包按相反顺序各跑一组，多轮看中位数，冷开与热开分开比。先看卡死、漏操作和画面，再看最慢的几帧、超过 33 ms 的显示间隔、每步各阶段耗时。画面变差、出现新尖峰或收益不稳定都撤回实验。骁龙 865 目标需另找对应设备实测。
