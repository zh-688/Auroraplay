# 拾光 release R8 规则（深层优化四批之二，2026-12-28）
#
# 生效集合（app-mobile/build.gradle release 一处写明）：
#   proguard-android-optimize.txt（AGP 默认）+ 本文件 + core/proguard-python.pro
#   + 各依赖 AAR/本地 media3 模块自带的 consumer rules + manifest/布局生成规则。
# 四大组件、View 构造、layout onClick、enum values/valueOf、Parcelable CREATOR、
# Serializable 成员、native 方法等平台约定默认文件已覆盖，这里不再重复抄模板。
#
# 策略：开优化 + 只混淆内部类（深层优化四批之三，2026-12-28）。
#   - 已删 -dontoptimize：R8 做内联/类合并/无用参数剔除等优化；
#     R8 不支持 -optimizations/-optimizationpasses 细粒度开关（写了也被忽略），
#     控制优化范围只能靠 keep 规则的 allowoptimization 修饰符，见下方分组。
#   - 已删 -dontobfuscate：内部类（mobile UI/data、player、subtitle、server、
#     viewmodel、doikki 非 exo 部分及三方库内部类）改短名，dex 体积与方法数受益；
#     宿主 API 面（下方一、二、三组）整包保留不改名，jar/py/js 源的类名/方法名/
#     字段名约定不变。代价：内部类崩溃堆栈需 mapping.txt 还原（R8 默认产出，
#     在 app-mobile/build/outputs/mapping/universalRelease/，发版留存）。
#   - 回滚隔离：单独 revert 本批提交，或在本文件加回一行 -dontobfuscate，
#     即回到「开优化不混淆」，不影响批1 OkHttp 升级。
#   - 已删的死规则（依赖/代码早已不存在，留着只是误导）：loadsir、bugly、
#     crosswalk/chromium/cronet、com.dueeeke（dkplayer-ui 已删）、TV 端
#     ui.tv.widget、ILicensingService、org.xmlpull、gson examples、
#     ThrowableFailureEvent（无子类/未用 AsyncExecutor）、自定义 Gson
#     TypeAdapter 规则（全仓无子类）、xstream 子转换器重复规则（整包 keep 已覆盖）、
#     R$* 整包 keep 与 On*Listener 成员 keep（模板残留，挡资源/代码收缩）、
#     RecyclerView$LayoutManager keep（无 layoutManager 属性引用）。
#   - core/proguard-rules.pro 未被任何模块引用（无 consumerProguardFiles 接线），
#     是死文件、从未生效；删除需单独走文件删除，本批不动它，别误以为它在管事。

# （无 -dontobfuscate：混淆开启，保名范围由下方 keep 规则划定）
# Signature 保 Gson 泛型与 Kotlin 元数据；SourceFile+LineNumberTable 保堆栈可读
# （旧 -renamesourcefileattribute 会把文件名抹成字面量 SourceFile，已删）。
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*

