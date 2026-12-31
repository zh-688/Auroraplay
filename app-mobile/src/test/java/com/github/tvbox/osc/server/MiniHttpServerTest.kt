package com.github.tvbox.osc.server

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.HashMap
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
                "/chunked" -> newChunkedResponse(
                    Response.Status.OK,
                    "text/plain",
                    ByteArrayInputStream("chunked-body".toByteArray(StandardCharsets.UTF_8)),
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
}
