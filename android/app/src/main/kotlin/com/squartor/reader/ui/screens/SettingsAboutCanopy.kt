package com.squartor.reader.ui.screens

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

private const val ABOUT_LIQUID_MESH_ORBS_AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform float uIsLight;

float smootherstep(float e0, float e1, float x) {
    float t = clamp((x - e0) / max(e1 - e0, 0.0001), 0.0, 1.0);
    return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
}

float orbFalloff(float2 uv, float2 center, float radius, float aspect) {
    float2 d = (uv - center) * float2(1.0, aspect);
    float dist = length(d) / max(radius, 0.001);
    float falloff = 1.0 - smootherstep(0.0, 1.0, dist);
    return falloff * falloff;
}

float triDither(float2 p) {
    float n1 = fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453);
    float n2 = fract(sin(dot(p + 17.3, float2(39.3468, 11.135))) * 43758.5453);
    return (n1 + n2 - 1.0) * (0.85 / 255.0);
}

half4 main(float2 fragCoord) {
    float2 res = max(uRes, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float aspect = res.y / res.x;
    float t = uTime;

    // Three luminous translucent orbs orbiting smoothly on organic Lissajous paths
    float2 c1 = float2(0.32 + 0.28 * sin(t * 0.58), 0.26 + 0.14 * sin(t * 0.88));
    float2 c2 = float2(0.72 + 0.24 * cos(t * 0.48), 0.36 + 0.13 * sin(t * 0.66 + 1.4));
    float2 c3 = float2(0.48 + 0.26 * sin(t * 0.40 + 2.5), 0.18 + 0.11 * cos(t * 0.74));

    float w1 = orbFalloff(uv, c1, 0.78, aspect);
    float w2 = orbFalloff(uv, c2, 0.74, aspect);
    float w3 = orbFalloff(uv, c3, 0.72, aspect);

    float3 darkCol1 = float3(0.965, 0.424, 0.580);
    float3 darkCol2 = float3(0.984, 0.659, 0.502);
    float3 darkCol3 = float3(0.573, 0.596, 1.000);

    float3 lightCol1 = float3(0.957, 0.470, 0.620);
    float3 lightCol2 = float3(0.988, 0.690, 0.545);
    float3 lightCol3 = float3(0.620, 0.655, 0.988);

    float3 col1 = mix(darkCol1, lightCol1, uIsLight);
    float3 col2 = mix(darkCol2, lightCol2, uIsLight);
    float3 col3 = mix(darkCol3, lightCol3, uIsLight);

    float a1 = w1 * mix(0.56, 0.38, uIsLight);
    float a2 = w2 * mix(0.44, 0.34, uIsLight);
    float a3 = w3 * mix(0.44, 0.31, uIsLight);

    // Smooth optical screen-like fusion across all three orbs
    float3 accum = float3(0.0);
    accum = 1.0 - (1.0 - accum) * (1.0 - col1 * a1);
    accum = 1.0 - (1.0 - accum) * (1.0 - col2 * a2);
    accum = 1.0 - (1.0 - accum) * (1.0 - col3 * a3);

    float alpha = 1.0 - (1.0 - a1) * (1.0 - a2) * (1.0 - a3);
    float3 rgb = alpha > 0.001 ? clamp(accum / max(alpha, 0.001), 0.0, 1.0) : float3(0.0);

    // Seamless C2 bottom dissolution into page canvas
    float bottomFade = 1.0 - smootherstep(0.44, 0.98, uv.y);
    float outA = clamp(alpha * bottomFade, 0.0, 1.0);
    float d = triDither(fragCoord);
    float3 outRgb = clamp(rgb + d, 0.0, 1.0) * outA;
    return half4(half3(outRgb), half(outA));
}
"""

/**
 * Scheme B — Liquid Mesh Orbs: three translucent luminous orbs (sakura rose, warm peach,
 * cool lavender) gliding along organic Lissajous paths in a single-pass AGSL RuntimeShader
 * with OLED anti-banding dithering, falling back to native radial Canvas gradients below API 33.
 */
@Composable
internal fun AboutLiquidMeshOrbsCanopy(
    isLight: Boolean,
    powerSave: Boolean,
    modifier: Modifier = Modifier,
) {
    val isRobolectric = remember {
        "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)
    }
    val timeSecState = remember { mutableFloatStateOf(0.8f) }
    LaunchedEffect(powerSave, isRobolectric) {
        if (powerSave || isRobolectric) return@LaunchedEffect
        var startNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos == 0L) startNanos = frameNanos
                val elapsedSec = ((frameNanos - startNanos) / 1_000_000_000.0).toFloat()
                // Wrap cleanly at a very long period (20 minutes) to preserve float precision forever
                timeSecState.floatValue = 0.8f + (elapsedSec % 1200f)
            }
        }
    }

    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isRobolectric
    val agslShader = remember(useAgsl) {
        if (useAgsl) {
            runCatching { RuntimeShader(ABOUT_LIQUID_MESH_ORBS_AGSL) }.getOrNull()
        } else {
            null
        }
    }
    val agslPaint = remember(agslShader) {
        if (agslShader != null) {
            android.graphics.Paint().apply {
                isAntiAlias = true
                shader = agslShader
            }
        } else {
            null
        }
    }

    androidx.compose.foundation.Canvas(
        modifier = modifier.semantics { contentDescription = "SQuartor 液态流光氛围" },
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val t = timeSecState.floatValue
        if (agslShader != null && agslPaint != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            agslShader.setFloatUniform("uRes", w, h)
            agslShader.setFloatUniform("uTime", t)
            agslShader.setFloatUniform("uIsLight", if (isLight) 1f else 0f)
            drawContext.canvas.nativeCanvas.drawRect(0f, 0f, w, h, agslPaint)
        } else {
            val aScale = if (isLight) 0.72f else 1.0f
            val orbs = arrayOf(
                Triple(
                    androidx.compose.ui.geometry.Offset(
                        w * (0.32f + 0.28f * kotlin.math.sin(t * 0.58f)),
                        h * (0.26f + 0.14f * kotlin.math.sin(t * 0.88f)),
                    ),
                    w * 0.78f,
                    Color(if (isLight) 0xFFF4789E else 0xFFF66C94).copy(alpha = 0.48f * aScale),
                ),
                Triple(
                    androidx.compose.ui.geometry.Offset(
                        w * (0.72f + 0.24f * kotlin.math.cos(t * 0.48f)),
                        h * (0.36f + 0.13f * kotlin.math.sin(t * 0.66f + 1.4f)),
                    ),
                    w * 0.74f,
                    Color(if (isLight) 0xFFFCB08B else 0xFFFBA880).copy(alpha = 0.38f * aScale),
                ),
                Triple(
                    androidx.compose.ui.geometry.Offset(
                        w * (0.48f + 0.26f * kotlin.math.sin(t * 0.40f + 2.5f)),
                        h * (0.18f + 0.11f * kotlin.math.cos(t * 0.74f)),
                    ),
                    w * 0.72f,
                    Color(if (isLight) 0xFFA8B0FC else 0xFF9298FF).copy(alpha = 0.38f * aScale),
                ),
            )
            for ((center, radius, color) in orbs) {
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to color,
                        0.5f to color.copy(alpha = color.alpha * 0.36f),
                        1f to Color.Transparent,
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
            }
        }
    }
}
