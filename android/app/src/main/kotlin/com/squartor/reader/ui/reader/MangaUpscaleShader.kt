package com.squartor.reader.ui.reader

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import kotlin.math.roundToInt

/**
 * Real-time manga line-art enhancement presets for [Modifier.mangaRealtimeEnhance].
 */
enum class MangaEnhancePreset(
    val label: String,
    val strength: Float,
    val storageKey: String,
) {
    Off("关", 0f, "off"),
    Subtle("轻柔", 0.45f, "subtle"),
    Standard("标准", 0.72f, "standard"),
    Crisp("锐利", 0.95f, "crisp"),
    ;

    companion object {
        fun fromStorageKey(key: String?): MangaEnhancePreset {
            val norm = key?.trim()?.lowercase() ?: return Standard
            return entries.firstOrNull {
                it.storageKey == norm || it.name.lowercase() == norm
            } ?: Standard
        }
    }
}

/**
 * Resolved GPU uniform parameters for the AGSL Anime4K-lite manga enhancement pass.
 */
data class MangaUpscaleParams(
    val active: Boolean,
    val strength: Float,
    val edgeThinning: Float,
    val antiAlias: Float,
    val stepPx: Float,
)

/**
 * Checks whether the current runtime can safely run the Android 13+ AGSL manga enhancement shader.
 */
internal fun supportsMangaRealtimeShader(
    sdkInt: Int = Build.VERSION.SDK_INT,
    isPowerSave: Boolean = false,
    isRobolectric: Boolean = false,
): Boolean = sdkInt >= Build.VERSION_CODES.TIRAMISU && !isPowerSave && !isRobolectric

/**
 * Pure JVM-testable resolver mapping user toggle + strength into clamped AGSL shader uniforms.
 * Gracefully disables enhancement below API 33, under power-save mode, or at near-zero strength.
 */
internal fun resolveMangaUpscaleParams(
    enabled: Boolean,
    strength: Float,
    density: Float = 3f,
    isPowerSave: Boolean = false,
    sdkInt: Int = Build.VERSION_CODES.TIRAMISU,
    isRobolectric: Boolean = false,
): MangaUpscaleParams {
    val safeStrength = if (strength.isFinite()) strength.coerceIn(0f, 1f) else 0f
    val canRun = enabled &&
        safeStrength > 0.01f &&
        supportsMangaRealtimeShader(
            sdkInt = sdkInt,
            isPowerSave = isPowerSave,
            isRobolectric = isRobolectric,
        )
    if (!canRun) {
        return MangaUpscaleParams(
            active = false,
            strength = 0f,
            edgeThinning = 0f,
            antiAlias = 0f,
            stepPx = 1f,
        )
    }
    val safeDensity = if (density.isFinite()) density.coerceIn(1f, 5f) else 3f
    // Slightly wider sampling stride on ultra-high-DPI displays keeps 3x3 neighborhood aligned with
    // scanned ink stroke edges without overshooting thin speech-bubble kanji.
    val stepPx = (0.85f + (safeDensity - 1f) * 0.12f).coerceIn(0.85f, 1.30f)
    val edgeThinning = (0.18f + safeStrength * 0.34f).coerceIn(0f, 0.55f)
    val antiAlias = (0.20f + safeStrength * 0.35f).coerceIn(0f, 0.58f)
    return MangaUpscaleParams(
        active = true,
        strength = safeStrength,
        edgeThinning = edgeThinning,
        antiAlias = antiAlias,
        stepPx = stepPx,
    )
}

/**
 * Lightweight single-pass (9-tap 3x3) AGSL shader inspired by Anime4K + Contrast-Adaptive Sharpening:
 * - Sobel gradient coherence gate distinguishes continuous ink strokes / dialogue kanji from 1px
 *   halftone screentone dots, avoiding moiré noise amplification.
 * - Dark-line crispness push sharpens blurry low-resolution scanned line edges.
 * - Anti-ringing neighborhood clamping strictly bounds output within local 3x3 RGB extrema so
 *   high-contrast black-on-white speech bubbles never develop bright halos.
 * - Edge-directed tangent smoothing softens jagged diagonal stair-stepping.
 */
