package com.glisse.liquid;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;


/**
 * Live hardware scenes retain earlier children as inputs for later glass.
 * The software fallback captures a glass-free snapshot to avoid feedback.
 *
 * <pre>
 * &lt;com.glisse.liquid.GlassScene ...&gt;
 *     &lt;ImageView android:src="@drawable/wallpaper" .../&gt;
 *     &lt;com.glisse.liquid.GlassView .../&gt;
 * &lt;/com.glisse.liquid.GlassScene&gt;
 * </pre>
 */
public class GlassScene extends FrameLayout {

    /** How much of the scene's pixels the backdrop keeps. The frost hides the rest. */
    public static final float CAPTURE_SCALE = 0.5f;

    private static boolean sCapturing;

    private Bitmap content;
    private Canvas contentCanvas;
    private int contentWidth;
    private int contentHeight;
    private int version;
    private boolean dirty = true;
    // Scrolling can move cached display lists without redrawing the scene.
    private View foregroundStart;
    private View liveBackground;
    private GpuBackdrop.Source source;
    final LayerStack stack = new LayerStack(this, super::drawChild);

    /** Retained for compatibility. Live scenes now composite all direct children in draw order. */
    @Deprecated
    public void setTabBackdrop(View content, GlassTabBar bar) {
        if (liveBackground == null || indexOfChild(content) <= 0 || indexOfChild(bar) <= indexOfChild(content)) {
            throw new IllegalArgumentException("Expected background, page and tab bar in drawing order");
        }
    }

    private final android.util.LruCache<Long, Bitmap> layers = new android.util.LruCache<>(3);
    private final ViewTreeObserver.OnScrollChangedListener scrollListener = () -> {
        if (source != null) invalidateSurfaces(this);
        else if (foregroundStart == null) refresh();
        else invalidateSurfaces(foregroundStart);
    };

    /** Opt in to a fixed backdrop. Only siblings before this direct child are sampled.
     * Pass null to resume dynamic capture, or call refresh() after changing the backdrop. */
    public void setFixedBackdropBefore(View foreground) {
        if (foreground != null && foreground.getParent() != this) {
            throw new IllegalArgumentException("Expected a direct child of GlassScene");
        }
        liveBackground = null;
        source = null;
        stack.clear();
        foregroundStart = foreground;
        invalidateSurfaces(this);
        refresh();
    }

    /** The first child contains the live, glass-free background, including its scrim. */
    public void setLiveBackground(View background) {
        if (background == null || background != getChildAt(0)) {
            throw new IllegalArgumentException("Expected the first child of GlassScene");
        }
        foregroundStart = null;
        liveBackground = background;
        layers.evictAll();
        source = null;
        stack.clear();
        invalidateSurfaces(this);
        refresh();
    }

    GpuBackdrop.Source liveSource() {
        return source;
    }

    @Override
    protected boolean drawChild(Canvas canvas, View child, long time) {
        if (child != liveBackground || sCapturing || !canvas.isHardwareAccelerated()
                || Build.VERSION.SDK_INT < 31) return stack.draw(canvas, child, time);
        Canvas recording = source.begin(getWidth(), getHeight());
        boolean more;
        try {
            more = super.drawChild(recording, child, time);
        } finally {
            source.end();
        }
        source.draw(canvas);
        return more;
    }

    Bitmap sharedLayer(float scale, int radius) {
        if (foregroundStart == null) return null;
        if (dirty || content == null) capture();
        if (content == null) return null;
        long key = ((long) Float.floatToIntBits(scale) << 32) | (radius & 0xffffffffL);
        Bitmap layer = layers.get(key);
        if (layer == null) {
            int w = Math.max(1, Math.round(getWidth() * scale));
            int h = Math.max(1, Math.round(getHeight() * scale));
            layer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            new Canvas(layer).drawBitmap(content, null, new Rect(0, 0, w, h),
                    new Paint(Paint.FILTER_BITMAP_FLAG));
            GlassBlur.blur(layer, radius);
            layers.put(key, layer);
        }
        return layer;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        dirty = true;
        getViewTreeObserver().addOnScrollChangedListener(scrollListener);
    }

    public GlassScene(Context context) {
        this(context, null);
    }

