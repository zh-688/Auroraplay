package com.github.tvbox.osc.mobile.data

import com.github.catvod.crawler.js.Trans
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 搜索结果相似度二次筛选（与紫映同一套算法）：站源返回后按标题与关键词的
 * 相似度过滤。0 = 不限（原样），100 = 精确（归一后标题与关键词完全一致）。
 * 归一：繁转简、NFKC、全角转半角、小写、季数写法统一（第二季/S02/Season 2 → 2）、
 * 去标点空格。打分：完全一致 100；标题包含关键词按覆盖率（上限 99）；
 * 否则编辑距离相似度，数字不一致直接 0（防续集串台）。
 */
object SearchSimilarity {

    private val SEASON_PATTERN = Regex(
        "(?i)(?:第\\s*([0-9零〇一二三四五六七八九十百两]+)\\s*(?:季|部)" +
            "|season\\s*0*([0-9]{1,3})|\\bs\\s*0*([0-9]{1,3})(?=\\s*(?:e\\s*[0-9]{1,4})?\\b))"
    )
    private val NON_TOKEN = Regex("[^\\p{L}\\p{N}]+")
    private val SPACES = Regex("\\s+")

    /** 单条标题与关键词的相似分 0-100：id 找回时在候选里挑最像的，而不是取第一条。 */
    fun scoreOf(keyword: String, title: String): Int =
        score(normalize(keyword), normalize(title))

    fun matches(keyword: String, title: String, similarityPercent: Int): Boolean {
        if (similarityPercent <= 0) return true
        val query = normalize(keyword)
        // 纯符号关键词归一后为空：没有可比的依据，不拿它把结果全筛掉
        if (query.compact.isEmpty()) return true
        return score(query, normalize(title)) >= similarityPercent.coerceIn(0, 100)
    }

    /** 过滤一页结果；阈值 0 时原样返回（同一引用，调用方判空/去重不受影响） */
    fun filter(items: List<VodItem>, keyword: String, similarityPercent: Int): List<VodItem> {
        val threshold = similarityPercent.coerceIn(0, 100)
        if (threshold == 0 || items.isEmpty()) return items
        val query = normalize(keyword)
        if (query.compact.isEmpty()) return items
        return items.filter { score(query, normalize(it.name)) >= threshold }
    }

    private data class Normalized(val tokens: String, val compact: String, val digits: String)

    private fun score(query: Normalized, candidate: Normalized): Int {
        if (query.compact.isEmpty() || candidate.compact.isEmpty()) return 0
        if (candidate.compact == query.compact) return 100
        // 单字关键词也走包含覆盖率（汉字子串/英文整词，见 contains），
        // 不然搜一个字时除完全一致外全是 0 分、阈值一开结果全没
        if (contains(candidate, query)) {
            val coverage = (query.compact.length * 100f / candidate.compact.length).roundToInt()
            return min(99, coverage)
        }
        if (query.digits.isNotEmpty() && query.digits != candidate.digits) return 0
        val maxLength = max(candidate.compact.length, query.compact.length)
        if (maxLength < 4) return 0
        val maxGap = max(2, floor(maxLength * 0.2).toInt())
        if (abs(candidate.compact.length - query.compact.length) > maxGap) return 0
        return (similarity(candidate.compact, query.compact) * 100).roundToInt()
    }

    private fun contains(candidate: Normalized, query: Normalized): Boolean {
        if (hasHan(query.compact) || query.compact.length >= 3) {
            var start = candidate.compact.indexOf(query.compact)
            while (start >= 0) {
                if (!cutsNumericToken(candidate, query, start)) return true
                start = candidate.compact.indexOf(query.compact, start + 1)
            }
            return false
        }
        // 短英文词按整词匹配，避免 "jur" 命中标题中间的字母串
        return " ${candidate.tokens} ".contains(" ${query.tokens} ")
    }

    /** 关键词切在数字串中间不算包含（搜 "12" 不命中 "123"） */
    private fun cutsNumericToken(candidate: Normalized, query: Normalized, start: Int): Boolean {
        val end = start + query.compact.length
        val cutsLeading = query.compact.first().isDigit() && start > 0 &&
            candidate.compact[start - 1].isDigit() && sameToken(candidate.tokens, start - 1, start)
        val cutsTrailing = query.compact.last().isDigit() && end < candidate.compact.length &&
            candidate.compact[end].isDigit() && sameToken(candidate.tokens, end - 1, end)
        return cutsLeading || cutsTrailing
    }

    private fun sameToken(tokens: String, leftCompactIndex: Int, rightCompactIndex: Int): Boolean {
        val left = tokenIndex(tokens, leftCompactIndex)
        return left >= 0 && left == tokenIndex(tokens, rightCompactIndex)
    }

    private fun tokenIndex(tokens: String, compactIndex: Int): Int {
        var compactPosition = 0
        var tokenIndex = 0
        for (ch in tokens) {
            if (ch == ' ') tokenIndex++
            else if (compactPosition++ == compactIndex) return tokenIndex
        }
        return -1
    }

    private fun similarity(left: String, right: String): Double {
        val maxLength = max(left.length, right.length)
        if (maxLength == 0) return 1.0
        return (maxLength - editDistance(left, right)).toDouble() / maxLength
    }

    private fun editDistance(left: String, right: String): Int {
        var previous = IntArray(right.length + 1) { it }
        var current = IntArray(right.length + 1)
        for (i in 1..left.length) {
            current[0] = i
            for (j in 1..right.length) {
                val replace = previous[j - 1] + if (left[i - 1] == right[j - 1]) 0 else 1
                current[j] = min(replace, min(current[j - 1] + 1, previous[j] + 1))
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[right.length]
    }

    private fun normalize(text: String): Normalized {
        var value = Normalizer.normalize(Trans.t2s(false, text), Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
        value = value.replace('馀', '余')
        value = normalizeSeason(value)
        val tokens = SPACES.replace(NON_TOKEN.replace(value, " ").trim(), " ")
        val compact = tokens.replace(" ", "")
        return Normalized(tokens, compact, compact.filter { it.isDigit() })
    }

    private fun normalizeSeason(value: String): String =
        SEASON_PATTERN.replace(value) { match ->
            val raw = match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty()
            val number = parseNumber(raw)
            if (number > 0) number.toString() else raw
        }

    private fun parseNumber(value: String): Int {
        value.toIntOrNull()?.let { return it }
        var total = 0
        var current = 0
        for (ch in value) {
            when (ch) {
                '十' -> { total += (if (current == 0) 1 else current) * 10; current = 0 }
                '百' -> { total += (if (current == 0) 1 else current) * 100; current = 0 }
                else -> current = chineseDigit(ch)
            }
        }
        return total + current
    }

    private fun chineseDigit(value: Char): Int = when (value) {
        '一' -> 1
        '二', '两' -> 2
        '三' -> 3
        '四' -> 4
        '五' -> 5
        '六' -> 6
        '七' -> 7
        '八' -> 8
        '九' -> 9
        else -> 0
    }

    private fun hasHan(value: String): Boolean =
        value.codePoints().anyMatch { Character.UnicodeScript.of(it) == Character.UnicodeScript.HAN }
}
