package com.glisse.liquid;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;

/** One retained scene display list, sampled by small GPU layers local to each lens. */
@android.annotation.TargetApi(31)
final class GpuBackdrop {
    static final class Source {
        private final RenderNode node = new RenderNode("Glisse background");

        Canvas begin(int w, int h) {
            node.setPosition(0, 0, w, h);
            return node.beginRecording();
        }

        void end() { node.endRecording(); }
        void draw(Canvas canvas) { canvas.drawRenderNode(node); }
    }

    private final RenderNode lens = new RenderNode("Glisse lens");
    private Source previous;
    private int lastX, lastY, lastW, lastH, lastKey, lastUnderlay;
    private GlassUnderlay previousUnderlay;
    private RuntimeShader opticsShader;
    private RenderEffect frost;
    private float frostRadius = -1f;

    void draw(Canvas canvas, Source source, Rect bounds, int w, int h, float radius,
              GlassStyle style, float density, float blur, float saturation, float gain,
              GlassUnderlay underlay) {
        float scale = blur >= 16f ? 0.25f : blur >= 8f ? 0.375f : blur >= 4f ? 0.5f : 1f;
        int pad = (int) Math.ceil(blur * scale * 2f);
        int key = style.key() * 31 + Float.floatToIntBits(density);
        key = key * 31 + Float.floatToIntBits(blur);
        key = key * 31 + Float.floatToIntBits(radius);
        key = key * 31 + Float.floatToIntBits(saturation);
        key = key * 31 + Float.floatToIntBits(gain);
        boolean changed = previous != source || w != lastW || h != lastH || key != lastKey;
        if (changed) {
            lens.setPosition(0, 0, (int) Math.ceil(w * scale) + 2 * pad,
                    (int) Math.ceil(h * scale) + 2 * pad);
            if (frostRadius != blur * scale) {
                frostRadius = blur * scale;
                frost = frostRadius > 0f ? RenderEffect.createBlurEffect(
                        frostRadius, frostRadius, Shader.TileMode.CLAMP) : null;
            }
            RenderEffect effect = frost;
            if (Build.VERSION.SDK_INT >= 33) {
                effect = optics(effect, style, w, h, radius, density, saturation, gain, scale, pad);
            }
            lens.setRenderEffect(effect);
            lastW = w;
            lastH = h;
            lastKey = key;
        }
        int version = underlay == null ? 0 : underlay.underlayVersion();
        if (changed || !lens.hasDisplayList() || lastX != bounds.left || lastY != bounds.top
                || underlay != previousUnderlay || version != lastUnderlay) {
            Canvas c = lens.beginRecording();
            try {
                c.translate(pad, pad);
                c.scale(scale, scale);
                c.save();
                c.translate(-bounds.left, -bounds.top);
                source.draw(c);
                c.restore();
                if (underlay != null) underlay.drawUnderlay(c, w, h);
            } finally {
                lens.endRecording();
            }
            previous = source;
            lastX = bounds.left;
            lastY = bounds.top;
            previousUnderlay = underlay;
            lastUnderlay = version;
        }
        canvas.save();
        canvas.scale(1f / scale, 1f / scale);
        canvas.translate(-pad, -pad);
        canvas.drawRenderNode(lens);
        canvas.restore();
    }

    @android.annotation.TargetApi(33)
    private RenderEffect optics(RenderEffect blur, GlassStyle style, int w, int h,
            float radius, float density, float saturation, float gain, float scale, int pad) {
        if (opticsShader == null) opticsShader = GlassShader.create();
        RuntimeShader shader = opticsShader;
        if (shader == null) return blur;
        float depth = Math.max(0, Math.min(style.depthShare * Math.min(w, h),
                style.maxDepthDp * density)) * scale;
        shader.setFloatUniform("uOrigin", (float) pad);
        shader.setFloatUniform("uLens", style.convexLens ? 1f : 0f);
        shader.setFloatUniform("uPad", (float) pad, (float) pad);
        shader.setFloatUniform("uScale", 1f);
        shader.setFloatUniform("uSize", w * scale, h * scale);
        shader.setFloatUniform("uRadius", radius * scale);
        shader.setFloatUniform("uDepth", depth);
        shader.setFloatUniform("uBend", 2f * depth * style.bend);
        shader.setFloatUniform("uSplit", style.dispersion);
        shader.setFloatUniform("uSaturation", saturation);
        shader.setFloatUniform("uGain", gain);
        shader.setFloatUniform("uTint", 0f, 0f, 0f, 0f);
        RenderEffect refraction = RenderEffect.createRuntimeShaderEffect(shader, "uContent");
        return blur == null ? refraction : RenderEffect.createChainEffect(refraction, blur);
    }
}
