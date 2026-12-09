package com.xingyiyao.mathinterviewvocab.updates

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

internal fun interface ApkInspector {
    fun inspect(file: File): ApkIdentity
}

internal data class VerifiedUpdate(val release: AndroidRelease, val file: File, val sha256: String)

/** 提交系统安装前，验证真正写入 Session 的字节，防止检查后文件被改变。 */
internal suspend fun copyVerifiedArchive(input: InputStream, output: OutputStream, bytes: Long, sha256: String) {
    val buffer = ByteArray(64 * 1024)
    var count = 0L
    val hash = MessageDigest.getInstance("SHA-256")
    while (true) {
        currentCoroutineContext().ensureActive()
        val read = input.read(buffer)
        if (read < 0) break
        count += read
        if (count > bytes) throw UpdateFailure("安装包在复制过程中发生变化。")
        output.write(buffer, 0, read)
        hash.update(buffer, 0, read)
    }
    if (count != bytes || hash.digest().toHex() != sha256) {
        throw UpdateFailure("复制到系统安装会话的内容校验失败，已取消安装。")
    }
}

/**
 * 保持单实例状态与操作代次；网络与磁盘工作均在 IO 调度器中执行。
 * 线路竞速见 [UpdateRouteRacer]，安装包下载与断点续传见 [ApkDownloader]，签名索引见 [UpdateIndexPolicy]。
 */
