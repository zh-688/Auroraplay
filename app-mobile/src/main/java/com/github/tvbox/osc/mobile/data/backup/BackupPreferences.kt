package com.github.tvbox.osc.mobile.data.backup

import android.content.Context
import android.content.SharedPreferences
import com.github.tvbox.osc.util.Prefs
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject

internal typealias PreferenceValues = Map<String, Map<String, Any>>

/** Portable backup preferences are exported as-is. */
internal fun portablePreferences(values: PreferenceValues): PreferenceValues = values

internal fun encodePreferences(values: PreferenceValues): JSONObject = JSONObject().apply {
    values.toSortedMap().forEach { (name, entries) ->
        put(name, JSONObject().apply {
            entries.toSortedMap().forEach { (key, value) ->
                val item = JSONObject()
                when (value) {
                    is String -> item.put("type", "string").put("value", value)
                    is Boolean -> item.put("type", "boolean").put("value", value)
                    is Int -> item.put("type", "int").put("value", value.toString())
                    is Long -> item.put("type", "long").put("value", value.toString())
                    is Float -> item.put("type", "float").put("value", value.toRawBits().toString())
                    is Set<*> -> {
                        if (value.any { it !is String }) throw IOException("不支持的偏好设置类型")
                        item.put("type", "set").put("value", JSONArray(value.filterIsInstance<String>().sorted()))
                    }
                    else -> throw IOException("不支持的偏好设置类型")
                }
                put(key, item)
            }
        })
    }
}

internal fun decodePreferences(json: JSONObject): PreferenceValues {
    if (json.length() > 512) throw IOException("备份中的偏好设置文件过多")
    val result = linkedMapOf<String, Map<String, Any>>()
    var total = 0
    json.keys().forEach { name ->
        if (name.isBlank() || name.length > 240 || name.any { it == '/' || it == '\\' || it.isISOControl() } || name == "." || name == "..") {
            throw IOException("备份中的偏好设置名称无效")
        }
        // 旧版备份的 Hawk 加密设置与密钥不迁移：跳过这两组，其余照常恢复，不崩。
        if (name == "Hawk2" || name == "crypto.KEY_256") return@forEach
        val entries = json.getJSONObject(name)
        total += entries.length()
        if (total > 100_000) throw IOException("备份中的设置项过多")
        result[name] = entries.keys().asSequence().associateWith { key ->
            val item = entries.getJSONObject(key)
            val value = item.get("value")
            when (item.getString("type")) {
                "string" -> value as? String ?: throw IOException("字符串设置格式错误")
                "boolean" -> value as? Boolean ?: throw IOException("开关设置格式错误")
                "int" -> (value as? String)?.toIntOrNull() ?: throw IOException("整数设置格式错误")
                "long" -> (value as? String)?.toLongOrNull() ?: throw IOException("长整数设置格式错误")
                "float" -> Float.fromBits((value as? String)?.toIntOrNull() ?: throw IOException("小数设置格式错误"))
                "set" -> {
                    val array = value as? JSONArray ?: throw IOException("集合设置格式错误")
                    if (array.length() > 100_000) throw IOException("集合设置过大")
                    (0 until array.length()).map { array.get(it) as? String ?: throw IOException("集合设置格式错误") }.toSet()
                }
                else -> throw IOException("备份含有不支持的设置类型")
            }
        }
    }
    return result
}

internal fun replacePreferences(preferences: SharedPreferences, entries: Map<String, Any>): Boolean {
    val editor = preferences.edit().clear()
    entries.forEach { (key, value) ->
        when (value) {
            is String -> editor.putString(key, value)
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            else -> throw IOException("不支持的偏好设置类型")
        }
    }
    return editor.commit()
}

/** 只在内存副本中更新迁移后的路径，不切换正在运行的 Prefs 实例。 */
internal fun relocatePreferences(context: Context, values: PreferenceValues, paths: Map<String, String>, configPaths: Map<String, String> = emptyMap()): PreferenceValues {
    val replacements = paths.filter { (old, new) -> old != new }.toList()
    val configReplacements = configPaths.filter { (old, new) -> old != new }.toList()
    val timePrefix = "total_watched_ms:"
    var restored = values
    val watchTimes = values["watch_time"]
    if (watchTimes != null && configReplacements.isNotEmpty()) {
        restored = restored + ("watch_time" to watchTimes.mapKeys { (key, _) ->
            if (key.startsWith(timePrefix)) timePrefix + relocateConfigAddress(key.removePrefix(timePrefix), configReplacements) else key
        })
    }
    val prefs = restored[Prefs.NAME] ?: return restored
    if (replacements.isEmpty() && configReplacements.isEmpty()) return restored
    val pathKeys = listOf("wallpaperLocalPath", "wallpaperCachedNetworkPath", "wallpaperHistory", "danmu_font", "koreplay_local_script_sources")
    val configKeys = setOf("api_url", "api_history", "api_line_list", "api_line_source")
    val adjustedPrefs = prefs.mapValues { (key, value) ->
        if (value !is String) return@mapValues value
        var adjusted: String = value
        if (key in pathKeys) replacements.forEach { (old, new) ->
            adjusted = adjusted.replace("$old/", "$new/").replace(old.replace("/", "\\/") + "\\/", new.replace("/", "\\/") + "\\/")
        }
        // Only addresses under the managed package root move. User-managed clan paths and
        // remote subscriptions remain unchanged, including inside line lists.
        if (key in configKeys && configReplacements.isNotEmpty()) {
            adjusted = relocateConfigValue(adjusted, configReplacements, key)
        }
        adjusted
    }
    return restored + (Prefs.NAME to adjustedPrefs)
}

/** Prefs 集合值是带标记的 JSON 字符串；普通字符串直接按地址迁移。 */
private fun relocateConfigValue(value: String, replacements: List<Pair<String, String>>, field: String): String {
    val jsonStart = value.indexOfFirst { it == '[' || it == '{' }
    if (jsonStart < 0) return relocateConfigAddress(value, replacements)
    val parsed = runCatching { JsonParser.parseString(value.substring(jsonStart)) }.getOrNull()
        ?: return relocateConfigAddress(value, replacements)
    val relocated = relocateConfigJson(parsed, replacements, field)
    return if (relocated == parsed) value else value.substring(0, jsonStart) + relocated.toString()
}

private fun relocateConfigJson(value: JsonElement, replacements: List<Pair<String, String>>, field: String, depth: Int = 0): JsonElement = when {
    depth > 64 -> throw IOException("备份中的配置设置层级过深")
    value.isJsonArray -> JsonArray().apply { value.asJsonArray.forEach { add(relocateConfigJson(it, replacements, field, depth + 1)) } }
    value.isJsonPrimitive && value.asJsonPrimitive.isString -> {
        val text = value.asString
        val relocated = when (field) {
            "api_line_list" -> {
                val split = text.indexOf('\t')
                if (split < 0) relocateConfigAddress(text, replacements)
                else text.substring(0, split + 1) + relocateConfigAddress(text.substring(split + 1), replacements)
            }
            else -> relocateConfigAddress(text, replacements)
        }
        if (relocated == text) value else JsonPrimitive(relocated)
    }
    else -> value
}

internal fun relocateConfigAddress(value: String, replacements: List<Pair<String, String>>): String {
    val replacement = replacements.firstOrNull { (old, _) -> value.startsWith("$old/") } ?: return value
    return replacement.second + value.removePrefix(replacement.first)
}
