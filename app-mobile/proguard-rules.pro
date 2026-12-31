# 拾光 release R8 规则（深层优化四批之二，2026-12-28）
#
# 生效集合（app-mobile/build.gradle release 一处写明）：
#   proguard-android-optimize.txt（AGP 默认）+ 本文件 + core/proguard-python.pro
#   + 各依赖 AAR（含官方 Media3）自带的 consumer rules + manifest/布局生成规则。
# 四大组件、View 构造、layout onClick、enum values/valueOf、Parcelable CREATOR、
# Serializable 成员、native 方法等平台约定默认文件已覆盖，这里不再重复抄模板。
#
# 策略：开优化 + 只混淆内部类（深层优化四批之三，2026-12-28）。
#   - 已删 -dontoptimize：R8 做内联/类合并/无用参数剔除等优化；
#     R8 不支持 -optimizations/-optimizationpasses 细粒度开关（写了也被忽略），
#     控制优化范围只能靠 keep 规则的 allowoptimization 修饰符，见下方分组。
#   - 已删 -dontobfuscate：内部类（mobile UI/data、player、subtitle、server、
#     viewmodel、doikki 非 exo 部分及三方库内部类）改短名，dex 体积与方法数受益；
#     宿主 API 面（下方一、二、三组）类名 + public/protected 成员保留不改名，
#     jar/py/js 源的类名/公开方法名/字段名约定不变。代价：内部类崩溃堆栈需
#     mapping.txt 还原（R8 默认产出，在 app-mobile/build/outputs/mapping/
#     universalRelease/，发版留存）。
#   - 体积批（2026-12-31）：原整包 keep { *; } 收窄为「类名 +
#     public/protected 成员 + bean 全部字段 + 构造器」，private/包私有成员
#     可收缩改名（jar 在异类加载器下本就访问不到宿主 private/包私有成员，
#     py/js 按名调的也都是 public/@Function 入口）；唯 pyramid/Chaquopy
#     例外整包保留（core/proguard-python.pro，2026-12-28 py 源失效教训）。
#     本地包 spider.jar 实查真借 Gson/OkHttp/ZXing/QuickJS/catvod，
#     jsoup/EventBus 零引用——jsoup 据此降为内部库放开
#     收缩混淆（EventBus 此前已同理删库）；其他 jar 若借这两库将失效。
#   - 回滚隔离：单独 revert 本批提交，或在本文件加回一行 -dontobfuscate，
#     即回到「开优化不混淆」，不影响批1 OkHttp 升级。
#   - 已删的死规则（依赖/代码早已不存在，留着只是误导）：loadsir、bugly、
#     crosswalk/chromium/cronet、com.dueeeke（dkplayer-ui 已删）、TV 端
#     ui.tv.widget、ILicensingService、org.xmlpull、gson examples、
#     ThrowableFailureEvent（无子类/未用 AsyncExecutor）、自定义 Gson
#     TypeAdapter 规则（全仓无子类）、旧 XML 反射库子转换器重复规则、
#     R$* 整包 keep 与 On*Listener 成员 keep（模板残留，挡资源/代码收缩）、
#     RecyclerView$LayoutManager keep（无 layoutManager 属性引用）。

# （无 -dontobfuscate：混淆开启，保名范围由下方 keep 规则划定）
# Signature 保 Gson 泛型与 Kotlin 元数据；SourceFile+LineNumberTable 保堆栈可读
# （旧 -renamesourcefileattribute 会把文件名抹成字面量 SourceFile，已删）。
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*

