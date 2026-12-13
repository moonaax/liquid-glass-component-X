package com.glisse.liquid;

import android.graphics.Canvas;

/**
 * Something drawn into a piece of glass's backdrop in the glass's own local
 * coordinates, before the frost and the bend are applied. A switch's track and
 * a slider's rail and fill live here: the thumb is a lens over them.
 */
public interface GlassUnderlay {

    /**
     * @param canvas canvas in the glass's local pixel space
     * @param width  the glass's width in local pixels
     * @param height the glass's height in local pixels
     */
    void drawUnderlay(Canvas canvas, float width, float height);

    /** Bumped whenever what the underlay draws changes, so the glass recaptures it. */
    default int underlayVersion() {
        return 0;
    }
}
