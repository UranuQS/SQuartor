package com.squartor.reader.ui.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Single-Pass True-Refraction Multi-Body Contact-Fusion Liquid Glass AGSL Shader (API 33+):
 *
 * Renders up to 3 left-to-right adjacent rounded-capsule bodies (`uFrame0`, `uFrame1`, `uFrame2`)
 * in a single tight GPU pass with:
 * - Exact quadratic smooth-min (`smin`) metaball contact fusion strictly across active adjacent
 *   pairs `(0, 1)` and `(1, 2)` weighted by `uBlend * min(a_i, a_j)` (zero phantom bridge when any
 *   sibling hides or fades out, cleanly separated at rest at `8.dp` gap with `10.dp` `uBlend`,
 *   instant glistening liquid-mercury neck on Glasmio press-puff or 2D drag contact);
 * - Bit-for-bit optical parity with `TRUE_REFRACTION_SINGLE_AGSL` (cubic curved-bevel refraction,
 *   iOS 26/27 nonlinear pale/deep vibrancy curve, grazing specular rim, analytical outer shadow);
 * - Single-Pass AGSL `BigGlow + LittleGlow` illumination (body-masked `BigGlow` on the pressed
 *   control + unclipped `LittleGlow` radiating organically across the fused liquid neck).
 */
