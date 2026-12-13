package com.glisse.liquid;

import android.content.Context;
import android.view.View;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.Locale;

/** Immutable, per-component material presets. Parse once, outside the rendering loop. */
public final class GlassConfig {
    public enum Material { REGULAR, CLEAR, TINTED }
    public enum Component {
        PANEL, BUTTON, SWITCH, SLIDER, SEGMENTS, TEXT_FIELD, PROGRESS, SPINNER, TAB_BAR, TAB_LENS, DIALOG
    }

    /** A private copy for a single control. Changes never affect other instances. */
    public static final class Preset {
        public final GlassStyle style;
        public int ink, accent, track, fill;

        private Preset(Material m) {
            style = new GlassStyle();
            if (m == Material.CLEAR) style.variant = GlassStyle.Variant.CLEAR;
            ink = 0xFFFFFFFF;
            accent = 0xFF007AFF;
            track = 0x33787880;
            fill = 0xFFFFFFFF;
        }

        private Preset(Preset p) {
            style = p.style.copy();
            ink = p.ink;
            accent = p.accent;
            track = p.track;
            fill = p.fill;
        }

        private void read(JSONObject o, String path) throws JSONException {
            Iterator<String> keys = o.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                Object value = o.get(key);
                String at = path + "." + key;
                switch (key) {
                    case "ink": ink = color(value, at); break;
                    case "accent": accent = color(value, at); break;
                    case "track": track = color(value, at); break;
                    case "fill": fill = color(value, at); break;
                    case "color": style.color = color(value, at); break;
                    case "smoothing": style.cornerSmoothing = number(value, 1, at); break;
                    case "radius": style.cornerRadiusDp = number(value, 256, at); break;
                    case "blur": style.blurDp = number(value, 64, at); break;
                    case "bend": style.bend = number(value, 2, at); break;
                    case "depth": style.depthShare = number(value, 0.5f, at); break;
                    case "maxDepth": style.maxDepthDp = number(value, 64, at); break;
                    case "dispersion": style.dispersion = number(value, 1, at); break;
                    case "shine": style.shine = number(value, 1, at); break;
                    case "saturate": style.saturate = number(value, 3, at); break;
                    case "gain": style.gain = number(value, 2, at); break;
                    case "alpha": style.alpha = number(value, 1, at); break;
                    case "shadow":
                        if (!(value instanceof Boolean)) throw new JSONException(at + " expects boolean");
                        style.dropShadow = (Boolean) value;
                        break;
                    default: throw new JSONException("Unknown property " + at);
                }
            }
        }

        private static int color(Object value, String at) throws JSONException {
            String s = value.toString();
            if (!s.matches("#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})"))
                throw new JSONException(at + " expects #RRGGBB or #AARRGGBB");
            int rgb = (int) Long.parseLong(s.substring(1), 16);
            return s.length() == 7 ? rgb | 0xff000000 : rgb;
        }

        private static float number(Object v, float max, String at) throws JSONException {
            if (v instanceof Number) {
                float n = ((Number) v).floatValue();
                if (n >= 0 && n <= max) return n;
            }
            throw new JSONException(at + " expects 0.." + max);
        }
    }

    private final EnumMap<Component, EnumMap<Material, Preset>> presets = new EnumMap<>(Component.class);

    private GlassConfig(GlassConfig parent, String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        Iterator<String> names = root.keys();
        while (names.hasNext()) {
            String name = names.next();
            try {
                Component c = Component.valueOf(name.toUpperCase(Locale.ROOT));
                if (!name.equals(key(c))) throw new IllegalArgumentException();
            } catch (IllegalArgumentException e) {
                throw new JSONException("Unknown component " + name);
            }
        }
        for (Component component : Component.values()) {
            String name = key(component);
            JSONObject group = root.has(name) ? root.getJSONObject(name) : new JSONObject();
            Iterator<String> fields = group.keys();
            while (fields.hasNext()) {
                String f = fields.next();
                if (!f.equals("common") && !f.equals("regular") && !f.equals("clear") && !f.equals("tinted"))
                    throw new JSONException("Unknown material " + name + "." + f);
            }
            EnumMap<Material, Preset> entries = new EnumMap<>(Material.class);
            for (Material m : Material.values()) {
                Preset p = parent == null ? new Preset(m) : parent.resolve(component, m);
                if (group.has("common")) p.read(group.getJSONObject("common"), name + ".common");
                if (parent == null || group.has(key(m)))
                    p.read(group.getJSONObject(key(m)), name + "." + key(m));
                entries.put(m, p);
            }
            presets.put(component, entries);
        }
    }

    private static String key(Enum<?> e) { return e.name().toLowerCase(Locale.ROOT); }

    public static GlassConfig load(Context context) {
        try (InputStream in = context.getResources().openRawResource(R.raw.glisse_materials);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return parse(out.toString(StandardCharsets.UTF_8.name()));
        } catch (IOException | JSONException e) {
            throw new IllegalStateException("Invalid glisse_materials.json", e);
        }
    }

    public static GlassConfig parse(String json) throws JSONException { return new GlassConfig(null, json); }
    public GlassConfig override(String json) throws JSONException { return new GlassConfig(this, json); }
    public Preset resolve(Component component, Material material) {
        return new Preset(presets.get(component).get(material));
    }

    private GlassConfig(GlassConfig source, Component component, Material material, Preset value) {
        presets.putAll(source.presets);
        EnumMap<Material, Preset> entries = new EnumMap<>(source.presets.get(component));
        entries.put(material, new Preset(value));
        presets.put(component, entries);
    }

    /** Copy only the edited branch, e.g. when previewing a continuous slider gesture. */
    public GlassConfig with(Component component, Material material, Preset value) {
        return new GlassConfig(this, component, material, value);
    }

    public void apply(View view, Material material) {
        if (view instanceof GlassDialog) {
            ((GlassDialog) view).applyPreset(resolve(Component.DIALOG, material));
        } else if (view instanceof GlassTabBar) {
            ((GlassTabBar) view).applyPresets(resolve(Component.TAB_BAR, material), resolve(Component.TAB_LENS, material));
        } else if (view instanceof GlassButton) {
            GlassButton b = (GlassButton) view;
            Preset p = resolve(Component.BUTTON, material);
            b.setStyle(p.style);
            b.setTextColor(p.ink);
        } else if (view instanceof GlassTextField) {
            GlassTextField t = (GlassTextField) view;
            Preset p = resolve(Component.TEXT_FIELD, material);
            t.setStyle(p.style);
            t.setTextColor(p.ink);
            t.setHintTextColor(p.accent);
        } else if (view instanceof GlassSwitch) {
            ((GlassSwitch) view).applyPreset(resolve(Component.SWITCH, material));
        } else if (view instanceof GlassSlider) {
            ((GlassSlider) view).applyPreset(resolve(Component.SLIDER, material));
        } else if (view instanceof GlassSegmentedControl) {
            ((GlassSegmentedControl) view).applyPreset(resolve(Component.SEGMENTS, material));
        } else if (view instanceof GlassProgress) {
            ((GlassProgress) view).applyPreset(resolve(Component.PROGRESS, material));
        } else if (view instanceof GlassSpinner) {
            ((GlassSpinner) view).applyPreset(resolve(Component.SPINNER, material));
        } else if (view instanceof GlassView) {
            ((GlassView) view).setStyle(resolve(Component.PANEL, material).style);
        } else throw new IllegalArgumentException("Unsupported glass component " + view.getClass());
    }
}
