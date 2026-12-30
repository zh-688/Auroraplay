package com.github.tvbox.osc.mobile.ui.wallpaper

import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.mobile.data.executeCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** 壁纸类型：本地图片 / 网络图片 / 渐变色 */
enum class WallpaperType(val value: Int, val label: String) {
    LOCAL(0, "本地图片"),
    NETWORK(1, "网络图片"),
    GRADIENT(2, "渐变色");

    companion object {
        fun fromValue(value: Int): WallpaperType =
            entries.firstOrNull { it.value == value } ?: LOCAL
    }
}

/** 渐变方向 */
enum class GradientDirection(val value: Int, val label: String) {
    TOP_TO_BOTTOM(0, "从上到下"),
    LEFT_TO_RIGHT(1, "从左到右"),
    TOP_LEFT_TO_BOTTOM_RIGHT(2, "左上到右下"),
    TOP_RIGHT_TO_BOTTOM_LEFT(3, "右上到左下");

    companion object {
        fun fromValue(value: Int): GradientDirection =
            entries.firstOrNull { it.value == value } ?: TOP_TO_BOTTOM
    }
}

/** 壁纸历史记录项 */
data class WallpaperHistoryItem(
    val id: String,
    val type: Int,
    val path: String,
    val originalUrl: String? = null,
    val name: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
) {
    val typeName: WallpaperType get() = WallpaperType.fromValue(type)
}

/** 壁纸全部状态 */
data class WallpaperState(
    val enabled: Boolean = false,
    val type: WallpaperType = WallpaperType.LOCAL,
    val localPath: String = "",
    val networkUrl: String = "",
    val cachedNetworkPath: String = "",
    val gradientColors: List<Color> = listOf(
        Color(0xFF6366F1), Color(0xFF8B5CF6), Color(0xFFEC4899),
    ),
    val gradientDirection: GradientDirection = GradientDirection.TOP_TO_BOTTOM,
    val opacity: Float = 1.0f,
    val blur: Float = 0.0f,
    val darkOverlay: Float = 0.0f,
    /** 0=浅色文字(适合深色壁纸) 1=深色文字(适合浅色壁纸) */
    val textMode: Int = 0,
    val history: List<WallpaperHistoryItem> = emptyList(),
    val isDownloading: Boolean = false,
)

/**
 * 壁纸服务：管理类型、效果、历史与持久化；
 * 状态走 StateFlow，Prefs 持久化。
 */
object WallpaperStore {
    private const val KEY_ENABLED = "wallpaperEnabled"
    private const val KEY_TYPE = "wallpaperType"
    private const val KEY_LOCAL_PATH = "wallpaperLocalPath"
    private const val KEY_NETWORK_URL = "wallpaperNetworkUrl"
    private const val KEY_CACHED_PATH = "wallpaperCachedNetworkPath"
    private const val KEY_GRADIENT_COLORS = "wallpaperGradientColors"
    private const val KEY_GRADIENT_DIRECTION = "wallpaperGradientDirection"
    private const val KEY_OPACITY = "wallpaperOpacity"
    private const val KEY_BLUR = "wallpaperBlur"
    private const val KEY_DARK_OVERLAY = "wallpaperDarkOverlay"
    private const val KEY_TEXT_MODE = "wallpaperTextMode"
    private const val KEY_HISTORY = "wallpaperHistory"
    private const val MAX_HISTORY = 20
    private const val MAX_WALLPAPER_BYTES = 30L * 1024 * 1024

    private val gson = Gson()
    // 从默认客户端派生（代理/共享 DNS/hosts 全继承），取用时才建，不挡冷启动
    private fun http(): OkHttpClient =
        com.github.tvbox.osc.util.OkGoHelper.getDefaultClient().newBuilder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()

    /** 网络壁纸下载序号：连点多张时只认最后一次，慢的旧下载不覆盖新图 */
    private val downloadSeq = java.util.concurrent.atomic.AtomicInteger(0)

    /** 在飞的下载 Call：换图/清除时直接 cancel，旧下载立即释放连接不等超时 */
    @Volatile
    private var activeDownloadCall: okhttp3.Call? = null

    private val _state = MutableStateFlow(load())
    val state: StateFlow<WallpaperState> = _state.asStateFlow()

