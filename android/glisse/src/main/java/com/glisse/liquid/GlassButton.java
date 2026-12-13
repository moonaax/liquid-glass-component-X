package com.glisse.liquid;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * A button of the field's glass, as macOS draws it: lit along its top and
 * bottom, its label sitting on the frost.
 *
 * <p>The label is a child view rather than this button's own text: a glass
 * surface should paint under everything it holds, the way glisse's glass keeps
 * its drawing below its content.</p>
 */
public class GlassButton extends FrameLayout implements GlassSurface {

    public enum Variant { GLASS, TINTED, FILLED }

    private final TextView label;
    private final GlassPainter painter;
    private GlassStyle style;

    public void setStyle(GlassStyle material) {
        style = material.copy().capsule(true);
        painter.invalidate();
    }
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private Variant variant = Variant.GLASS;
    private int tint = 0xFF0088FF;
    private float highlight;
    private ValueAnimator highlightAnimator;

    public GlassButton(Context context) {
        this(context, null);
    }

    public GlassButton(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassButton(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        painter = new GlassPainter(this);
        style = GlassStyle.field().capsule(true);
        style.bend = 1f;
        style.dispersion = 0.5f;
        style.dropShadow = true;

        setClickable(true);
        setFocusable(true);
        setWillNotDraw(false);

        label = new TextView(context, attrs, defStyleAttr);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        label.setIncludeFontPadding(false);
        label.setDuplicateParentStateEnabled(true);
        final float density = getResources().getDisplayMetrics().density;
        label.setPadding(Math.round(16 * density), 0, Math.round(16 * density), 0);
        addView(label, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        setMinimumHeight(Math.round(44 * density));
        setMinimumWidth(Math.round(44 * density));
        applyVariant();
    }

    public void setText(CharSequence text) {
        label.setText(text);
    }

    public CharSequence getText() {
        return label.getText();
    }

    public void setVariant(Variant variant) {
        this.variant = variant;
        applyVariant();
        invalidate();
    }

    public Variant getVariant() {
        return variant;
    }

    public void setTint(int color) {
        this.tint = color;
        applyVariant();
        invalidate();
    }

    public int getTint() {
        return tint;
    }

    public void setTextColor(int color) {
        label.setTextColor(color);
    }

    private void applyVariant() {
        final GlassPalette palette = GlassPalette.of(getContext());
        switch (variant) {
            case FILLED:
                style.color = tint;
                style.tintColor = 0;
                label.setTextColor(0xFFFFFFFF);
                break;
            case TINTED:
                style.color = 0;
                style.tintColor = tint;
                label.setTextColor(tint);
                break;
            case GLASS:
            default:
                style.color = 0;
                style.tintColor = 0;
                label.setTextColor(palette.foreground);
                break;
        }
        painter.invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        painter.invalidate();
    }

    @Override
    public void draw(Canvas canvas) {
        if (GlassScene.isCapturing()) return;
        super.draw(canvas);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (variant == Variant.FILLED) {
            drawFilled(canvas);
        } else {
            painter.draw(canvas, style);
        }
        super.dispatchDraw(canvas);
    }

    private void drawFilled(Canvas canvas) {
        final float radius = Math.min(getWidth(), getHeight()) / 2f;
        rect.set(0, 0, getWidth(), getHeight());
        paint.reset();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(tint);
        canvas.drawRoundRect(rect, radius, radius, paint);
        if (highlight > 0) {
            paint.setShader(new RadialGradient(getWidth() / 2f, getHeight() / 2f,
                    120 * getResources().getDisplayMetrics().density,
                    new int[]{0x40FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            paint.setAlpha(Math.round(255 * highlight));
            canvas.drawRoundRect(rect, radius, radius, paint);
            paint.setShader(null);
        }
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        final boolean pressed = isPressed();
        if (highlightAnimator != null) highlightAnimator.cancel();
        highlightAnimator = ValueAnimator.ofFloat(highlight, pressed ? 1f : 0f);
        highlightAnimator.setDuration(pressed ? 0 : 220);
        highlightAnimator.setInterpolator(new DecelerateInterpolator());
        highlightAnimator.addUpdateListener(animation -> {
            highlight = (float) animation.getAnimatedValue();
            style.highlight = highlight;
            style.highlightX = getWidth() / 2f;
            style.highlightY = getHeight() / 2f;
            invalidate();
        });
        highlightAnimator.start();
    }

}
