package com.glisse.liquid;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Build;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.IdentityHashMap;
import java.util.Map;

/** Modal overlay in the same render tree as its backdrop. Call show after scene layout. */
public final class GlassDialog extends FrameLayout {
    private final GlassView panel;
    private final ScrollView scroll;
    private int blurLevel;
    private final View dim;
    private final TextView title, message;
    private final Button positive, negative;
    private final Path drop = new Path();
    private final Matrix transform = new Matrix();
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<View, Integer> accessibility = new IdentityHashMap<>();
    private ValueAnimator animator;
    private View previousFocus;
    private Runnable unregister, afterClose;
    private boolean closing;
    private float progress, radius, halfSpan;

    public GlassDialog(Context context) {
        super(context);
        setFocusableInTouchMode(true);
        setClickable(true);
        setOnClickListener(v -> dismiss());
        dim = new View(context);
        dim.setBackgroundColor(0x58020A18);
        addView(dim, -1, -1);
        panel = new GlassView(context);
        panel.setClickable(true);
        addView(panel, new LayoutParams(-2, -2, Gravity.CENTER));
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(26), dp(18), dp(18));
        scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(content, -1, -2);
        panel.addView(scroll, -1, -2);

        title = label(21);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(title, -1, -2);
        message = label(15);
        message.setPadding(dp(5), dp(9), dp(5), dp(24));
        message.setLineSpacing(dp(2), 1f);
        content.addView(message, -1, -2);
        LinearLayout actions = new LinearLayout(context);
        content.addView(actions, -1, -2);
        negative = action();
        positive = action();
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -2, 1);
        left.setMarginEnd(dp(10));
        actions.addView(negative, left);
        actions.addView(positive, new LinearLayout.LayoutParams(0, -2, 1));
        setNegativeButton(context.getText(android.R.string.cancel), null);
        setPositiveButton(context.getText(android.R.string.ok), null);
    }

    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private TextView label(int size) {
        TextView text = new TextView(getContext());
        text.setGravity(Gravity.CENTER);
        text.setTextSize(size);
        return text;
    }

    private Button action() {
        Button b = new Button(getContext());
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(48));
        b.setMinimumHeight(dp(48));
        b.setPadding(dp(6), dp(6), dp(6), dp(6));
        return b;
    }

    private void colors(Button b, int fill, int ink) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(28));
        shape.setColor(fill);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), shape, null));
        b.setTextColor(ink);
    }

    void applyPreset(GlassConfig.Preset p) {
        configured = true;
        panel.setStyle(p.style);
        radius = p.style.cornerRadiusDp;
        title.setTextColor(p.ink);
        message.setTextColor(p.ink);
        colors(negative, p.track, p.ink);
        colors(positive, p.accent, p.fill);
    }

    public void setTitle(CharSequence text) {
        title.setText(text);
        if (Build.VERSION.SDK_INT >= 28) setAccessibilityPaneTitle(text);
    }
    public void setMessage(CharSequence text) { message.setText(text); }
    public void setPositiveButton(CharSequence text, Runnable action) {
        positive.setText(text);
        positive.setOnClickListener(v -> close(action));
    }
    public void setNegativeButton(CharSequence text, Runnable action) {
        negative.setText(text);
        negative.setOnClickListener(v -> close(action));
    }

    /** Kept for callers of the original button-based API. */
    @Deprecated
    public void show(GlassScene scene, View trigger) {
        show(scene);
    }

    public void show(GlassScene scene) {
        if (getParent() != null) return;
        if (!scene.isAttachedToWindow()) throw new IllegalStateException("Attach GlassScene before show");
        if (!configured)
            GlassConfig.load(getContext()).apply(this, GlassConfig.Material.REGULAR);
        previousFocus = scene.findFocus();
        closing = false;
        progress = 0;
        dim.setAlpha(0);
        panel.setAlpha(0);
        for (int i = 0; i < scene.getChildCount(); i++) {
            View child = scene.getChildAt(i);
            accessibility.put(child, child.getImportantForAccessibility());
            child.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        scene.addView(this, new LayoutParams(-1, -1));
        requestFocus();
        if (Build.VERSION.SDK_INT >= 33) unregister = Back.register(this);
    }

    private boolean configured;

    @Override protected void onMeasure(int w, int h) {
        LayoutParams lp = (LayoutParams) panel.getLayoutParams();
        lp.width = Math.max(1, Math.min(dp(330), MeasureSpec.getSize(w) - dp(44)));
        lp.topMargin = lp.bottomMargin = dp(32);
        super.onMeasure(w, h);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (!closing && progress == 0 && animator == null) {
            render(0);
            play(true);
        }
    }

    private static float smooth(float start, float end, float t) {
        float u = Math.max(0f, Math.min(1f, (t - start) / (end - start)));
        return u * u * (3f - 2f * u);
    }

    private void render(float t) {
        progress = t;
        if (Build.VERSION.SDK_INT >= 31 && isHardwareAccelerated()) {
            // Keep the glass and its moving edge sharp. Remove the extra layer before settling.
            int level = Math.round(ContentBlur.STEPS * (1f - smooth(0.18f, 0.78f, t)));
            if (level != blurLevel) {
                ContentBlur.apply(scroll, level);
                blurLevel = level;
            }
        }
        // Pin the growing contour to the physical right edge until the final release.
        float halfW = panel.getWidth() * 0.5f;
        float seed = dp(19) + dp(31) * smooth(0, 0.36f, t);
        float expand = smooth(0.20f, 0.74f, t);
        halfSpan = Math.min(halfW, seed + (halfW - seed) * expand);
        float contact = 1.02f - 1.93f * smooth(0, 0.36f, t);
        float release = smooth(0.45f, 0.76f, t);
        // Let the first impact overshoot, then damp the return independently.
        float settle = Math.max(0f, (t - 0.60f) / 0.40f);
        float rebound = (float) Math.sin(settle * Math.PI * 2)
                * smooth(0f, 0.16f, settle) * (1f - smooth(0.24f, 1f, settle));
        float x = (getWidth() * 0.5f + halfSpan * contact) * (1 - release)
                - dp(14) * rebound;
        if (x != panel.getTranslationX()) {
            panel.setTranslationX(x);
            // Only the moving drop needs a new sample position. Keep the optical radius fixed.
            panel.invalidate();
        }
        dim.setAlpha(smooth(0f, 0.72f, t));
        panel.setAlpha(smooth(0f, 0.12f, t));
        panel.setScaleX(1f - 0.082f * rebound);
        panel.setScaleY(1f + 0.068f * rebound);
        invalidate();
    }

    // Slide the four extrema around a soft oval. Adjacent arcs share tangent
    // directions, including when the straight sections grow out of the oval.
    private void outline(float t) {
        float halfH = panel.getHeight() * 0.5f;
        float size = dp(17) + dp(26) * smooth(0, 0.38f, t);
        float rise = smooth(0.29f, 0.73f, t);
        float liquid = 1f - smooth(0.42f, 0.74f, t);
        float phase = t * 11f;
        float squeeze = 0.085f * liquid * (float) Math.cos(phase);
        float w = halfSpan;
        float h = Math.min(halfH, size * (1 - squeeze) * (1 - rise) + halfH * rise);
        float settle = smooth(0.43f, 0.77f, t);
        float corner = Math.min(dp(radius), Math.min(w, h));
        float rx = w + (corner - w) * settle;
        float ry = h + (corner - h) * settle;
        float top = rx * liquid * 0.22f * (float) Math.sin(phase);
        float bottom = rx * liquid * 0.17f * (float) Math.cos(phase + 0.6f);
        float left = ry * liquid * 0.18f * (float) Math.sin(phase + 1.3f);
        float right = ry * liquid * 0.2f * (float) Math.cos(phase - 1.2f);
        float k = 0.552285f;
        float x = w - rx, y = h - ry;
        drop.rewind();
        drop.moveTo(x + top, -h);
        drop.cubicTo(x + top + k * (rx - top), -h, w, right - y - k * (ry + right), w, right - y);
        drop.lineTo(w, right + y);
        drop.cubicTo(w, right + y + k * (ry - right), x + bottom + k * (rx - bottom), h, x + bottom, h);
        drop.lineTo(bottom - x, h);
        drop.cubicTo(bottom - x - k * (rx + bottom), h, -w, left + y + k * (ry - left), -w, left + y);
        drop.lineTo(-w, left - y);
        drop.cubicTo(-w, left - y - k * (ry + left), top - x - k * (rx + top), -h, top - x, -h);
        drop.close();
        transform.setScale(panel.getScaleX(), panel.getScaleY());
        transform.postTranslate(panel.getX() + panel.getWidth() * 0.5f, panel.getY() + halfH);
        drop.transform(transform);
    }

    @Override protected boolean drawChild(Canvas canvas, View child, long time) {
        if (child != panel || progress >= 0.77f) return super.drawChild(canvas, child, time);
        outline(progress);
        int save = canvas.save();
        canvas.clipPath(drop);
        boolean more = super.drawChild(canvas, child, time);
        canvas.restoreToCount(save);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(dp(1));
        edge.setColor(0xFFFFFFFF);
        edge.setAlpha(Math.round(120 * panel.getAlpha() * (1 - smooth(0.52f, 0.77f, progress))));
        canvas.drawPath(drop, edge);
        return more;
    }

    private void play(boolean opening) {
        stop();
        ValueAnimator a = ValueAnimator.ofFloat(progress, opening ? 1f : 0f);
        animator = a;
        a.setDuration(opening ? 430 : Math.round(290 * progress));
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(animation -> render((float) animation.getAnimatedValue()));
        a.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                animator = null;
                if (!opening && getParent() instanceof GlassScene) {
                    Runnable callback = afterClose;
                    ((GlassScene) getParent()).removeView(GlassDialog.this);
                    if (callback != null) callback.run();
                }
            }
        });
        a.start();
    }

    private void stop() {
        if (animator == null) return;
        animator.removeAllListeners();
        animator.cancel();
        animator = null;
    }

    public void dismiss() { close(null); }

    private void close(Runnable action) {
        if (closing || getParent() == null) return;
        closing = true;
        afterClose = action;
        play(false);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK || event.getKeyCode() == KeyEvent.KEYCODE_ESCAPE) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) dismiss();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override protected void onDetachedFromWindow() {
        stop();
        if (Build.VERSION.SDK_INT >= 31 && blurLevel != 0) {
            ContentBlur.apply(scroll, 0);
            blurLevel = 0;
        }
        if (unregister != null) unregister.run();
        unregister = afterClose = null;
        for (Map.Entry<View, Integer> e : accessibility.entrySet())
            e.getKey().setImportantForAccessibility(e.getValue());
        accessibility.clear();
        if (previousFocus != null && previousFocus.isAttachedToWindow()) previousFocus.requestFocus();
        previousFocus = null;
        super.onDetachedFromWindow();
    }

    // Immutable effects are shared across dialogs on the UI thread, without retaining views.
    @android.annotation.TargetApi(31)
    private static final class ContentBlur {
        static final int STEPS = 12;
        private static final RenderEffect[] effects = new RenderEffect[STEPS + 1];
        private static float density;

        static void apply(View target, int level) {
            float scale = target.getResources().getDisplayMetrics().density;
            if (density != scale) {
                java.util.Arrays.fill(effects, null);
                density = scale;
            }
            if (level > 0 && effects[level] == null) {
                float radius = Math.min(16f, 4.5f * scale) * level / STEPS;
                effects[level] = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP);
            }
            target.setRenderEffect(effects[level]);
        }
    }

    @android.annotation.TargetApi(33)
    private static final class Back {
        static Runnable register(GlassDialog dialog) {
            android.window.OnBackInvokedDispatcher dispatcher = dialog.findOnBackInvokedDispatcher();
            if (dispatcher == null) return null;
            android.window.OnBackInvokedCallback callback = dialog::dismiss;
            dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback);
            return () -> dispatcher.unregisterOnBackInvokedCallback(callback);
        }
    }
}