private const val TRUE_REFRACTION_FUSED_GROUP_AGSL = """
uniform shader backdrop;
uniform float2 uViewSize;
uniform float4 uFrame0;      // (cx, cy, hx, hy) in layer px
uniform float4 uFrame1;
uniform float4 uFrame2;
uniform float3 uAlphas;      // (a0, a1, a2) in 0..1
uniform float uCount;        // 1, 2, or 3 sorted left-to-right slots
uniform float uBlend;        // fusionSpacing in px (default 10.dp)
uniform float uDensity;
uniform float uBevel;
uniform float uDepth;
uniform float uSaturation;
uniform float uBrightness;
uniform float uDark;
uniform float uDimming;
uniform float uHighlight;
uniform float2 uLight;
uniform float4 uTint0;
uniform float4 uTint1;
uniform float4 uTint2;
uniform float3 uShadow;      // (spreadPx, offsetYPx, opacity)
uniform float4 uGlowPosRad;  // (cx, cy, rx, ry) in layer px
uniform float4 uGlowParams;  // (bigOpacity, littleOpacity, dodgeGain, pressedBodyIdx)

float sdCapsule(float2 p, float2 halfSize) {
    float r = min(halfSize.x, halfSize.y);
    float2 q = abs(p) - halfSize + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float2 outwardCapsule(float2 p, float2 halfSize) {
    float r = min(halfSize.x, halfSize.y);
    float2 q = abs(p) - halfSize + r;
    float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    if (q.x > 0.0 && q.y > 0.0) {
        return normalize(q) * s;
    }
    return q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y);
}

// Evaluates (sdPx, normalX, normalY, effAlpha) for up to 3 left-to-right sorted bodies.
float4 evalGroupField(float2 coord) {
    float d0 = 1e6;
    float d1 = 1e6;
    float d2 = 1e6;
    float2 n0 = float2(0.0, -1.0);
    float2 n1 = float2(0.0, -1.0);
    float2 n2 = float2(0.0, -1.0);

    bool act0 = uAlphas.x > 0.005;
    bool act1 = uCount >= 1.5 && uAlphas.y > 0.005;
    bool act2 = uCount >= 2.5 && uAlphas.z > 0.005;

    if (act0) {
        float2 p0 = coord - uFrame0.xy;
        d0 = sdCapsule(p0, uFrame0.zw);
        n0 = outwardCapsule(p0, uFrame0.zw);
    }
    if (act1) {
        float2 p1 = coord - uFrame1.xy;
        d1 = sdCapsule(p1, uFrame1.zw);
        n1 = outwardCapsule(p1, uFrame1.zw);
    }
    if (act2) {
        float2 p2 = coord - uFrame2.xy;
        d2 = sdCapsule(p2, uFrame2.zw);
        n2 = outwardCapsule(p2, uFrame2.zw);
    }

    float sd = d0;
    float2 dir = n0;
    float effA = act0 ? uAlphas.x : 0.0;

    if (act1) {
        if (!act0) {
            sd = d1;
            dir = n1;
            effA = uAlphas.y;
        } else {
            float k01 = uBlend * min(uAlphas.x, uAlphas.y);
            if (k01 > 0.05) {
                float h = clamp(0.5 + 0.5 * (sd - d1) / k01, 0.0, 1.0);
                sd = mix(sd, d1, h) - k01 * h * (1.0 - h);
                dir = mix(dir, n1, h);
                effA = mix(effA, uAlphas.y, h);
            } else if (d1 < sd) {
                sd = d1;
                dir = n1;
                effA = uAlphas.y;
            }
        }
    }

    if (act2) {
        if (!act0 && !act1) {
            sd = d2;
            dir = n2;
            effA = uAlphas.z;
        } else if (act1) {
            float k12 = uBlend * min(uAlphas.y, uAlphas.z);
            if (k12 > 0.05) {
                float h = clamp(0.5 + 0.5 * (sd - d2) / k12, 0.0, 1.0);
                sd = mix(sd, d2, h) - k12 * h * (1.0 - h);
                dir = mix(dir, n2, h);
                effA = mix(effA, uAlphas.z, h);
            } else if (d2 < sd) {
                sd = d2;
                dir = n2;
                effA = uAlphas.z;
            }
        } else if (d2 < sd) {
            // Middle slot hidden: keep outer slots strictly separate with zero phantom bridge.
            sd = d2;
            dir = n2;
            effA = uAlphas.z;
        }
    }

    return float4(sd, dir, effA);
}

// Evaluates smooth-blended per-slot tint matching the exact smin metaball factor of evalGroupField.
float4 evalGroupTint(float2 coord) {
    bool act0 = uAlphas.x > 0.005;
    bool act1 = uCount >= 1.5 && uAlphas.y > 0.005;
    bool act2 = uCount >= 2.5 && uAlphas.z > 0.005;
    if (!act1 && !act2) return uTint0;

    float d0 = act0 ? sdCapsule(coord - uFrame0.xy, uFrame0.zw) : 1e6;
    float d1 = act1 ? sdCapsule(coord - uFrame1.xy, uFrame1.zw) : 1e6;
    float d2 = act2 ? sdCapsule(coord - uFrame2.xy, uFrame2.zw) : 1e6;

    float sd = d0;
    float4 tint = act0 ? uTint0 : float4(0.0);

    if (act1) {
        if (!act0) {
            sd = d1;
            tint = uTint1;
        } else {
            float k01 = uBlend * min(uAlphas.x, uAlphas.y);
            if (k01 > 0.05) {
                float h = clamp(0.5 + 0.5 * (sd - d1) / k01, 0.0, 1.0);
                sd = mix(sd, d1, h) - k01 * h * (1.0 - h);
                tint = mix(tint, uTint1, h);
            } else if (d1 < sd) {
                sd = d1;
                tint = uTint1;
            }
        }
    }

    if (act2) {
        if (!act0 && !act1) {
            tint = uTint2;
        } else if (act1) {
            float k12 = uBlend * min(uAlphas.y, uAlphas.z);
            if (k12 > 0.05) {
                float h = clamp(0.5 + 0.5 * (sd - d2) / k12, 0.0, 1.0);
                tint = mix(tint, uTint2, h);
            } else if (d2 < sd) {
                tint = uTint2;
            }
        } else if (d2 < sd) {
            tint = uTint2;
        }
    }

    return tint;
}

half4 main(float2 coord) {
    float4 field = evalGroupField(coord);
    float sd = field.x;
    float2 dir = field.yz;
    float effA = clamp(field.w, 0.0, 1.0);

    float rawCover = clamp(0.5 - sd, 0.0, 1.0);
    float cover = rawCover * effA;

    float shadowA = 0.0;
    if (uShadow.z > 0.001 && rawCover < 0.999) {
        float sigma = max(uShadow.x * 0.5, 1.0);
        float4 belowField = evalGroupField(coord - float2(0.0, uShadow.y));
        float g = 1.0 / (1.0 + exp(clamp(1.702 * belowField.x / sigma, -12.0, 12.0)));
        shadowA = uShadow.z * g * (1.0 - rawCover) * clamp(belowField.w, 0.0, 1.0);
    }
    if (cover <= 0.001) {
        return shadowA > 0.001 ? half4(0.0, 0.0, 0.0, half(shadowA)) : half4(0.0);
    }

    float inset = max(-sd, 0.0);
    float rawDirLen = length(dir);
    // Glasmio a479f40: soften rim specular across liquid fusion necks where opposing lobe normals cancel.
    float neckHighlight = uCount >= 1.5 ? min(rawDirLen, 1.0) : 1.0;
    dir = dir / max(rawDirLen, 0.0001);
    float slope = 1.0 - clamp(inset / max(uBevel, 1.0), 0.0, 1.0);
    float2 shift = -dir * uDepth * slope * slope * slope;
    float2 samplePos = clamp(coord + shift, float2(0.5), uViewSize - 0.5);
    float3 color = backdrop.eval(samplePos).rgb;

    float3 weights = float3(0.2126, 0.7152, 0.0722);
    color = max(mix(float3(dot(color, weights)), color, uSaturation), 0.0);

    float facing = dot(dir, uLight);
    float rim = 1.0 - smoothstep(0.75 * uDensity, 1.25 * uDensity, inset);
    float edge = rim * (0.11 + 0.89 * abs(facing)) * uHighlight * neckHighlight;

    float veil = uBrightness;
    float luma = min(dot(color, weights), 1.0);
    float3 pale = color * (1.0 + veil);
    float3 deep = pale;
    if (veil >= 0.0) {
        pale = mix(color, float3(luma), 0.58 * veil) + veil * (1.32 - 1.32 * luma);
        float lift = 0.19 * pow(1.0 - luma, 16.0);
        float shade = pow(max(luma - 0.33, 0.0), 1.5);
        float3 vivid = max(mix(float3(luma), color, 1.0 + 0.18 * veil), 0.0);
        deep = max(vivid * (1.0 + 0.08 * veil) + veil * (lift - shade), 0.0);
    }

    float3 paleSeen = min(pale, 1.0);
    float paleLit = clamp(dot(paleSeen, weights), 0.02, 1.0);
    float3 paleVivid = max(mix(float3(paleLit), paleSeen, 1.0 + 0.2 * edge), 0.0);
    pale += paleVivid * (1.0 + 0.91 * edge * (1.0 - paleLit) / paleLit) - paleSeen;

    float3 deepSeen = min(deep, 1.0);
    float deepLit = clamp(dot(deepSeen, weights), 0.02, 1.0);
    float3 deepVivid = max(mix(float3(deepLit), deepSeen, 1.0 + 0.58 * edge), 0.0);
    deep += max(deepVivid * (1.0 + edge * (0.14 + 0.045 / deepLit)) - deepSeen, 0.0);

    color = mix(pale, deep, uDark);
    float4 slotTint = evalGroupTint(coord);
    float3 baseGlass = mix(color, slotTint.rgb, slotTint.a);
    float rimRestore = edge * (uDark > 0.5 ? 0.09 : 0.30) * slotTint.a;
    // Apple iOS 26 `.glassProminent` chromatic jewel optics (calibrated directly against real iOS 26
    // tinted orb radial & directional RGB profiles):
    // - Neutral Chrome slots (chroma <= 0.10 or low alpha) keep `prominentSpec == 0` (bit-for-bit unchanged);
    // - Chromatic prominent orbs replace muddy grey linear mix & chalky 1px white wireframe with:
    //   (1) optical luminance transmission preserving >= 90% jewel saturation in the core,
    //   (2) convex dome caustic shading (subtly deeper top, luminous translucent bottom),
    //   (3) broad ~6.5dp color-tinted inner bevel meniscus (`inset 0..30%R`),
    //   (4) soft recessed grazing specular rim peaking ~0.9dp inside the edge + rounded outer lip.
    float tintChroma = max(slotTint.r, max(slotTint.g, slotTint.b)) - min(slotTint.r, min(slotTint.g, slotTint.b));
    float prominentSpec = smoothstep(0.10, 0.28, tintChroma) * smoothstep(0.45, 0.72, slotTint.a);
    if (prominentSpec > 0.002) {
        float bgLuma = clamp(dot(color, weights), 0.0, 1.0);
        float tintLuma = dot(slotTint.rgb, weights);
        float3 coreTint = clamp(mix(float3(tintLuma), slotTint.rgb, 1.24), 0.0, 1.0);
        float domeCaustic = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
        float radialDepth = mix(1.0, 0.94, smoothstep(2.0 * uDensity, 10.0 * uDensity, inset));
        float transMod = (0.85 + 0.22 * bgLuma) * mix(0.94, 1.06, domeCaustic) * radialDepth;
        float3 jewelColor = clamp(coreTint * transMod, 0.0, 1.0);

        float bevelW = max(6.5 * uDensity, uBevel * 0.55);
        float bevelT = 1.0 - clamp(inset / bevelW, 0.0, 1.0);
        // Subtle live refracted backdrop bleed strictly inside the curved glass perimeter
        jewelColor = mix(jewelColor, color, 0.07 * bevelT * bevelT);

        // Broad translucent color-tinted inner bevel meniscus (never chalky desaturated white)
        float3 bevelGlowColor = mix(coreTint, float3(1.0), 0.42);
        float meniscus = bevelT * bevelT;
        float meniscusStrength = clamp(meniscus * (0.24 + 0.16 * domeCaustic + 0.10 * abs(dir.x)), 0.0, 0.62);
        jewelColor = mix(jewelColor, bevelGlowColor, meniscusStrength);

        // Soft feathered recessed grazing glass rim (peaks ~0.95dp inside outer edge; zero 1px white wire)
        float rimDist = (inset - 0.95 * uDensity) / max(1.05 * uDensity, 1.0);
        float softRim = exp(-rimDist * rimDist);
        float grazing = 0.16 + 0.84 * pow(max(abs(dot(dir, float2(0.86, 0.51))), 0.0001), 1.5);
        float3 rimSpecColor = mix(coreTint, float3(1.0), 0.58);
        jewelColor = mix(jewelColor, rimSpecColor, clamp(softRim * grazing * 0.44, 0.0, 0.62));

        // Soft rounded 3D outer physical edge lip
        float outerLip = 1.0 - smoothstep(0.0, 1.05 * uDensity, inset);
        jewelColor *= 1.0 - 0.12 * outerLip;

        color = mix(baseGlass + float3(rimRestore), jewelColor, prominentSpec);
    } else {
        color = baseGlass + float3(rimRestore);
    }
    color *= 1.0 - uDimming;

    if (uGlowParams.x > 0.001 || uGlowParams.y > 0.001) {
        float colLuma = dot(color, float3(0.2126, 0.7152, 0.0722));
        float brightDamp = smoothstep(0.12, 0.34, colLuma) * uDark;
        float safeGain = mix(uGlowParams.z, min(uGlowParams.z, 1.32), brightDamp);
        float dPressed = 1e6;
        if (uGlowParams.w < 0.5) {
            dPressed = sdCapsule(coord - uFrame0.xy, uFrame0.zw);
        } else if (uGlowParams.w < 1.5) {
            dPressed = sdCapsule(coord - uFrame1.xy, uFrame1.zw);
        } else {
            dPressed = sdCapsule(coord - uFrame2.xy, uFrame2.zw);
        }
        float bigMask = smoothstep(2.0, -2.0, dPressed);
        float bigA = uGlowParams.x * bigMask;
        if (bigA > 0.001) {
            float3 bigC = float3(
                dot(color, float3(1.1575, -0.1431, -0.0144)),
                dot(color, float3(-0.0425, 1.0570, -0.0145)),
                dot(color, float3(-0.0426, -0.1430, 1.1856))
            ) + float3(0.05 * (1.0 - 0.55 * brightDamp));
            color = mix(color, clamp(bigC, 0.0, 1.0), bigA);
        }
        if (uGlowParams.y > 0.001) {
            float2 dg = (coord - uGlowPosRad.xy) / max(uGlowPosRad.zw, float2(1.0));
            float d2 = min(dot(dg, dg), 25.0);
            float gMask = exp(-0.5 * d2);
            float litA = uGlowParams.y * gMask;
            float3 litC = float3(
                dot(color, float3(1.3937, -0.3577, -0.0360)),
                dot(color, float3(-0.1063, 1.1424, -0.0361)),
                dot(color, float3(-0.1064, -0.3575, 1.4639))
            ) * safeGain + float3(0.065 * uDark * (1.0 - brightDamp));
            color = mix(color, clamp(litC, 0.0, 1.0), litA);
        }
    }

    color = clamp(color, 0.0, 1.0);
    return half4(half3(color * cover), half(cover + shadowA));
}
"""

