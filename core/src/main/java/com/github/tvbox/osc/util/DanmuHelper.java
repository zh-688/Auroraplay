package com.github.tvbox.osc.util;

import android.graphics.Color;
import android.text.TextUtils;

import com.github.tvbox.osc.player.danmu.DanmuStyle;

import java.util.ArrayList;
import java.util.List;

public class DanmuHelper {
    public static boolean isOpen() {
        return Prefs.get(Settings.DANMU_OPEN);
    }

    public static void setOpen(boolean open) {
        Prefs.put(Settings.DANMU_OPEN, open);
    }

    /** 逐帧渲染引擎（跟随屏幕刷新）；关掉则用旧的 DFM 引擎。下次打开播放器生效 */
    public static boolean useFrameEngine() {
        return Prefs.get(Settings.DANMU_ENGINE) == 0;
    }

    public static void setFrameEngine(boolean frame) {
        Prefs.put(Settings.DANMU_ENGINE, frame ? 0 : 1);
    }

    public static int getMaxLine() {
        return Prefs.get(Settings.DANMU_MAX_LINE);
    }

    public static void setMaxLine(int line) {
        Prefs.put(Settings.DANMU_MAX_LINE, line);
    }

    public static float getSpeed() {
        return Prefs.get(Settings.DANMU_SPEED);
    }

    public static void setSpeed(float speed) {
        Prefs.put(Settings.DANMU_SPEED, speed);
    }

    public static float getAlpha() {
        return Prefs.get(Settings.DANMU_ALPHA);
    }

    public static void setAlpha(float alpha) {
        Prefs.put(Settings.DANMU_ALPHA, alpha);
    }

    public static float getSizeScale() {
        return Prefs.get(Settings.DANMU_SIZE_SCALE);
    }

    public static void setSizeScale(float scale) {
        Prefs.put(Settings.DANMU_SIZE_SCALE, scale);
    }

    public static int getStroke() {
        return Prefs.get(Settings.DANMU_STROKE);
    }

    public static void setStroke(int width) {
        Prefs.put(Settings.DANMU_STROKE, width);
    }

    public static int getMargin() {
        return Prefs.get(Settings.DANMU_MARGIN);
    }

    public static void setMargin(int margin) {
        Prefs.put(Settings.DANMU_MARGIN, margin);
    }

    public static boolean useRandomColor() {
        return Prefs.get(Settings.DANMU_RANDOM_COLOR);
    }

    /** 随机色与渐变色互斥：打开一个就关掉另一个 */
    public static void setRandomColor(boolean randomColor) {
        Prefs.put(Settings.DANMU_RANDOM_COLOR, randomColor);
        if (randomColor) Prefs.put(Settings.DANMU_GRADIENT_COLOR, false);
        DanmuStyle.invalidate();
    }

    public static boolean useGradientColor() {
        return Prefs.get(Settings.DANMU_GRADIENT_COLOR);
    }

    public static void setGradientColor(boolean gradient) {
        Prefs.put(Settings.DANMU_GRADIENT_COLOR, gradient);
        if (gradient) Prefs.put(Settings.DANMU_RANDOM_COLOR, false);
        DanmuStyle.invalidate();
    }

    /** 只给默认白色弹幕换色，发送者自选的彩色弹幕保持原样 */
    public static boolean keepCustomColor() {
        return Prefs.get(Settings.DANMU_KEEP_CUSTOM_COLOR);
    }

    public static void setKeepCustomColor(boolean keep) {
        Prefs.put(Settings.DANMU_KEEP_CUSTOM_COLOR, keep);
        DanmuStyle.invalidate();
    }

    /** 随机色池，存为 "#RRGGBB,#RRGGBB"；未设置或解析为空时用默认色池 */
    public static int[] getColorPool() {
        int[] parsed = parseColors(Prefs.get(Settings.DANMU_COLOR_POOL));
        return parsed.length > 0 ? parsed : DanmuStyle.DEFAULT_COLORS.clone();
    }

