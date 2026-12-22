# 液态玻璃光学契约、统一预模糊与 Android 16 HWUI 避坑指南

> 本文件为 [DESIGN.md](../../../DESIGN.md) 的一层深度专题参考，凡修改 `ui/glass/`、新建带玻璃顶底栏的子页、编写弹窗/抽屉形变、或排查模糊/阴影/折射穿帮时必读。

---

## 1. 全站同源单趟 AGSL 与子页预模糊宿主铁律

> **根因教训**：`LiquidGlassKit.kt` 在 `glassBlurLevel > 0%` 时仅当 `findPreBlurredBackdrop()` 命中 `LocalPreBlurredVitroBackdrops` 才启用 **单趟 AGSL 折射 + `BigGlow + LittleGlow` 涟漪**；未命中时静默跌落到多趟旧 Vitro + Canvas `.vitroFingerSpotlight`，造成不同页面同类控件观感出现细微割裂。

1. **所有独立全屏子页强制接入统一预模糊链路**（优先经 `rememberSubpageGlassPreBlurBundle` + `Modifier.subpageGlassSceneBackdrop(...)` 接入，对标 `OnlineComicUpdatesComponents.kt` / `RecentReadingFullScreenPage.kt`）：
   - Layer 0 内容根容器挂载 `Modifier.subpageGlassSceneBackdrop(...)`（或 `glassSceneBackdropWithHeroPatchFreeze`；严禁在 `.graphicsLayer` 子树内靠绘制期布尔开关切帧，防止 Android 16 RenderNode 缓存漏拍白洞）；Hero 目标页（如 `OnlineComicDetailPage`）显式保持 `useHeroPatchFreeze = false`；
   - 由 `rememberSubpageGlassPreBlurBundle` 统一驱动 `SharedPreBlurredVitroBackdrop` 在内容绘制后执行 `bakeDualBands`（有 Popover 展开时切 `bakeFrom` 全幅烘焙），并响应 `heroPatchSignature`；**切换采样模式或补丁签名变化时必须传 `minBakeIntervalMs = 0L` 立刻重烘**；
   - 在浮动顶栏、Popover 宿主及 `SubpageBottomMiniDockPortal` 内部**完整提供 `LocalPreBlurredVitroBackdrops` 与 `LocalPreBlurredVitroLayers`**；
   - **绝对禁止**任何页面或 Scaffold 写 `LocalPreBlurredVitroBackdrops provides emptyList()` 主动清空预模糊！
2. **根壳浮层与弹窗必须传预模糊句柄 + 禁止 Hero 冻结拦停中区全幅升级**：根级模态/横幅/弹窗必须传 `activeDockBackdrop`（即 `rootPreBlur.backdrop` / `LocalVitroBackdrop.current`），**严禁传未注册进 `LocalPreBlurredVitroBackdrops` 的裸 `rootBackdrop` 或局部 `tabBackdrop`**；同时 `MainAppShell` 在 `heroFreezeCapturing == true` 时（如书架系列合集等中区模态打开首帧），若 `rootPreBlur` 仍处于 `bakeDualBands`（`!isFullFrameBaked`，中段 `[topBand, H - bottomBand]` 未烘焙为透明黑 `(0,0,0,0)`），必须经 `shouldRunRootSharedPreBlurBake` 放行一次 `minBakeIntervalMs = 0L` 的全幅 `bakeFrom(...)` 升级，杜绝落在屏幕中段的 `LiquidGlassOrb`/`LiquidGlassCapsule` 采样到黑洞发灰死白。
3. **禁止旧式 `MotionStretch` 与 `backdrop = null` 假玻璃**：
   - 严禁在业务页直接调用 `.ios27GlassSurface(isInteractive = true, state = rememberSafeGlassEffectState())` 绕过单趟 AGSL；
   - 严禁给 `Chrome` / `SubtlePill` 玻璃控件传 `backdrop = null` 退化成实心灰块（无折射对象请直接使用 L1 实体表面）。

---

## 2. Glasmio 按压物理、主 Dock 融球与 7 波段彩虹水滴纪律

