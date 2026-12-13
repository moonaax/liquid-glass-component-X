package com.glisse.liquid;

/**
 * How a piece of glass is drawn: Apple's two materials (regular and clear),
 * the field's flatter glass, and the lens that bends what is behind it.
 *
 * <p>The defaults are glisse's own: a bezel three tenths of the shorter side
 * wide (36dp at most) that pulls light twice its width, a 0.6 dispersion and a
 * 16dp frost, lit along a 1.22dp rim.</p>
 */
public final class GlassStyle {

    public enum Variant { REGULAR, CLEAR }

    /** Which rim the glass lights: the diagonal key light, or the field's top and bottom. */
    public enum Rim { GLASS, FIELD }

    public Variant variant = Variant.REGULAR;
    public Rim rim = Rim.GLASS;

    /** Corner radius in dp; a capsule when {@link #capsule} is set. */
    public float cornerRadiusDp = 16f;
    /** 0 = circular, 1 = fully smoothed. Limited by available edge length. */
    public float cornerSmoothing;
    public boolean capsule = false;

    /** Overrides the glass colour (ARGB), or 0 for the palette's. */
    public int color = 0;
    /** Tints the glass like SwiftUI's tinted glass (ARGB), or 0 for none. */
    public int tintColor = 0;

    /** How far the rim bends, as a multiplier on glisse's 2x bezel reach. */
    public float bend = 1f;
    /** Width of the bending band, as a share of the shorter side. */
    public float depthShare = 0.3f;
    /** Cap on that width, in dp. */
    public float maxDepthDp = 36f;
    /** How much further red bends than blue; 1 is a fifth. */
    public float dispersion = 0.6f;

    public float blurDp = -1f;
    public float saturate = -1f;
    public float gain = -1f;
    public float shine = -1f;
    boolean convexLens;

    public float alpha = 1f;
    public boolean dropShadow = true;

    /** Press highlight, 0 to 1, added over the glass. */
    public float highlight = 0f;
    /** Where the highlight sits, in local pixels. */
    public float highlightX = 0f;
    public float highlightY = 0f;

    public static GlassStyle glass() {
        return new GlassStyle();
    }

    public static GlassStyle clear() {
        GlassStyle style = new GlassStyle();
        style.variant = Variant.CLEAR;
        style.blurDp = 4f;
        style.bend = 0.48f;
        style.depthShare = 0.14f;
        style.maxDepthDp = 12f;
        style.dispersion = 0.08f;
        style.shine = 0.36f;
        style.saturate = 1.04f;
        style.gain = 1f;
        return style;
    }

    /** A control's glass: brighter, more saturated, lit top and bottom. */
    public static GlassStyle field() {
        GlassStyle style = new GlassStyle();
        style.rim = Rim.FIELD;
        style.cornerRadiusDp = 8f;
        return style;
    }

    /** A capsule of glass, as SwiftUI's {@code .glassEffect(.regular, in: .capsule)}. */
    public static GlassStyle capsule() {
        GlassStyle style = new GlassStyle();
        style.capsule = true;
        return style;
    }

    public GlassStyle radius(float dp) {
        this.cornerRadiusDp = dp;
        this.capsule = false;
        return this;
    }

    public GlassStyle capsule(boolean value) {
        this.capsule = value;
        return this;
    }

    public GlassStyle tint(int argb) {
        this.tintColor = argb;
        return this;
    }

    public GlassStyle color(int argb) {
        this.color = argb;
        return this;
    }

    public GlassStyle blur(float dp) {
        this.blurDp = dp;
        return this;
    }

    public GlassStyle bend(float value) {
        this.bend = value;
        return this;
    }

    public GlassStyle dispersion(float value) {
        this.dispersion = value;
        return this;
    }

    public GlassStyle shine(float value) {
        this.shine = value;
        return this;
    }

    public GlassStyle alpha(float value) {
        this.alpha = value;
        return this;
    }

    public GlassStyle noShadow() {
        this.dropShadow = false;
        return this;
    }

    GlassStyle copy() {
        GlassStyle s = new GlassStyle();
        s.variant = variant;
        s.rim = rim;
        s.cornerRadiusDp = cornerRadiusDp;
        s.cornerSmoothing = cornerSmoothing;
        s.capsule = capsule;
        s.color = color;
        s.tintColor = tintColor;
        s.bend = bend;
        s.depthShare = depthShare;
        s.maxDepthDp = maxDepthDp;
        s.dispersion = dispersion;
        s.blurDp = blurDp;
        s.saturate = saturate;
        s.gain = gain;
        s.shine = shine;
        s.convexLens = convexLens;
        s.alpha = alpha;
        s.dropShadow = dropShadow;
        s.highlight = highlight;
        s.highlightX = highlightX;
        s.highlightY = highlightY;
        return s;
    }

    int key() {
        int h = 17;
        h = h * 31 + variant.ordinal();
        h = h * 31 + rim.ordinal();
        h = h * 31 + Float.floatToIntBits(cornerRadiusDp);
        h = h * 31 + Float.floatToIntBits(cornerSmoothing);
        h = h * 31 + (capsule ? 1 : 0);
        h = h * 31 + color;
        h = h * 31 + tintColor;
        h = h * 31 + Float.floatToIntBits(bend);
        h = h * 31 + Float.floatToIntBits(depthShare);
        h = h * 31 + Float.floatToIntBits(maxDepthDp);
        h = h * 31 + Float.floatToIntBits(dispersion);
        h = h * 31 + Float.floatToIntBits(blurDp);
        h = h * 31 + Float.floatToIntBits(saturate);
        h = h * 31 + Float.floatToIntBits(gain);
        h = h * 31 + Float.floatToIntBits(shine);
        h = h * 31 + (convexLens ? 1 : 0);
        h = h * 31 + Float.floatToIntBits(alpha);
        return h;
    }
}
