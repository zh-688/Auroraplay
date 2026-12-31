package com.github.tvbox.osc.player.exo;

import androidx.annotation.NonNull;

import androidx.media3.common.C;
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy;
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy;

import java.io.IOException;

/**
 * HLS 错误处理：坏切片快速重试，回退交回 Media3 默认策略。
 *
 * <p>此前重写 getFallbackSelectionFor 对一切 IOException 返回 null，等于把
 * 轨道/线路回退全关掉：某档分片 404/403/500 时只能原地重试到报错，无法
 * 降档续播（返回 null 也不会跳过切片，注释旧说法不成立）。现在不重写该
 * 方法，默认策略对 403/404/410/416/500/503 排除出问题轨道 60 秒（或线路
 * 5 分钟）换档继续；最低锁定/手动/自适应三种选择都已处理被排除轨
 * （见 MobileDecodeTrackSelector），降档不会撞回同一档。
 *
 * <p>保留的只有坏切片快速重试：IO 错误 500 毫秒间隔、媒体数据最多重试
 * 3 次（与默认次数相同），避免默认 1~5 秒退避拖慢恢复。
 */
public class HlsErrorHandlingPolicy extends DefaultLoadErrorHandlingPolicy {

    private static final int MAX_RETRIES = 3;  // 最多重试3次
    private static final long RETRY_DELAY_MS = 500;  // 重试延迟500毫秒

    public HlsErrorHandlingPolicy() {
        super();
    }

    @Override
    public long getRetryDelayMsFor(@NonNull LoadErrorHandlingPolicy.LoadErrorInfo loadErrorInfo) {
        // 如果是HLS切片错误，使用较短的重试延迟
        if (loadErrorInfo.exception instanceof IOException) {
            return RETRY_DELAY_MS;
        }
        return super.getRetryDelayMsFor(loadErrorInfo);
    }

    @Override
    public int getMinimumLoadableRetryCount(int dataType) {
        // 对于HLS切片，限制重试次数，避免无限重试
        if (dataType == C.DATA_TYPE_MEDIA) {
            return MAX_RETRIES;
        }
        return super.getMinimumLoadableRetryCount(dataType);
    }
}
