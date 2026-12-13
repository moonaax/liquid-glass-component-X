package com.glisse.liquid;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.view.View;

/**
 * Draws one piece of glass: the frost, the bend, the tint, the rim's light.
 *
 * <p>Where the platform has {@code RuntimeShader} (API 33) the bend is a
 * fragment shader. Older systems retain frost, tint and highlights.</p>
 */
public final class GlassPainter {

    private static final float RIM_WIDTH_DP = 1.22f;
    private static final float EDGE_WIDTH_DP = 0.5f;

    private final View host;

    private GlassUnderlay underlay;
    private GpuBackdrop gpu;
    private GpuBackdrop.Source input;
    private View inputOrigin;
    private final Rect originRect = new Rect();

    void setInput(GpuBackdrop.Source value) {
        setInput(value, null);
    }

    void setInput(GpuBackdrop.Source value, View origin) {
        if (input == value && inputOrigin == origin) return;
        inputOrigin = origin;
        input = value;
        host.invalidate();
    }
    private boolean resizing;
    private boolean hostLens;

    void setResizing(boolean value) {
        if (resizing == value) return;
        resizing = value;
        host.invalidate();
    }

    private Bitmap backdrop;
    private boolean shared;
    private BitmapShader contentShader;
    private RuntimeShader shader;
    private boolean shaderBroken;
    private float backdropPad;
    private float backdropScale;
    private float backdropDepth;
    private float backdropReach;
    private int backdropVersion = -1;
    private int backdropUnderlayVersion = -1;
    private int backdropStyleKey;
    private int backdropWidth;
    private int backdropHeight;
    private int backdropLeft;
    private int backdropTop;
    private final int[] location = new int[2];
    private final android.graphics.Rect hostRect = new android.graphics.Rect();

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint meshPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final RectF bounds = new RectF();
    private final float[] normal = new float[3];

    private int pathWidth, pathHeight;
    private float pathRadius, smoothing;
    private Shader smoothRim;
    private Bitmap shadow;
    private int shadowKey;

    public GlassPainter(View host) {
        this.host = host;
    }

    /** What lies under the glass in its own space, such as a switch's track. */
    public void setUnderlay(GlassUnderlay underlay) {
        this.underlay = underlay;
        invalidate();
    }

    public void invalidate() {
        backdropVersion = -1;
        host.invalidate();
    }

