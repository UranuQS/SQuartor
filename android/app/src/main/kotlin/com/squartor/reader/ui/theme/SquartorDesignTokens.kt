package com.squartor.reader.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.appleOpticalTracking

/**
 * Single source of truth for SQuartor UI Design Tokens, kept 1:1 with root `DESIGN.md`
 * (verified automatically by `GlassArchitectureGuardrailTest`).
 *
 * New and refactored UI components should consume semantic/component tokens here instead of
 * hardcoding ad-hoc `dp`/`sp`/`spring`/`zIndex` magic numbers.
 */
object SquartorSurfaces {
    val OpenCanvasLight: Color = Color(0xFFFFFFFF)
    val OpenCanvasDark: Color = Color(0xFF000000)

    val GroupedCanvasLight: Color = Color(0xFFFFFFFF)
    val GroupedCanvasDark: Color = Color(0xFF000000)

    val TonalCardLight: Color = Color(0xFFFFFFFF)
    val TonalCardDark: Color = Color(0xFF17181E)
    val TonalCardLightShadowTint: Color = Color(0xFF0A0D16)
    val TonalCardLightShadowAlpha: Float = 0.095f
    val TonalCardLightShadowSpread: Dp = 15.dp
    val TonalBorderLight: Color = Color.Transparent
    val TonalBorderDark: Color = Color.Transparent
    val TonalBorderWidth: Dp = 0.dp

    val InsetCardLight: Color = Color(0xFFFFFFFF)
    val InsetCardDark: Color = Color(0xFF25252A)
    val InsetOrbDark: Color = Color(0xFF2C2C32)

    val HairlineWidth: Dp = 0.5.dp
    val HairlineLight: Color = Color.Black.copy(alpha = 0.065f)
    val HairlineDark: Color = Color.White.copy(alpha = 0.08f)

    val SegmentedTrackLight: Color = Color(0x1F767680)
    val SegmentedTrackDark: Color = Color(0x3D767680)

    val DangerLight: Color = Color(0xFFD9383A)
    val DangerDark: Color = Color(0xFFFF5C5C)
    val SuccessLight: Color = Color(0xFF2E9E5B)
    val SuccessDark: Color = Color(0xFF34C759)

    const val SheetScrimAlphaLight: Float = 0.14f
    const val SheetScrimAlphaDark: Float = 0.30f
    const val ModalScrimAlphaLight: Float = 0.24f
    const val ModalScrimAlphaDark: Float = 0.44f
    const val DarkBottomAmbientPeakAlpha: Float = 0.085f
    const val DisabledAlpha: Float = 0.38f

    fun openCanvas(isLight: Boolean): Color = if (isLight) OpenCanvasLight else OpenCanvasDark
    fun groupedCanvas(isLight: Boolean): Color = if (isLight) GroupedCanvasLight else GroupedCanvasDark
    fun insetCard(isLight: Boolean): Color = if (isLight) InsetCardLight else InsetCardDark
    fun hairline(isLight: Boolean): Color = if (isLight) HairlineLight else HairlineDark
    fun danger(isLight: Boolean): Color = if (isLight) DangerLight else DangerDark
    fun success(isLight: Boolean): Color = if (isLight) SuccessLight else SuccessDark
}

object SquartorSpacing {
    val Xxs: Dp = 4.dp
    val Xs: Dp = 8.dp
    val Sm: Dp = 12.dp
    val Md: Dp = 16.dp
    val ScreenHorizontal: Dp = 16.dp
    val ReaderTopHorizontal: Dp = 16.dp
    val SectionGap: Dp = 18.dp
    val GridColumnGap: Dp = 10.5.dp
    val Lg: Dp = 24.dp
    val Xl: Dp = 32.dp
}

object SquartorDimensions {
    val TopBarHeight: Dp = 44.dp
    val TopBarOffset: Dp = 10.dp
    val MiniDockHeight: Dp = 44.dp
    val MiniDockInnerPadding: Dp = 4.dp
    val MiniDockOverflowPad: Dp = 18.dp
    val ReaderDockHeight: Dp = 54.dp
    val MainDockHeight: Dp = 62.dp
    val MainDockOrbSize: Dp = 58.dp
    val MainDockOrbGap: Dp = 10.dp
    val MainDockBottomMargin: Dp = 20.dp

    val PrimaryCtaHeight: Dp = 48.dp
    val MinTouchTarget: Dp = 44.dp
    val SystemEdgeReserve: Dp = 36.dp
    val CoverRimWidth: Dp = 0.6.dp

    val RowCompact: Dp = 48.dp
    val RowStandard: Dp = 56.dp
    val RowSource: Dp = 60.dp