# ---------------------------------------------------------------------------
# 一、宿主 API 面：外部 jar 源 dex 以本应用类加载器为父加载，py/js 源按名字调
# 宿主方法。这些类即使应用内没人调也可能被源站调，故类名锁定、不收缩
# （无 allowshrinking）；成员只保 public/protected + 构造器（bean 另保全部
# 字段，见下），private/包私有成员可收缩改名——jar 异类加载器访问不到它们，
# py/js 入口（Spider/Proxy/@Function 等）全是 public。构造器必须显式写：
# 成员通配 * 不含 <init>，漏了 jar 里 new 宿主类会找不到构造器。
# ---------------------------------------------------------------------------
# catvod：Spider 基类/SpiderApi/JarLoader、net.OkHttp/OkDns、js 宿主
# （Global/JsFile/local 的 @Function 反射扫描、Req/Res 的 Gson 填字段靠
# 第二组 @SerializedName 规则）、Proxy——类名与公开接口锁定。
-keep class com.github.catvod.** {
    public protected *;
    <init>(...);
}
# js 宿主 @Function 方法按名注册进 QuickJS，显式保名（现全为 public，
# 上条已覆盖；此条防日后新增非 public 的 @Function 被改名打断）
-keepclassmembers class com.github.catvod.** {
    @com.whl.quickjs.wrapper.Function <methods>;
}
# tvbox 宿主面：bean（JSON/XML 源模型，Gson 按字段名反射填值，
# 全部字段保名不收缩）、api（ApiConfig 等源站入口）、base
# （App.getCurrentActivity 等）、util（OkGoHelper/Proxy/文件/解析工具，
# jar 源常见引用面）、cache（Room 实体+进度缓存）、event、security。
-keep class com.github.tvbox.osc.bean.** {
    public protected *;
    <fields>;
    <init>(...);
}
-keep class com.github.tvbox.osc.api.** { public protected *; <init>(...); }
-keep class com.github.tvbox.osc.base.** { public protected *; <init>(...); }
-keep class com.github.tvbox.osc.util.** { public protected *; <init>(...); }
-keep class com.github.tvbox.osc.cache.** { public protected *; <init>(...); }
-keep class com.github.tvbox.osc.event.** { public protected *; <init>(...); }
-keep class com.github.tvbox.osc.security.** { public protected *; <init>(...); }
# vendored DoH 公开类名（okhttp3.dnsoverhttps.DnsOverHttps，jar 源可能引用）
-keep class okhttp3.dnsoverhttps.** {
    public protected *;
    public protected <init>(...);
}
# jar 源（含 Go 代理 jar）直接用 okhttp/okio/gson 字节码引用（本地包实查
# 真借）：类名与 public/protected 接口锁定，private 成员可收缩改名。
# 内部包（okhttp3.internal/gson.internal 等）的 public 类名随整包一并保留，
# 未做 internal 排除——jar 借 internal 类的可能性不冒这个险，体积收益让步。
-keep class okhttp3.** {
    public protected *;
    public protected <init>(...);
}
-keep class okio.** {
    public protected *;
    public protected <init>(...);
}
-keep class com.google.gson.** {
    public protected *;
    public protected <init>(...);
}
# QuickJS 宿主：JNI + @Function 反射扫描。类名/public 接口/native 方法/
# 全部构造器锁定；private 非 native 成员可收缩改名（若 native 层按字符串
# 回调 private 方法名将失效，js 源播放为验证项，见报告风险）。
-keep class com.whl.quickjs.** {
    public protected *;
    <init>(...);
    native <methods>;
}
# ZXing：本地包实查真借 4 类，类名与 public 接口锁定、不再 allowshrinking
# （旧规则允许收缩，app 内未用而 jar 借用的类会被删掉）；private 可收缩。
-keep class com.google.zxing.** {
    public protected *;
    public protected <init>(...);
}
# NanoHTTPD 是 jar/本地服务常见宿主面，类名与 public 接口锁定
-keep class fi.iki.elonen.** {
    public protected *;
    public protected <init>(...);
}
# jsoup：本地包实查零引用，只剩 app 内自用（js 宿主 HtmlParser 的
# pdfh/pdfa 选择器），降为内部库放开收缩/优化/混淆，未用类直接删。
# 其他 jar 若借该库，字节码引用将找不到类（与 EventBus 删库同一口径）。
# XML 源解析已改手写 XmlPullParser（XmlSourceParser），旧反射库整删，
# 无 keep；本地包实查零引用该库，其他 jar 若借用将失效。
-keep,allowshrinking,allowoptimization,allowobfuscation class org.jsoup.** {
    public protected *;
}
# 编码探测库已删（字幕改系统 ICU），无 keep。
# Python 宿主（pyramid/chaquo）整包保留在 core/proguard-python.pro，
# 不收窄：原生层与 Python 侧按类名字符串找内部类（2026-12-28 教训）。