    public static void setColorPool(int[] colors) {
        Prefs.put(Settings.DANMU_COLOR_POOL, colors == null ? "" : joinColors(colors));
        DanmuStyle.invalidate();
    }

    /** 渐变色池，每组颜色用 "," 分隔、组与组用 ";" 分隔；每组至少 2 个颜色 */
    public static int[][] getGradientPool() {
        String raw = Prefs.get(Settings.DANMU_GRADIENT_POOL);
        List<int[]> groups = new ArrayList<>();
        if (!TextUtils.isEmpty(raw)) {
            for (String group : raw.split(";")) {
                int[] stops = parseColors(group);
                if (stops.length >= 2) groups.add(stops);
            }
        }
        if (groups.isEmpty()) {
            int[][] copy = new int[DanmuStyle.DEFAULT_GRADIENTS.length][];
            for (int i = 0; i < copy.length; i++) copy[i] = DanmuStyle.DEFAULT_GRADIENTS[i].clone();
            return copy;
        }
        return groups.toArray(new int[0][]);
    }

    public static void setGradientPool(int[][] gradients) {
        StringBuilder sb = new StringBuilder();
        if (gradients != null) {
            for (int[] group : gradients) {
                if (group == null || group.length < 2) continue;
                if (sb.length() > 0) sb.append(';');
                sb.append(joinColors(group));
            }
        }
        Prefs.put(Settings.DANMU_GRADIENT_POOL, sb.toString());
        DanmuStyle.invalidate();
    }

    public static int getGradientDirection() {
        return Prefs.get(Settings.DANMU_GRADIENT_DIRECTION);
    }

    public static void setGradientDirection(int direction) {
        Prefs.put(Settings.DANMU_GRADIENT_DIRECTION, direction);
        DanmuStyle.invalidate();
    }

    /** 字体键：空=系统默认，system:serif 等=系统字体族，file:/绝对路径=导入的字体文件 */
    public static String getFont() {
        return Prefs.get(Settings.DANMU_FONT);
    }

    public static void setFont(String font) {
        Prefs.put(Settings.DANMU_FONT, font == null ? DanmuStyle.FONT_DEFAULT : font);
        DanmuStyle.invalidate();
    }

    /** 是否显示底部固定弹幕（B 站 mode=4） */
    public static boolean isShowBottom() {
        return Prefs.get(Settings.DANMU_SHOW_BOTTOM);
    }

    public static void setShowBottom(boolean show) {
        Prefs.put(Settings.DANMU_SHOW_BOTTOM, show);
    }

    /** 是否显示顶部固定弹幕（B 站 mode=5） */
    public static boolean isShowTop() {
        return Prefs.get(Settings.DANMU_SHOW_TOP);
    }

    public static void setShowTop(boolean show) {
        Prefs.put(Settings.DANMU_SHOW_TOP, show);
    }

    /** 是否显示滚动弹幕（B 站 mode=1/2/3） */
    public static boolean isShowScroll() {
        return Prefs.get(Settings.DANMU_SHOW_SCROLL);
    }

    public static void setShowScroll(boolean show) {
        Prefs.put(Settings.DANMU_SHOW_SCROLL, show);
    }

    /** 是否显示逆向弹幕（B 站 mode=6） */
    public static boolean isShowReverse() {
        return Prefs.get(Settings.DANMU_SHOW_REVERSE);
    }

    public static void setShowReverse(boolean show) {
        Prefs.put(Settings.DANMU_SHOW_REVERSE, show);
    }

    public static boolean isBold() {
        return Prefs.get(Settings.DANMU_BOLD);
    }

    public static void setBold(boolean bold) {
        Prefs.put(Settings.DANMU_BOLD, bold);
        DanmuStyle.invalidate();
    }

    /** 描边样式：0 = 描边，1 = 阴影 */
    public static int getStrokeStyle() {
        return Prefs.get(Settings.DANMU_STROKE_STYLE);
    }

    public static void setStrokeStyle(int style) {
        Prefs.put(Settings.DANMU_STROKE_STYLE, style);
        DanmuStyle.invalidate();
    }

