<p align="center">
  <a href="kiju.png"><img src="kiju.png" width="156" height="156" alt="Koreplay 官方吉祥物可啾，一只头顶红黄天线、正挥着翅膀的蓝色小企鹅"></a>
</p>

<h1 align="center">Koreplay</h1>

<p align="center">
  <strong>为 Android 手机和平板设计的媒体播放器，兼容 TVBox 配置。</strong><br>
  按需安装播放器和扩展，自定义首页。
</p>

<p align="center">
  <a href="#快速开始"><img src="https://img.shields.io/badge/Android-8.0%2B-238636" alt="Android 8.0 及以上"></a>
  <a href="#开发指南"><img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-2F45FF" alt="Kotlin 与 Jetpack Compose"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-AGPL--3.0-6842C2" alt="AGPL-3.0"></a>
</p>

<p align="center">
  <a href="https://ingriddaleusag-dotcom.github.io/Koreplay-site/"><strong>官方网站</strong></a> ·
  <a href="https://github.com/ingriddaleusag-dotcom/Koreplay-site/releases/latest"><strong>下载安装包</strong></a> ·
  <a href="#快速开始">快速开始</a> ·
  <a href="#功能概览">功能概览</a> ·
  <a href="#常见问题">常见问题</a> ·
  <a href="#开发指南">开发指南</a> ·
  <a href="https://github.com/ingriddaleusag-dotcom/Koreplay-site/issues">反馈问题</a>
</p>

<p align="center">
  <em>这是 Koreplay 的官方吉祥物 <a href="kiju.png"><strong>可啾（Kiju）</strong></a>，一只头顶红黄小天线、钴蓝色小企鹅。</em>
</p>

## 快速开始

准备一台 **Android 8.0 及以上的 ARM 手机或平板**，以及你有权使用的媒体接口。Koreplay 不内置媒体源，也不托管或分发影视及直播内容。

