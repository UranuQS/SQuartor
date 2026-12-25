package com.squartor.reader.ui.glass

import com.squartor.reader.IdleGpuPromoteGate
import com.squartor.reader.toPreUploadedHardwareOrSelf
import android.graphics.Bitmap
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeColorFilter
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.LightWaterfallFilter
import com.squartor.reader.model.LightWaterfallTransitionStyle
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Single-pass GPU 3-anchor OKLCH gradient map (`duotone` / `tritone`) with edge-clamped 1.35px
 * diagonal anti-staircase micro-filter + 3.6px wide lineart contrast sharpening + delicate
 * colored-pencil paper grain. Strictly clamps `fragCoord` & all neighbor taps inside
 * `[0.5, iRes - 0.5]` and outputs opaque `alpha = 1.0` so downstream hardware Gaussian blur
 * NEVER pulls transparent black `(0,0,0,0)` into screen edges.
 */
internal const val WATERFALL_COVER_GRADIENT_MAP_AGSL = """
uniform shader img;
uniform float2 iRes;
uniform float uDensity;
uniform float uLowResFactor;
uniform float3 cShadow;
uniform float3 cMid;
uniform float3 cHigh;
uniform float uMidPos;

float lumOf(half4 p) {
    float pa = float(p.a);
    float3 prgb = pa > 0.001 ? float3(p.rgb) / pa : float3(0.0);
    return clamp(dot(prgb, float3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float2 maxC = max(iRes - 0.5, float2(0.5));
    float2 fc = clamp(fragCoord, float2(0.5), maxC);
    half4 s = img.eval(fc);
    float cLuma = lumOf(s);
    // Gentle print-plate pre-soften: keeps HD faces/lines crisp while softening 1px noise cleanly
    float preR = mix(1.05 * uDensity, 0.65 * uDensity, uLowResFactor);
    float diagAvg = 0.25 * (
        lumOf(img.eval(clamp(fc + float2(preR, preR), float2(0.5), maxC))) +
        lumOf(img.eval(clamp(fc + float2(-preR, preR), float2(0.5), maxC))) +
        lumOf(img.eval(clamp(fc + float2(preR, -preR), float2(0.5), maxC))) +
        lumOf(img.eval(clamp(fc + float2(-preR, -preR), float2(0.5), maxC)))
    );
    float smoothLuma = mix(cLuma, diagAvg, 0.42);
    float wideR = max(2.2 * uDensity, 3.0);
    float wideAvg = 0.25 * (
        lumOf(img.eval(clamp(fc + float2(wideR, 0.0), float2(0.5), maxC))) +
        lumOf(img.eval(clamp(fc + float2(-wideR, 0.0), float2(0.5), maxC))) +
        lumOf(img.eval(clamp(fc + float2(0.0, wideR), float2(0.5), maxC))) +
        lumOf(img.eval(clamp(fc + float2(0.0, -wideR), float2(0.5), maxC)))
    );
    float baseLuma = clamp((smoothLuma - 0.49) * 1.16 + 0.51, 0.0, 1.0);

    // Unified Japanese 45-degree AM manga halftone screen + subtle DoG print contour across ALL covers
    float cellPx = max(2.9 * uDensity, 2.4);
    float2 rot = float2(fc.x + fc.y, -fc.x + fc.y) * (0.70710678 / cellPx);
    float2 cellUv = fract(rot) - 0.5;
    float dist = length(cellUv);
    float inkNeed = clamp(1.0 - baseLuma, 0.0, 1.0);
    float dotR = sqrt(inkNeed) * 0.525;
    float aa = 0.72 / cellPx;
    float dotCover = 1.0 - smoothstep(dotR - aa, dotR + aa, dist);
    float dog = clamp((wideAvg - smoothLuma - 0.015) * 4.8, 0.0, 1.0);
    float luma = clamp(baseLuma * 0.62 + (1.0 - dotCover) * 0.38 - dog * 0.18, 0.0, 1.0);

    float3 mapped;
    if (luma < uMidPos) {
        float t = clamp(luma / max(uMidPos, 0.01), 0.0, 1.0);
        mapped = mix(cShadow, cMid, t);
    } else {
        float t = clamp((luma - uMidPos) / max(1.0 - uMidPos, 0.01), 0.0, 1.0);
        mapped = mix(cMid, cHigh, t);
    }
    // Subtle status-bar readability breath strictly on dark-top covers (0% effect on light skies!)
    float topBand = smoothstep(0.14, 0.0, fc.y / max(iRes.y, 1.0));
    float topDarkness = smoothstep(0.58, 0.14, baseLuma);
    mapped = mix(mapped, cHigh, topBand * topDarkness * 0.44);

    float grain = (fract(52.9829189 * fract(dot(floor(fc * 0.65), float2(0.06711056, 0.00583715)))) - 0.5) * 0.022;
    mapped = clamp(mapped + float3(grain), 0.0, 1.0);
    return half4(half3(mapped), 1.0);
}
"""

/**
 * Single-pass GPU Dark `obsidianSkylight` crisp graphite pencil relief + silky theme skylight
 * matching `ReadingNowBackdrop.kt`'s `WATERFALL_OBSIDIAN_SKYLIGHT_AGSL`, strictly edge-clamped
 * to `[0.5, iRes - 0.5]` with adaptive Japanese halftone screen on low-res thumbnails.
 */
internal const val WATERFALL_COVER_OBSIDIAN_SKYLIGHT_AGSL = """
uniform shader img;
uniform float2 iRes;
uniform float uDensity;
uniform float uLowResFactor;
uniform float uWaveAnchorY;
uniform float3 uSkyLight;
uniform float3 uSkyVeil;
uniform float3 uFloor;

float darkLumOf(half4 p) {
    float3 prgb = float3(p.rgb);
    return dot(prgb, float3(0.299, 0.587, 0.114));
}

half4 main(float2 fragCoord) {
    float w = max(iRes.x, 1.0);
    float anchorH = max(uWaveAnchorY, 1.0);
    float2 maxC = max(iRes - 0.5, float2(0.5));
    float2 fc = clamp(fragCoord, float2(0.5), maxC);
    float u = fc.x / w;
    float vBanner = fc.y / anchorH;

    half4 s = img.eval(fc);
    float3 rgb = float3(s.rgb);
    float maxCVal = max(rgb.r, max(rgb.g, rgb.b));
    float cLum = darkLumOf(s);
    float preR = mix(1.45 * uDensity, 0.70 * uDensity, uLowResFactor);
    float diagLum = 0.25 * (
        darkLumOf(img.eval(clamp(fc + float2(preR, preR), float2(0.5), maxC))) +
        darkLumOf(img.eval(clamp(fc + float2(-preR, preR), float2(0.5), maxC))) +
        darkLumOf(img.eval(clamp(fc + float2(preR, -preR), float2(0.5), maxC))) +
        darkLumOf(img.eval(clamp(fc + float2(-preR, -preR), float2(0.5), maxC)))
    );
    float smoothLum = mix(cLum, diagLum, 0.54);
    float wideR = max(2.2 * uDensity, 3.0);
    float wideLum = 0.25 * (
        darkLumOf(img.eval(clamp(fc + float2(wideR, 0.0), float2(0.5), maxC))) +
        darkLumOf(img.eval(clamp(fc + float2(-wideR, 0.0), float2(0.5), maxC))) +
        darkLumOf(img.eval(clamp(fc + float2(0.0, wideR), float2(0.5), maxC))) +
        darkLumOf(img.eval(clamp(fc + float2(0.0, -wideR), float2(0.5), maxC)))
    );
    float baseLum = clamp(smoothLum, 0.0, 1.0);
    // Unified Japanese 45-degree silver-graphite AM halftone screen across ALL Dark Mode covers
    float cellPx = max(3.2 * uDensity, 2.5);
    float2 rot = float2(fc.x + fc.y, -fc.x + fc.y) * (0.70710678 / cellPx);
    float2 cellUv = fract(rot) - 0.5;
    float dist = length(cellUv);
    float dotR = sqrt(clamp(baseLum, 0.0, 1.0)) * 0.52;
    float aa = 0.72 / cellPx;
    float dotLight = 1.0 - smoothstep(dotR - aa, dotR + aa, dist);
    float dog = clamp((wideLum - smoothLum - 0.015) * 4.5, 0.0, 1.0);
    float lum = clamp(baseLum * 0.62 + dotLight * 0.38 - dog * 0.16, 0.0, 1.0);

    float coverPresence = smoothstep(0.014, 0.068, maxCVal);
    float t = pow(smoothstep(0.02, 0.96, lum), 1.18);
    float3 reliefDark = float3(0.024, 0.025, 0.030);
    float3 reliefLight = float3(0.205, 0.212, 0.236);
    float3 neutralRelief = mix(reliefDark, reliefLight, t) * coverPresence;

    float vScreen = vBanner * 0.42;
    float vSky = exp(-vScreen * vScreen * 14.0) * smoothstep(0.47, 0.0, vScreen);
    float lowerGlow = 0.26 * smoothstep(1.95, 0.72, vBanner);
    float hArch = 0.44 + 0.56 * exp(-pow((u - 0.62) * 1.65, 2.0));
    float silkFold = 0.92 + 0.08 * sin((u * 2.8 - vScreen * 2.1) * 3.14159);
    float sky = clamp((vSky + lowerGlow) * hArch * silkFold, 0.0, 1.0);

    float3 coverSkylight = uSkyLight * (0.070 + 0.28 * pow(t, 1.32)) * coverPresence * sky;
    float3 gapAirVeil = uSkyVeil * (0.115 * sky * sky);
    float3 lit = neutralRelief * (0.68 + 0.32 * hArch) + coverSkylight + gapAirVeil * (1.0 - neutralRelief * 1.4);

    float nonBlack = step(0.002, max(lit.r, max(lit.g, lit.b)));
    float grain = (fract(52.9829189 * fract(dot(floor(fc * 0.65), float2(0.06711056, 0.00583715)))) - 0.5) * 0.014;
    float dither = (fract(52.9829189 * fract(dot(fc, float2(0.06711056, 0.00583715)))) - 0.5) / 255.0;
    float3 outCol = clamp(lit + float3((grain + dither) * nonBlack), 0.0, 1.0);
    return half4(half3(outCol), 1.0);
}
"""

internal const val WATERFALL_COVER_LIGHT_HALFTONE_AGSL = """
uniform shader img;
uniform float2 iRes;
uniform float uDensity;
uniform float3 cShadow;
uniform float3 cMid;
uniform float3 cHigh;

float sampleLum(float2 pt, float2 maxC) {
    half4 p = img.eval(clamp(pt, float2(0.5), maxC));
    float pa = float(p.a);
    float3 prgb = pa > 0.001 ? float3(p.rgb) / pa : float3(0.0);
    return clamp(dot(prgb, float3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float2 maxC = max(iRes - 0.5, float2(0.5));
    float2 fc = clamp(fragCoord, float2(0.5), maxC);
    float origLum = sampleLum(fc, maxC);
    float rDog = max(1.45 * uDensity, 1.8);
    float localAvg = 0.25 * (
        sampleLum(fc + float2(rDog, 0.0), maxC) +
        sampleLum(fc + float2(-rDog, 0.0), maxC) +
        sampleLum(fc + float2(0.0, rDog), maxC) +
        sampleLum(fc + float2(0.0, -rDog), maxC)
    );
    float baseLuma = clamp((origLum - 0.46) * 1.20 + 0.48, 0.0, 1.0);
    float dog = clamp((localAvg - origLum - 0.016) * 4.5, 0.0, 1.0);

    float cellPx = max(2.7 * uDensity, 3.2);
    float2 rot = float2(fc.x + fc.y, -fc.x + fc.y) * (0.70710678 / cellPx);
    float2 cellUv = fract(rot) - 0.5;
    float dist = length(cellUv);
    float dotR = sqrt(clamp(1.0 - baseLuma, 0.0, 1.0)) * 0.52;
    float aa = 0.76 / cellPx;
    float dotCover = 1.0 - smoothstep(dotR - aa, dotR + aa, dist);

    float grain = (fract(52.9829189 * fract(dot(floor(fc * 0.65), float2(0.06711056, 0.00583715)))) - 0.5) * 0.018;
    float finalLuma = clamp(baseLuma * 0.56 + (1.0 - dotCover) * 0.44 - dog * 0.18 + grain, 0.0, 1.0);

    float3 cPaperHigh = mix(cMid, cHigh, 0.74);
    float3 mapped;
    if (finalLuma < 0.52) {
        mapped = mix(cShadow, cMid, clamp(finalLuma / 0.52, 0.0, 1.0));
    } else {
        mapped = mix(cMid, cPaperHigh, clamp((finalLuma - 0.52) / 0.48, 0.0, 1.0));
    }

    float topBand = smoothstep(0.14, 0.0, fc.y / max(iRes.y, 1.0));
    float topDarkness = smoothstep(0.58, 0.14, baseLuma);
    mapped = mix(mapped, cPaperHigh, topBand * topDarkness * 0.32);

    float dither = (fract(52.9829189 * fract(dot(fc, float2(0.06711056, 0.00583715)))) - 0.5) / 255.0;
    return half4(half3(clamp(mapped + float3(dither), 0.0, 1.0)), 1.0);
}
"""

