package com.github.tvbox.osc.server

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.util.HashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 自研本地服务协议合同：拖动 Range、HEAD、长连接、表单/chunked 请求体。 */
class MiniHttpServerTest {

    private class TestServer : MiniHttpServer(null, 0) {
        override fun serve(session: Session): Response {
            return when (session.uri) {
                "/data" -> newFixedLengthResponse(Response.Status.OK, "text/plain", "0123456789")
                "/badheader" -> newFixedLengthResponse(
                    Response.Status.OK, "text/plain\r\nInjected: 1", "ok",
                ).apply { addHeader("X-Test\r\nInjected: 1", "v") }
                "/chunked" -> newChunkedResponse(
                    Response.Status.OK,
                    "text/plain",
                    ByteArrayInputStream("chunked-body".toByteArray(StandardCharsets.UTF_8)),
                )
                "/stall" -> newChunkedResponse(
                    Response.Status.OK, "application/octet-stream", MiniHttpServerTest.BlockingStream(),
                )
                "/trickle" -> newChunkedResponse(
                    Response.Status.OK, "application/octet-stream", MiniHttpServerTest.TrickleStream(),
                )
                "/big" -> newFixedLengthResponse(
                    Response.Status.OK, "application/octet-stream",
                    MiniHttpServerTest.GeneratorStream(MiniHttpServerTest.BIG_BYTES), MiniHttpServerTest.BIG_BYTES,
                )
                else -> {
                    val files = HashMap<String, String>()
                    try {
                        session.parseBody(files)
                    } catch (e: Exception) {
                        return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", e.message ?: "error")
                    }
                    val parms = session.parms.entries.sortedBy { it.key }
                        .joinToString("&") { "${it.key}=${it.value}" }
                    newFixedLengthResponse(
                        Response.Status.OK,
                        "text/plain",
                        "${session.method} ${session.uri} $parms postData=${files["postData"].orEmpty()}",
                    )
                }
            }
        }
    }

    private fun exchange(request: String): String {
        val out = ByteArrayOutputStream()
        TestServer().handleStreams(
            ByteArrayInputStream(request.toByteArray(StandardCharsets.UTF_8)),
            out,
            null,
        )
        return out.toString(StandardCharsets.UTF_8.name())
    }

    @Test fun rangeParserCoversOpenSuffixClampAndInvalidForms() {
        assertEquals(listOf(2L, 5L), MiniHttpServer.parseRange("bytes=2-5", 10).toList())
        assertEquals(listOf(8L, 9L), MiniHttpServer.parseRange("bytes=8-", 10).toList())
        assertEquals(listOf(7L, 9L), MiniHttpServer.parseRange("bytes=-3", 10).toList())
        assertEquals(listOf(0L, 9L), MiniHttpServer.parseRange("bytes=-99", 10).toList())
        assertEquals(listOf(2L, 9L), MiniHttpServer.parseRange("bytes=2-99", 10).toList())
        assertEquals(listOf(-1L, -1L), MiniHttpServer.parseRange("bytes=10-", 10).toList())
        assertEquals(listOf(-1L, -1L), MiniHttpServer.parseRange("bytes=5-4", 10).toList())
        assertNull(MiniHttpServer.parseRange("bytes=0-1,3-4", 10))
        assertNull(MiniHttpServer.parseRange("items=0-1", 10))
        assertNull(MiniHttpServer.parseRange("bytes=abc-def", 10))
    }

    @Test fun rangeRequestReturns206SliceAndUnsatisfiableReturns416() {
        val partial = exchange("GET /data HTTP/1.1\r\nRange: bytes=2-5\r\nConnection: close\r\n\r\n")
        assertTrue(partial.startsWith("HTTP/1.1 206"))
        assertTrue(partial.contains("Content-Range: bytes 2-5/10"))
        assertTrue(partial.contains("Content-Length: 4"))
        assertTrue(partial.endsWith("\r\n\r\n2345"))

        val unsatisfiable = exchange("GET /data HTTP/1.1\r\nRange: bytes=10-\r\nConnection: close\r\n\r\n")
        assertTrue(unsatisfiable.startsWith("HTTP/1.1 416"))
        assertTrue(unsatisfiable.contains("Content-Range: bytes */10"))
        assertTrue(unsatisfiable.endsWith("\r\n\r\n"))
    }