# ---------------------------------------------------------------------------
# 一、宿主 API 面：外部 jar 源 dex 以本应用类加载器为父加载，py/js 源按名字调
# 宿主方法。这些类/成员即使应用内没人调也可能被源站调，整包保留、
# 不收缩不优化（无 allowshrinking/allowoptimization），这是保源站兼容的底线。
# ---------------------------------------------------------------------------
# catvod 全包：Spider 基类/SpiderApi/JarLoader、net.OkHttp/OkDns、js 宿主
# （Global/JsFile/local 的 @Function 反射扫描、Req/Res 的 Gson 填字段）、
# python 宿主桥、Proxy——jar/py/js 源都可能按名引用，整包保名不收缩不优化。
-keep class com.github.catvod.** { *; }
# tvbox 宿主面：bean（JSON/XML 源模型+Gson/XStream/Serializable）、api（ApiConfig
# 等源站入口）、base（App.getCurrentActivity 等）、util（OkGoHelper/Proxy/文件/
# 解析工具，jar 源常见引用面）、cache（Room 实体+进度缓存）、event、security。
-keep class com.github.tvbox.osc.bean.** { *; }
-keep class com.github.tvbox.osc.api.** { *; }
-keep class com.github.tvbox.osc.base.** { *; }
-keep class com.github.tvbox.osc.util.** { *; }
-keep class com.github.tvbox.osc.cache.** { *; }
-keep class com.github.tvbox.osc.event.** { *; }
-keep class com.github.tvbox.osc.security.** { *; }
# vendored DoH 公开类名（okhttp3.dnsoverhttps.DnsOverHttps，jar 源可能引用）
-keep class okhttp3.dnsoverhttps.** { *; }
# jar 源（含 Go 代理 jar）直接用 okhttp/okio/gson 字节码引用
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-keep class com.google.gson.** { *; }
# XStream 按注解+反射解析 XML 源，转换器注册带反射，整包保留
-keep class com.thoughtworks.xstream.** { *; }
# Hawk 内部走 Gson 反射存取
-keep class com.orhanobut.hawk.** { *; }
# QuickJS 宿主：JNI + @Function 反射扫描
-keep class com.whl.quickjs.** { *; }
# jar 源常直接借宿主库解析/发事件：jsoup、EventBus、编码探测整包保名不收缩，
# 否则混淆改名后 jar 字节码引用找不到类，整站失效（自带同库的 jar 不受影响）。
-keep class org.jsoup.** { *; }
-keep class org.greenrobot.eventbus.** { *; }
-keep class org.mozilla.universalchardet.** { *; }
# Python 宿主（pyramid/chaquo）整包保留在 core/proguard-python.pro

# ---------------------------------------------------------------------------
# 二、反射序列化模型：Gson/XStream 按字段名填值。字段与无参构造保留、
# 类本身不参与合并优化；方法仍可收缩。mobile 宽字段规则保留作 Hawk/备份
# JSON 的兜底（只保字段，不保类，UI 类照常收缩优化）。
# ---------------------------------------------------------------------------
-keep class com.github.tvbox.osc.bean.AbsJson { <fields>; <init>(...); }
-keep class com.github.tvbox.osc.bean.AbsJson$* { <fields>; <init>(...); }
-keep class com.github.tvbox.osc.bean.AbsSortJson { <fields>; <init>(...); }
-keep class com.github.tvbox.osc.bean.AbsSortJson$* { <fields>; <init>(...); }
-keep class com.github.tvbox.osc.bean.AbsXml { <fields>; <init>(...); }
-keep class com.github.tvbox.osc.bean.AbsSortXml { <fields>; <init>(...); }
-keep class com.github.tvbox.osc.bean.Movie { <fields>; <init>(...); }
-keep class com.github.tvbox.osc.bean.Movie$* { <fields>; <init>(...); }
-keep class com.github.tvbox.osc.bean.MovieSort { <fields>; <init>(...); }
-keep class com.github.tvbox.osc.bean.MovieSort$* { <fields>; <init>(...); }
-keep class com.github.tvbox.osc.bean.VodInfo { <fields>; <init>(...); }
-keep class com.github.tvbox.osc.bean.VodInfo$* { <fields>; <init>(...); }
-keep class com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperHistoryItem { <fields>; <init>(...); }
-keep class com.github.tvbox.osc.mobile.data.LocalScriptSourceStore$Record { <fields>; <init>(...); }
# mobile 内部类改名，但字段名全保：Gson/Hawk/备份 JSON 按字段名存取，
# 改字段名会让旧存档静默读空；只保字段不保类/方法，混淆收益基本不损。
-keepclassmembers class com.github.tvbox.osc.mobile.** { <fields>; }
# 枚举常量名全保：设置以枚举 name 落盘（如 EpisodeDisplayMode.name 存 Hawk、
# 读回按 name 匹配），改名会让已存设置静默回默认。
-keepclassmembers enum * { <fields>; }
# Serializable 字段名保（bean/cache 类名已在宿主面整包保名，这里兜底内部类）
-keepclassmembers class com.github.tvbox.osc.** implements java.io.Serializable { <fields>; }
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
# TypeToken 匿名子类靠 Signature 捕获泛型，不许优化合并掉
-keep,allowobfuscation class * extends com.google.gson.reflect.TypeToken