    val SheetTopBarHeight: Dp = 36.dp
    val SheetActionOrbSize: Dp = 34.dp
    val SheetGrabberWidth: Dp = 36.dp
    val SheetGrabberHeight: Dp = 5.dp

    val CommentAvatarSize: Dp = 36.dp
    val CommentAvatarStart: Dp = 20.dp

    val BatchSlotWidth: Dp = 48.dp
    val BatchRowHorizontalPadding: Dp = 6.dp
}

object SquartorRadius {
    val CoverPosterTile: Dp = 0.dp
    val CoverSeriesList: Dp = 12.dp
    val CoverSmall: Dp = 8.dp
    val CoverGrid: Dp = 10.dp
    val CoverList: Dp = 12.dp
    val CoverHero: Dp = 13.dp
    val CoverDetail: Dp = 16.dp

    val Card: Dp = 18.dp
    val InsetGroup: Dp = 20.dp
    val SettingsGroup: Dp = 26.dp
    val Popover: Dp = 26.dp
    val BottomSheet: Dp = 30.dp
    val DeckSheet: Dp = 32.dp

    /** Concentric inner corner radius matching `R_inner = max(minRadius, outer - padding)`. */
    fun concentricInner(outer: Dp, padding: Dp, minRadius: Dp = 8.dp): Dp {
        val raw = outer - padding
        return if (raw > minRadius) raw else minRadius
    }
}

object SquartorIconSizes {
    val Micro: Dp = 11.dp
    val Inline: Dp = 16.dp
    val Menu: Dp = 18.dp
    val Bar: Dp = 20.dp
    val Dock: Dp = 23.dp
    val EmptyBadge: Dp = 26.dp
}

object SquartorTypography {
    internal val BasePageHero: TextStyle = TextStyle(
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = appleOpticalTracking(30.sp, isCjk = true),
    )

    internal val BaseTopBarTitle: TextStyle = TextStyle(
        fontSize = 19.5.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = appleOpticalTracking(19.5.sp, isCjk = true),
    )

    internal val BaseSheetTitle: TextStyle = TextStyle(
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = appleOpticalTracking(17.sp, isCjk = true),
    )

    internal val BaseCardTitle: TextStyle = TextStyle(
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold,
    )

    internal val BaseBody: TextStyle = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
    )

    internal val BaseSubhead: TextStyle = TextStyle(
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Medium,
    )

    internal val BaseCaption: TextStyle = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
    )

    internal val BaseMicroBadge: TextStyle = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )

    @Composable
    private fun withActiveUiFont(base: TextStyle): TextStyle {
        val fontFamily = LocalSquartorUiFontFamily.current
        return if (fontFamily === FontFamily.Default) base else base.copy(fontFamily = fontFamily)
    }

    val PageHero: TextStyle
        @Composable get() = withActiveUiFont(BasePageHero)

    val TopBarTitle: TextStyle
        @Composable get() = withActiveUiFont(BaseTopBarTitle)

    val SheetTitle: TextStyle
        @Composable get() = withActiveUiFont(BaseSheetTitle)

    val CardTitle: TextStyle
        @Composable get() = withActiveUiFont(BaseCardTitle)

    val Body: TextStyle
        @Composable get() = withActiveUiFont(BaseBody)

    val Subhead: TextStyle
        @Composable get() = withActiveUiFont(BaseSubhead)

    val Caption: TextStyle
        @Composable get() = withActiveUiFont(BaseCaption)

    val MicroBadge: TextStyle
        @Composable get() = withActiveUiFont(BaseMicroBadge)

    fun TextStyle.tabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")
}

object SquartorMotion {
    /** Canonical Glasmio size-adaptive outward press puff & dual-layer AGSL press glow parameters. */
    const val GlasmioOrbMaxPressScale: Float = 1.24f
    const val GlasmioCompactLiftDp: Float = 16f
    const val GlasmioQuickTapHoldMs: Long = 85L
    const val GlasmioDragStretchMaxExtra: Float = 0.075f
    const val GlasmioPressGlowAttackStiffness: Float = 3947.84f
    const val GlasmioPressGlowReleaseStiffness: Float = 157.91f
    const val GlasmioMinDropletLiftSeconds: Float = 0.22f
    const val GlasmioLiftArrivalDp: Float = 8f

