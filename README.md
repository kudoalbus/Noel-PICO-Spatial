# 雪夜奇树 · Noël

伸出食指接住一场雪，轻轻一推，在自己的房间里种出一棵会发光的圣诞树。

![雪夜奇树宣传海报](docs/Noel-Poster.jpg)

**PICO Space Pro**　·　Kotlin + PICO Spatial SDK　·　1.0.1

[下载体验版 APK](https://github.com/kudoalbus/Noel-PICO-Spatial/releases/download/v1.0.1/Noel-PICO-1.0.1.apk)　·　[原始提示词图片](docs/original-prompt.jpg)　·　[作品图标](app/src/main/res/drawable-nodpi/noel.png)　·　[六张玩法图](docs/Gameplay)

## 从桌面到房间

打开应用，桌面上会出现一棵亮着灯的小树。拖动、旋转或双手缩放，把它摆到喜欢的位置。轻点「缤纷」可以在缤纷、暖金和冰蓝三种灯色之间切换。

点「进入房间」，戴着头显也能看见身边的家具。让雪花在指尖聚拢，向前轻推，17 层覆雪的枝条便从地面逐层展开。向左挥手拂雪，向右挥手点灯。捏住蝴蝶结或拐杖糖，转动手腕，看看它的另一面。松开手，挂饰就会飞回枝头。

## 玩法

| 01 · 指尖聚雪 | 02 · 拂雪见青 |
| --- | --- |
| ![伸出食指聚雪，再向前轻推](docs/Gameplay/01-Gather.jpg) | ![向左挥手，树转一圈](docs/Gameplay/02-Reveal.jpg) |
| **03 · 挥手点灯** | **04 · 摘下蝴蝶结** |
| ![右挥点灯](docs/Gameplay/03-Illuminate.jpg) | ![捏取装饰品](docs/Gameplay/04-Pinch.jpg) |
| **05 · 转腕细看** | **06 · 再下一场雪** |
| ![手腕带动挂饰转动](docs/Gameplay/05-Turn.jpg) | ![双手捏合重置降雪](docs/Gameplay/06-Snowfall.jpg) |

这些玩法图取自 1.0.1 在 PICO Space Pro 上运行的场景。取景模式使用不透明背景和固定构图，后期添加底色与玩法文字，避免展示真实住宅。普通体验使用房间透视。顶部海报和应用图标为 AI 辅助创作的宣传视觉。

## 安装与设置

- 下载上方 APK，使用 PICO 开发工具或 ADB 安装。测试设备为 PICO Space Pro，系统版本 6.3.0。体验包使用 Android 调试签名，包名为 `studio.evergreen.noel`。
- 首次进入房间时，请允许手部追踪。没有该权限时，仍可用面板上的「召唤」「旋转」「点灯」和「全亮预览」观看动画。
- 默认落点在前方 3.35 米，树高 4.54 米。可在「设置」中改为 1.8 或 2.4 米。为便于在房间里走动，请面向开阔的地面召唤树木。放置时不会自动避开家具。
- 如需记住房间中的树位，可点击「存树位」，按系统提示允许空间数据后再保存。下次进入时应用尝试恢复锚点。未能定位时，点「放到面前」可重新放置。应用不需要联网，不会保存相机画面。

## 编译

使用 JDK 17、Android SDK 35、Gradle 8.13、Kotlin 2.1.20 和 PICO Spatial SDK BOM 6.3.4。设置 `ANDROID_HOME` 后，在项目根目录运行以下命令。

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n studio.evergreen.noel/.LaunchActivity
```

从源码编译的 APK 使用开发者自己的调试签名。不同签名不能直接覆盖安装。

## 工程与素材

- [App.kt](app/src/main/java/studio/evergreen/noel/App.kt) 注册共享空间立体窗口和独占空间 Stage。[Scene.kt](app/src/main/java/studio/evergreen/noel/Scene.kt) 负责面板、切换和帧更新。
- [Show.kt](app/src/main/java/studio/evergreen/noel/Show.kt) 处理手部追踪、头部朝向、地面与空间锚点。[Motion.kt](app/src/main/java/studio/evergreen/noel/Motion.kt) 定义挥手识别、捏合阈值和动画时序。
- [Forest.kt](app/src/main/java/studio/evergreen/noel/Forest.kt) 驱动积雪、松枝回弹、点灯和挂饰归位。2,400 颗灯分成 560 颗外围灯、1,480 颗内层灯和 360 颗换色灯，采用分组发光网格和光晕。20 件可拿取的挂饰独立控制。
- [forest.mjs](tools/forest.mjs) 使用固定种子生成树和装饰的几何、材质与初始坐标。资源已打包，编译应用无需 Node.js。修改造型后，可用 Node.js 18 或更高版本运行 `node tools/forest.mjs` 重新生成。
- 设计起点是 [Christmas Tree 原始提示词图](docs/original-prompt.jpg)。原图指定 Unity，本项目用 Kotlin 和 PICO Spatial SDK 重新实现了空间场景和手势交互，另加入共享空间小树。图片保留原始画面，已移除照片元数据。

## 复现演示

在调试版中，使用 `adb shell am start -S -n studio.evergreen.noel/.LaunchActivity --ez rehearsal true` 可运行合成关节轨迹回归。保持头显唤醒约半分钟，用 `adb logcat -s Noel:I` 查看结果。通过时输出 `Rehearsal complete=true`。

使用 `--ei still 1` 至 `--ei still 6` 替换上述演示参数，可进入六个宣传取景状态。取景模式冻结交互阶段并调整构图，不请求手部追踪数据。结束后使用 `adb shell am start -S -n studio.evergreen.noel/.LaunchActivity` 恢复普通体验。
