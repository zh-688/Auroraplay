# Python支持
# 必须整包保名、不能只保 public 类（2026-12-28 紧急修 py 源失效）：
# Chaquopy 原生层与 Python 侧都按类名/方法名字符串查找 com.chaquo.python
# 内部类（非 public），只保 public 时 R8 混淆把内部类改短名，JNI 找不到，
# py 源全部暂无数据而 jar 本地包正常。undcover 宿主桥同理，py 按名 import
# 并调方法，内部类（PythonNet$Executed 等）一并整包保留。
-keep class com.undcover.freedom.pyramid.** { *; }
-dontwarn com.undcover.freedom.pyramid.**
-keep class com.chaquo.python.** { *; }
-dontwarn com.chaquo.python.**
