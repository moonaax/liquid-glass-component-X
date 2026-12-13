package com.glisse.liquid;

import android.graphics.Bitmap;
import android.util.LruCache;

/**
 * The light on a glass rim, drawn as glisse's {@code rimMap} draws it.
 *
 * <p>Glass proper catches the light from the top left: a 1.22dp line brightest
 * at the very edge, gone inside it, fading round the corners between the lit
 * sides and the ones in shade, with the 0.5dp edge line under it. A field (a
 * button, a text field) is lit along its top and bottom instead, with a soft
 * glow inside the line.</p>
 */
final class GlassRim {

    /** glisse's RIM_WIDTH, as a share of the density. */
    static final float RIM_WIDTH = 1.22f;
    static final float EDGE_WIDTH = 0.5f;

    private static final float GLOW = 0.31f;
    private static final float GLOW_FALL = 2.1f;
    private static final float GLOW_REACH = 7f;

    private GlassRim() {
    }

    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(16 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return Math.max(1, value.getAllocationByteCount() / 1024);
        }
    };

    static Bitmap of(int width, int height, float radiusPx, float shine, int edgeColor,
                     float rimWidth, float edgeWidth, float density, boolean along) {
        final int key = (((width * 31 + height) * 31 + Float.floatToIntBits(radiusPx)) * 31
                + Float.floatToIntBits(shine)) * 31 + edgeColor;
        final String cacheKey = key + "|" + rimWidth + "|" + edgeWidth + "|" + density + "|" + along;
        Bitmap cached = CACHE.get(cacheKey);
        if (cached != null && !cached.isRecycled()) return cached;
        Bitmap made = along
                ? alongRim(width, height, radiusPx, shine, rimWidth, density)
                : glassRim(width, height, radiusPx, shine, edgeColor, rimWidth, edgeWidth, density);
        CACHE.put(cacheKey, made);
        return made;
    }

    private static Bitmap glassRim(int width, int height, float radius, float shine, int edgeColor,
                                   float rimWidth, float edgeWidth, float density) {
        final int columns = Math.max(1, Math.round(width * density));
        final int rows = Math.max(1, Math.round(height * density));
        final int[] data = new int[columns * rows];
        final float halfWidth = width / 2f;
        final float halfHeight = height / 2f;
        final float corner = clamp(radius, 0, Math.min(halfWidth, halfHeight));
        final float half = 0.5f / density;
        final float[] edge = new float[3];

        final float edgeR = ((edgeColor >> 16) & 0xFF) / 255f;
        final float edgeG = ((edgeColor >> 8) & 0xFF) / 255f;
        final float edgeB = (edgeColor & 0xFF) / 255f;
        final float edgeA = (edgeColor >>> 24) / 255f;

        final float band = 2 * rimWidth + 2 / density;
        for (int row = 0; row < rows; row++) {
            final float y = ((row + 0.5f) / rows) * height - halfHeight;
            final float down = halfHeight - Math.abs(y);
            final float inner = down > band ? halfWidth - Math.max(band, down < corner ? corner : 0) : 0;
            final int from = inner > 0 ? (int) Math.ceil(((halfWidth - inner) / width) * columns) : columns;
            final int to = columns - from;
            for (int column = 0; column < columns; column++) {
                if (column == from && to > from) column = to;
                final float x = ((column + 0.5f) / columns) * width - halfWidth;
                edgeOf(x, y, halfWidth, halfHeight, corner, edge);
                final float depth = -edge[0];
                if (depth < -half || depth > 2 * rimWidth) continue;
                final float nx = Math.signum(x) * edge[1];
                final float ny = Math.signum(y) * edge[2];
                final float facing = Math.abs(nx + ny);
                final float along = Math.max(0, depth) / (rimWidth * (float) Math.sqrt(Math.max(1, facing)));
                final float cover = clamp((depth + half) * density, 0, 1);
                final float lined = clamp((Math.min(edgeWidth, depth + half) - Math.max(0, depth - half)) * density, 0, 1);
                final float light = along < 1
                        ? shine * (float) Math.pow(Math.min(1, facing), 1.5) * (1 - (float) Math.pow(along, 1.5)) * cover
                        : 0;
                final float line = edgeA * lined * (1 - light);
                final float alpha = light + line;
                if (alpha <= 0) continue;
                final int r = Math.round((255 * light + edgeR * 255 * line) / alpha);
                final int g = Math.round((255 * light + edgeG * 255 * line) / alpha);
                final int b = Math.round((255 * light + edgeB * 255 * line) / alpha);
                data[row * columns + column] = (Math.round(255 * alpha) << 24)
                        | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
            }
        }
        return Bitmap.createBitmap(data, columns, rows, Bitmap.Config.ARGB_8888);
    }

    private static Bitmap alongRim(int width, int height, float radius, float shine,
                                   float rimWidth, float density) {
        final int columns = Math.max(1, Math.round(width * density));
        final int rows = Math.max(1, Math.round(height * density));
        final int[] data = new int[columns * rows];
        final float halfWidth = width / 2f;
        final float halfHeight = height / 2f;
        final float corner = clamp(radius, 0, Math.min(halfWidth, halfHeight));
        final float half = 0.5f / density;
        final float[] edge = new float[3];
        final float band = GLOW_REACH + 2 / density;

        for (int row = 0; row < rows; row++) {
            final float y = ((row + 0.5f) / rows) * height - halfHeight;
            if (halfHeight - Math.abs(y) > band) continue;
            for (int column = 0; column < columns; column++) {
                final float x = ((column + 0.5f) / columns) * width - halfWidth;
                edgeOf(x, y, halfWidth, halfHeight, corner, edge);
                final float depth = -edge[0];
                if (depth < -half || depth > GLOW_REACH) continue;
                final float facing = edge[2];
                if (facing <= 0) continue;
                final float inside = Math.max(0, depth);
                final float along = inside / rimWidth;
                final float line = along < 1 ? 1 - (float) Math.pow(along, 1.5) : 0;
                final float glow = GLOW * (float) Math.exp(-inside / GLOW_FALL) * (1 - inside / GLOW_REACH);
                final float alpha = shine * (float) Math.pow(facing, 3) * Math.max(line, glow)
                        * clamp((depth + half) * density, 0, 1);
                if (alpha <= 0) continue;
                data[row * columns + column] = (Math.round(255 * alpha) << 24) | 0xFFFFFF;
            }
        }
        return Bitmap.createBitmap(data, columns, rows, Bitmap.Config.ARGB_8888);
    }

    /**
     * Where a point stands against the edge of a rounded rectangle centred on
     * the origin. {@code out[0]} is the distance (negative inside) and
     * {@code out[1]}, {@code out[2]} the nearest edge's normal, in absolute
     * space (multiply x by sign(x), y by sign(y)).
     */
    static void edgeOf(float x, float y, float halfWidth, float halfHeight, float radius, float[] out) {
        final float qx = Math.abs(x) - halfWidth + radius;
        final float qy = Math.abs(y) - halfHeight + radius;
        if (qx > 0 && qy > 0) {
            final float len = (float) Math.hypot(qx, qy);
            out[0] = len - radius;
            out[1] = qx / len;
            out[2] = qy / len;
        } else if (qx > qy) {
            out[0] = qx - radius;
            out[1] = 1;
            out[2] = 0;
        } else {
            out[0] = qy - radius;
            out[1] = 0;
            out[2] = 1;
        }
    }

    static float clamp(float v, float min, float max) {
        return v < min ? min : (v > max ? max : v);
    }

    private static int clamp255(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }
}