private object SharedContactGroupAgslShaderPool {
    private var shader: RuntimeShader? = null

    fun get(): RuntimeShader? {
        return shader ?: runCatching { RuntimeShader(TRUE_REFRACTION_FUSED_GROUP_AGSL) }
            .getOrNull()
            ?.also { shader = it }
    }
}

internal data class ContactGroupBodySample(
    val centerX: Float,
    val centerY: Float,
    val halfW: Float,
    val halfH: Float,
    val alpha: Float,
    val restCenterX: Float = centerX,
)

/**
 * Sorts up to 3 registered group bodies strictly left-to-right by resting center X so
 * adjacent fusion pairs `(0, 1)` and `(1, 2)` always match physical layout adjacency.
 */
internal fun sortContactGroupBodiesLeftToRight(
    bodies: List<ContactGroupBodySample>,
): List<ContactGroupBodySample> = bodies.sortedBy { it.restCenterX }.take(3)

internal fun contactGroupSdCapsule(px: Float, py: Float, halfW: Float, halfH: Float): Float {
    val r = min(halfW, halfH)
    val qx = abs(px) - halfW + r
    val qy = abs(py) - halfH + r
    val outX = max(qx, 0f)
    val outY = max(qy, 0f)
    return hypot(outX, outY) + min(max(qx, qy), 0f) - r
}

/**
 * Pure Kotlin mirror of `evalGroupField` in `TRUE_REFRACTION_FUSED_GROUP_AGSL` returning `(sd, effAlpha)`.
 * Used by unit tests to verify 2-body and 3-body rest separation, press-puff fusion bridges, and
 * hidden-sibling zero-bridge guarantees.
 */
internal fun evalContactGroupSd(
    px: Float,
    py: Float,
    bodies: List<ContactGroupBodySample>,
    blendPx: Float,
): Pair<Float, Float> {
    val sorted = sortContactGroupBodiesLeftToRight(bodies)
    if (sorted.isEmpty()) return 1e6f to 0f

    val b0 = sorted[0]
    val act0 = b0.alpha > 0.005f
    val d0 = if (act0) contactGroupSdCapsule(px - b0.centerX, py - b0.centerY, b0.halfW, b0.halfH) else 1e6f

    var sd = d0
    var effA = if (act0) b0.alpha else 0f

    val b1 = sorted.getOrNull(1)
    val act1 = b1 != null && b1.alpha > 0.005f
    if (act1) {
        val d1 = contactGroupSdCapsule(px - b1.centerX, py - b1.centerY, b1.halfW, b1.halfH)
        if (!act0) {
            sd = d1
            effA = b1.alpha
        } else {
            val k01 = blendPx * min(b0.alpha, b1.alpha)
            if (k01 > 0.05f) {
                val h = (0.5f + 0.5f * (sd - d1) / k01).coerceIn(0f, 1f)
                sd = sd * (1f - h) + d1 * h - k01 * h * (1f - h)
                effA = effA * (1f - h) + b1.alpha * h
            } else if (d1 < sd) {
                sd = d1
                effA = b1.alpha
            }
        }
    }

    val b2 = sorted.getOrNull(2)
    val act2 = b2 != null && b2.alpha > 0.005f
    if (act2) {
        val d2 = contactGroupSdCapsule(px - b2.centerX, py - b2.centerY, b2.halfW, b2.halfH)
        if (!act0 && !act1) {
            sd = d2
            effA = b2.alpha
        } else if (act1) {
            val k12 = blendPx * min(b1.alpha, b2.alpha)
            if (k12 > 0.05f) {
                val h = (0.5f + 0.5f * (sd - d2) / k12).coerceIn(0f, 1f)
                sd = sd * (1f - h) + d2 * h - k12 * h * (1f - h)
                effA = effA * (1f - h) + b2.alpha * h
            } else if (d2 < sd) {
                sd = d2
                effA = b2.alpha
            }
        } else if (d2 < sd) {
            sd = d2
            effA = b2.alpha
        }
    }

    return sd to effA
}

internal class LiquidGlassContactBodySlot(
    val coordsProvider: () -> LayoutCoordinates?,
    val dragOffsetXProvider: () -> Float,
    val dragOffsetYProvider: () -> Float,
    val liveScaleXProvider: (widthPx: Float, heightPx: Float, density: Float) -> Float,
    val liveScaleYProvider: (widthPx: Float, heightPx: Float, density: Float) -> Float,
    val alphaProvider: () -> Float,
    val shadowScaleProvider: () -> Float,
    val glowDriver: GlasmioPressGlowDriver,
    val showSpotlightProvider: () -> Boolean,
    val tintOverrideProvider: () -> Color = { Color.Unspecified },
)

@Stable
internal class LiquidGlassContactGroupHost {
    var isSinglePassActive by mutableStateOf(false)
    val slots = mutableListOf<LiquidGlassContactBodySlot>()
    val slotsVersion = mutableIntStateOf(0)

    fun register(slot: LiquidGlassContactBodySlot) {
        if (slots.none { it === slot }) {
            slots.add(slot)
            slotsVersion.intValue++
        }
    }

    fun unregister(slot: LiquidGlassContactBodySlot) {
        if (slots.remove(slot)) {
            slotsVersion.intValue++
        }
    }

    fun notifySlotPositioned() {
        slotsVersion.intValue++
    }
}

internal val LocalLiquidGlassContactGroup = compositionLocalOf<LiquidGlassContactGroupHost?> { null }

private class ContactGroupAgslDrawCache {
    var lastBoxLeft = Int.MIN_VALUE
    var lastBoxTop = Int.MIN_VALUE
    var lastBoxW = -1
    var lastBoxH = -1
    var lastRelX = Float.NaN
    var lastRelY = Float.NaN
    var lastOutputLayer: GraphicsLayer? = null
    var lastBakeVersion = -1L
    var lastScrimAlpha = Float.NaN
    var lastVignetteSpec: LiquidGlassBackdropVignette? = null
    var lastVignetteBackdropH = Float.NaN
    var cachedVignetteBrush: Brush? = null

