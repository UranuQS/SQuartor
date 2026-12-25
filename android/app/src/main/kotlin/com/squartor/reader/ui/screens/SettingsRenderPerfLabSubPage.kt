package com.squartor.reader.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.LabPreBlurResolution
import com.squartor.reader.ui.glass.LabWaterfallMode
import com.squartor.reader.ui.glass.RenderPerfLabState

@Composable
internal fun RenderPerfLabSubPage(
    @Suppress("UNUSED_PARAMETER") style: ReadingStyle,
    palette: AppPalette,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current

    val preBlurResOptions = remember { LabPreBlurResolution.entries.map { it to it.label } }
    val waterfallOptions = remember { LabWaterfallMode.entries.map { it to it.label } }

    SubPageScaffold(
        title = "渲染与性能实验室",
        palette = palette,
        onBack = onBack,
    ) {
        SettingsTonalSection(
            header = "观测与快捷操作",
            palette = palette,
        ) {
            SettingsToggleRow(
                title = "实时性能监控浮窗",
                subtitle = "显示 FPS、峰值帧耗时、功耗、CPU 及 GPU 负载（仅本机生效）",
                checked = RenderPerfLabState.showFpsHud,
                palette = palette,
                onCheckedChange = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.updateShowFpsHud(context, it)
                },
            )
            SettingsRowDivider(palette)
            SettingsActionRow(
                title = "一键开启全部实验优化",
                palette = palette,
                accentTitle = true,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.applyAllExperimentalPerfTweaks(context)
                },
            )
            SettingsRowDivider(palette)
            SettingsActionRow(
                title = "恢复默认配置",
                palette = palette,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.resetToDefaults(context)
                },
            )
        }

        SettingsTonalSection(
            header = "基础渲染策略",
            palette = palette,
        ) {
            SettingsPickerRow(
                title = "共享预模糊分辨率",
                subtitle = RenderPerfLabState.preBlurResolution.desc,
                options = preBlurResOptions,
                selected = RenderPerfLabState.preBlurResolution,
                palette = palette,
                onSelect = { next ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.updatePreBlurResolution(context, next)
                },
            )
            SettingsRowDivider(palette)
            SettingsPickerRow(
                title = "背景瀑布流模式",
                subtitle = RenderPerfLabState.waterfallMode.desc,
                options = waterfallOptions,
                selected = RenderPerfLabState.waterfallMode,
                palette = palette,
                onSelect = { next ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.updateWaterfallMode(context, next)
                },
            )
        }

        SettingsTonalSection(
            header = "帧率与功耗实验",
            palette = palette,
        ) {
            SettingsToggleRow(
                title = "转场复用完整闲时金字塔",
                subtitle = "在读/书架动态瀑布流起飞直接复用 4 层闲时硬件位图，省去首帧录屏与 L1 模糊",
                checked = RenderPerfLabState.heroFullIdlePyramidOnDynamicWaterfall,
                palette = palette,
                onCheckedChange = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.updateHeroFullIdlePyramidOnDynamicWaterfall(context, it)
                },
            )
            SettingsRowDivider(palette)
            SettingsToggleRow(
                title = "滚动期预模糊降频",
                subtitle = "列表与海报墙滑动时双带预模糊间隔由 28ms 放宽至 52ms，降低高速滚动 GPU 尖峰",
                checked = RenderPerfLabState.throttlePreBlurDuringScroll,
                palette = palette,
                onCheckedChange = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.updateThrottlePreBlurDuringScroll(context, it)
                },
            )
            SettingsRowDivider(palette)
            SettingsToggleRow(
                title = "动态瀑布流 24fps 节流",
                subtitle = "首页顶部慢漂瀑布流由约 37fps 降至约 24fps，降低待机 GPU 占用与功耗",
                checked = RenderPerfLabState.waterfallLowFps24,
                palette = palette,
                onCheckedChange = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.updateWaterfallLowFps24(context, it)
                },
            )
            SettingsRowDivider(palette)
            SettingsToggleRow(
                title = "阅读器 HUD 落位后初始化",
                subtitle = "开阅读器飞行期间延后挂载 HUD 与预模糊层，展开落位后再初始化削减首帧卡顿",
                checked = RenderPerfLabState.deferReaderHudInitUntilSettled,
                palette = palette,
                onCheckedChange = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.updateDeferReaderHudInitUntilSettled(context, it)
                },
            )
        }
    }
}
