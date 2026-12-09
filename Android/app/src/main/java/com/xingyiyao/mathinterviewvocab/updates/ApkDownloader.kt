package com.xingyiyao.mathinterviewvocab.updates

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** 当前线路持续低速；还有备用线路时换线并断点续传。 */
internal class SlowRouteException : IOException("当前线路下载速度过慢，正在切换加速镜像。")

/** 实际字节超过声明大小说明来源不可信，不再尝试其他线路。 */
internal class DeclaredSizeExceededException : UpdateFailure("安装包下载大小超出声明值。")

/**
 * 安装包按线路顺序逐条流式下载：同一时间只占用一条线路；断流后在下一条线路用 Range 续传，
 * 预热后持续低速也会换线。只负责把完整字节写入 [partial]，哈希、包名与证书由调用方验证。
 */
internal class ApkDownloader(private val nanoTime: () -> Long = System::nanoTime) {

    /** 返回实际完成下载的线路；失败时抛出最能说明原因的异常。 */
    suspend fun download(
        operation: UpdateOperation,
        apk: ReleaseAsset,
        candidates: List<Pair<UpdateRoute, String>>,
        partial: File,
    ): UpdateRoute {
        var lastFailure: Exception? = null
        for ((routeIndex, candidate) in candidates.withIndex()) {
            currentCoroutineContext().ensureActive()
            val (route, candidateUrl) = candidate
            val hasMoreRoutes = routeIndex < candidates.lastIndex
            val resumeOffset = if (partial.isFile && partial.length() in 1 until apk.bytes) partial.length() else 0L
            operation.publish {
                it.copy(
                    activeRouteLabel = route.label,
                    message = if (resumeOffset > 0L) "正在通过 ${route.label} 断点续传安装包…" else "正在通过 ${route.label} 下载安装包…",
                    downloadedBytes = resumeOffset,
                    totalBytes = apk.bytes,
                )
            }
            try {
                stream(operation, route, candidateUrl, partial, apk.bytes, resumeOffset, allowSlowFailover = hasMoreRoutes)
                if (partial.length() == apk.bytes) return route
                lastFailure = UpdateFailure("安装包未完整下载。")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: SlowRouteException) {
                lastFailure = failure
                if (!hasMoreRoutes) throw UpdateFailure("当前网络下载过慢，请切换加速镜像或稍后重试。")
            } catch (failure: DeclaredSizeExceededException) {
                throw failure
            } catch (failure: UpdateFailure) {
                lastFailure = failure
                if (!hasMoreRoutes) throw failure
            } catch (failure: Exception) {
                if (lastFailure == null || lastFailure is SlowRouteException) lastFailure = failure
                if (!hasMoreRoutes) throw lastFailure
            }
        }
        throw lastFailure ?: UpdateFailure("安装包下载未完成，请重试。")
    }

    private suspend fun stream(
        operation: UpdateOperation,
        route: UpdateRoute,
        url: String,
        partial: File,
        totalBytes: Long,
        rangeStart: Long,
        allowSlowFailover: Boolean,
    ) {
        operation.withResponse(url, rangeStart) { remote ->
            val append = rangeStart > 0L && remote.resumedFromOffset
            val expectedStreamLength = if (append) totalBytes - rangeStart else totalBytes
            if (remote.contentLength != null && remote.contentLength != expectedStreamLength) {
                throw UpdateFailure("安装包的下载大小与正式版本不一致。")
            }
            var count = if (append) rangeStart else 0L
            val routeStartNanos = nanoTime()
            var lastProgressNanos = routeStartNanos
            var windowStartNanos = routeStartNanos
            var windowBytes = 0L
            var lowSpeedStartNanos = 0L
            var currentSpeedBps = 0L

            FileOutputStream(partial, append).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = remote.input.read(buffer)
                    if (read < 0) break
                    count += read
                    windowBytes += read
                    if (count > UpdatePolicy.MAX_APK || count > totalBytes) throw DeclaredSizeExceededException()
                    output.write(buffer, 0, read)
                    val now = nanoTime()
                    val elapsedSinceWindow = now - windowStartNanos
                    if (elapsedSinceWindow >= SPEED_WINDOW_NANOS) {
                        currentSpeedBps = (windowBytes * 1_000_000_000L) / elapsedSinceWindow.coerceAtLeast(1L)
                        windowStartNanos = now
                        windowBytes = 0L
                        if (allowSlowFailover && now - routeStartNanos >= SLOW_GRACE_NANOS) {
                            if (currentSpeedBps < SLOW_SPEED_THRESHOLD_BPS) {
                                if (lowSpeedStartNanos == 0L) {
                                    lowSpeedStartNanos = now
                                } else if (now - lowSpeedStartNanos >= SLOW_FAILOVER_DURATION_NANOS) {
                                    throw SlowRouteException()
                                }
                            } else {
                                lowSpeedStartNanos = 0L
                            }
                        }
                    }
                    if (now - lastProgressNanos >= UI_PROGRESS_INTERVAL_NANOS) {
                        lastProgressNanos = now
                        val instantSpeed = if (currentSpeedBps > 0L) currentSpeedBps else {
                            val totalElapsed = (now - routeStartNanos).coerceAtLeast(1L)
                            ((count - (if (append) rangeStart else 0L)) * 1_000_000_000L) / totalElapsed
                        }
                        operation.publish {
                            it.copy(
                                downloadedBytes = count,
                                totalBytes = totalBytes,
                                speedBytesPerSecond = instantSpeed,
                                activeRouteLabel = route.label,
                            )
                        }
                    }
                }
                output.flush()
                output.fd.sync()
            }
            if (count != totalBytes) throw UpdateFailure("安装包未完整下载。")
        }
    }

    companion object {
        const val UI_PROGRESS_INTERVAL_NANOS = 150_000_000L
        const val SPEED_WINDOW_NANOS = 1_000_000_000L
        const val SLOW_GRACE_NANOS = 3_000_000_000L
        const val SLOW_FAILOVER_DURATION_NANOS = 8_000_000_000L
        const val SLOW_SPEED_THRESHOLD_BPS = 40L * 1024L
    }
}