internal const val WATERFALL_COVER_DARK_HALFTONE_SKYLIGHT_AGSL = """
uniform shader img;
uniform float2 iRes;
uniform float uDensity;
uniform float uWaveAnchorY;
uniform float3 uSkyLight;
uniform float3 uSkyVeil;
uniform float3 uFloor;

float sampleLum(float2 pt, float2 maxC) {
    half4 p = img.eval(clamp(pt, float2(0.5), maxC));
    float3 prgb = float3(p.rgb);
    return dot(prgb, float3(0.299, 0.587, 0.114));
}

half4 main(float2 fragCoord) {
    float w = max(iRes.x, 1.0);
    float anchorH = max(uWaveAnchorY, 1.0);
    float2 maxC = max(iRes - 0.5, float2(0.5));
    float2 fc = clamp(fragCoord, float2(0.5), maxC);
    float u = fc.x / w;
    float vBanner = fc.y / anchorH;

    half4 s = img.eval(fc);
    float3 rgb = float3(s.rgb);
    float maxCVal = max(rgb.r, max(rgb.g, rgb.b));
    float origLum = dot(rgb, float3(0.299, 0.587, 0.114));
    float coverPresence = smoothstep(0.014, 0.068, maxCVal);

    float rDog = max(1.45 * uDensity, 1.8);
    float localAvg = 0.25 * (
        sampleLum(fc + float2(rDog, 0.0), maxC) +
        sampleLum(fc + float2(-rDog, 0.0), maxC) +
        sampleLum(fc + float2(0.0, rDog), maxC) +
        sampleLum(fc + float2(0.0, -rDog), maxC)
    );
    float baseLuma = clamp((origLum - 0.46) * 1.18 + 0.49, 0.0, 1.0);
    float dog = clamp((localAvg - origLum - 0.016) * 4.5, 0.0, 1.0);

    float cellPx = max(2.7 * uDensity, 3.2);
    float2 rot = float2(fc.x + fc.y, -fc.x + fc.y) * (0.70710678 / cellPx);
    float2 cellUv = fract(rot) - 0.5;
    float dist = length(cellUv);
    float dotR = sqrt(clamp(1.0 - baseLuma, 0.0, 1.0)) * 0.52;
    float aa = 0.76 / cellPx;
    float dotCover = 1.0 - smoothstep(dotR - aa, dotR + aa, dist);

    float grain = (fract(52.9829189 * fract(dot(floor(fc * 0.65), float2(0.06711056, 0.00583715)))) - 0.5) * 0.016;
    float finalLuma = clamp(baseLuma * 0.56 + (1.0 - dotCover) * 0.44 - dog * 0.18 + grain, 0.0, 1.0);

    float t = pow(smoothstep(0.02, 0.96, finalLuma), 1.08);
    float3 reliefDark = float3(0.024, 0.025, 0.030);
    float3 reliefLight = float3(0.220, 0.226, 0.248);
    float3 neutralRelief = mix(reliefDark, reliefLight, t) * coverPresence;

    float vScreen = vBanner * 0.42;
    float vSky = exp(-vScreen * vScreen * 14.0) * smoothstep(0.47, 0.0, vScreen);
    float lowerGlow = 0.26 * smoothstep(1.95, 0.72, vBanner);
    float hArch = 0.44 + 0.56 * exp(-pow((u - 0.62) * 1.65, 2.0));
    float silkFold = 0.92 + 0.08 * sin((u * 2.8 - vScreen * 2.1) * 3.14159);
    float sky = clamp((vSky + lowerGlow) * hArch * silkFold, 0.0, 1.0);

    float3 coverSkylight = uSkyLight * (0.075 + 0.36 * pow(t, 1.15)) * coverPresence * sky;
    float3 gapAirVeil = uSkyVeil * (0.115 * sky * sky);
    float3 lit = neutralRelief * (0.68 + 0.32 * hArch) + coverSkylight + gapAirVeil * (1.0 - neutralRelief * 1.4);

    float nonBlack = step(0.002, max(lit.r, max(lit.g, lit.b)));
    float dither = (fract(52.9829189 * fract(dot(fc, float2(0.06711056, 0.00583715)))) - 0.5) / 255.0;
    float3 outCol = clamp(lit + float3(dither * nonBlack), 0.0, 1.0);
    return half4(half3(outCol), 1.0);
}
"""

/**
 * Vitro 0.1.0 Optical-Parity Curved-Wave Liquid Glass AGSL (`uniform shader backdrop` = clean
 * pre-blurred opaque fixed-portrait `GraphicsLayer`, zero black-edge blur bleed):
 * - Identical optical physics to `SinglePassAgslLiquidGlass.kt` (`TRUE_REFRACTION_SINGLE_AGSL`),
 *   swapping only the boundary SDF/normal from rounded-box to our sweeping curved wave `yWave(u, t)`:
 *   1. Exact perpendicular distance `sd` & unit outward normal `dir` along the wave crest;
 *   2. Exact Vitro cubic curved-bevel refraction (`shift = -dir * uDepth * slope^3`) + delicate
 *      edge chromatic micro-dispersion along the curved wave lip;
 *   3. Exact Vitro nonlinear iOS 26/27 `pale` / `deep` luminance & vibrancy curve (`uBrightness`,
 *      `uSaturation`) lifting dark teal shadows into airy milk-glass in Light Mode and lifting dark
 *      obsidian into luminous `#1E1E28` crystal in Dark Mode;
 *   4. Exact Vitro directional grazing Fresnel rim (`dot(dir, uLight)` -> `paleVivid` / `deepVivid`
 *      + `rimRestore`) so highlight intensity naturally follows the wave slope angle;
 *   5. Smooth C2 quintic melt (`uMeltStartY -> uFloorEndY`) into pure `#FFFFFF` / `#000000` across
 *      the CTA bottom runway so Synopsis & Chapter List begin seamlessly on pure L0 canvas.
 */
internal const val WATERFALL_WAVE_VITRO_GLASS_AGSL = """
uniform shader backdrop;
uniform float2 iRes;
uniform float uContentTopY;
uniform float uTime;
uniform float uBaseCrestY;
uniform float uArchLift;
uniform float uDriftAmp;
uniform float uMinY;
uniform float uMaxY;
uniform float uMeltStartY;
uniform float uFloorEndY;
uniform float uDensity;
uniform float uBevel;
uniform float uDepth;
uniform float uSaturation;
uniform float uBrightness;
uniform float uDark;
uniform float uDimming;
uniform float uHighlight;
uniform float2 uLight;
uniform float4 uTint;
uniform float3 cBridge;
uniform float3 cWarm;
uniform float3 cFloor;
uniform float uUseAuroraCurtain;

float waveYAt(float u) {
    float archPos = clamp((u - 0.28) / 0.90, 0.0, 1.0);
    float sArch = sin(archPos * 3.14159265);
    float arch = sArch * sArch;
    float drift = 0.65 * sin(u * 3.60 - uTime * 0.34)
                + 0.35 * sin(u * 6.00 - uTime * 0.21 + 1.30);
    return clamp(uBaseCrestY - arch * uArchLift + drift * uDriftAmp, uMinY, uMaxY);
}

half4 main(float2 coord) {
    float w = max(iRes.x, 1.0);
    float h = max(iRes.y, 1.0);
    float u = clamp(coord.x / w, 0.0, 1.0);
    float y = coord.y;

    float yW = waveYAt(u);
    // Fast early-out: leave the upper fixed crisp portrait 100% transparent & untouched.
    if (y < yW - 2.0 * uDensity) {
        return half4(0.0);
    }

    float uL = max(u - 0.005, 0.0);
    float uR = min(u + 0.005, 1.0);
    float slopeW = (waveYAt(uR) - waveYAt(uL)) / max((uR - uL) * w, 1.0);
    float invLen = inversesqrt(1.0 + slopeW * slopeW);
    // Outward normal pointing UP & OUT of the glass into the sharp top banner
    float2 dir = float2(slopeW, -1.0) * invLen;
    // Exact perpendicular signed distance (`< 0` inside glass, `> 0` outside)
    float sd = (yW - y) * invLen;
    float cover = clamp(0.5 - sd, 0.0, 1.0);
    if (cover <= 0.001) {
        return half4(0.0);
    }

    float inset = max(-sd, 0.0);
    float slope = 1.0 - clamp(inset / max(uBevel, 1.0), 0.0, 1.0);
    float slope3 = slope * slope * slope;
    // Exact Vitro cubic curved-bevel refraction pulling live pixels inward along the wave lip
    float2 shift = -dir * uDepth * slope3;
    float2 minBound = float2(0.5, max(0.5, uContentTopY + 0.5));
    float2 maxBound = max(minBound, float2(w - 0.5, h - 0.5));
    float2 samplePos = clamp(coord + shift, minBound, maxBound);

    float3 baseCol = backdrop.eval(samplePos).rgb;
    float dispPx = (uDark < 0.5 ? 0.9 : 1.3) * uDensity * slope3;
    float rDisp = backdrop.eval(clamp(samplePos - dir * dispPx, minBound, maxBound)).r;
    float bDisp = backdrop.eval(clamp(samplePos + dir * dispPx, minBound, maxBound)).b;
    float3 color = float3(
        mix(baseCol.r, rDisp, 0.45 * slope3),
        baseCol.g,
        mix(baseCol.b, bDisp, 0.45 * slope3)
    );

    float3 weights = float3(0.2126, 0.7152, 0.0722);
    color = max(mix(float3(dot(color, weights)), color, uSaturation), 0.0);

    // Exact Vitro directional grazing Fresnel rim (angle-responsive 1dp optical bevel edge)
    float facing = dot(dir, uLight);
    float rim = 1.0 - smoothstep(0.75 * uDensity, 1.45 * uDensity, inset);
    float edge = rim * (0.14 + 0.86 * abs(facing)) * uHighlight;

    // Exact Vitro nonlinear iOS 26/27 pale / deep luminance & vibrancy curve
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
    color = mix(color, uTint.rgb, uTint.a);
    float rimRestore = uDark > 0.5 ? (edge * 0.14 * uTint.a) : (edge * 0.50);
    color += float3(rimRestore);
    color *= 1.0 - uDimming;

    // Bottom Transition Light Curtain (1:1 synced with Waterfall `过渡光幕` setting):
    // - `auroraWave` (`uUseAuroraCurtain > 0.5`): exact ReadingNow broad lazy ocean-silk dual-sine
    //   rolling aurora curtain (`w1/w2`) + iridescent `cBridge <-> cWarm` sheen + OKLAB lightness lift;
    // - `prismCloud` (`uUseAuroraCurtain <= 0.5`): smooth C2 quintic mist floor paired with drifting
    //   radial prism clouds drawn directly over the CTA -> chapter-tab seam.
    float auroraWavePx = 0.0;
    if (uUseAuroraCurtain > 0.5) {
        float w1 = sin(u * 6.60 - uTime * 0.34);
        float w2 = sin(u * 10.40 - uTime * 0.19 + 1.8);
        auroraWavePx = (11.0 * w1 + 4.5 * w2) * uDensity;
    }
    float yStart = uMeltStartY + auroraWavePx;
    float yEnd = uFloorEndY + auroraWavePx;
    float meltT = clamp((y - yStart) / max(yEnd - yStart, 1.0), 0.0, 1.0);
    float uPow = pow(meltT, 1.12);
    float qMelt = uPow * uPow * uPow * (10.0 + uPow * (-15.0 + 6.0 * uPow));
    float meltAlpha = qMelt;
    if (uDark < 0.5) {
        float lT = 0.704 + (1.0 - 0.704) * qMelt;
        float cOut = pow(lT, 1.3636);
        meltAlpha = clamp((cOut - 0.62) / 0.38, 0.0, 1.0);
    }
    float sheen = 0.5 + 0.5 * sin(u * 6.28318 - uTime * 0.28 + 0.9);
    float sheenMix = uUseAuroraCurtain > 0.5 ? (sheen * (uDark < 0.5 ? 0.40 : 0.48)) : 0.0;
    float3 veilCol = mix(cBridge, cWarm, sheenMix);
    float wm = clamp((meltT - (uDark < 0.5 ? 0.26 : 0.36)) / (uDark < 0.5 ? 0.58 : 0.50), 0.0, 1.0);
    float swm = wm * wm * (3.0 - 2.0 * wm);
    float3 meltTarget = mix(veilCol, cFloor, swm);
    color = mix(color, meltTarget, meltAlpha);

    float dither = (fract(52.9829189 * fract(dot(coord, float2(0.06711056, 0.00583715)))) - 0.5) / 255.0;
    color = clamp(color + float3(dither * step(0.004, cover) * step(meltT, 0.99)), 0.0, 1.0);
    return half4(half3(color * cover), half(cover));
}
"""

private class DetailWaterfallObsidianEffectCache {
    var shader: RuntimeShader? = null
    var composeEffect: RenderEffect? = null
    var filterOrd: Int = -1
    var w: Int = -1
    var h: Int = -1
    var anchorPx: Int = -1
    var seedArgb: Int = 0
    var floorArgb: Int = 0
    var lowResKey: Int = -1
    var densityKey: Int = -1
}

private class DetailWaterfallGradientMapEffectCache {
    var shader: RuntimeShader? = null
    var composeEffect: RenderEffect? = null
    var w: Int = -1
    var h: Int = -1
    var seedArgb: Int = 0
    var filterOrd: Int = -1
    var lowResKey: Int = -1
    var densityKey: Int = -1
}

internal fun computeWaveLightDirection(angleDegrees: Float): Pair<Float, Float> {
    val rad = Math.toRadians(angleDegrees.toDouble())
    return cos(rad).toFloat() to sin(rad).toFloat()
}

internal data class DetailWaterfallWaveKey(
    val width: Int,
    val height: Int,
    val anchorPx: Int,
    val meltStartYPx: Int,
    val floorEndYPx: Int,
    val blurKey: Int,
    val distortionKey: Int,
    val transitionOrd: Int,
    val isLight: Boolean,
    val seedArgb: Int,
    val floorArgb: Int,
    val densityKey: Int,
)