    private fun load(): WallpaperState {
        val colorsJson = Prefs.get<String>(KEY_GRADIENT_COLORS, "") ?: ""
        val colors = runCatching {
            val list = gson.fromJson<List<Long>>(
                colorsJson,
                // 必须装箱：Long::class.java 是基本类型 long，getParameterized 会抛 IllegalArgumentException
                TypeToken.getParameterized(List::class.java, Long::class.javaObjectType).type,
            )
            if (list.isNullOrEmpty()) null else list.map { Color(it.toInt()) }
        }.getOrNull()
        val historyJson = Prefs.get<String>(KEY_HISTORY, "") ?: ""
        val history = runCatching {
            gson.fromJson<List<WallpaperHistoryItem>>(
                historyJson,
                TypeToken.getParameterized(List::class.java, WallpaperHistoryItem::class.java).type,
            )
        }.getOrNull().orEmpty().filter { item ->
            // 过滤掉已经不存在的文件
            item.typeName == WallpaperType.GRADIENT || File(item.path).exists()
        }.let { items ->
            // 旧数据历史可能超上限：截断并删掉溢出项的缓存文件（本地/网络都删，
            // 但不删当前正在用的本地/缓存路径，免得壁纸当场失效）
            if (items.size <= MAX_HISTORY) items
            else {
                val keepPaths = setOf(
                    Prefs.get<String>(KEY_LOCAL_PATH, "") ?: "",
                    Prefs.get<String>(KEY_CACHED_PATH, "") ?: "",
                )
                items.drop(MAX_HISTORY).forEach { deleteHistoryFile(it, keepPaths) }
                items.take(MAX_HISTORY)
            }
        }
        return WallpaperState(
            enabled = Prefs.get<Boolean>(KEY_ENABLED, false) ?: false,
            type = WallpaperType.fromValue(Prefs.get<Int>(KEY_TYPE, 0) ?: 0),
            localPath = Prefs.get<String>(KEY_LOCAL_PATH, "") ?: "",
            networkUrl = Prefs.get<String>(KEY_NETWORK_URL, "") ?: "",
            cachedNetworkPath = Prefs.get<String>(KEY_CACHED_PATH, "") ?: "",
            gradientColors = colors ?: listOf(
                Color(0xFF6366F1), Color(0xFF8B5CF6), Color(0xFFEC4899),
            ),
            gradientDirection = GradientDirection.fromValue(
                Prefs.get<Int>(KEY_GRADIENT_DIRECTION, 0) ?: 0,
            ),
            opacity = Prefs.get<Float>(KEY_OPACITY, 1.0f) ?: 1.0f,
            blur = Prefs.get<Float>(KEY_BLUR, 0.0f) ?: 0.0f,
            darkOverlay = Prefs.get<Float>(KEY_DARK_OVERLAY, 0.0f) ?: 0.0f,
            textMode = Prefs.get<Int>(KEY_TEXT_MODE, 0) ?: 0,
            history = history,
        )
    }

    private fun update(transform: (WallpaperState) -> WallpaperState) {
        _state.value = transform(_state.value)
    }

    // ──────── 设置项（全部落 Prefs） ────────

    fun setEnabled(value: Boolean) {
        update { it.copy(enabled = value) }
        Prefs.put(KEY_ENABLED, value)
    }

    fun setType(value: WallpaperType) {
        update { it.copy(type = value) }
        Prefs.put(KEY_TYPE, value.value)
    }

    fun setTextMode(value: Int) {
        update { it.copy(textMode = value) }
        Prefs.put(KEY_TEXT_MODE, value)
    }

    fun setOpacity(value: Float) {
        update { it.copy(opacity = value) }
        Prefs.put(KEY_OPACITY, value)
    }

    fun setBlur(value: Float) {
        update { it.copy(blur = value) }
        Prefs.put(KEY_BLUR, value)
    }

    fun setDarkOverlay(value: Float) {
        update { it.copy(darkOverlay = value) }
        Prefs.put(KEY_DARK_OVERLAY, value)
    }

    fun setGradientColors(colors: List<Color>) {
        update { it.copy(gradientColors = colors) }
        Prefs.put(KEY_GRADIENT_COLORS, gson.toJson(colors.map { it.toArgbLong() }))
    }

    fun setGradientDirection(direction: GradientDirection) {
        update { it.copy(gradientDirection = direction) }
        Prefs.put(KEY_GRADIENT_DIRECTION, direction.value)
    }

