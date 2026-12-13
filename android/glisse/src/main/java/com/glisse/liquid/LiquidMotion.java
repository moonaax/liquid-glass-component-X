package com.glisse.liquid;

/**
 * One-dimensional liquid indicator. Positions are in control widths, time in seconds.
 * A new target preserves velocity. Call advance once per display frame until it returns false.
 */
public final class LiquidMotion {
    private static final class Spring {
        float x, v;

        void step(float target, float frequency, float damping, float dt) {
            float acceleration = frequency * frequency * (target - x) - 2f * damping * frequency * v;
            v += acceleration * dt;
            x += v * dt;
        }

        boolean settled(float target) {
            return Math.abs(x - target) < 0.0006f && Math.abs(v) < 0.012f;
        }

        void reset(float value) {
            x = value;
            v = 0f;
        }
    }

    private final Spring center = new Spring();
    private final Spring pressure = new Spring();
    private final Spring strain = new Spring();
    private float target;
    private boolean pressed, dragging;

    public void aim(float position, boolean pressed, boolean dragging) {
        if (!Float.isFinite(position)) throw new IllegalArgumentException("Non-finite position");
        this.target = position;
        this.pressed = pressed;
        this.dragging = pressed && dragging;
    }

    public void snap() {
        center.reset(target);
        pressure.reset(pressed ? 1f : 0f);
        strain.reset(0f);
    }

    public boolean advance(float seconds) {
        float duration = Math.min(0.064f, Math.max(0f, seconds));
        // Small integration steps keep fast dragging stable even after a missed vsync.
        int steps = Math.max(1, (int) Math.ceil(duration * 480f));
        float dt = duration / steps;
        float load = pressed ? 1f : 0f;
        for (int i = 0; i < steps; i++) {
            center.step(target, dragging ? 82f : 28f, dragging ? 0.91f : 0.74f, dt);
            pressure.step(load, pressed ? 39f : 31f, 0.72f, dt);
            // Elongate in transit. When braking, inertia briefly compresses the lens.
            float speed = Math.abs(center.v);
            float stretch = 0.34f * speed / (speed + 7f);
            if ((target - center.x) * center.v < 0f) stretch *= -0.45f;
            strain.step(stretch, 51f, 0.66f, dt);
        }
        if (!center.settled(target) || !pressure.settled(load) || !strain.settled(0f)) return true;
        snap();
        return false;
    }

    public float position() { return center.x; }
    public float velocity() { return center.v; }
    public float lift() { return Math.max(0f, Math.min(1f, pressure.x)); }
    public float stretch() { return Math.max(-0.10f, Math.min(0.34f, strain.x)); }
}
