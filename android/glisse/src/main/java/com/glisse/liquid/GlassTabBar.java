package com.glisse.liquid;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.Choreographer;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Floating tabs. A scrub previews a destination and commits only on release. */
public final class GlassTabBar extends FrameLayout implements GlassSurface {
    public interface Listener { void onSelected(int index, boolean reselected); }

    private final GlassView base, lens;
    private GpuBackdrop.Source material;
    private final LinearLayout row;
    private final Path clip = new Path();
    private final int inset, slop;
    private Listener listener;
    private int selected, preview, ink, accent;
    private float restingBend = 0.72f;
    private float collapse, startX, startY;
    private boolean tracking, dragged, minimized;
    private ValueAnimator shrink;
    private final LiquidMotion motion = new LiquidMotion();
    private final Choreographer.FrameCallback frame = this::stepMotion;
    private long lastFrame;
    private boolean scheduled;
    private int scrollDelta;

    public GlassTabBar(Context c) { this(c, null); }

    public GlassTabBar(Context c, AttributeSet attrs) {
        super(c, attrs);
        inset = dp(5);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setMinimumHeight(dp(64));
        base = new GlassView(c);
        lens = new GlassView(c);
        row = new LinearLayout(c);
        row.setPadding(inset, inset, inset, inset);
        addView(base, new LayoutParams(-1, -1));
        addView(lens, new LayoutParams(1, 1));
        addView(row, new LayoutParams(-1, -1));
        GlassPalette colors = GlassPalette.of(c);
        setMaterial(GlassStyle.capsule(), colors.foreground, colors.fill);
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override protected boolean drawChild(Canvas canvas, android.view.View child, long time) {
        GlassScene scene = child == base ? GlassPainter.findScene(this) : null;
        if (scene == null || !canvas.isHardwareAccelerated() || android.os.Build.VERSION.SDK_INT < 31
                || scene.liveSource() == null) {
            return super.drawChild(canvas, child, time);
        }
        // Record only the finished capsule. The lens and labels must never sample themselves.
        if (material == null) material = new GpuBackdrop.Source();
        Canvas surface = material.begin(getWidth(), getHeight());
        boolean more;
        try {
            more = super.drawChild(surface, child, time);
        } finally {
            material.end();
        }
        material.draw(canvas);
        lens.painter.setInput(material, this);
        return more;
    }

    void applyPresets(GlassConfig.Preset bar, GlassConfig.Preset selection) {
        ink = bar.ink;
        accent = bar.accent;
        base.setStyle(bar.style.capsule(true));
        restingBend = selection.style.bend;
        lens.setStyle(selection.style.capsule(true));
        render();
    }

    public void setMaterial(GlassStyle style, int foreground, int selectedColor) {
        restingBend = 0.72f;
        ink = foreground;
        accent = selectedColor;
        boolean lightInk = android.graphics.Color.red(ink) > 128;
        GlassStyle bar = style.copy().capsule(true);
        boolean clear = bar.variant == GlassStyle.Variant.CLEAR;
        bar.blurDp = clear ? 6f : 10f;
        bar.depthShare = 0.24f;
        bar.bend = 0.82f;
        bar.shine = 0.62f;
        bar.dispersion = 0.10f;
        if (bar.color == 0) bar.color = lightInk ? 0x80111822 : 0x80FFFFFF;
        base.setStyle(bar);
        GlassStyle drop = GlassStyle.clear().capsule(true).blur(0.6f).bend(0.85f)
                .shine(0.74f).color(lightInk ? 0x18FFFFFF : 0x1A005CA8).noShadow();
        drop.depthShare = 0.28f;
        lens.setStyle(drop);
        render();
    }

    public void addTab(int icon, CharSequence title) {
        int index = row.getChildCount();
        LinearLayout item = new LinearLayout(getContext());
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setContentDescription(title);
        item.setFocusable(true);
        ImageView image = new ImageView(getContext());
        image.setImageResource(icon);
        item.addView(image, dp(24), dp(24));
        TextView label = new TextView(getContext());
        label.setText(title);
        label.setTextSize(11);
        label.setSingleLine();
        label.setGravity(Gravity.CENTER);
        label.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        item.addView(label, -1, -2);
        item.setOnClickListener(v -> {
            if (minimized) setMinimized(false);
            else select(index, true);
        });
        row.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
        render();
    }

    public void setListener(Listener l) { listener = l; }
    public int getSelectedIndex() { return selected; }

    public void select(int index, boolean animate) {
        if (index < 0 || index >= row.getChildCount()) throw new IllegalArgumentException("Unknown tab");
        boolean same = selected == index;
        selected = preview = index;
        aim(index, animate);
        if (listener != null) listener.onSelected(index, same);
    }

    private float cell() {
        return Math.max(1f, (getWidth() - 2f * inset) / Math.max(1, row.getChildCount()));
    }

    private int slot(int index) {
        return getLayoutDirection() == LAYOUT_DIRECTION_RTL ? row.getChildCount() - 1 - index : index;
    }

    @Override protected void onMeasure(int w, int h) {
        super.onMeasure(w, h);
        int width = (getMeasuredWidth() - inset * 2) / Math.max(1, row.getChildCount());
        lens.measure(MeasureSpec.makeMeasureSpec(Math.max(1, width), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.max(1, getMeasuredHeight() - 2 * inset), MeasureSpec.EXACTLY));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        render();
    }

    private void render() {
        // Resize the glass itself so its rim and refraction follow the capsule.
        // Clipping the expanded bar alone leaves two straight highlights.
        int side = Math.round(Math.max(0, getWidth() - getHeight()) * collapse / 2f);
        base.painter.setResizing(collapse > 0f && collapse < 1f);
        base.layout(side, 0, getWidth() - side, getHeight());
        float width = cell();
        float position = motion.position();
        float lift = motion.lift();
        float stretch = motion.stretch();
        float speed = Math.min(1f, Math.abs(motion.velocity()) / 12f);
        GlassStyle optics = lens.getStyle();
        float bend = restingBend * (1f + Math.round(8f * lift + 5f * speed) / 18f);
        float highlight = 0.40f * lift + 0.20f * speed;
        if (optics.bend != bend || optics.highlight != highlight) {
            optics.bend = bend;
            optics.highlight = highlight;
            optics.highlightX = width * (0.5f + Math.signum(motion.velocity()) * speed * 0.35f);
            optics.highlightY = inset;
            lens.invalidate();
        }
        float visual = getLayoutDirection() == LAYOUT_DIRECTION_RTL ? row.getChildCount() - 1 - position : position;
        float scaleX = 1f + 0.07f * lift + stretch;
        float scaleY = 1f + 0.13f * lift - 0.46f * stretch;
        float margin = width * (scaleX - 1f) / 2f + dp(1);
        float x = Math.max(margin, Math.min(getWidth() - width - margin, inset + visual * width));
        if (lens.getTranslationX() != x) {
            lens.setTranslationX(x);
            lens.invalidate();
        }
        lens.setTranslationY(inset);
        lens.setScaleX(scaleX);
        lens.setScaleY(scaleY);
        lens.setAlpha((0.86f + lift * 0.14f) * (1f - collapse));
        for (int i = 0; i < row.getChildCount(); i++) {
            LinearLayout item = (LinearLayout) row.getChildAt(i);
            ImageView icon = (ImageView) item.getChildAt(0);
            TextView label = (TextView) item.getChildAt(1);
            boolean active = i == preview;
            int color = active ? accent : ink;
            item.setSelected(i == selected);
            item.setTranslationX(collapse * (getWidth() / 2f - inset - (slot(i) + 0.5f) * width));
            item.setAlpha(i == selected ? 1f : 1f - collapse);
            item.setImportantForAccessibility(minimized && i != selected
                    ? IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : IMPORTANT_FOR_ACCESSIBILITY_YES);
            icon.setTranslationY(collapse * label.getHeight() / 2f);
            if (label.getCurrentTextColor() != color || icon.getColorFilter() == null) {
                icon.setColorFilter(color);
                label.setTextColor(color);
            }
            float zoom = 1f + (active ? lift * 0.14f : 0f);
            icon.setScaleX(zoom);
            icon.setScaleY(zoom);
            label.setAlpha(1f - collapse);
        }
        invalidate();
    }

    private void aim(float target, boolean animate) {
        aim(target, animate, tracking && !minimized);
    }

    private void aim(float target, boolean animate, boolean pressed) {
        motion.aim(target, pressed, dragged);
        if (!animate || !isAttachedToWindow() || (android.os.Build.VERSION.SDK_INT >= 26
                && !ValueAnimator.areAnimatorsEnabled())) {
            stopMotion();
            motion.snap();
            render();
            return;
        }
        if (!scheduled) {
            scheduled = true;
            lastFrame = System.nanoTime();
            Choreographer.getInstance().postFrameCallback(frame);
        }
    }

    private void stepMotion(long now) {
        scheduled = motion.advance((now - lastFrame) * 1e-9f);
        lastFrame = now;
        render();
        if (scheduled) Choreographer.getInstance().postFrameCallback(frame);
    }

    private void stopMotion() {
        if (scheduled) Choreographer.getInstance().removeFrameCallback(frame);
        scheduled = false;
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) { return true; }

    private boolean canCommit(float x, float y) {
        // Once scrubbing, tolerate a finger drifting above or below the capsule.
        // Horizontal overshoot already clamps to the first or last tab.
        if (dragged && !minimized) return y >= -getHeight() && y <= 2f * getHeight();
        return x >= 0 && x <= getWidth() && y >= 0 && y <= getHeight();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled() || row.getChildCount() == 0) return false;
        float x = e.getX(), y = e.getY();
        int last = row.getChildCount() - 1;
        float p = Math.max(0f, Math.min(last, (x - inset) / cell() - 0.5f));
        if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) p = last - p;
        int hit = Math.round(p);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (minimized && Math.abs(x - getWidth() / 2f) > getHeight() / 2f) return false;
                tracking = true;
                dragged = false;
                startX = x;
                startY = y;
                // ScrollView checks vertical slop before dispatching MOVE to its children.
                requestDisallowInterceptTouchEvent(true);
                if (!minimized) {
                    preview = hit;
                    aim(hit, true);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!tracking) return true;
                if (!dragged) {
                    float dx = Math.abs(x - startX), dy = Math.abs(y - startY);
                    if (Math.max(dx, dy) <= slop) return true;
                    if (dy >= dx) {
                        tracking = false;
                        requestDisallowInterceptTouchEvent(false);
                        preview = selected;
                        aim(selected, true);
                        return true;
                    }
                    dragged = true;
                }
                if (!minimized) {
                    if (!canCommit(x, y)) {
                        preview = selected;
                        aim(selected, true, false);
                        return true;
                    }
                    if (preview != hit) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    preview = hit;
                    aim(p, true);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
                if (!tracking) return true;
                tracking = false;
                requestDisallowInterceptTouchEvent(false);
                // A fast flick may cross the threshold only in the final event.
                if (Math.abs(x - startX) > slop) dragged = true;
                if (e.getActionMasked() == MotionEvent.ACTION_UP && canCommit(x, y)) {
                    row.getChildAt(minimized ? selected : hit).performClick();
                } else {
                    preview = selected;
                    aim(selected, true);
                }
                return true;
            default: return true;
        }
    }

    public void onContentScroll(int y, int oldY) {
        if (tracking) return;
        int dy = y - oldY;
        if (dy * scrollDelta < 0) scrollDelta = 0;
        scrollDelta += dy;
        if (y <= 0 || scrollDelta < -dp(12)) setMinimized(false);
        else if (scrollDelta > dp(32)) setMinimized(true);
    }

    public void setMinimized(boolean value) {
        scrollDelta = 0;
        if (minimized == value) return;
        minimized = value;
        if (shrink != null) shrink.cancel();
        shrink = ValueAnimator.ofFloat(collapse, value ? 1f : 0f);
        shrink.setDuration(240);
        shrink.addUpdateListener(a -> { collapse = (float) a.getAnimatedValue(); render(); });
        shrink.start();
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        if (GlassScene.isCapturing()) return;
        float side = Math.max(0, getWidth() - getHeight()) * collapse / 2f;
        float radius = getHeight() / 2f;
        clip.reset();
        clip.addRoundRect(side, 0, getWidth() - side, getHeight(), radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        super.dispatchDraw(canvas);
        canvas.restore();
    }

    @Override protected void onDetachedFromWindow() {
        material = null;
        lens.painter.setInput(null);
        stopMotion();
        if (shrink != null) shrink.cancel();
        tracking = false;
        preview = selected;
        motion.aim(selected, false, false);
        motion.snap();
        collapse = minimized ? 1f : 0f;
        super.onDetachedFromWindow();
    }
}
