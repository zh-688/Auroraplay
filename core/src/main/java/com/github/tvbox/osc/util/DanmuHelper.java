package com.github.tvbox.osc.util;

import android.graphics.Color;
import android.text.TextUtils;

import com.github.tvbox.osc.player.danmu.DanmuStyle;

import java.util.ArrayList;
import java.util.List;

public class DanmuHelper {
    public static boolean isOpen() {
        return Settings.DANMU_OPEN.get();
    }

    public static void setOpen(boolean open) {
        Settings.DANMU_OPEN.put(open);
    }

    public static int getMaxLine() {
        return Settings.DANMU_MAX_LINE.get();
    }

    public static void setMaxLine(int line) {
        Settings.DANMU_MAX_LINE.put(line);
    }

    public static float getSpeed() {
        return Settings.DANMU_SPEED.get();
    }

    public static void setSpeed(float speed) {
        Settings.DANMU_SPEED.put(speed);
    }

    public static float getAlpha() {
        return Settings.DANMU_ALPHA.get();
    }

    public static void setAlpha(float alpha) {
        Settings.DANMU_ALPHA.put(alpha);
    }

    public static float getSizeScale() {
        return Settings.DANMU_SIZE_SCALE.get();
    }

    public static void setSizeScale(float scale) {
        Settings.DANMU_SIZE_SCALE.put(scale);
    }

    public static int getStroke() {
        return Settings.DANMU_STROKE.get();
    }

    public static void setStroke(int width) {
        Settings.DANMU_STROKE.put(width);
    }

    public static int getMargin() {
        return Settings.DANMU_MARGIN.get();
    }

    public static void setMargin(int margin) {
        Settings.DANMU_MARGIN.put(margin);
    }

    public static boolean useRandomColor() {
        return Settings.DANMU_RANDOM_COLOR.get();
    }

    /** 随机色与渐变色互斥：打开一个就关掉另一个 */
    public static void setRandomColor(boolean randomColor) {
        Settings.DANMU_RANDOM_COLOR.put(randomColor);
        if (randomColor) Settings.DANMU_GRADIENT_COLOR.put(false);
        DanmuStyle.invalidate();
    }

    public static boolean useGradientColor() {
        return Settings.DANMU_GRADIENT_COLOR.get();
    }

    public static void setGradientColor(boolean gradient) {
        Settings.DANMU_GRADIENT_COLOR.put(gradient);
        if (gradient) Settings.DANMU_RANDOM_COLOR.put(false);
        DanmuStyle.invalidate();
    }

    /** 只给默认白色弹幕换色，发送者自选的彩色弹幕保持原样 */
    public static boolean keepCustomColor() {
        return Settings.DANMU_KEEP_CUSTOM_COLOR.get();
    }

    public static void setKeepCustomColor(boolean keep) {
        Settings.DANMU_KEEP_CUSTOM_COLOR.put(keep);
        DanmuStyle.invalidate();
    }

    /** 随机色池，存为 "#RRGGBB,#RRGGBB"；未设置或解析为空时用默认色池 */
    public static int[] getColorPool() {
        int[] parsed = parseColors(Settings.DANMU_COLOR_POOL.get());
        return parsed.length > 0 ? parsed : DanmuStyle.DEFAULT_COLORS.clone();
    }

    public static void setColorPool(int[] colors) {
        Settings.DANMU_COLOR_POOL.put(colors == null ? "" : joinColors(colors));
        DanmuStyle.invalidate();
    }

    /** 渐变色池，每组颜色用 "," 分隔、组与组用 ";" 分隔；每组至少 2 个颜色 */
    public static int[][] getGradientPool() {
        String raw = Settings.DANMU_GRADIENT_POOL.get();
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
        Settings.DANMU_GRADIENT_POOL.put(sb.toString());
        DanmuStyle.invalidate();
    }

    public static int getGradientDirection() {
        return Settings.DANMU_GRADIENT_DIRECTION.get();
    }

    public static void setGradientDirection(int direction) {
        Settings.DANMU_GRADIENT_DIRECTION.put(direction);
        DanmuStyle.invalidate();
    }

    /** 字体键：空=系统默认，system:serif 等=系统字体族，file:/绝对路径=导入的字体文件 */
    public static String getFont() {
        return Settings.DANMU_FONT.get();
    }

