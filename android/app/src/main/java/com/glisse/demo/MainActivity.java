package com.glisse.demo;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

import com.glisse.liquid.*;
import com.glisse.liquid.GlassConfig.Component;
import com.glisse.liquid.GlassConfig.Material;

import java.util.Locale;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static com.glisse.liquid.GlassConfig.Component.*;

/** Interactive catalog. Optical defaults live in the library's raw JSON resource. */
public class MainActivity extends Activity {
    private static final int WHITE = 0xFFFFFFFF, MUTED = 0xC0E3EEFF, BLUE = 0xFF93DCFF;
    private static final String[] FINISHES = {"Regular", "Clear", "Tinted"};
    private static final String[] TITLES = {"组件库", "材质对比", "实验室"};
    private static final String[] NAMES = {"玻璃面板", "按钮", "开关", "滑杆", "分段选择",
            "输入框", "进度条", "加载指示器", "底部导航", "导航选中块", "对话框"};
    private static final String[] TYPES = {"GlassView", "GlassButton", "GlassSwitch", "GlassSlider",
            "GlassSegmentedControl", "GlassTextField", "GlassProgress", "GlassSpinner", "GlassTabBar", "Tab lens", "GlassDialog"};

    private LinearLayout content;
    private ScrollView scroll;
    private GlassTabBar dock;
    private GlassConfig config, defaults;
    private Material material = Material.REGULAR;
    private Component component = BUTTON;
    private int page = -1;
    private ValueAnimator motion;
    private TextView motionButton;
    private boolean checked = true;
    private float slider = 0.58f;
    private int segment = 1;
    private TextView panelLabel;
    private final java.util.List<View> galleryViews = new java.util.ArrayList<>();
    private String query = "";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        setContentView(R.layout.activity_main);
        defaults = config = GlassConfig.load(this);
        content = findViewById(R.id.content);
        scroll = findViewById(R.id.scroll);
        dock = findViewById(R.id.dock);
        GlassScene scene = findViewById(R.id.scene);
        scene.setLiveBackground(findViewById(R.id.live_background));
        setupMotion(findViewById(R.id.wallpaper));
        applyInsets(scroll);
        dock.addTab(R.drawable.ic_library, "组件");
        dock.addTab(R.drawable.ic_sun, "材质");
        dock.addTab(R.drawable.ic_controls, "实验室");
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> dock.onContentScroll(y, oldY));
        dock.setListener((index, same) -> {
            if (page == index) {
                scroll.smoothScrollTo(0, 0);
                dock.setMinimized(false);
                return;
            }
            int old = page;
            page = index;
            build(false);
            if (old >= 0) {
                content.setAlpha(0.4f);
                content.animate().alpha(1f).setDuration(200).start();
            }
        });
        if (state != null) {
            material = Material.valueOf(state.getString("material"));
            component = Component.valueOf(state.getString("component"));
            checked = state.getBoolean("checked");
            slider = state.getFloat("slider");
            segment = state.getInt("segment");
            query = state.getString("query", "");
        }
        dock.select(state == null ? 0 : state.getInt("page"), false);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("page", page);
        state.putString("component", component.name());
        state.putString("material", material.name());
        state.putBoolean("checked", checked);
        state.putFloat("slider", slider);
        state.putInt("segment", segment);
        state.putString("query", query);
        super.onSaveInstanceState(state);
    }

    private void build(boolean keepScroll) {
        int y = keepScroll ? scroll.getScrollY() : 0;
        if (getCurrentFocus() instanceof EditText) {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(scroll.getWindowToken(), 0);
            getCurrentFocus().clearFocus();
        }
        panelLabel = null;
        galleryViews.clear();
        content.removeAllViews();
        config.apply(dock, material);
        LinearLayout head = line();
        TextView brand = text("GLISSE   /   ANDROID", 11, BLUE);
        brand.setLetterSpacing(0.13f);
        head.addView(brand, weight(36));
        motionButton = chip(motion.isRunning() && !motion.isPaused() ? "Ⅱ  暂停背景" : "▷  动态背景");
        motionButton.setOnClickListener(v -> toggleMotion());
        head.addView(motionButton, WRAP_CONTENT, dp(36));
        add(head, 0);
        if (page == 2) brand.setText("GLISSE   /   实验室");
        else add(text(TITLES[page], 32, WHITE), 8);
        if (page != 1) {
            GlassSegmentedControl modes = new GlassSegmentedControl(this);
            modes.setItems(FINISHES);
            modes.setSelectedIndex(material.ordinal(), false);
            config.apply(modes, material);
            modes.setOnSegmentChangeListener((v, i) -> {
                material = Material.values()[i];
                if (page != 0) {
                    build(true);
                    return;
                }
                config.apply(modes, material);
                config.apply(dock, material);
                for (View view : galleryViews) config.apply(view, material);
                if (panelLabel != null) panelLabel.setTextColor(config.resolve(PANEL, material).ink);
            });
            add(modes, page == 2 ? 10 : 16);
        }
        if (page == 0) catalog();
        else {
            TextView chooser = chip(NAMES[component.ordinal()] + "    ·    " + TYPES[component.ordinal()] + "    ▾");
            chooser.setOnClickListener(this::chooseComponent);
            add(chooser, 10, 42);
            if (page == 1) compare();
            else editor();
        }
        if (!keepScroll) dock.setMinimized(false);
        scroll.scrollTo(0, y);
    }

    private void catalog() {
        heading("交互控件", "INPUT");
        pair(BUTTON, SWITCH);
        tile(SLIDER);
        tile(SEGMENTS);
        tile(TEXT_FIELD);
        heading("状态反馈", "FEEDBACK");
        pair(PROGRESS, SPINNER);
        heading("容器与导航", "LAYOUT");
        tile(DIALOG);
        tile(PANEL);
        tile(TAB_BAR);
    }

    private void heading(String name, String caption) {
        LinearLayout header = line();
        header.addView(text(name, 18, WHITE), weight(28));
        TextView small = text(caption, 10, MUTED);
        small.setLetterSpacing(0.13f);
        header.addView(small);
        add(header, 20);
    }

    private void pair(Component left, Component right) {
        LinearLayout pair = line();
        pair.addView(card(left, material, true), weight(-1));
        pair.addView(new View(this), dp(12), 1);
        pair.addView(card(right, material, true), weight(-1));
        add(pair, 10);
    }

    private void tile(Component c) { add(card(c, material, true), 10); }

    private LinearLayout card(Component c, Material finish, boolean gallery) {
        LinearLayout box = box();
        LinearLayout top = line();
        top.addView(text(gallery ? NAMES[c.ordinal()] : FINISHES[finish.ordinal()], 15, WHITE), weight(32));
        top.addView(text("›", 23, MUTED));
        if (!gallery) top.setContentDescription("调整" + NAMES[c.ordinal()] + " " + FINISHES[finish.ordinal()]);
        top.setOnClickListener(v -> openEditor(c, gallery ? material : finish));
        box.addView(top, MATCH_PARENT, dp(36));
        View sample = specimen(c, finish);
        if (gallery) galleryViews.add(sample);
        putPreview(box, sample, c);
        if (!gallery) {
            GlassConfig.Preset p = config.resolve(c, finish);
            String data = c == SEGMENTS ? "选中填充   " + hex(p.fill)
                    : c == SPINNER ? "颜色   " + hex(p.ink)
                    : String.format(Locale.ROOT, "模糊  %.1f dp    折射  %.2f    高光  %.2f", p.style.blurDp, p.style.bend, p.style.shine);
            box.addView(text(data, 12, MUTED), MATCH_PARENT, dp(28));
        }
        return box;
    }

    private void putPreview(LinearLayout box, View v, Component c) {
        FrameLayout holder = new FrameLayout(this);
        int height = c == PROGRESS ? 10 : c == SPINNER ? 27 : c == SEGMENTS ? 34 :
                c == PANEL ? 100 : c == TAB_BAR || c == TAB_LENS ? 64 : 44;
        int width = c == SWITCH ? 62 : c == SPINNER ? 27 : c == DIALOG ? 160 : c == BUTTON ? 120 : -1;
        holder.addView(v, new FrameLayout.LayoutParams(width < 0 ? -1 : dp(width), dp(height), Gravity.CENTER));
        box.addView(holder, MATCH_PARENT, dp(Math.max(64, height + 18)));
    }

    private View specimen(Component c, Material finish) {
        View v;
        switch (c) {
            case DIALOG:
                GlassButton launch = new GlassButton(this);
                launch.setText("打开对话框");
                launch.setOnClickListener(anchor -> {
                    Material selected = page == 1 ? finish : material;
                    GlassDialog dialog = new GlassDialog(this);
                    config.apply(dialog, selected);
                    dialog.setTitle("玻璃对话框");
                    dialog.setMessage(FINISHES[selected.ordinal()] + " 材质 · 轻点空白处或按钮收起");
                    dialog.setNegativeButton("取消", null);
                    dialog.setPositiveButton("确定", () ->
                            Toast.makeText(this, "已确认", Toast.LENGTH_SHORT).show());
                    dialog.show(findViewById(R.id.scene));
                });
                v = launch;
                break;
            case BUTTON:
                GlassButton button = new GlassButton(this);
                button.setText("轻点");
                button.setOnClickListener(b -> {
                    button.setText("已触发 ✓");
                    button.postDelayed(() -> button.setText("轻点"), 700);
                });
                v = button;
                break;
            case SWITCH:
                GlassSwitch toggle = new GlassSwitch(this);
                toggle.setChecked(checked, false);
                toggle.setOnCheckedChangeListener((control, value) -> checked = value);
                v = toggle;
                break;
            case SLIDER:
                GlassSlider bar = new GlassSlider(this);
                bar.setProgress(slider);
                bar.setOnValueChangeListener((control, value) -> slider = value);
                v = bar;
                break;
            case SEGMENTS:
                GlassSegmentedControl tabs = new GlassSegmentedControl(this);
                tabs.setItems("日", "周", "月");
                tabs.setSelectedIndex(segment, false);
                tabs.setOnSegmentChangeListener((control, i) -> segment = i);
                v = tabs;
                break;
            case TEXT_FIELD:
                GlassTextField field = new GlassTextField(this);
                field.setHint("输入文字");
                field.setFocusableInTouchMode(true);
                field.setText(query);
                field.addTextChangedListener(new android.text.TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    public void onTextChanged(CharSequence s, int start, int before, int count) { query = s.toString(); }
                    public void afterTextChanged(android.text.Editable s) {}
                });
                v = field;
                break;
            case PROGRESS:
                GlassProgress progress = new GlassProgress(this);
                progress.setProgress(0.64f);
                progress.setOnClickListener(b -> progress.setProgress(progress.getProgress() >= 1 ? 0.2f :
                        Math.min(1f, progress.getProgress() + 0.2f)));
                v = progress;
                break;
            case SPINNER: v = new GlassSpinner(this); break;
            case PANEL:
                GlassView panel = new GlassView(this);
                TextView label = text("GlassView", 16, config.resolve(PANEL, finish).ink);
                if (page == 0) panelLabel = label;
                label.setGravity(Gravity.CENTER);
                panel.addView(label, MATCH_PARENT, MATCH_PARENT);
                v = panel;
                break;
            default:
                GlassTabBar tabsDemo = new GlassTabBar(this);
                tabsDemo.addTab(R.drawable.ic_home, "首页");
                tabsDemo.addTab(R.drawable.ic_music, "音乐");
                tabsDemo.addTab(R.drawable.ic_search, "搜索");
                v = tabsDemo;
        }
        config.apply(v, finish);
        return v;
    }

    private void chooseComponent(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        for (Component c : Component.values()) menu.getMenu().add(0, c.ordinal(), c.ordinal(), NAMES[c.ordinal()]);
        menu.setOnMenuItemClickListener(item -> {
            component = Component.values()[item.getItemId()];
            build(false);
            return true;
        });
        menu.show();
    }

    private void openEditor(Component target, Material finish) {
        component = target;
        material = finish;
        dock.select(2, true);
    }

    private void compare() {
        for (Material m : Material.values()) add(card(component, m, false), 12);
    }

    private void editor() {
        GlassConfig.Preset p = config.resolve(component, material);
        View sample = specimen(component, material);
        LinearLayout preview = box();
        putPreview(preview, sample, component);
        add(preview, 8);
        if (component == DIALOG) add(text("调节后轻点按钮，预览弹出与收起效果。", 13, MUTED), 10);
        if (component == SLIDER || component == SWITCH || component == TAB_LENS)
            add(text("按住并拖动预览控件，查看折射和高光。", 13, MUTED), 10);
        LinearLayout controls = box();
        add(controls, 8);
        TextView code = text("", 12, MUTED);
        code.setTypeface(Typeface.MONOSPACE);
        code.setTextIsSelectable(true);
        Runnable refresh = () -> {
            config = config.with(component, material, p);
            config.apply(sample, material);
            if (component == TAB_BAR || component == TAB_LENS) config.apply(dock, material);
            code.setText(export(p));
        };
        GlassStyle s = p.style;
        tune(controls, "圆角平滑度", s.cornerSmoothing, 1, 100, v -> s.cornerSmoothing = v, refresh);
        if (component == SEGMENTS) {
            opacity(controls, "选中块", p.fill, value -> p.fill = value, refresh);
        } else if (component == SPINNER) {
            opacity(controls, "指示器", p.ink, value -> p.ink = value, refresh);
        } else {
            tune(controls, "模糊半径 · dp", s.blurDp, 64, 10, v -> s.blurDp = v, refresh);
            tune(controls, "折射强度", s.bend, 2, 100, v -> s.bend = v, refresh);
            tune(controls, "高光强度", s.shine, 1, 100, v -> s.shine = v, refresh);
            opacity(controls, "染色", s.color, value -> s.color = value, refresh);
        }

        code.setText(export(p));
        add(code, 8);
        LinearLayout actions = line();
        TextView reset = chip("恢复本项默认值");
        reset.setOnClickListener(v -> {
            config = config.with(component, material, defaults.resolve(component, material));
            build(true);
        });
        TextView copy = chip("复制 JSON");
        copy.setOnClickListener(v -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Glisse", code.getText()));
            if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, "配置已复制", Toast.LENGTH_SHORT).show();
        });
        actions.addView(reset, weight(42));
        actions.addView(new View(this), dp(10), 1);
        actions.addView(copy, weight(42));
        add(actions, 8);
        add(text("修改仅在本次演示中生效。", 12, MUTED), 10);
    }

    private String export(GlassConfig.Preset p) {
        String values = component == SEGMENTS ? "\"fill\":\"" + hex(p.fill) + "\""
                : component == SPINNER ? "\"ink\":\"" + hex(p.ink) + "\""
                : String.format(Locale.ROOT, "\"blur\":%.1f, \"bend\":%.2f, \"shine\":%.2f, \"color\":\"%s\"",
                        p.style.blurDp, p.style.bend, p.style.shine, hex(p.style.color));
        values += String.format(Locale.ROOT, ", \"smoothing\":%.2f", p.style.cornerSmoothing);
        return String.format(Locale.ROOT, "{\"%s\": {\"%s\": {%s}}}", component.name().toLowerCase(Locale.ROOT),
                material.name().toLowerCase(Locale.ROOT), values);
    }

    private interface Change { void set(float v); }

    private void opacity(LinearLayout parent, String name, int color, java.util.function.IntConsumer setter, Runnable refresh) {
        tune(parent, name + "不透明度", (color >>> 24) / 255f, 1, 255,
                v -> setter.accept((Math.round(v * 255) << 24) | (color & 0xFFFFFF)), refresh);
    }

    private void tune(LinearLayout parent, String name, float value, int max, int scale, Change change, Runnable refresh) {
        LinearLayout row = line();
        row.addView(text(name, 14, WHITE), weight(28));
        TextView number = text(String.format(Locale.ROOT, "%.2f", value), 14, BLUE);
        row.addView(number);
        parent.addView(row);
        SeekBar bar = new SeekBar(this);
        bar.setContentDescription(name);
        bar.setMax(max * scale);
        bar.setProgress(Math.round(value * scale));
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(BLUE));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(WHITE));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int i, boolean user) {
                if (!user) return;
                float v = i / (float) scale;
                number.setText(String.format(Locale.ROOT, "%.2f", v));
                change.set(v);
                refresh.run();
            }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        parent.addView(bar, MATCH_PARENT, dp(36));
    }

    private String hex(int color) { return String.format(Locale.ROOT, "#%08X", color); }
    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams weight(int height) {
        return new LinearLayout.LayoutParams(0, height < 0 ? WRAP_CONTENT : dp(height), 1);
    }
    private void add(View view, int gap) { add(view, gap, WRAP_CONTENT); }
    private void add(View view, int gap, int height) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH_PARENT, height < 0 ? height : dp(height));
        lp.topMargin = dp(gap);
        content.addView(view, lp);
    }
    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        if (size >= 18) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    private LinearLayout line() {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    private void surface(View v, int radius, int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        bg.setStroke(2, 0x35FFFFFF);
        v.setBackground(bg);
        v.setPadding(dp(14), dp(6), dp(14), dp(6));
    }
    private LinearLayout box() {
        LinearLayout l = new GlassLayer(this);
        l.setOrientation(LinearLayout.VERTICAL);
        surface(l, 22, 0x780D1A32);
        return l;
    }
    private TextView chip(String s) {
        TextView t = text(s, 13, WHITE);
        t.setGravity(Gravity.CENTER);
        surface(t, 24, 0x960F2341);
        return t;
    }

    private void setupMotion(View wallpaper) {
        motion = ValueAnimator.ofFloat(0f, 1f);
        motion.setDuration(4800);
        motion.setRepeatCount(ValueAnimator.INFINITE);
        motion.setRepeatMode(ValueAnimator.REVERSE);
        motion.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            wallpaper.setScaleX(1 + 0.35f * t);
            wallpaper.setScaleY(1 + 0.35f * t);
            wallpaper.setTranslationX(wallpaper.getWidth() * 0.16f * t);
            wallpaper.setTranslationY(-wallpaper.getHeight() * 0.12f * t);
        });
    }

    private void toggleMotion() {
        if (motion.isPaused()) motion.resume();
        else if (motion.isRunning()) motion.pause();
        else motion.start();
        motionButton.setText(motion.isPaused() ? "▷  动态背景" : "Ⅱ  暂停背景");
    }

    @Override protected void onStop() {
        if (motion.isRunning() && !motion.isPaused()) toggleMotion();
        super.onStop();
    }

    @Override protected void onDestroy() {
        motion.cancel();
        super.onDestroy();
    }



    private void applyInsets(View scroll) {
        int top = scroll.getPaddingTop();
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int status, bottom, keyboard;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                status = bars.top;
                bottom = bars.bottom;
                keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom;
            } else {
                status = insets.getSystemWindowInsetTop();
                keyboard = insets.getSystemWindowInsetBottom();
                bottom = Math.min(insets.getStableInsetBottom(), keyboard);
            }
            v.setPadding(0, top + status, 0, Math.max(bottom, keyboard));
            View field = getCurrentFocus();
            if (keyboard > bottom && field instanceof EditText) {
                field.post(() -> {
                    if (!field.hasFocus()) return;
                    int[] pos = new int[2];
                    field.getLocationInWindow(pos);
                    int dy = pos[1] + field.getHeight() + top - (v.getRootView().getHeight() - keyboard);
                    if (dy > 0) v.scrollBy(0, dy);
                });
            }
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) dock.getLayoutParams();
            if (lp.bottomMargin != bottom + dp(8)) {
                lp.bottomMargin = bottom + dp(8);
                dock.setLayoutParams(lp);
            }
            return insets;
        });
    }
}