# ---------------------------------------------------------------------------
# 二、反射序列化模型：Gson 按字段名填值。bean 包全部字段+构造器
# 已在第一组保住，此处只剩 mobile 侧模型与通用兜底。mobile 宽字段规则
# 保留作 Prefs/备份 JSON 的兜底（只保字段，不保类，UI 类照常收缩优化）。
# ---------------------------------------------------------------------------
-keep class com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperHistoryItem { <fields>; <init>(...); }
-keep class com.github.tvbox.osc.mobile.data.LocalScriptSourceStore$Record { <fields>; <init>(...); }
# mobile 内部类改名，但字段名全保：Gson/Prefs/备份 JSON 按字段名存取，
# 改字段名会让旧存档静默读空；只保字段不保类/方法，混淆收益基本不损。
-keepclassmembers class com.github.tvbox.osc.mobile.** { <fields>; }
# 枚举常量名全保：设置以枚举 name 落盘（如 EpisodeDisplayMode.name 存 Prefs、
# 读回按 name 匹配），改名会让已存设置静默回默认。
-keepclassmembers enum * { <fields>; }
# Serializable 字段名保（bean/cache 类名已在宿主面锁定，这里兜底内部类）
-keepclassmembers class com.github.tvbox.osc.** implements java.io.Serializable { <fields>; }
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
# TypeToken 匿名子类靠 Signature 捕获泛型，不许优化合并掉
-keep,allowobfuscation class * extends com.google.gson.reflect.TypeToken

# ---------------------------------------------------------------------------
# 三、框架反射入口
# ---------------------------------------------------------------------------
# Room 生成的 *_Impl 靠类名反射加载
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class com.github.tvbox.osc.data.** { public protected *; <init>(...); }
# 启动/完整性边界类名锁定，成员同宿主面口径收窄（private 可收缩改名）
-keep class com.github.tvbox.osc.mobile.bootstrap.** { public protected *; <init>(...); }
-keep class com.github.tvbox.osc.mobile.security.** { public protected *; <init>(...); }
-keep class com.github.tvbox.osc.mobile.MobileApp { public protected *; <init>(...); }
-keep class com.github.tvbox.osc.mobile.MainActivity { public protected *; <init>(...); }

# ---------------------------------------------------------------------------
# 四、窄化组：只保类名与 public/protected 成员，允许收缩未用代码、
# 允许 R8 内部优化，private 成员可收缩改名。media3 上游 consumer rules
# 已覆盖其反射构造（扩展渲染器/数据源工厂/提取器），正常应用本就对它
# 开优化；旧整包 keep 把未用模块（ui 控件、dash 等）全留下了。
# NanoHTTPD/ZXing 已移入第一组锁定（jar 借用面），不在此组。
# ---------------------------------------------------------------------------
-keep,allowshrinking,allowoptimization class androidx.media3.** {
    public protected *;
    public protected <init>(...);
}
-keep,allowshrinking,allowoptimization class xyz.doikki.videoplayer.exo.** {
    public protected *;
    <init>(...);
}
-keep,allowshrinking,allowoptimization class com.github.tvbox.osc.player.Exo** {
    public protected *;
    <init>(...);
}
# androidx.media/support.v4 已删（第4批迁框架 MediaSession），无 keep。
# DanmakuFlameMaster 老 AAR：保类名、允许收缩优化，防其内部反射/资源
# 约定被改名打断；成员收窄到 public/protected+构造器，private 可收缩
# （老 AAR 若按名反射 private 字段将失效，弹幕播放为验证项）。
-keep,allowshrinking,allowoptimization class master.flame.danmaku.** {
    public protected *;
    <init>(...);
}

# ---------------------------------------------------------------------------
# 五、告警静音（可选依赖缺失类；删掉可能让 R8 因缺类报错，保守保留）
# ---------------------------------------------------------------------------
-dontwarn com.google.android.material.**
-dontnote com.google.android.material.**
-dontwarn androidx.**
-dontwarn android.view.**
-dontwarn android.media.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn sun.misc.**