    /**
     * 设置本地壁纸：pickedUri 复制到持久化 wallpaper_cache 目录，
     * 防止清理缓存时被删。
     */
    suspend fun setLocalImage(context: Context, pickedUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val dir = cacheDir(context)
        val id = md5(pickedUri.toString())
        // 先写临时文件：限量流式复制（超 30MB 中止）、校验图片魔数，
        // 都过了才原子改名，失败不留半截文件、也不覆盖正在用的旧壁纸
        val tmp = File(dir, "local_$id.tmp")
        val ext = runCatching {
            context.contentResolver.openInputStream(pickedUri)?.use { input ->
                copyBoundedWithMagic(input, tmp)
            }
        }.getOrNull()
        if (ext == null) {
            runCatching { tmp.delete() }
            return@withContext false
        }
        val dest = File(dir, "local_$id$ext")
        if (!tmp.renameTo(dest)) {
            runCatching { tmp.copyTo(dest, overwrite = true); tmp.delete() }
                .getOrElse { return@withContext false }
        }
        applyLocalPath(dest.absolutePath)
        true
    }

    /**
     * 流式复制到 tmp 并认魔数：最多写 [MAX_WALLPAPER_BYTES]，超了中止返回 null；
     * 头 12 字节认不出图片格式也返回 null。不整文件读进内存。
     */
    private fun copyBoundedWithMagic(input: java.io.InputStream, tmp: File): String? {
        val head = ByteArray(12)
        var headLen = 0
        var total = 0L
        tmp.outputStream().use { out ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_WALLPAPER_BYTES) return null
                if (headLen < head.size) {
                    val take = minOf(read, head.size - headLen)
                    System.arraycopy(buffer, 0, head, headLen, take)
                    headLen += take
                }
                out.write(buffer, 0, read)
            }
        }
        if (headLen < head.size) return null
        return imageExtOf(head)
    }

    /** 直接采用缓存目录内已有文件（历史切换同路径） */
    private fun applyLocalPath(path: String) {
        update { it.copy(localPath = path) }
        Prefs.put(KEY_LOCAL_PATH, path)
        addToHistory(
            WallpaperHistoryItem(
                id = md5(path),
                type = WallpaperType.LOCAL.value,
                path = path,
                name = path.substringAfterLast('/'),
            ),
        )
    }

    /** 清除本地壁纸 */
    fun resetLocalPath() {
        update { it.copy(localPath = "") }
        Prefs.put(KEY_LOCAL_PATH, "")
    }

    /** 清除网络壁纸 */
    fun resetNetworkUrl() {
        downloadSeq.incrementAndGet()
        activeDownloadCall?.cancel()
        update { it.copy(networkUrl = "", cachedNetworkPath = "") }
        Prefs.put(KEY_NETWORK_URL, "")
        Prefs.put(KEY_CACHED_PATH, "")
    }

    /** 设置网络壁纸 URL 并缓存：换图先清旧缓存路径，下载期间在线加载新图，不拿旧图冒充 */
    suspend fun setNetworkUrl(context: Context, url: String, name: String? = null) =
        withContext(Dispatchers.IO) {
            val seq = downloadSeq.incrementAndGet()
            // 新图顶掉旧下载：先 cancel 在飞的 Call，旧协程随后按 seq 作废
            activeDownloadCall?.cancel()
            if (url.isEmpty()) {
                update { it.copy(networkUrl = "", cachedNetworkPath = "") }
                Prefs.put(KEY_NETWORK_URL, "")
                Prefs.put(KEY_CACHED_PATH, "")
                return@withContext
            }
            update { it.copy(networkUrl = url, cachedNetworkPath = "") }
            Prefs.put(KEY_NETWORK_URL, url)
            Prefs.put(KEY_CACHED_PATH, "")

            val id = md5(url)
            val existing = _state.value.history.firstOrNull { it.id == id }
            if (existing != null && File(existing.path).exists()) {
                if (seq != downloadSeq.get()) return@withContext
                update { it.copy(cachedNetworkPath = existing.path, isDownloading = false) }
                Prefs.put(KEY_CACHED_PATH, existing.path)
                return@withContext
            }
            downloadAndCache(context, url, name, seq)
        }

    private suspend fun downloadAndCache(context: Context, url: String, name: String?, seq: Int) =
        withContext(Dispatchers.IO) {
            update { it.copy(isDownloading = true) }
            try {
                val request = okhttp3.Request.Builder()
                    .url(url)
                    .apply {
                        WallpaperLibraryApi.getImageHeaders(url).forEach { (k, v) -> header(k, v) }
                    }
                    .build()
                val call = http().newCall(request)
                activeDownloadCall = call
                call.executeCancellable { response ->
                    val body = response.body
                    // 非 2xx / 无体 / 超上限都不落盘，缓存路径保持空，背景层在线加载
                    if (!response.isSuccessful || body == null) return@executeCancellable
                    if (body.contentLength() > MAX_WALLPAPER_BYTES) return@executeCancellable
                    if (seq != downloadSeq.get()) return@executeCancellable
                    val id = md5(url)
                    // 流式落临时文件：contentLength 可能撒谎或缺失，边写边限量，
                    // 不把整张图（上限 30MB）读进内存；魔数不对（HTML 错误页）不落盘
                    val tmp = File(cacheDir(context), "$id.tmp")
                    val ext = body.byteStream().use { copyBoundedWithMagic(it, tmp) }
                    if (ext == null) {
                        runCatching { tmp.delete() }
                        return@executeCancellable
                    }
                    if (seq != downloadSeq.get()) {
                        // 下载期间用户已换图：旧图不落盘、不进历史，不留孤儿文件
                        runCatching { tmp.delete() }
                        return@executeCancellable
                    }
                    val file = File(cacheDir(context), "$id$ext")
                    // 临时文件写完再原子改名，写一半不被背景层读到
                    if (!tmp.renameTo(file)) {
                        tmp.copyTo(file, overwrite = true)
                        tmp.delete()
                    }
                    if (seq != downloadSeq.get()) return@executeCancellable
                    update { it.copy(cachedNetworkPath = file.absolutePath) }
                    Prefs.put(KEY_CACHED_PATH, file.absolutePath)
                    addToHistory(
                        WallpaperHistoryItem(
                            id = id,
                            type = WallpaperType.NETWORK.value,
                            path = file.absolutePath,
                            originalUrl = url,
                            name = name ?: extractNameFromUrl(url),
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 下载失败保持在线加载，不清 networkUrl（被新图 cancel 的旧下载也走这里，seq 已作废）
            } finally {
                if (seq == downloadSeq.get()) activeDownloadCall = null
                if (seq == downloadSeq.get()) update { it.copy(isDownloading = false) }
            }
        }

    /** 按魔数认图片格式，认不出返回 null */
    private fun imageExtOf(bytes: ByteArray): String? {
        if (bytes.size < 12) return null
        fun at(i: Int) = bytes[i].toInt() and 0xFF
        return when {
            at(0) == 0xFF && at(1) == 0xD8 && at(2) == 0xFF -> ".jpg"
            at(0) == 0x89 && at(1) == 0x50 && at(2) == 0x4E && at(3) == 0x47 -> ".png"
            at(0) == 0x47 && at(1) == 0x49 && at(2) == 0x46 -> ".gif"
            at(0) == 0x52 && at(1) == 0x49 && at(2) == 0x46 && at(3) == 0x46 &&
                at(8) == 0x57 && at(9) == 0x45 && at(10) == 0x42 && at(11) == 0x50 -> ".webp"
            // HEIC/AVIF：ftyp 盒子，本地相册选图常见，不能因为认不出就拒绝导入
            at(4) == 0x66 && at(5) == 0x74 && at(6) == 0x79 && at(7) == 0x70 -> ".heic"
            else -> null
        }
    }

    private fun extractNameFromUrl(url: String): String =
        url.substringBefore('?').substringAfterLast('/').substringBefore('.')
            .ifEmpty { "网络壁纸" }

    // ──────── 历史 ────────

    private fun addToHistory(item: WallpaperHistoryItem) {
        val current = _state.value.history.toMutableList()
        current.removeAll { it.id == item.id }
        current.add(0, item)
        while (current.size > MAX_HISTORY) {
            val removed = current.removeAt(current.lastIndex)
            // 溢出的缓存文件连文件一起删，本地图和网络图一样（原来只删网络图，
            // 本地壁纸文件在 wallpaper_cache 里只增不减）
            deleteHistoryFile(removed)
        }
        update { it.copy(history = current) }
        saveHistory(current)
    }

    /** 从历史切换壁纸：文件存在才切，切完自动启用 */
    fun switchToHistoryItem(item: WallpaperHistoryItem) {
        if (!File(item.path).exists()) {
            val current = _state.value.history.filterNot { it.id == item.id }
            update { it.copy(history = current) }
            saveHistory(current)
            return
        }
        setType(item.typeName)
        if (item.typeName == WallpaperType.LOCAL) {
            update { it.copy(localPath = item.path) }
            Prefs.put(KEY_LOCAL_PATH, item.path)
        } else {
            update { it.copy(networkUrl = item.originalUrl ?: "", cachedNetworkPath = item.path) }
            Prefs.put(KEY_NETWORK_URL, item.originalUrl ?: "")
            Prefs.put(KEY_CACHED_PATH, item.path)
        }
        val current = _state.value.history.toMutableList()
        current.removeAll { it.id == item.id }
        current.add(0, item)
        update { it.copy(history = current) }
        saveHistory(current)
        if (!_state.value.enabled) setEnabled(true)
    }

    fun removeHistoryItem(item: WallpaperHistoryItem) {
        val current = _state.value.history.filterNot { it.id == item.id }
        deleteHistoryFile(item)
        update { it.copy(history = current) }
        saveHistory(current)
    }

    fun clearHistory() {
        _state.value.history.forEach { item -> deleteHistoryFile(item) }
        update { it.copy(history = emptyList()) }
        saveHistory(emptyList())
    }

    /**
     * 删历史项在 wallpaper_cache 里的文件（本地/网络都删）。
     * 当前正在用的本地路径/网络缓存路径不删，免得删历史把当前壁纸删没；
     * keepPaths 供 load() 时 state 还没建好、只能从 Prefs 读当前路径用。
     */
    private fun deleteHistoryFile(
        item: WallpaperHistoryItem,
        keepPaths: Set<String> = setOf(_state.value.localPath, _state.value.cachedNetworkPath),
    ) {
        if (item.typeName == WallpaperType.GRADIENT) return
        if (!item.path.contains("wallpaper_cache")) return
        if (item.path in keepPaths) return
        runCatching { File(item.path).delete() }
    }

    private fun saveHistory(history: List<WallpaperHistoryItem>) {
        Prefs.put(KEY_HISTORY, gson.toJson(history))
    }

    /** 重置为默认 */
    fun resetToDefault() {
        setEnabled(false)
        setType(WallpaperType.LOCAL)
        update {
            it.copy(
                localPath = "",
                networkUrl = "",
                cachedNetworkPath = "",
                gradientColors = listOf(
                    Color(0xFF6366F1), Color(0xFF8B5CF6), Color(0xFFEC4899),
                ),
                gradientDirection = GradientDirection.TOP_TO_BOTTOM,
                opacity = 1.0f,
                blur = 0.0f,
                darkOverlay = 0.0f,
                textMode = 0,
            )
        }
        Prefs.put(KEY_LOCAL_PATH, "")
        Prefs.put(KEY_NETWORK_URL, "")
        Prefs.put(KEY_CACHED_PATH, "")
        setGradientColors(listOf(Color(0xFF6366F1), Color(0xFF8B5CF6), Color(0xFFEC4899)))
        setGradientDirection(GradientDirection.TOP_TO_BOTTOM)
        setOpacity(1.0f)
        setBlur(0.0f)
        setDarkOverlay(0.0f)
        setTextMode(0)
    }

    // ──────── 工具 ────────

    private fun cacheDir(context: Context): File =
        File(context.filesDir, "wallpaper_cache").apply { mkdirs() }

    internal fun md5(input: String): String =
        MessageDigest.getInstance("MD5").digest(input.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private fun Color.toArgbLong(): Long = (android.graphics.Color.argb(
        (alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt(),
    )).toLong() and 0xFFFFFFFFL
}

// ──────── 派生态（顶层扩展供全局取色） ────────

/** 是否使用浅色文字（深色壁纸模式） */
val WallpaperState.useLightText: Boolean get() = textMode == 0

/** 检查当前壁纸是否有效 */
val WallpaperState.hasValidWallpaper: Boolean
    get() = when (type) {
        WallpaperType.LOCAL -> localPath.isNotEmpty() && File(localPath).exists()
        WallpaperType.NETWORK ->
            (cachedNetworkPath.isNotEmpty() && File(cachedNetworkPath).exists()) ||
                networkUrl.isNotEmpty()
        WallpaperType.GRADIENT -> gradientColors.isNotEmpty()
    }

val WallpaperState.isActive: Boolean get() = enabled && hasValidWallpaper

/** 壁纸模式主文字色：浅色文字=白 / 深色文字=黑 */
fun WallpaperState.textColor(alpha: Float = 1f): Color =
    if (useLightText) Color.White.copy(alpha = alpha) else Color.Black.copy(alpha = alpha)

/** 壁纸模式次要文字色 */
fun WallpaperState.secondaryTextColor(): Color =
    if (useLightText) Color.White.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.54f)

/** 壁纸模式主/次图标色 */
fun WallpaperState.iconColor(isPrimary: Boolean = true): Color =
    if (useLightText) {
        if (isPrimary) Color.White else Color.White.copy(alpha = 0.7f)
    } else {
        if (isPrimary) Color.Black.copy(alpha = 0.87f) else Color.Black.copy(alpha = 0.54f)
    }

/** 壁纸模式边框色 */
fun WallpaperState.borderColor(): Color =
    if (useLightText) Color.White.copy(alpha = 0.3f) else Color.Black.copy(alpha = 0.2f)

/** 壁纸模式卡片描边色 */
fun WallpaperState.cardBorderColor(): Color =
    if (useLightText) Color.White.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.15f)

/** 按实际绘制尺寸算渐变起止点（Compose 偏移量是像素，等价 Flutter Alignment 语义） */
fun WallpaperState.gradientBrush(size: Size): Brush {
    val (start, end) = when (gradientDirection) {
        GradientDirection.TOP_TO_BOTTOM -> Offset(size.width / 2f, 0f) to Offset(size.width / 2f, size.height)
        GradientDirection.LEFT_TO_RIGHT -> Offset(0f, size.height / 2f) to Offset(size.width, size.height / 2f)
        GradientDirection.TOP_LEFT_TO_BOTTOM_RIGHT -> Offset.Zero to Offset(size.width, size.height)
        GradientDirection.TOP_RIGHT_TO_BOTTOM_LEFT -> Offset(size.width, 0f) to Offset(0f, size.height)
    }
    return Brush.linearGradient(
        0f to gradientColors.getOrElse(0) { Color.Gray },
        (if (gradientColors.size > 1) 0.5f else 1f) to gradientColors.getOrElse(1) {
            gradientColors.first()
        },
        1f to gradientColors.last(),
        start = start,
        end = end,
    )
}

/** 预设方案 */
object WallpaperPresets {
    data class GradientPreset(val name: String, val colors: List<Color>)
    data class NetworkPreset(val name: String, val url: String)

    val gradients = listOf(
        GradientPreset("梦幻紫", listOf(Color(0xFF6366F1), Color(0xFF8B5CF6), Color(0xFFEC4899))),
        GradientPreset("海洋蓝", listOf(Color(0xFF0EA5E9), Color(0xFF06B6D4), Color(0xFF14B8A6))),
        GradientPreset("日落橙", listOf(Color(0xFFF97316), Color(0xFFEF4444), Color(0xFFEC4899))),
        GradientPreset("森林绿", listOf(Color(0xFF10B981), Color(0xFF059669), Color(0xFF0D9488))),
        GradientPreset("暗夜黑", listOf(Color(0xFF1F2937), Color(0xFF111827), Color(0xFF030712))),
        GradientPreset("极光紫", listOf(Color(0xFF7C3AED), Color(0xFFA855F7), Color(0xFFD946EF))),
        GradientPreset("金色黎明", listOf(Color(0xFFF59E0B), Color(0xFFEAB308), Color(0xFFA3E635))),
        GradientPreset("玫瑰粉", listOf(Color(0xFFF472B6), Color(0xFFEC4899), Color(0xFFDB2777))),
        GradientPreset("深空蓝", listOf(Color(0xFF1E3A5F), Color(0xFF0F172A), Color(0xFF020617))),
        GradientPreset("赛博朋克", listOf(Color(0xFF06B6D4), Color(0xFFD946EF), Color(0xFFF97316))),
    )

    val networkWallpapers = listOf(
        NetworkPreset("星空", "https://images.unsplash.com/photo-1419242902214-272b3f66ee7a?w=1080"),
        NetworkPreset("山脉", "https://images.unsplash.com/photo-1506905925346-21bda4d32df4?w=1080"),
        NetworkPreset("海洋", "https://images.unsplash.com/photo-1505118380757-91f5f5632de0?w=1080"),
        NetworkPreset("森林", "https://images.unsplash.com/photo-1448375240586-882707db888b?w=1080"),
        NetworkPreset("城市夜景", "https://images.unsplash.com/photo-1514565131-fce0801e5785?w=1080"),
    )
}