    public GlassScene(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassScene(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWillNotDraw(false);
    }

    static boolean isCapturing() {
        return sCapturing;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        dirty = true;
    }

    private final float[] sampleCenter = new float[2];

    /** Keep the local lens size, but anchor it to the transformed visual center.
     * The host canvas applies the lift scale when drawing the sampled pixels. */
    public void hostRect(View host, Rect out) {
        final int w = host.getWidth(), h = host.getHeight();
        sampleCenter[0] = w * 0.5f;
        sampleCenter[1] = h * 0.5f;
        View child = host;
        while (child != this) {
            ViewParent parent = child.getParent();
            if (!(parent instanceof View)) throw new IllegalArgumentException("Not a scene descendant");
            View group = (View) parent;
            if (!child.getMatrix().isIdentity()) child.getMatrix().mapPoints(sampleCenter);
            sampleCenter[0] += child.getLeft() - group.getScrollX();
            sampleCenter[1] += child.getTop() - group.getScrollY();
            child = group;
        }
        int left = Math.round(sampleCenter[0] - w * 0.5f);
        int top = Math.round(sampleCenter[1] - h * 0.5f);
        out.set(left, top, left + w, top + h);
    }

    @Override
    public void onDescendantInvalidated(View child, View target) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            super.onDescendantInvalidated(child, target);
        }
        // Anything but glass changed: the snapshot is stale.
        if (!sCapturing && !insideGlass(target)
                && (foregroundStart == null || indexOfChild(child) < indexOfChild(foregroundStart))) {
            dirty = true;
        }
    }

    private static boolean insideGlass(View view) {
        View current = view;
        while (current != null) {
            if (current instanceof GlassSurface) return true;
            final ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
        }
        return false;
    }

    /** Marks the snapshot stale and redraws. */
    public void refresh() {
        dirty = true;
        invalidate();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (liveBackground != null && Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated()) {
            if (source == null) source = new GpuBackdrop.Source();
            if (liveBackground.getParent() != this || liveBackground.getVisibility() != VISIBLE) {
                // A hidden first child will not receive drawChild. Drop its old display list.
                source.begin(getWidth(), getHeight());
                source.end();
            }
            stack.begin(this, canvas, null, null);
            try {
                super.dispatchDraw(canvas);
            } finally {
                stack.end();
            }
            return;
        }
        if (dirty && getWidth() > 0 && getHeight() > 0) {
            capture();
        }
        super.dispatchDraw(canvas);
        // Before API 26 there's no descendant invalidation callback to listen
        // to, so the snapshot is refreshed every frame instead.
        if (foregroundStart == null && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            dirty = true;
        }
    }

    private void ensureBitmap(int width, int height) {
        if (content != null && contentWidth == width && contentHeight == height) return;
        if (content != null) content.recycle();
        content = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        contentCanvas = new Canvas(content);
        contentWidth = width;
        contentHeight = height;
    }

    private void capture() {
        final int width = getWidth();
        final int height = getHeight();
        if (width <= 0 || height <= 0) return;
        final int bw = Math.max(1, Math.round(width * CAPTURE_SCALE));
        final int bh = Math.max(1, Math.round(height * CAPTURE_SCALE));
        ensureBitmap(bw, bh);
        layers.evictAll();

        sCapturing = true;
        try {
            contentCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
            contentCanvas.save();
            contentCanvas.scale(CAPTURE_SCALE, CAPTURE_SCALE);
            contentCanvas.translate(-getScrollX(), -getScrollY());
            if (getBackground() != null) {
                getBackground().setBounds(0, 0, width, height);
                getBackground().draw(contentCanvas);
            }
            final long time = getDrawingTime();
            for (int i = 0; i < getChildCount(); i++) {
                final View child = getChildAt(i);
                if (liveBackground != null && child != liveBackground) break;
                if (child == foregroundStart) break;
                if (child.getVisibility() != VISIBLE) continue;
                drawChild(contentCanvas, child, time);
            }
            contentCanvas.restore();
            // The glass views' display lists still reference the previous
            // snapshot bitmap, so they have to record again with this one.
            invalidateSurfaces(this);
        } catch (RuntimeException e) {
            // A backdrop that can't be drawn shouldn't take the frame down.
            contentCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
        } finally {
            sCapturing = false;
        }
        version++;
        dirty = false;
    }

    private static void invalidateSurfaces(View view) {
        if (view instanceof GlassSurface || view instanceof GlassLayer) {
            view.invalidate();
        }
        if (view instanceof ViewGroup) {
            final ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                invalidateSurfaces(group.getChildAt(i));
            }
        }
    }

    /** The scene's snapshot version, bumped every time the backdrop is recaptured. */
    public int snapshotVersion() {
        return version;
    }

    /**
     * Draws the part of the scene behind {@code host} into a new bitmap,
     * covering the host's bounds inflated by {@code pad} local pixels, at
     * {@code scale} bitmap pixels per host pixel.
     */
    Bitmap snapshot(View host, float pad, float scale) {
        if (dirty || content == null) capture();
        if (content == null) {
            return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        }

        final Rect hostRect = new Rect();
        hostRect(host, hostRect);

        final int outW = Math.max(1, (int) Math.ceil((hostRect.width() + 2 * pad) * scale));
        final int outH = Math.max(1, (int) Math.ceil((hostRect.height() + 2 * pad) * scale));
        final Bitmap out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);

        final Matrix matrix = new Matrix();
        final float k = scale / CAPTURE_SCALE;
        matrix.setScale(k, k);
        matrix.postTranslate(-(hostRect.left - pad) * scale, -(hostRect.top - pad) * scale);

        final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        new Canvas(out).drawBitmap(content, matrix, paint);
        return out;
    }

    @Override
    protected void onDetachedFromWindow() {
        stack.clear();
        source = null;
        layers.evictAll();
        getViewTreeObserver().removeOnScrollChangedListener(scrollListener);
        super.onDetachedFromWindow();
        if (content != null) {
            content.recycle();
            content = null;
            contentCanvas = null;
        }
    }
}