internal data class DetailWaveCurtainShaderParams(
    val w: Float,
    val h: Float,
    val density: Float,
    val baseCrestY: Float,
    val archLiftPx: Float,
    val driftAmpPx: Float,
    val minClampY: Float,
    val maxClampY: Float,
    val resolvedMeltStartY: Float,
    val resolvedFloorEndY: Float,
    val bevelPx: Float,
    val depthPx: Float,
    val lx: Float,
    val ly: Float,
    val bright: Float,
    val highlight: Float,
    val tintColor: Color,
    val bridgeColor: Color,
    val auroraWarm: Color,
    val canvasBg: Color,
    val effectiveSaturation: Float,
    val darkF: Float,
    val dimF: Float,
    val auroraF: Float,
    val waveKey: DetailWaterfallWaveKey,
)

internal fun computeDetailWaveCurtainShaderParams(
    w: Float,
    h: Float,
    density: Float,
    anchorPxRaw: Float,
    meltStartYPxRaw: Float?,
    floorEndYPxRaw: Float?,
    seedColor: Color,
    canvasBg: Color,
    isLight: Boolean,
    blurLevelRaw: Float,
    distortionLevelRaw: Float,
    transitionStyle: LightWaterfallTransitionStyle,
    lightAngleDegrees: Float = io.github.itshedimisawi.vitro.Glass.Regular.lightAngle,
    glassSaturation: Float = if (isLight) 1.22f else 1.12f,
    glassDimming: Float = 0f,
): DetailWaveCurtainShaderParams {
    val blurLevel = blurLevelRaw.coerceIn(0f, 1f)
    val distortionLevel = distortionLevelRaw.coerceIn(0f, 1f)
    val useAuroraCurtain = transitionStyle == LightWaterfallTransitionStyle.auroraWave
    val wash = computeWaterfallColorWashPalette(seedColor, isLight)
    val auroraWarm = if (isLight) {
        lerpColor(Color.White, wash.auroraOrb2, 0.36f)
    } else {
        lerpColor(canvasBg, wash.auroraOrb2, 0.72f)
    }
    val anchorPx = anchorPxRaw.coerceIn(1f, h)
    val baseCrestY = anchorPx - 16f * density
    val archLiftPx = (28f * density).coerceAtMost(anchorPx * 0.13f)
    val driftAmpPx = (4.2f * density).coerceAtMost(anchorPx * 0.022f)
    val minClampY = (anchorPx - 52f * density).coerceAtLeast(h * 0.16f)
    val maxClampY = (anchorPx - 6f * density).coerceAtLeast(minClampY + 1f)
    val waveBottomMarginPx = if (useAuroraCurtain) 16f * density else 2f * density
    val maxSafeFloorY = (h - waveBottomMarginPx).coerceAtLeast(maxClampY + 24f * density)
    val resolvedFloorEndY = (floorEndYPxRaw?.takeIf { it.isFinite() && it > 0f } ?: maxSafeFloorY)
        .coerceIn(maxClampY + 24f * density, maxSafeFloorY)
    val resolvedMeltStartY = (meltStartYPxRaw?.takeIf { it.isFinite() && it > 0f } ?: (resolvedFloorEndY - 124f * density))
        .coerceIn(
            maxClampY + 8f * density,
            (resolvedFloorEndY - 36f * density).coerceAtLeast(maxClampY + 8f * density),
        )
    val distortionScale = 0.55f + 0.45f * distortionLevel
    val bevelPx = (14f * density * distortionScale).coerceAtLeast(4f)
    val depthPx = (28f * density * distortionScale).coerceAtLeast(0f)
    val (lx, ly) = computeWaveLightDirection(lightAngleDegrees)
    val bright = if (isLight) {
        (0.08f + blurLevel * 0.24f).coerceIn(0.06f, 0.32f)
    } else {
        (0.38f + blurLevel * 0.14f).coerceIn(0.36f, 0.52f)
    }
    val highlight = if (isLight) 1.12f else 1.08f
    val easeBlur = 0.35f * blurLevel + 0.65f * blurLevel * blurLevel
    val readingNowWaveTint = lerpColor(wash.backdropMid, wash.glassTintBase, 0.42f)
    val tintColor = if (isLight) {
        readingNowWaveTint.copy(alpha = (0.28f + easeBlur * 0.14f).coerceIn(0.26f, 0.42f))
    } else {
        Color(0xFF1E1E28).copy(alpha = (0.34f + blurLevel * 0.14f).coerceIn(0.32f, 0.48f))
    }
    val bridgeColor = if (isLight) {
        wash.dissolveBridge
    } else {
        lerpColor(canvasBg, wash.dissolveBridge, 0.55f)
    }
    val effectiveSaturation = if (isLight) 1.22f else glassSaturation
    val darkF = if (isLight) 0f else 1f
    val dimF = glassDimming.coerceIn(0f, 1f)
    val auroraF = if (useAuroraCurtain) 1f else 0f
    val key = DetailWaterfallWaveKey(
        width = w.roundToInt().coerceAtLeast(1),
        height = h.roundToInt().coerceAtLeast(1),
        anchorPx = anchorPx.roundToInt().coerceAtLeast(1),
        meltStartYPx = resolvedMeltStartY.roundToInt(),
        floorEndYPx = resolvedFloorEndY.roundToInt(),
        blurKey = (blurLevel * 100f).roundToInt(),
        distortionKey = (distortionLevel * 100f).roundToInt(),
        transitionOrd = transitionStyle.ordinal,
        isLight = isLight,
        seedArgb = seedColor.toArgb(),
        floorArgb = canvasBg.toArgb(),
        densityKey = (density * 100f).roundToInt(),
    )
    return DetailWaveCurtainShaderParams(
        w = w,
        h = h,
        density = density,
        baseCrestY = baseCrestY,
        archLiftPx = archLiftPx,
        driftAmpPx = driftAmpPx,
        minClampY = minClampY,
        maxClampY = maxClampY,
        resolvedMeltStartY = resolvedMeltStartY,
        resolvedFloorEndY = resolvedFloorEndY,
        bevelPx = bevelPx,
        depthPx = depthPx,
        lx = lx,
        ly = ly,
        bright = bright,
        highlight = highlight,
        tintColor = tintColor,
        bridgeColor = bridgeColor,
        auroraWarm = auroraWarm,
        canvasBg = canvasBg,
        effectiveSaturation = effectiveSaturation,
        darkF = darkF,
        dimF = dimF,
        auroraF = auroraF,
        waveKey = key,
    )
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun applyDetailWaveCurtainUniforms(
    shader: RuntimeShader,
    params: DetailWaveCurtainShaderParams,
    scrollOffsetPx: Float,
    tSec: Float,
) {
    shader.setFloatUniform("iRes", params.w, params.h)
    shader.setFloatUniform("uContentTopY", scrollOffsetPx)
    shader.setFloatUniform("uTime", tSec)
    shader.setFloatUniform("uBaseCrestY", params.baseCrestY)
    shader.setFloatUniform("uArchLift", params.archLiftPx)
    shader.setFloatUniform("uDriftAmp", params.driftAmpPx)
    shader.setFloatUniform("uMinY", params.minClampY)
    shader.setFloatUniform("uMaxY", params.maxClampY)
    shader.setFloatUniform("uMeltStartY", params.resolvedMeltStartY)
    shader.setFloatUniform("uFloorEndY", params.resolvedFloorEndY)
    shader.setFloatUniform("uDensity", params.density)
    shader.setFloatUniform("uBevel", params.bevelPx)
    shader.setFloatUniform("uDepth", params.depthPx)
    shader.setFloatUniform("uSaturation", params.effectiveSaturation)
    shader.setFloatUniform("uBrightness", params.bright)
    shader.setFloatUniform("uDark", params.darkF)
    shader.setFloatUniform("uDimming", params.dimF)
    shader.setFloatUniform("uHighlight", params.highlight)
    shader.setFloatUniform("uLight", params.lx, params.ly)
    shader.setFloatUniform(
        "uTint",
        params.tintColor.red,
        params.tintColor.green,
        params.tintColor.blue,
        params.tintColor.alpha,
    )
    shader.setFloatUniform("cBridge", params.bridgeColor.red, params.bridgeColor.green, params.bridgeColor.blue)
    shader.setFloatUniform("cWarm", params.auroraWarm.red, params.auroraWarm.green, params.auroraWarm.blue)
    shader.setFloatUniform("cFloor", params.canvasBg.red, params.canvasBg.green, params.canvasBg.blue)
    shader.setFloatUniform("uUseAuroraCurtain", params.auroraF)
}

/**
 * Shared offscreen GPU backdrop state connecting the pinned non-scrolling portrait layer
 * ([WaterfallFixedCoverBackdrop], z = 0 behind `LazyColumn`) with the scrolling Vitro-parity
 * curved-wave Liquid Glass curtain ([WaterfallWaveLiquidGlassCurtain], inside `LazyColumn`).
 *
 * Sealed inside `ui/glass/` so business screens never touch `GraphicsLayer`, `RuntimeShader`,
 * or `RenderEffect` directly.
 */
@Stable
class WaterfallCoverBackdropHostState internal constructor(
    internal val srcLayer: GraphicsLayer,
    internal val blurPassLayer: GraphicsLayer,
    internal val bakedBlurLayer: GraphicsLayer,
    internal val flowSecondsState: FloatState,
    internal val flowActiveState: State<Boolean>?,
) {
    internal var hasValidBake: Boolean = false
    internal var liveLayersValid: Boolean = false
    internal var bakedWidth: Int = -1
    internal var bakedHeight: Int = -1
    internal var bakedDstY: Int = Int.MIN_VALUE
    internal var bakedBmpId: Int = 0
    internal var bakedSeedArgb: Int = 0
    internal var bakedFilterOrd: Int = -1
    internal var bakedIsLight: Boolean = true
    internal var bakedBlurPxInt: Int = -1
    internal var bakedPanPadPx: Int = 0
    internal var bakedMaxPanY: Float = 0f
    internal var bakedBlurInvSx: Float = 1f
    internal var bakedBlurInvSy: Float = 1f
    internal var cachedBlurEffect: RenderEffect? = null
    internal var cachedBlurEffectPxInt: Int = -1
    internal var blurBakeVersion: Long = 0L
    internal var bakedSrcBitmap: ImageBitmap? = null
    internal var bakedBlurSourceBitmap: ImageBitmap? = null
    internal var bakedWaveBitmap: ImageBitmap? = null
    internal var bakedWaveKey: DetailWaterfallWaveKey? = null
    internal var bakedBackdropKey: DetailWaterfallBackdropKey? = null
    internal var bakedBlurHardwarePromoted: Boolean = false
    internal val gpuBakeReadyTick = mutableIntStateOf(0)
    internal val blurBakePromoteTick = mutableIntStateOf(0)
    internal var backdropDrawnOnce: Boolean = false
    internal var waveDrawnOnce: Boolean = false
    internal var usingLiveBackdropRenderEffect: Boolean = true
    internal var usingLiveWaveRenderEffect: Boolean = true

    internal val isLiveRenderEffectFree: Boolean
        get() = backdropDrawnOnce &&
            waveDrawnOnce &&
            !usingLiveBackdropRenderEffect &&
            !usingLiveWaveRenderEffect

    internal val isFlowActiveNow: Boolean
        get() = flowActiveState?.value == true

    internal fun releaseOffscreen() {
        hasValidBake = false
        liveLayersValid = false
        bakedWidth = -1
        bakedHeight = -1
        bakedDstY = Int.MIN_VALUE
        bakedBmpId = 0
        bakedPanPadPx = 0
        bakedMaxPanY = 0f
        bakedBlurInvSx = 1f
        bakedBlurInvSy = 1f
        bakedSrcBitmap = null
        bakedBlurSourceBitmap = null
        bakedWaveBitmap = null
        bakedWaveKey = null
        bakedBackdropKey = null
        bakedBlurHardwarePromoted = false
        cachedBlurEffect = null
        cachedBlurEffectPxInt = -1
        backdropDrawnOnce = false
        waveDrawnOnce = false
        usingLiveBackdropRenderEffect = true
        usingLiveWaveRenderEffect = true
        blurBakeVersion++
        srcLayer.compositingStrategy = LayerCompositingStrategy.Auto
        srcLayer.renderEffect = null
        blurPassLayer.compositingStrategy = LayerCompositingStrategy.Auto
        blurPassLayer.renderEffect = null
        bakedBlurLayer.compositingStrategy = LayerCompositingStrategy.Auto
        bakedBlurLayer.renderEffect = null
    }
}

/**
 * Process-wide pool for Detail Waterfall AGSL `RuntimeShader`s so opening `OnlineComicDetailPage`
 * never stalls the main thread compiling 3 RuntimeShaders on Frame 0 (Android's
 * `RenderEffect.createRuntimeShaderEffect` snapshots uniforms immediately at call time).
 */
internal object WaterfallCoverAgslShaderPool {
    private var gradientMapShader: RuntimeShader? = null
    private var lightHalftoneShader: RuntimeShader? = null
    private var obsidianShader: RuntimeShader? = null
    private var darkHalftoneShader: RuntimeShader? = null
    private var waveCurtainShader: RuntimeShader? = null

    fun getGradientMap(isHalftone: Boolean): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return if (isHalftone) {
            lightHalftoneShader ?: runCatching { RuntimeShader(WATERFALL_COVER_LIGHT_HALFTONE_AGSL) }
                .getOrNull()?.also { lightHalftoneShader = it }
        } else {
            gradientMapShader ?: runCatching { RuntimeShader(WATERFALL_COVER_GRADIENT_MAP_AGSL) }
                .getOrNull()?.also { gradientMapShader = it }
        }
    }

    fun getObsidian(isHalftone: Boolean): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return if (isHalftone) {
            darkHalftoneShader ?: runCatching { RuntimeShader(WATERFALL_COVER_DARK_HALFTONE_SKYLIGHT_AGSL) }
                .getOrNull()?.also { darkHalftoneShader = it }
        } else {
            obsidianShader ?: runCatching { RuntimeShader(WATERFALL_COVER_OBSIDIAN_SKYLIGHT_AGSL) }
                .getOrNull()?.also { obsidianShader = it }
        }
    }

    fun getWaveCurtain(): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return waveCurtainShader ?: runCatching { RuntimeShader(WATERFALL_WAVE_VITRO_GLASS_AGSL) }
            .getOrNull()?.also { waveCurtainShader = it }
    }

    fun prewarmForStyle(isLight: Boolean, filterMode: LightWaterfallFilter) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if ("robolectric".equals(Build.FINGERPRINT, ignoreCase = true)) return
        getWaveCurtain()
        if (isLight) {
            if (filterMode == LightWaterfallFilter.halftone) {
                getGradientMap(isHalftone = true)
            } else if (filterMode == LightWaterfallFilter.duotone || filterMode == LightWaterfallFilter.tritone) {
                getGradientMap(isHalftone = false)
            }
        } else {
            if (filterMode == LightWaterfallFilter.halftone) {
                getObsidian(isHalftone = true)
            } else if (filterMode == LightWaterfallFilter.obsidianSkylight) {
                getObsidian(isHalftone = false)
            }
        }
    }
}

