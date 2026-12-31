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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shibma.island.core.LiquidGlassOptions

/**
 * Clean, zero-capture Apple iOS 26 Optical Liquid Glass shader engine (API 33+).
 *
 * ZERO `MediaProjection` screen recording, ZERO `FLAG_BLUR_BEHIND` screen-blur bug:
 * - Refined smoked-obsidian / frosted-silver optical core (always sharp & easy to read!)
 * - Analytical SDF rounded-capsule dome curvature (`circleMap`)
 * - Real gravity/tilt-driven silver-white dual specular bezel (BitChord `DefaultHighlightShader`)
 * - Skylight ambient catch-light rim (BitChord `AmbientHighlightShader`)
 * - Subtle pearl edge diffraction & optional animated caustic sheen
 * - Fluid tap ripple wave
 * - Plus the in-app BitChord 7-band spectral lens refraction preview!
 */
object LiquidGlassEngine {

    private const val ROUNDED_RECT_SDF = """
        float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
            float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
            float outside = length(max(cornerCoord, 0.0)) - radius;
            float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
            return outside + inside;
        }

        float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
            float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
            if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
                return sign(coord) * normalize(max(cornerCoord, 0.0) + float2(0.0001));
            } else {
                float gradX = step(cornerCoord.y, cornerCoord.x);
                return sign(coord) * float2(gradX, 1.0 - gradX);
            }
        }
    """

    const val BITCHORD_GLASS_SURFACE_AGSL = """
        uniform float2 uSize;
        uniform float uRadius;
        uniform float uTime;
        uniform float uRefraction;
        uniform float uReflectionAngle;
        uniform float uReflectionFalloff;
        uniform float uGlassOpacity;
        uniform float uIsDark;
        uniform float uEnableDirectional;
        uniform float uEnableAmbient;
        uniform float uEnablePrism;
        uniform float uEnableCaustic;
        uniform float2 uTouchPos;
        uniform float uTouchStrength;
        layout(color) uniform half4 uTintColor;
        layout(color) uniform half4 uAccentColor;

        $ROUNDED_RECT_SDF

        float circleMap(float x) {
            return 1.0 - sqrt(max(0.0, 1.0 - x * x));
        }

        half4 main(float2 fragCoord) {
            float2 halfSize = uSize * 0.5;
            float2 p = fragCoord - halfSize;
            float r = min(uRadius, min(halfSize.x, halfSize.y));
            float sd = sdRoundedRect(p, halfSize, r);

            if (sd > 1.0) return half4(0.0);

            float edgeAA = clamp(1.0 - sd, 0.0, 1.0);
            float bevelW = clamp(min(halfSize.x, halfSize.y) * 0.62, 10.0, 28.0);
            float bevelT = clamp(1.0 + sd / bevelW, 0.0, 1.0);
            float lensCurve = circleMap(bevelT);
            float crispRim = smoothstep(-2.0, -0.05, sd);
            float innerLip = smoothstep(-6.0, -1.2, sd) * (1.0 - crispRim);

            float gradR = min(r * 1.45, min(halfSize.x, halfSize.y));
            float2 grad = gradSdRoundedRect(p, halfSize, gradR);

            // High-legibility Apple smoked/frosted glass core (crisp over bright icons & text!)
            float coreAlpha = clamp(
                uGlassOpacity * (uIsDark > 0.5 ? (0.94 + 0.05 * lensCurve) : (0.90 + 0.08 * lensCurve)),
                uIsDark > 0.5 ? 0.86 : 0.82,
                0.99
            );
            float2 uv = fragCoord / max(uSize, float2(1.0));
            half3 lit = uTintColor.rgb;
            lit += half3((1.0 - uv.y) * (uIsDark > 0.5 ? 0.032 : 0.075));
            lit *= half(1.0 - innerLip * (uIsDark > 0.5 ? 0.22 : 0.08));

            if (uEnableDirectional > 0.5) {
                float2 lNorm = float2(cos(uReflectionAngle), sin(uReflectionAngle));
                float d = dot(grad, lNorm);
                float primary = pow(abs(d), max(1.2, uReflectionFalloff)) * (crispRim * 0.92 + innerLip * 0.28);
                lit += half3(primary * (uIsDark > 0.5 ? 0.55 : 0.85));
            }
            if (uEnableAmbient > 0.5) {
                float2 aNorm = float2(cos(uReflectionAngle - 0.35), sin(uReflectionAngle - 0.35));
                float da = dot(grad, aNorm);
                lit += half3(pow(max(0.0, da), 1.6) * crispRim * (uIsDark > 0.5 ? 0.30 : 0.56));
            }
            if (uEnablePrism > 0.5) {
                float phase = dot(grad, float2(0.85, -0.55)) * 2.2 + uTime * 0.25;
                half3 pearl = half3(0.55 + 0.45 * sin(phase), 0.55 + 0.45 * sin(phase + 1.8), 0.65 + 0.35 * sin(phase + 3.4));
                float cornerMask = clamp(abs(p.x * p.y) / max(halfSize.x * halfSize.y, 1.0) * 1.8, 0.0, 1.0);
                lit += pearl * half(cornerMask * crispRim * clamp(uRefraction * 0.18, 0.0, 0.24));
            }
            if (uEnableCaustic > 0.5) {
                float band = smoothstep(0.52, 0.0, uv.y) * (0.35 + 0.65 * innerLip);
                float glint = 0.5 + 0.5 * sin(uv.x * 6.0 - uTime * 0.85);
                lit += half3(band * glint * (uIsDark > 0.5 ? 0.06 : 0.10));
            }
            if (uTouchStrength > 0.005) {
                float dist = length(fragCoord - uTouchPos);
                float ring = exp(-pow((dist - (1.0 - uTouchStrength) * max(uSize.x, uSize.y) * 0.62) / 15.0, 2.0));
                lit += half3(ring * uTouchStrength * 0.26);
            }

            float outAlpha = clamp(max(coreAlpha, crispRim * 0.90), 0.0, 1.0) * edgeAA;
            return half4(clamp(lit, half3(0.0), half3(1.0)) * half(outAlpha), half(outAlpha));
        }
    """

