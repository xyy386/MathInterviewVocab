package com.xingyiyao.mathinterviewvocab.updates

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 多线路对冲竞速：先请求首选线路，[hedgeDelayMs] 内没有结果再并发其余线路；
 * CDN 等“非首选来源”的成功结果只在首选来源都失败或超出新鲜度宽限后才采用，避免旧缓存覆盖新版本。
 */
internal object UpdateRouteRacer {
    const val HEDGE_DELAY_MS = 1_200L
    const val MIRROR_HEDGE_DELAY_MS = 400L
    const val CDN_FRESHNESS_GRACE_MS = 800L

    private val cdnRouteIds = setOf(UpdatePolicy.JSDELIVR_CF.id, UpdatePolicy.JSDELIVR_FASTLY.id)

    fun hedgeDelayFor(routeMode: String): Long = if (routeMode == "mirror") MIRROR_HEDGE_DELAY_MS else HEDGE_DELAY_MS

    fun isOfficialOrProxy(route: UpdateRoute): Boolean = route.id !in cdnRouteIds

    /** jsDelivr 只托管仓库文件，不能转发 Release 附件；此时改用同类型的代理镜像。 */
    fun preferredAssetRoute(routeMode: String, knownFastRouteId: String?): String? = when {
        routeMode == "direct" -> UpdatePolicy.DIRECT.id
        knownFastRouteId in cdnRouteIds -> UpdatePolicy.GH_PROXY.id
        else -> knownFastRouteId
    }

    suspend fun <T> race(
        operation: UpdateOperation,
        candidates: List<Pair<UpdateRoute, String>>,
        hedgeDelayMs: Long,
        isImmediateWin: (T) -> Boolean = { true },
        isPreferredSource: (UpdateRoute) -> Boolean = { true },
        worker: suspend (UpdateRoute, String) -> T,
    ): Pair<UpdateRoute, T> {
        if (candidates.isEmpty()) throw UpdateFailure("没有可用的更新线路。")
        if (candidates.size == 1) {
            val (route, url) = candidates.first()
            return route to worker(route, url)
        }
        return coroutineScope {
            data class RaceOutcome(val index: Int, val result: Result<Pair<UpdateRoute, T>>)

            val outcomes = Channel<RaceOutcome>(Channel.UNLIMITED)
            val jobs = mutableListOf<Job>()
            fun launchCandidate(index: Int) {
                val (route, url) = candidates[index]
                jobs += launch {
                    val outcome = try {
                        Result.success(route to worker(route, url))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Throwable) {
                        Result.failure(failure)
                    }
                    outcomes.trySend(RaceOutcome(index, outcome))
                }
            }

            try {
                launchCandidate(0)
                val firstOutcome = withTimeoutOrNull(hedgeDelayMs) { outcomes.receive() }
                var fallbackSuccess: Pair<UpdateRoute, T>? = null
                var lastError: Throwable? = null
                var pending = candidates.size
                val remainingPreferred = candidates.indices.filter { isPreferredSource(candidates[it].first) }.toMutableSet()

                if (firstOutcome != null) {
                    pending -= 1
                    remainingPreferred.remove(firstOutcome.index)
                    val firstRes = firstOutcome.result
                    if (firstRes.isSuccess) {
                        val value = firstRes.getOrThrow()
                        if (isImmediateWin(value.second) || isPreferredSource(value.first) || remainingPreferred.isEmpty()) {
                            return@coroutineScope value
                        }
                        fallbackSuccess = value
                    } else {
                        lastError = firstRes.exceptionOrNull()
                    }
                }

                for (i in 1 until candidates.size) {
                    currentCoroutineContext().ensureActive()
                    launchCandidate(i)
                }

                while (pending > 0) {
                    val outcome = if (fallbackSuccess != null) {
                        withTimeoutOrNull(CDN_FRESHNESS_GRACE_MS) { outcomes.receive() }
                            ?: return@coroutineScope fallbackSuccess
                    } else {
                        outcomes.receive()
                    }
                    pending -= 1
                    remainingPreferred.remove(outcome.index)
                    val res = outcome.result
                    if (res.isSuccess) {
                        val value = res.getOrThrow()
                        if (isImmediateWin(value.second) || isPreferredSource(value.first) || remainingPreferred.isEmpty()) {
                            return@coroutineScope value
                        }
                        if (fallbackSuccess == null) fallbackSuccess = value
                    } else {
                        if (lastError == null || res.exceptionOrNull() is UpdateFailure) {
                            lastError = res.exceptionOrNull()
                        }
                    }
                }

                if (fallbackSuccess != null) return@coroutineScope fallbackSuccess
                operation.ensureCurrent()
                throw (lastError ?: UpdateFailure("更新服务暂不可用，请检查网络或切换加速线路后重试。"))
            } finally {
                jobs.forEach { it.cancel() }
                outcomes.close()
            }
        }
    }
}
