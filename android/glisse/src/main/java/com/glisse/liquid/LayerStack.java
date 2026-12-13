package com.glisse.liquid;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import java.util.WeakHashMap;

/** Retained, acyclic inputs in scene coordinates. Never include the receiving child. */
final class LayerStack {
    interface DrawChild { boolean draw(Canvas canvas, View child, long time); }

    private static final class Slot {
        // Keep the input identity stable even if a preceding sibling disappears.
        final GpuBackdrop.Source input = new GpuBackdrop.Source();
        GpuBackdrop.Source content;
    }

    private final WeakHashMap<View, Slot> slots = new WeakHashMap<>();
    private final ViewGroup owner;
    private final DrawChild drawChild;
    private final Rect bounds = new Rect();
    private GpuBackdrop.Source surface, glass, below, preceding;
    private int width, height, remaining;

    LayerStack(ViewGroup owner, DrawChild drawChild) {
        this.owner = owner;
        this.drawChild = drawChild;
    }

    static GpuBackdrop.Source inputFor(View host, GlassScene scene) {
        if (scene.liveSource() == null) return null;
        View child = host;
        while (child.getParent() instanceof View) {
            ViewParent parent = child.getParent();
            LayerStack stack = null;
            if (parent == scene) stack = scene.stack;
            else if (parent instanceof GlassLayer) stack = ((GlassLayer) parent).stack;
            else if (parent instanceof GlassView) stack = ((GlassView) parent).stack;
            if (stack != null) {
                Slot slot = stack.slots.get(child);
                if (slot != null) return slot.input;
            }
            child = (View) parent;
            if (child == scene) break;
        }
        return scene.liveSource();
    }

    void begin(GlassScene scene, Canvas canvas, GlassPainter painter, GlassStyle style) {
        width = scene.getWidth();
        height = scene.getHeight();
        remaining = owner.getChildCount();
        preceding = null;
        if (owner == scene) {
            bounds.set(0, 0, width, height);
            below = scene.liveSource();
            remaining--;
            return;
        }
        below = inputFor(owner, scene);
        scene.hostRect(owner, bounds);
        if (surface == null) surface = new GpuBackdrop.Source();
        Canvas local = surface.begin(owner.getWidth(), owner.getHeight());
        try {
            Drawable bg = owner.getBackground();
            if (bg != null) bg.draw(local);
            if (painter != null) {
                if (glass == null) glass = new GpuBackdrop.Source();
                Canvas panel = glass.begin(owner.getWidth(), owner.getHeight());
                try {
                    painter.draw(panel, style);
                } finally {
                    glass.end();
                }
                glass.draw(canvas);
                glass.draw(local);
            }
        } finally {
            surface.end();
        }
        preceding = surface;
    }

    boolean draw(Canvas canvas, View child, long time) {
        if (below == null) return drawChild.draw(canvas, child, time);
        Slot slot = slots.get(child);
        if (slot == null) {
            slot = new Slot();
            slots.put(child, slot);
        }
        // Prefix nodes reference other display lists, never a full-screen bitmap.
        // The current child is recorded only after its input is complete.
        Canvas combined = slot.input.begin(width, height);
        try {
            below.draw(combined);
            if (preceding != null) {
                combined.translate(bounds.left, bounds.top);
                preceding.draw(combined);
            }
        } finally {
            slot.input.end();
        }
        below = slot.input;
        preceding = null;
        if (--remaining == 0) return drawChild.draw(canvas, child, time);
        if (slot.content == null) slot.content = new GpuBackdrop.Source();
        Canvas local = slot.content.begin(owner.getWidth(), owner.getHeight());
        boolean more;
        try {
            more = drawChild.draw(local, child, time);
        } finally {
            slot.content.end();
        }
        slot.content.draw(canvas);
        preceding = slot.content;
        return more;
    }

    void end() { below = preceding = null; }

    void clear() {
        end();
        slots.clear();
        surface = glass = null;
    }
}
