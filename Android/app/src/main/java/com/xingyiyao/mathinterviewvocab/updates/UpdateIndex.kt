package com.xingyiyao.mathinterviewvocab.updates

import com.google.crypto.tink.subtle.Ed25519Verify
import java.security.GeneralSecurityException
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

internal data class IndexAsset(val name: String, val bytes: Long, val sha256: String)

internal data class AndroidUpdateIndex(
    val version: StableVersion,
    val build: Long,
    val notes: String,
    val apk: IndexAsset,
    val checksums: IndexAsset,
)

/**
 * 三端统一的签名更新索引（schema 1，见 docs/UPDATE-INDEX.md）。
 * 先对原始字节验证 Ed25519 签名，再解释字段；下载地址只由固定仓库、版本号与白名单附件名推导，
 * 不信任索引或镜像给出的任何 URL。
 */
internal object UpdateIndexPolicy {
    const val PLATFORM = "android-universal"
    const val PATH = "updates/android/latest.json"
    const val RAW_URL = "https://raw.githubusercontent.com/xyy386/MathInterviewVocab/main/$PATH"
    const val JSDELIVR_CF_URL = "https://testingcf.jsdelivr.net/gh/xyy386/MathInterviewVocab@main/$PATH"
    const val JSDELIVR_FASTLY_URL = "https://fastly.jsdelivr.net/gh/xyy386/MathInterviewVocab@main/$PATH"
    const val MAX_INDEX = 64L * 1024
    const val MAX_SIGNATURE = 1024L
    const val MAX_NOTES = 8_000

    /** 仅公钥进入应用；私钥保存在仓库外（ReleaseKeys/DesktopUpdates/android-ed25519.private.pem）。 */
    const val PUBLIC_KEY = "arxG3FORj5tDBGvytesmaEjQBSlb8FAJ6iXQYYic6VQ="

    private val signaturePattern = Regex("[A-Za-z0-9+/]{86}==")
    private val shaPattern = Regex("[0-9a-f]{64}")
    private val buildPattern = Regex("[1-9][0-9]{0,17}")
    private val topLevelKeys = setOf("schema", "platform", "version", "build", "notes", "assets")
    private val assetKeys = setOf("name", "bytes", "sha256")

    fun apkName(version: StableVersion) = "MathInterviewVocab-Android-universal-v$version.apk"
    fun signatureUrl(indexUrl: String) = "$indexUrl.sig"

    /** 索引与签名同源获取；镜像只转发官方 raw 地址，jsDelivr 只读取仓库内的索引文件。 */
    fun candidates(routeMode: String): List<Pair<UpdateRoute, String>> {
        val direct = UpdatePolicy.DIRECT to RAW_URL
        val mirrors = listOf(
            UpdatePolicy.GH_PROXY to "${UpdatePolicy.GH_PROXY.prefix}$RAW_URL",
            UpdatePolicy.JSDELIVR_CF to JSDELIVR_CF_URL,
            UpdatePolicy.JSDELIVR_FASTLY to JSDELIVR_FASTLY_URL,
            UpdatePolicy.GH_FAST to "${UpdatePolicy.GH_FAST.prefix}$RAW_URL",
            UpdatePolicy.GH_PROXY_NET to "${UpdatePolicy.GH_PROXY_NET.prefix}$RAW_URL",
        )
        return when (UpdatePolicy.normalizeRouteMode(routeMode)) {
            "direct" -> listOf(direct)
            "mirror" -> mirrors + direct
            else -> listOf(direct) + mirrors
        }
    }

    fun verify(bytes: ByteArray, signature: ByteArray, publicKey: String = PUBLIC_KEY): AndroidUpdateIndex {
        if (bytes.size > MAX_INDEX || signature.size > MAX_SIGNATURE) throw UpdateFailure("更新索引超过允许大小。")
        val signatureText = UpdatePolicy.strictUtf8(signature).trim()
        if (!signaturePattern.matches(signatureText)) throw UpdateFailure("更新索引数字签名无效。")
        try {
            Ed25519Verify(Base64.getDecoder().decode(publicKey)).verify(Base64.getDecoder().decode(signatureText), bytes)
        } catch (_: GeneralSecurityException) {
            throw UpdateFailure("更新索引数字签名无效。")
        } catch (_: IllegalArgumentException) {
            throw UpdateFailure("更新索引数字签名无效。")
        }
        val root = try { Json.parseToJsonElement(UpdatePolicy.strictUtf8(bytes)) as? JsonObject } catch (_: Exception) { null }
            ?: throw UpdateFailure("更新索引格式无效。")
        if (root.keys != topLevelKeys || root.number("schema") != 1L || root.text("platform") != PLATFORM) {
            throw UpdateFailure("更新索引的平台或字段无效。")
        }
        val version = StableVersion.parse(root.text("version"))
        val buildText = root.text("build")
        if (!buildPattern.matches(buildText)) throw UpdateFailure("更新构建号无效。")
        val notes = root.text("notes")
        if (notes.length > MAX_NOTES) throw UpdateFailure("更新说明过长。")
        val assets = (root["assets"] as? JsonArray)?.map { it as? JsonObject ?: throw UpdateFailure("索引附件无效。") }
            ?: throw UpdateFailure("索引附件无效。")
        val limits = mapOf(apkName(version) to UpdatePolicy.MAX_APK, UpdatePolicy.CHECKSUM_NAME to UpdatePolicy.MAX_CHECKSUMS)
        val parsed = assets.map { entry ->
            if (entry.keys != assetKeys) throw UpdateFailure("索引附件无效。")
            val name = entry.text("name")
            val maximum = limits[name] ?: throw UpdateFailure("索引包含未允许的附件。")
            val size = entry.number("bytes")
            val sha = entry.text("sha256")
            if (size !in 1..maximum || !shaPattern.matches(sha)) throw UpdateFailure("索引附件无效。")
            IndexAsset(name, size, sha)
        }
        if (parsed.size != limits.size || parsed.map { it.name }.toSet() != limits.keys) throw UpdateFailure("索引附件缺失或重复。")
        return AndroidUpdateIndex(
            version = version,
            build = buildText.toLong(),
            notes = notes,
            apk = parsed.single { it.name == apkName(version) },
            checksums = parsed.single { it.name == UpdatePolicy.CHECKSUM_NAME },
        )
    }

    fun releaseCheck(index: AndroidUpdateIndex, currentVersion: String): ReleaseCheck {
        if (index.version <= StableVersion.parse(currentVersion)) return ReleaseCheck.Current
        val tag = "v${index.version}"
        fun asset(entry: IndexAsset) = ReleaseAsset(
            name = entry.name,
            url = "${UpdatePolicy.REPOSITORY}/releases/download/$tag/${entry.name}",
            bytes = entry.bytes,
            digest = entry.sha256,
        )
        return ReleaseCheck.Available(AndroidRelease(
            version = index.version,
            pageUrl = "${UpdatePolicy.REPOSITORY}/releases/tag/$tag",
            notes = index.notes,
            apk = asset(index.apk),
            checksums = asset(index.checksums),
        ))
    }

    private fun JsonObject.text(key: String): String =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: throw UpdateFailure("更新索引字段 $key 无效。")

    private fun JsonObject.number(key: String): Long =
        (this[key] as? JsonPrimitive)?.takeUnless { it.isString }?.longOrNull ?: throw UpdateFailure("更新索引字段 $key 无效。")
}
