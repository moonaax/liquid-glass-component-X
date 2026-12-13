# glisse → Android（传统 Java View）

把 [0kzh/glisse](https://github.com/0kzh/glisse)（Web 上的 iOS 26 Liquid Glass）的玻璃材质与控件，移植成 **Android 原生 Java View**：没有 Compose，也没有 WebView，只用 `View` / `ViewGroup` + `Canvas`（API 33+ 用 AGSL `RuntimeShader`）。

[项目首页](../README.md) · [开发路线图](../ROADMAP.md)

## 快速开始

```bash
cd android
./gradlew :app:assembleDebug        # 或直接用 Android Studio 打开 android/
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

要求：JDK 17+、Android SDK 36。Gradle 8.12 / AGP 8.9.1，`minSdk 24`。

## 用法

将背景放在 `GlassScene` 的第一个直接子 View 中，将玻璃放在后续子树。Demo 左上角的 Play background 可播放或暂停背景动画。

```xml
<com.glisse.liquid.GlassScene xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/scene"
    android:layout_width="match_parent"
    android:layout_height="match_parent">

    <ImageView android:id="@+id/live_background" android:src="@drawable/wallpaper_sky"
        android:layout_width="match_parent"
        android:layout_height="match_parent" />

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical">

        <com.glisse.liquid.GlassView
            android:id="@+id/panel"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:padding="18dp" />

        <com.glisse.liquid.GlassButton
            android:id="@+id/button"
            android:layout_width="wrap_content"
            android:layout_height="46dp" />
    </LinearLayout>
</com.glisse.liquid.GlassScene>
```

```java
GlassView panel = findViewById(R.id.panel);
panel.setStyle(GlassStyle.glass().radius(26));      // 常规玻璃
panel.setStyle(GlassStyle.clear().radius(26));      // 清透玻璃
panel.setStyle(GlassStyle.glass().tint(0xFF3E6DFF)); // 着色玻璃

GlassButton button = findViewById(R.id.button);
button.setText("Continue");
button.setVariant(GlassButton.Variant.FILLED);
button.setTint(0xFF0088FF);
```

在 setContentView 后启用实时背景。背景可以是铺满场景的单个 ImageView，也可以是包含多个普通 View 的 FrameLayout。请把玻璃控件留在背景子树外。

```java
GlassScene scene = findViewById(R.id.scene);
scene.setLiveBackground(findViewById(R.id.live_background));
```

### 组件

| 类 | 对应 glisse | 说明 |
|---|---|---|
| `GlassView` | `Glass` | 玻璃容器，内部可放任意 View |
| `GlassButton` | `Button` | `GLASS` / `TINTED` / `FILLED` 三种变体，按下高光 |
| `GlassSwitch` | `Switch` | 胶囊轨道 + 玻璃镜头，滑块带弹性回弹 |
| `GlassSlider` | `Slider` | 轨道高亮填充，按下时玻璃 knob 放大 |
| `GlassSegmentedControl` | `SegmentedControl` | 凹槽 + 滑动白色玻璃指示块 |
| `GlassTextField` | `Input` / `SearchField` | 带放大镜图标的输入框 |
| `GlassProgress` | `Progress` | 玻璃胶囊 + 填充 |
| `GlassSpinner` | `Spinner` | iOS 八叶 spinner |
| `GlassPainter` | `lens.ts` / `optics.ts` | 渲染核心，可单独用于自绘控件 |
| `GlassScene` | 页面 backdrop | 实时背景节点或兼容快照 |
| `GlassStyle` / `GlassPalette` | CSS 变量 | 材质参数与浅/深色配色 |

`GlassStyle` 常用参数参考 glisse，Clear 已针对 Android 调整：

| 参数 | 值 | glisse 出处 |
|---|---|---|
| 折射带宽 `depthShare` × 短边，上限 `maxDepthDp` | 0.3 × min(w,h)，≤ 36dp | `GLASS.depth / maxDepth` |
| 弯曲强度 `bend`（× 带宽） | 1（即 2 × 带宽） | `GLASS.strength = 2` |
| 色散 `dispersion` | 0.6（红比蓝多弯 12%） | `GLASS.dispersion` |
| 模糊 `blurDp`（regular / field / clear） | 16 / 3 / 4 | `--lg-blur` |
| 饱和度 / 亮度 | 1.5 / 1 | `--lg-saturate` / `--lg-gain` |
| 玻璃底色（浅 / 深） | `#99FFFFFF` / `#9E282828` | `--lg-glass` |
| 场域玻璃（按钮、输入框） | `#80FCFCFC`，饱和 1.95，shine 0.5 | `--lg-field-*` |
| 边缘线 | 0.5dp，黑 8%（深色白 8%） | `--lg-edge` |
| 高光 | 1.22dp，浅色 0.3 / 深色 0.13 | `rimMap` / `RIM_WIDTH` |

## 实时 GPU 渲染管线

启用 setLiveBackground 且开启硬件加速时，API 31+ 将背景绘制指令录入 RenderNode，屏幕和各玻璃区域引用同一个节点。每个玻璃区域按模糊半径选择分辨率，保留采样边距，在局部节点上应用 RenderEffect。API 33+ 额外串联 AGSL 折射和色散。滚动时更新区域位置，背景动画由系统绘制树传播。背景无需逐帧回读 Bitmap。阴影和边缘贴图仍有独立缓存。

只采样指定的背景子树，不含其他前景兄弟或独立 SurfaceView。Demo 使用固定在场景原点的全屏容器，动画施加在内部壁纸上。API 30 及以下和软件画布使用快照兼容路径。setFixedBackdropBefore 仍可用于静态背景。

## 快照兼容管线

```
GlassScene
 ├─ capture()            内容一变就把非玻璃内容重绘进 0.5× 快照（玻璃 View 在绘制时跳过自身）
 └─ dispatchDraw()
      ├─ 普通内容正常绘制
      └─ 玻璃 View：
           snapshot(host, pad)   从快照裁出玻璃区域 + 周边（折射要取样到玻璃外）
           underlay              （可选）把开关轨道/滑杆轨道画进去
           stack blur            frost（3 次 box blur ≈ 高斯）
           refraction
             API 33+ : AGSL RuntimeShader，逐像素按 bezel 曲线取样，7 点色散
             API <33 : 只画磨砂（无折射）
           glass tint → rim light → press highlight
```

- **折射曲线**是 glisse 的 `BEZEL` 表：把 n=1.5 的斯涅尔折射套在 squircle 斜面上，从边缘 1 平滑衰减到内侧 0（`GlassShader.bezelCurve`）。
- **色散**复刻 `optics.ts`：沿弯曲方向取 7 个样本，红偏远端、蓝偏近端。
- **Rim light** 由 `GlassRim` 按 `refraction.ts` 的 `rimMap` / `alongRimMap` 逐像素生成位图：玻璃是左上斜向高光 + 角落 √2，场域玻璃是上下沿高光 + 内部辉光。
- **快照是实时的**：`GlassScene` 在 `onDescendantInvalidated`（非玻璃子 View 失效）时重拍快照。
- **关键**：重拍之后必须让所有玻璃 View `invalidate()` 重新录制 display list —— 它们的绘制指令里引用的是上一张快照 bitmap，不重录就会一直显示旧背景，这就是「点了才刷新」的根因。
- 玻璃自己的动画（滑杆 thumb 位移）不需要重拍场景，只重录它自己的 display list。
- 静止时没有额外帧：模拟器/真机 `dumpsys gfxinfo` 帧数不增长。

## 限制 / 后续

- **低版本**（API 24–32）保留磨砂、着色和边缘光，但不做折射：`drawBitmapMesh` / `drawVertices` 在 Skia 上会出现矩形接缝与空白，宁愿少一层效果也不出 bug。
- 兼容路径的快照是 0.5× 的，Clear 玻璃（几乎不模糊）会略软；需要极致清晰可把 `GlassScene.CAPTURE_SCALE` 调到 1。
- 尚未移植：`Sidebar`、`Menu` / `ContextMenu`、`Dialog` / `Modal` / `Sheet`、`Combobox` / `Select`、`Stepper`、`Checkbox` / `RadioGroup`、`TabBar` / `Toolbar`，以及 glisse 的 spring 物理（目前用 `OvershootInterpolator` 近似）。
- 玻璃叠玻璃（玻璃面板里的按钮）可用，但按钮取样的是面板背后的内容，而不是面板本身。
- 文字没有做 glisse 的“ink”色散（`LensOptions.ink`），因为 Android 的文字由子 View 绘制。