internal class UpdateEngine(
    val currentVersion: String,
    private val directory: File,
    private val installed: () -> ApkIdentity,
    private val inspector: ApkInspector,
    private val transport: UpdateTransport = GitHubUpdateTransport(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val indexPublicKey: String = UpdateIndexPolicy.PUBLIC_KEY,
    private val downloader: ApkDownloader = ApkDownloader(),
) {
    private val lock = Any()
    private var generation = 0L
    private var operation: Job? = null
    private val activeResponses = mutableSetOf<UpdateResponse>()
    private var release: AndroidRelease? = null
    private var verified: VerifiedUpdate? = null
    private var pageUrl: String? = null
    private var routeMode: String = "auto"
    private var fastestRouteId: String? = null
    /** 本次运行中验证过的最高索引版本；任何线路返回更旧的签名索引都视为陈旧缓存。 */
    private var highestIndexVersion: StableVersion? = null
    private val mutableState = MutableStateFlow(UpdateUiState(currentVersion))
    val state: StateFlow<UpdateUiState> = mutableState.asStateFlow()

    fun setRouteMode(mode: String) {
        val normalized = UpdatePolicy.normalizeRouteMode(mode)
        synchronized(lock) {
            if (routeMode == normalized) return
            routeMode = normalized
            fastestRouteId = null
            mutableState.value = mutableState.value.copy(routeMode = normalized)
        }
    }

    fun check(): Job? = start("checking", "正在多线探测最新正式版本…") { op ->
        discardVerified(op)
        val mode = synchronized(lock) {
            op.ensureCurrent()
            release = null
            pageUrl = null
            fastestRouteId = null
            routeMode
        }
        val (winningRoute, checkResult) = withTimeout(45_000) {
            try {
                checkSignedIndex(op, mode)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (indexFailure: Exception) {
                // 签名索引不可用时只读取 GitHub 未签名信息用于提示发布页，不允许应用内安装。
                checkUnsignedRelease(op, mode, indexFailure)
            }
        }
        synchronized(lock) {
            if (generation == op.id) fastestRouteId = winningRoute.id
        }
        when (checkResult) {
            ReleaseCheck.Current -> op.publish {
                UpdateUiState(
                    currentVersion = currentVersion,
                    status = "current",
                    message = "当前已是最新正式版本。",
                    routeMode = mode,
                    activeRouteLabel = winningRoute.label,
                )
            }
            is ReleaseCheck.Unavailable -> {
                synchronized(lock) { if (generation == op.id) pageUrl = checkResult.pageUrl }
                op.publish {
                    UpdateUiState(
                        currentVersion = currentVersion,
                        status = "unavailable",
                        message = "新版本尚无对应的 Android 安装包，请稍后再试。",
                        availableVersion = checkResult.version.toString(),
                        notes = checkResult.notes,
                        routeMode = mode,
                        activeRouteLabel = winningRoute.label,
                    )
                }
            }
            is ReleaseCheck.PageOnly -> {
                synchronized(lock) { if (generation == op.id) pageUrl = checkResult.pageUrl }
                op.publish {
                    UpdateUiState(
                        currentVersion = currentVersion,
                        status = "unavailable",
                        message = "发现新版本，但未能取得签名更新索引，不能在应用内安装。请打开发布页手动下载。",
                        availableVersion = checkResult.version.toString(),
                        notes = checkResult.notes,
                        routeMode = mode,
                        activeRouteLabel = winningRoute.label,
                    )
                }
            }
            is ReleaseCheck.Available -> {
                synchronized(lock) {
                    if (generation == op.id) {
                        release = checkResult.release
                        pageUrl = checkResult.release.pageUrl
                    }
                }
                op.publish {
                    UpdateUiState(
                        currentVersion = currentVersion,
                        status = "available",
                        message = "发现新的 Android 正式版本，可手动下载。",
                        availableVersion = checkResult.release.version.toString(),
                        notes = checkResult.release.notes,
                        totalBytes = checkResult.release.apk.bytes,
                        canDownload = true,
                        routeMode = mode,
                        activeRouteLabel = winningRoute.label,
                    )
                }
            }
        }
    }

    private suspend fun checkSignedIndex(op: Operation, mode: String): Pair<UpdateRoute, ReleaseCheck> =
        UpdateRouteRacer.race(
            operation = op,
            candidates = UpdateIndexPolicy.candidates(mode),
            hedgeDelayMs = UpdateRouteRacer.hedgeDelayFor(mode),
            isImmediateWin = { it is ReleaseCheck.Available },
            isPreferredSource = UpdateRouteRacer::isOfficialOrProxy,
        ) { route, url ->
            val bytes = op.fetch(url, UpdateIndexPolicy.MAX_INDEX)
            val signature = op.fetch(UpdateIndexPolicy.signatureUrl(url), UpdateIndexPolicy.MAX_SIGNATURE)
            val index = UpdateIndexPolicy.verify(bytes, signature, indexPublicKey)
            synchronized(lock) {
                val known = highestIndexVersion
                if (known != null && index.version < known) throw UpdateFailure("线路返回旧版缓存，未覆盖已知版本。")
                highestIndexVersion = index.version
            }
            UpdateIndexPolicy.releaseCheck(index, currentVersion).also {
                op.publish { state -> if (state.status == "checking") state.copy(activeRouteLabel = route.label) else state }
            }
        }

    private suspend fun checkUnsignedRelease(op: Operation, mode: String, indexFailure: Exception): Pair<UpdateRoute, ReleaseCheck> {
        val (route, result) = try {
            UpdateRouteRacer.race(
                operation = op,
                candidates = UpdatePolicy.metadataCandidates(mode),
                hedgeDelayMs = UpdateRouteRacer.hedgeDelayFor(mode),
                isImmediateWin = { it !is ReleaseCheck.Current },
                isPreferredSource = UpdateRouteRacer::isOfficialOrProxy,
            ) { _, url -> UpdatePolicy.parseRelease(op.fetch(url, UpdatePolicy.MAX_METADATA), currentVersion) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // 两类来源都失败时报告签名索引的原因，便于判断是网络还是签名问题。
            throw indexFailure
        }
        return route to when (result) {
            is ReleaseCheck.Available -> ReleaseCheck.PageOnly(result.release.version, result.release.pageUrl, result.release.notes)
            else -> result
        }
    }

    fun download(): Job? {
        val selected = synchronized(lock) { release } ?: return null
        return start("downloading", "正在选择最快线路下载并校验安装包…") { op ->
            withTimeout(15 * 60_000L) { downloadAndVerify(op, selected) }
        }
    }

    fun cancel() {
        val handles = synchronized(lock) {
            if (mutableState.value.status !in setOf("checking", "downloading", "verifying")) return
            generation++
            val currentOperation = operation
            val currentResponses = activeResponses.toList()
            operation = null
            activeResponses.clear()
            val selected = release
            mutableState.value = mutableState.value.copy(
                status = if (selected == null) "idle" else "available",
                message = "操作已取消，可重新尝试。",
                downloadedBytes = 0,
                speedBytesPerSecond = 0,
                canDownload = selected != null,
                canInstall = false,
            )
            currentOperation to currentResponses
        }
        handles.first?.cancel()
        handles.second.forEach { runCatching { it.cancel() } }
    }

    fun releasePage(): String? = synchronized(lock) { pageUrl }
    fun verifiedUpdate(): VerifiedUpdate? = synchronized(lock) { verified }

    suspend fun verifyForInstall(): VerifiedUpdate {
        val candidate = verifiedUpdate() ?: throw UpdateFailure("请先下载并验证 Android 安装包。")
        if (!candidate.file.isFile || candidate.file.length() != candidate.release.apk.bytes) {
            throw UpdateFailure("已下载的安装包不存在或大小发生变化，请重新下载。")
        }
        val hash = candidate.file.inputStream().use { sha256Of(it) }
        if (hash != candidate.sha256) throw UpdateFailure("已下载的安装包校验失败，请重新下载。")
        UpdatePolicy.validateIdentity(inspector.inspect(candidate.file), installed(), candidate.release)
        return candidate
    }

    fun updateInstallState(transform: (UpdateUiState) -> UpdateUiState) {
        synchronized(lock) { mutableState.value = transform(mutableState.value) }
    }

    /** 绑定到某一操作代次的上下文；代次过期后所有入口都会抛出 CancellationException。 */
    private inner class Operation(val id: Long) : UpdateOperation {
        override fun ensureCurrent() {
            synchronized(lock) { if (generation != id) throw CancellationException("obsolete update") }
        }

        override suspend fun <T> withResponse(url: String, rangeStart: Long, block: suspend (UpdateResponse) -> T): T {
            val remote = transport.open(url, rangeStart)
            val completionHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
                if (cause != null) runCatching { remote.cancel() }
            }
            try {
                synchronized(lock) {
                    if (generation != id) {
                        runCatching { remote.cancel() }
                        throw CancellationException("obsolete request")
                    }
                    activeResponses.add(remote)
                }
                return block(remote)
            } finally {
                completionHandle.dispose()
                runCatching { remote.close() }
                synchronized(lock) { activeResponses.remove(remote) }
            }
        }

        override fun publish(transform: (UpdateUiState) -> UpdateUiState) {
            synchronized(lock) {
                if (generation != id) throw CancellationException("obsolete update")
                mutableState.value = transform(mutableState.value).copy(routeMode = routeMode)
            }
        }

        fun publishIfCurrent(transform: (UpdateUiState) -> UpdateUiState) {
            synchronized(lock) {
                if (generation == id) {
                    mutableState.value = transform(mutableState.value).copy(routeMode = routeMode)
                }
            }
        }
    }

    private fun start(status: String, message: String, work: suspend (Operation) -> Unit): Job? = synchronized(lock) {
        if (mutableState.value.status in setOf("checking", "downloading", "verifying", "installing")) return null
        generation++
        val op = Operation(generation)
        mutableState.value = mutableState.value.copy(
            status = status,
            message = message,
            downloadedBytes = 0,
            speedBytesPerSecond = 0,
            canDownload = false,
            canInstall = false,
            needsInstallPermission = false,
            needsUserConfirmation = false,
        )
        scope.launch(start = CoroutineStart.LAZY) {
            try {
                work(op)
            } catch (cancelled: CancellationException) {
                // 显式取消由 cancel() 先更新状态；超时则保留可重试入口。
                op.publishIfCurrent {
                    it.copy(
                        status = "error",
                        message = "更新操作已超时或中断，请重试。",
                        speedBytesPerSecond = 0,
                        canDownload = release != null,
                    )
                }
                throw cancelled
            } catch (failure: Exception) {
                val messageText = (failure as? UpdateFailure)?.message ?: "更新失败，请检查网络或切换线路后重试。"
                op.publishIfCurrent {
                    it.copy(
                        status = "error",
                        message = messageText,
                        speedBytesPerSecond = 0,
                        canDownload = release != null,
                        canInstall = false,
                    )
                }
            } finally {
                synchronized(lock) {
                    if (generation == op.id) {
                        operation = null
                        activeResponses.clear()
                    }
                }
            }
        }.also { operation = it; it.start() }
    }

    private suspend fun downloadAndVerify(op: Operation, selected: AndroidRelease) {
        discardVerified(op)
        val (mode, knownFastRoute) = synchronized(lock) { routeMode to fastestRouteId }
        val checksumCandidates = UpdatePolicy.assetCandidates(
            selected.checksums.url, mode, UpdateRouteRacer.preferredAssetRoute(mode, knownFastRoute),
        )
        val (checksumRoute, checksumBytes) = UpdateRouteRacer.race(
            operation = op,
            candidates = checksumCandidates,
            hedgeDelayMs = UpdateRouteRacer.hedgeDelayFor(mode),
        ) { route, url ->
            val bytes = op.fetch(url, UpdatePolicy.MAX_CHECKSUMS, selected.checksums.bytes)
            // 镜像代理若返回伪 200 错误页，立即拒绝以便竞速切换到其他有效线路；官方直连直接返回由下方统一权威校验。
            if (route.id != UpdatePolicy.DIRECT.id) {
                if (selected.checksums.digest != null && UpdatePolicy.sha256(bytes) != selected.checksums.digest) {
                    throw UpdateFailure("校验文件与签名索引中的摘要不一致。")
                }
                UpdatePolicy.checksum(bytes, selected.apk.name)
            }
            bytes
        }
        if (selected.checksums.digest != null && UpdatePolicy.sha256(checksumBytes) != selected.checksums.digest) {
            throw UpdateFailure("校验文件与签名索引中的摘要不一致。")
        }
        val expectedHash = UpdatePolicy.checksum(checksumBytes, selected.apk.name)
        if (selected.apk.digest != null && selected.apk.digest != expectedHash) {
            throw UpdateFailure("安装包的两份 SHA-256 校验信息不一致。")
        }
        synchronized(lock) {
            if (generation == op.id) fastestRouteId = checksumRoute.id
        }
        op.publish {
            it.copy(
                activeRouteLabel = checksumRoute.label,
                message = "正在通过 ${checksumRoute.label} 下载安装包…",
            )
        }

        if ((!directory.isDirectory && !directory.mkdirs()) || !directory.isDirectory) throw UpdateFailure("无法创建应用私有更新目录。")
        val ownedDirectory = File(directory, UUID.randomUUID().toString())
        if (!ownedDirectory.mkdir()) throw UpdateFailure("无法创建临时下载目录。")
        val partial = File(ownedDirectory, "download.partial")
        val final = File(ownedDirectory, selected.apk.name)
        var keep = false
        try {
            val apkCandidates = UpdatePolicy.assetCandidates(selected.apk.url, mode, checksumRoute.id)
            val winningApkRoute = downloader.download(op, selected.apk, apkCandidates, partial)
            if (!partial.isFile || partial.length() != selected.apk.bytes) {
                throw UpdateFailure("安装包下载未完成，请重试。")
            }

            op.publish {
                it.copy(
                    status = "verifying",
                    message = "正在验证安装包 SHA-256、包名与签名证书…",
                    downloadedBytes = selected.apk.bytes,
                    speedBytesPerSecond = 0,
                    activeRouteLabel = winningApkRoute.label,
                )
            }
            val actualHash = partial.inputStream().use { sha256Of(it) }
            if (actualHash != expectedHash) {
                throw UpdateFailure("安装包大小或 SHA-256 校验失败，已拒绝安装。")
            }
            currentCoroutineContext().ensureActive()
            UpdatePolicy.validateIdentity(inspector.inspect(partial), installed(), selected)
            currentCoroutineContext().ensureActive()
            if (!partial.renameTo(final)) throw UpdateFailure("无法保存已验证的安装包。")
            synchronized(lock) {
                if (generation != op.id) throw CancellationException("obsolete download")
                fastestRouteId = winningApkRoute.id
                verified = VerifiedUpdate(selected, final, expectedHash)
                mutableState.value = mutableState.value.copy(
                    status = "ready",
                    message = "校验通过（${winningApkRoute.label}）。点击安装更新后，由系统请求安装授权与确认。",
                    downloadedBytes = selected.apk.bytes,
                    speedBytesPerSecond = 0,
                    activeRouteLabel = winningApkRoute.label,
                    canInstall = true,
                    canDownload = false,
                )
                keep = true
            }
        } finally {
            // 只清理本次唯一目录内的文件，不触及学习记录及其他下载。
            partial.delete()
            if (!keep) {
                final.delete()
                ownedDirectory.delete()
            }
        }
    }

    private fun discardVerified(op: Operation) {
        val old = synchronized(lock) {
            if (generation != op.id) throw CancellationException("obsolete operation")
            verified.also { verified = null }
        }
        old?.file?.let { file -> file.delete(); file.parentFile?.delete() }
    }
}
