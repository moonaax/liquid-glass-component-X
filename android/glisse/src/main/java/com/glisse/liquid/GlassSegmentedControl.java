package com.glisse.liquid;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;

import java.util.ArrayList;
import java.util.List;

/** iOS's segmented control: a rounded track with a translucent capsule that slides between the segments. */
public class GlassSegmentedControl extends ViewGroup implements GlassSurface {

    private static final float HEIGHT_DP = 32f;
    private static final float PADDING_DP = 2f;
    private static final float ITEM_PADDING_DP = 18f;

    private final List<String> items = new ArrayList<>();
    private final android.view.View thumb;
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wellPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF well = new RectF();

    private int selected;
    private int selectedInk = 0;
    private int unselectedInk = 0;
    private float thumbX;
    private float thumbWidth;
    private ValueAnimator animator;
    private OnSegmentChangeListener listener;

    public interface OnSegmentChangeListener {
        void onSegmentChanged(GlassSegmentedControl control, int index);
    }

    public GlassSegmentedControl(Context context) {
        this(context, null);
    }

    public GlassSegmentedControl(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassSegmentedControl(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWillNotDraw(false);
        setClickable(true);

        textPaint.setTextSize(13f * getResources().getDisplayMetrics().scaledDensity);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextAlign(Paint.Align.CENTER);

        thumb = new android.view.View(context);
        android.graphics.drawable.GradientDrawable capsule = new android.graphics.drawable.GradientDrawable();
        capsule.setCornerRadius(HEIGHT_DP * getResources().getDisplayMetrics().density);
        capsule.setColor((GlassPalette.of(context).segmentThumb & 0x00FFFFFF) | 0xE6000000);
        thumb.setBackground(capsule);
        thumb.setElevation(2f * getResources().getDisplayMetrics().density);
        addView(thumb);
    }

    private Integer trackColor;

    void applyPreset(GlassConfig.Preset p) {
        trackColor = p.track;
        ((android.graphics.drawable.GradientDrawable) thumb.getBackground()).setColor(p.fill);
        setLabelColors(p.ink, p.accent);
    }

    public void setItems(List<String> labels) {
        items.clear();
        items.addAll(labels);
        if (selected >= items.size()) selected = 0;
        requestLayout();
        relayoutThumb(false);
    }

    public void setItems(String... labels) {
        final List<String> list = new ArrayList<>();
        for (String label : labels) list.add(label);
        setItems(list);
    }

    public int getSelectedIndex() {
        return selected;
    }

    public void setSelectedIndex(int index, boolean animate) {
        if (items.isEmpty()) return;
        final int clamped = Math.max(0, Math.min(items.size() - 1, index));
        if (clamped == selected && animate) return;
        selected = clamped;
        relayoutThumb(animate);
        invalidate();
        if (listener != null) listener.onSegmentChanged(this, selected);
    }

    /** Overrides the labels' inks; 0 keeps the palette's. */
    public void setLabelColors(int selectedColor, int unselectedColor) {
        this.selectedInk = selectedColor;
        this.unselectedInk = unselectedColor;
        invalidate();
    }

    public void setOnSegmentChangeListener(OnSegmentChangeListener listener) {
        this.listener = listener;
    }

    private float itemWidth() {
        if (items.isEmpty()) return 0;
        return (getWidth() - 2 * PADDING_DP * getResources().getDisplayMetrics().density) / items.size();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final float density = getResources().getDisplayMetrics().density;
        float widest = 0;
        for (String item : items) {
            widest = Math.max(widest, textPaint.measureText(item));
        }
        final float itemWidth = Math.max(widest + 2 * ITEM_PADDING_DP * density, 64 * density);
        final int width = resolveSize(
                Math.round(itemWidth * Math.max(1, items.size()) + 2 * PADDING_DP * density),
                widthMeasureSpec);
        final int height = resolveSize(Math.round(HEIGHT_DP * density), heightMeasureSpec);
        setMeasuredDimension(width, height);

        final int thumbHeight = Math.round(height - 4 * density);
        final int thumbW = Math.round((width - 2 * PADDING_DP * density) / Math.max(1, items.size()));
        thumb.measure(MeasureSpec.makeMeasureSpec(Math.max(1, thumbW), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.max(1, thumbHeight), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        thumb.layout(0, 0, thumb.getMeasuredWidth(), thumb.getMeasuredHeight());
        relayoutThumb(false);
    }

    private void relayoutThumb(boolean animate) {
        final float density = getResources().getDisplayMetrics().density;
        final float itemWidth = itemWidth();
        final float targetX = PADDING_DP * density + selected * itemWidth;
        final float targetWidth = Math.max(1, itemWidth);

        if (animator != null) animator.cancel();
        if (!animate) {
            thumbX = targetX;
            thumbWidth = targetWidth;
            applyThumb();
            return;
        }
        final float fromX = thumbX;
        final float fromWidth = thumbWidth;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(300);
        animator.setInterpolator(new OvershootInterpolator(0.7f));
        animator.addUpdateListener(animation -> {
            final float t = (float) animation.getAnimatedValue();
            thumbX = fromX + (targetX - fromX) * t;
            thumbWidth = fromWidth + (targetWidth - fromWidth) * t;
            applyThumb();
        });
        animator.start();
    }

    private void applyThumb() {
        if (getWidth() == 0) return;
        if (thumbWidth <= 0) {
            thumbWidth = Math.max(1, itemWidth());
        }
        final int wPx = Math.max(1, Math.round(thumbWidth));
        final int hPx = Math.max(1, Math.round(thumb.getMeasuredHeight()));
        thumb.measure(MeasureSpec.makeMeasureSpec(wPx, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(hPx, MeasureSpec.EXACTLY));
        thumb.layout(0, 0, wPx, hPx);
        thumb.setTranslationX(thumbX);
        thumb.setTranslationY((getHeight() - hPx) / 2f);
        thumb.invalidate();
        invalidate();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        final GlassPalette palette = GlassPalette.of(getContext());
        final float density = getResources().getDisplayMetrics().density;
        final float radius = getHeight() / 2f;
        well.set(0, 0, getWidth(), getHeight());
        wellPaint.setColor(trackColor == null ? palette.segmentWell : trackColor);
        canvas.drawRoundRect(well, radius, radius, wellPaint);

        super.dispatchDraw(canvas);

        // Labels ride over the capsule, as they do on iOS.
        final float itemWidth = itemWidth();
        final float baseline = getHeight() / 2f
                - (textPaint.descent() + textPaint.ascent()) / 2f;
        for (int i = 0; i < items.size(); i++) {
            if (selectedInk != 0 || unselectedInk != 0) {
                textPaint.setColor(i == selected
                        ? (selectedInk != 0 ? selectedInk : palette.segmentLabel)
                        : (unselectedInk != 0 ? unselectedInk : palette.segmentLabel));

            } else {
                textPaint.setColor(palette.segmentLabel);
                textPaint.setAlpha(i == selected ? 255 : 205);
            }
            final float cx = PADDING_DP * density + itemWidth * (i + 0.5f);
            canvas.drawText(items.get(i), cx, baseline, textPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            final float density = getResources().getDisplayMetrics().density;
            final float x = event.getX() - PADDING_DP * density;
            final int index = (int) Math.floor(x / Math.max(1f, itemWidth()));
            if (index >= 0 && index < items.size()) {
                setSelectedIndex(index, true);
                performClick();
            }
            return true;
        }
        return event.getActionMasked() == MotionEvent.ACTION_DOWN || super.onTouchEvent(event);
    }


    @Override
    public void draw(Canvas canvas) {
        if (GlassScene.isCapturing()) return;
        super.draw(canvas);
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return "android.widget.RadioGroup";
    }
}
