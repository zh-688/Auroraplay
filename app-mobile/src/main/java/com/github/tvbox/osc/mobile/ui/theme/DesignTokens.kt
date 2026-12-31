package com.github.tvbox.osc.mobile.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 界面统一设计常量（批一收口，C 组再收口）：字号 6 档、圆角 3 档+胶囊、
 * 图标 3 档、描边 1dp、描边/分隔线透明度阶梯 [AppAlpha]。
 * 调用点一律吸附到这里，不再各写零头数值；没有引用的 token 直接删，不留别名层。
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

/**
 * 圆角阶梯。跟随语义（C 组定版）：
 * - 卡片/海报/底栏/设置分组：经 themedShape 按「卡片圆角」档缩放；
 * - 居中弹窗/底部弹层/播放器面板：固定 [Lg]=20dp，不缩放（圆润档 ×1.5 会到 30dp，
 *   28dp 已实测整块发笨），走 Theme.kt 的 dialogShape/dialogTopShape；
 * - chip：圆角由 [AppChipGeometry] 按视觉高推导，不缩放；
 * - 按钮：胶囊 [Pill]（M3 Button 默认 CircleShape 同理），不缩放。
 */
object AppRadius {
    val Sm = 8.dp
    val Md = 14.dp
    val Lg = 20.dp
    val Pill = 999.dp
}

object AppIcon {
    val Sm = 18.dp
    val Md = 22.dp
    val Lg = 26.dp
}

/** 描边统一 1dp；分隔线同为 1dp */
val AppStroke = 1.dp

/**
 * 描边/分隔线透明度阶梯（C 组）：原字面量 0.1/0.14/0.15、0.28/0.3/0.35、
 * 0.45、0.5/0.55/0.6/0.7 四簇吸附到四档，调用点只选档、不再写零头。
 * 基色不同不可混档：[Divider] 是 outlineVariant 基，[DividerOnSurface] 是
 * onSurface 基（白卡上 outlineVariant×0.38 几乎看不见，设置分隔线走后者）。
 * 选中环/错误/强调色描边是语义色，不走本阶梯。
 */
object AppAlpha {
    /** 弱描边：玻璃面/图片边一圈若有若无的线 */
    const val BorderFaint = 0.12f
    /** 常规描边：卡片/输入框/未选中项 */
    const val BorderSubtle = 0.32f
    /** 明确描边：分组卡/弹窗内卡片 */
    const val Border = 0.45f
    /** 强描边：可点选框/未选中但需看清边界 */
    const val BorderStrong = 0.58f
    /** 分隔线（outlineVariant 基）：只作弱分层，不抢内容 */
    const val Divider = 0.38f
    /** 分隔线（onSurface 基）：设置组内分隔线 */
    const val DividerOnSurface = 0.09f
    /** 底弹层拖拽柄（onSurfaceVariant/白 基） */
    const val Handle = 0.30f
    /** 选中态主色浅底（16%~22% 取 18%），描边主色 1dp，字重 SemiBold */
    const val Selected = 0.18f
}

/** 旧名保留为阶梯别名（引用面大，不为改名 churn）；新代码直接用 [AppAlpha] */
const val AppDividerAlpha = AppAlpha.Divider
const val AppSelectedAlpha = AppAlpha.Selected

/** 底弹层拖拽柄统一度量：AppBottomSheet 与播放器面板共用，不再 32/40 两套 */
object AppSheetHandle {
    val Width = 32.dp
    val Height = 4.dp
}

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
 * 圆角随视觉高走（半高减 1dp，接近半圆但不满，长 chip 仍是圆角矩形），明确不随「卡片圆角」档缩放。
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

/** 收藏红：详情页收藏图标专用（卡片 token 其余字段零引用已删，只留这一色） */
val AppFavoriteColor = androidx.compose.ui.graphics.Color(0xFFFF4D6D)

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