    val GlasmioPressGlowAttack: SpringSpec<Float> =
        spring(dampingRatio = 1.0f, stiffness = GlasmioPressGlowAttackStiffness)
    val GlasmioPressGlowRelease: SpringSpec<Float> =
        spring(dampingRatio = 1.0f, stiffness = GlasmioPressGlowReleaseStiffness)
    val GlasmioLensLiftUp: SpringSpec<Float> = spring(dampingRatio = 0.88f, stiffness = 1350f)
    val GlasmioLensLiftDown: SpringSpec<Float> = spring(dampingRatio = 1.0f, stiffness = 631.6547f)
    val GlasmioTrackingCenter: SpringSpec<Float> = spring(dampingRatio = 0.85f, stiffness = 986.9604f)
    val GlasmioMainRestingCenter: SpringSpec<Float> = spring(dampingRatio = 0.85f, stiffness = 246.7401f)
    val GlasmioMiniRestingCenter: SpringSpec<Float> = spring(dampingRatio = 0.90f, stiffness = 246.7401f)

    val MicroPress: SpringSpec<Float> = spring(dampingRatio = 0.62f, stiffness = 460f)
    val SegmentedSwitch: SpringSpec<Float> = spring(dampingRatio = 0.78f, stiffness = 440f)
    val ListReorder: SpringSpec<Float> = spring(dampingRatio = 0.86f, stiffness = 420f)
    val CurtainExpand: SpringSpec<Float> = spring(dampingRatio = 0.86f, stiffness = 420f)
    val CurtainCollapse: SpringSpec<Float> = spring(dampingRatio = 0.90f, stiffness = 460f)
    val SubpageEnter: SpringSpec<Float> = spring(dampingRatio = 0.88f, stiffness = 380f)
    val SubpageExit: SpringSpec<Float> = spring(dampingRatio = 1.0f, stiffness = 420f)
    val SubpageCancel: SpringSpec<Float> = spring(dampingRatio = 0.86f, stiffness = 460f)
    val OverscrollRebound: SpringSpec<Float> = spring(dampingRatio = 0.62f, stiffness = 420f)
    val HeroOpen: SpringSpec<Float> = spring(dampingRatio = 0.96f, stiffness = 230f)
    val HeroClose: SpringSpec<Float> = spring(
        dampingRatio = 0.96f,
        stiffness = 280f,
        visibilityThreshold = HeroCloseVisibilityThreshold,
    )

    /**
     * Canonical full-app bottom Dock retreat (down) & rise (up) physical springs shared 1:1 across
     * Reader Hero, Online Detail, Annotations Zoom, Bookshelf Series Modal, and all Subpages.
     */
    const val DockRetreatOpenDamping: Float = 1.0f
    const val DockRetreatOpenStiffness: Float = 420f
    const val DockRetreatCloseDamping: Float = 0.92f
    const val DockRetreatCloseStiffness: Float = 220f
    const val DockRetreatRiseDepthThreshold: Float = 0.62f
    const val DockRetreatVisibilityThreshold: Float = 0.0005f
    val DockRetreatTravelDp: Dp = 176.dp

    val DockRetreatDown: SpringSpec<Float> = spring(
        dampingRatio = DockRetreatOpenDamping,
        stiffness = DockRetreatOpenStiffness,
        visibilityThreshold = DockRetreatVisibilityThreshold,
    )
    val DockRetreatUp: SpringSpec<Float> = spring(
        dampingRatio = DockRetreatCloseDamping,
        stiffness = DockRetreatCloseStiffness,
        visibilityThreshold = DockRetreatVisibilityThreshold,
    )

    const val HeroCloseVisibilityThreshold: Float = 0.0005f
    const val PredictiveBackEnterSettleThreshold: Float = 0.985f
    const val PredictiveBackSmoothOmega: Float = 38f
    const val PredictiveBackParallaxRatio: Float = 0.33f

    const val CurtainFadeInMs: Int = 220
    const val CurtainFadeOutMs: Int = 150
    const val SkeletonFadeOutMs: Int = 160
    const val ContentFadeInMs: Int = 240
    const val ScrollEdgeFadeOutMs: Int = 160

    const val SolidRowPressScale: Float = 0.968f
    val OverscrollMaxPull: Dp = 36.dp
    val StandardGlassDragPull: Dp = 16.dp
}

/**
 * Canonical global root z-index bands preventing cross-screen overlay collisions.
 * Kept 1:1 with `DESIGN.md` YAML `z_layers`.
 */
