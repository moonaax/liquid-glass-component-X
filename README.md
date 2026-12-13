# Glisse Android

Native liquid glass components for Android Views, written in Java.

Glisse Android 是一个基于传统 Android View 的实验性玻璃组件库。把动态背景放进 `GlassScene`，让面板、按钮和滑块从同一背景采样。应用层使用公开 API，无需修改系统。

[接入与组件](android/README.md) · [开发路线图](ROADMAP.md) · [贡献指南](CONTRIBUTING.md)

| Regular | Clear | Tinted |
| --- | --- | --- |
| ![常规材质](docs/regular.png) | ![清透材质](docs/clear.png) | ![着色材质](docs/tinted.png) |

## 运行 Demo

用 Android Studio 打开 [android](android/) 目录，或在安装 JDK 17 和 Android SDK 36 后执行以下命令。Windows 下用 `.\gradlew.bat` 替换 `./gradlew`。

```sh
cd android
./gradlew :app:assembleDebug :glisse:assembleRelease
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

点击 **Play background** 播放背景动画，切换 **Regular / Clear / Tinted** 对比同一场景。长按滑块并拖动，可以观察玻璃镜头如何采样轨道和移动中的背景。

## 渲染能力

| Android 版本 | 开启硬件加速并调用 setLiveBackground 后 |
| --- | --- |
| 13+ · API 33+ | RenderNode 与 RenderEffect 模糊，AGSL 边缘折射与色散 |
| 12 / 12L · API 31–32 | RenderNode 与 RenderEffect 模糊，保留着色和边缘光 |
| 7–11 · API 24–30 | Bitmap 快照与 CPU 模糊，动态背景开销较高 |

玻璃只采样指定背景子树。独立 SurfaceView、其他窗口和前景玻璃之间的递归折射暂不支持。实际性能取决于设备、玻璃覆盖面积和背景更新频率。

## 使用组件库

- [android/glisse](android/glisse/) 提供玻璃容器、按钮、开关、滑杆、分段选择器、输入框和进度控件。
- [android/app](android/app/) 展示如何设置实时背景和统一切换材质。
- 在本工程内使用 `implementation project(':glisse')`。其他项目可将构建出的 `android/glisse/build/outputs/aar/glisse-release.aar` 放到应用的 `libs/`，再添加 `implementation files('libs/glisse-release.aar')`。

## 来源与许可

本项目移植并扩展了 Kelvin Zhang 的 [glisse](https://github.com/0kzh/glisse/tree/91ea5e93786588b57c952ba28add1a4192caecc0) 光学模型与组件设计，保留上游 [MIT 许可](LICENSE)。Gradle Wrapper 按其原有 Apache 2.0 许可分发。仓库可独立构建，无需下载 Web 项目。