    var uF0x = Float.NaN; var uF0y = Float.NaN; var uF0w = Float.NaN; var uF0h = Float.NaN
    var uF1x = Float.NaN; var uF1y = Float.NaN; var uF1w = Float.NaN; var uF1h = Float.NaN
    var uF2x = Float.NaN; var uF2y = Float.NaN; var uF2w = Float.NaN; var uF2h = Float.NaN
    var uA0 = Float.NaN; var uA1 = Float.NaN; var uA2 = Float.NaN
    var uCount = Float.NaN
    var uBlend = Float.NaN
    var uDensity = Float.NaN
    var uBevel = Float.NaN
    var uDepth = Float.NaN
    var uSat = Float.NaN
    var uBright = Float.NaN
    var uDark = Float.NaN
    var uDim = Float.NaN
    var uHi = Float.NaN
    var cachedLightAngle: Float = Float.NaN
    var cachedLightX: Float = 0f
    var cachedLightY: Float = 0f
    var uLx = Float.NaN
    var uLy = Float.NaN
    var uT0r = Float.NaN; var uT0g = Float.NaN; var uT0b = Float.NaN; var uT0a = Float.NaN
    var uT1r = Float.NaN; var uT1g = Float.NaN; var uT1b = Float.NaN; var uT1a = Float.NaN
    var uT2r = Float.NaN; var uT2g = Float.NaN; var uT2b = Float.NaN; var uT2a = Float.NaN
    var uShadR = Float.NaN; var uShadO = Float.NaN; var uShadOp = Float.NaN
    var uGlowCx = Float.NaN; var uGlowCy = Float.NaN; var uGlowRx = Float.NaN; var uGlowRy = Float.NaN
    var uGlowBig = Float.NaN; var uGlowLit = Float.NaN; var uGlowGain = Float.NaN; var uGlowBodyIdx = Float.NaN

    var cachedEffect: ComposeRenderEffect? = null
    val slotScratch = Array(3) { MutableResolvedSlotGeometry() }
    val slotOrder = IntArray(3)

    fun reset() {
        lastBoxLeft = Int.MIN_VALUE
        lastBoxTop = Int.MIN_VALUE
        lastBoxW = -1
        lastBoxH = -1
        lastRelX = Float.NaN
        lastRelY = Float.NaN
        lastOutputLayer = null
        lastBakeVersion = -1L
        lastScrimAlpha = Float.NaN
        lastVignetteSpec = null
        lastVignetteBackdropH = Float.NaN
        cachedVignetteBrush = null
        uF0x = Float.NaN; uF0y = Float.NaN; uF0w = Float.NaN; uF0h = Float.NaN
        uF1x = Float.NaN; uF1y = Float.NaN; uF1w = Float.NaN; uF1h = Float.NaN
        uF2x = Float.NaN; uF2y = Float.NaN; uF2w = Float.NaN; uF2h = Float.NaN
        uA0 = Float.NaN; uA1 = Float.NaN; uA2 = Float.NaN
        uCount = Float.NaN
        uBlend = Float.NaN
        uDensity = Float.NaN
        uBevel = Float.NaN
        uDepth = Float.NaN
        uSat = Float.NaN
        uBright = Float.NaN
        uDark = Float.NaN
        uDim = Float.NaN
        uHi = Float.NaN
        uLx = Float.NaN
        uLy = Float.NaN
        uT0r = Float.NaN; uT0g = Float.NaN; uT0b = Float.NaN; uT0a = Float.NaN
        uT1r = Float.NaN; uT1g = Float.NaN; uT1b = Float.NaN; uT1a = Float.NaN
        uT2r = Float.NaN; uT2g = Float.NaN; uT2b = Float.NaN; uT2a = Float.NaN
        uShadR = Float.NaN; uShadO = Float.NaN; uShadOp = Float.NaN
        uGlowCx = Float.NaN; uGlowCy = Float.NaN; uGlowRx = Float.NaN; uGlowRy = Float.NaN
        uGlowBig = Float.NaN; uGlowLit = Float.NaN; uGlowGain = Float.NaN; uGlowBodyIdx = Float.NaN
        cachedEffect = null
    }
}

private fun contactGroupNearEq(a: Float, b: Float, eps: Float = 0.002f): Boolean =
    !a.isNaN() && abs(a - b) <= eps

private class MutableResolvedSlotGeometry {
    var slot: LiquidGlassContactBodySlot? = null
    var restCenterX: Float = 0f
    var liveCx: Float = 0f
    var liveCy: Float = 0f
    var liveHalfW: Float = 1f
    var liveHalfH: Float = 1f
    var liveScaleX: Float = 1f
    var liveScaleY: Float = 1f
    var alpha: Float = 0f
    var shadowScale: Float = 0f
}

/**
 * Single-pass AGSL Liquid Glass contact-fusion host for up to 3 adjacent `LiquidGlassOrb` /
 * `LiquidGlassCapsule` / `FusedGlassCapsule` controls (e.g. Reader Top-Right `[🔍 🖼 📑] + [🔖]`
 * and Reader Bottom Row 1 `[☰] + [Book Capsule] + [Aa]`).
 *
 * Keeps resting `8.dp` gaps cleanly separated while forming a continuous glistening smooth-min
 * metaball neck on Glasmio press-puff or 2D drag contact, with zero Vitro/Backdrop/RuntimeShader
 * leakage into `ui/reader/` or `ui/screens/`.
 */
internal data class TrimmedContactGroupBox(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(2)
    val height: Int get() = (bottom - top).coerceAtLeast(2)
}

/**
 * Trims a contact-fusion group's shadow-padded local bounding box strictly to the physical
 * backdrop viewport edges (matching `SinglePassAgslLiquidGlass` & `SinglePassAgslPopoverGlass` 1:1)
 * so edge orbs (`[≡]`, `[Aa]`) NEVER push `rawSampleX/Y` outside `[0, backdropW - boxW]` and
 * shift the refracted background by ~26px when a sibling orb hides or hands off from a morphing sheet.
 */
internal fun computeTrimmedContactGroupBox(
    minX: Float,
    minY: Float,
    maxX: Float,
    maxY: Float,
    padPx: Int,
    groupRelX: Float,
    groupRelY: Float,
    rawBackdropW: Float,
    rawBackdropH: Float,
): TrimmedContactGroupBox {
    val rawBoxLeft = floor(minX - padPx.toFloat()).toInt()
    val rawBoxTop = floor(minY - padPx.toFloat()).toInt()
    val rawBoxRight = ceil(maxX + padPx.toFloat()).toInt()
    val rawBoxBottom = ceil(maxY + padPx.toFloat()).toInt()
    val minLocalLeft = if (rawBackdropW > 1f) ceil(-groupRelX).toInt() else rawBoxLeft
    val minLocalTop = if (rawBackdropH > 1f) ceil(-groupRelY).toInt() else rawBoxTop
    val maxLocalRight = if (rawBackdropW > 1f) floor(rawBackdropW - groupRelX).toInt() else rawBoxRight
    val maxLocalBottom = if (rawBackdropH > 1f) floor(rawBackdropH - groupRelY).toInt() else rawBoxBottom
    val boxLeft = if (rawBoxLeft < minLocalLeft && minLocalLeft < rawBoxRight - 2) minLocalLeft else rawBoxLeft
    val boxTop = if (rawBoxTop < minLocalTop && minLocalTop < rawBoxBottom - 2) minLocalTop else rawBoxTop
    val boxRight = if (rawBoxRight > maxLocalRight && maxLocalRight > boxLeft + 2) maxLocalRight else rawBoxRight
    val boxBottom = if (rawBoxBottom > maxLocalBottom && maxLocalBottom > boxTop + 2) maxLocalBottom else rawBoxBottom
    return TrimmedContactGroupBox(
        left = boxLeft,
        top = boxTop,
        right = boxRight.coerceAtLeast(boxLeft + 2),
        bottom = boxBottom.coerceAtLeast(boxTop + 2),
    )
}

@androidx.compose.runtime.Immutable
data class LiquidGlassBackdropVignette(
    val startFraction: Float,
    val midFraction: Float,
    val midAlpha: Float,
    val endAlpha: Float,
)

