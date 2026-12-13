package com.glisse.liquid;

import android.content.Context;
import android.content.res.Configuration;

/** The palette and metrics of Apple's Liquid Glass, as glisse defines them. */
public final class GlassPalette {

    public final boolean dark;

    public final int glass;
    public final int glassActive;
    public final int glassClear;
    public final int glassClearActive;
    public final int edge;
    public final int drop;

    public final int fieldGlass;
    public final int fieldGlassActive;
    public final float fieldSaturate;
    public final float fieldGain;
    public final float fieldShine;
    public final int fieldOutline;

    public final int foreground;
    public final int muted;
    public final int rail;
    public final int fill;
    public final int on;
    public final int destructive;
    public final int track;
    public final int segmentWell;
    public final int segmentThumb;
    public final int segmentLabel;

    public final float shine;
    public final float blurDp;
    public final float saturate;
    public final float gain;

    private GlassPalette(boolean dark) {
        this.dark = dark;
        if (dark) {
            glass = 0x9E282828;
            glassActive = 0x9E464646;
            glassClear = 0x1FFFFFFF;
            glassClearActive = 0x3DFFFFFF;
            edge = 0x14FFFFFF;
            drop = 0x00000000;

            fieldGlass = 0x596E6E6E;
            fieldGlassActive = 0x66969696;
            fieldSaturate = 1.7f;
            fieldGain = 1.1f;
            fieldShine = 0.27f;
            fieldOutline = 0x33000000;

            foreground = 0xFFFFFFFF;
            muted = 0x99EBEBF5;
            rail = 0x4DEBEBF5;
            fill = 0xFF0A84FF;
            on = 0xFF30D158;
            destructive = 0xFFFF4245;
            track = 0x4DEBEBF5;
            segmentWell = 0x40767680;
            segmentThumb = 0xFF636366;
            segmentLabel = 0xFFFFFFFF;

            shine = 0.13f;
            blurDp = 16f;
            saturate = 1.5f;
            gain = 1f;
        } else {
            glass = 0x99FFFFFF;
            glassActive = 0xD9ECECF0;
            glassClear = 0x24FFFFFF;
            glassClearActive = 0x47FFFFFF;
            edge = 0x14000000;
            drop = 0x0F000000;

            fieldGlass = 0x80FCFCFC;
            fieldGlassActive = 0xCCECECF0;
            fieldSaturate = 1.95f;
            fieldGain = 1f;
            fieldShine = 0.5f;
            fieldOutline = 0x0F000000;

            foreground = 0xE0000000;
            muted = 0x993C3C43;
            rail = 0x1A000000;
            fill = 0xFF0088FF;
            on = 0xFF34C759;
            destructive = 0xFFFF383C;
            track = 0x4D3B3B42;
            segmentWell = 0x1F767680;
            segmentThumb = 0xFFFFFFFF;
            segmentLabel = 0xFF000000;

            shine = 0.3f;
            blurDp = 16f;
            saturate = 1.5f;
            gain = 1f;
        }
    }

    public static GlassPalette of(Context context) {
        final int mode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES ? dark() : light();
    }

    public static GlassPalette light() {
        return new GlassPalette(false);
    }

    public static GlassPalette dark() {
        return new GlassPalette(true);
    }
}
