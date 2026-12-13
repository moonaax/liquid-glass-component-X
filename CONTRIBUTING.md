# 参与开发

使用 JDK 17、Android SDK 36 和仓库自带的 Gradle Wrapper。从仓库根目录运行以下检查。Windows 请使用 `.\gradlew.bat`。

```sh
cd android
./gradlew :glisse:lintDebug :app:lintDebug :glisse:assembleRelease :app:assembleDebug
```

修改渲染或交互时，请在 PR 中说明设备、Android 版本、刷新率、材质模式和复现手势。提供变更前后的同位置截图，性能相关改动请附测试场景与帧时间统计。

- 依次切换 Regular、Clear、Tinted，检查前景文字和滑动取样。
- 播放背景，按住滑块，确认镜头内纹理同步更新。拖到 0%、50%、100%，检查填充和两端圆角。
- 从滑杆区域上下滚动，确认不会误改进度。暂停动画后检查空闲刷新。
- 修改兼容路径时，请标明实际测试的 API 等级和未覆盖的设备。

提交前运行 `git diff --cached --check`，请勿提交签名密钥、个人配置、未授权的壁纸或含个人信息的截图。