internal const val AGSL_MANGA_ANIME4K_ENHANCE_SHADER: String = """
uniform shader uContent;
uniform float uStrength;
uniform float uEdgeThinning;
uniform float uAntiAlias;
uniform float uStepPx;

half calcLuma(half3 rgb) {
    return dot(rgb, half3(0.2126, 0.7152, 0.0722));
}

half4 main(float2 fragCoord) {
    half4 mc4 = uContent.eval(fragCoord);
    if (uStrength <= 0.005 || mc4.a <= 0.001) {
        return mc4;
    }

    float s = max(uStepPx, 0.5);
    half3 mc = mc4.rgb;
    half3 tl = uContent.eval(fragCoord + float2(-s, -s)).rgb;
    half3 tc = uContent.eval(fragCoord + float2(0.0, -s)).rgb;
    half3 tr = uContent.eval(fragCoord + float2(s, -s)).rgb;
    half3 ml = uContent.eval(fragCoord + float2(-s, 0.0)).rgb;
    half3 mr = uContent.eval(fragCoord + float2(s, 0.0)).rgb;
    half3 bl = uContent.eval(fragCoord + float2(-s, s)).rgb;
    half3 bc = uContent.eval(fragCoord + float2(0.0, s)).rgb;
    half3 br = uContent.eval(fragCoord + float2(s, s)).rgb;

    half lTL = calcLuma(tl);
    half lTC = calcLuma(tc);
    half lTR = calcLuma(tr);
    half lML = calcLuma(ml);
    half lMC = calcLuma(mc);
    half lMR = calcLuma(mr);
    half lBL = calcLuma(bl);
    half lBC = calcLuma(bc);
    half lBR = calcLuma(br);

    // Local 3x3 bounds for zero-halo CAS clamping
    half3 minC = min(mc, min(min(min(tl, tr), min(bl, br)), min(min(tc, bc), min(ml, mr))));
    half3 maxC = max(mc, max(max(max(tl, tr), max(bl, br)), max(max(tc, bc), max(ml, mr))));
    half minL = min(lMC, min(min(min(lTL, lTR), min(lBL, lBR)), min(min(lTC, lBC), min(lML, lMR))));
    half maxL = max(lMC, max(max(max(lTL, lTR), max(lBL, lBR)), max(max(lTC, lBC), max(lML, lMR))));
    half localContrast = maxL - minL;

    // Flat paper or pure ink fill: early exit keeps GPU work minimal
    if (localContrast < 0.025) {
        return mc4;
    }

    // Sobel edge gradient + coherence gate to protect manga halftone screentone from moire
    float gx = float((-lTL - 2.0 * lML - lBL) + (lTR + 2.0 * lMR + lBR));
    float gy = float((-lTL - 2.0 * lTC - lTR) + (lBL + 2.0 * lBC + lBR));
    float gradMag = sqrt(gx * gx + gy * gy);
    float coherence = smoothstep(0.18, 0.62, gradMag / (float(localContrast) * 2.4 + 0.02));
    float edgeMask = coherence * smoothstep(0.03, 0.16, float(localContrast));

    // 3x3 Gaussian blur and contrast-adaptive high-frequency sharpening
    half3 gauss = (mc * 4.0 + (tc + bc + ml + mr) * 2.0 + (tl + tr + bl + br)) * 0.0625;
    half3 sharpened = mc + (mc - gauss) * half((0.65 + uStrength * 0.95) * edgeMask);

    // Anime4K-inspired dark-line refinement: pull soft gray fringes cleanly toward ink or paper
    half darkSpan = max(lMC - minL, 0.0);
    half brightSpan = max(maxL - lMC, 0.0);
    half darkWeight = smoothstep(0.04, 0.35, darkSpan) * smoothstep(0.04, 0.45, brightSpan);
    half3 lineRefined = (darkSpan < brightSpan)
        ? mix(sharpened, minC, half(uEdgeThinning * edgeMask * float(darkWeight)))
        : mix(sharpened, maxC, half(uEdgeThinning * 0.55 * edgeMask * float(darkWeight)));

    // Edge-directed anti-aliasing along dominant tangent direction (smooths diagonal jaggies)
    float absX = abs(gx);
    float absY = abs(gy);
    half3 tangentAvg;
    if (absX > absY * 1.45) {
        tangentAvg = (tc + bc) * 0.5;
    } else if (absY > absX * 1.45) {
        tangentAvg = (ml + mr) * 0.5;
    } else if (gx * gy > 0.0) {
        tangentAvg = (tr + bl) * 0.5;
    } else {
        tangentAvg = (tl + br) * 0.5;
    }
    float diagRatio = min(absX, absY) / (max(absX, absY) + 0.001);
    float aaFactor = uAntiAlias * edgeMask * smoothstep(0.25, 0.85, diagRatio) * 0.42;
    half3 aaBlended = mix(lineRefined, tangentAvg, half(aaFactor));

    // Strict anti-ringing clamp to 3x3 neighborhood extrema
    half3 clamped = clamp(aaBlended, minC, maxC);
    half3 finalRgb = mix(mc, clamped, half(uStrength));
    return half4(finalRgb, mc4.a);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class MangaUpscaleRenderEffectCache {
    var lastStrengthQuant = -1
    var lastThinningQuant = -1
    var lastAaQuant = -1
    var lastStepQuant = -1
    var cachedEffect: RenderEffect? = null

    fun getOrCreate(
        shader: RuntimeShader,
        params: MangaUpscaleParams,
    ): RenderEffect {
        val sQ = (params.strength * 100f).roundToInt()
        val tQ = (params.edgeThinning * 100f).roundToInt()
        val aQ = (params.antiAlias * 100f).roundToInt()
        val pQ = (params.stepPx * 100f).roundToInt()
        val existing = cachedEffect
        if (existing != null &&
            lastStrengthQuant == sQ &&
            lastThinningQuant == tQ &&
            lastAaQuant == aQ &&
            lastStepQuant == pQ
        ) {
            return existing
        }
        shader.setFloatUniform("uStrength", params.strength)
        shader.setFloatUniform("uEdgeThinning", params.edgeThinning)
        shader.setFloatUniform("uAntiAlias", params.antiAlias)
        shader.setFloatUniform("uStepPx", params.stepPx)
        val created = AndroidRenderEffect.createRuntimeShaderEffect(
            shader,
            "uContent",
        ).asComposeRenderEffect()
        lastStrengthQuant = sQ
        lastThinningQuant = tQ
        lastAaQuant = aQ
        lastStepQuant = pQ
        cachedEffect = created
        return created
    }
}

/**
 * Suspends the real-time AGSL Anime4K manga sharpen shader during Hero open/close flight
 * (`!immersiveReady || isClosing`) so full-screen multi-tap convolution never stalls 144Hz
 * Hero transition frames; restores immediately once the reader settles for stationary reading.
 */
internal val LocalSuspendMangaEnhanceShader = compositionLocalOf { false }

/**
 * Applies real-time AGSL Anime4K-inspired manga line sharpening & edge-directed anti-aliasing on
 * Android 13+ (API 33+). Gracefully degrades to a zero-overhead no-op below API 33, in power-save
 * mode, in Robolectric tests, during Hero transitions, or when [enabled] is false.
 */
fun Modifier.mangaRealtimeEnhance(
    enabled: Boolean,
    strength: Float = MangaEnhancePreset.Standard.strength,
): Modifier = composed {
    val powerSave = LocalPowerSaveMode.current
    val suspendForTransition = LocalSuspendMangaEnhanceShader.current
    val density = LocalDensity.current.density
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
    val effectiveEnabled = enabled && !suspendForTransition
    val params = remember(effectiveEnabled, strength, density, powerSave, isRobolectric) {
        resolveMangaUpscaleParams(
            enabled = effectiveEnabled,
            strength = strength,
            density = density,
            isPowerSave = powerSave,
            sdkInt = Build.VERSION.SDK_INT,
            isRobolectric = isRobolectric,
        )
    }

    if (!params.active || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        this
    } else {
        val shader = remember {
            runCatching { RuntimeShader(AGSL_MANGA_ANIME4K_ENHANCE_SHADER) }.getOrNull()
        }
        val effectCache = remember { MangaUpscaleRenderEffectCache() }
        if (shader == null) {
            this
        } else {
            val activeEffect = remember(shader, params) {
                effectCache.getOrCreate(shader, params)
            }
            this.graphicsLayer {
                renderEffect = activeEffect
                compositingStrategy = CompositingStrategy.Auto
            }
        }
    }
}
