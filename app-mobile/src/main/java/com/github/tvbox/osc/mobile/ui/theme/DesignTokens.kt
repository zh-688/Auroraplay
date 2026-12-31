package com.github.tvbox.osc.mobile.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 界面统一设计常量（批一收口）：字号 6 档、圆角 4 档、间距 4 的倍数、
 * 图标 3 档、描边 1dp。调用点一律吸附到这里，不再各写零头数值。
 * 播放器 OSD / 字幕 / 弹幕有各自独立字号设置，不走 [AppType] 阶梯，
 * 只共用等宽数字开关（见 [tabularFontFeature]）。
 */
object AppType {
    /** 角标、元信息、时间小字 */
    val Caption = 11.sp
    /** 次级说明、列表副行 */
    val BodySmall = 12.5.sp
    /** 正文、列表项 */
    val Body = 14.sp
    /** 行标题、区块标题、按钮 */
    val Title = 15.5.sp
    /** 弹窗标题、页标题 */
    val Headline = 18.sp
    /** 大标题、关键数字 */
    val Display = 22.sp

    /** 正文行高 1.45、标题行高 1.25（简介/说明类按此） */
    fun bodyLineHeight(size: androidx.compose.ui.unit.TextUnit) = size * 1.45f
    fun titleLineHeight(size: androidx.compose.ui.unit.TextUnit) = size * 1.25f

    /** 标题轻字距 */
    val TitleLetterSpacing = 0.2.sp
}

object AppRadius {
    val Sm = 8.dp
    val Md = 14.dp
    val Lg = 20.dp
    /** M3 extra-large：居中弹窗、底部弹层顶部 */
    val Xl = 28.dp
    val Pill = 999.dp
}

object AppSpace {
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 12.dp
    /** 页面左右边距（搜索结果网格 12dp 是既有特例，保留） */
    val Page = 16.dp
    val Lg = 20.dp
    val Xl = 24.dp
    val Xxl = 32.dp
}

object AppIcon {
    val Sm = 18.dp
    val Md = 22.dp
    val Lg = 26.dp
}

/** 描边统一 1dp；分隔线同为 1dp，透明度统一走这里 */
val AppStroke = 1.dp
/** M3 分隔线只作弱分层，不抢内容：outlineVariant 再压到 0.38 */
const val AppDividerAlpha = 0.38f

/** 选中态统一：主色浅底透明度（16%~22% 取 18%），描边主色 1dp，字重 SemiBold */
const val AppSelectedAlpha = 0.18f

/** 徽标/角标统一度量：高 20dp、胶囊圆角、11sp、横向内边距 8dp */
object AppBadge {
    val Height = 20.dp
    val HorizontalPadding = 8.dp
    val FontSize = AppType.Caption
}

/**
 * 首页分类/筛选 chip 共用一套几何，避免各处各写一份漂移。
 * 视觉高与行间距可在主题与外观 → 字号与间距里调（默认视觉高 32dp、
 * 行间距 6dp，行高即触摸高 = 38dp，透明外层上下各含一半行间距）；
 * 圆角随视觉高走（半高减 1dp，接近半圆但不满，长 chip 仍是圆角矩形）。
 * 分类栏/筛选行/展开弹窗/全部分类弹窗/站源标签/设置预览共用这一套，
 * 预览用真 chip 组件，改数值当场可见。超长分类/筛选项按
 * [AppChip.MaxWidth] 截断，不占满整行。
 */
object AppChip {
    val HorizontalPadding = 10.dp
    val MaxWidth = 180.dp
    val LongMaxWidth = 220.dp
}

/** 一套芯片几何：视觉高、行间距（行间可见空隙）、行高/触摸高、圆角 */
data class AppChipGeometry(
    val height: androidx.compose.ui.unit.Dp,
    val rowGap: androidx.compose.ui.unit.Dp,
) {
    val touchHeight: androidx.compose.ui.unit.Dp get() = height + rowGap
    val radius: androidx.compose.ui.unit.Dp get() = (height - 2.dp) / 2
}

/** 当前设置下的芯片几何；所有芯片表面只读这一处，不再各写死数值 */
@Composable
@ReadOnlyComposable
fun appChipGeometry(): AppChipGeometry = with(LocalThemeConfig.current) {
    AppChipGeometry(height = chipHeightDp.dp, rowGap = chipRowGapDp.dp)
}

/** 卡片外观统一 token：海报卡/列表卡共用数值 */
object AppCard {
    val PosterRadius = AppRadius.Sm
    val ListRadius = AppRadius.Md
    const val BadgeAlpha = 0.54f
    const val GradientAlpha = 0.87f
    val TitleGap = AppSpace.Xs
    val ListPadding = AppSpace.Md
    val CompactPadding = AppSpace.Sm
    val FavoriteColor = androidx.compose.ui.graphics.Color(0xFFFF4D6D)
}

/** 宽屏断点统一档位 */
object AppBreakpoint { const val Medium = 600; const val SettingsHub = 720; const val Expanded = 840; const val Large = 960; const val ExtraLarge = 1200 }

/**
 * 数字等宽（tnum）：播放参数/时间/码率/流量/集号等跳动数字用，
 * 开关在主题与外观 → 字号与间距，默认开；关掉回字体默认数字宽度。
 */
@Composable
@ReadOnlyComposable
fun tabularFontFeature(): String? =
    if (LocalThemeConfig.current.tabularNumbers) "tnum" else null

/** 给已有 TextStyle 叠加等宽数字（保留阴影等原有字段） */
@Composable
@ReadOnlyComposable
fun TextStyle.withTabularNumbers(): TextStyle = copy(fontFeatureSettings = tabularFontFeature())
