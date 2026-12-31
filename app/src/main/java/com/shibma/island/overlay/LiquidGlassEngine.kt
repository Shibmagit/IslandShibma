package com.shibma.island.overlay

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Real optical Liquid Glass engine powered by Android 13+ (API 33+) AGSL RuntimeShader
 * and Android 12+ (API 31+) SurfaceFlinger cross-window blur.
 *
 * Computes analytical Signed-Distance-Field (SDF) rounded-capsule surface normals,
 * Snell-style rim refraction angles, Fresnel thickness reflection, prismatic chromatic
 * dispersion (R/G/B bend separation around curved corners), dual directional specular
 * highlights, and a reactive liquid touch/glint wave.
 */
object LiquidGlassEngine {

    /**
     * Optical AGSL shader for the glass surface overlay (rim refraction, dispersion,
     * specular curvature, internal caustics, and touch ripple).
     */
    const val LIQUID_GLASS_SURFACE_AGSL = """
        uniform float2 uSize;
        uniform float uRadius;
        uniform float uTime;
        uniform float uRefraction;
        uniform float uChroma;
        uniform float uGlassOpacity;
        uniform float uIsDark;
        uniform float2 uTouchPos;
        uniform float uTouchStrength;
        layout(color) uniform half4 uTintColor;
        layout(color) uniform half4 uAccentColor;

        float sdRoundedBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        float2 boxNormal(float2 p, float2 b, float r) {
            float eps = 1.5;
            float dx = sdRoundedBox(p + float2(eps, 0.0), b, r) - sdRoundedBox(p - float2(eps, 0.0), b, r);
            float dy = sdRoundedBox(p + float2(0.0, eps), b, r) - sdRoundedBox(p - float2(0.0, eps), b, r);
            return normalize(float2(dx, dy) + float2(0.0001));
        }

        half4 main(float2 fragCoord) {
            float2 halfSize = uSize * 0.5;
            float2 p = fragCoord - halfSize;
            float r = min(uRadius, min(halfSize.x, halfSize.y));
            float d = sdRoundedBox(p, halfSize, r);

            if (d > 1.0) {
                return half4(0.0);
            }

            // Anti-aliased capsule mask
            float edgeAA = clamp(1.0 - d, 0.0, 1.0);

            // Distance inward from bezel edge defines the curved liquid-glass bevel
            float bevelWidth = clamp(min(halfSize.x, halfSize.y) * 0.62, 10.0, 34.0);
            float bevelT = clamp(1.0 + d / bevelWidth, 0.0, 1.0);
            // Smooth spherical dome curvature profile
            float domeProfile = sqrt(max(0.0, 1.0 - (1.0 - bevelT) * (1.0 - bevelT)));
            float rimFactor = pow(bevelT, 2.2);
            float sharpRim = smoothstep(-2.4, 0.0, d);

            // Analytical 3D normal tilted strongly along curved capsule corners
            float2 n2 = boxNormal(p, halfSize, r);
            float slope = bevelT * uRefraction;
            float3 normal = normalize(float3(n2 * slope, sqrt(max(0.08, 1.0 - min(0.92, slope * slope * 0.6)))));

            // Fresnel grazing reflection (Schlick approximation)
            float ndotv = clamp(normal.z, 0.0, 1.0);
            float fresnel = pow(1.0 - ndotv, 2.6);

            // Animated gentle light sweep (very subtle for realism & battery safety)
            float lightAngle = 0.75 + sin(uTime * 0.55) * 0.12;
            float3 keyLight = normalize(float3(-cos(lightAngle) * 0.7, -sin(lightAngle) * 0.9, 0.62));
            float3 fillLight = normalize(float3(0.75, 0.85, 0.45));

            float specKey = pow(max(0.0, dot(normal, keyLight)), 22.0) * (0.55 + 0.65 * rimFactor);
            float specFill = pow(max(0.0, dot(normal, fillLight)), 14.0) * rimFactor * 0.55;

            // Internal caustic glint sliding slowly along the top bezel
            float2 uv = fragCoord / max(uSize, float2(1.0));
            float topBezel = smoothstep(0.62, 0.0, uv.y) * rimFactor;
            float causticWave = 0.5 + 0.5 * sin(uv.x * 9.0 - uTime * 1.1 + n2.x * 2.5);
            float caustic = topBezel * causticWave * 0.22;

            // Chromatic prism dispersion around curved corners
            float cornerCurvature = abs(n2.x * n2.y) * 2.0 + rimFactor * 0.45;
            float dispPhase = dot(n2, float2(0.8, -0.6)) + sin(uTime * 0.4) * 0.25;
            half3 prism = half3(
                0.5 + 0.5 * sin(dispPhase * 3.14159 + 0.0),
                0.5 + 0.5 * sin(dispPhase * 3.14159 + 2.09),
                0.5 + 0.5 * sin(dispPhase * 3.14159 + 4.18)
            );
            float dispWeight = (sharpRim * 0.65 + fresnel * 0.75) * uChroma * (0.45 + 0.55 * cornerCurvature);

            // Fluid ripple wave on tap / interaction
            float touchDist = length(fragCoord - uTouchPos);
            float rippleRing = exp(-pow((touchDist - (1.0 - uTouchStrength) * max(uSize.x, uSize.y) * 0.65) / 18.0, 2.0));
            float rippleGlow = rippleRing * uTouchStrength * 0.45;

            // Base optical body tint (semi-transparent so SurfaceFlinger real blur shows through!)
            float bodyAlpha = clamp(uGlassOpacity * (uIsDark > 0.5 ? (0.48 + 0.24 * rimFactor) : (0.28 + 0.26 * rimFactor)), 0.14, 0.92);
            half3 baseCol = uTintColor.rgb;

            // Combine subtle internal depth darkening + bright grazing specular + prism bend
            float innerDepth = (1.0 - domeProfile) * (uIsDark > 0.5 ? 0.16 : 0.06);
            half3 lit = baseCol * (1.0 - innerDepth);
            lit = mix(lit, uAccentColor.rgb, half(caustic * 0.65 + rippleGlow * 0.4));
            lit += half3(specKey * (uIsDark > 0.5 ? 0.85 : 1.05));
            lit += uAccentColor.rgb * half(specFill * 0.85);
            lit += prism * half(dispWeight * (uIsDark > 0.5 ? 0.48 : 0.55));
            lit += half3(sharpRim * (uIsDark > 0.5 ? 0.30 : 0.55));

            // Razor-crisp top-edge specular hairline for authentic liquid-glass finish
            float topHighlight = sharpRim * clamp(-n2.y * 0.85 + 0.25, 0.0, 1.0) * (uIsDark > 0.5 ? 0.52 : 0.82);
            lit += half3(topHighlight);
            lit += half3(rippleGlow * 0.6);

            float outAlpha = clamp(max(bodyAlpha, sharpRim * 0.88 + specKey * 0.4 + rippleGlow * 0.35), 0.0, 1.0) * edgeAA;
            return half4(clamp(lit, half3(0.0), half3(1.0)) * half(outAlpha), half(outAlpha));
        }
    """