    @Test fun multiRangeIsIgnoredAndHeadHasHeadersWithoutBody() {
        val multi = exchange("GET /data HTTP/1.1\r\nRange: bytes=0-1,3-4\r\nConnection: close\r\n\r\n")
        assertTrue(multi.startsWith("HTTP/1.1 200"))
        assertTrue(multi.endsWith("\r\n\r\n0123456789"))

        val head = exchange("HEAD /data HTTP/1.1\r\nRange: bytes=2-5\r\nConnection: close\r\n\r\n")
        assertTrue(head.startsWith("HTTP/1.1 206"))
        assertTrue(head.contains("Content-Length: 4"))
        assertTrue(head.endsWith("\r\n\r\n"))
        assertFalse(head.contains("2345"))
    }

    @Test fun headChunkedHasNoTransferEncodingOrTerminator() {
        val head = exchange("HEAD /chunked HTTP/1.1\r\nConnection: close\r\n\r\n")
        assertTrue(head.startsWith("HTTP/1.1 200"))
        assertFalse(head.contains("Transfer-Encoding"))
        assertTrue(head.endsWith("\r\n\r\n"))
    }

    @Test fun responseHeaderNameAndMimeCannotInjectHeaders() {
        val response = exchange("GET /badheader HTTP/1.1\r\nConnection: close\r\n\r\n")
        assertFalse(response.contains("\r\nInjected:"))
        assertTrue(response.endsWith("\r\n\r\nok"))
    }

    @Test fun keepAliveServesTwoRequestsOnOneStream() {
        val response = exchange(
            "GET /data HTTP/1.1\r\n\r\n" +
                "GET /data HTTP/1.1\r\nConnection: close\r\n\r\n",
        )
        assertEquals(2, response.split("HTTP/1.1 200").size - 1)
        assertEquals(2, response.split("0123456789").size - 1)
    }

    @Test fun queryDecodesPlusAndUtf8ButPathPlusStaysLiteral() {
        val response = exchange(
            "GET /a+b?x=a+b&y=%E4%B8%AD%E6%96%87 HTTP/1.1\r\nConnection: close\r\n\r\n",
        )
        assertTrue(response.contains("GET /a+b x=a b&y=中文"))
    }

    @Test fun formAndChunkedBodiesReachHandler() {
        val form = "name=a+b&word=%E4%B8%AD"
        val formResponse = exchange(
            "POST /echo HTTP/1.1\r\nContent-Type: application/x-www-form-urlencoded\r\n" +
                "Content-Length: ${form.toByteArray().size}\r\nConnection: close\r\n\r\n$form",
        )
        assertTrue(formResponse.contains("name=a b&word=中"))

        val chunkedResponse = exchange(
            "POST /echo HTTP/1.1\r\nContent-Type: text/plain\r\nTransfer-Encoding: chunked\r\n" +
                "Connection: close\r\n\r\n5\r\nhello\r\n0\r\n\r\n",
        )
        assertTrue(chunkedResponse.contains("postData=hello"))
    }

    @Test fun chunkedResponseAndBadRequestsHaveStableFraming() {
        val chunked = exchange("GET /chunked HTTP/1.1\r\nConnection: close\r\n\r\n")
        assertTrue(chunked.contains("Transfer-Encoding: chunked"))
        assertTrue(chunked.contains("\r\n\r\nc\r\nchunked-body\r\n0\r\n\r\n"))

        assertTrue(exchange("FOO /data HTTP/1.1\r\n\r\n").startsWith("HTTP/1.1 501"))
        assertTrue(exchange("GET /data HTTP/1.1\r\nBadHeader\r\n\r\n").startsWith("HTTP/1.1 400"))
    }

    // ---- 无进展看门狗 / accept 退避 ----