private class WaveCurtainAgslDrawCache {
    var lastLayerW: Int = -1
    var lastLayerH: Int = -1
    var lastBackdropTopY: Float = Float.NaN
    var lastBlurInvSx: Float = Float.NaN
    var lastBlurInvSy: Float = Float.NaN
    var lastBlurBakeVersion: Long = -1L
    var lastCanvasBgArgb: Int = 0
    var cachedEffect: RenderEffect? = null
    var uW: Float = Float.NaN
    var uH: Float = Float.NaN
    var uScroll: Float = Float.NaN
    var uTime: Float = Float.NaN
    var uBaseCrestY: Float = Float.NaN
    var uArchLift: Float = Float.NaN
    var uDriftAmp: Float = Float.NaN
    var uMinY: Float = Float.NaN
    var uMaxY: Float = Float.NaN
    var uMeltStartY: Float = Float.NaN
    var uFloorEndY: Float = Float.NaN
    var uDensity: Float = Float.NaN
    var uBevel: Float = Float.NaN
    var uDepth: Float = Float.NaN
    var uSat: Float = Float.NaN
    var uBright: Float = Float.NaN
    var uDark: Float = Float.NaN
    var uDim: Float = Float.NaN
    var uHi: Float = Float.NaN
    var uLx: Float = Float.NaN
    var uLy: Float = Float.NaN
    var uTintArgb: Int = 0
    var uBridgeArgb: Int = 0
    var uWarmArgb: Int = 0
    var uFloorArgb: Int = 0
    var uUseAurora: Float = Float.NaN

    fun reset() {
        lastLayerW = -1
        lastLayerH = -1
        lastBackdropTopY = Float.NaN
        lastBlurInvSx = Float.NaN
        lastBlurInvSy = Float.NaN
        lastBlurBakeVersion = -1L
        cachedEffect = null
    }
}

@Composable
fun rememberWaterfallCoverBackdropHostState(
    flowActiveState: State<Boolean>? = null,
): WaterfallCoverBackdropHostState {
    val srcLayer = rememberGraphicsLayer()
    val blurPassLayer = rememberGraphicsLayer()
    val bakedBlurLayer = rememberGraphicsLayer()
    val flowSecondsState = rememberAmbientFlowSeconds(
        isActiveState = flowActiveState,
        minFrameIntervalNanos = 27_000_000L,
        ignoreShared = true,
    )
    val state = remember(srcLayer, blurPassLayer, bakedBlurLayer, flowSecondsState, flowActiveState) {
        WaterfallCoverBackdropHostState(
            srcLayer = srcLayer,
            blurPassLayer = blurPassLayer,
            bakedBlurLayer = bakedBlurLayer,
            flowSecondsState = flowSecondsState,
            flowActiveState = flowActiveState,
        )
    }
    DisposableEffect(state) {
        onDispose { state.releaseOffscreen() }
    }
    return state
}

/**
 * Computes waterfall-parity C2 quintic dissolve color stops (with Light Mode OKLAB perceptual
 * lightness compensation) used for API < 33 fallback and regression tests.
 */
internal fun buildWaterfallCoverDissolveStops(
    wash: LightColorWashPalette,
    canvasBg: Color,
    isLight: Boolean,
    filterMode: LightWaterfallFilter,
    dissolveStartFraction: Float = 0.42f,
    dissolveEndFraction: Float = 0.94f,
): Array<Pair<Float, Color>> {
    val yStart = dissolveStartFraction.coerceIn(0.28f, 0.75f)
    val yEnd = dissolveEndFraction.coerceIn(yStart + 0.12f, 0.98f)
    val topVeilAlpha = if (isLight) {
        0f
    } else {
        when (filterMode) {
            LightWaterfallFilter.cinema -> 0.28f
            LightWaterfallFilter.tinted,
            LightWaterfallFilter.split,
            -> 0.18f
            else -> 0f
        }
    }
    val bridge = when {
        isLight && !filterMode.usesLightColorWashStage -> canvasBg
        !isLight && (filterMode == LightWaterfallFilter.obsidianSkylight || filterMode == LightWaterfallFilter.halftone) ->
            lerpColor(canvasBg, wash.dissolveBridge, 0.55f)
        else -> wash.dissolveBridge
    }

    val steps = 16
    val stops = ArrayList<Pair<Float, Color>>(steps + 5)
    if (topVeilAlpha > 0.001f) {
        stops.add(0.00f to canvasBg.copy(alpha = topVeilAlpha))
        stops.add(0.11f to canvasBg.copy(alpha = topVeilAlpha * 0.42f))
        stops.add(0.24f to Color.Transparent)
    } else {
        stops.add(0.00f to Color.Transparent)
    }

    val bgSrgb = 0.62
    val lBg = bgSrgb.pow(2.2 / 3.0)
    for (i in 0..steps) {
        val t = i.toFloat() / steps.toFloat()
        val y = yStart + (yEnd - yStart) * t
        val u = t.toDouble().pow(1.16).toFloat()
        val quintic = u * u * u * (10f + u * (-15f + 6f * u))
        val alpha = if (isLight) {
            val lTarget = lBg + (1.0 - lBg) * quintic.toDouble()
            val cOut = lTarget.pow(3.0 / 2.2).toFloat()
            ((cOut - bgSrgb.toFloat()) / (1f - bgSrgb.toFloat())).coerceIn(0f, 1f)
        } else {
            quintic.coerceIn(0f, 1f)
        }
        val floorMix = ((t - if (isLight) 0.35f else 0.24f) / 0.56f).coerceIn(0f, 1f)
        val smoothFloorMix = floorMix * floorMix * (3f - 2f * floorMix)
        val mistColor = lerpColor(bridge, canvasBg, smoothFloorMix)
        stops.add(y to mistColor.copy(alpha = alpha))
    }
    stops.add(1.00f to canvasBg)
    return stops.toTypedArray()
}

/**
 * Eager Frame-0 off-thread GPU pre-bake triggered immediately on card tap (BEFORE Detail's Frame-0
 * composition/layout completes). Computes the bit-exact resting (`tSec = 0`) [DetailWaterfallBackdropKey]
 * matching [WaterfallFixedCoverBackdrop] so brand-new cold books hit GPU-resident `srcBitmap` &
 * `blurredBitmap` right on Draw Frame 1 (eliminating 3–5 frames of live RenderEffects on main RenderThread).
 */
fun prewarmDetailWaterfallBackdrop(
    coverBitmap: Bitmap?,
    widthPx: Int,
    heightPx: Int,
    waveAnchorPx: Float,
    density: Float,
    seedColor: Color,
    canvasBg: Color,
    isLight: Boolean,
    filterMode: LightWaterfallFilter,
    glassBlurLevel: Float,
    waveLayerHeightPx: Int = 0,
    meltStartYPx: Float = Float.NaN,
    floorEndYPx: Float = Float.NaN,
    glassDistortionLevel: Float = 0.5f,
    transitionStyle: LightWaterfallTransitionStyle? = null,
) {
    if (!HardwareBitmapGpuBaker.isSupportedDevice()) return
    val safeBmp = coverBitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 } ?: return
    if (widthPx <= 2 || heightPx <= 2 || density <= 0f) return
    val w = widthPx.toFloat()
    val h = heightPx.toFloat()
    val bmpW = safeBmp.width.toFloat().coerceAtLeast(1f)
    val bmpH = safeBmp.height.toFloat().coerceAtLeast(1f)
    val fitScale = maxOf(w / bmpW, h / bmpH)
    val dstW = ceil(bmpW * fitScale).toInt().coerceAtLeast(1)
    val dstH = ceil(bmpH * fitScale).toInt().coerceAtLeast(1)
    val overflowX = (dstW - w).coerceAtLeast(0f)
    val overflowY = (dstH - h).coerceAtLeast(0f)
    val dstX = -(overflowX * 0.5f).roundToInt()
    val baseTopY = minOf(overflowY * 0.34f, 22f * density)
    val maxPanY = minOf(baseTopY, overflowY - baseTopY, 9f * density).coerceAtLeast(0f)
    val panPadPx = floor(maxPanY).toInt().coerceAtLeast(0)
    val bakedDstY = -(baseTopY - panPadPx).coerceAtLeast(0f).roundToInt()
    val anchorPx = waveAnchorPx.coerceIn(1f, h)
    val upscaleRatio = w / bmpW
    val lowResT = ((upscaleRatio - 2.2f) / 1.8f).coerceIn(0f, 1f)
    val lowResFactor = lowResT * lowResT * (3f - 2f * lowResT)
    val lowResKey = (lowResFactor * 100f).roundToInt()
    val densityKey = (density * 100f).roundToInt()
    val curAnchorInt = anchorPx.roundToInt().coerceAtLeast(1)
    val curSeed = seedColor.toArgb()
    val curFloorArgb = canvasBg.toArgb()
    val gpuKey = DetailWaterfallBackdropKey(
        bmpIdentity = System.identityHashCode(safeBmp),
        width = widthPx,
        height = heightPx,
        panPadPx = panPadPx,
        filterOrd = filterMode.ordinal,
        seedArgb = curSeed,
        floorArgb = curFloorArgb,
        isLight = isLight,
        lowResKey = lowResKey,
        densityKey = densityKey,
        anchorPx = curAnchorInt,
    )
    if (DetailWaterfallGpuBakeCache.peekBackdrop(gpuKey) != null) return
    val useAgslGradientMap = isLight && (
        filterMode == LightWaterfallFilter.duotone ||
            filterMode == LightWaterfallFilter.tritone ||
            filterMode == LightWaterfallFilter.halftone
        )
    val useAgslObsidianSkylight = !isLight && (
        filterMode == LightWaterfallFilter.obsidianSkylight ||
            filterMode == LightWaterfallFilter.halftone
        )
    val rawAndroidColorFilter = if (!useAgslGradientMap && !useAgslObsidianSkylight) {
        AmbientWaterfallRenderer.resolveWaterfallColorFilter(seedColor, filterMode, isLight)
    } else {
        null
    }
    val topVeilAlpha = if (isLight) {
        0f
    } else {
        when (filterMode) {
            LightWaterfallFilter.cinema -> 0.24f
            LightWaterfallFilter.tinted,
            LightWaterfallFilter.split,
            -> 0.14f
            else -> 0f
        }
    }
    val clampedBlurLevel = glassBlurLevel.coerceIn(0f, 1f)
    val blurDp = if (clampedBlurLevel <= 0.001f) 0f else (2.4f + clampedBlurLevel * 4.4f)
    val blurPx = blurDp * density
    val blurPxInt = blurPx.roundToInt()
    val resolvedWaveParams = if (waveLayerHeightPx > 2 && transitionStyle != null) {
        computeDetailWaveCurtainShaderParams(
            w = w,
            h = waveLayerHeightPx.toFloat(),
            density = density,
            anchorPxRaw = anchorPx,
            meltStartYPxRaw = meltStartYPx.takeIf { it.isFinite() && it > 0f },
            floorEndYPxRaw = floorEndYPx.takeIf { it.isFinite() && it > 0f },
            seedColor = seedColor,
            canvasBg = canvasBg,
            isLight = isLight,
            blurLevelRaw = clampedBlurLevel,
            distortionLevelRaw = glassDistortionLevel,
            transitionStyle = transitionStyle,
            lightAngleDegrees = io.github.itshedimisawi.vitro.Glass.Regular.lightAngle,
        )
    } else {
        null
    }
    val backdropReq = DetailWaterfallBackdropBakeRequest(
        key = gpuKey,
        coverBitmap = safeBmp,
        dstX = dstX,
        dstY = bakedDstY,
        dstW = dstW,
        dstH = dstH,
        filterMode = filterMode,
        seedColor = seedColor,
        canvasBg = canvasBg,
        useAgslGradientMap = useAgslGradientMap,
        useAgslObsidianSkylight = useAgslObsidianSkylight,
        androidColorFilter = rawAndroidColorFilter,
        topVeilAlpha = topVeilAlpha,
        lowResFactor = lowResFactor,
        density = density,
        blurPx = blurPx,
        blurPxInt = blurPxInt,
        waveParams = resolvedWaveParams,
    )
    DetailWaterfallGpuBakeCache.requestBackdropBake(
        req = backdropReq,
        onReadyOnMain = {},
    )
}

/**
 * Pinned non-scrolling 0-blur colored-pencil / obsidian-skylight portrait layer (`z = 0` behind
 * the Detail `LazyColumn`):
 * - Draws the full-width cover (`scale = 1.0x`, 0% horizontal crop) with calm idle vertical-only
 *   breathing pan (`±9.dp`, strictly clamped inside `[0, overflowY]`, 0px top/bottom slit) that
 *   freezes cleanly in place whenever the user scrolls up.
 * - Bakes both the sharp styled `srcLayer` and the edge-clamped hardware-blurred `bakedBlurLayer`
 *   (0 black edge bleed, 0 per-frame re-blur during scroll!) for [WaterfallWaveLiquidGlassCurtain].
 */
