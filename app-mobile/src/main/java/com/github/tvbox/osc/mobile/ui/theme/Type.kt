package com.github.tvbox.osc.mobile.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/**
 * 字号 6 档阶梯：11 / 12.5 / 14 / 15.5 / 18 / 22sp；
 * 字重只用 Normal / Medium / SemiBold（Bold 仅极少数强调处手写保留）；
 * 正文行高 1.45、标题行高 1.25，标题带轻字距。
 * 播放器 OSD/字幕/弹幕有独立字号设置，不受这套阶梯覆盖。
 */
val KoreplayTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = AppType.Display,
        lineHeight = AppType.titleLineHeight(AppType.Display),
        letterSpacing = AppType.TitleLetterSpacing,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = AppType.Display,
        lineHeight = AppType.titleLineHeight(AppType.Display),
        letterSpacing = AppType.TitleLetterSpacing,
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = AppType.Headline,
        lineHeight = AppType.titleLineHeight(AppType.Headline),
        letterSpacing = AppType.TitleLetterSpacing,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = AppType.Headline,
        lineHeight = AppType.titleLineHeight(AppType.Headline),
        letterSpacing = AppType.TitleLetterSpacing,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = AppType.Title,
        lineHeight = AppType.titleLineHeight(AppType.Title),
        letterSpacing = AppType.TitleLetterSpacing,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = AppType.Body,
        lineHeight = AppType.titleLineHeight(AppType.Body),
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = AppType.Title,
        lineHeight = AppType.bodyLineHeight(AppType.Title),
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = AppType.Body,
        lineHeight = AppType.bodyLineHeight(AppType.Body),
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = AppType.BodySmall,
        lineHeight = AppType.bodyLineHeight(AppType.BodySmall),
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = AppType.Body,
        lineHeight = AppType.titleLineHeight(AppType.Body),
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = AppType.BodySmall,
        lineHeight = AppType.titleLineHeight(AppType.BodySmall),
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = AppType.Caption,
        lineHeight = AppType.titleLineHeight(AppType.Caption),
    ),
)