    private class BlockingStream : InputStream() {
        private val released = CountDownLatch(1)
        override fun read(): Int = -1
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            released.await(30, TimeUnit.SECONDS)
            return -1
        }
        override fun close() = released.countDown()
    }

    /** 每 80ms 吐 1 字节共 8 个：总时长超看门狗时限，但始终有进展。 */
    private class TrickleStream : InputStream() {
        private var remaining = 8
        override fun read(): Int = -1
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (remaining == 0) return -1
            Thread.sleep(80)
            remaining--
            buffer[offset] = 'x'.code.toByte()
            return 1
        }
    }

    private class GeneratorStream(private var remaining: Long) : InputStream() {
        override fun read(): Int = -1
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (remaining <= 0) return -1
            val count = minOf(length.toLong(), remaining).toInt()
            buffer.fill('x'.code.toByte(), offset, offset + count)
            remaining -= count
            return count
        }
    }

    /** 读到 EOF/重置为止；返回 (字节, 是否读完, 耗时ms)。 */
    private fun readAll(socket: Socket, deadlineMillis: Long): Triple<ByteArray, Boolean, Long> {
        val started = System.nanoTime()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        socket.soTimeout = 1000
        while (true) {
            try {
                val read = socket.getInputStream().read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
            } catch (e: SocketTimeoutException) {
                if ((System.nanoTime() - started) / 1000000 >= deadlineMillis) {
                    return Triple(out.toByteArray(), false,
                        (System.nanoTime() - started) / 1000000)
                }
            } catch (e: SocketException) {
                break // 服务端关连接后重置，同样算读完
            }
        }
        return Triple(out.toByteArray(), true, (System.nanoTime() - started) / 1000000)
    }

    private fun withServer(
        readTimeout: Int = 5000,
        configure: (TestServer) -> Unit = {},
        block: (Int) -> Unit,
    ) {
        val server = TestServer()
        configure(server)
        server.start(readTimeout, false)
        try {
            block(server.listeningPort)
        } finally {
            server.stop()
        }
    }

    private fun request(port: Int, path: String): Socket {
        val socket = Socket("127.0.0.1", port)
        socket.getOutputStream().write(
            "GET $path HTTP/1.1\r\nConnection: close\r\n\r\n"
                .toByteArray(StandardCharsets.UTF_8),
        )
        socket.getOutputStream().flush()
        return socket
    }

    @Test fun acceptBackoffDoublesAndCaps() {
        assertEquals(50L, MiniHttpServer.nextAcceptBackoffMillis(0))
        assertEquals(100L, MiniHttpServer.nextAcceptBackoffMillis(50))
        assertEquals(200L, MiniHttpServer.nextAcceptBackoffMillis(100))
        assertEquals(1000L, MiniHttpServer.nextAcceptBackoffMillis(600))
        assertEquals(1000L, MiniHttpServer.nextAcceptBackoffMillis(1000))
    }

    @Test fun stallGuardExpiresByPhaseAndProgressResetsIt() {
        val ms = 1000000L
        val guard = MiniHttpServer.StallGuard(Runnable {}, 1000, 2000, 3000, 4000)
        // 上游读：距上次进展 3000ms 到期；进展刷新，总时长超限不掐。
        guard.armAt(MiniHttpServer.StallGuard.Phase.UPSTREAM_READ, 0)
        assertFalse(guard.expiredAt(2999 * ms))
        guard.progressAt(2500 * ms)
        assertFalse(guard.expiredAt(5499 * ms))
        assertTrue(guard.expiredAt(5500 * ms))
        // 切到客户端写阶段用 4000ms，从上次进展起算不顺延。
        guard.setPhase(MiniHttpServer.StallGuard.Phase.CLIENT_WRITE)
        assertFalse(guard.expiredAt(6499 * ms))
        assertTrue(guard.expiredAt(6500 * ms))
        // 请求体 2000ms。
        guard.armAt(MiniHttpServer.StallGuard.Phase.BODY, 0)
        assertFalse(guard.expiredAt(1999 * ms))
        assertTrue(guard.expiredAt(2000 * ms))
        // 请求头：首字节前不计（空闲归 SO_TIMEOUT），首字节定死
        // 1000ms 总时限，后续滴漏进展不顺延。
        guard.armAt(MiniHttpServer.StallGuard.Phase.HEAD, 0)
        assertFalse(guard.expiredAt(3600_000 * ms))
        guard.onReadBytesAt(1, 100 * ms)
        guard.onReadBytesAt(1, 900 * ms)
        assertFalse(guard.expiredAt(1099 * ms))
        assertTrue(guard.expiredAt(1100 * ms))
        // 解除武装永不到期。
        guard.disarm()
        assertFalse(guard.expiredAt(Long.MAX_VALUE / 2))
    }

    @Test fun stallGuardFireClosesWatchedStreamAndConnectionOnce() {
        var closes = 0
        var streamClosed = false
        val guard = MiniHttpServer.StallGuard(Runnable { closes++ }, 1000, 1000, 1000, 1000)
        guard.watch(object : InputStream() {
            override fun read(): Int = -1
            override fun close() {
                streamClosed = true
            }
        })
        guard.armAt(MiniHttpServer.StallGuard.Phase.UPSTREAM_READ,
            System.nanoTime() - 10_000_000_000L)
        guard.fireIfExpired()
        guard.fireIfExpired()
        assertEquals(1, closes)
        assertTrue(streamClosed)
    }

    @Test fun upstreamStallClosesConnectionInsteadOfPinningThread() {
        withServer(configure = { it.upstreamStallMillis = 300 }) { port ->
            request(port, "/stall").use { socket ->
                val (bytes, completed, elapsed) = readAll(socket, 8000)
                assertTrue(completed)
                assertTrue("elapsed=$elapsed", elapsed < 5000)
                val text = bytes.toString(StandardCharsets.UTF_8)
                assertTrue(text.startsWith("HTTP/1.1 200"))
                assertFalse(text.contains("\r\n0\r\n\r\n"))
            }
        }
    }

    @Test fun tricklingUpstreamWithProgressIsNotCutByTotalDuration() {
        withServer(configure = { it.upstreamStallMillis = 300 }) { port ->
            request(port, "/trickle").use { socket ->
                val (bytes, completed, elapsed) = readAll(socket, 8000)
                assertTrue(completed)
                // 8 字节 * 80ms = 640ms > 300ms 时限，有进展就不掐。
                assertTrue("elapsed=$elapsed", elapsed > 500)
                val text = bytes.toString(StandardCharsets.UTF_8)
                assertEquals(8, text.count { it == 'x' })
                assertTrue(text.endsWith("0\r\n\r\n"))
            }
        }
    }

    @Test fun slowClientWriteStallClosesConnection() {
        withServer(configure = { it.clientWriteStallMillis = 300 }) { port ->
            request(port, "/big").use { socket ->
                // 只读响应头，然后停读：服务端写满缓冲后阻塞，
                // 看门狗应在时限后关连接，而不是永久占线程。
                val input = socket.getInputStream()
                val head = ByteArrayOutputStream()
                socket.soTimeout = 5000
                while (!head.toString(StandardCharsets.UTF_8).endsWith("\r\n\r\n")) {
                    val value = input.read()
                    assertTrue(value >= 0)
                    head.write(value)
                }
                Thread.sleep(2000)
                val (rest, completed, _) = readAll(socket, 8000)
                assertTrue(completed)
                assertTrue(head.size() + rest.size < BIG_BYTES)
            }
        }
    }

    @Test fun headTrickleHitsTotalDeadlineDespiteProgress() {
        // 读超时 400ms：每 100ms 滴一字节能绕过 SO_TIMEOUT，
        // 但请求头总时限从首字节起算 400ms，到期关连接。
        withServer(readTimeout = 400) { port ->
            Socket("127.0.0.1", port).use { socket ->
                val out = socket.getOutputStream()
                out.write("GET /data HTTP/1.1\r\nX-Trickle: "
                    .toByteArray(StandardCharsets.UTF_8))
                out.flush()
                val sender = thread(isDaemon = true) {
                    try {
                        repeat(30) {
                            Thread.sleep(100)
                            out.write('a'.code)
                            out.flush()
                        }
                    } catch (ignored: Exception) {
                    }
                }
                val (_, completed, elapsed) = readAll(socket, 6000)
                assertTrue(completed)
                assertTrue("elapsed=$elapsed", elapsed < 2500)
                sender.join(3000)
            }
        }
    }

    private companion object {
        const val BIG_BYTES = 128L * 1024 * 1024
    }
}
