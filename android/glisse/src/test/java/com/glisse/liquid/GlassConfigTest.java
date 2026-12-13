package com.glisse.liquid;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import static com.glisse.liquid.GlassConfig.Component.*;
import static com.glisse.liquid.GlassConfig.Material.*;
import static org.junit.Assert.*;

public class GlassConfigTest {
    private GlassConfig config;
    private String json;

    @Before public void load() throws Exception {
        json = new String(Files.readAllBytes(Paths.get("src/main/res/raw/glisse_materials.json")), StandardCharsets.UTF_8);
        config = GlassConfig.parse(json);
    }

    @Test public void completeCatalog() throws Exception {
        JSONObject root = new JSONObject(json);
        for (GlassConfig.Component c : GlassConfig.Component.values()) {
            JSONObject group = root.getJSONObject(c.name().toLowerCase(Locale.ROOT));
            for (GlassConfig.Material m : GlassConfig.Material.values()) {
                group.getJSONObject(m.name().toLowerCase(Locale.ROOT));
                assertNotSame(config.resolve(c, m).style, config.resolve(c, m).style);
                assertEquals(m == CLEAR, config.resolve(c, m).style.variant == GlassStyle.Variant.CLEAR);
            }
        }
    }

    @Test public void sparseOverride() throws Exception {
        GlassConfig next = config.override("{\"button\":{\"common\":{\"shine\":0.1},\"clear\":{\"blur\":23}}}");
        assertEquals(23, next.resolve(BUTTON, CLEAR).style.blurDp, 0);
        assertEquals(0.1f, next.resolve(BUTTON, TINTED).style.shine, 0);
        assertEquals(config.resolve(BUTTON, REGULAR).style.blurDp, next.resolve(BUTTON, REGULAR).style.blurDp, 0);
        assertEquals(config.resolve(PANEL, CLEAR).style.blurDp, next.resolve(PANEL, CLEAR).style.blurDp, 0);
        assertEquals(config.resolve(BUTTON, CLEAR).ink, next.resolve(BUTTON, CLEAR).ink);
    }

    @Test public void cornerSmoothingFitsAvailableSpace() throws Exception {
        assertEquals(0.68f, config.resolve(DIALOG, REGULAR).style.cornerSmoothing, 0);
        GlassConfig custom = config.override("{\"panel\":{\"clear\":{\"smoothing\":1}}}");
        assertEquals(1f, custom.resolve(PANEL, CLEAR).style.cornerSmoothing, 0);
        assertEquals(0.62f, custom.resolve(PANEL, REGULAR).style.cornerSmoothing, 0);
        assertThrows(JSONException.class, () ->
                config.override("{\"dialog\":{\"common\":{\"smoothing\":1.1}}}"));
        assertEquals(0, ContinuousCorners.fit(160, 48, 24, 1), 0);
        assertEquals(0.5f, ContinuousCorners.fit(160, 72, 24, 1), 0);
        assertEquals(1, ContinuousCorners.fit(160, 96, 24, 1), 0);
    }

    @Test public void editsAreIsolated() {
        GlassConfig.Preset p = config.resolve(SEGMENTS, CLEAR);
        int original = p.fill;
        p.fill = 42;
        GlassConfig edited = config.with(SEGMENTS, CLEAR, p);
        p.fill = 43;
        assertEquals(original, config.resolve(SEGMENTS, CLEAR).fill);
        assertEquals(42, edited.resolve(SEGMENTS, CLEAR).fill);
    }

    @Test public void capsuleEasesAlongLongEdgeAndCollapsesToCircle() {
        assertEquals(0.58f, ContinuousCorners.capsuleFit(330, 64, 0.58f), 0);
        assertEquals(0.25f, ContinuousCorners.capsuleFit(80, 64, 0.58f), 0);
        assertEquals(0f, ContinuousCorners.capsuleFit(64, 64, 0.58f), 0);
        assertEquals(0f, ContinuousCorners.capsuleFit(64, 0, 1f), 0);
        assertEquals(0f, ContinuousCorners.capsuleFit(330, 64, 0f), 0);
    }

    @Test public void everyPresetOptsIntoSmoothing() {
        for (GlassConfig.Component c : GlassConfig.Component.values()) {
            for (GlassConfig.Material m : GlassConfig.Material.values()) {
                float amount = config.resolve(c, m).style.cornerSmoothing;
                assertTrue(c.name() + "/" + m.name(), amount > 0 && amount <= 1);
            }
        }
    }

    @Test public void rejectsInvalidInput() {
        for (String invalid : new String[]{"{\"typo\":{}}", "{\"button\":{\"dark\":{}}}",
                "{\"button\":{\"clear\":{\"blur\":-1}}}", "{\"slider\":{\"common\":{\"fill\":\"red\"}}}",
                "{\"panel\":{\"clear\":{\"shnie\":1}}}"}) {
            assertThrows(JSONException.class, () -> config.override(invalid));
        }
    }
}