# ---------------------------------------------------------------------------
# 三、框架反射入口
# ---------------------------------------------------------------------------
# EventBus 按 @Subscribe 注解反射投递
-keepclassmembers class * {
    @org.greenrobot.eventbus.Subscribe <methods>;
}
-keep enum org.greenrobot.eventbus.ThreadMode { *; }
# Room 生成的 *_Impl 靠类名反射加载
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class com.github.tvbox.osc.data.** { *; }
# 启动/完整性边界保名
-keep class com.github.tvbox.osc.mobile.bootstrap.** { *; }
-keep class com.github.tvbox.osc.mobile.security.** { *; }
-keep class com.github.tvbox.osc.mobile.MobileApp { *; }
-keep class com.github.tvbox.osc.mobile.MainActivity { *; }

# ---------------------------------------------------------------------------
# 四、窄化组：只保名字（全局不混淆本就保名），允许收缩未用代码、
# 允许 R8 内部优化。media3 上游 consumer rules 已覆盖其反射构造
# （扩展渲染器/数据源工厂/提取器），正常应用本就对它开优化；
# 旧整包 keep 把未用模块（ui 控件、dash 等）全留下了。
# ---------------------------------------------------------------------------
-keep,allowshrinking,allowoptimization class androidx.media3.** { *; }
-keep,allowshrinking,allowoptimization class xyz.doikki.videoplayer.exo.** { *; }
-keep,allowshrinking,allowoptimization class com.github.tvbox.osc.player.Exo** { *; }
# androidx.media 旧包名类（MediaSessionCompat 等），只保名不整包留
-keep,allowshrinking,allowoptimization class android.support.v4.media.** { *; }
# NanoHTTPD 是 jar/本地服务常见宿主面，整包保留，不只保名
-keep class fi.iki.elonen.** { *; }
-keep,allowshrinking,allowoptimization class com.google.zxing.** { *; }
# DanmakuFlameMaster 老 AAR：只保名、允许收缩优化，防其内部反射/资源约定被改名打断
-keep,allowshrinking,allowoptimization class master.flame.danmaku.** { *; }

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
# xstream 可选驱动的引用，Android 上不加载
-dontwarn com.bea.xml.stream.MXParserFactory -dontwarn com.bea.xml.stream.XMLOutputFactoryBase -dontwarn com.ctc.wstx.stax.WstxInputFactory -dontwarn com.ctc.wstx.stax.WstxOutputFactory -dontwarn java.awt.BorderLayout -dontwarn java.awt.Color -dontwarn java.awt.Component -dontwarn java.awt.Container -dontwarn java.awt.Dimension -dontwarn java.awt.Font -dontwarn java.awt.LayoutManager -dontwarn java.awt.Rectangle -dontwarn java.awt.Toolkit -dontwarn java.awt.Window -dontwarn java.awt.datatransfer.Clipboard -dontwarn java.awt.datatransfer.ClipboardOwner -dontwarn java.awt.datatransfer.StringSelection -dontwarn java.awt.datatransfer.Transferable -dontwarn java.awt.event.ActionEvent -dontwarn java.awt.event.ActionListener -dontwarn java.awt.event.ItemListener -dontwarn java.awt.event.WindowEvent -dontwarn java.awt.event.WindowListener -dontwarn java.beans.BeanInfo -dontwarn java.beans.IntrospectionException -dontwarn java.beans.Introspector -dontwarn java.beans.PropertyDescriptor -dontwarn java.beans.PropertyEditor -dontwarn javax.activation.ActivationDataFlavor -dontwarn javax.swing.AbstractAction -dontwarn javax.swing.AbstractButton -dontwarn javax.swing.BorderFactory -dontwarn javax.swing.Box -dontwarn javax.swing.BoxLayout -dontwarn javax.swing.Icon -dontwarn javax.swing.ImageIcon -dontwarn javax.swing.JButton -dontwarn javax.swing.JCheckBox -dontwarn javax.swing.JComboBox -dontwarn javax.swing.JDialog -dontwarn javax.swing.JFrame -dontwarn javax.swing.JLabel -dontwarn javax.swing.JPanel -dontwarn javax.swing.JScrollPane -dontwarn javax.swing.JTable -dontwarn javax.swing.JToolBar -dontwarn javax.swing.ListSelectionModel -dontwarn javax.swing.SwingUtilities -dontwarn javax.swing.border.Border -dontwarn javax.swing.border.TitledBorder -dontwarn javax.swing.event.ListSelectionListener -dontwarn javax.swing.plaf.FontUIResource -dontwarn javax.swing.table.AbstractTableModel -dontwarn javax.swing.table.DefaultTableCellRenderer -dontwarn javax.swing.table.JTableHeader -dontwarn javax.swing.table.TableCellRenderer -dontwarn javax.swing.table.TableColumn -dontwarn javax.swing.table.TableColumnModel -dontwarn javax.swing.table.TableModel -dontwarn javax.xml.bind.DatatypeConverter -dontwarn javax.xml.stream.Location -dontwarn javax.xml.stream.XMLInputFactory -dontwarn javax.xml.stream.XMLOutputFactory -dontwarn javax.xml.stream.XMLStreamException -dontwarn javax.xml.stream.XMLStreamReader -dontwarn javax.xml.stream.XMLStreamWriter -dontwarn net.sf.cglib.proxy.Callback -dontwarn net.sf.cglib.proxy.CallbackFilter -dontwarn net.sf.cglib.proxy.Enhancer -dontwarn net.sf.cglib.proxy.Factory -dontwarn net.sf.cglib.proxy.NoOp -dontwarn net.sf.cglib.proxy.Proxy -dontwarn nu.xom.Attribute -dontwarn nu.xom.Builder -dontwarn nu.xom.Document -dontwarn nu.xom.Element -dontwarn nu.xom.Elements -dontwarn nu.xom.Node -dontwarn nu.xom.ParentNode -dontwarn nu.xom.ParsingException -dontwarn nu.xom.Text -dontwarn nu.xom.ValidityException -dontwarn org.codehaus.jettison.AbstractXMLStreamWriter -dontwarn org.codehaus.jettison.mapped.Configuration -dontwarn org.codehaus.jettison.mapped.MappedNamespaceConvention -dontwarn org.codehaus.jettison.mapped.MappedXMLInputFactory -dontwarn org.codehaus.jettison.mapped.MappedXMLOutputFactory -dontwarn org.dom4j.Attribute -dontwarn org.dom4j.Branch -dontwarn org.dom4j.Document -dontwarn org.dom4j.DocumentException -dontwarn org.dom4j.DocumentFactory -dontwarn org.dom4j.Element -dontwarn org.dom4j.io.OutputFormat -dontwarn org.dom4j.io.SAXReader -dontwarn org.dom4j.io.XMLWriter -dontwarn org.dom4j.tree.DefaultElement -dontwarn org.jdom.Attribute -dontwarn org.jdom.Content -dontwarn org.jdom.DefaultJDOMFactory -dontwarn org.jdom.Document -dontwarn org.jdom.Element -dontwarn org.jdom.JDOMException -dontwarn org.jdom.JDOMFactory -dontwarn org.jdom.Text -dontwarn org.jdom.input.SAXBuilder -dontwarn org.jdom2.Attribute -dontwarn org.jdom2.Content -dontwarn org.jdom2.DefaultJDOMFactory -dontwarn org.jdom2.Document -dontwarn org.jdom2.Element -dontwarn org.jdom2.JDOMException -dontwarn org.jdom2.JDOMFactory -dontwarn org.jdom2.Text -dontwarn org.jdom2.input.SAXBuilder -dontwarn org.joda.time.DateTime -dontwarn org.joda.time.DateTimeZone -dontwarn org.joda.time.format.DateTimeFormatter -dontwarn org.joda.time.format.ISODateTimeFormat -dontwarn org.kxml2.io.KXmlParser -dontwarn org.xmlpull.mxp1.MXParser
