package com.glisse.liquid;

import android.graphics.Bitmap;

/**
 * A small, allocation-free stack blur. Three box passes approximate a Gaussian
 * closely enough for frosted glass, and it runs on the CPU over the (already
 * downscaled) backdrop, which keeps it cheap.
 */
final class GlassBlur {

    private GlassBlur() {
    }

    static void blur(Bitmap bitmap, int radius) {
        if (bitmap == null || radius < 1) return;
        final int w = bitmap.getWidth();
        final int h = bitmap.getHeight();
        if (w < 2 || h < 2) return;

        final int[] pixels = new int[w * h];
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h);

        // Work premultiplied so transparent pixels don't bleed dark edges.
        for (int i = 0; i < pixels.length; i++) {
            final int c = pixels[i];
            final int a = c >>> 24;
            if (a == 255) continue;
            final int r = ((c >> 16) & 0xFF) * a / 255;
            final int g = ((c >> 8) & 0xFF) * a / 255;
            final int b = (c & 0xFF) * a / 255;
            pixels[i] = (a << 24) | (r << 16) | (g << 8) | b;
        }

        final int[] line = new int[Math.max(w, h)];
        for (int pass = 0; pass < 3; pass++) {
            boxH(pixels, w, h, radius, line);
            boxV(pixels, w, h, radius, line);
        }

        for (int i = 0; i < pixels.length; i++) {
            final int c = pixels[i];
            final int a = c >>> 24;
            if (a == 0 || a == 255) continue;
            final int r = Math.min(255, ((c >> 16) & 0xFF) * 255 / a);
            final int g = Math.min(255, ((c >> 8) & 0xFF) * 255 / a);
            final int b = Math.min(255, (c & 0xFF) * 255 / a);
            pixels[i] = (a << 24) | (r << 16) | (g << 8) | b;
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h);
    }

    private static void boxH(int[] px, int w, int h, int r, int[] line) {
        if (r <= 0) return;
        final int div = 2 * r + 1;
        for (int y = 0; y < h; y++) {
            final int row = y * w;
            int sa = 0, sr = 0, sg = 0, sb = 0;
            for (int x = -r; x <= r; x++) {
                final int c = px[row + clamp(x, 0, w - 1)];
                sa += c >>> 24;
                sr += (c >> 16) & 0xFF;
                sg += (c >> 8) & 0xFF;
                sb += c & 0xFF;
            }
            for (int x = 0; x < w; x++) {
                line[x] = ((sa / div) << 24) | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                final int add = px[row + clamp(x + r + 1, 0, w - 1)];
                final int sub = px[row + clamp(x - r, 0, w - 1)];
                sa += (add >>> 24) - (sub >>> 24);
                sr += ((add >> 16) & 0xFF) - ((sub >> 16) & 0xFF);
                sg += ((add >> 8) & 0xFF) - ((sub >> 8) & 0xFF);
                sb += (add & 0xFF) - (sub & 0xFF);
            }
            System.arraycopy(line, 0, px, row, w);
        }
    }

    private static void boxV(int[] px, int w, int h, int r, int[] line) {
        if (r <= 0) return;
        final int div = 2 * r + 1;
        for (int x = 0; x < w; x++) {
            int sa = 0, sr = 0, sg = 0, sb = 0;
            for (int y = -r; y <= r; y++) {
                final int c = px[clamp(y, 0, h - 1) * w + x];
                sa += c >>> 24;
                sr += (c >> 16) & 0xFF;
                sg += (c >> 8) & 0xFF;
                sb += c & 0xFF;
            }
            for (int y = 0; y < h; y++) {
                line[y] = ((sa / div) << 24) | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                final int add = px[clamp(y + r + 1, 0, h - 1) * w + x];
                final int sub = px[clamp(y - r, 0, h - 1) * w + x];
                sa += (add >>> 24) - (sub >>> 24);
                sr += ((add >> 16) & 0xFF) - ((sub >> 16) & 0xFF);
                sg += ((add >> 8) & 0xFF) - ((sub >> 8) & 0xFF);
                sb += (add & 0xFF) - (sub & 0xFF);
            }
            for (int y = 0; y < h; y++) px[y * w + x] = line[y];
        }
    }

    private static int clamp(int v, int min, int max) {
        return v < min ? min : (v > max ? max : v);
    }
}
