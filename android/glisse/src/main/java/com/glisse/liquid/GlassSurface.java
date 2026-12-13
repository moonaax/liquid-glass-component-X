package com.glisse.liquid;

/**
 * A view that paints glass. While a {@link GlassScene} captures the backdrop,
 * such a view skips its own drawing, so it never finds its own reflection in
 * the glass and never has to be hidden with alpha.
 */
public interface GlassSurface {
}
