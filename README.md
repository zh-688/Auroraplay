# 拾光

面向 Android 手机与平板的原生媒体播放器（Kotlin + Jetpack Compose），兼容 TVBoxOS 配置，
支持 Java/JAR、QuickJS、Python 站源与弹幕。内嵌版：界面、Media3 播放器与各脚本运行时
都在同一个 APK 内，不再有插件拆分。

拾光基于开源项目 [Koreplay](https://github.com/ingriddaleusag-dotcom/Koreplay)
（作者劈卡）修改，以 GNU Affero General Public License v3.0 授权，见 LICENSE 与 NOTICE。
本仓库为修改版，不是 Koreplay 官方发布；请勿冒充官方。

## 构建

日常测试包（只跳过 R8/资源收缩与 Baseline 编译，dex/原生库压缩打包与正式包同口径；同包名同正式签名，可覆盖安装）：

```powershell
.\gradlew.bat :app-mobile:assembleRelease -PfastRelease=true
```

正式包（全套优化，发布前编这个）：

```powershell
.\gradlew.bat :app-mobile:assembleRelease
```

py-only 版（同工程只留 py 源，jar/js 宿主不进包；独立包名 `com.zh.auroraplay.pyonly`、
应用名「极光」，与完整版共存，共享 `Shiguang/sources` 里的 py 文件）：

```powershell
.\gradlew.bat :app-mobile:assembleRelease -PpyOnly=true -PfastRelease=true
```

无 py 版（同工程去掉 Python/Chaquopy，保留 jar/js/直连与本地配置包，包少约 11MB；
独立包名 `com.zh.auroraplay.shuguang`、应用名「曙光」，与拾光/极光共存。
py 站源与在线字幕搜索不可用，本地/内挂字幕保留）：

```powershell
.\gradlew.bat :app-mobile:assembleRelease -PnoPy=true -PfastRelease=true
```

Release 需要根目录 `keystore.properties` 指向签名 keystore（不入库）。
Debug：`.\gradlew.bat :app-mobile:assembleDebug`（独立包名 `.debug`，可与正式包共存）。

包名 `com.zh.auroraplay`，arm64-v8a，minSdk 35 / targetSdk 37。单测：`.\gradlew.bat :app-mobile:testDebugUnitTest`。

本应用不内置媒体源，也不托管或分发影视内容；第三方接口由用户自行配置并承担责任。