    /** Draws the glass over the host's whole bounds. */
    public void draw(Canvas canvas, GlassStyle style) {
        if (GlassScene.isCapturing()) return;
        final int w = host.getWidth();
        final int h = host.getHeight();
        if (w <= 0 || h <= 0) return;

        final float density = host.getResources().getDisplayMetrics().density;
        final GlassPalette palette = GlassPalette.of(host.getContext());

        final float radius = style.capsule
                ? Math.min(w, h) / 2f
                : Math.min(style.cornerRadiusDp * density, Math.min(w, h) / 2f);

        GlassScene scene = findScene(host);
        GpuBackdrop.Source source = scene != null && canvas.isHardwareAccelerated()
                ? LayerStack.inputFor(host, scene) : null;
        if (source != null && input != null) source = input;
        if (source == null) {
            ensureBackdrop(w, h, style, palette, density, radius);
            if (backdrop == null) return;
        }

        final float blurDp = style.blurDp >= 0 ? style.blurDp : defaultBlur(style, palette);
        final float saturate = style.saturate >= 0 ? style.saturate
                : (style.rim == GlassStyle.Rim.FIELD ? palette.fieldSaturate : palette.saturate);
        final float gain = style.gain >= 0 ? style.gain
                : (style.rim == GlassStyle.Rim.FIELD ? palette.fieldGain : palette.gain);
        final float shine = style.shine >= 0 ? style.shine
                : (style.rim == GlassStyle.Rim.FIELD ? palette.fieldShine : palette.shine);

        final int glassColor = glassColor(style, palette);
        final float blurRadius = blurDp * density * backdropScale;

        bounds.set(0, 0, w, h);
        float amount = style.capsule ? ContinuousCorners.capsuleFit(w, h, style.cornerSmoothing)
                : ContinuousCorners.fit(w, h, radius, style.cornerSmoothing);
        if (w != pathWidth || h != pathHeight || radius != pathRadius || amount != smoothing) {
            pathWidth = w;
            pathHeight = h;
            pathRadius = radius;
            smoothing = amount;
            if (style.capsule) ContinuousCorners.capsule(path, w, h, amount);
            else ContinuousCorners.build(path, w, h, radius, amount);
            smoothRim = null;
        }

        final boolean layered = style.alpha < 0.999f;
        if (layered) {
            canvas.saveLayerAlpha(bounds, Math.round(255 * style.alpha));
        } else {
            canvas.save();
        }

        if (!resizing && style.dropShadow && palette.drop != 0) {
            drawShadow(canvas, w, h, radius, density, palette.drop);
        }

        canvas.clipPath(path);

        if (source != null) {
            if (gpu == null) gpu = new GpuBackdrop();
            scene.hostRect(host, hostRect);
            if (inputOrigin != null) {
                scene.hostRect(inputOrigin, originRect);
                hostRect.offset(-originRect.left, -originRect.top);
            }
            gpu.draw(canvas, source, hostRect, w, h, radius, style, density, blurDp * density,
                    saturate, gain, underlay);
        } else {
            hostLens = style.convexLens;
            drawBentBackdrop(canvas, w, h, radius, backdropDepth, backdropReach, style.dispersion,
                    saturate, gain, blurRadius);
        }

        paint.reset();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(glassColor);
        canvas.drawPath(path, paint);

        if (style.tintColor != 0) {
            final int tinted = tintColor(style);
            paint.reset();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(tinted);
            canvas.drawPath(path, paint);
        }

        // The rim's light, over the frost.
        if (resizing) {
            // Avoid generating a full bitmap for every transient width.
            paint.reset();
            paint.setAntiAlias(true);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(density);
            paint.setColor(0x50FFFFFF);
            canvas.drawPath(path, paint);
        } else {
            if (smoothing > 0) {
                if (smoothRim == null) smoothRim = new android.graphics.LinearGradient(0, 0, 0, h,
                        0xDDFFFFFF, 0x40FFFFFF, Shader.TileMode.CLAMP);
                paint.reset();
                paint.setAntiAlias(true);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * density);
                paint.setShader(smoothRim);
                paint.setAlpha(Math.round(255 * Math.min(1f, shine)));
                canvas.drawPath(path, paint);
            } else {
                drawRim(canvas, w, h, radius, shine, palette, density, style.rim == GlassStyle.Rim.FIELD);
            }
        }

        if (style.highlight > 0) {
            drawHighlight(canvas, w, h, style, density);
        }

