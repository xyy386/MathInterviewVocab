package com.xingyiyao.mathinterviewvocab.updates

import java.io.File
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateIndexTest {
    private val root = System.getProperty("math.repositoryRoot")?.let(::File)
        ?: generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .first { File(it, "Tests/Fixtures/update-index-vectors.json").isFile }

    /** 三端共享向量（docs/UPDATE-INDEX.md）：只接受 android-universal 且签名有效的索引。 */
    @Test fun sharedVectorsAcceptOnlyValidAndroidIndexes() {
        val fixture = Json.parseToJsonElement(File(root, "Tests/Fixtures/update-index-vectors.json").readText()).jsonObject
        val key = fixture.getValue("publicKey").jsonObject.getValue("raw").jsonPrimitive.content
        val vectors = fixture.getValue("vectors").jsonArray.map { it.jsonObject }
        assertTrue(vectors.size >= 30)
        for (vector in vectors) {
            val name = vector.getValue("name").jsonPrimitive.content
            val bytes = Base64.getDecoder().decode(vector.getValue("index").jsonPrimitive.content)
            val signature = vector.getValue("signature").jsonPrimitive.content.toByteArray()
            val accept = vector.getValue("platform").jsonPrimitive.content == UpdateIndexPolicy.PLATFORM &&
                vector.getValue("expect").jsonPrimitive.content == "valid"
            if (accept) {
                assertEquals(name, fixture.getValue("version").jsonPrimitive.content, UpdateIndexPolicy.verify(bytes, signature, key).version.toString())
            } else {
                assertThrows(name, UpdateFailure::class.java) { UpdateIndexPolicy.verify(bytes, signature, key) }
            }
        }
    }

    @Test fun productionKeyIsARawEd25519PublicKey() {
        assertEquals(32, Base64.getDecoder().decode(UpdateIndexPolicy.PUBLIC_KEY).size)
        // 用测试密钥签名的索引不能通过正式公钥。
        val index = UpdateFixtures.index()
        assertThrows(UpdateFailure::class.java) { UpdateIndexPolicy.verify(index, UpdateFixtures.sign(index)) }
    }

    @Test fun verifiedIndexDerivesOfficialUrlsAndDigests() {
        val index = UpdateFixtures.index()
        val parsed = UpdateIndexPolicy.verify(index, UpdateFixtures.sign(index), UpdateFixtures.indexPublicKey)
        val release = (UpdateIndexPolicy.releaseCheck(parsed, "1.2.0") as ReleaseCheck.Available).release
        assertEquals(UpdateFixtures.release().apk.url, release.apk.url)
        assertEquals(UpdateFixtures.release().checksums.url, release.checksums.url)
        assertEquals(UpdatePolicy.sha256(UpdateFixtures.apk), release.apk.digest)
        assertEquals(UpdatePolicy.sha256(UpdateFixtures.checksum), release.checksums.digest)
        assertEquals("${UpdatePolicy.REPOSITORY}/releases/tag/v${UpdateFixtures.VERSION}", release.pageUrl)
        assertEquals(ReleaseCheck.Current, UpdateIndexPolicy.releaseCheck(parsed, UpdateFixtures.VERSION))
        assertEquals(ReleaseCheck.Current, UpdateIndexPolicy.releaseCheck(parsed, "1.10.0"))
    }

    @Test fun signatureMayCarryTrailingNewlineButNothingElse() {
        val index = UpdateFixtures.index()
        val signature = UpdateFixtures.sign(index)
        UpdateIndexPolicy.verify(index, signature, UpdateFixtures.indexPublicKey)
        assertThrows(UpdateFailure::class.java) { UpdateIndexPolicy.verify(index, signature + "x".toByteArray(), UpdateFixtures.indexPublicKey) }
        assertThrows(UpdateFailure::class.java) { UpdateIndexPolicy.verify(index + " ".toByteArray(), signature, UpdateFixtures.indexPublicKey) }
        assertThrows(UpdateFailure::class.java) { UpdateIndexPolicy.verify(ByteArray(70_000), signature, UpdateFixtures.indexPublicKey) }
    }

    @Test fun everyIndexRouteIsTrustedForIndexAndSignature() {
        for (mode in listOf("auto", "mirror", "direct")) {
            val candidates = UpdateIndexPolicy.candidates(mode)
            assertTrue(candidates.isNotEmpty())
            for ((_, url) in candidates) {
                UpdatePolicy.checkedUrl(url)
                UpdatePolicy.checkedUrl(UpdateIndexPolicy.signatureUrl(url))
            }
        }
        assertEquals(listOf(UpdatePolicy.DIRECT.id), UpdateIndexPolicy.candidates("direct").map { it.first.id })
        assertEquals(UpdatePolicy.DIRECT.id, UpdateIndexPolicy.candidates("auto").first().first.id)
        assertEquals(UpdatePolicy.DIRECT.id, UpdateIndexPolicy.candidates("mirror").last().first.id)
    }
}
