package com.squartor.reader.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.LabHeroCardRenderMode
import com.squartor.reader.ui.glass.LabPreBlurResolution
import com.squartor.reader.ui.glass.LabWaterfallMode
import com.squartor.reader.ui.glass.RenderPerfLabState

/**
 * 临时「渲染与性能实验室」子页（统一视觉语言重构版）：
 * 全部切换为统一 `SubPageScaffold` + 午夜蓝/玉瓷玻璃分组卡 + 冰蓝 `Ios27GlassToggle` + 下拉选项。
 */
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
    val heroCardOptions = remember { LabHeroCardRenderMode.entries.map { it to it.label } }
    val topRowShape = remember { RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp) }
    val bottomRowShape = remember { RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp) }

    SubPageScaffold(
        title = "渲染与性能实验室",
        palette = palette,
        onBack = onBack,
    ) {
        // 分组 1：性能观测与快捷预设
        IosSettingsSection(
            header = "观测与快捷预设",
            footer = "开启 FPS 浮窗后可在不同预设间切换，直观对比书架与在读页流畅度。",
            palette = palette,
        ) {
            SettingsToggleRow(
                title = "实时 FPS 帧率浮窗",
                subtitle = "显示实时帧率与单帧最大耗时（绿 ≥130 / 黄 85–129 / 红 <85）",
                checked = RenderPerfLabState.showFpsHud,
                palette = palette,
                rowShape = topRowShape,
                onCheckedChange = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.updateShowFpsHud(context, it)
                },
            )
            SettingsRowDivider(palette)
            SettingsActionRow(
                title = "应用推荐流畅组合",
                palette = palette,
                accentTitle = true,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.applyRecommendedSmoothPreset(context)
                },
            )
            SettingsRowDivider(palette)
            SettingsActionRow(
                title = "还原上一版基线",
                palette = palette,
                rowShape = bottomRowShape,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.resetToBaseline(context)
                },
            )
        }

        // 分组 2：185Hz 液态玻璃渲染加速（P1）
        IosSettingsSection(
            header = "185Hz 渲染加速（P1）",
            palette = palette,
        ) {
            SettingsPickerRow(
                title = "P1a 共享预模糊分辨率",
                subtitle = RenderPerfLabState.preBlurResolution.desc,
                options = preBlurResOptions,
                selected = RenderPerfLabState.preBlurResolution,
                palette = palette,
                rowShape = topRowShape,
                onSelect = { next ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.updatePreBlurResolution(context, next)
                },
            )
            SettingsRowDivider(palette)
            SettingsToggleRow(
                title = "点击切 Tab 抬起折射液泡",
                subtitle = "液态玻璃与毛玻璃下点按切页同步抬起放大折射液滴",
                checked = RenderPerfLabState.tapLiftsDockDroplet,
                palette = palette,
                rowShape = bottomRowShape,
                onCheckedChange = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.updateTapLiftsDockDroplet(context, it)
                },
            )
        }

        // 分组 3：界面与视觉策略（P2 & P3）
        IosSettingsSection(
            header = "界面与视觉策略（P2 & P3）",
            palette = palette,
        ) {
            SettingsPickerRow(
                title = "P2 在读背景瀑布流",
                subtitle = RenderPerfLabState.waterfallMode.desc,
                options = waterfallOptions,
                selected = RenderPerfLabState.waterfallMode,
                palette = palette,
                rowShape = topRowShape,
                onSelect = { next ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.updateWaterfallMode(context, next)
                },
            )
            SettingsRowDivider(palette)
            SettingsPickerRow(
                title = "P3 在读大卡材质分级",
                subtitle = RenderPerfLabState.heroCardMode.desc,
                options = heroCardOptions,
                selected = RenderPerfLabState.heroCardMode,
                palette = palette,
                rowShape = bottomRowShape,
                onSelect = { next ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    RenderPerfLabState.updateHeroCardMode(context, next)
                },
            )
        }
    }
}