    public static void setFont(String font) {
        Settings.DANMU_FONT.put(font == null ? DanmuStyle.FONT_DEFAULT : font);
        DanmuStyle.invalidate();
    }

    /** 是否显示底部固定弹幕（B 站 mode=4） */
    public static boolean isShowBottom() {
        return Settings.DANMU_SHOW_BOTTOM.get();
    }

    public static void setShowBottom(boolean show) {
        Settings.DANMU_SHOW_BOTTOM.put(show);
    }

    /** 是否显示顶部固定弹幕（B 站 mode=5） */
    public static boolean isShowTop() {
        return Settings.DANMU_SHOW_TOP.get();
    }

    public static void setShowTop(boolean show) {
        Settings.DANMU_SHOW_TOP.put(show);
    }

    /** 是否显示滚动弹幕（B 站 mode=1/2/3） */
    public static boolean isShowScroll() {
        return Settings.DANMU_SHOW_SCROLL.get();
    }

    public static void setShowScroll(boolean show) {
        Settings.DANMU_SHOW_SCROLL.put(show);
    }

    /** 是否显示逆向弹幕（B 站 mode=6） */
    public static boolean isShowReverse() {
        return Settings.DANMU_SHOW_REVERSE.get();
    }

    public static void setShowReverse(boolean show) {
        Settings.DANMU_SHOW_REVERSE.put(show);
    }

    public static boolean isBold() {
        return Settings.DANMU_BOLD.get();
    }

    public static void setBold(boolean bold) {
        Settings.DANMU_BOLD.put(bold);
        DanmuStyle.invalidate();
    }

    /** 描边样式：0 = 描边，1 = 阴影 */
    public static int getStrokeStyle() {
        return Settings.DANMU_STROKE_STYLE.get();
    }

    public static void setStrokeStyle(int style) {
        Settings.DANMU_STROKE_STYLE.put(style);
        DanmuStyle.invalidate();
    }

    /** 特效弹幕总开关：关掉后所有弹幕都按普通样式画 */
    public static boolean isEffectEnabled() {
        return Settings.DANMU_EFFECT_ENABLED.get();
    }

    public static void setEffectEnabled(boolean enabled) {
        Settings.DANMU_EFFECT_ENABLED.put(enabled);
        DanmuStyle.invalidate();
    }

    /** 每 step 条普通滚动弹幕挑一条带皮肤，按条数算，弹幕密集时特效也跟着密 */
    public static int getEffectStep() {
        return Settings.DANMU_EFFECT_STEP.get();
    }

    public static void setEffectStep(int step) {
        Settings.DANMU_EFFECT_STEP.put(step);
        DanmuStyle.invalidate();
    }

    public static boolean effectHeart() {
        return Settings.DANMU_EFFECT_HEART.get();
    }

    public static void setEffectHeart(boolean on) {
        Settings.DANMU_EFFECT_HEART.put(on);
        DanmuStyle.invalidate();
    }

    public static boolean effectBlossom() {
        return Settings.DANMU_EFFECT_BLOSSOM.get();
    }

    public static void setEffectBlossom(boolean on) {
        Settings.DANMU_EFFECT_BLOSSOM.put(on);
        DanmuStyle.invalidate();
    }

    public static boolean effectBadge() {
        return Settings.DANMU_EFFECT_BADGE.get();
    }

    public static void setEffectBadge(boolean on) {
        Settings.DANMU_EFFECT_BADGE.put(on);
        DanmuStyle.invalidate();
    }

    public static boolean effectAurora() {
        return Settings.DANMU_EFFECT_AURORA.get();
    }

    public static void setEffectAurora(boolean on) {
        Settings.DANMU_EFFECT_AURORA.put(on);
        DanmuStyle.invalidate();
    }

    public static boolean effectCandy() {
        return Settings.DANMU_EFFECT_CANDY.get();
    }

    public static void setEffectCandy(boolean on) {
        Settings.DANMU_EFFECT_CANDY.put(on);
        DanmuStyle.invalidate();
    }

    public static boolean effectSword() {
        return Settings.DANMU_EFFECT_SWORD.get();
    }

    public static void setEffectSword(boolean on) {
        Settings.DANMU_EFFECT_SWORD.put(on);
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
