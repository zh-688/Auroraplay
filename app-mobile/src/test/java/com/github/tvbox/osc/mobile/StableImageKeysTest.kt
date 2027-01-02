package com.github.tvbox.osc.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StableImageKeysTest {

    @Test
    fun dropsQiniuSignatureAndTimestamp() {
        val a = "https://hqres.51touxiang.com/hj_res/FgZh0t.png?imageView2/2/w/400/interlace/1&sign=407e22dd&t=6b06ca98"
        val b = "https://hqres.51touxiang.com/hj_res/FgZh0t.png?imageView2/2/w/400/interlace/1&sign=77bace17&t=6b06ce4f"
        val key = StableImageKeys.stableKey(a, legacy = false)
        assertEquals("https://hqres.51touxiang.com/hj_res/FgZh0t.png?imageView2/2/w/400/interlace/1", key)
        assertEquals(key, StableImageKeys.stableKey(b, legacy = false))
    }

    @Test
    fun dropsCloudStorageSignatures() {
        assertEquals(
            "https://b.oss.example.com/p/1.jpg?x-oss-process=image/resize,w_300",
            StableImageKeys.stableKey("https://b.oss.example.com/p/1.jpg?x-oss-process=image/resize,w_300&Expires=1&OSSAccessKeyId=k&Signature=s", legacy = false),
        )
        assertEquals(
            "https://s3.example.com/a/b.webp",
            StableImageKeys.stableKey("https://s3.example.com/a/b.webp?X-Amz-Date=1&X-Amz-Signature=2&X-Amz-Expires=3", legacy = false),
        )
    }

    @Test
    fun genericParamsAloneAreImageIdentity() {
        // 只有泛化参数、没有明确签名：t/token 可能区分不同图，整条不动
        assertNull(StableImageKeys.stableKey("https://img.example.com/a.jpg?t=1", legacy = false))
        assertNull(StableImageKeys.stableKey("https://img.example.com/a.jpg?t=2", legacy = false))
        assertNull(StableImageKeys.stableKey("https://img.example.com/a.jpg?token=abc", legacy = false))
        assertNull(StableImageKeys.stableKey("https://img.example.com/a.jpg?id=9&t=1&expires=99", legacy = false))
        // 无扩展名且只有泛化参数：同样不动
        assertNull(StableImageKeys.stableKey("https://img.example.com/thumb/123?t=1", legacy = false))
        assertNull(StableImageKeys.stableKey("https://img.example.com/thumb?token=abc&id=9", legacy = false))
    }

    @Test
    fun tokenV2WithIpIsPairedSignature() {
        // AV01 类图床 token_v2+ip 成对签名会过期：键去掉两者，历史封面靠磁盘缓存活
        assertEquals(
            "https://img.example.com/a.jpg",
            StableImageKeys.stableKey("https://img.example.com/a.jpg?token_v2=abc&ip=1.2.3.4", legacy = false),
        )
        // 单独 token_v2 不动，可能是图片身份
        assertNull(StableImageKeys.stableKey("https://img.example.com/a.jpg?token_v2=abc", legacy = false))
    }

    @Test
    fun genericParamsDroppedOnlyWithSignature() {
        // 有明确签名参数时泛化参数连带去掉，身份参数保留
        assertEquals(
            "https://img.example.com/a.jpg?id=9",
            StableImageKeys.stableKey("https://img.example.com/a.jpg?id=9&sign=x&t=1&token=y&expires=99", legacy = false),
        )
        // 无扩展名 CDN 缩略图带签名：照样稳定
        assertEquals(
            "https://img.example.com/thumb/123",
            StableImageKeys.stableKey("https://img.example.com/thumb/123?sign=x&t=1", legacy = false),
        )
        assertEquals(
            "https://img.example.com/thumb/123?w=300",
            StableImageKeys.stableKey("https://img.example.com/thumb/123?w=300&signature=x&timestamp=1", legacy = false),
        )
    }

    @Test
    fun legacyDropsAllParams() {
        // 老算法（默认）：参数全去，单独签名/身份参数一律不留，签名变不重复下载
        assertEquals("https://img.example.com/a.jpg",
            StableImageKeys.stableKey("https://img.example.com/a.jpg?token=abc", legacy = true))
        assertEquals("https://img.example.com/a.jpg",
            StableImageKeys.stableKey("https://img.example.com/a.jpg?id=9&w=300#x", legacy = true))
        assertEquals("https://api.example.com/pic.php",
            StableImageKeys.stableKey("https://api.example.com/pic.php?t=123&id=9", legacy = true))
        // 没参数/非 http 不动
        assertNull(StableImageKeys.stableKey("https://img.example.com/a.jpg", legacy = true))
        assertNull(StableImageKeys.stableKey("file:///sdcard/a.jpg?t=1", legacy = true))
    }

    @Test
    fun schemeCaseAndEmptyQueryAndFragment() {
        // scheme 大写也认
        assertEquals("HTTP://img.example.com/a.jpg",
            StableImageKeys.stableKey("HTTP://img.example.com/a.jpg?sign=x", legacy = false))
        // 空 query 与无参数同键
        assertEquals("https://img.example.com/a.jpg",
            StableImageKeys.stableKey("https://img.example.com/a.jpg?", legacy = false))
        assertEquals("https://img.example.com/a.jpg",
            StableImageKeys.stableKey("https://img.example.com/a.jpg?#x", legacy = false))
        // fragment 不发给服务器：去掉它，身份参数保留
        assertEquals("https://img.example.com/a.jpg",
            StableImageKeys.stableKey("https://img.example.com/a.jpg#x", legacy = false))
        assertEquals("https://img.example.com/a.jpg?t=1",
            StableImageKeys.stableKey("https://img.example.com/a.jpg?t=1#x", legacy = false))
    }

    @Test
    fun leavesOtherUrlsAlone() {
        // 没有查询参数
        assertNull(StableImageKeys.stableKey("https://img.example.com/posters/a.jpg", legacy = false))
        // 路径不是图片文件：查询参数可能就是图片的身份
        assertNull(StableImageKeys.stableKey("https://api.example.com/pic.php?t=123&id=9", legacy = false))
        // 只有普通参数
        assertNull(StableImageKeys.stableKey("https://img.example.com/a.jpg?w=300&h=400", legacy = false))
        // 本地和 data 地址
        assertNull(StableImageKeys.stableKey("file:///sdcard/a.jpg?t=1", legacy = false))
    }

    @Test
    fun signatureNamesAreCaseInsensitive() {
        // 参数名大小写不敏感：SIGN/T 照样认签名并连带去掉，身份参数原样保留
        assertEquals("https://img.example.com/a.jpg",
            StableImageKeys.stableKey("https://img.example.com/a.jpg?SIGN=x&T=1", legacy = false))
        assertEquals("https://img.example.com/a.jpg?Id=9",
            StableImageKeys.stableKey("https://img.example.com/a.jpg?Id=9&Signature=x", legacy = false))
        // token_v2+ip 成对判定同样不分大小写
        assertEquals("https://img.example.com/a.jpg?id=9",
            StableImageKeys.stableKey("https://img.example.com/a.jpg?id=9&TOKEN_V2=a&IP=1.2.3.4", legacy = false))
    }

    @Test
    fun scriptPathStaysIdentityInNewModeButNotLegacy() {
        // 脚本接口带明确签名也不动（新算法）：参数可能就是图片身份
        assertNull(StableImageKeys.stableKey("https://api.example.com/pic.PHP?sign=x&id=9", legacy = false))
        // 老算法口径不变：参数全去，脚本路径也不例外（串图代价用户已选）
        assertEquals("https://api.example.com/pic.php",
            StableImageKeys.stableKey("https://api.example.com/pic.php?sign=x&id=9", legacy = true))
    }

    @Test
    fun bareFlagAndEmptySignatureValue() {
        // 无等号的 sign 只是旗标、不是签名参数：整条不动
        assertNull(StableImageKeys.stableKey("https://img.example.com/a.jpg?sign", legacy = false))
        // sign= 空值仍是签名参数，去掉后与无参数同键；fragment 一并去掉
        assertEquals("https://img.example.com/a.jpg?w=300",
            StableImageKeys.stableKey("https://img.example.com/a.jpg?w=300&sign=#x", legacy = false))
    }
}
