package com.github.tvbox.osc.mobile.data.backup

import com.github.tvbox.osc.mobile.data.backup.BackupRules.Kind
import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.Setting
import com.github.tvbox.osc.util.Settings
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 备份/恢复设置值合同：所有设置类型经 backup.json 文本往返后值与类型不变。
 * 回归锚点 c0f0c96：注册表存 Java 装箱类型，kindOf 拿 Kotlin 基本类型比，
 * 开关/小数/长整数曾被误判成字符串整批漏备份——这里逐类型钉死。
 */
class BackupRulesTest {

    /** 模拟 backup.json 落盘再读回：toJson -> JSON 文本 -> 解析 -> fromJson。 */
    private fun roundTrip(kind: Kind, raw: Any): Any {
        val json = BackupRules.toJson(kind, raw)
            ?: throw AssertionError("$kind 的 $raw 导出成了 null（会被当坏值丢掉）")
        val reread: JsonElement = JsonParser.parseString(Gson().toJson(json))
        return BackupRules.fromJson(kind, reread, "test_key")
    }

    @Test fun kindOfMapsEverySettingFactoryToItsOwnKind() {
        assertEquals(Kind.BOOL, BackupRules.kindOf(Setting.bool("k", true, Setting.Group.PLAYBACK)))
        assertEquals(Kind.INT, BackupRules.kindOf(Setting.integer("k", 1, Setting.Group.PLAYBACK)))
        assertEquals(Kind.INT, BackupRules.kindOf(Setting.integerOrNull("k", Setting.Group.PLAYBACK)))
        assertEquals(Kind.LONG, BackupRules.kindOf(Setting.longNum("k", 1L, Setting.Group.PLAYBACK)))
        assertEquals(Kind.FLOAT, BackupRules.kindOf(Setting.floatNum("k", 1f, Setting.Group.PLAYBACK)))
        assertEquals(Kind.STRING, BackupRules.kindOf(Setting.string("k", "", Setting.Group.PLAYBACK)))
        assertEquals(Kind.STRING, BackupRules.kindOf(Setting.stringOrNull("k", Setting.Group.PLAYBACK)))
        assertEquals(Kind.LIST, BackupRules.kindOf(Setting.stringList("k", Setting.Group.PLAYBACK)))
    }

    @Test fun everyRegisteredSettingDefaultRoundTripsWithItsType() {
        // 注册表新增设置类型而 kindOf 没跟上时，非字符串默认值会导出成 null，这里当场红。
        var checked = 0
        for (setting in Settings.all()) {
            val value = setting.defaultValue ?: continue // 默认 null 的播种键没存过保持缺席，不走编解码
            val kind = BackupRules.kindOf(setting)
            if (setting.type != String::class.java) {
                assertTrue("${setting.key} 被误判成字符串", kind != Kind.STRING)
            }
            val restored = roundTrip(kind, value)
            if (kind == Kind.LIST) {
                assertEquals(setting.key, value, Prefs.decodeListValue(restored))
            } else {
                assertEquals(setting.key, value, restored)
                assertEquals("${setting.key} 恢复后类型变了", value.javaClass, restored.javaClass)
            }
            checked++
        }
        assertTrue("注册表设置应有上百项，实际只查了 $checked", checked > 100)
    }

    @Test fun allValueTypesRoundTripIncludingEdgeValues() {
        // 关掉的开关是 false，不是缺席：必须原样回来
        assertEquals(false, roundTrip(Kind.BOOL, false))
        assertEquals(true, roundTrip(Kind.BOOL, true))
        assertEquals(0, roundTrip(Kind.INT, 0))
        assertEquals(Int.MIN_VALUE, roundTrip(Kind.INT, Int.MIN_VALUE))
        assertEquals(Int.MAX_VALUE, roundTrip(Kind.INT, Int.MAX_VALUE))
        // 长整数超出 Int 范围不能被截断（字幕延迟/偏移类）
        assertEquals(9_000_000_000L, roundTrip(Kind.LONG, 9_000_000_000L))
        assertEquals(Long.MIN_VALUE, roundTrip(Kind.LONG, Long.MIN_VALUE))
        assertEquals(0.1f, roundTrip(Kind.FLOAT, 0.1f))
        assertEquals(-2.5f, roundTrip(Kind.FLOAT, -2.5f))
        assertEquals("", roundTrip(Kind.STRING, ""))
        assertEquals("中文 \"引号\"\n换行", roundTrip(Kind.STRING, "中文 \"引号\"\n换行"))
        val list = listOf("接口一", "https://example.com/a?b=c", "")
        assertEquals(list, Prefs.decodeListValue(roundTrip(Kind.LIST, Prefs.encodeListValue(list))))
        assertEquals(emptyList<String>(), Prefs.decodeListValue(roundTrip(Kind.LIST, Prefs.encodeListValue(emptyList()))))
        // 底层存成集合形态（StringSet）时同样能导出
        assertEquals(list, Prefs.decodeListValue(roundTrip(Kind.LIST, LinkedHashSet(list))))
    }