@Composable
fun LiquidGlassContactGroup(
    palette: AppPalette,
    modifier: Modifier = Modifier,
    style: ReadingStyle = LocalReadingStyle.current,
    variant: Ios27GlassVariant = Ios27GlassVariant.Chrome,
    backdrop: GlassSceneBackdrop? = LocalVitroBackdrop.current,
    darkPaperOverride: Boolean? = null,
    tintOverride: Color = Color.Unspecified,
    fusionSpacing: Dp = 10.dp,
    shadowScale: Float = 1f,
    backdropScrimAlpha: Float = 0f,
    backdropVignette: LiquidGlassBackdropVignette? = null,
    suspendVitroBlur: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = darkPaperOverride ?: (LocalGlassDarkTheme.current ?: !palette.isLight)
    val blur = style.glassBlurLevel.coerceIn(0f, 1f)
    val sampling = rememberResolvedLiquidGlassSampling(
        backdrop = backdrop,
        blurLevel = blur,
    )
    val singlePassActive = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        sampling.useSinglePassAgsl &&
        !suspendVitroBlur

    val host = remember { LiquidGlassContactGroupHost() }
    host.isSinglePassActive = singlePassActive

    val appearanceOverride = if (isDark) GlassAppearance.Dark else GlassAppearance.Light
    val baseGlass = rememberIos27Glass(
        style = style,
        palette = palette,
        variant = variant,
        tintOverride = tintOverride,
        isInteractive = false,
        appearanceOverride = appearanceOverride,
    )
    val fallbackAlpha = if (isDark) (0.70f + blur * 0.16f).coerceIn(0.68f, 0.88f) else (0.76f + blur * 0.14f).coerceIn(0.74f, 0.92f)
    val fallbackColor = when {
        tintOverride.isSpecified && tintOverride.alpha > 0.01f -> tintOverride.copy(alpha = maxOf(tintOverride.alpha, fallbackAlpha))
        isDark -> Color(0xFF262832).copy(alpha = fallbackAlpha)
        else -> Color(0xFFFDFDFF).copy(alpha = fallbackAlpha)
    }

    val latestHolder by rememberUpdatedState(sampling.preBlurredHolder)
    val latestDirectBackdrop by rememberUpdatedState(if (sampling.preBlurredHolder == null) backdrop else null)
    val latestGlass by rememberUpdatedState(baseGlass)
    val latestIsDark by rememberUpdatedState(isDark)
    val latestShadowScale by rememberUpdatedState(shadowScale)
    val latestBackdropScrimAlpha by rememberUpdatedState(backdropScrimAlpha.coerceIn(0f, 1f))
    val latestBackdropVignette by rememberUpdatedState(backdropVignette)
    val latestFusionSpacing by rememberUpdatedState(fusionSpacing)
    val latestFallbackColor by rememberUpdatedState(fallbackColor)
    val latestSinglePassActive by rememberUpdatedState(singlePassActive)

    val groupLayer = rememberGraphicsLayer()
    val drawCache = remember { ContactGroupAgslDrawCache() }
    val groupCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val shader = remember { SharedContactGroupAgslShaderPool.get() }
    var coordsVersion by remember { mutableIntStateOf(0) }
    val posTracker = remember {
        object {
            var x = Float.NaN
            var y = Float.NaN
            var w = -1
            var h = -1
        }
    }

    DisposableEffect(groupLayer) {
        onDispose {
            drawCache.reset()
        }
    }

    CompositionLocalProvider(LocalLiquidGlassContactGroup provides host) {
        Box(
            modifier = modifier
                .onGloballyPositioned { coords ->
                    if (!coords.isAttached) return@onGloballyPositioned
                    groupCoordsRef[0] = coords
                    val pos = coords.positionInRoot()
                    if (pos.x < -4000f || pos.y < -4000f) return@onGloballyPositioned
                    val sz = coords.size
                    if (posTracker.x.isNaN() ||
                        abs(pos.x - posTracker.x) > 0.25f ||
                        abs(pos.y - posTracker.y) > 0.25f ||
                        sz.width != posTracker.w ||
                        sz.height != posTracker.h
                    ) {
                        posTracker.x = pos.x
                        posTracker.y = pos.y
                        posTracker.w = sz.width
                        posTracker.h = sz.height
                        coordsVersion++
                    }
                }
                .drawBehind {
                    if (!latestSinglePassActive) return@drawBehind
                    @Suppress("UNUSED_EXPRESSION")
                    coordsVersion
                    @Suppress("UNUSED_EXPRESSION")
                    host.slotsVersion.intValue
                    @Suppress("UNUSED_EXPRESSION")
                    latestHolder?.readyTickState?.intValue

                    val gCoords = groupCoordsRef[0]?.takeIf { it.isAttached } ?: return@drawBehind
                    if (host.slots.isEmpty()) return@drawBehind

                    var count = 0
                    val scratch = drawCache.slotScratch
                    val order = drawCache.slotOrder
                    for (i in host.slots.indices) {
                        val slot = host.slots[i]
                        val sCoords = slot.coordsProvider()?.takeIf { it.isAttached } ?: continue
                        val restW = sCoords.size.width.toFloat()
                        val restH = sCoords.size.height.toFloat()
                        if (restW <= 1f || restH <= 1f) continue
                        val topLeft = runCatching { gCoords.localPositionOf(sCoords, Offset.Zero) }.getOrNull()
                            ?: continue
                        if (!topLeft.x.isFinite() || !topLeft.y.isFinite()) continue
                        val restCx = topLeft.x + restW * 0.5f
                        val restCy = topLeft.y + restH * 0.5f
                        val liveCx = restCx + slot.dragOffsetXProvider()
                        val liveCy = restCy + slot.dragOffsetYProvider()
                        val sx = slot.liveScaleXProvider(restW, restH, density).coerceIn(0.5f, 1.6f)
                        val sy = slot.liveScaleYProvider(restW, restH, density).coerceIn(0.5f, 1.6f)
                        val alpha = slot.alphaProvider().coerceIn(0f, 1f)
                        val sScale = slot.shadowScaleProvider().coerceAtLeast(0f)
                        // Insert directly into the 3-slot scratch buffer sorted ascending by `restCenterX`
                        val targetIdx: Int
                        if (count < 3) {
                            targetIdx = count
                            order[count] = count
                            count++
                        } else {
                            // Keep the 3 leftmost slots if >3 were ever registered (matches sortBy + take(3))
                            val rightmostOrderIdx = order[2]
                            if (restCx >= scratch[rightmostOrderIdx].restCenterX) continue
                            targetIdx = rightmostOrderIdx
                        }
                        val dst = scratch[targetIdx]
                        dst.slot = slot
                        dst.restCenterX = restCx
                        dst.liveCx = liveCx
                        dst.liveCy = liveCy
                        dst.liveHalfW = (restW * 0.5f * sx).coerceAtLeast(1f)
                        dst.liveHalfH = (restH * 0.5f * sy).coerceAtLeast(1f)
                        dst.liveScaleX = sx
                        dst.liveScaleY = sy
                        dst.alpha = alpha
                        dst.shadowScale = sScale
                        // Maintain sorted `order[0 until count]` by `restCenterX` (<= 2 swaps)
                        var k = count - 1
                        while (k > 0 && scratch[order[k]].restCenterX < scratch[order[k - 1]].restCenterX) {
                            val tmp = order[k]
                            order[k] = order[k - 1]
                            order[k - 1] = tmp
                            k--
                        }
                    }
                    if (count == 0) return@drawBehind

                    var anyVisible = false
                    var maxSlotShadowScale = 0f
                    var minX = Float.POSITIVE_INFINITY
                    var minY = Float.POSITIVE_INFINITY
                    var maxX = Float.NEGATIVE_INFINITY
                    var maxY = Float.NEGATIVE_INFINITY
                    for (i in 0 until count) {
                        val b = scratch[order[i]]
                        if (b.alpha > 0.005f) {
                            anyVisible = true
                            if (b.shadowScale > maxSlotShadowScale) maxSlotShadowScale = b.shadowScale
                            minX = min(minX, b.liveCx - b.liveHalfW)
                            minY = min(minY, b.liveCy - b.liveHalfH)
                            maxX = max(maxX, b.liveCx + b.liveHalfW)
                            maxY = max(maxY, b.liveCy + b.liveHalfH)
                        }
                    }
                    if (!anyVisible) return@drawBehind

                    val h = latestHolder
                    val directBg = latestDirectBackdrop
                    val sourceLayer = h?.outputLayer ?: readVitroBackdropLayer(directBg)
                    val bCoords = h?.sourceCoords ?: readAttachedVitroBackdropCoordinates(directBg)
                    val sourceReady = if (h != null) h.hasBaked else (sourceLayer != null)
                    val canRefract = shader != null &&
                        sourceReady &&
                        sourceLayer != null &&
                        bCoords != null &&
                        bCoords.isAttached &&
                        drawContext.canvas.nativeCanvas.isHardwareAccelerated

                    val groupRelInBackdrop = if (canRefract) {
                        runCatching { bCoords.localPositionOf(gCoords, Offset.Zero) }
                            .getOrNull()
                            ?.takeIf { it.x.isFinite() && it.y.isFinite() }
                    } else {
                        null
                    }

                    if (groupRelInBackdrop != null && shader != null && sourceLayer != null && bCoords != null) {
                        val g = latestGlass
                        val effShadowScale = latestShadowScale * maxSlotShadowScale
                        val shadowOp = (g.shadowOpacity * effShadowScale).coerceIn(0f, 1f)
                        val shadowRadPx = if (shadowOp > 0.001f) g.shadowRadius.toPx() * effShadowScale else 0f
                        val shadowOffPx = if (shadowOp > 0.001f) g.shadowOffset.toPx() * effShadowScale else 0f
                        val blendPx = latestFusionSpacing.toPx().coerceAtLeast(0f)
                        val shadowPadPx = if (shadowOp > 0.001f && shadowRadPx > 0.1f) {
                            AppleFloatingGlassShadowSpec.padPx(shadowRadPx, shadowOffPx)
                        } else {
                            0
                        }
                        val padPx = max(shadowPadPx, ceil(blendPx * 0.5f).toInt()) + 2

                        val directSz = h?.directImageSize ?: IntSize.Zero
                        val rawBackdropW = if (directSz.width > 0) directSz.width.toFloat() else bCoords.size.width.toFloat()
                        val rawBackdropH = if (directSz.height > 0) directSz.height.toFloat() else bCoords.size.height.toFloat()
                        val trimmedBox = computeTrimmedContactGroupBox(
                            minX = minX,
                            minY = minY,
                            maxX = maxX,
                            maxY = maxY,
                            padPx = padPx,
                            groupRelX = groupRelInBackdrop.x,
                            groupRelY = groupRelInBackdrop.y,
                            rawBackdropW = rawBackdropW,
                            rawBackdropH = rawBackdropH,
                        )
                        val boxLeft = trimmedBox.left
                        val boxTop = trimmedBox.top
                        val boxW = trimmedBox.width
                        val boxH = trimmedBox.height

                        val backdropW = rawBackdropW.coerceAtLeast(boxW.toFloat())
                        val backdropH = rawBackdropH.coerceAtLeast(boxH.toFloat())
                        val clampedSample = computeClampedBackdropSampleOrigin(
                            rawSampleX = groupRelInBackdrop.x + boxLeft.toFloat(),
                            rawSampleY = groupRelInBackdrop.y + boxTop.toFloat(),
                            boxW = boxW,
                            boxH = boxH,
                            backdropW = backdropW,
                            backdropH = backdropH,
                        )

                        val b0 = scratch[order[0]]
                        val f0x = b0.liveCx - boxLeft.toFloat()
                        val f0y = b0.liveCy - boxTop.toFloat()
                        val f0w = b0.liveHalfW
                        val f0h = b0.liveHalfH
                        val a0 = b0.alpha

                        val b1 = if (count >= 2) scratch[order[1]] else null
                        val f1x = if (b1 != null) b1.liveCx - boxLeft.toFloat() else 0f
                        val f1y = if (b1 != null) b1.liveCy - boxTop.toFloat() else 0f
                        val f1w = b1?.liveHalfW ?: 1f
                        val f1h = b1?.liveHalfH ?: 1f
                        val a1 = b1?.alpha ?: 0f

                        val b2 = if (count >= 3) scratch[order[2]] else null
                        val f2x = if (b2 != null) b2.liveCx - boxLeft.toFloat() else 0f
                        val f2y = if (b2 != null) b2.liveCy - boxTop.toFloat() else 0f
                        val f2w = b2?.liveHalfW ?: 1f
                        val f2h = b2?.liveHalfH ?: 1f
                        val a2 = b2?.alpha ?: 0f

                        val countF = count.toFloat()

                        // Pick highest-glowAnim active slot for Single-Pass AGSL BigGlow + LittleGlow
                        var bestGlowIdx = -1
                        var bestGlowVal = 0.002f
                        for (i in 0 until count) {
                            val item = scratch[order[i]]
                            val itemSlot = item.slot ?: continue
                            if (item.alpha > 0.005f && itemSlot.showSpotlightProvider()) {
                                val gv = itemSlot.glowDriver.glowAnim.value.coerceIn(0f, 1f)
                                if (gv > bestGlowVal) {
                                    bestGlowVal = gv
                                    bestGlowIdx = i
                                }
                            }
                        }

                        var glowCx = 0f
                        var glowCy = 0f
                        var glowRx = 1f
                        var glowRy = 1f
                        var glowBig = 0f
                        var glowLit = 0f
                        var glowGain = 1.667f
                        var glowBodyIdx = 0f
                        if (bestGlowIdx >= 0) {
                            val pressedItem = scratch[order[bestGlowIdx]]
                            val driver = pressedItem.slot!!.glowDriver
                            val liveW = pressedItem.liveHalfW * 2f
                            val liveH = pressedItem.liveHalfH * 2f
                            val gp = computeGlasmioPressGlowParams(
                                widthDp = liveW / density.coerceAtLeast(0.5f),
                                heightDp = liveH / density.coerceAtLeast(0.5f),
                                glow = bestGlowVal,
                                dissipation = driver.dissipationAnim.value,
                                darkFrac = if (latestIsDark) 1f else 0f,
                            )
                            val rawPtr = driver.pointerPosState.value
                            val ptrGroupX = if (rawPtr != Offset.Unspecified) {
                                (pressedItem.liveCx - pressedItem.liveHalfW + rawPtr.x * pressedItem.liveScaleX)
                                    .coerceIn(pressedItem.liveCx - pressedItem.liveHalfW, pressedItem.liveCx + pressedItem.liveHalfW)
                            } else {
                                pressedItem.liveCx
                            }
                            val ptrGroupY = if (rawPtr != Offset.Unspecified) {
                                (pressedItem.liveCy - pressedItem.liveHalfH + rawPtr.y * pressedItem.liveScaleY)
                                    .coerceIn(pressedItem.liveCy - pressedItem.liveHalfH, pressedItem.liveCy + pressedItem.liveHalfH)
                            } else {
                                pressedItem.liveCy
                            }
                            val baseRad = min(min(liveW, liveH) * 0.75f, 80.dp.toPx())
                            val r = (baseRad * gp.radiusScale).coerceAtLeast(1f)
                            glowCx = ptrGroupX - boxLeft.toFloat()
                            glowCy = ptrGroupY - boxTop.toFloat()
                            glowRx = r
                            glowRy = r
                            glowBig = gp.bigOpacity.coerceIn(0f, 1f)
                            glowLit = gp.littleOpacity.coerceIn(0f, 1f)
                            glowGain = gp.dodgeGain
                            glowBodyIdx = bestGlowIdx.toFloat()
                        }

                        if (drawCache.cachedLightAngle != g.lightAngle) {
                            val rad = Math.toRadians(g.lightAngle.toDouble())
                            drawCache.cachedLightX = cos(rad).toFloat()
                            drawCache.cachedLightY = sin(rad).toFloat()
                            drawCache.cachedLightAngle = g.lightAngle
                        }
                        val lx = drawCache.cachedLightX
                        val ly = drawCache.cachedLightY
                        val bevelPx = g.refractionHeight.toPx().coerceAtLeast(1f)
                        val depthPx = g.refractionAmount.toPx().coerceAtLeast(0f)
                        val sat = g.saturation
                        val bright = g.brightness.coerceIn(-1f, 1f)
                        val darkF = if (latestIsDark) 1f else 0f
                        val dimF = g.dimming.coerceIn(0f, 1f)
                        val hiF = g.highlightIntensity
                        val tintColor = g.tint
                        val t0Col = b0.slot?.tintOverrideProvider?.invoke()?.takeIf { it.isSpecified } ?: tintColor
                        val t1Col = b1?.slot?.tintOverrideProvider?.invoke()?.takeIf { it.isSpecified } ?: tintColor
                        val t2Col = b2?.slot?.tintOverrideProvider?.invoke()?.takeIf { it.isSpecified } ?: tintColor
                        val t0a = if (t0Col != Color.Unspecified) (t0Col.alpha * 0.85f).coerceIn(0f, 1f) else 0f
                        val t0r = if (t0Col != Color.Unspecified) t0Col.red else 0f
                        val t0g = if (t0Col != Color.Unspecified) t0Col.green else 0f
                        val t0b = if (t0Col != Color.Unspecified) t0Col.blue else 0f
                        val t1a = if (t1Col != Color.Unspecified) (t1Col.alpha * 0.85f).coerceIn(0f, 1f) else 0f
                        val t1r = if (t1Col != Color.Unspecified) t1Col.red else 0f
                        val t1g = if (t1Col != Color.Unspecified) t1Col.green else 0f
                        val t1b = if (t1Col != Color.Unspecified) t1Col.blue else 0f
                        val t2a = if (t2Col != Color.Unspecified) (t2Col.alpha * 0.85f).coerceIn(0f, 1f) else 0f
                        val t2r = if (t2Col != Color.Unspecified) t2Col.red else 0f
                        val t2g = if (t2Col != Color.Unspecified) t2Col.green else 0f
                        val t2b = if (t2Col != Color.Unspecified) t2Col.blue else 0f

                        val geoChanged = boxLeft != drawCache.lastBoxLeft ||
                            boxTop != drawCache.lastBoxTop ||
                            boxW != drawCache.lastBoxW ||
                            boxH != drawCache.lastBoxH ||
                            drawCache.lastOutputLayer !== sourceLayer ||
                            drawCache.lastRelX.isNaN() ||
                            abs(clampedSample.x - drawCache.lastRelX) > 0.25f ||
                            abs(clampedSample.y - drawCache.lastRelY) > 0.25f

                        val curBakeVersion = h?.bakeVersion ?: -1L
                        val bakeChanged = h != null && curBakeVersion != drawCache.lastBakeVersion
                        val scrimA = latestBackdropScrimAlpha
                        val vignette = latestBackdropVignette
                        val vignetteChanged = drawCache.lastVignetteSpec != vignette ||
                            (vignette != null && !contactGroupNearEq(drawCache.lastVignetteBackdropH, backdropH, 0.5f))
                        val scrimChanged = !contactGroupNearEq(drawCache.lastScrimAlpha, scrimA, 0.002f) ||
                            vignetteChanged

                        val uniformsChanged = drawCache.cachedEffect == null ||
                            boxW != drawCache.lastBoxW ||
                            boxH != drawCache.lastBoxH ||
                            !contactGroupNearEq(drawCache.uF0x, f0x, 0.2f) ||
                            !contactGroupNearEq(drawCache.uF0y, f0y, 0.2f) ||
                            !contactGroupNearEq(drawCache.uF0w, f0w, 0.2f) ||
                            !contactGroupNearEq(drawCache.uF0h, f0h, 0.2f) ||
                            !contactGroupNearEq(drawCache.uF1x, f1x, 0.2f) ||
                            !contactGroupNearEq(drawCache.uF1y, f1y, 0.2f) ||
                            !contactGroupNearEq(drawCache.uF1w, f1w, 0.2f) ||
                            !contactGroupNearEq(drawCache.uF1h, f1h, 0.2f) ||
                            !contactGroupNearEq(drawCache.uF2x, f2x, 0.2f) ||
                            !contactGroupNearEq(drawCache.uF2y, f2y, 0.2f) ||
                            !contactGroupNearEq(drawCache.uF2w, f2w, 0.2f) ||
                            !contactGroupNearEq(drawCache.uF2h, f2h, 0.2f) ||
                            !contactGroupNearEq(drawCache.uA0, a0) ||
                            !contactGroupNearEq(drawCache.uA1, a1) ||
                            !contactGroupNearEq(drawCache.uA2, a2) ||
                            !contactGroupNearEq(drawCache.uCount, countF) ||
                            !contactGroupNearEq(drawCache.uBlend, blendPx, 0.1f) ||
                            !contactGroupNearEq(drawCache.uDensity, density) ||
                            !contactGroupNearEq(drawCache.uBevel, bevelPx, 0.1f) ||
                            !contactGroupNearEq(drawCache.uDepth, depthPx, 0.1f) ||
                            !contactGroupNearEq(drawCache.uSat, sat) ||
                            !contactGroupNearEq(drawCache.uBright, bright) ||
                            !contactGroupNearEq(drawCache.uDark, darkF) ||
                            !contactGroupNearEq(drawCache.uDim, dimF) ||
                            !contactGroupNearEq(drawCache.uHi, hiF) ||
                            !contactGroupNearEq(drawCache.uLx, lx) ||
                            !contactGroupNearEq(drawCache.uLy, ly) ||
                            !contactGroupNearEq(drawCache.uT0r, t0r) ||
                            !contactGroupNearEq(drawCache.uT0g, t0g) ||
                            !contactGroupNearEq(drawCache.uT0b, t0b) ||
                            !contactGroupNearEq(drawCache.uT0a, t0a) ||
                            !contactGroupNearEq(drawCache.uT1r, t1r) ||
                            !contactGroupNearEq(drawCache.uT1g, t1g) ||
                            !contactGroupNearEq(drawCache.uT1b, t1b) ||
                            !contactGroupNearEq(drawCache.uT1a, t1a) ||
                            !contactGroupNearEq(drawCache.uT2r, t2r) ||
                            !contactGroupNearEq(drawCache.uT2g, t2g) ||
                            !contactGroupNearEq(drawCache.uT2b, t2b) ||
                            !contactGroupNearEq(drawCache.uT2a, t2a) ||
                            !contactGroupNearEq(drawCache.uShadR, shadowRadPx, 0.1f) ||
                            !contactGroupNearEq(drawCache.uShadO, shadowOffPx, 0.1f) ||
                            !contactGroupNearEq(drawCache.uShadOp, shadowOp) ||
                            !contactGroupNearEq(drawCache.uGlowCx, glowCx, 0.25f) ||
                            !contactGroupNearEq(drawCache.uGlowCy, glowCy, 0.25f) ||
                            !contactGroupNearEq(drawCache.uGlowRx, glowRx, 0.25f) ||
                            !contactGroupNearEq(drawCache.uGlowRy, glowRy, 0.25f) ||
                            !contactGroupNearEq(drawCache.uGlowBig, glowBig) ||
                            !contactGroupNearEq(drawCache.uGlowLit, glowLit) ||
                            !contactGroupNearEq(drawCache.uGlowGain, glowGain) ||
                            !contactGroupNearEq(drawCache.uGlowBodyIdx, glowBodyIdx)

                        if (groupLayer.compositingStrategy != LayerCompositingStrategy.Auto) {
                            groupLayer.compositingStrategy = LayerCompositingStrategy.Auto
                        }

                        if (geoChanged || bakeChanged || scrimChanged) {
                            // Build the vertical vignette with EXPLICIT finite `endY = backdropH`!
                            // Unbounded `Brush.verticalGradient(...)` defaults to `endY = Infinity`, which
                            // Compose resolves against `groupLayer`'s tiny `boxH` (~166px) instead of the
                            // full `backdropH` (~2400px), clamping the orb interior to solid endAlpha black!
                            val resolvedVignetteBrush = if (vignette == null) {
                                null
                            } else if (!vignetteChanged && drawCache.cachedVignetteBrush != null) {
                                drawCache.cachedVignetteBrush
                            } else {
                                Brush.verticalGradient(
                                    0.00f to Color.Transparent,
                                    vignette.startFraction to Color.Transparent,
                                    vignette.midFraction to Color.Black.copy(alpha = vignette.midAlpha),
                                    1.00f to Color.Black.copy(alpha = vignette.endAlpha),
                                    startY = 0f,
                                    endY = backdropH,
                                ).also { drawCache.cachedVignetteBrush = it }
                            }
                            groupLayer.clip = true
                            groupLayer.record(size = IntSize(boxW, boxH)) {
                                translate(
                                    left = -clampedSample.x,
                                    top = -clampedSample.y,
                                ) {
                                    val directBmp = h?.directImageBitmap
                                    if (directBmp != null && directSz.width > 0 && directSz.height > 0) {
                                        drawImage(
                                            image = directBmp,
                                            dstSize = directSz,
                                            filterQuality = FilterQuality.Low,
                                        )
                                    } else {
                                        drawLayer(sourceLayer)
                                    }
                                    if (scrimA > 0.002f) {
                                        drawRect(
                                            color = Color.Black.copy(alpha = scrimA),
                                            size = Size(backdropW, backdropH),
                                        )
                                    }
                                    if (resolvedVignetteBrush != null) {
                                        drawRect(
                                            brush = resolvedVignetteBrush,
                                            size = Size(backdropW, backdropH),
                                        )
                                    }
                                }
                            }
                            drawCache.lastBoxLeft = boxLeft
                            drawCache.lastBoxTop = boxTop
                            drawCache.lastBoxW = boxW
                            drawCache.lastBoxH = boxH
                            drawCache.lastRelX = clampedSample.x
                            drawCache.lastRelY = clampedSample.y
                            drawCache.lastOutputLayer = sourceLayer
                            drawCache.lastBakeVersion = curBakeVersion
                            drawCache.lastScrimAlpha = scrimA
                            drawCache.lastVignetteSpec = vignette
                            drawCache.lastVignetteBackdropH = backdropH
                            if (vignette == null) {
                                drawCache.cachedVignetteBrush = null
                            }
                        }

                        if (uniformsChanged) {
                            shader.setFloatUniform("uViewSize", boxW.toFloat(), boxH.toFloat())
                            shader.setFloatUniform("uFrame0", f0x, f0y, f0w, f0h)
                            shader.setFloatUniform("uFrame1", f1x, f1y, f1w, f1h)
                            shader.setFloatUniform("uFrame2", f2x, f2y, f2w, f2h)
                            shader.setFloatUniform("uAlphas", a0, a1, a2)
                            shader.setFloatUniform("uCount", countF)
                            shader.setFloatUniform("uBlend", blendPx)
                            shader.setFloatUniform("uDensity", density)
                            shader.setFloatUniform("uBevel", bevelPx)
                            shader.setFloatUniform("uDepth", depthPx)
                            shader.setFloatUniform("uSaturation", sat)
                            shader.setFloatUniform("uBrightness", bright)
                            shader.setFloatUniform("uDark", darkF)
                            shader.setFloatUniform("uDimming", dimF)
                            shader.setFloatUniform("uHighlight", hiF)
                            shader.setFloatUniform("uLight", lx, ly)
                            shader.setFloatUniform("uTint0", t0r, t0g, t0b, t0a)
                            shader.setFloatUniform("uTint1", t1r, t1g, t1b, t1a)
                            shader.setFloatUniform("uTint2", t2r, t2g, t2b, t2a)
                            shader.setFloatUniform("uShadow", shadowRadPx, shadowOffPx, shadowOp)
                            shader.setFloatUniform("uGlowPosRad", glowCx, glowCy, glowRx, glowRy)
                            shader.setFloatUniform("uGlowParams", glowBig, glowLit, glowGain, glowBodyIdx)
                            val eff = AndroidRenderEffect
                                .createRuntimeShaderEffect(shader, "backdrop")
                                .asComposeRenderEffect()
                            drawCache.cachedEffect = eff
                            drawCache.uF0x = f0x; drawCache.uF0y = f0y; drawCache.uF0w = f0w; drawCache.uF0h = f0h
                            drawCache.uF1x = f1x; drawCache.uF1y = f1y; drawCache.uF1w = f1w; drawCache.uF1h = f1h
                            drawCache.uF2x = f2x; drawCache.uF2y = f2y; drawCache.uF2w = f2w; drawCache.uF2h = f2h
                            drawCache.uA0 = a0; drawCache.uA1 = a1; drawCache.uA2 = a2
                            drawCache.uCount = countF
                            drawCache.uBlend = blendPx
                            drawCache.uDensity = density
                            drawCache.uBevel = bevelPx
                            drawCache.uDepth = depthPx
                            drawCache.uSat = sat
                            drawCache.uBright = bright
                            drawCache.uDark = darkF
                            drawCache.uDim = dimF
                            drawCache.uHi = hiF
                            drawCache.uLx = lx
                            drawCache.uLy = ly
                            drawCache.uT0r = t0r; drawCache.uT0g = t0g; drawCache.uT0b = t0b; drawCache.uT0a = t0a
                            drawCache.uT1r = t1r; drawCache.uT1g = t1g; drawCache.uT1b = t1b; drawCache.uT1a = t1a
                            drawCache.uT2r = t2r; drawCache.uT2g = t2g; drawCache.uT2b = t2b; drawCache.uT2a = t2a
                            drawCache.uShadR = shadowRadPx; drawCache.uShadO = shadowOffPx; drawCache.uShadOp = shadowOp
                            drawCache.uGlowCx = glowCx; drawCache.uGlowCy = glowCy; drawCache.uGlowRx = glowRx; drawCache.uGlowRy = glowRy
                            drawCache.uGlowBig = glowBig; drawCache.uGlowLit = glowLit; drawCache.uGlowGain = glowGain; drawCache.uGlowBodyIdx = glowBodyIdx
                            groupLayer.renderEffect = eff
                        }

                        translate(left = boxLeft.toFloat(), top = boxTop.toFloat()) {
                            drawLayer(groupLayer)
                        }
                    } else {
                        // Cold pre-bake / non-hardware fallback: crisp per-body rounded capsule fill
                        val fb = latestFallbackColor
                        val borderCol = (if (latestIsDark) Color.White else Color.Black)
                            .copy(alpha = if (latestIsDark) 0.14f else 0.08f)
                        val stroke = Stroke(width = 0.55.dp.toPx())
                        for (i in 0 until count) {
                            val b = scratch[order[i]]
                            if (b.alpha <= 0.005f) continue
                            val slotFill = b.slot?.tintOverrideProvider?.invoke()?.takeIf { it.isSpecified } ?: fb
                            val r = min(b.liveHalfW, b.liveHalfH)
                            val cr = CornerRadius(r, r)
                            val tl = Offset(b.liveCx - b.liveHalfW, b.liveCy - b.liveHalfH)
                            val sz = Size(b.liveHalfW * 2f, b.liveHalfH * 2f)
                            drawRoundRect(
                                color = slotFill.copy(alpha = (slotFill.alpha * b.alpha).coerceIn(0f, 1f)),
                                topLeft = tl,
                                size = sz,
                                cornerRadius = cr,
                            )
                            drawRoundRect(
                                color = borderCol.copy(alpha = (borderCol.alpha * b.alpha).coerceIn(0f, 1f)),
                                topLeft = tl,
                                size = sz,
                                cornerRadius = cr,
                                style = stroke,
                            )
                        }
                    }
                },
            content = content,
        )
    }
}