@Composable
fun WaterfallFixedCoverBackdrop(
    hostState: WaterfallCoverBackdropHostState,
    coverBitmap: Bitmap?,
    seedColor: Color,
    canvasBg: Color,
    isLight: Boolean,
    filterMode: LightWaterfallFilter,
    waveAnchorY: Dp,
    backdropAlphaProvider: () -> Float = { 1f },
    waveLayerHeightDp: Dp = Dp.Unspecified,
    meltStartY: Dp = Dp.Unspecified,
    floorEndY: Dp = Dp.Unspecified,
    modifier: Modifier = Modifier,
) {
    val safeBmp = coverBitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
    val readingStyle = LocalReadingStyle.current
    val glassBlurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
    val supportsAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isRobolectric
    val useAgslGradientMap = supportsAgsl && isLight && (
        filterMode == LightWaterfallFilter.duotone ||
            filterMode == LightWaterfallFilter.tritone ||
            filterMode == LightWaterfallFilter.halftone
        )
    val useAgslObsidianSkylight = supportsAgsl && !isLight && (
        filterMode == LightWaterfallFilter.obsidianSkylight ||
            filterMode == LightWaterfallFilter.halftone
        )

    val wash = remember(seedColor, isLight) {
        computeWaterfallColorWashPalette(seedColor, isLight)
    }
    val gradientEffectCache = remember { DetailWaterfallGradientMapEffectCache() }
    val obsidianEffectCache = remember { DetailWaterfallObsidianEffectCache() }

    val rawAndroidColorFilter = remember(seedColor, filterMode, isLight, useAgslGradientMap, useAgslObsidianSkylight) {
        if (!useAgslGradientMap && !useAgslObsidianSkylight) {
            AmbientWaterfallRenderer.resolveWaterfallColorFilter(seedColor, filterMode, isLight)
        } else {
            null
        }
    }
    val composeColorFilter = remember(rawAndroidColorFilter) {
        rawAndroidColorFilter?.asComposeColorFilter()
    }

    val topBreathingVeilAlpha = remember(isLight, filterMode) {
        if (isLight) {
            0f
        } else {
            when (filterMode) {
                LightWaterfallFilter.cinema -> 0.24f
                LightWaterfallFilter.tinted,
                LightWaterfallFilter.split,
                -> 0.14f
                else -> 0f
            }
        }
    }
    val topBreathingVeilBrush = remember(canvasBg, topBreathingVeilAlpha) {
        if (topBreathingVeilAlpha > 0.001f) {
            Brush.verticalGradient(
                0.00f to canvasBg.copy(alpha = topBreathingVeilAlpha),
                0.14f to canvasBg.copy(alpha = topBreathingVeilAlpha * 0.40f),
                0.30f to Color.Transparent,
            )
        } else {
            null
        }
    }

    val imageBmp = remember(safeBmp) { safeBmp?.asImageBitmap() }
    val bmpIdentity = remember(safeBmp) { if (safeBmp == null) 0 else System.identityHashCode(safeBmp) }
    val promoteDensity = androidx.compose.ui.platform.LocalDensity.current
    val promoteLayoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current

    // Strictly idle-only HardwareBitmap promotion for Detail's 540x732 blurred wave source:
    // severs Android 16 HWUI's per-frame BlurEffect cascade during Detail Scroll, Idle, Close,
    // and warm Re-open (cached in DetailWaterfallGpuBakeCache) with 0 flight readbacks!
    androidx.compose.runtime.LaunchedEffect(
        hostState,
        hostState.blurBakePromoteTick.intValue,
        hostState.isFlowActiveNow,
        promoteDensity,
        promoteLayoutDirection,
    ) {
        if (isRobolectric ||
            !hostState.hasValidBake ||
            !hostState.isFlowActiveNow ||
            hostState.bakedBlurHardwarePromoted ||
            hostState.bakedBlurLayer.renderEffect == null
        ) {
            return@LaunchedEffect
        }
        val expectedKey = hostState.bakedBackdropKey ?: return@LaunchedEffect
        val expectedBlurPxInt = hostState.bakedBlurPxInt
        val expectedVer = hostState.blurBakeVersion
        val dsSize = hostState.bakedBlurLayer.size
        if (dsSize.width <= 1 || dsSize.height <= 1) return@LaunchedEffect
        kotlinx.coroutines.delay(80L)
        fun stillIdleForWaveBlurPromote(): Boolean =
            hostState.hasValidBake &&
                hostState.isFlowActiveNow &&
                !hostState.bakedBlurHardwarePromoted &&
                hostState.bakedBackdropKey == expectedKey &&
                hostState.bakedBlurPxInt == expectedBlurPxInt &&
                hostState.blurBakeVersion == expectedVer &&
                hostState.bakedBlurLayer.size == dsSize
        if (!com.squartor.reader.AppInteractionQuietGate.awaitQuietWhile(
                stillValid = ::stillIdleForWaveBlurPromote,
            )
        ) {
            return@LaunchedEffect
        }
        val captured = IdleGpuPromoteGate.withLockYieldingFrame(
            stillIdle = ::stillIdleForWaveBlurPromote,
        ) {
            runCatching { hostState.bakedBlurLayer.toImageBitmap() }.getOrNull()
        } ?: return@LaunchedEffect
        val hwBmp = captured.toPreUploadedHardwareOrSelf()
        if (!stillIdleForWaveBlurPromote()) return@LaunchedEffect
        DetailWaterfallGpuBakeCache.putBlurredBitmap(expectedKey, expectedBlurPxInt, hwBmp)
        hostState.bakedBlurLayer.compositingStrategy = LayerCompositingStrategy.Auto
        hostState.bakedBlurLayer.clip = true
        hostState.bakedBlurLayer.renderEffect = null
        hostState.bakedBlurLayer.record(
            density = promoteDensity,
            layoutDirection = promoteLayoutDirection,
            size = dsSize,
        ) {
            drawImage(
                image = hwBmp,
                dstSize = dsSize,
                filterQuality = FilterQuality.Low,
            )
        }
        hostState.bakedBlurHardwarePromoted = true
        hostState.blurBakeVersion++
    }

    Canvas(modifier = modifier.background(canvasBg)) {
        @Suppress("UNUSED_EXPRESSION")
        hostState.gpuBakeReadyTick.intValue
        val w = size.width
        val h = size.height
        val curW = w.roundToInt().coerceAtLeast(1)
        val curH = h.roundToInt().coerceAtLeast(1)
        if (imageBmp == null || safeBmp == null || safeBmp.isRecycled || w <= 1f || h <= 1f) {
            hostState.hasValidBake = false
            hostState.liveLayersValid = false
            hostState.bakedSrcBitmap = null
            hostState.bakedBlurSourceBitmap = null
            hostState.bakedWaveBitmap = null
            hostState.bakedWaveKey = null
            hostState.bakedBackdropKey = null
            hostState.usingLiveBackdropRenderEffect = false
            hostState.backdropDrawnOnce = true
            return@Canvas
        }
        val visAlpha = backdropAlphaProvider().coerceIn(0f, 1f)
        if (visAlpha <= 0.002f && hostState.hasValidBake &&
            hostState.bakedWidth == curW &&
            hostState.bakedHeight == curH + hostState.bakedPanPadPx * 2 &&
            hostState.bakedBmpId == bmpIdentity &&
            hostState.bakedIsLight == isLight &&
            hostState.bakedFilterOrd == filterMode.ordinal &&
            hostState.bakedSeedArgb == seedColor.toArgb()
        ) {
            // Completely covered by scrolled opaque chapter list — skip all GPU work!
            return@Canvas
        }

        val bmpW = imageBmp.width.toFloat().coerceAtLeast(1f)
        val bmpH = imageBmp.height.toFloat().coerceAtLeast(1f)
        val fitScale = maxOf(w / bmpW, h / bmpH)
        val dstW = ceil(bmpW * fitScale).toInt().coerceAtLeast(1)
        val dstH = ceil(bmpH * fitScale).toInt().coerceAtLeast(1)
        val overflowX = (dstW - w).coerceAtLeast(0f)
        val overflowY = (dstH - h).coerceAtLeast(0f)
        val dstX = -(overflowX * 0.5f).roundToInt()
        val baseTopY = minOf(overflowY * 0.34f, 22.dp.toPx())
        val maxPanY = minOf(baseTopY, overflowY - baseTopY, 9.dp.toPx()).coerceAtLeast(0f)
        val panPadPx = floor(maxPanY).toInt().coerceAtLeast(0)
        val clampedMaxPanY = panPadPx.toFloat()
        val tSec = hostState.flowSecondsState.floatValue
        val currentPanOffsetPx = (sin((tSec * 0.24f).toDouble()).toFloat() * clampedMaxPanY)
            .coerceIn(-clampedMaxPanY, clampedMaxPanY)
        val currentTopY = (baseTopY + currentPanOffsetPx).coerceIn(0f, overflowY)
        val dstY = -currentTopY.roundToInt()

        val anchorPx = waveAnchorY.toPx().coerceIn(1f, h)
        val curSeed = seedColor.toArgb()
        val curFilterOrd = filterMode.ordinal
        val blurDp = if (glassBlurLevel <= 0.001f) 0f else (2.4f + glassBlurLevel * 4.4f)
        val blurPx = blurDp.dp.toPx()
        val blurPxInt = blurPx.roundToInt()

        // Pan-padded zero-copy GPU HardwareBitmap fast path: bakes ONCE at height
        // `curH + 2 * panPadPx` so Hero open, settled 37Hz idle breathing, scroll, and close ALL
        // stay on the GPU-baked `HardwareBitmap` with 0 cache misses, 0 live BlurEffect-over-AGSL
        // bugs, and sub-pixel smooth breathing translation.
        if (supportsAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val upscaleRatio = w / bmpW
            val lowResT = ((upscaleRatio - 2.2f) / 1.8f).coerceIn(0f, 1f)
            val lowResFactor = lowResT * lowResT * (3f - 2f * lowResT)
            val lowResKey = (lowResFactor * 100f).roundToInt()
            val densityKey = (density * 100f).roundToInt()
            val curAnchorInt = anchorPx.roundToInt().coerceAtLeast(1)
            val curFloorArgb = canvasBg.toArgb()
            val gpuKey = DetailWaterfallBackdropKey(
                bmpIdentity = bmpIdentity,
                width = curW,
                height = curH,
                panPadPx = panPadPx,
                filterOrd = curFilterOrd,
                seedArgb = curSeed,
                floorArgb = curFloorArgb,
                isLight = isLight,
                lowResKey = lowResKey,
                densityKey = densityKey,
                anchorPx = curAnchorInt,
            )
            val gpuHit = DetailWaterfallGpuBakeCache.peekBackdrop(gpuKey)
            if (gpuHit != null) {
                val bakedH = gpuKey.bakedHeight
                val drawTopY = -(panPadPx.toFloat() + currentPanOffsetPx)
                val needGpuBlurBake = !hostState.hasValidBake ||
                    hostState.bakedBackdropKey != gpuKey ||
                    hostState.bakedBlurSourceBitmap !== gpuHit.srcBitmap ||
                    hostState.bakedWidth != curW ||
                    hostState.bakedHeight != bakedH ||
                    hostState.bakedBlurPxInt != blurPxInt
                if (needGpuBlurBake) {
                    // Single-layer 0.5x blur directly on `bakedBlurLayer` (eliminates redundant
                    // `blurPassLayer` + `bakedBlurLayer` 2x 540x732 FBO ping-pong on Cold Frame 0),
                    // and hits cached zero-RenderEffect `HardwareBitmap` on warm re-opens & post-idle!
                    val dsW = (curW * 0.5f).roundToInt().coerceAtLeast(1)
                    val dsH = (bakedH * 0.5f).roundToInt().coerceAtLeast(1)
                    val dsBlurPx = blurPx * 0.5f
                    val dsBlurKey = (dsBlurPx * 10f).roundToInt()
                    hostState.blurPassLayer.renderEffect = null
                    hostState.blurPassLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    if (dsBlurPx > 0.35f) {
                        val cachedBlurred = gpuHit.blurredBitmap?.takeIf { gpuHit.blurredBlurPxInt == blurPxInt }
                            ?: DetailWaterfallGpuBakeCache.peekBlurredBitmap(gpuKey, blurPxInt)
                        if (cachedBlurred != null) {
                            hostState.bakedBlurLayer.compositingStrategy = LayerCompositingStrategy.Auto
                            hostState.bakedBlurLayer.clip = true
                            hostState.bakedBlurLayer.renderEffect = null
                            hostState.bakedBlurLayer.record(size = IntSize(dsW, dsH)) {
                                drawImage(
                                    image = cachedBlurred,
                                    dstSize = IntSize(dsW, dsH),
                                    filterQuality = FilterQuality.Low,
                                )
                            }
                            hostState.bakedBlurHardwarePromoted = true
                        } else {
                            val blurEff = if (hostState.cachedBlurEffect != null && hostState.cachedBlurEffectPxInt == dsBlurKey) {
                                hostState.cachedBlurEffect
                            } else {
                                AndroidRenderEffect.createBlurEffect(
                                    dsBlurPx,
                                    dsBlurPx,
                                    Shader.TileMode.CLAMP,
                                ).asComposeRenderEffect().also {
                                    hostState.cachedBlurEffect = it
                                    hostState.cachedBlurEffectPxInt = dsBlurKey
                                }
                            }
                            hostState.bakedBlurLayer.compositingStrategy = LayerCompositingStrategy.Auto
                            hostState.bakedBlurLayer.clip = true
                            hostState.bakedBlurLayer.renderEffect = blurEff
                            hostState.bakedBlurLayer.record(size = IntSize(dsW, dsH)) {
                                drawImage(
                                    image = gpuHit.srcBitmap,
                                    dstSize = IntSize(dsW, dsH),
                                    filterQuality = FilterQuality.Low,
                                )
                            }
                            hostState.bakedBlurHardwarePromoted = false
                            hostState.blurBakePromoteTick.intValue++
                        }
                        hostState.bakedBlurInvSx = curW.toFloat() / dsW.toFloat()
                        hostState.bakedBlurInvSy = bakedH.toFloat() / dsH.toFloat()
                    } else {
                        hostState.bakedBlurLayer.compositingStrategy = LayerCompositingStrategy.Auto
                        hostState.bakedBlurLayer.clip = true
                        hostState.bakedBlurLayer.renderEffect = null
                        hostState.bakedBlurLayer.record(size = IntSize(curW, bakedH)) {
                            drawImage(
                                image = gpuHit.srcBitmap,
                                dstSize = IntSize(curW, bakedH),
                                filterQuality = FilterQuality.Low,
                            )
                        }
                        hostState.bakedBlurHardwarePromoted = true
                        hostState.bakedBlurInvSx = 1f
                        hostState.bakedBlurInvSy = 1f
                    }
                    hostState.bakedSrcBitmap = gpuHit.srcBitmap
                    hostState.bakedBlurSourceBitmap = gpuHit.srcBitmap
                    hostState.bakedWaveBitmap = gpuHit.waveBitmap
                    hostState.bakedWaveKey = gpuHit.waveKey
                    hostState.bakedBackdropKey = gpuKey
                    hostState.hasValidBake = true
                    hostState.liveLayersValid = false
                    hostState.bakedWidth = curW
                    hostState.bakedHeight = bakedH
                    hostState.bakedPanPadPx = panPadPx
                    hostState.bakedMaxPanY = clampedMaxPanY
                    hostState.bakedDstY = dstY
                    hostState.bakedBmpId = bmpIdentity
                    hostState.bakedSeedArgb = curSeed
                    hostState.bakedFilterOrd = curFilterOrd
                    hostState.bakedIsLight = isLight
                    hostState.bakedBlurPxInt = blurPxInt
                    hostState.blurBakeVersion++
                }
                if (visAlpha > 0.002f) {
                    translate(left = 0f, top = drawTopY) {
                        drawImage(
                            image = gpuHit.srcBitmap,
                            dstSize = IntSize(curW, bakedH),
                            alpha = visAlpha,
                            filterQuality = FilterQuality.Low,
                        )
                    }
                }
                hostState.usingLiveBackdropRenderEffect = false
                hostState.backdropDrawnOnce = true
                return@Canvas
            }
            if (hostState.bakedBackdropKey != null && hostState.bakedBackdropKey != gpuKey) {
                hostState.bakedSrcBitmap = null
                hostState.bakedBlurSourceBitmap = null
                hostState.bakedWaveBitmap = null
                hostState.bakedWaveKey = null
                hostState.bakedBackdropKey = null
            }
            val bakedDstY = -(baseTopY - panPadPx).coerceAtLeast(0f).roundToInt()
            val coldWaveParams = if (waveLayerHeightDp != Dp.Unspecified) {
                val waveH = waveLayerHeightDp.toPx()
                if (waveH > 2f) {
                    computeDetailWaveCurtainShaderParams(
                        w = w,
                        h = waveH,
                        density = density,
                        anchorPxRaw = anchorPx,
                        meltStartYPxRaw = if (meltStartY != Dp.Unspecified) meltStartY.toPx() else null,
                        floorEndYPxRaw = if (floorEndY != Dp.Unspecified) floorEndY.toPx() else null,
                        seedColor = seedColor,
                        canvasBg = canvasBg,
                        isLight = isLight,
                        blurLevelRaw = glassBlurLevel,
                        distortionLevelRaw = readingStyle.glassDistortionLevel,
                        transitionStyle = readingStyle.activeWaterfallTransitionStyle(isLight),
                        lightAngleDegrees = io.github.itshedimisawi.vitro.Glass.Regular.lightAngle,
                    )
                } else {
                    null
                }
            } else {
                null
            }
            val bakeReq = DetailWaterfallBackdropBakeRequest(
                key = gpuKey,
                coverBitmap = safeBmp,
                dstX = dstX,
                dstY = bakedDstY,
                dstW = dstW,
                dstH = dstH,
                filterMode = filterMode,
                seedColor = seedColor,
                canvasBg = canvasBg,
                useAgslGradientMap = useAgslGradientMap,
                useAgslObsidianSkylight = useAgslObsidianSkylight,
                androidColorFilter = rawAndroidColorFilter,
                topVeilAlpha = topBreathingVeilAlpha,
                lowResFactor = lowResFactor,
                density = density,
                blurPx = blurPx,
                blurPxInt = blurPxInt,
                waveParams = coldWaveParams,
            )
            DetailWaterfallGpuBakeCache.requestBackdropBake(
                req = bakeReq,
                onReadyOnMain = { hostState.gpuBakeReadyTick.intValue++ },
            )
        }

        hostState.usingLiveBackdropRenderEffect = true
        hostState.backdropDrawnOnce = true
        val srcChanged = !hostState.hasValidBake ||
            !hostState.liveLayersValid ||
            hostState.bakedWidth != curW ||
            hostState.bakedHeight != curH ||
            hostState.bakedDstY != dstY ||
            hostState.bakedBmpId != bmpIdentity ||
            hostState.bakedSeedArgb != curSeed ||
            hostState.bakedFilterOrd != curFilterOrd ||
            hostState.bakedIsLight != isLight

        val blurChanged = srcChanged || hostState.bakedBlurPxInt != blurPxInt
        if (srcChanged) {
            // Adaptive low-res Japanese 45-degree manga halftone factor: 0.0 on crisp HD covers
            // (`<= 2.2x` upscale), smoothly ramping to 1.0 on blurry thumbnails (`>= 4.0x` upscale,
            // e.g. ~180x250 light-novel covers on 1080p screens).
            val upscaleRatio = w / bmpW
            val lowResT = ((upscaleRatio - 2.2f) / 1.8f).coerceIn(0f, 1f)
            val lowResFactor = lowResT * lowResT * (3f - 2f * lowResT)
            val lowResKey = (lowResFactor * 100f).roundToInt()
            val densityKey = (density * 100f).roundToInt()

            val styleComposeEffect: RenderEffect? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                when {
                    useAgslGradientMap -> {
                        val isHalftone = filterMode == LightWaterfallFilter.halftone
                        val wasHalftone = gradientEffectCache.filterOrd == LightWaterfallFilter.halftone.ordinal
                        val hit = gradientEffectCache.composeEffect != null &&
                            isHalftone == wasHalftone &&
                            gradientEffectCache.w == curW &&
                            gradientEffectCache.h == curH &&
                            gradientEffectCache.seedArgb == curSeed &&
                            gradientEffectCache.filterOrd == curFilterOrd &&
                            gradientEffectCache.lowResKey == lowResKey &&
                            gradientEffectCache.densityKey == densityKey
                        if (!hit) {
                            val rt = if (gradientEffectCache.shader != null && isHalftone == wasHalftone) {
                                gradientEffectCache.shader!!
                            } else {
                                WaterfallCoverAgslShaderPool.getGradientMap(isHalftone)?.also {
                                    gradientEffectCache.shader = it
                                } ?: return@Canvas
                            }
                            if (isHalftone) {
                                rt.setFloatUniform("iRes", curW.toFloat(), curH.toFloat())
                                rt.setFloatUniform("uDensity", density)
                                rt.setFloatUniform("cShadow", wash.tritoneShadow.red, wash.tritoneShadow.green, wash.tritoneShadow.blue)
                                rt.setFloatUniform("cMid", wash.duotoneMid.red, wash.duotoneMid.green, wash.duotoneMid.blue)
                                rt.setFloatUniform("cHigh", wash.duotoneHighlight.red, wash.duotoneHighlight.green, wash.duotoneHighlight.blue)
                            } else {
                                val isDuo = filterMode == LightWaterfallFilter.duotone
                                val cS = if (isDuo) wash.duotoneShadow else wash.tritoneShadow
                                val cM = if (isDuo) wash.duotoneMid else wash.tritoneMid
                                val cH = if (isDuo) wash.duotoneHighlight else wash.tritoneHighlight
                                val midPos = if (isDuo) 0.54f else 0.46f
                                rt.setFloatUniform("iRes", curW.toFloat(), curH.toFloat())
                                rt.setFloatUniform("uDensity", density)
                                rt.setFloatUniform("uLowResFactor", lowResFactor)
                                rt.setFloatUniform("cShadow", cS.red, cS.green, cS.blue)
                                rt.setFloatUniform("cMid", cM.red, cM.green, cM.blue)
                                rt.setFloatUniform("cHigh", cH.red, cH.green, cH.blue)
                                rt.setFloatUniform("uMidPos", midPos)
                            }
                            gradientEffectCache.composeEffect = AndroidRenderEffect
                                .createRuntimeShaderEffect(rt, "img")
                                .asComposeRenderEffect()
                            gradientEffectCache.w = curW
                            gradientEffectCache.h = curH
                            gradientEffectCache.seedArgb = curSeed
                            gradientEffectCache.filterOrd = curFilterOrd
                            gradientEffectCache.lowResKey = lowResKey
                            gradientEffectCache.densityKey = densityKey
                        }
                        gradientEffectCache.composeEffect
                    }

                    useAgslObsidianSkylight -> {
                        val curAnchor = anchorPx.roundToInt().coerceAtLeast(1)
                        val curFloor = canvasBg.toArgb()
                        val isHalftone = filterMode == LightWaterfallFilter.halftone
                        val wasHalftone = obsidianEffectCache.filterOrd == LightWaterfallFilter.halftone.ordinal
                        val hit = obsidianEffectCache.composeEffect != null &&
                            isHalftone == wasHalftone &&
                            obsidianEffectCache.filterOrd == curFilterOrd &&
                            obsidianEffectCache.w == curW &&
                            obsidianEffectCache.h == curH &&
                            obsidianEffectCache.anchorPx == curAnchor &&
                            obsidianEffectCache.seedArgb == curSeed &&
                            obsidianEffectCache.floorArgb == curFloor &&
                            obsidianEffectCache.lowResKey == lowResKey &&
                            obsidianEffectCache.densityKey == densityKey
                        if (!hit) {
                            val rt = if (obsidianEffectCache.shader != null && isHalftone == wasHalftone) {
                                obsidianEffectCache.shader!!
                            } else {
                                WaterfallCoverAgslShaderPool.getObsidian(isHalftone)?.also {
                                    obsidianEffectCache.shader = it
                                } ?: return@Canvas
                            }
                            val (l0, c0, h0) = OklabSpace.colorToOklch(seedColor)
                            val isAchromatic = c0 < 0.025
                            val refinedHue = when {
                                isAchromatic -> 250.0
                                h0 in 82.0..118.0 && l0 >= 0.70 -> 72.0
                                h0 in 118.0..132.0 && l0 >= 0.80 -> (h0 + 12.0).coerceAtLeast(134.0)
                                l0 >= 0.76 && h0 in 315.0..352.0 -> 352.0
                                else -> h0
                            }
                            val cScale = if (isAchromatic) 0.0 else 1.0
                            val cSkyLight = OklabSpace.oklchToColor(
                                0.80,
                                (c0 * 0.72).coerceIn(0.042, 0.098) * cScale,
                                refinedHue,
                            )
                            val cSkyVeil = OklabSpace.oklchToColor(
                                0.68,
                                (c0 * 0.66).coerceIn(0.036, 0.086) * cScale,
                                refinedHue,
                            )
                            rt.setFloatUniform("iRes", curW.toFloat(), curH.toFloat())
                            rt.setFloatUniform("uDensity", density)
                            if (!isHalftone) {
                                rt.setFloatUniform("uLowResFactor", lowResFactor)
                            }
                            rt.setFloatUniform("uWaveAnchorY", curAnchor.toFloat())
                            rt.setFloatUniform("uSkyLight", cSkyLight.red, cSkyLight.green, cSkyLight.blue)
                            rt.setFloatUniform("uSkyVeil", cSkyVeil.red, cSkyVeil.green, cSkyVeil.blue)
                            rt.setFloatUniform("uFloor", canvasBg.red, canvasBg.green, canvasBg.blue)
                            obsidianEffectCache.composeEffect = AndroidRenderEffect
                                .createRuntimeShaderEffect(rt, "img")
                                .asComposeRenderEffect()
                            obsidianEffectCache.filterOrd = curFilterOrd
                            obsidianEffectCache.w = curW
                            obsidianEffectCache.h = curH
                            obsidianEffectCache.anchorPx = curAnchor
                            obsidianEffectCache.seedArgb = curSeed
                            obsidianEffectCache.floorArgb = curFloor
                            obsidianEffectCache.lowResKey = lowResKey
                            obsidianEffectCache.densityKey = densityKey
                        }
                        obsidianEffectCache.composeEffect
                    }

                    else -> null
                }
            } else {
                null
            }

            hostState.srcLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
            hostState.srcLayer.clip = true
            hostState.srcLayer.renderEffect = styleComposeEffect
            hostState.srcLayer.record(size = IntSize(curW, curH)) {
                drawRect(canvasBg)
                drawImage(
                    image = imageBmp,
                    dstOffset = IntOffset(dstX, dstY),
                    dstSize = IntSize(dstW, dstH),
                    filterQuality = FilterQuality.High,
                    colorFilter = composeColorFilter,
                )
                topBreathingVeilBrush?.let { veil ->
                    drawRect(brush = veil, size = Size(size.width, anchorPx))
                }
            }
        }

        if (blurChanged && supportsAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Cold Frame 0..1 fallback before the single-pass GPU src bake lands (~4ms): NEVER nest
            // `BlurEffect` or `WATERFALL_WAVE_VITRO_GLASS_AGSL` over `srcLayer(RuntimeShaderEffect)` on
            // Android 16 HWUI (nested RuntimeShaderEffects drop/darken on Frame 0). Draw `imageBmp`
            // directly with a non-AGSL ColorFilter + 0.5x BlurEffect so Frame 0 matches the settled
            // GPU-baked blurred wave smoothly with 0 dark-flash and 0 sharp->blur snap!
            val dsW = (curW * 0.5f).roundToInt().coerceAtLeast(1)
            val dsH = (curH * 0.5f).roundToInt().coerceAtLeast(1)
            val dsBlurPx = blurPx * 0.5f
            val dsBlurKey = (dsBlurPx * 10f).roundToInt()
            val fallbackFilter = if (useAgslGradientMap || useAgslObsidianSkylight) {
                AmbientWaterfallRenderer.resolveWaterfallColorFilter(
                    seedColor = seedColor,
                    filterMode = if (isLight) LightWaterfallFilter.tinted else LightWaterfallFilter.cinema,
                    isLight = isLight,
                )?.asComposeColorFilter()
            } else {
                composeColorFilter
            }
            hostState.blurPassLayer.renderEffect = null
            hostState.blurPassLayer.compositingStrategy = LayerCompositingStrategy.Auto
            if (dsBlurPx > 0.35f) {
                val blurEff = if (hostState.cachedBlurEffect != null && hostState.cachedBlurEffectPxInt == dsBlurKey) {
                    hostState.cachedBlurEffect
                } else {
                    AndroidRenderEffect.createBlurEffect(
                        dsBlurPx,
                        dsBlurPx,
                        Shader.TileMode.CLAMP,
                    ).asComposeRenderEffect().also {
                        hostState.cachedBlurEffect = it
                        hostState.cachedBlurEffectPxInt = dsBlurKey
                    }
                }
                hostState.bakedBlurLayer.compositingStrategy = LayerCompositingStrategy.Auto
                hostState.bakedBlurLayer.clip = true
                hostState.bakedBlurLayer.renderEffect = blurEff
                hostState.bakedBlurLayer.record(size = IntSize(dsW, dsH)) {
                    drawRect(canvasBg)
                    withTransform({
                        scale(scaleX = dsW.toFloat() / curW.toFloat(), scaleY = dsH.toFloat() / curH.toFloat(), pivot = Offset.Zero)
                    }) {
                        drawImage(
                            image = imageBmp,
                            dstOffset = IntOffset(dstX, dstY),
                            dstSize = IntSize(dstW, dstH),
                            filterQuality = FilterQuality.Low,
                            colorFilter = fallbackFilter,
                        )
                    }
                }
                hostState.bakedBlurInvSx = curW.toFloat() / dsW.toFloat()
                hostState.bakedBlurInvSy = curH.toFloat() / dsH.toFloat()
            } else {
                hostState.bakedBlurLayer.compositingStrategy = LayerCompositingStrategy.Auto
                hostState.bakedBlurLayer.clip = true
                hostState.bakedBlurLayer.renderEffect = null
                hostState.bakedBlurLayer.record(size = IntSize(curW, curH)) {
                    drawRect(canvasBg)
                    drawImage(
                        image = imageBmp,
                        dstOffset = IntOffset(dstX, dstY),
                        dstSize = IntSize(dstW, dstH),
                        filterQuality = FilterQuality.Low,
                        colorFilter = fallbackFilter,
                    )
                }
                hostState.bakedBlurInvSx = 1f
                hostState.bakedBlurInvSy = 1f
            }
            hostState.bakedBlurSourceBitmap = null
            hostState.bakedBlurPxInt = blurPxInt
            hostState.blurBakeVersion++
        }

        if (srcChanged) {
            hostState.hasValidBake = true
            hostState.liveLayersValid = true
            hostState.bakedWidth = curW
            hostState.bakedHeight = curH
            hostState.bakedPanPadPx = 0
            hostState.bakedMaxPanY = 0f
            hostState.bakedDstY = dstY
            hostState.bakedBmpId = bmpIdentity
            hostState.bakedSeedArgb = curSeed
            hostState.bakedFilterOrd = curFilterOrd
            hostState.bakedIsLight = isLight
        }

        if (visAlpha > 0.002f) {
            hostState.srcLayer.alpha = visAlpha
            drawLayer(hostState.srcLayer)
        }
    }
}

