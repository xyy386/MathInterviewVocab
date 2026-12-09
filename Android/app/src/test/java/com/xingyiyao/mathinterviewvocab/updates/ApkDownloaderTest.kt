package com.xingyiyao.mathinterviewvocab.updates

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkDownloaderTest {
    @get:Rule val temporary = TemporaryFolder()

    private val apk = ByteArray(200) { it.toByte() }
    private val asset = ReleaseAsset("app.apk", "https://github.com/xyy386/MathInterviewVocab/releases/download/v1.3.0/app.apk", apk.size.toLong(), null)
    private val first = UpdatePolicy.DIRECT to "https://first.example/app.apk"
    private val second = UpdatePolicy.GH_FAST to "https://second.example/app.apk"

    private class Response(
        override val input: InputStream,
        override val contentLength: Long?,
        override val resumedFromOffset: Boolean = false,
    ) : UpdateResponse {
        override fun close() = input.close()
        override fun cancel() = close()
    }

    /** 不经过引擎的最小操作上下文：记录请求与 Range 偏移。 */
    private class FakeOperation(val routes: Map<String, (Long) -> UpdateResponse>) : UpdateOperation {
        val requests = mutableListOf<Pair<String, Long>>()
        var state = UpdateUiState("1.2.0")
        override fun ensureCurrent() = Unit
        override suspend fun <T> withResponse(url: String, rangeStart: Long, block: suspend (UpdateResponse) -> T): T {
            requests += url to rangeStart
            val response = routes[url]?.invoke(rangeStart) ?: throw IOException("fixture missing")
            try {
                return block(response)
            } finally {
                response.close()
            }
        }
        override fun publish(transform: (UpdateUiState) -> UpdateUiState) { state = transform(state) }
    }

    /** 每次读取只返回一个字节，配合每次调用前进 1 秒的时钟模拟 1 B/s 的低速线路。 */
    private fun trickle(bytes: ByteArray) = object : InputStream() {
        var index = 0
        override fun read(): Int = if (index < bytes.size) bytes[index++].toInt() and 0xff else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (index >= bytes.size) return -1
            b[off] = bytes[index++]
            return 1
        }
    }

    private fun steppingClock(stepNanos: Long = 1_000_000_000L): () -> Long {
        var now = 0L
        return { now += stepNanos; now }
    }

    @Test fun persistentlySlowRouteSwitchesAndResumesWithRange() = runBlocking {
        val partial = File(temporary.root, "download.partial")
        val operation = FakeOperation(mapOf(
            first.second to { _ -> Response(trickle(apk), apk.size.toLong()) },
            second.second to { offset ->
                val rest = apk.copyOfRange(offset.toInt(), apk.size)
                Response(ByteArrayInputStream(rest), rest.size.toLong(), resumedFromOffset = offset > 0)
            },
        ))
        val route = ApkDownloader(steppingClock()).download(operation, asset, listOf(first, second), partial)
        assertEquals(second.first, route)
        assertArrayEquals(apk, partial.readBytes())
        val resumedAt = operation.requests.single { it.first == second.second }.second
        assertTrue("应在预热 3 秒并持续低速 8 秒后换线，实际偏移 $resumedAt", resumedAt in 10L..14L)
    }

    @Test fun lastRouteIsNeverAbandonedForBeingSlow() = runBlocking {
        val partial = File(temporary.root, "download.partial")
        val operation = FakeOperation(mapOf(first.second to { _ -> Response(trickle(apk), apk.size.toLong()) }))
        val route = ApkDownloader(steppingClock()).download(operation, asset, listOf(first), partial)
        assertEquals(first.first, route)
        assertArrayEquals(apk, partial.readBytes())
    }

    @Test fun fastRouteIsKept() = runBlocking {
        val partial = File(temporary.root, "download.partial")
        val operation = FakeOperation(mapOf(first.second to { _ -> Response(ByteArrayInputStream(apk), apk.size.toLong()) }))
        assertEquals(first.first, ApkDownloader(steppingClock(1_000L)).download(operation, asset, listOf(first, second), partial))
        assertEquals(listOf(first.second to 0L), operation.requests)
    }

    @Test fun oversizedStreamStopsWithoutTryingOtherRoutes() {
        val partial = File(temporary.root, "download.partial")
        val operation = FakeOperation(mapOf(
            first.second to { _ -> Response(ByteArrayInputStream(apk + apk), null) },
            second.second to { _ -> Response(ByteArrayInputStream(apk), apk.size.toLong()) },
        ))
        assertThrows(DeclaredSizeExceededException::class.java) {
            runBlocking { ApkDownloader(steppingClock(1_000L)).download(operation, asset, listOf(first, second), partial) }
        }
        assertEquals(listOf(first.second), operation.requests.map { it.first })
    }

    @Test fun brokenRouteFallsThroughToNextRoute() = runBlocking {
        val partial = File(temporary.root, "download.partial")
        val operation = FakeOperation(mapOf(
            second.second to { _ -> Response(ByteArrayInputStream(apk), apk.size.toLong()) },
        ))
        assertEquals(second.first, ApkDownloader(steppingClock(1_000L)).download(operation, asset, listOf(first, second), partial))
        assertArrayEquals(apk, partial.readBytes())
    }
}
