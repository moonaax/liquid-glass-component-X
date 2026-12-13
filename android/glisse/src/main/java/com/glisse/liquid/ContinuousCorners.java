package com.glisse.liquid;

import android.graphics.Path;

/** Corner transitions in local pixels. The middle arc keeps the requested radius. */
final class ContinuousCorners {
    private ContinuousCorners() {}

    static float fit(float w, float h, float r, float smoothing) {
        if (r <= 0 || smoothing <= 0) return 0;
        return Math.max(0, Math.min(Math.min(smoothing, 1), Math.min(w, h) * 0.5f / r - 1));
    }

    // A capsule has no room along its short axis. Ease into each semicircle
    // along the long axis only. As the ends meet, this converges to a circle.
    static float capsuleFit(float w, float h, float smoothing) {
        return Math.min(1f, Math.max(0f, Math.min(smoothing, h > 0 ? (w - h) / h : 0)));
    }

    static void capsule(Path path, float w, float h, float smoothing) {
        float r = Math.min(w, h) * 0.5f;
        float amount = capsuleFit(w, h, smoothing);
        if (amount == 0) {
            build(path, w, h, r, 0);
            return;
        }
        float p = r * (1 + amount);
        float angle = 45 * amount;
        double theta = Math.toRadians(angle);
        float x = r * (1 - (float) Math.sin(theta));
        float y = r * (1 - (float) Math.cos(theta));
        float tangent = r * (1 - (float) Math.tan(theta / 2));
        float control = (p + 2 * tangent) / 3;
        path.rewind();
        path.moveTo(p, 0);
        path.lineTo(w - p, 0);
        path.cubicTo(w - control, 0, w - tangent, 0, w - x, y);
        path.arcTo(w - h, 0, w, h, angle - 90, 180 - 2 * angle, false);
        path.cubicTo(w - tangent, h, w - control, h, w - p, h);
        path.lineTo(p, h);
        path.cubicTo(control, h, tangent, h, x, h - y);
        path.arcTo(0, 0, h, h, angle + 90, 180 - 2 * angle, false);
        path.cubicTo(tangent, 0, control, 0, p, 0);
        path.close();
    }

    static void build(Path path, float w, float h, float r, float smoothing) {
        path.rewind();
        if (smoothing == 0) {
            path.addRoundRect(0, 0, w, h, r, r, Path.Direction.CW);
            return;
        }

        // A cubic leaves each straight edge with zero curvature, then meets
        // the remaining circular arc along its tangent. Mirror for the exit.
        float p = r * (1 + smoothing);
        float angle = 45 * smoothing;
        double theta = Math.toRadians(angle);
        float x = r * (1 - (float) Math.sin(theta));
        float y = r * (1 - (float) Math.cos(theta));
        float tangent = r * (1 - (float) Math.tan(theta / 2));
        float control = (p + 2 * tangent) / 3;
        float sweep = 90 - 2 * angle;
        float d = 2 * r;

        path.moveTo(p, 0);
        path.lineTo(w - p, 0);
        path.cubicTo(w - control, 0, w - tangent, 0, w - x, y);
        path.arcTo(w - d, 0, w, d, angle - 90, sweep, false);
        path.cubicTo(w, tangent, w, control, w, p);

        path.lineTo(w, h - p);
        path.cubicTo(w, h - control, w, h - tangent, w - y, h - x);
        path.arcTo(w - d, h - d, w, h, angle, sweep, false);
        path.cubicTo(w - tangent, h, w - control, h, w - p, h);

        path.lineTo(p, h);
        path.cubicTo(control, h, tangent, h, x, h - y);
        path.arcTo(0, h - d, d, h, angle + 90, sweep, false);
        path.cubicTo(0, h - tangent, 0, h - control, 0, h - p);

        path.lineTo(0, p);
        path.cubicTo(0, control, 0, tangent, y, x);
        path.arcTo(0, 0, d, d, angle + 180, sweep, false);
        path.cubicTo(tangent, 0, control, 0, p, 0);
        path.close();
    }
}