        if (layered) {
            canvas.restore();
        } else {
            canvas.restore();
        }
    }

    private void ensureBackdrop(int w, int h, GlassStyle style, GlassPalette palette,
                                float density, float radius) {
        final GlassScene scene = findScene(host);
        if (scene == null) return;

        final float blurDp = style.blurDp >= 0 ? style.blurDp : defaultBlur(style, palette);
        float depth = Math.min(style.depthShare * Math.min(w, h), style.maxDepthDp * density);
        if (depth < 0) depth = 0;
        final float reach = 2f * depth * style.bend;
        final float pad = reach + blurDp * density * 2f + 6f * density;
        final float blurPx = blurDp * density;
        // Keep clear surfaces sharp. Frost removes detail above the blur frequency.
        final float scale = blurPx < 4f ? GlassScene.CAPTURE_SCALE
                : Math.max(0.0625f, Math.min(0.25f, 2f / blurPx));

        final int styleKey = style.key() ^ Math.round(blurDp * 100f);
        final int underlayVersion = underlay != null ? underlay.underlayVersion() : 0;
        final int version = scene.snapshotVersion();
        scene.hostRect(host, hostRect);

        if (backdrop != null
                && backdropVersion == version
                && backdropUnderlayVersion == underlayVersion
                && backdropStyleKey == styleKey
                && backdropWidth == w
                && backdropHeight == h
                && backdropLeft == hostRect.left
                && backdropTop == hostRect.top) {
            return;
        }

        final int blurRadius = Math.round(blurDp * density * scale);
        final Bitmap layer = underlay == null ? scene.sharedLayer(scale, blurRadius) : null;
        final Bitmap fresh = layer != null ? layer : scene.snapshot(host, pad, scale);
        if (underlay != null) {
            final Canvas canvas = new Canvas(fresh);
            canvas.scale(scale, scale);
            canvas.translate(pad, pad);
            underlay.drawUnderlay(canvas, w, h);
        }
        if (layer == null) GlassBlur.blur(fresh, blurRadius);

        if (backdrop != fresh) {
            if (backdrop != null && !shared) backdrop.recycle();
            contentShader = null;
        }
        shared = layer != null;
        backdrop = fresh;
        backdropPad = pad;
        backdropScale = scale;
        backdropDepth = depth;
        backdropReach = reach;
        backdropVersion = scene.snapshotVersion();
        backdropUnderlayVersion = underlayVersion;
        backdropStyleKey = styleKey;
        backdropWidth = w;
        backdropHeight = h;
        backdropLeft = hostRect.left;
        backdropTop = hostRect.top;
    }

    private void drawBentBackdrop(Canvas canvas, int w, int h, float radius,
                                  float depth, float reach, float dispersion,
                                  float saturate, float gain, float blurRadius) {
        if (GlassShader.SUPPORTED && !shaderBroken) {
            if (shader == null) {
                shader = GlassShader.create();
                if (shader == null) shaderBroken = true;
            }
            if (shader != null && drawWithShader(canvas, w, h, radius, depth, reach,
                    dispersion, saturate, gain)) {
                return;
            }
            shaderBroken = true;
        }
        drawWithMesh(canvas, w, h, radius, depth, reach, blurRadius);
    }

    private boolean drawWithShader(Canvas canvas, int w, int h, float radius,
                                   float depth, float reach, float dispersion,
                                   float saturate, float gain) {
        try {
            if (android.os.Build.VERSION.SDK_INT < 33) return false;
            if (contentShader == null) {
                contentShader = new BitmapShader(backdrop,
                        Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                contentShader.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
            }
            shader.setFloatUniform("uPad", shared ? backdropLeft : backdropPad,
                    shared ? backdropTop : backdropPad);
            shader.setFloatUniform("uScale", backdropScale);
            shader.setFloatUniform("uOrigin", 0f);
            shader.setFloatUniform("uLens", hostLens ? 1f : 0f);

            shader.setInputShader("uContent", contentShader);
            shader.setFloatUniform("uSize", (float) w, (float) h);
            shader.setFloatUniform("uRadius", radius);
            shader.setFloatUniform("uDepth", depth);
            shader.setFloatUniform("uBend", reach);
            shader.setFloatUniform("uSplit", dispersion);
            shader.setFloatUniform("uSaturation", saturate);
            shader.setFloatUniform("uGain", gain);
            shader.setFloatUniform("uTint", 0f, 0f, 0f, 0f);

            paint.reset();
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(shader);
            canvas.drawPath(path, paint);
            paint.setShader(null);
            return true;
        } catch (RuntimeException e) {
            paint.setShader(null);
            return false;
        }
    }

    /**
     * The fallback: the frost, tint and rim, without the bend. The bend needs
     * a fragment shader (API 33); without one the glass stays honest rather
     * than warp through a mesh, which Skia draws with seams.
     */
    private void drawWithMesh(Canvas canvas, int w, int h, float radius,
                              float depth, float reach, float blurRadius) {
        final RectF dst = shared ? new RectF(-backdropLeft, -backdropTop,
                backdrop.getWidth() / backdropScale - backdropLeft,
                backdrop.getHeight() / backdropScale - backdropTop)
                : new RectF(-backdropPad, -backdropPad,
                w + backdropPad, h + backdropPad);
        meshPaint.setAlpha(255);
        canvas.drawBitmap(backdrop, null, dst, meshPaint);
    }

    /** glisse's bezel curve: how far the rim bends, from 1 at its edge to 0 inside. */
    private static float bezel(float t) {
        final float x = Math.max(0.004f, Math.min(1f, t));
        final float one = 1f - x;
        final float three = one * one * one;
        final float surface = (float) Math.pow(1f - one * three, 0.25);
        final float incident = (float) Math.atan(three / (surface * surface * surface));
        final float refracted = (float) Math.asin(Math.sin(incident) / 1.5);
        return (float) Math.tan(incident - refracted) * (0.6f + surface) / 0.9852085f;
    }

    private void drawRim(Canvas canvas, int w, int h, float radius, float shine,
                         GlassPalette palette, float density, boolean along) {
        // Glass proper lights its rim diagonally (glisse's rimMap); a field is
        // lit along its top and bottom (alongRimMap).
        final float rimWidth = RIM_WIDTH_DP * density;
        final float edgeWidth = EDGE_WIDTH_DP * density;
        final float supersample = (long) w * h > 64_000L ? 1f : 2f;

        final Bitmap rim = GlassRim.of(w, h, radius, shine, palette.edge,
                rimWidth, edgeWidth, supersample, along);
        rimPaint.setAlpha(255);
        canvas.drawBitmap(rim, null, bounds, rimPaint);
    }

    private void drawShadow(Canvas canvas, int w, int h, float radius,
                            float density, int color) {
        final int key = (((w * 31 + h) * 31 + Float.floatToIntBits(radius)) * 31 + color) * 31
                + Float.floatToIntBits(smoothing);
        if (shadow == null || shadowKey != key) {
            if (shadow != null) shadow.recycle();
            shadow = makeShadow(w, h, path, density, color);
            shadowKey = key;
        }
        final float s = 0.5f;
        final int margin = Math.round(6f * density * s);
        final Rect src = new Rect(0, 0, shadow.getWidth(), shadow.getHeight());
        final RectF dst = new RectF(-margin / s, -margin / s + density,
                w + margin / s, h + margin / s + density);
        rimPaint.setAlpha(255);
        canvas.drawBitmap(shadow, src, dst, rimPaint);
    }

    private static Bitmap makeShadow(int w, int h, Path shape, float density, int color) {
        final float s = 0.5f;
        final int margin = Math.round(6f * density * s);
        final int bw = Math.max(1, Math.round(w * s) + 2 * margin);
        final int bh = Math.max(1, Math.round(h * s) + 2 * margin);
        final Bitmap bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        canvas.scale(s, s);
        canvas.translate(margin / s, margin / s);
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        canvas.drawPath(shape, paint);
        GlassBlur.blur(bitmap, Math.max(1, Math.round(1.5f * density * s * 2f)));
        return bitmap;
    }

    private void drawHighlight(Canvas canvas, int w, int h, GlassStyle style, float density) {
        final float x = style.highlightX <= 0 ? w / 2f : style.highlightX;
        final float y = style.highlightY <= 0 ? h / 2f : style.highlightY;
        final float reach = 180f * density;
        paint.reset();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(x, y, reach,
                new int[]{0x33FFFFFF, 0x12FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        paint.setAlpha(Math.round(255 * style.highlight));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }

    private static float defaultBlur(GlassStyle style, GlassPalette palette) {
        if (style.variant == GlassStyle.Variant.CLEAR) return 0.5f;
        if (style.rim == GlassStyle.Rim.FIELD) return 3f;
        return palette.blurDp;
    }

    private static int glassColor(GlassStyle style, GlassPalette palette) {
        if (style.convexLens) return 0;
        if (style.color != 0) return style.color;
        if (style.variant == GlassStyle.Variant.CLEAR) return palette.glassClear;
        if (style.rim == GlassStyle.Rim.FIELD) return palette.fieldGlass;
        return palette.glass;
    }

    private static int tintColor(GlassStyle style) {
        final int alpha = Math.round(255 * (style.variant == GlassStyle.Variant.CLEAR ? 0.70f : 0.86f));
        return (alpha << 24) | (style.tintColor & 0x00FFFFFF);
    }

    static GlassScene findScene(View view) {
        android.view.ViewParent parent = view.getParent();
        while (parent != null) {
            if (parent instanceof GlassScene) return (GlassScene) parent;
            parent = parent.getParent();
        }
        return null;
    }
}
