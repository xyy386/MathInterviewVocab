package com.xingyiyao.mathinterviewvocab.updates

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdateEngineTest {
    @get:Rule val temporary = TemporaryFolder()

    private class Response(
        val bytes: ByteArray,
        override val contentLength: Long? = bytes.size.toLong(),
        override val input: InputStream = ByteArrayInputStream(bytes),
        override val resumedFromOffset: Boolean = false,
    ) : UpdateResponse {
        var closed = false
        var cancelled = false
        override fun close() { closed = true; input.close() }
        override fun cancel() { cancelled = true; close() }
    }

    private class Transport : UpdateTransport {
        val routes = mutableMapOf<String, () -> UpdateResponse>()
        val rangeRoutes = mutableMapOf<String, (Long) -> UpdateResponse>()
        val requests = mutableListOf<String>()
        val rangeOffsets = mutableListOf<Pair<String, Long>>()
        val responses = mutableListOf<UpdateResponse>()
        override suspend fun open(url: String): UpdateResponse = open(url, 0L)
        override suspend fun open(url: String, rangeStart: Long): UpdateResponse {
            synchronized(this) {
                requests.add(url)
                rangeOffsets.add(url to rangeStart)
            }
            val opener = rangeRoutes[url]
            val resp = if (opener != null) {
                opener(rangeStart)
            } else {
                routes[url]?.invoke() ?: throw IOException("fixture missing")
            }
            return resp.also { synchronized(this) { responses.add(it) } }
        }
    }

    private val indexUrl = UpdateIndexPolicy.RAW_URL
    private val signatureUrl = UpdateIndexPolicy.signatureUrl(UpdateIndexPolicy.RAW_URL)

    /** 在指定线路上提供签名索引及其分离签名。 */
    private fun Transport.serveIndex(index: ByteArray = UpdateFixtures.index(), url: String = indexUrl, signature: ByteArray = UpdateFixtures.sign(index)) {
        routes[url] = { Response(index) }
        routes[UpdateIndexPolicy.signatureUrl(url)] = { Response(signature) }
    }

    private fun transport(
        apk: ByteArray = UpdateFixtures.apk,
        checksum: ByteArray = UpdateFixtures.checksum,
        index: ByteArray = UpdateFixtures.index(checksumBytes = checksum),
    ): Transport = Transport().apply {
        serveIndex(index)
        routes[UpdateFixtures.release().checksums.url] = { Response(checksum) }
        routes[UpdateFixtures.release().apk.url] = { Response(apk) }
    }

    private fun engine(
        remote: Transport,
        identity: ApkIdentity = UpdateFixtures.candidate,
        directory: File = File(temporary.root, "updates"),
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    ) = UpdateEngine("1.2.0", directory, { UpdateFixtures.installed }, ApkInspector { identity }, remote, scope, UpdateFixtures.indexPublicKey)

    @Test fun initializationNeverRequestsNetwork() {
        val remote = transport()
        assertEquals("idle", engine(remote).state.value.status)
        assertTrue(remote.requests.isEmpty())
        assertFalse(File(temporary.root, "updates").exists())
    }

    @Test fun checkOnlyReadsSignedIndex() = runBlocking {
        val remote = transport()
        val engine = engine(remote)
        engine.check()!!.join()
        assertEquals(listOf(indexUrl, signatureUrl), remote.requests)
        assertEquals("available", engine.state.value.status)
        assertTrue(engine.state.value.canDownload)
        assertFalse(engine.state.value.canInstall)
        assertFalse(File(temporary.root, "updates").exists())
        assertTrue(remote.responses.all { (it as Response).closed })
    }

    @Test fun validArchiveIsReadyOnlyAfterEveryValidation() = runBlocking {
        val remote = transport()
        val engine = engine(remote)
        engine.check()!!.join()
        engine.download()!!.join()
        assertEquals("ready", engine.state.value.status)
        assertTrue(engine.state.value.canInstall)
        val update = engine.verifiedUpdate()!!
        assertTrue(update.file.readBytes().contentEquals(UpdateFixtures.apk))
        assertEquals(UpdateFixtures.APK_NAME, update.file.name)
        assertEquals(4, remote.requests.size)
        assertEquals(update, engine.verifyForInstall())
        assertTrue(remote.responses.all { (it as Response).closed })
        assertFalse(File(update.file.parentFile, "download.partial").exists())
    }

    @Test fun missingPlatformReleaseNeverDownloadsDesktopFile() = runBlocking {
        // 签名索引不可用时退回 GitHub 接口；该版本没有 Android 附件，只提示稍后再试。
        val remote = Transport().apply { routes[UpdatePolicy.LATEST_URL] = { Response(UpdateFixtures.metadata(assets = emptyList())) } }
        val engine = engine(remote)
        engine.check()!!.join()
        assertEquals("unavailable", engine.state.value.status)
        assertNull(engine.download())
    }

    @Test fun alreadyCurrentReleaseNeedsNoAndroidAssets() = runBlocking {
        val remote = transport(index = UpdateFixtures.index("1.2.0"))
        val engine = engine(remote)
        engine.check()!!.join()
        assertEquals("current", engine.state.value.status)
        assertNull(engine.download())
        assertEquals(2, remote.requests.size)
    }

    @Test fun unsignedGithubFallbackOnlyOffersReleasePage() = runBlocking {
        val remote = Transport().apply {
            routes[UpdatePolicy.LATEST_URL] = { Response(UpdateFixtures.metadata()) }
            routes[UpdateFixtures.release().checksums.url] = { Response(UpdateFixtures.checksum) }
            routes[UpdateFixtures.release().apk.url] = { Response(UpdateFixtures.apk) }
        }
        val engine = engine(remote)
        engine.check()!!.join()
        assertEquals("unavailable", engine.state.value.status)
        assertEquals(UpdateFixtures.VERSION, engine.state.value.availableVersion)
        assertFalse(engine.state.value.canDownload)
        assertTrue(engine.state.value.message.contains("发布页"))
        assertEquals("${UpdatePolicy.REPOSITORY}/releases/tag/v${UpdateFixtures.VERSION}", engine.releasePage())
        assertNull(engine.download())
        assertTrue(remote.requests.none { it.endsWith(".apk") || it.endsWith(UpdatePolicy.CHECKSUM_NAME) })
    }

    @Test fun tamperedIndexIsNeverInstallable() = runBlocking {
        val index = UpdateFixtures.index()
        val forged = UpdateFixtures.index(apkBytes = "attacker-apk".toByteArray())
        for (withLegacy in listOf(false, true)) {
            val remote = Transport().apply {
                serveIndex(forged, signature = UpdateFixtures.sign(index))
                if (withLegacy) routes[UpdatePolicy.LATEST_URL] = { Response(UpdateFixtures.metadata()) }
            }
            val engine = engine(remote, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO))
            engine.check()!!.join()
            assertFalse(engine.state.value.canDownload)
            assertNull(engine.download())
            if (withLegacy) {
                assertEquals("unavailable", engine.state.value.status)
            } else {
                assertEquals("error", engine.state.value.status)
                assertEquals("更新索引数字签名无效。", engine.state.value.message)
            }
        }
    }

    @Test fun indexFromAnotherKeyIsRejected() = runBlocking {
        val remote = transport()
        val engine = UpdateEngine("1.2.0", File(temporary.root, "updates"), { UpdateFixtures.installed },
            ApkInspector { UpdateFixtures.candidate }, remote, indexPublicKey = UpdateIndexPolicy.PUBLIC_KEY)
        engine.check()!!.join()
        assertEquals("error", engine.state.value.status)
        assertFalse(engine.state.value.canDownload)
    }

    @Test fun staleCachedIndexCannotHideKnownNewerVersion() = runBlocking {
        val remote = transport()
        val engine = engine(remote)
        engine.check()!!.join()
        assertEquals(UpdateFixtures.VERSION, engine.state.value.availableVersion)
        remote.serveIndex(UpdateFixtures.index("1.2.5"))
        engine.check()!!.join()
        assertEquals("error", engine.state.value.status)
        assertFalse(engine.state.value.canDownload)
    }

    @Test fun corruptApkIsRemovedAndRetryCanSucceed() = runBlocking {
        val remote = transport(apk = ByteArray(UpdateFixtures.apk.size) { 4 })
        val engine = engine(remote)
        engine.check()!!.join()
        engine.download()!!.join()
        assertEquals("error", engine.state.value.status)
        assertNull(engine.verifiedUpdate())
        assertTrue(engine.state.value.canDownload)
        assertTrue(File(temporary.root, "updates").walkTopDown().none { it.isFile })
        remote.routes[UpdateFixtures.release().apk.url] = { Response(UpdateFixtures.apk) }
        engine.download()!!.join()
        assertEquals("ready", engine.state.value.status)
    }

    @Test fun wrongApkLengthCannotBecomeReady() = runBlocking {
        for (bytes in listOf(UpdateFixtures.apk + byteArrayOf(1), UpdateFixtures.apk.dropLast(1).toByteArray())) {
            val remote = transport(apk = bytes)
            val engine = engine(remote)
            engine.check()!!.join()
            engine.download()!!.join()
            assertEquals("error", engine.state.value.status)
            assertNull(engine.verifiedUpdate())
            assertFalse(engine.state.value.canInstall)
        }
    }

    @Test fun streamingUnknownLengthStillEnforcesSize() = runBlocking {
        val remote = transport()
        remote.routes[UpdateFixtures.release().apk.url] = { Response(UpdateFixtures.apk + byteArrayOf(1), contentLength = null) }
        val engine = engine(remote)
        engine.check()!!.join()
        engine.download()!!.join()
        assertEquals("error", engine.state.value.status)
        assertNull(engine.verifiedUpdate())
        assertTrue(File(temporary.root, "updates").walkTopDown().none { it.isFile })
    }

    @Test fun truncatedUnknownLengthApkIsRejected() = runBlocking {
        val remote = transport()
        remote.routes[UpdateFixtures.release().apk.url] = { Response(byteArrayOf(1), contentLength = null) }
        val engine = engine(remote)
        engine.check()!!.join()
        engine.download()!!.join()
        assertEquals("error", engine.state.value.status)
        assertNull(engine.verifiedUpdate())
    }

    @Test fun checksumDigestMismatchNeverFetchesApk() = runBlocking {
        val remote = transport(checksum = ByteArray(UpdateFixtures.checksum.size) { 32 })
        val engine = engine(remote)
        engine.check()!!.join()
        engine.download()!!.join()
        assertEquals("error", engine.state.value.status)
        assertEquals(3, remote.requests.size)
        assertNull(engine.verifiedUpdate())
    }

    @Test fun contradictoryIndexAndChecksumHashesAreRejected() = runBlocking {
        val checksum = "${"b".repeat(64)}  ${UpdateFixtures.APK_NAME}\n".toByteArray()
        val remote = transport(checksum = checksum)
        val engine = engine(remote)
        engine.check()!!.join()
        engine.download()!!.join()
        assertEquals("error", engine.state.value.status)
        assertEquals(3, remote.requests.size)
    }

    @Test fun invalidPackageOrSignerDoesNotPublishArchive() = runBlocking {
        for (identity in listOf(UpdateFixtures.candidate.copy(packageName = "bad.package"), UpdateFixtures.candidate.copy(certificates = setOf("b".repeat(64))), UpdateFixtures.candidate.copy(versionCode = 1), UpdateFixtures.candidate.copy(versionName = "1.3.1"))) {
            val engine = engine(transport(), identity)
            engine.check()!!.join()
            engine.download()!!.join()
            assertEquals("error", engine.state.value.status)
            assertNull(engine.verifiedUpdate())
            assertTrue(File(temporary.root, "updates").walkTopDown().none { it.isFile })
        }
    }

    @Test fun parserExceptionFailsClosedAndDeletesPartial() = runBlocking {
        val remote = transport()
        val engine = UpdateEngine("1.2.0", File(temporary.root, "updates"), { UpdateFixtures.installed }, ApkInspector { throw IOException("parser failed") }, remote, indexPublicKey = UpdateFixtures.indexPublicKey)
        engine.check()!!.join()
        engine.download()!!.join()
        assertEquals("error", engine.state.value.status)
        assertNull(engine.verifiedUpdate())
        assertTrue(File(temporary.root, "updates").walkTopDown().none { it.isFile })
    }

    @Test fun alteredReadyFileFailsReverification() = runBlocking {
        val engine = engine(transport())
        engine.check()!!.join()
        engine.download()!!.join()
        val file = engine.verifiedUpdate()!!.file
        file.writeBytes(ByteArray(UpdateFixtures.apk.size) { 3 })
        var rejected = false
        try { engine.verifyForInstall() } catch (_: UpdateFailure) { rejected = true }
        assertTrue(rejected)
    }

    @Test fun filesystemFailureNeverClaimsReady() = runBlocking {
        val blocked = File(temporary.root, "not-a-directory").also { it.writeText("keep") }
        val engine = engine(transport(), directory = blocked)
        engine.check()!!.join()
        engine.download()!!.join()
        assertEquals("error", engine.state.value.status)
        assertEquals("keep", blocked.readText())
        assertNull(engine.verifiedUpdate())
    }

    @Test fun cancelClosesOwnResponseAndAllowsFreshCheck() = runBlocking {
        val entered = CountDownLatch(1)
        val cancelled = CountDownLatch(1)
        val slow = object : InputStream() {
            override fun read(): Int {
                entered.countDown()
                if (!cancelled.await(5, TimeUnit.SECONDS)) throw IOException("fixture timeout")
                throw IOException("cancelled")
            }
            override fun close() { cancelled.countDown() }
        }
        val response = Response(byteArrayOf(), contentLength = null, input = slow)
        val remote = transport().apply { routes[indexUrl] = { response } }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val engine = engine(remote, scope = scope)
            val job = engine.check()!!
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            assertNull(engine.check())
            engine.cancel()
            withTimeout(5_000) { job.join() }
            assertTrue(response.cancelled)
            assertEquals("idle", engine.state.value.status)
            remote.serveIndex()
            engine.check()!!.join()
            assertEquals("available", engine.state.value.status)
        } finally { scope.cancel() }
    }

    @Test fun cancelDuringDownloadRemovesOnlyOwnPartial() = runBlocking {
        val entered = CountDownLatch(1)
        val released = CountDownLatch(1)
        val slow = object : InputStream() {
            override fun read(): Int {
                entered.countDown()
                released.await(5, TimeUnit.SECONDS)
                throw IOException("cancelled")
            }
            override fun close() { released.countDown() }
        }
        val remote = transport()
        remote.routes[UpdateFixtures.release().apk.url] = { Response(byteArrayOf(), contentLength = null, input = slow) }
        val root = File(temporary.root, "updates").also { it.mkdir() }
        val preserved = File(root, "unrelated.txt").also { it.writeText("preserve") }
        val engine = engine(remote)
        engine.check()!!.join()
        val job = engine.download()!!
        assertTrue(entered.await(5, TimeUnit.SECONDS))
        engine.cancel()
        withTimeout(5_000) { job.join() }
        assertEquals("available", engine.state.value.status)
        assertNull(engine.verifiedUpdate())
        assertEquals(listOf(preserved), root.walkTopDown().filter { it.isFile }.toList())
    }

    @Test fun backgroundCancellationDoesNotChangeInstallationState() {
        val engine = engine(transport())
        engine.updateInstallState { it.copy(status = "installing", needsUserConfirmation = true) }
        engine.cancel()
        assertEquals("installing", engine.state.value.status)
        assertTrue(engine.state.value.needsUserConfirmation)
    }

    @Test fun downloadRequiresExplicitPriorCheck() {
        val remote = transport()
        assertNull(engine(remote).download())
        assertTrue(remote.requests.isEmpty())
    }

    @Test fun nextCheckDiscardsOnlyOwnedVerifiedArchive() = runBlocking {
        val remote = transport()
        val engine = engine(remote)
        engine.check()!!.join()
        engine.download()!!.join()
        val previous = engine.verifiedUpdate()!!.file
        assertNotNull(engine.releasePage())
        engine.check()!!.join()
        assertFalse(previous.exists())
        assertNull(engine.verifiedUpdate())
        assertEquals("available", engine.state.value.status)
    }

    @Test fun sessionCopyValidatesActualWrittenBytes() = runBlocking {
        val output = ByteArrayOutputStream()
        copyVerifiedArchive(ByteArrayInputStream(UpdateFixtures.apk), output, UpdateFixtures.apk.size.toLong(), UpdatePolicy.sha256(UpdateFixtures.apk))
        assertTrue(output.toByteArray().contentEquals(UpdateFixtures.apk))
    }

    @Test fun sessionCopyRejectsSameLengthChangedFileAndWrongSize() = runBlocking {
        for (bytes in listOf(ByteArray(UpdateFixtures.apk.size) { 2 }, UpdateFixtures.apk + byteArrayOf(1), byteArrayOf(1))) {
            var rejected = false
            try {
                copyVerifiedArchive(ByteArrayInputStream(bytes), ByteArrayOutputStream(), UpdateFixtures.apk.size.toLong(), UpdatePolicy.sha256(UpdateFixtures.apk))
            } catch (_: UpdateFailure) { rejected = true }
            assertTrue(rejected)
        }
    }

    @Test fun directFailureFallsBackToMirrorRouteForCheckAndDownload() = runBlocking {
        val release = UpdateFixtures.release()
        val remote = Transport().apply {
            serveIndex(url = "${UpdatePolicy.GH_PROXY.prefix}${UpdateIndexPolicy.RAW_URL}")
            routes["${UpdatePolicy.GH_FAST.prefix}${release.checksums.url}"] = { Response(UpdateFixtures.checksum) }
            routes["${UpdatePolicy.GH_FAST.prefix}${release.apk.url}"] = { Response(UpdateFixtures.apk) }
        }
        val engine = engine(remote)
        engine.check()!!.join()
        assertEquals("available", engine.state.value.status)
        assertEquals(UpdatePolicy.GH_PROXY.label, engine.state.value.activeRouteLabel)
        engine.download()!!.join()
        assertEquals("ready", engine.state.value.status)
        assertEquals(UpdatePolicy.GH_FAST.label, engine.state.value.activeRouteLabel)
        assertTrue(engine.verifiedUpdate()!!.file.readBytes().contentEquals(UpdateFixtures.apk))
    }

    @Test fun interruptedApkDownloadResumesViaRangeOnFallbackMirror() = runBlocking {
        val release = UpdateFixtures.release()
        val apkBytes = UpdateFixtures.apk
        val split = apkBytes.size / 2
        val brokenFirstStream = object : InputStream() {
            var index = 0
            override fun read(): Int {
                if (index < split) return apkBytes[index++].toInt() and 0xFF
                throw IOException("simulated mid-stream disconnect")
            }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (index >= split) throw IOException("simulated mid-stream disconnect")
                val count = minOf(len, split - index)
                System.arraycopy(apkBytes, index, b, off, count)
                index += count
                return count
            }
        }
        val mirrorApkUrl = "${UpdatePolicy.GH_FAST.prefix}${release.apk.url}"
        val remote = Transport().apply {
            serveIndex()
            routes[release.checksums.url] = { Response(UpdateFixtures.checksum) }
            routes[release.apk.url] = {
                Response(apkBytes, contentLength = apkBytes.size.toLong(), input = brokenFirstStream)
            }
            rangeRoutes[mirrorApkUrl] = { offset ->
                val remaining = apkBytes.copyOfRange(offset.toInt(), apkBytes.size)
                Response(remaining, contentLength = remaining.size.toLong(), resumedFromOffset = offset > 0L)
            }
        }
        val engine = engine(remote)
        engine.check()!!.join()
        engine.download()!!.join()
        assertEquals("ready", engine.state.value.status)
        assertEquals(UpdatePolicy.GH_FAST.label, engine.state.value.activeRouteLabel)
        assertTrue(remote.rangeOffsets.any { it.first == mirrorApkUrl && it.second == split.toLong() })
        assertTrue(engine.verifiedUpdate()!!.file.readBytes().contentEquals(apkBytes))
    }
}