object SquartorZLayer {
    const val ContentBase: Float = 0f
    const val SeriesInner: Float = 24f
    const val Subpage: Float = 28f
    const val ReaderFootnote: Float = 30f
    const val OnlineDetail: Float = 65f
    const val ReaderHeroBook: Float = 65.5f
    const val MainDock: Float = 66f
    const val FolderImport: Float = 67.5f
    const val AnnotationZoom: Float = 68f
    const val Popover: Float = 69f
    const val PopoverConfirm: Float = 69.5f
    const val PopoverPrompt: Float = 69.8f
    const val ReaderHeroAnnotation: Float = 70f
    const val AudiobookMiniBar: Float = 72f
    const val DetailSheet: Float = 84f
    const val RootModal: Float = 85f
    const val ReaderDetailOverlay: Float = 88f
    const val AudiobookFullScreen: Float = 92f
    const val PerfHud: Float = 98f
    const val ThemeRevealPrewarm: Float = 999f
}

/**
 * Component-tier parameter presets binding UI role -> canonical Liquid Glass variant,
 * container height, icon size, Glasmio outward press puff mode, and unified 2D pull limit.
 */
@Immutable
enum class SquartorGlassTier(
    val glassVariant: Ios27GlassVariant,
    val height: Dp,
    val iconSize: Dp,
    val adaptivePressPuff: Boolean,
    val maxPressScale: Float,
    val maxPull: Dp,
) {
    TopBarOrb(
        glassVariant = Ios27GlassVariant.Chrome,
        height = SquartorDimensions.TopBarHeight,
        iconSize = SquartorIconSizes.Bar,
        adaptivePressPuff = true,
        maxPressScale = SquartorMotion.GlasmioOrbMaxPressScale,
        maxPull = SquartorMotion.StandardGlassDragPull,
    ),
    TopBarCapsule(
        glassVariant = Ios27GlassVariant.Chrome,
        height = SquartorDimensions.TopBarHeight,
        iconSize = SquartorIconSizes.Bar,
        adaptivePressPuff = true,
        maxPressScale = SquartorMotion.GlasmioOrbMaxPressScale,
        maxPull = SquartorMotion.StandardGlassDragPull,
    ),
    MiniDock(
        glassVariant = Ios27GlassVariant.Chrome,
        height = SquartorDimensions.MiniDockHeight,
        iconSize = SquartorIconSizes.Bar,
        adaptivePressPuff = true,
        maxPressScale = SquartorMotion.GlasmioOrbMaxPressScale,
        maxPull = SquartorMotion.StandardGlassDragPull,
    ),
    BatchMultiSelectDock(
        glassVariant = Ios27GlassVariant.Chrome,
        height = SquartorDimensions.MiniDockHeight,
        iconSize = SquartorIconSizes.Bar,
        adaptivePressPuff = true,
        maxPressScale = SquartorMotion.GlasmioOrbMaxPressScale,
        maxPull = SquartorMotion.StandardGlassDragPull,
    ),
    MainDock(
        glassVariant = Ios27GlassVariant.Chrome,
        height = SquartorDimensions.MainDockHeight,
        iconSize = SquartorIconSizes.Dock,
        adaptivePressPuff = true,
        maxPressScale = SquartorMotion.GlasmioOrbMaxPressScale,
        maxPull = SquartorMotion.StandardGlassDragPull,
    ),
    ReaderOrb(
        glassVariant = Ios27GlassVariant.ReaderControl,
        height = SquartorDimensions.TopBarHeight,
        iconSize = SquartorIconSizes.Bar,
        adaptivePressPuff = true,
        maxPressScale = SquartorMotion.GlasmioOrbMaxPressScale,
        maxPull = SquartorMotion.StandardGlassDragPull,
    ),
    ReaderDockCapsule(
        glassVariant = Ios27GlassVariant.ReaderControl,
        height = SquartorDimensions.ReaderDockHeight,
        iconSize = SquartorIconSizes.Bar,
        adaptivePressPuff = true,
        maxPressScale = SquartorMotion.GlasmioOrbMaxPressScale,
        maxPull = SquartorMotion.StandardGlassDragPull,
    ),
    Popover(
        glassVariant = Ios27GlassVariant.Chrome,
        height = Dp.Unspecified,
        iconSize = SquartorIconSizes.Menu,
        adaptivePressPuff = false,
        maxPressScale = 1f,
        maxPull = 0.dp,
    ),
    BottomSheet(
        glassVariant = Ios27GlassVariant.ReaderSheet,
        height = Dp.Unspecified,
        iconSize = SquartorIconSizes.Bar,
        adaptivePressPuff = false,
        maxPressScale = 1f,
        maxPull = 0.dp,
    ),
    GlassCard(
        glassVariant = Ios27GlassVariant.Card,
        height = Dp.Unspecified,
        iconSize = SquartorIconSizes.Bar,
        adaptivePressPuff = true,
        maxPressScale = SquartorMotion.GlasmioOrbMaxPressScale,
        maxPull = SquartorMotion.StandardGlassDragPull,
    ),
}
