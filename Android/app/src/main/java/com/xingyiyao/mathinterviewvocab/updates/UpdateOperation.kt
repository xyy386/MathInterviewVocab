package com.xingyiyao.mathinterviewvocab.updates

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * 一次检查或下载操作的上下文，由 [UpdateEngine] 按操作代次实现。
 * 线路竞速与安装包下载只通过它访问网络和发布进度：操作被取消或被新操作取代后，
 * [ensureCurrent]、[withResponse] 与 [publish] 都会抛出 CancellationException，旧任务不会继续写状态。
 */
internal interface UpdateOperation {
    fun ensureCurrent()
    suspend fun <T> withResponse(url: String, rangeStart: Long = 0L, block: suspend (UpdateResponse) -> T): T
    fun publish(transform: (UpdateUiState) -> UpdateUiState)
}

/** 读取完整小文件（索引、签名、校验文件），同时限制声明长度与实际长度。 */
internal suspend fun UpdateOperation.fetch(url: String, limit: Long, expectedBytes: Long? = null): ByteArray =
    withResponse(url) { remote ->
        if (remote.contentLength != null && (remote.contentLength!! > limit ||
                expectedBytes != null && remote.contentLength != expectedBytes)) throw UpdateFailure("更新附件大小无效。")
        val output = ByteArrayOutputStream()
        var count = 0L
        val buffer = ByteArray(16 * 1024)
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = remote.input.read(buffer)
            if (read < 0) break
            count += read
            if (count > limit || expectedBytes != null && count > expectedBytes) throw UpdateFailure("更新附件超过允许大小。")
            output.write(buffer, 0, read)
        }
        if (expectedBytes != null && count != expectedBytes) throw UpdateFailure("更新附件未完整下载。")
        if (remote.contentLength != null && count != remote.contentLength) throw UpdateFailure("更新内容未完整下载。")
        output.toByteArray()
    }

internal suspend fun sha256Of(input: InputStream): String {
    val hash = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    while (true) {
        currentCoroutineContext().ensureActive()
        val count = input.read(buffer)
        if (count < 0) break
        hash.update(buffer, 0, count)
    }
    return hash.digest().toHex()
}