### 2.1 全站统一 Glasmio 尺寸自适应膨胀与光斑（`GlasmioControlPhysics.kt` / `LiquidDockShaders.kt`）
- **严禁液态玻璃反向按缩（`scale < 1f`）**：全部可交互 L2 液态玻璃（圆球、顶栏胶囊、Mini-Dock、底栏辅助胶囊、主 Dock 整条底座）按压一律向外充水膨胀；仅 L0/L1 实体行卡统一按压微缩 `0.968f`。
- **尺寸自适应膨胀公式**：
  - 短控件（`longDim < 120.dp`）：总抬升 `16.dp`（`44.dp` 圆球上限 `maxOrbScale = 1.24×`，含 `85ms` 轻点保形）；
  - 长条胶囊（`longDim >= 120.dp`）：总抬升 `16 - 12 * ((shortDim - 44) / 116).coerceIn(0, 1)`（例：`132×44dp → ~1.121×`、`212×44dp Mini-Dock → ~1.075×`、`272×62dp 主 Dock → ~1.052×`）；
  - 攻防弹簧随长度自适应（攻 `damping 0.625, response 0.262..0.314s`；释 `damping 0.375..0.56, response 0.40..0.36s`），2D 果冻拉距统一 `16.dp`，附加方向性拖拽拉伸 `<= 7.5%`。
- **双层单趟 AGSL 触点照明（`BigGlow + LittleGlow`）**：
  - 攻 `spring(1.0f, 3947.84f)`（`0.1s`）、释 `spring(1.0f, 157.91f)`（`0.5s`，半径 `1× → 4×` 涟漪消散）；浅色 `dodgeGain = 1.667`、深色 `4.0`；拖移期光斑中心严格夹在控件可见边界内；
  - **互斥红线**：AGSL 玻璃控件严禁叠加旧 `.glassPressable` 平坦灰底或双层 Canvas `.vitroFingerSpotlight`。

### 2.2 主 Dock 融球、轻点脉冲与彩虹水滴
- **主 Dock 融球与轻点切页脉冲**：
  - 静止态与右侧 `58.dp` 动作球保持 `10.dp` 清晰独立间距；手指按压或拖移主 Dock 使其向外膨胀时，底座右缘自然跨过 `agslFusedDualSmin` 阈值拉出液态融桥（Metaball Fusion），并在 `SinglePassAgslLiquidGlass` 与 `LiquidGlassContactGroup` 按 Glasmio `a479f40` 以 `neckHighlight = min(length(rawDir), 1.0)` 柔化对向法线交界处的高光折痕；
  - 轻点切换 Tab 须以初速 `>= 3.0..3.4f` 注入清晰可感知的弹性膨胀脉冲；拖移期底座自带 `<= 4.dp` 同向 `EaseOut` 视差，松手按 `spring(1.0f, 300f)` 复位。
- **7 波段棱镜水滴与静止零色散铁律**：
  - 水滴最小抬起停留 `0.22s`（到达阈值 `8.dp`），弹簧参数锁死：抬起 `0.88 / 1350`、落下 `1.0 / 631.65`、跟手追踪 `0.85 / 986.96`、主栏落位 `0.85 / 246.74`、小栏落位 `0.90 / 246.74`；
  - 色散（Mini-Dock 浅 `2.6.dp` / 深 `3.0.dp`）**仅在手指按住/滑移抬起液泡期间生效**；松手静止必须彻底归零，严禁静止态残留彩虹边或紫雾光晕。
- **底部双胶囊零偏移包装**：`LiquidGlassSegmentedDock` 内置 `18.dp` 溢出绘制区；与独立圆球（分页 `[›]`、筛选、批量 `[×]`）并排时，外包 `Box(Modifier.width(visualPillWidth).height(44.dp))` + `Modifier.wrapContentSize(unbounded = true)`，间距 `8.dp`。
- **同层统一 `tint` 与 Sheet 基色**：
  - 顶栏与子页返回球/标题胶囊默认使用 `tintOverride = Color.Unspecified` 走 `ios27ChromeTint` 随 `glassBlurLevel` 动态响应，**禁止写死静态高 alpha 白雾（如 `White@0.56f`）导致 0% 纯透档依旧发白**；
  - 底部抽屉深色基色统一收口至 `ios27ReaderSheetTint`，严禁各页私造多套深蓝/深紫杂色。

