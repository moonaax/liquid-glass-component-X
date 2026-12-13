package com.glisse.demo;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.animation.LinearInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import com.glisse.liquid.GlassButton;
import com.glisse.liquid.GlassPalette;
import com.glisse.liquid.GlassSegmentedControl;
import com.glisse.liquid.GlassSlider;
import com.glisse.liquid.GlassScene;
import com.glisse.liquid.GlassStyle;
import com.glisse.liquid.GlassSwitch;
import com.glisse.liquid.GlassTextField;
import com.glisse.liquid.GlassView;

public class MainActivity extends Activity {

    private ObjectAnimator artSpin;
    private ValueAnimator motion;
    private boolean playing;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
        setContentView(R.layout.activity_main);
        // The wallpaper is dark: light status and navigation bar icons.
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        final GlassPalette palette = GlassPalette.of(this);
        final View scroll = findViewById(R.id.scroll);
        ((GlassScene) findViewById(R.id.scene)).setLiveBackground(findViewById(R.id.live_background));
        View wallpaper = findViewById(R.id.wallpaper);
        motion = ValueAnimator.ofFloat(0f, 1f);
        motion.setDuration(4800);
        motion.setRepeatMode(ValueAnimator.REVERSE);
        motion.setRepeatCount(ValueAnimator.INFINITE);
        motion.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            wallpaper.setScaleX(1f + 0.35f * t);
            wallpaper.setScaleY(1f + 0.35f * t);
            wallpaper.setTranslationX(wallpaper.getWidth() * 0.16f * t);
            wallpaper.setTranslationY(-wallpaper.getHeight() * 0.12f * t);
        });
        findViewById(R.id.badge).setOnClickListener(v -> {
            if (motion.isPaused()) motion.resume();
            else if (motion.isStarted()) motion.pause();
            else motion.start();
            text(R.id.badge_text).setText(motion.isPaused() ? "Play background" : "Pause background");
        });
        applyInsets(scroll);

        tint(R.id.heart, palette.destructive);
        tint(R.id.play, 0xFFFFFFFF);
        final GlassSegmentedControl segments = findViewById(R.id.segments);
        segments.setItems("Regular", "Clear", "Tinted");
        segments.setOnSegmentChangeListener((control, index) -> applyMaterial(index));
        final GlassSwitch wifi = findViewById(R.id.switch_wifi);
        wifi.setChecked(true, false);

        final GlassSlider slider = findViewById(R.id.slider);
        slider.setProgress(0.62f);
        final GlassSlider playerSlider = findViewById(R.id.player_slider);
        playerSlider.setProgress(0.34f);

        final GlassTextField search = findViewById(R.id.search);
        search.setHint("Search glass");

        // The playing state spins the record, as a turntable would.
        final ImageView art = findViewById(R.id.art);
        final ImageView play = findViewById(R.id.play);
        findViewById(R.id.play_bg).setOnClickListener(v -> {
            playing = !playing;
            play.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
            if (playing) {
                artSpin = ObjectAnimator.ofFloat(art, View.ROTATION, 0f, 360f);
                artSpin.setDuration(6000);
                artSpin.setRepeatCount(ValueAnimator.INFINITE);
                artSpin.setInterpolator(new LinearInterpolator());
                artSpin.start();
            } else if (artSpin != null) {
                artSpin.cancel();
            }
        });

        for (int id : dockIds) {
            findViewById(id).setOnClickListener(v -> {
                selectedTab = v.getId();
                updateDock();
            });
        }
        int initial = savedInstanceState == null ? 0 : savedInstanceState.getInt("material");
        segments.setSelectedIndex(initial, false);
        applyMaterial(initial);
    }

    @Override protected void onStop() {
        if (motion.isStarted()) {
            motion.pause();
            text(R.id.badge_text).setText("Play background");
        }
        super.onStop();
    }

    @Override protected void onDestroy() {
        motion.cancel();
        super.onDestroy();
    }

    private final int[] dockIds = {R.id.dock_home, R.id.dock_search, R.id.dock_library, R.id.dock_person};
    private int selectedTab = R.id.dock_home;
    private int material;

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putInt("material", material);
        super.onSaveInstanceState(state);
    }

    private GlassStyle surface() {
        if (material == 1) return GlassStyle.clear().color(0x78081019);
        if (material == 2) return GlassStyle.glass().blur(12f).color(0xB523419C)
                .bend(0.55f).dispersion(0.12f);
        return GlassStyle.glass().bend(0.65f).dispersion(0.18f);
    }

    private void applyMaterial(int index) {
        material = index;
        GlassPalette palette = GlassPalette.of(this);
        int ink = index == 0 ? palette.foreground : 0xFFFFFFFF;
        int secondary = withAlpha(ink, index == 0 ? 170 : 225);
        for (int id : new int[]{R.id.player, R.id.panel}) {
            ((GlassView) findViewById(id)).setStyle(surface().radius(26f));
        }
        for (int id : new int[]{R.id.badge, R.id.avatar, R.id.dock}) {
            ((GlassView) findViewById(id)).setStyle(surface().capsule(true));
        }
        for (int id : new int[]{R.id.song, R.id.wifi_label, R.id.brightness_label, R.id.badge_text}) {
            text(id).setTextColor(ink);
        }
        for (int id : new int[]{R.id.panel_title, R.id.artist, R.id.time_played, R.id.time_total}) {
            text(id).setTextColor(secondary);
        }
        for (int id : new int[]{R.id.avatar_icon, R.id.prev, R.id.next, R.id.wifi_icon, R.id.sun_icon}) {
            tint(id, secondary);
        }
        ((GlassSegmentedControl) findViewById(R.id.segments)).setLabelColors(palette.segmentLabel, secondary);
        // Keep the track visible through the moving lens in all three finishes.
        GlassStyle lens = surface().capsule(true).blur(index == 1 ? 1.5f : 2.5f)
                .color(index == 1 ? 0x20FFFFFF : index == 2 ? 0x604D70E6 : 0x55FFFFFF)
                .bend(0.44f).dispersion(0.1f);
        ((GlassSwitch) findViewById(R.id.switch_wifi)).setStyle(lens);
        ((GlassSlider) findViewById(R.id.slider)).setStyle(lens);
        ((GlassSlider) findViewById(R.id.player_slider)).setStyle(lens);
        GlassTextField search = findViewById(R.id.search);
        search.setStyle(surface());
        search.setTextColor(ink);
        search.setHintTextColor(secondary);
        GlassButton cancel = findViewById(R.id.button_cancel);
        cancel.setStyle(surface());
        cancel.setTextColor(ink);
        GlassStyle accent = surface().capsule(true).color(index == 1 ? 0xB50061CC
                : index == 2 ? 0xD84451D9 : palette.fill);
        ((GlassView) findViewById(R.id.play_bg)).setStyle(accent);
        GlassButton primary = findViewById(R.id.button_continue);
        primary.setStyle(accent);
        primary.setTextColor(0xFFFFFFFF);
        updateDock();
    }

    private void updateDock() {
        GlassPalette palette = GlassPalette.of(this);
        int ink = material == 0 ? palette.foreground : 0xFFFFFFFF;
        for (int id : dockIds) {
            ImageView icon = findViewById(id);
            boolean selected = id == selectedTab;
            icon.setSelected(selected);
            android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
            pill.setCornerRadius(1000f);
            pill.setColor(ink == 0xFFFFFFFF ? 0x38FFFFFF : 0x18000000);
            icon.setBackground(selected ? pill : null);
            tint(id, selected && material == 0 ? palette.fill : ink);
        }
    }
    private TextView text(int id) {
        return findViewById(id);
    }

    private void tint(int id, int color) {
        final ImageView view = findViewById(id);
        view.setColorFilter(color);
    }

    private static int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private void applyInsets(View scroll) {
        final int start = scroll.getPaddingStart();
        final int end = scroll.getPaddingEnd();
        final int top = scroll.getPaddingTop();
        final int bottom = scroll.getPaddingBottom();
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int insetTop = 0;
            int insetBottom = 0;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                final Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                insetTop = bars.top;
                insetBottom = bars.bottom;
            } else {
                insetTop = insets.getSystemWindowInsetTop();
                insetBottom = insets.getSystemWindowInsetBottom();
            }
            v.setPaddingRelative(start, top + insetTop, end, bottom + insetBottom);
            return insets;
        });
    }
}