    const val BITCHORD_BACKDROP_REFRACT_AGSL = """
        uniform shader uContent;
        uniform float2 uSize;
        uniform float2 uLensCenter;
        uniform float2 uLensHalfSize;
        uniform float uLensRadius;
        uniform float uRefraction;
        uniform float uChroma;
        uniform float uEnableDirectional;
        uniform float uEnableAmbient;
        uniform float uReflectionAngle;
        uniform float uReflectionFalloff;

        $ROUNDED_RECT_SDF

        float circleMap(float x) {
            return 1.0 - sqrt(max(0.0, 1.0 - x * x));
        }

        half4 main(float2 fragCoord) {
            float2 centered = fragCoord - uLensCenter;
            float r = min(uLensRadius, min(uLensHalfSize.x, uLensHalfSize.y));
            float sd = sdRoundedRect(centered, uLensHalfSize, r);

            if (sd > 1.0) return uContent.eval(fragCoord);

            float refractHeight = clamp(min(uLensHalfSize.x, uLensHalfSize.y) * 0.85, 10.0, 36.0);
            float gradR = min(r * 1.5, min(uLensHalfSize.x, uLensHalfSize.y));
            float2 grad = gradSdRoundedRect(centered, uLensHalfSize, gradR);

            float sdClamped = min(sd, 0.0);
            half4 glassBg;
            if (-sdClamped >= refractHeight) {
                glassBg = uContent.eval(fragCoord);
            } else {
                float d = circleMap(1.0 - (-sdClamped) / refractHeight) * (20.0 * uRefraction);
                float2 refracted = fragCoord + d * grad;
                if (uChroma > 0.02) {
                    float disp = uChroma * 0.42 * ((centered.x * centered.y) / max(uLensHalfSize.x * uLensHalfSize.y, 1.0));
                    float2 dc = d * grad * disp;
                    half4 col = half4(0.0);
                    half4 cR = uContent.eval(refracted + dc);
                    half4 cO = uContent.eval(refracted + dc * 0.666);
                    half4 cY = uContent.eval(refracted + dc * 0.333);
                    half4 cG = uContent.eval(refracted);
                    half4 cC = uContent.eval(refracted - dc * 0.333);
                    half4 cB = uContent.eval(refracted - dc * 0.666);
                    half4 cP = uContent.eval(refracted - dc);
                    col.r = (cR.r + cO.r + cY.r) / 3.5 + cP.r / 7.0;
                    col.g = cO.g / 7.0 + (cY.g + cG.g + cC.g) / 3.5;
                    col.b = (cC.b + cB.b + cP.b) / 3.0;
                    col.a = 1.0;
                    glassBg = col;
                } else {
                    glassBg = uContent.eval(refracted);
                }
            }

            float luma = dot(float3(glassBg.rgb), float3(0.2126, 0.7152, 0.0722));
            half3 outCol = clamp(mix(half3(luma), glassBg.rgb, 1.28), half3(0.0), half3(1.0));

            float rim = smoothstep(-2.4, 0.0, sd);
            if (uEnableDirectional > 0.5) {
                float2 lNorm = float2(cos(uReflectionAngle), sin(uReflectionAngle));
                outCol += half3(pow(abs(dot(grad, lNorm)), max(1.1, uReflectionFalloff)) * rim * 0.68);
            }
            if (uEnableAmbient > 0.5) {
                float2 aNorm = float2(cos(uReflectionAngle - 0.35), sin(uReflectionAngle - 0.35));
                outCol += half3(pow(max(0.0, dot(grad, aNorm)), 1.6) * rim * 0.45);
            }

            float aa = clamp(1.0 - sd, 0.0, 1.0);
            return mix(uContent.eval(fragCoord), half4(clamp(outCol, half3(0.0), half3(1.0)), 1.0), half(aa));
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createSurfaceShader(): RuntimeShader = RuntimeShader(BITCHORD_GLASS_SURFACE_AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createBackdropRefractShader(): RuntimeShader = RuntimeShader(BITCHORD_BACKDROP_REFRACT_AGSL)
}

@Composable
fun LiquidGlassSurfaceLayer(
    modifier: Modifier = Modifier,
    cornerRadiusDp: Dp,
    tintColor: Color,
    accentColor: Color,
    isDark: Boolean,
    glassOpacity: Float,
    refractionStrength: Float,
    options: LiquidGlassOptions,
    timeSeconds: Float,
    tiltAngleRad: Float? = null,
    touchPos: Offset = Offset.Zero,
    touchStrength: Float = 0f
) {
    val activeAngle = tiltAngleRad ?: options.reflectionAngleRad

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && options.enabled) {
        val shader = remember { LiquidGlassEngine.createSurfaceShader() }
        Canvas(modifier = modifier.fillMaxSize()) {
            if (size.width <= 1f || size.height <= 1f) return@Canvas
            val radiusPx = cornerRadiusDp.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
            shader.setFloatUniform("uSize", size.width, size.height)
            shader.setFloatUniform("uRadius", radiusPx)
            shader.setFloatUniform("uTime", if (options.performanceMode) 0f else timeSeconds)
            shader.setFloatUniform("uRefraction", refractionStrength.coerceIn(0f, 1.8f))
            shader.setFloatUniform("uReflectionAngle", activeAngle)
            shader.setFloatUniform("uReflectionFalloff", options.reflectionFalloff.coerceIn(1.0f, 4.5f))
            shader.setFloatUniform("uGlassOpacity", glassOpacity.coerceIn(if (isDark) 0.82f else 0.78f, 1f))
            shader.setFloatUniform("uIsDark", if (isDark) 1f else 0f)
            shader.setFloatUniform("uEnableDirectional", if (options.directionalReflection) 1f else 0f)
            shader.setFloatUniform("uEnableAmbient", if (options.ambientReflection) 1f else 0f)
            shader.setFloatUniform("uEnablePrism", if (options.prismDispersion) 1f else 0f)
            shader.setFloatUniform("uEnableCaustic", if (options.causticSweep && !options.performanceMode) 1f else 0f)
            shader.setFloatUniform("uTouchPos", if (touchPos == Offset.Zero) size.width * 0.5f else touchPos.x, if (touchPos == Offset.Zero) size.height * 0.5f else touchPos.y)
            shader.setFloatUniform("uTouchStrength", if (options.tapRipple) touchStrength.coerceIn(0f, 1f) else 0f)
            shader.setColorUniform("uTintColor", android.graphics.Color.valueOf(tintColor.red, tintColor.green, tintColor.blue, tintColor.alpha))
            shader.setColorUniform("uAccentColor", android.graphics.Color.valueOf(accentColor.red, accentColor.green, accentColor.blue, accentColor.alpha))
            drawRect(brush = ShaderBrush(shader))
        }
    } else {
        Canvas(modifier = modifier.fillMaxSize()) {
            val r = cornerRadiusDp.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
            val cr = CornerRadius(r, r)
            drawRoundRect(color = tintColor.copy(alpha = glassOpacity.coerceIn(if (isDark) 0.86f else 0.82f, 0.99f)), cornerRadius = cr)
            drawRoundRect(
                brush = Brush.verticalGradient(0f to Color.White.copy(alpha = if (isDark) 0.16f else 0.45f), 0.35f to Color.Transparent),
                cornerRadius = cr
            )
            drawRoundRect(color = Color.White.copy(alpha = if (isDark) 0.24f else 0.65f), cornerRadius = cr, style = Stroke(width = 0.8.dp.toPx()))
        }
    }
}
