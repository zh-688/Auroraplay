package com.github.tvbox.osc.mobile.extension

import com.github.tvbox.osc.mobile.BuildConfig

/**
 * 加载源码里的扩展。内嵌版 debug/release 一致，都按 BuildConfig.DEBUG_EXTENSIONS
 * （构建时扫描 ext/<id>/PluginEntry.kt）加载，不再有外置扩展插件。
 */
object MobileExtensions {
    private const val ENTRY_PACKAGE = "com.github.tvbox.osc.mobile.ext."
    private const val ENTRY_CLASS = ".PluginEntry"

    private val failureMap = LinkedHashMap<String, String>()

    /** 加载失败的扩展：id → 原因 */
    val failures: Map<String, String> @Synchronized get() = LinkedHashMap(failureMap)

    val registry: ExtensionRegistry by lazy { load() }

    private fun installedIds(): List<String> =
        BuildConfig.DEBUG_EXTENSIONS.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    @Synchronized
    private fun load(): ExtensionRegistry {
        val result = ExtensionRegistry()
        for (id in installedIds()) {
            // 一个扩展坏了只丢它自己的入口，不连累界面和其它扩展
            val own = ExtensionRegistry()
            try {
                val extension = Class.forName(ENTRY_PACKAGE + id + ENTRY_CLASS, true, MobileExtensions::class.java.classLoader)
                    .getDeclaredConstructor().newInstance() as MobileExtension
                extension.register(own)
                result.addAll(own)
            } catch (error: Throwable) {
                // ART 拒绝加载插件包时抛的是 InternalError，按这个扩展坏掉处理
                if (error is VirtualMachineError && error !is InternalError) throw error
                android.util.Log.e("MobileExtensions", "Extension $id failed to load", error)
                failureMap[id] = "扩展加载失败"
            }
        }
        return result
    }
}