    @Test fun exportDropsWrongTypedRawValuesInsteadOfWritingThem() {
        // 存坏了的值导出为 null，调用方补注册表默认值，不把坏值写进备份
        assertNull(BackupRules.toJson(Kind.BOOL, "true"))
        assertNull(BackupRules.toJson(Kind.STRING, 1))
        assertNull(BackupRules.toJson(Kind.LIST, "不是列表编码"))
        assertNull(BackupRules.toJson(Kind.FLOAT, Float.NaN))
        assertNull(BackupRules.toJson(Kind.FLOAT, Float.POSITIVE_INFINITY))
    }

    @Test fun restoreRejectsWrongTypedJsonInsteadOfGuessing() {
        fun rejected(kind: Kind, jsonText: String) {
            try {
                BackupRules.fromJson(kind, JsonParser.parseString(jsonText), "k")
                fail("$kind 不该接受 $jsonText")
            } catch (expected: IOException) {
                // 类型不符明确拒绝整份备份，不半恢复
            }
        }
        rejected(Kind.BOOL, "\"true\"")
        rejected(Kind.BOOL, "1")
        rejected(Kind.INT, "\"1\"")
        rejected(Kind.INT, "1.5")
        rejected(Kind.INT, "9000000000") // 超 Int 范围不截断
        rejected(Kind.LONG, "1.5")
        rejected(Kind.FLOAT, "\"1.5\"")
        rejected(Kind.STRING, "1")
        rejected(Kind.STRING, "true")
        rejected(Kind.LIST, "\"a\"")
        rejected(Kind.LIST, "[\"a\", 1]")
        rejected(Kind.LIST, "{}")
        // 数字字面量整/小互通是既有语义：整数写给小数、整数写给长整数照常恢复
        assertEquals(2.0f, BackupRules.fromJson(Kind.FLOAT, JsonParser.parseString("2"), "k"))
        assertEquals(2L, BackupRules.fromJson(Kind.LONG, JsonParser.parseString("2"), "k"))
    }

    @Test fun restoredNumbersAreClampedToRegisteredRange() {
        // 恢复路径在 fromJson 后按注册表范围夹值（LocalBackupManager.validate），
        // 备份里写了越界数也不能把设置冲出范围
        val setting = Settings.BUFFER_START_MS // 500..5000
        val restored = BackupRules.fromJson(Kind.INT, JsonParser.parseString("99999"), setting.key)
        assertEquals(5000, setting.clamp(restored as Int))
        val restoredLow = BackupRules.fromJson(Kind.INT, JsonParser.parseString("-1"), setting.key)
        assertEquals(500, setting.clamp(restoredLow as Int))
    }

    @Test fun everyDataKeyAndPrefixHasAKindAndRoundTrips() {
        // 数据键清单（接口/主题/壁纸路径等）每项类型写死，逐项往返
        val samples: Map<Kind, Any> = mapOf(
            Kind.BOOL to true, Kind.INT to 7, Kind.LONG to 7L,
            Kind.FLOAT to 0.5f, Kind.STRING to "值",
            Kind.LIST to Prefs.encodeListValue(listOf("a", "b")),
        )
        for ((key, kind) in BackupRules.DATA_KEYS) {
            assertEquals(key, kind, BackupRules.dataKind(key))
            val restored = roundTrip(kind, samples.getValue(kind))
            if (kind == Kind.LIST) assertEquals(key, listOf("a", "b"), Prefs.decodeListValue(restored))
            else assertEquals(key, samples.getValue(kind), restored)
        }
        for ((prefix, kind) in BackupRules.DATA_PREFIXES) {
            assertEquals(prefix, kind, BackupRules.dataKind(prefix + "任意后缀"))
        }
        assertNull(BackupRules.dataKind("从来没登记过的键"))
        assertNull(BackupRules.dataKind("cache_站源临时键"))
    }
}