    /** 特效弹幕总开关：关掉后所有弹幕都按普通样式画 */
    public static boolean isEffectEnabled() {
        return Prefs.get(Settings.DANMU_EFFECT_ENABLED);
    }

    public static void setEffectEnabled(boolean enabled) {
        Prefs.put(Settings.DANMU_EFFECT_ENABLED, enabled);
        DanmuStyle.invalidate();
    }

    /** 每 step 条普通滚动弹幕挑一条带皮肤，按条数算，弹幕密集时特效也跟着密 */
    public static int getEffectStep() {
        return Prefs.get(Settings.DANMU_EFFECT_STEP);
    }

    public static void setEffectStep(int step) {
        Prefs.put(Settings.DANMU_EFFECT_STEP, step);
        DanmuStyle.invalidate();
    }

    public static boolean effectHeart() {
        return Prefs.get(Settings.DANMU_EFFECT_HEART);
    }

    public static void setEffectHeart(boolean on) {
        Prefs.put(Settings.DANMU_EFFECT_HEART, on);
        DanmuStyle.invalidate();
    }

    public static boolean effectBlossom() {
        return Prefs.get(Settings.DANMU_EFFECT_BLOSSOM);
    }

    public static void setEffectBlossom(boolean on) {
        Prefs.put(Settings.DANMU_EFFECT_BLOSSOM, on);
        DanmuStyle.invalidate();
    }

    public static boolean effectBadge() {
        return Prefs.get(Settings.DANMU_EFFECT_BADGE);
    }

    public static void setEffectBadge(boolean on) {
        Prefs.put(Settings.DANMU_EFFECT_BADGE, on);
        DanmuStyle.invalidate();
    }

    public static boolean effectAurora() {
        return Prefs.get(Settings.DANMU_EFFECT_AURORA);
    }

    public static void setEffectAurora(boolean on) {
        Prefs.put(Settings.DANMU_EFFECT_AURORA, on);
        DanmuStyle.invalidate();
    }

    public static boolean effectCandy() {
        return Prefs.get(Settings.DANMU_EFFECT_CANDY);
    }

    public static void setEffectCandy(boolean on) {
        Prefs.put(Settings.DANMU_EFFECT_CANDY, on);
        DanmuStyle.invalidate();
    }

    public static boolean effectSword() {
        return Prefs.get(Settings.DANMU_EFFECT_SWORD);
    }

    public static void setEffectSword(boolean on) {
        Prefs.put(Settings.DANMU_EFFECT_SWORD, on);
        DanmuStyle.invalidate();
    }

    /** 恢复默认特效弹幕（注册表 DANMAKU_EFFECTS 组整组删键）。 */
    public static void resetEffects() {
        Prefs.resetGroups(Setting.Group.DANMAKU_EFFECTS);
        DanmuStyle.invalidate();
    }

    /** 恢复默认弹幕外观（注册表 DANMAKU_STYLE 组；不动行数/速度等显示参数）。 */
    public static void resetStyle() {
        Prefs.resetGroups(Setting.Group.DANMAKU_STYLE);
        DanmuStyle.invalidate();
    }

    /** 恢复全部删掉弹幕各组键后刷新样式缓存。 */
    public static void refreshAfterReset() {
        DanmuStyle.invalidate();
    }

    private static int[] parseColors(String raw) {
        if (TextUtils.isEmpty(raw)) return new int[0];
        List<Integer> list = new ArrayList<>();
        for (String part : raw.split(",")) {
            String text = part.trim();
            if (text.isEmpty()) continue;
            try {
                list.add(Color.parseColor(text.startsWith("#") ? text : "#" + text) | 0xFF000000);
            } catch (IllegalArgumentException ignored) {
            }
        }
        int[] out = new int[list.size()];
        for (int i = 0; i < out.length; i++) out[i] = list.get(i);
        return out;
    }

    private static String joinColors(int[] colors) {
        StringBuilder sb = new StringBuilder();
        for (int c : colors) {
            if (sb.length() > 0) sb.append(',');
            sb.append(String.format("#%06X", c & 0xFFFFFF));
        }
        return sb.toString();
    }
}