1. **安装本体。** 从 [GitHub Releases](https://github.com/ingriddaleusag-dotcom/Koreplay-site/releases) 下载并安装文件名含 `mobile-universal` 的 `.apk`。同一个 APK 兼容 ARM32 和 ARM64。
2. **安装界面和播放器。** 在「文件管理」旁的「插件管理」中用「本地导入」选择 `.koreplugin` 文件，或使用「直链安装」。 首次使用建议装 **Koreplay 界面 + Media3 / Exo 播放器**。如果接口依赖脚本，再按[插件选择表](#插件选择)安装对应的运行环境。按提示重新打开应用，看到主界面即表示界面插件已加载。
3. **接入内容。** 在「设置 → 接口配置 → 添加接口」填写自己的配置地址。点选接口，回到首页选择站源，打开详情页选集播放。直播订阅在「设置 → 直播配置」中添加。

> [!TIP]
> 插件文件需自行获取。第 3 步需要单独的媒体配置地址。自己维护接口时，可以从 [JSON 示例](#接口配置)开始。

### 插件选择

| 想做什么 | 需要安装的插件 |
| --- | --- |
| 进入首页、搜索、浏览详情和选集 | 界面（`ui`） |
| 播放视频 | Media3（ExoPlayer） |
| 读取普通 JSON / XML 列表 | 无需额外的脚本运行环境 |
| 运行 JAR、JavaScript 或 Python 脚本 | 分别安装 Java、QuickJS 或 Python |

**手动安装**　在「插件管理」的「插件中心」查看当前应用进程的架构（ABI）。ARM64 对应 `arm64-v8a`，ARM32 对应 `armeabi-v7a`。用「本地导入」多选匹配的 `.koreplugin` 文件，或使用「直链安装」。应用会核验签名、完整性、架构与接口兼容性，插件变更在重新打开应用后生效。

**检查更新**　本体和插件独立发版，单次 Release 可能只包含变更的文件。缺少某个插件时，按架构获取对应 `.koreplugin` 后本地导入。手动下载可对照[官网版本目录](https://ingriddaleusag-dotcom.github.io/Koreplay-site/)或对应 Release 的 `SHA256SUMS` 校验文件。

## 功能概览

- **点播与直播**　按分类筛选或搜索内容，在详情页查看剧照和选集。直播页支持频道分组和节目单，能否回看取决于订阅提供的服务。
- **播放与投屏**　从详情页切换线路和剧集，竖屏查看选集，横屏切换全屏控件。支持倍速、定时关闭、画中画、后台播放和 DLNA 投屏。
- **片头片尾**　手动设置的跳过时长按剧名保存，同一部剧各集共用。
- **首页与导航**　在「设置 → 个性化」里调整启动页、导航顺序、图标和宽屏侧栏。用[首页 DIY](#首页主题开发)为不同分类、横竖屏或深浅色模式指定独立布局。
- **弹幕与外观**　搜索并匹配弹幕，调整渐变、描边和字体，支持导入 TTF / OTF。界面可选经典或现代风格，播放控件可选经典或影院样式。
- **备份与恢复**　在「设置 → 服务与存储 → 备份与同步」把接口、收藏、历史和设置导出到本机文件，或配置 WebDAV 定时备份。恢复会覆盖本机对应数据。

<details>
<summary><strong>查看应用截图</strong> · 主题与外观、底部导航栏、播放设置、弹幕外观</summary>

<p align="center">
  <a href="website/assets/screens/appearance.webp"><img src="website/assets/screens/appearance.webp" width="23%" alt="主题与外观设置"></a>
  <a href="website/assets/screens/navigation.webp"><img src="website/assets/screens/navigation.webp" width="23%" alt="底部导航栏设置"></a>
  <a href="website/assets/screens/player-settings.webp"><img src="website/assets/screens/player-settings.webp" width="23%" alt="播放设置"></a>
  <a href="website/assets/screens/danmaku.webp"><img src="website/assets/screens/danmaku.webp" width="23%" alt="弹幕外观设置"></a>
</p>

</details>

## 常见问题

<details>
<summary><strong>为什么打开应用只有文件管理？装完插件仍没有变化怎么办？</strong></summary>

只有本体时，应用会进入文件管理。点标题旁的「插件管理」，确认已安装界面插件并重新打开应用。如果「插件中心」显示加载异常，先检查架构和依赖版本，再运行「环境自检」。Debug 包直接加载源码中的功能，官方发行插件须在兼容的正式版中安装。

</details>

<details>
<summary><strong>能看到首页，但列表为空或播放失败，先查哪里？</strong></summary>

1. 在「接口配置」确认已选中正确的接口。检查配置地址能否访问，以及接口所需的运行环境是否已安装。`.js` 脚本由 QuickJS 运行；以 `index.js.md5` 结尾的接口已不支持。
2. 如果能选集但无法播放，检查播放地址和设备解码能力。
3. 如果提示解析超时，检查解析服务、请求头和相关运行环境。使用接口解析列表时可切换「解析线路」，直连或仅网页嗅探时不会显示该选项。

</details>

## 开发指南

[构建与发布](#构建与发布) · [项目结构](#项目结构) · [插件开发](#插件开发) · [首页主题开发](#首页主题开发) · [接口配置](#接口配置) · [反馈与贡献](#反馈与贡献) · [来源与许可](#来源与许可)

### 构建与发布

在 Android Studio 中打开仓库根目录，配置 Android SDK Platform 37、NDK 和 CMake 3.22.1。建议使用 JDK 21。Python 模块使用 Python 3.10，默认调用 `python3`，可通过 `-PpythonExe=解释器路径` 指定。

```powershell
# Windows PowerShell
.\gradlew.bat :app-mobile:assembleUniversalDebug
```

```sh
# macOS / Linux
sh ./gradlew :app-mobile:assembleUniversalDebug
```

Debug 包使用独立包名，内置界面、运行环境、播放器和源码中的扩展，可与正式版共存。正式版按组件签名和打包。具体工具链版本、测试命令和发布流程见[开发、构建与发布](docs/开发构建与发布.md)。

### 项目结构

Koreplay 的移动端使用 Kotlin 和 Jetpack Compose 实现，通过共享模块兼容 [TVBoxOS](https://github.com/q215613905/TVBoxOS) 配置。正式版由本体负责启动和插件校验，插件通过版本化 API 协作。

```mermaid
flowchart TD
    Host["app-mobile · 本体"] --> Core["core · 配置与数据模型"]
    Host --> UI["界面 · 浏览与播放页面"]
    Host --> Runtime["运行环境 · Java / QuickJS / Python"]
    Host --> Player["播放内核 · Media3"]
    Host --> Extension["扩展"]
    Extension -->|注册入口| UI
    Extension -->|按需调用| Runtime
```

| 开发任务 | 从这里开始 |
| --- | --- |
| 修改导航、设置或插件管理 | [移动端源码](app-mobile/src/main/java/com/github/tvbox/osc/mobile) |
| 适配配置、脚本或运行环境 | [core](core) · [quickjs](quickjs) · [pyramid](pyramid) |
| 排查播放、解码与字幕 | [播放封装](player) · [Media3 源码](third_party/media3) · [播放插件发布说明](docs/player-plugin-release.md) |
| 修改插件 API 或资源 ID | [插件架构](docs/插件开发思路与架构.md) · [API 维护规则](tools/plugin-api/维护说明.txt) · [发布工具](tools) |

### 插件开发

**独立开发**可以从 [Koreplay Plugin SDK](https://github.com/ingriddaleusag-dotcom/koreplay-plugin-sdk) 的计算器或网页示例开始。在 `plugins/<id>/` 实现扩展，通过 `dev-host` 调试。使用 `MobileExtension` 和 `ExtensionRegistry` 注册导航、设置入口、独立页面或详情页签。

[开发与调试](https://github.com/ingriddaleusag-dotcom/koreplay-plugin-sdk/blob/main/docs/development.md) · [扩展接口](https://github.com/ingriddaleusag-dotcom/koreplay-plugin-sdk/blob/main/docs/extension-api.md) · [打包与送审](https://github.com/ingriddaleusag-dotcom/koreplay-plugin-sdk/blob/main/docs/distribution.md)

**在主项目内开发**在 `ext/<id>/` 提供 `PluginEntry.kt` 和 `plugin.properties`，用 Debug 包调试。修改宿主 API、运行时和播放内核也走主项目流程。

正式版只加载通过审核签发、架构和接口兼容的插件。公开扩展向 SDK 仓库提交 PR。个人自用扩展通过 `:plugins:<id>:preparePlugin` 生成 `.unsigned.zip`，私下交给维护者签发。待签发包无法直接安装。

### 首页主题开发

在「设置 → 个性化 → 首页DIY」新建或导入 `.rfwtxt` 主题。主题通过 `data.home` 读取分类、筛选和列表，使用事件触发搜索、切换和跳转。编辑器支持实时预览和语法检查，也可扫描 `/sdcard/Koreplay/home_themes/` 下的文件。

[首页 DIY 主题开发文档](docs/首页DIY主题开发文档.md)包含完整示例、组件参数、生效规则与 PeekPro 兼容说明。新增内置主题时，在 `RfwThemeStore.BUILTIN_ORDER` 登记并运行 `RfwThemeKitTest`。

### 接口配置

下面是一份 TVBox 格式的最小配置。将 `api` 替换为实际服务地址，把 JSON 文件放在设备可访问的位置，再将该文件的地址填入「接口配置」。

```json
{
  "sites": [
    {
      "key": "example",
      "name": "示例",
      "type": 1,
      "api": "https://example.com/api.php/provide/vod/"
    }
  ]
}
```

| 字段 | 说明 |
| --- | --- |
| `sites[].type` | `0` 为 XML，`1` 为 JSON，`3` 为爬虫，`4` 为 HTTP 接口 |
| `sites[].ext`、`sites[].jar` | 站源扩展参数及 JAR 地址 |
| `spider` | 配置级 JAR 爬虫 |
| `parses`、`flags` | 解析服务及线路标识 |
| `lives` | 直播配置。无直播源时应省略该字段，不应设置为空数组 |
| `rules`、`doh` | 媒体嗅探规则及 DoH 服务 |

配置字段由 [ApiConfig.java](core/src/main/java/com/github/tvbox/osc/api/ApiConfig.java) 读取，播放结果由 [MobilePlayResolver.kt](app-mobile/src/main/java/com/github/tvbox/osc/mobile/data/push/MobilePlayResolver.kt) 处理。

- `parse=1` 支持 HTTP / HTTPS 网页嗅探。
- `parses[].type` 支持网页（`0`）、JSON（`1`）、插件（`2`、`3`）和聚合（`4`）解析器。插件解析还需要对应的运行环境。
- 当 `jx=1` 或配置中的 VIP 线路标识触发解析列表时，可在「解析线路」面板选择默认解析、指定解析器或直连。

### 移动端扩展协议

以下字段由 Koreplay 移动端定义，跨客户端使用时请核对兼容性。

| 协议 | 用途 |
| --- | --- |
| [选集增强字段](docs/source-protocol/选集增强字段.md) | 选集副标题、剧照及线路关联详情 |
| [图文视频详情](docs/source-protocol/图文视频详情.md) | 图文与视频组合的详情页 |
| [短剧源协议](docs/source-protocol/短剧源协议.md) | 短剧剧场、分类、详情与播放 |
| [短剧详情扩展与互动](docs/source-protocol/短剧详情扩展与互动.md) | 评论、弹幕、剧评及影人数据 |
| [短剧 HTTP 接口协议](docs/source-protocol/短剧HTTP接口协议.md) | `type=4` 短剧源的请求与响应格式 |

## 反馈与贡献

**报告问题**　先在[公开 Issues](https://github.com/ingriddaleusag-dotcom/Koreplay-site/issues) 搜索相似问题。新建问题时，请附上复现步骤、预期和实际结果、本体与插件版本、Android 版本及 ABI。可在「设置 → 服务与存储 → 日志与诊断」获取日志，分享前请移除账号、Cookie、令牌、授权链接和私有接口地址。

**参与开发**　较大改动请先在[源码仓库](https://github.com/ingriddaleusag-dotcom/Koreplay/issues)讨论范围。[提交 PR](https://github.com/ingriddaleusag-dotcom/Koreplay/pulls) 时说明动机、改动和验证方法。

- 界面调整请附目标设备截图。播放、音轨、字幕和投屏改动请在真机验证。
- 修改插件接口或资源 ID 前，先阅读 [API 维护规则](tools/plugin-api/维护说明.txt)，并运行 `:app-mobile:testIndependentPluginBoundary` 检查兼容性。
- 项目不接受绕过 DRM、付费墙或其他访问控制的改动。

## 来源与许可

Koreplay 的移动端界面和交互设计源自作者的 Flutter 项目 PeekPro，使用 Kotlin 重新实现。共享模块来自 [TVBoxOS](https://github.com/q215613905/TVBoxOS)。Media3 内核基于 [AndroidX Media3](https://github.com/androidx/media) 和 [FongMi/media](https://github.com/FongMi/media)，FFmpeg 与 libplacebo 预编译库来自 [FongMi/mpv-android](https://github.com/FongMi/mpv-android)。

[代码与资源来源](docs/代码与资源来源.md)记录了上游版本、文件清单、许可证、历史比对结果和本项目的改动。感谢上游项目和所有贡献者。


本项目采用 [GNU Affero General Public License v3.0](LICENSE) 授权，来源与版权声明见 [NOTICE](NOTICE)。分发编译后的 APK、更名版本或其他衍生作品，或以网络服务形式向他人提供上述作品时，应当：

- 保留 LICENSE、NOTICE 及源码中的版权与来源声明，包括上游 TVBoxOS 与 FongMi/media 的相关声明；
- 提供与所分发版本对应的完整源码（含全部修改），并明确标注改动内容；
- 遵守 AndroidX Media3、FongMi/media、FFmpeg、libplacebo、dav1d、doikki、QuickJS、Chaquopy 等第三方组件各自的许可条款；分发 FFmpeg 与 libplacebo 二进制时，须按其许可证提供对应源码与构建材料。

修改版本不得使用 Koreplay 名称、图标或官方发布渠道，以免造成其为官方版本的误解。官方版本以本仓库关联的发布渠道为准。上述内容仅为提示，不能替代对许可证原文的审阅。

### 免责声明

请只接入你有权访问的服务，不得利用本项目绕过 DRM、付费墙或其他访问控制。Koreplay 仅提供客户端软件、协议适配及播放功能。媒体内容、播放地址及第三方接口均由用户自行配置。第三方接口及其 JAR、JavaScript、Python 扩展与返回内容，由相应提供者承担责任；用户应自行评估其可信度，并妥善保护账号、Cookie 等隐私信息。本项目按“现状”提供，不对第三方服务的持续可用性及所有设备与媒体格式的兼容性作任何保证。