---

## 3. `LiquidGlassPopover` / `Glasmio Grow` 零材质突变 4 条硬编码契约

凡新建或改写液态玻璃锚点弹出菜单（`LiquidGlassPopover` / `VitroGlassMorphingPanel`），必须使用 `placement = CoverAnchor` + `opening = Grow` 原位融合，并逐条满足以下 4 条契约：

1. **`backdrop` 必须传根级或当前页已注册的预模糊 `LocalVitroBackdrop.current`**（保证 `findPreBlurredBackdrop() != null`）。
2. **`palette.isLight` 必须与静止胶囊的 `appPalette.isLight` 严格同极性**：浅色模式下即使叠了暗面纱配白字，底层 AGSL 仍走 `isDark = false`，只能 `palette.copy(text = Color.White, muted = ...)` 仅改字色。
3. **复合面纱强制走 `composeChromeVeilAnchorTint(appIsLight, blurLevel, restingVeil)`**：与静止胶囊读取同一份实时 `luminance`，严禁手写近似 alpha。
4. **静止胶囊严禁叠第二层 `Stroke` / `.border()` 亮白线框**：外缘高光统一由 `SinglePassAgslLiquidGlass` 与 `SinglePassAgslPopoverGlassLayer` 同源菲涅尔着色器呈现。

### 原子交接、非玻璃触发源与收起阻尼
- **首帧零闪烁交接 & 暗色锚点 1:1 光学对齐**：展开首帧用 `withFrameNanos { }` 延迟 1 帧隐原生胶囊并经 `PopoverAnchorPortal` 移交前景；`SinglePassAgslPopoverGlassLayer` 暗色 `anchorTint / brightness / saturation` 与静止 Dock/顶栏圆球严格 1:1 同源，`GlasmioLiquidMenuMorph.visuallyCollapsed` 要求 `sourceOpacity > 0.985f`，根除 `+ → ×` 与菜单收起末帧亮度跳变。
- **弹出列表拖拽高亮规范（iOS 26 原生 / Glasmio `IosMenus` 方案 B）**：展开后的 L1/L2 弹出菜单在条目间上下滑选时，**仅保留跟手滑移的行选中胶囊 + 逐行触感 + 面板拖拽弹性形变**；`BigGlow + LittleGlow` 触点照明严格限定在「点击源按钮展开瞬间脉冲」、主/小 Dock 与独立玻璃控件上，**严禁**在已展开的菜单列表玻璃表面叠手指大光斑或整面泛白（Glasmio 大面板 `minDim >= 160dp` 时 `bigOpacity = 0f` 且 `IosMenus` 列表滑选默认关闭表面光斑）。
- **非玻璃触发源统一模板（`SettingsPickerRow`）**：实体按钮、无底框 `···`、设置行尾文字展开 Popover 时，**必须**传入与静止态一致的 `anchorContent`（或提供 `anchorContent` 兜底防止独立渲染时 `anchorPortal == null` 锚点变白）、完整 `anchorBoundsInRoot`、`anchorCornerDp = 16.dp`、`tintOverride = Color.Unspecified`，并用 `onOrbVisibilityChanged` 控制整块触发区 `alpha`。
- **阅读器大卡片 `largeSheetMode` 单实体圆球融胶囊规范（已由单测守门）**：
  - 保留 `largeSheetMode` 高阻尼无发跳隔离（`damping 0.92–0.96, kick = 0, sourceKick <= 3.5dp`），**严禁落位二次抖动回弹**；
  - 开关节奏对齐发现页舒展手感（`SheetOpenSpring = 0.364s`、`SheetCloseMainSpring = 0.448s`）；收起采用 Glasmio 最新单实体同频公式（去 `recoilY/merge^3` 漂移、隐藏态 `sourceX/Y` 从圆球中心出发、快速 `0.28s` 收方成 1:1 饱满圆球，再由基部向两侧铺展并经 `20dp smin` 水滴颈部融入横向胶囊），**严禁**对宽胶囊锚点硬压成扁椭圆或用过快锚点弹簧扯成两个分离球；
  - 开启 `useNativeGlasmioOptics = true`（`44dp/9dp` 玻璃壳液态透镜 + `8.0dp` 散焦），高不透明阅读器底漆（`alpha > 0.72`）在圆球段按 `baseTMat²` 平滑退回通透液态玻璃同时靠 `thickGlassT` 保持厚玻璃散射；内容层采用 **等比 cover 居中缩放 + `TileMode.CLAMP` 纯散焦模糊**（仅裁在 `panelRect` 圆球内），**严禁**在 2.1:1 高面板内容层叠加 `FOREGROUND_MORPH_LENS_AGSL` 以防小缩放直线切边。

