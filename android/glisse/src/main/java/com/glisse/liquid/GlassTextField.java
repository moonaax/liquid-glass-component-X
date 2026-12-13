package com.glisse.liquid;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.InputType;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.EditText;

/** A text field of the field's glass, with the magnifier macOS puts in it. */
public class GlassTextField extends EditText implements GlassSurface {

    private final GlassPainter painter;
    private GlassStyle style;

    public void setStyle(GlassStyle material) {
        style = material.copy().capsule(true);
        painter.invalidate();
    }
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public GlassTextField(Context context) {
        this(context, null);
    }

    public GlassTextField(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassTextField(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        painter = new GlassPainter(this);
        style = GlassStyle.field();
        style.capsule = true;
        style.bend = 0.9f;
        style.dispersion = 0.4f;

        final GlassPalette palette = GlassPalette.of(context);
        final float density = getResources().getDisplayMetrics().density;

        setBackground(null);
        setSingleLine(true);
        setGravity(Gravity.CENTER_VERTICAL);
        setInputType(InputType.TYPE_CLASS_TEXT);
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        setTextColor(palette.foreground);
        setHintTextColor(palette.muted);
        setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        setIncludeFontPadding(false);
        setPadding(Math.round(38 * density), 0, Math.round(14 * density), 0);
        setMinHeight(Math.round(34 * density));
        setHint("Search");

        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeWidth(1.8f * density);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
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
    protected void onDraw(Canvas canvas) {
        painter.draw(canvas, style);
        drawMagnifier(canvas);
        super.onDraw(canvas);
    }

    private void drawMagnifier(Canvas canvas) {
        final float density = getResources().getDisplayMetrics().density;
        iconPaint.setColor(getCurrentHintTextColor());
        final float cx = 20 * density;
        final float cy = getHeight() / 2f;
        final float radius = 4.6f * density;
        canvas.drawCircle(cx, cy, radius, iconPaint);
        canvas.drawLine(cx + radius * 0.7f, cy + radius * 0.7f,
                cx + radius * 1.5f, cy + radius * 1.5f, iconPaint);
    }

}
