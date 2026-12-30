package com.github.tvbox.osc.mobile.ui.navigation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.github.tvbox.osc.mobile.data.executeCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * 自定义导航图标的引用规则：
 * 空串用模块自带图标，`mod:<条目 key>` 借用别的条目图标，`img:<文件名>` 用 [NavigationIconImages] 存下的图片。
 */
object NavigationIconImages {
    const val MODULE_PREFIX = "mod:"
    const val IMAGE_PREFIX = "img:"

    private const val FOLDER = "nav_icons"
    private const val SIDE_PX = 192
    private const val MAX_SVG_BYTES = 256 * 1024
    /** 图标源图上限：最终只存 192px 方图，源图再大也用不上；整文件读入前先掐住。 */
    private const val MAX_SOURCE_BYTES = 8 * 1024 * 1024
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
    private val namePattern = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")
    private val svgHead = Regex("^\\s*(<\\?xml[^>]*>\\s*)?(<!--[\\s\\S]*?-->\\s*)*(<!DOCTYPE[^>]*>\\s*)?<svg", RegexOption.IGNORE_CASE)

    // 从默认客户端派生（代理/共享 DNS/hosts 全继承），取用时才建，不挡冷启动
    private fun http(): OkHttpClient =
        com.github.tvbox.osc.util.OkGoHelper.getDefaultClient().newBuilder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()

    fun isImage(ref: String?): Boolean = ref.orEmpty().startsWith(IMAGE_PREFIX)

    fun isModule(ref: String?): Boolean = ref.orEmpty().startsWith(MODULE_PREFIX)

    /** 存储目录：filesDir 下，清缓存不受影响 */
    fun dir(context: Context): File = File(context.filesDir, FOLDER).apply { if (!exists()) mkdirs() }

    /** 按引用取图片文件，不存在时返回 null */
    fun fileOf(context: Context, ref: String?): File? {
        if (!isImage(ref)) return null
        val name = ref!!.removePrefix(IMAGE_PREFIX)
        if (!namePattern.matches(name)) return null
        return File(dir(context), name).takeIf { it.isFile }
    }

    /** 相册选图：居中裁成正方形再存；超上限直接拒绝，不整文件读进内存 */
    suspend fun saveLocal(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { readBounded(it, MAX_SOURCE_BYTES) }
        }.getOrNull() ?: return@withContext null
        save(context, bytes)
    }

    /** 最多读 limit+1 字节，超了返回 null；流多长都不整包进内存。 */
    private fun readBounded(input: java.io.InputStream, limit: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    /**
     * 用户粘贴的内容：SVG 源码直接存，data: 链接就地解码，http(s) 地址先下载。
     */
    suspend fun saveUserInput(context: Context, raw: String): String? = withContext(Dispatchers.IO) {
        val text = raw.trim()
        when {
            text.isEmpty() -> null
            looksLikeSvg(text) -> if (text.length > MAX_SVG_BYTES) null else saveSvg(context, text.toByteArray())
            text.startsWith("data:", ignoreCase = true) -> saveDataUri(context, text)
            text.startsWith("http://") || text.startsWith("https://") -> download(context, text)
            else -> null
        }
    }

    /** 导入分享来的内联图标：写成文件，配置里只留 img: 引用 */
    fun saveDataUri(context: Context, dataUri: String): String? {
        val bytes = dataUriBytes(dataUri) ?: return null
        return save(context, bytes)
    }

    /** 单图标导出：SVG 给源码，位图给 data URI，对方粘进「链接/代码」就能用 */
    fun exportText(context: Context, ref: String?): String? {
        val file = fileOf(context, ref) ?: return null
        // 旧版本存下的异常大文件不整包读入导出
        if (file.length() > MAX_SOURCE_BYTES) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        return if (file.name.endsWith(".svg")) String(bytes, Charsets.UTF_8)
        else "data:image/png;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun looksLikeSvg(text: String): Boolean = svgHead.containsMatchIn(text)

    private fun decodeBase64(payload: String): ByteArray? =
        runCatching { android.util.Base64.decode(payload, android.util.Base64.DEFAULT) }.getOrNull()

    private fun dataUriBytes(uri: String): ByteArray? {
        // base64 膨胀约 4/3，解码前先按文本长度掐上限
        if (uri.length > MAX_SOURCE_BYTES / 3 * 4 + 1024) return null
        val comma = uri.indexOf(',')
        if (comma < 0) return null
        val head = uri.substring(0, comma)
        val payload = uri.substring(comma + 1)
        return if (head.contains(";base64", ignoreCase = true)) decodeBase64(payload)
        else Uri.decode(payload).toByteArray()
    }

    private suspend fun download(context: Context, url: String): String? {
        val bytes = try {
            val request = okhttp3.Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .apply { runCatching { java.net.URI(url) }.getOrNull()?.host?.let { header("Referer", "https://$it/") } }
                .build()
            // 保存 Call 并随协程取消：离开设置页/取消导入时立即断开，不等读超时
            http().newCall(request).executeCancellable { response ->
                val body = response.body
                if (!response.isSuccessful || body == null) null
                else if (body.contentLength() > MAX_SOURCE_BYTES) null
                else body.byteStream().use { readBounded(it, MAX_SOURCE_BYTES) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null
        return save(context, bytes)
    }

    private fun save(context: Context, bytes: ByteArray): String? {
        if (bytes.isEmpty() || bytes.size > MAX_SOURCE_BYTES) return null
        if (looksLikeSvg(String(bytes, Charsets.UTF_8))) return saveSvg(context, bytes)
        val bitmap = runCatching { squareSource(bytes) }.getOrNull() ?: return null
        val square = runCatching { cropSquare(bitmap) }.getOrElse { bitmap }
        val png = ByteArrayOutputStream().use { out ->
            square.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
        if (square !== bitmap) square.recycle()
        bitmap.recycle()
        return write(context, png, ".png")
    }

    /** SVG 是矢量的，原样存盘交给 Coil 的 SvgDecoder 渲染 */
    private fun saveSvg(context: Context, bytes: ByteArray): String? {
        if (bytes.size > MAX_SVG_BYTES) return null
        return write(context, bytes, ".svg")
    }

    private fun write(context: Context, bytes: ByteArray, extension: String): String {
        val name = md5(bytes) + extension
        val file = File(dir(context), name)
        if (!file.exists()) file.writeBytes(bytes)
        return IMAGE_PREFIX + name
    }

    /** 解码前先按目标尺寸取样，避免整张大图进内存；直接用已有字节，不再复制一份 */
    private fun squareSource(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= SIDE_PX * 2 && bounds.outHeight / (sample * 2) >= SIDE_PX * 2) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun cropSquare(source: Bitmap): Bitmap {
        val size = minOf(source.width, source.height)
        val left = (source.width - size) / 2
        val top = (source.height - size) / 2
        val square = Bitmap.createBitmap(source, left, top, size, size)
        return if (size == SIDE_PX) square else Bitmap.createScaledBitmap(square, SIDE_PX, SIDE_PX, true)
    }

    private fun md5(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
}
