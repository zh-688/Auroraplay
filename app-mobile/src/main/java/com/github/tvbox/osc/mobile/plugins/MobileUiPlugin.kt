package com.github.tvbox.osc.mobile.plugins

import com.github.tvbox.osc.mobile.MainActivity

/** The Activity owns Android registration; business UI is mounted through this boundary. */
interface MobileUiPlugin {
    fun fontScale(): Float
    fun mount(activity: MainActivity)
    fun onUserLeave(activity: MainActivity)
    fun onPictureInPicture(active: Boolean)
    fun unmount(activity: MainActivity)
}

object MobileUiPlugins {
    @Volatile private var loaded: MobileUiPlugin? = null

    /** 内嵌版：界面实现就在包内，直接实例化，不走反射/插件加载。 */
    @Synchronized
    fun load(): MobileUiPlugin =
        loaded ?: BuiltinMobileUiPlugin().also { loaded = it }
}