    /**
     * Optical AGSL lens distortion shader for in-app interactive backdrop refraction preview.
     * Physically warps real background pixels around the curved capsule bezel using Snell's law
     * and splits R / G / B channels for genuine chromatic dispersion!
     */
    const val LIQUID_GLASS_BACKDROP_REFRACT_AGSL = """
        uniform shader uContent;
        uniform float2 uSize;
        uniform float2 uLensCenter;
        uniform float2 uLensHalfSize;
        uniform float uLensRadius;
        uniform float uRefraction;
        uniform float uChroma;
        uniform float uTime;

        float sdRoundedBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        float2 boxNormal(float2 p, float2 b, float r) {
            float eps = 1.5;
            float dx = sdRoundedBox(p + float2(eps, 0.0), b, r) - sdRoundedBox(p - float2(eps, 0.0), b, r);
            float dy = sdRoundedBox(p + float2(0.0, eps), b, r) - sdRoundedBox(p - float2(0.0, eps), b, r);
            return normalize(float2(dx, dy) + float2(0.0001));
        }

        half4 main(float2 fragCoord) {
            float2 p = fragCoord - uLensCenter;
            float r = min(uLensRadius, min(uLensHalfSize.x, uLensHalfSize.y));
            float d = sdRoundedBox(p, uLensHalfSize, r);

            if (d > 1.0) {
                return uContent.eval(fragCoord);
            }

            float bevel = clamp(min(uLensHalfSize.x, uLensHalfSize.y) * 0.85, 12.0, 40.0);
            float bevelT = clamp(1.0 + d / bevel, 0.0, 1.0);
            float curve = pow(bevelT, 2.0);
            float2 n = boxNormal(p, uLensHalfSize, r);

            // Snell-inspired radial bending stronger right along the rounded bezel!
            float refractPx = (curve * 18.0 + 3.5) * uRefraction;
            float2 baseOffset = -n * refractPx;
            float chromaSpread = (0.35 + curve * 1.4) * uChroma * 4.5;

            half red   = uContent.eval(fragCoord + baseOffset - n * chromaSpread).r;
            half green = uContent.eval(fragCoord + baseOffset).g;
            half blue  = uContent.eval(fragCoord + baseOffset + n * chromaSpread).b;
            half4 glassBg = half4(red, green, blue, 1.0);

            // Slight bright lens specular & subtle prismatic rim
            float rim = smoothstep(-2.8, 0.0, d);
            float topGlint = rim * clamp(-n.y * 0.9 + 0.25, 0.0, 1.0);
            float shimmer = (0.5 + 0.5 * sin(uTime * 0.8 + n.x * 3.0)) * rim * 0.16;

            half3 outCol = glassBg.rgb * half(0.92 + 0.08 * (1.0 - curve));
            outCol += half3(topGlint * 0.42 + shimmer);
            outCol += half3(rim * 0.14 * uChroma, rim * 0.18 * uChroma, rim * 0.26 * uChroma);

            float aa = clamp(1.0 - d, 0.0, 1.0);
            half4 orig = uContent.eval(fragCoord);
            return mix(orig, half4(clamp(outCol, half3(0.0), half3(1.0)), 1.0), half(aa));
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createSurfaceShader(): RuntimeShader = RuntimeShader(LIQUID_GLASS_SURFACE_AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createBackdropRefractShader(): RuntimeShader = RuntimeShader(LIQUID_GLASS_BACKDROP_REFRACT_AGSL)
}

/**
 * Draws the true optical Liquid Glass layer for any capsule size:
 * - On Android 13+ (API 33+): executes the live AGSL RuntimeShader with analytical normals,
 *   Snell refraction rim, chromatic dispersion, Fresnel highlights & touch ripple.
 * - On Android 8–12 (API 26–32): renders a faithful multi-stop layered specular bevel fallback.
 */
@Composable
fun LiquidGlassSurfaceLayer(
    modifier: Modifier = Modifier,
    cornerRadiusDp: Dp,
    tintColor: Color,
    accentColor: Color,
    isDark: Boolean,
    glassOpacity: Float,
    refractionStrength: Float,
    chromaStrength: Float,
    timeSeconds: Float,
    touchPos: Offset = Offset.Zero,
    touchStrength: Float = 0f
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember { LiquidGlassEngine.createSurfaceShader() }
        Canvas(modifier = modifier.fillMaxSize()) {
            if (size.width <= 1f || size.height <= 1f) return@Canvas
            val radiusPx = cornerRadiusDp.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
            shader.setFloatUniform("uSize", size.width, size.height)
            shader.setFloatUniform("uRadius", radiusPx)
            shader.setFloatUniform("uTime", timeSeconds)
            shader.setFloatUniform("uRefraction", refractionStrength.coerceIn(0f, 1.8f))
            shader.setFloatUniform("uChroma", chromaStrength.coerceIn(0f, 1.6f))
            shader.setFloatUniform("uGlassOpacity", glassOpacity.coerceIn(0.15f, 1f))
            shader.setFloatUniform("uIsDark", if (isDark) 1f else 0f)
            shader.setFloatUniform(
                "uTouchPos",
                if (touchPos == Offset.Zero) size.width * 0.5f else touchPos.x,
                if (touchPos == Offset.Zero) size.height * 0.5f else touchPos.y
            )
            shader.setFloatUniform("uTouchStrength", touchStrength.coerceIn(0f, 1f))
            shader.setColorUniform("uTintColor", android.graphics.Color.valueOf(tintColor.red, tintColor.green, tintColor.blue, tintColor.alpha))
            shader.setColorUniform("uAccentColor", android.graphics.Color.valueOf(accentColor.red, accentColor.green, accentColor.blue, accentColor.alpha))
            drawRect(brush = ShaderBrush(shader))
        }
    } else {
        // High-craft layered fallback for API 26–32
        Canvas(modifier = modifier.fillMaxSize()) {
            val r = cornerRadiusDp.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
            val cr = CornerRadius(r, r)
            val baseAlpha = (glassOpacity * if (isDark) 0.72f else 0.58f).coerceIn(0.25f, 0.96f)
            drawRoundRect(
                color = tintColor.copy(alpha = baseAlpha),
                cornerRadius = cr
            )
            // Top grazing glass reflection
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (isDark) 0.24f else 0.55f),
                    0.32f to Color.White.copy(alpha = 0.04f),
                    1f to accentColor.copy(alpha = 0.08f)
                ),
                cornerRadius = cr
            )
            // Chromatic bezel rim
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.45f else 0.85f),
                        Color(0xFF67E8F9).copy(alpha = 0.42f * chromaStrength.coerceIn(0f, 1.5f)),
                        Color(0xFFC084FC).copy(alpha = 0.36f * chromaStrength.coerceIn(0f, 1.5f)),
                        Color.White.copy(alpha = if (isDark) 0.22f else 0.55f)
                    )
                ),
                cornerRadius = cr,
                style = Stroke(width = 1.4.dp.toPx())
            )
        }
    }
}

private fun Color.toArgbInt(): Int {
    val a = (alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
    val r = (red * 255f + 0.5f).toInt().coerceIn(0, 255)
    val g = (green * 255f + 0.5f).toInt().coerceIn(0, 255)
    val b = (blue * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}
