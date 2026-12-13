package com.glisse.liquid;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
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
    private final View dim;
    private final TextView title, message;
    private final Button positive, negative;
    private final Path drop = new Path();
    private final Matrix transform = new Matrix();
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<View, Integer> accessibility = new IdentityHashMap<>();
    private ValueAnimator animator;
    private View anchor, previousFocus;
    private Runnable unregister, afterClose;
    private boolean closing;
    private float dx, dy, progress, radius;
    private final int[] location = new int[2];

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
        ScrollView scroll = new ScrollView(context);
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

    public void show(GlassScene scene, View trigger) {
        if (getParent() != null) return;
        if (!scene.isAttachedToWindow()) throw new IllegalStateException("Attach GlassScene before show");
        if (!configured)
            GlassConfig.load(getContext()).apply(this, GlassConfig.Material.REGULAR);
        anchor = trigger;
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
            origin();
            render(0);
            play(true);
        }
    }

    private void origin() {
        dx = 0;
        dy = dp(32);
        if (anchor == null || !anchor.isShown() || anchor.getWidth() == 0) return;
        getLocationInWindow(location);
        int x = location[0] + getWidth() / 2, y = location[1] + getHeight() / 2;
        anchor.getLocationInWindow(location);
        dx = location[0] + anchor.getWidth() * 0.5f - x;
        dy = location[1] + anchor.getHeight() * 0.5f - y;
    }

    private static float smooth(float start, float end, float t) {
        float u = Math.max(0f, Math.min(1f, (t - start) / (end - start)));
        return u * u * (3f - 2f * u);
    }

    private void render(float t) {
        progress = t;
        float travel = smooth(0.04f, 0.48f, t);
        float swing = (float) Math.sin(Math.PI * travel) * dp(9);
        float x = dx * (1f - travel) + (dx > 0 ? -swing : swing);
        float y = dy * (1f - travel);
        if (x != panel.getTranslationX() || y != panel.getTranslationY()) {
            panel.setTranslationX(x);
            panel.setTranslationY(y);
            // Only the moving drop needs a new sample position. Keep the optical radius fixed.
            panel.invalidate();
        }
        dim.setAlpha(smooth(0f, 0.72f, t));
        panel.setAlpha(smooth(0f, 0.12f, t));
        float settle = Math.max(0, (t - 0.65f) / 0.35f);
        float rebound = (float) Math.sin(settle * Math.PI * 2) * (1 - settle);
        panel.setScaleX(1f + 0.044f * rebound);
        panel.setScaleY(1f - 0.029f * rebound);
        invalidate();
    }

    // Slide the four extrema around a soft oval. Adjacent arcs share tangent
    // directions, including when the straight sections grow out of the oval.
    private void outline(float t) {
        float halfW = panel.getWidth() * 0.5f, halfH = panel.getHeight() * 0.5f;
        float size = dp(17) + dp(26) * smooth(0, 0.38f, t);
        float spread = smooth(0.32f, 0.77f, t);
        float rise = smooth(0.29f, 0.73f, t);
        float liquid = 1f - smooth(0.42f, 0.74f, t);
        float phase = t * 11f;
        float squeeze = 0.085f * liquid * (float) Math.cos(phase);
        float w = Math.min(halfW, size * (1 + squeeze) * (1 - spread) + halfW * spread);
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
        transform.setScale(panel.getScaleX() * (dx > 0 ? -1 : 1), panel.getScaleY() * (dy > 0 ? -1 : 1));
        transform.postTranslate(panel.getX() + halfW, panel.getY() + halfH);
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
        a.setDuration(opening ? 560 : Math.round(365 * progress));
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
        if (unregister != null) unregister.run();
        unregister = afterClose = null;
        for (Map.Entry<View, Integer> e : accessibility.entrySet())
            e.getKey().setImportantForAccessibility(e.getValue());
        accessibility.clear();
        if (previousFocus != null && previousFocus.isAttachedToWindow()) previousFocus.requestFocus();
        previousFocus = anchor = null;
        super.onDetachedFromWindow();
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