/**
 * Scrollable Vitro 0.1.0 Optical-Parity Curved-Wave Liquid Glass Curtain placed inside
 * `OnlineDetailHeroCoverSection`:
 * - Transparent above the curved wave `yWave(u, t)` so the fixed portrait behind `LazyColumn`
 *   shines through razor-sharp and stationary as the user scrolls up.
 * - Below `yWave(u, t)`: samples [WaterfallCoverBackdropHostState.bakedBlurLayer] at the live
 *   vertical scroll offset (`+scrollOffsetPx`) through [WATERFALL_WAVE_VITRO_GLASS_AGSL] —
 *   delivering genuine Vitro `slope^3` cubic bevel refraction, nonlinear `pale`/`deep` luminosity,
 *   directional `dot(dir, uLight)` optical Fresnel crest, and seamless C2 quintic melt into pure
 *   `#FFFFFF` / `#000000` beneath the CTA row.
 */
@Composable
fun WaterfallWaveLiquidGlassCurtain(
    hostState: WaterfallCoverBackdropHostState,
    seedColor: Color,
    canvasBg: Color,
    isLight: Boolean,
    palette: AppPalette,
    waveAnchorY: Dp,
    meltStartY: Dp? = null,
    floorEndY: Dp? = null,
    scrollOffsetPxProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val readingStyle = LocalReadingStyle.current
    val glass = rememberIos27Glass(
        style = readingStyle,
        palette = palette,
        variant = Ios27GlassVariant.Card,
        saturationOverride = if (isLight) 1.22f else Float.NaN,
    )
    val blurLevel = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
    val distortionLevel = readingStyle.glassDistortionLevel.coerceIn(0f, 1f)
    val transitionStyle = readingStyle.activeWaterfallTransitionStyle(isLight)
    val useAuroraCurtain = transitionStyle == LightWaterfallTransitionStyle.auroraWave
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
    val supportsAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isRobolectric

    val waveShader = remember(supportsAgsl) {
        if (!supportsAgsl) {
            null
        } else {
            WaterfallCoverAgslShaderPool.getWaveCurtain()
        }
    }
    val refractLayer = rememberGraphicsLayer()
    val waveDrawCache = remember { WaveCurtainAgslDrawCache() }
    DisposableEffect(refractLayer) {
        onDispose {
            refractLayer.renderEffect = null
            waveDrawCache.reset()
        }
    }
    val waveFillPath = remember { Path() }
    val waveCrestPath = remember { Path() }
    val wash = remember(seedColor, isLight) {
        computeWaterfallColorWashPalette(seedColor, isLight)
    }
    val auroraWarm = remember(wash.auroraOrb2, canvasBg, isLight) {
        if (isLight) {
            lerpColor(Color.White, wash.auroraOrb2, 0.36f)
        } else {
            lerpColor(canvasBg, wash.auroraOrb2, 0.72f)
        }
    }
    // 1:1 ReadingNow `prismCloud` seam clouds active ONLY when user chooses `prismCloud` transition style
    val prismCloudBrushes = remember(isLight, wash, transitionStyle) {
        if (transitionStyle != LightWaterfallTransitionStyle.prismCloud) {
            null
        } else if (isLight) {
            val c1 = lerpColor(wash.dissolveBridge, wash.backdropMid, 0.34f)
            val c2 = lerpColor(Color.White, wash.auroraOrb2, 0.46f)
            val c3 = lerpColor(Color.White, wash.auroraOrb3, 0.44f)
            listOf(
                Brush.radialGradient(
                    colors = listOf(c1.copy(alpha = 0.64f), c1.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colors = listOf(c2.copy(alpha = 0.58f), c2.copy(alpha = 0.20f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colors = listOf(c3.copy(alpha = 0.54f), c3.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
            )
        } else {
            listOf(
                Brush.radialGradient(
                    colors = listOf(wash.backdropMid.copy(alpha = 0.40f), wash.backdropMid.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colors = listOf(wash.auroraOrb2.copy(alpha = 0.34f), wash.auroraOrb2.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colors = listOf(wash.auroraOrb3.copy(alpha = 0.30f), wash.auroraOrb3.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
            )
        }
    }

    if (waveShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Box(
            modifier = modifier.drawBehind {
                @Suppress("UNUSED_EXPRESSION")
                hostState.gpuBakeReadyTick.intValue
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@drawBehind
                val tSec = hostState.flowSecondsState.floatValue
                if (!hostState.hasValidBake) {
                    hostState.usingLiveWaveRenderEffect = false
                    hostState.waveDrawnOnce = true
                    drawRect(canvasBg)
                    return@drawBehind
                }

                val scrollOffsetPx = scrollOffsetPxProvider().coerceAtLeast(0f)
                val layerW = w.roundToInt().coerceAtLeast(1)
                val layerH = h.roundToInt().coerceAtLeast(1)
                val canvasBgArgb = canvasBg.toArgb()
                val curBlurBakeVer = hostState.blurBakeVersion
                val blurInvSx = hostState.bakedBlurInvSx
                val blurInvSy = hostState.bakedBlurInvSy

                val anchorPx = waveAnchorY.toPx().coerceIn(1f, h)
                val waveParams = computeDetailWaveCurtainShaderParams(
                    w = w,
                    h = h,
                    density = density,
                    anchorPxRaw = anchorPx,
                    meltStartYPxRaw = meltStartY?.toPx(),
                    floorEndYPxRaw = floorEndY?.toPx(),
                    seedColor = seedColor,
                    canvasBg = canvasBg,
                    isLight = isLight,
                    blurLevelRaw = blurLevel,
                    distortionLevelRaw = distortionLevel,
                    transitionStyle = transitionStyle,
                    lightAngleDegrees = glass.lightAngle,
                    glassSaturation = glass.saturation,
                    glassDimming = glass.dimming,
                )
                val resolvedMeltStartY = waveParams.resolvedMeltStartY
                val resolvedFloorEndY = waveParams.resolvedFloorEndY

                // Zero-RenderEffect resting fast path: during Hero Open flight and Static Detail
                // rest (`scroll == 0 && t == 0`), blit the pre-baked `1080x1498` AGSL wave HardwareBitmap
                // directly (~0.08ms GPU, 0 per-frame `RuntimeShaderEffect` FBO flushes, 100% bit-identical
                // shader output). Instantly switches back to live `refractLayer` on first scroll/breath tick.
                val prebakedWave = if (scrollOffsetPx <= 0.25f && abs(tSec) <= 0.002f) {
                    hostState.bakedWaveBitmap?.takeIf { hostState.bakedWaveKey == waveParams.waveKey }
                } else {
                    null
                }
                if (prebakedWave != null) {
                    hostState.usingLiveWaveRenderEffect = false
                    hostState.waveDrawnOnce = true
                    drawImage(
                        image = prebakedWave,
                        dstSize = IntSize(layerW, layerH),
                        filterQuality = FilterQuality.None,
                    )
                    prismCloudBrushes?.let { clouds ->
                        val span = 1.70f
                        val x1Frac = (((0.22f + tSec * 0.042f) % span) + span) % span - 0.35f
                        val x2Frac = (((0.74f - tSec * 0.031f) % span) + span) % span - 0.35f
                        val x3Frac = (((0.48f + tSec * 0.024f) % span) + span) % span - 0.35f
                        val driftY = cos((tSec * 0.34f).toDouble()).toFloat() * 7.dp.toPx()
                        val seamY = (resolvedMeltStartY + resolvedFloorEndY) * 0.52f
                        val seamOffsetPx = 6.dp.toPx()
                        val cloudH = ((resolvedFloorEndY - resolvedMeltStartY) * 0.42f).coerceAtLeast(36.dp.toPx())
                        withTransform({
                            translate(left = w * x1Frac, top = seamY - seamOffsetPx + driftY * 0.4f)
                            scale(scaleX = w * 0.48f, scaleY = cloudH, pivot = Offset.Zero)
                        }) {
                            drawCircle(brush = clouds[0], radius = 1f, center = Offset.Zero)
                        }
                        withTransform({
                            translate(left = w * x2Frac, top = seamY + seamOffsetPx - driftY * 0.35f)
                            scale(scaleX = w * 0.44f, scaleY = cloudH * 0.94f, pivot = Offset.Zero)
                        }) {
                            drawCircle(brush = clouds[1], radius = 1f, center = Offset.Zero)
                        }
                        withTransform({
                            translate(left = w * x3Frac, top = seamY + driftY * 0.3f)
                            scale(scaleX = w * 0.40f, scaleY = cloudH * 0.88f, pivot = Offset.Zero)
                        }) {
                            drawCircle(brush = clouds[2], radius = 1f, center = Offset.Zero)
                        }
                    }
                    return@drawBehind
                }

                val baseCrestY = waveParams.baseCrestY
                val archLiftPx = waveParams.archLiftPx
                val driftAmpPx = waveParams.driftAmpPx
                val minClampY = waveParams.minClampY
                val maxClampY = waveParams.maxClampY
                val bevelPx = waveParams.bevelPx
                val depthPx = waveParams.depthPx
                val lx = waveParams.lx
                val ly = waveParams.ly
                val bright = waveParams.bright
                val highlight = waveParams.highlight
                val tintColor = waveParams.tintColor
                val bridgeColor = waveParams.bridgeColor
                val effectiveSaturation = waveParams.effectiveSaturation
                val darkF = waveParams.darkF
                val dimF = waveParams.dimF
                val auroraF = waveParams.auroraF
                val tintArgb = tintColor.toArgb()
                val bridgeArgb = bridgeColor.toArgb()
                val warmArgb = waveParams.auroraWarm.toArgb()
                val floorArgb = canvasBgArgb

                hostState.usingLiveWaveRenderEffect = true
                hostState.waveDrawnOnce = true
                val panDrawTopY = if (hostState.bakedBlurSourceBitmap != null && hostState.bakedPanPadPx > 0) {
                    val maxP = hostState.bakedMaxPanY
                    val panOff = (sin((tSec * 0.24f).toDouble()).toFloat() * maxP)
                        .coerceIn(-maxP, maxP)
                    -(hostState.bakedPanPadPx.toFloat() + panOff)
                } else {
                    0f
                }
                val backdropTopY = scrollOffsetPx + panDrawTopY
                val geoChanged = waveDrawCache.lastLayerW != layerW ||
                    waveDrawCache.lastLayerH != layerH ||
                    waveDrawCache.lastBlurBakeVersion != curBlurBakeVer ||
                    waveDrawCache.lastCanvasBgArgb != canvasBgArgb ||
                    waveDrawCache.lastBackdropTopY.isNaN() ||
                    abs(backdropTopY - waveDrawCache.lastBackdropTopY) > 0.25f ||
                    waveDrawCache.lastBlurInvSx.isNaN() ||
                    abs(blurInvSx - waveDrawCache.lastBlurInvSx) > 0.001f ||
                    waveDrawCache.lastBlurInvSy.isNaN() ||
                    abs(blurInvSy - waveDrawCache.lastBlurInvSy) > 0.001f
                if (geoChanged) {
                    refractLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    refractLayer.clip = true
                    refractLayer.record(size = IntSize(layerW, layerH)) {
                        drawRect(canvasBg)
                        withTransform({
                            translate(left = 0f, top = backdropTopY)
                            if (abs(blurInvSx - 1f) > 0.001f || abs(blurInvSy - 1f) > 0.001f) {
                                scale(scaleX = blurInvSx, scaleY = blurInvSy, pivot = Offset.Zero)
                            }
                        }) {
                            drawLayer(hostState.bakedBlurLayer)
                        }
                    }
                    waveDrawCache.lastLayerW = layerW
                    waveDrawCache.lastLayerH = layerH
                    waveDrawCache.lastBackdropTopY = backdropTopY
                    waveDrawCache.lastBlurInvSx = blurInvSx
                    waveDrawCache.lastBlurInvSy = blurInvSy
                    waveDrawCache.lastBlurBakeVersion = curBlurBakeVer
                    waveDrawCache.lastCanvasBgArgb = canvasBgArgb
                }

                val uniformsChanged = waveDrawCache.cachedEffect == null ||
                    abs(waveDrawCache.uW - w) > 0.25f ||
                    abs(waveDrawCache.uH - h) > 0.25f ||
                    abs(waveDrawCache.uScroll - scrollOffsetPx) > 0.25f ||
                    abs(waveDrawCache.uTime - tSec) > 0.002f ||
                    abs(waveDrawCache.uBaseCrestY - baseCrestY) > 0.25f ||
                    abs(waveDrawCache.uArchLift - archLiftPx) > 0.25f ||
                    abs(waveDrawCache.uDriftAmp - driftAmpPx) > 0.1f ||
                    abs(waveDrawCache.uMinY - minClampY) > 0.25f ||
                    abs(waveDrawCache.uMaxY - maxClampY) > 0.25f ||
                    abs(waveDrawCache.uMeltStartY - resolvedMeltStartY) > 0.25f ||
                    abs(waveDrawCache.uFloorEndY - resolvedFloorEndY) > 0.25f ||
                    abs(waveDrawCache.uDensity - density) > 0.002f ||
                    abs(waveDrawCache.uBevel - bevelPx) > 0.1f ||
                    abs(waveDrawCache.uDepth - depthPx) > 0.1f ||
                    abs(waveDrawCache.uSat - effectiveSaturation) > 0.002f ||
                    abs(waveDrawCache.uBright - bright) > 0.002f ||
                    abs(waveDrawCache.uDark - darkF) > 0.002f ||
                    abs(waveDrawCache.uDim - dimF) > 0.002f ||
                    abs(waveDrawCache.uHi - highlight) > 0.002f ||
                    abs(waveDrawCache.uLx - lx) > 0.002f ||
                    abs(waveDrawCache.uLy - ly) > 0.002f ||
                    waveDrawCache.uTintArgb != tintArgb ||
                    waveDrawCache.uBridgeArgb != bridgeArgb ||
                    waveDrawCache.uWarmArgb != warmArgb ||
                    waveDrawCache.uFloorArgb != floorArgb ||
                    abs(waveDrawCache.uUseAurora - auroraF) > 0.002f

                if (uniformsChanged) {
                    waveShader.setFloatUniform("iRes", w, h)
                    waveShader.setFloatUniform("uContentTopY", scrollOffsetPx)
                    waveShader.setFloatUniform("uTime", tSec)
                    waveShader.setFloatUniform("uBaseCrestY", baseCrestY)
                    waveShader.setFloatUniform("uArchLift", archLiftPx)
                    waveShader.setFloatUniform("uDriftAmp", driftAmpPx)
                    waveShader.setFloatUniform("uMinY", minClampY)
                    waveShader.setFloatUniform("uMaxY", maxClampY)
                    waveShader.setFloatUniform("uMeltStartY", resolvedMeltStartY)
                    waveShader.setFloatUniform("uFloorEndY", resolvedFloorEndY)
                    waveShader.setFloatUniform("uDensity", density)
                    waveShader.setFloatUniform("uBevel", bevelPx)
                    waveShader.setFloatUniform("uDepth", depthPx)
                    waveShader.setFloatUniform("uSaturation", effectiveSaturation)
                    waveShader.setFloatUniform("uBrightness", bright)
                    waveShader.setFloatUniform("uDark", darkF)
                    waveShader.setFloatUniform("uDimming", dimF)
                    waveShader.setFloatUniform("uHighlight", highlight)
                    waveShader.setFloatUniform("uLight", lx, ly)
                    waveShader.setFloatUniform("uTint", tintColor.red, tintColor.green, tintColor.blue, tintColor.alpha)
                    waveShader.setFloatUniform("cBridge", bridgeColor.red, bridgeColor.green, bridgeColor.blue)
                    waveShader.setFloatUniform("cWarm", auroraWarm.red, auroraWarm.green, auroraWarm.blue)
                    waveShader.setFloatUniform("cFloor", canvasBg.red, canvasBg.green, canvasBg.blue)
                    waveShader.setFloatUniform("uUseAuroraCurtain", auroraF)

                    val eff = AndroidRenderEffect
                        .createRuntimeShaderEffect(waveShader, "backdrop")
                        .asComposeRenderEffect()
                    waveDrawCache.cachedEffect = eff
                    waveDrawCache.uW = w; waveDrawCache.uH = h; waveDrawCache.uScroll = scrollOffsetPx; waveDrawCache.uTime = tSec
                    waveDrawCache.uBaseCrestY = baseCrestY; waveDrawCache.uArchLift = archLiftPx; waveDrawCache.uDriftAmp = driftAmpPx
                    waveDrawCache.uMinY = minClampY; waveDrawCache.uMaxY = maxClampY
                    waveDrawCache.uMeltStartY = resolvedMeltStartY; waveDrawCache.uFloorEndY = resolvedFloorEndY
                    waveDrawCache.uDensity = density; waveDrawCache.uBevel = bevelPx; waveDrawCache.uDepth = depthPx
                    waveDrawCache.uSat = effectiveSaturation; waveDrawCache.uBright = bright; waveDrawCache.uDark = darkF
                    waveDrawCache.uDim = dimF; waveDrawCache.uHi = highlight; waveDrawCache.uLx = lx; waveDrawCache.uLy = ly
                    waveDrawCache.uTintArgb = tintArgb; waveDrawCache.uBridgeArgb = bridgeArgb
                    waveDrawCache.uWarmArgb = warmArgb; waveDrawCache.uFloorArgb = floorArgb
                    waveDrawCache.uUseAurora = auroraF
                    refractLayer.renderEffect = eff
                } else if (refractLayer.renderEffect !== waveDrawCache.cachedEffect) {
                    refractLayer.renderEffect = waveDrawCache.cachedEffect
                }
                // Draw `refractLayer` directly without an extra Offscreen wrapper (Android 16 HWUI
                // re-executes both layers when an Offscreen GraphicsLayer wraps a RuntimeShaderEffect).
                drawLayer(refractLayer)

                // `prismCloud` mode: 3 drifting organic seam clouds gliding continuously across CTA -> tabs
                prismCloudBrushes?.let { clouds ->
                    val span = 1.70f
                    val x1Frac = (((0.22f + tSec * 0.042f) % span) + span) % span - 0.35f
                    val x2Frac = (((0.74f - tSec * 0.031f) % span) + span) % span - 0.35f
                    val x3Frac = (((0.48f + tSec * 0.024f) % span) + span) % span - 0.35f
                    val driftY = cos((tSec * 0.34f).toDouble()).toFloat() * 7.dp.toPx()
                    val seamY = (resolvedMeltStartY + resolvedFloorEndY) * 0.52f
                    val seamOffsetPx = 6.dp.toPx()
                    val cloudH = ((resolvedFloorEndY - resolvedMeltStartY) * 0.42f).coerceAtLeast(36.dp.toPx())
                    withTransform({
                        translate(left = w * x1Frac, top = seamY - seamOffsetPx + driftY * 0.4f)
                        scale(scaleX = w * 0.48f, scaleY = cloudH, pivot = Offset.Zero)
                    }) {
                        drawCircle(brush = clouds[0], radius = 1f, center = Offset.Zero)
                    }
                    withTransform({
                        translate(left = w * x2Frac, top = seamY + seamOffsetPx - driftY * 0.35f)
                        scale(scaleX = w * 0.44f, scaleY = cloudH * 0.94f, pivot = Offset.Zero)
                    }) {
                        drawCircle(brush = clouds[1], radius = 1f, center = Offset.Zero)
                    }
                    withTransform({
                        translate(left = w * x3Frac, top = seamY + driftY * 0.25f)
                        scale(scaleX = w * 0.40f, scaleY = cloudH * 0.88f, pivot = Offset.Zero)
                    }) {
                        drawCircle(brush = clouds[2], radius = 1f, center = Offset.Zero)
                    }
                }
            },
        )
    } else {
        // API < 33 fallback: clean frosted-glass Canvas wave curtain
        Canvas(modifier = modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas
            if (!hostState.hasValidBake) {
                drawRect(canvasBg)
                return@Canvas
            }

            val anchorPx = waveAnchorY.toPx().coerceIn(1f, h)
            val tSec = hostState.flowSecondsState.floatValue
            val baseCrestY = anchorPx - 16.dp.toPx()
            val archLiftPx = 28.dp.toPx().coerceAtMost(anchorPx * 0.13f)
            val driftAmpPx = 4.2.dp.toPx().coerceAtMost(anchorPx * 0.022f)
            val minClampY = (anchorPx - 52.dp.toPx()).coerceAtLeast(h * 0.20f)
            val maxClampY = (anchorPx - 6.dp.toPx()).coerceAtLeast(minClampY + 1f)

            fun sampleWaveY(u: Float): Float {
                val archPos = ((u - 0.28f) / 0.90f).coerceIn(0f, 1f)
                val sArch = sin(archPos * Math.PI).toFloat()
                val arch = sArch * sArch
                val drift = 0.65f * sin((u * 3.6f - tSec * 0.34f).toDouble()).toFloat() +
                    0.35f * sin((u * 6.0f - tSec * 0.21f + 1.3f).toDouble()).toFloat()
                return (baseCrestY - arch * archLiftPx + drift * driftAmpPx)
                    .coerceIn(minClampY, maxClampY)
            }

            waveFillPath.reset()
            waveCrestPath.reset()
            val steps = 48
            var minWaveY = h
            for (i in 0..steps) {
                val u = i.toFloat() / steps.toFloat()
                val x = u * w
                val y = sampleWaveY(u)
                if (y < minWaveY) minWaveY = y
                if (i == 0) {
                    waveFillPath.moveTo(x, y)
                    waveCrestPath.moveTo(x, y)
                } else {
                    waveFillPath.lineTo(x, y)
                    waveCrestPath.lineTo(x, y)
                }
            }
            waveFillPath.lineTo(w, h)
            waveFillPath.lineTo(0f, h)
            waveFillPath.close()

            val resolvedFloorEndPx = (floorEndY?.toPx() ?: (h - 2.dp.toPx()))
                .coerceIn(minWaveY + 24f, (h - 2.dp.toPx()).coerceAtLeast(minWaveY + 24f))
            val luminousGlassTint = lerpColor(wash.backdropMid, Color.White, 0.32f)
            val fillBrush = if (isLight) {
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to luminousGlassTint.copy(alpha = 0.72f),
                        0.50f to luminousGlassTint.copy(alpha = 0.76f),
                        0.76f to wash.dissolveBridge.copy(alpha = 0.90f),
                        0.94f to canvasBg,
                        1.00f to canvasBg,
                    ),
                    startY = minWaveY,
                    endY = resolvedFloorEndPx,
                )
            } else {
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to Color(0xFF1E1E28).copy(alpha = 0.78f),
                        0.50f to Color(0xFF1A1B23).copy(alpha = 0.86f),
                        0.80f to canvasBg.copy(alpha = 0.96f),
                        0.95f to canvasBg,
                        1.00f to canvasBg,
                    ),
                    startY = minWaveY,
                    endY = resolvedFloorEndPx,
                )
            }
            drawPath(path = waveFillPath, brush = fillBrush)

            if (isLight) {
                drawPath(
                    path = waveCrestPath,
                    color = Color.White.copy(alpha = 0.92f),
                    style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            } else {
                drawPath(
                    path = waveCrestPath,
                    color = lerpColor(auroraWarm, Color.White, 0.42f).copy(alpha = 0.42f),
                    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}
