package com.glisse.liquid;

import android.graphics.RuntimeShader;
import android.os.Build;

/**
 * The fragment of AGSL that bends, splits and saturates what is behind a piece
 * of glass, ported from glisse's optic shader ({@code src/internal/optics.ts}).
 *
 * <p>It needs API 33. Below that {@link GlassPainter} warps a mesh instead.</p>
 */
final class GlassShader {

    static final boolean SUPPORTED = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU;

    /** The largest the bend curve comes to, by which glisse normalises it. */
    private static final float BEZEL_MAX = 0.9852085f;

    private static final String SOURCE =
            "uniform shader uContent;\n" +
            "uniform float2 uSize;\n" +
            "uniform float uRadius;\n" +
            "uniform float uDepth;\n" +
            "uniform float uBend;\n" +
            "uniform float uSplit;\n" +
            "uniform float uSaturation;\n" +
            "uniform float uGain;\n" +
            "uniform float4 uTint;\n" +
            "uniform float2 uPad;\n" +
            "uniform float uOrigin;\n" +
            "uniform float uLens;\n" +
            "uniform float uScale;\n" +
            "\n" +
            "vec3 sampleAt(float2 p) {\n" +
            "    return uContent.eval((p + uPad) * uScale).rgb;\n" +
            "}\n" +
            "\n" +
            "float sdRound(float2 p, float2 b, float r) {\n" +
            "    float2 q = abs(p) - b + r;\n" +
            "    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;\n" +
            "}\n" +
            "\n" +
            // glisse's BEZEL table, as the curve it samples: a squircle's
            // surface refracting a ray by Snell's law through glass of index 1.5.
            "float bezelCurve(float t) {\n" +
            "    float x = clamp(t, 0.004, 1.0);\n" +
            "    float one = 1.0 - x;\n" +
            "    float three = one * one * one;\n" +
            "    float surface = pow(1.0 - one * three, 0.25);\n" +
            "    float incident = atan(three / (surface * surface * surface));\n" +
            "    float refracted = asin(sin(incident) / 1.5);\n" +
            "    return (tan(incident - refracted) * (0.6 + surface)) / " + BEZEL_MAX + ";\n" +
            "}\n" +
            "\n" +
            "half4 finishGlass(float3 rgb, float edge) {\n" +
            "    rgb = min(rgb * uGain, 1.0);\n" +
            "    float grey = dot(rgb, float3(0.2126, 0.7152, 0.0722));\n" +
            "    rgb = clamp(mix(float3(grey), rgb, uSaturation), 0.0, 1.0);\n" +
            "    rgb = rgb * (1.0 - uTint.a) + uTint.rgb * uTint.a;\n" +
            "    float cover = clamp(0.5 - edge, 0.0, 1.0);\n" +
            "    return half4(half3(rgb * cover), half(cover));\n" +
            "}\n" +
            "half4 main(float2 p) {\n" +
            "    p -= float2(uOrigin);\n" +
            "    float2 size = uSize;\n" +
            "    float2 from = p - size * 0.5;\n" +
            "    float radius = clamp(uRadius, 0.0, min(size.x, size.y) * 0.5);\n" +
            "    float edge = sdRound(from, size * 0.5, radius);\n" +
            // A convex tab lens samples the resolved material, with no solid fill.
            "    if (uLens > 0.5) {\n" +
            "        float2 axis = clamp(from, -size*0.5+radius, size*0.5-radius);\n" +
            "        float2 n = (from-axis) / max(radius, 1.0);\n" +
            "        float rim = 1.0-smoothstep(0.0, max(1.0,uDepth), -edge);\n" +
            "        float2 uv = p - from*0.13 - n*rim*min(radius*0.72,uBend*0.42);\n" +
            "        float3 glass = sampleAt(uv);\n" +
            "        float light = dot(n, float2(-0.58,-0.815));\n" +
            "        float gloss = pow(max(light,0.0),4.0) + 0.68*pow(max(-light,0.0),5.0);\n" +
            "        glass *= 1.0 - 0.21*rim*(1.0-gloss);\n" +
            "        glass = mix(glass, float3(1.0), clamp(gloss*rim*0.68,0.0,1.0));\n" +
            "        return finishGlass(glass,edge);\n" +
            "    }\n" +
            "    if (edge <= -uDepth || uBend == 0.0) return finishGlass(sampleAt(p), edge);\n" +
            "\n" +
            // The way in from the rim, turned smoothly round each corner.
            "    float turn = clamp(max(radius, uDepth), 0.0, min(size.x, size.y) * 0.5);\n" +
            "    float2 q = abs(from) - size * 0.5 + turn;\n" +
            "    float2 inward;\n" +
            "    if (q.x > 0.0 && q.y > 0.0) {\n" +
            "        inward = normalize(float2(sign(from.x) * q.x, sign(from.y) * q.y));\n" +
            "    } else if (q.x > q.y) {\n" +
            "        inward = float2(sign(from.x), 0.0);\n" +
            "    } else {\n" +
            "        inward = float2(0.0, sign(from.y));\n" +
            "    }\n" +
            "\n" +
            "    float x = clamp(-edge / max(uDepth, 0.001), 0.0, 1.0);\n" +
            "    float pull = uBend * bezelCurve(x);\n" +
            "    float2 base = size * 0.5 + from - inward * pull;\n" +
            "    float2 spread = inward * pull * uSplit;\n" +
            "\n" +
            "    float3 rgb;\n" +
            "    if (dot(spread, spread) < 0.04) {\n" +
            "        rgb = sampleAt(base).rgb;\n" +
            "    } else {\n" +
            // Seven readings along the bend: red weighted to the far end, blue
            // to the near, green between.
            "        float3 a = sampleAt(base + spread).rgb;\n" +
            "        float3 b = sampleAt(base + spread * 0.6667).rgb;\n" +
            "        float3 c = sampleAt(base + spread * 0.3333).rgb;\n" +
            "        float3 d = sampleAt(base).rgb;\n" +
            "        float3 e = sampleAt(base - spread * 0.3333).rgb;\n" +
            "        float3 f = sampleAt(base - spread * 0.6667).rgb;\n" +
            "        float3 g = sampleAt(base - spread).rgb;\n" +
            "        rgb = float3(\n" +
            "            (a.r + b.r * 0.6667 + c.r * 0.3333) * 0.5,\n" +
            "            (b.g * 0.3333 + c.g * 0.6667 + d.g + e.g * 0.6667 + f.g * 0.3333) / 3.0,\n" +
            "            (e.b * 0.3333 + f.b * 0.6667 + g.b) * 0.5\n" +
            "        );\n" +
            "    }\n" +
            "\n" +
            "    return finishGlass(rgb, edge);\n" +
            "}\n";

    private GlassShader() {
    }

    static RuntimeShader create() {
        if (!SUPPORTED) return null;
        try {
            return new RuntimeShader(SOURCE);
        } catch (Throwable e) {
            android.util.Log.e("GlisseShader", "compile failed", e);
            return null;
        }
    }
}