---

## 4. Android 16 / HWUI / RenderNode 高频工程避坑清单

1. **阴影外扩框物理视口裁切律（防贴边/收起 ~26px 折射横跳）**：`SinglePassAgslLiquidGlass`、`SinglePassAgslPopoverGlassLayer` 与 `LiquidGlassContactGroup` 在计算 `computeClampedBackdropSampleOrigin` 之前，**必须**先经 `computeTrimmedContactGroupBox` 将阴影外扩局部框裁切回物理背景视口范围内，杜绝阅读器胶囊收起交接或屏幕边缘控件出现水平折射错位。
2. **子页底栏提升至 `z = 66f` 律（防 Hero 封面归位穿帮/白洞）**：所有带底部小 Dock 的二级推进页，底栏必须经 `SubpageBottomMiniDockPortal` 提升至根级 `z = 66f`（位于 `ReaderHeroBook = 65.5f` 与 `OnlineDetail = 65f` 之上）同步响应 `heroDockRetreatDepthProvider` 滑退，并与 `glassSceneBackdropWithHeroPatchFreeze` 配合，消除封面飞行回落时底栏穿透白洞。
3. **防 `RenderNode` 自引用环闪退**：位于 `.glassSceneBackdrop(...)` 录制子树内的子控件严禁再采样祖先 `LocalVitroBackdrop`；弹窗宿主必须挂载在同级外层。
4. **防 Android 16 HWUI 模糊挖穿变白板**：实时液态玻璃容器或其子树严禁使用 `CompositingStrategy.Offscreen + BlendMode.DstIn/DstOut`；边缘渐隐一律改用安全 AGSL 着色器或 `SrcOver` 同色渐变。
5. **防带投影胶囊显隐出现灰矩形块**：**任何**包着 `Chrome` 玻璃胶囊/圆球/小 Dock/Toast 的 `AnimatedVisibility` 或 `alpha` 动画容器，必须显式设 `CompositingStrategy.ModulateAlpha` + `wrapContentSize(unbounded = true)`（否则 `CompositingStrategy.Auto` 在 `alpha < 1f` 时把外投影硬裁成灰色方框）。
6. **防深色底栏亮封面透穿与氛围光突变**：书架/在读/标注/子页统一经 `MainListBottomScrollEdgeFadeHost` / `BottomMiniDockScrollEdgeFade` 处理底部渐隐；全站深色底栏氛围光克制在 `peakAlpha = 0.085f`；Tab 0 `waterfallSlideLayer` 深色下裁切至 `0.68h`；深浅模式/主题色/模糊度变化时，所有自定义氛围光与常驻 `PreBlur` 必须即时重烘不留旧色。
7. **防软键盘抬升残影与系统栏跳动**：底部抽屉 `imePadding()` 抬升时折射坐标须实时失效重绘；所有抽屉与页面边距强制用 `WindowInsets.statusBarsIgnoringVisibility` / `navigationBarsIgnoringVisibility` / `displayCutout`。
8. **防划词首写重置 & 详情页循环拦截**：划词 `panelMode` 禁以 `existingAnnotation?.id` 作为 `remember` 键；详情页「继续阅读」直达阅读器统一调用 `LocalDirectBookLaunchTracker`。
