package com.hengji.data

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.algorithms.AES
import kotlin.io.encoding.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val AES_GCM_NONCE_BYTES = 12
private const val AES_GCM_TAG_BYTES = 16
internal const val AES_256_KEY_BYTES = 32
private const val LEGACY_PROTECTED_LEDGER_FORMAT_VERSION = 1
private const val PROTECTED_LEDGER_FORMAT_VERSION = 2
private const val MAX_PROTECTED_LEDGER_BYTES = 36 * 1024 * 1024

open class StorageProtectionException(
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)

/** Platform implementation should source key material from Keychain, Keystore, or Credential Locker. */
interface DatabaseKeyProvider {
    suspend fun loadKey(alias: String): DatabaseKeyMaterial?
}

interface ProvisioningDatabaseKeyProvider : DatabaseKeyProvider {
    suspend fun loadOrCreateKey(alias: String): DatabaseKeyMaterial
}

class DatabaseKeyMaterial(bytes: ByteArray) {
    private val material = bytes.copyOf()
    private var destroyed = false

    init {
        require(bytes.size == AES_256_KEY_BYTES) { "Database key must contain exactly 256 bits" }
    }

    fun copyBytes(): ByteArray {
        check(!destroyed) { "Database key material was destroyed" }
        return material.copyOf()
    }

    fun destroy() {
        material.fill(0)
        destroyed = true
    }
}

internal fun fitsUtf8ByteLimit(text: CharSequence, maxBytes: Int): Boolean {
    if (text.length > maxBytes) return false
    // Every UTF-16 code unit encodes to at most 3 UTF-8 bytes (surrogate pairs take 4 bytes for 2 units = 2/unit).
    if (text.length <= maxBytes / 3) return true
    return utf8ByteLength(text) <= maxBytes
}

internal fun utf8ByteLength(text: CharSequence): Int {
    var bytes = 0
    var index = 0
    val length = text.length
    while (index < length) {
        val code = text[index].code
        bytes += when {
            code < 0x80 -> 1
            code < 0x800 -> 2
            code in 0xD800..0xDBFF && index + 1 < length && text[index + 1].code in 0xDC00..0xDFFF -> {
                index += 1
                4
            }
            else -> 3
        }
        index += 1
    }
    return bytes
}

internal fun requireValidDatabaseKeyAlias(alias: String) {
    require(DATABASE_KEY_ALIAS.matches(alias)) {
        "Database key alias must be 1-64 lowercase ASCII letters, digits, dots, underscores, or hyphens"
    }
}

private val DATABASE_KEY_ALIAS = Regex("[a-z0-9][a-z0-9._-]{0,63}")

data class CipherPayload(
    val algorithmId: String,
    val nonce: ByteArray,
    val ciphertext: ByteArray,
) {
    init {
        require(algorithmId.isNotBlank())
        require(nonce.isNotEmpty() && ciphertext.isNotEmpty())
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CipherPayload) return false
        return algorithmId == other.algorithmId &&
            nonce.contentEquals(other.nonce) &&
            ciphertext.contentEquals(other.ciphertext)
    }

    override fun hashCode(): Int {
        var result = algorithmId.hashCode()
        result = 31 * result + nonce.contentHashCode()
        result = 31 * result + ciphertext.contentHashCode()
        return result
    }
}

interface PayloadCipher {
    val algorithmId: String
    val providesAuthenticatedEncryption: Boolean
    suspend fun encrypt(plaintext: ByteArray, associatedData: ByteArray, key: ByteArray): CipherPayload
    suspend fun decrypt(payload: CipherPayload, associatedData: ByteArray, key: ByteArray): ByteArray
}

/**
 * Portable AES-256-GCM backed by platform cryptography providers (JCA on JVM/Android and CryptoKit on Apple).
 * The provider emits [nonce | ciphertext | tag]; the protocol stores the nonce separately for explicit validation.
 */
class Aes256GcmPayloadCipher(
    private val provider: CryptographyProvider = CryptographyProvider.Default,
) : PayloadCipher {
    override val algorithmId: String = ALGORITHM_ID
    override val providesAuthenticatedEncryption: Boolean = true

    override suspend fun encrypt(
        plaintext: ByteArray,
        associatedData: ByteArray,
        key: ByteArray,
    ): CipherPayload {
        requireKey(key)
        val cipher = provider.get(AES.GCM)
            .keyDecoder()
            .decodeFromByteArray(AES.Key.Format.RAW, key)
            .cipher()
        val combined = cipher.encrypt(plaintext, associatedData)
        try {
            check(combined.size >= AES_GCM_NONCE_BYTES + AES_GCM_TAG_BYTES) {
                "AES-GCM provider returned a truncated payload"
            }
            return CipherPayload(
                algorithmId = algorithmId,
                nonce = combined.copyOfRange(0, AES_GCM_NONCE_BYTES),
                ciphertext = combined.copyOfRange(AES_GCM_NONCE_BYTES, combined.size),
            )
        } finally {
            combined.fill(0)
        }
    }

    override suspend fun decrypt(
        payload: CipherPayload,
        associatedData: ByteArray,
        key: ByteArray,
    ): ByteArray {
        requireKey(key)
        require(payload.algorithmId == algorithmId) { "Unsupported encrypted payload algorithm" }
        require(payload.nonce.size == AES_GCM_NONCE_BYTES) { "AES-GCM nonce must contain 96 bits" }
        require(payload.ciphertext.size >= AES_GCM_TAG_BYTES) { "AES-GCM ciphertext is truncated" }
        val combined = payload.nonce + payload.ciphertext
        return try {
            provider.get(AES.GCM)
                .keyDecoder()
                .decodeFromByteArray(AES.Key.Format.RAW, key)
                .cipher()
                .decrypt(combined, associatedData)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw StorageProtectionException("Encrypted ledger authentication failed", error)
        } finally {
            combined.fill(0)
        }
    }

    private fun requireKey(key: ByteArray) {
        require(key.size == AES_256_KEY_BYTES) { "AES-256-GCM requires exactly 256 bits of key material" }
    }

    companion object {
        const val ALGORITHM_ID: String = "AES-256-GCM-HENGJI-1"
    }
}

@Serializable
private data class ProtectedLedgerEnvelope(
    val formatVersion: Int,
    val algorithmId: String,
    val nonceBase64: String,
    val ciphertextBase64: String,
    val keyAlias: String? = null,
    val payloadSchemaVersion: Int? = null,
)

internal data class DecodedProtectedLedgerEnvelope(
    val payload: CipherPayload,
    val activeKeyAlias: String,
    val payloadSchemaVersion: Int?,
)

object ProtectedLedgerEnvelopeCodec {
    private val json = Json {
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = false
    }

    fun encode(
        payload: CipherPayload,
        keyAlias: String? = null,
        payloadSchemaVersion: Int? = null,
    ): String {
        require(payload.algorithmId == Aes256GcmPayloadCipher.ALGORITHM_ID) {
            "Unsupported encrypted payload algorithm"
        }
        require(payload.nonce.size == AES_GCM_NONCE_BYTES) { "AES-GCM nonce must contain 96 bits" }
        require(payload.ciphertext.size >= AES_GCM_TAG_BYTES) { "AES-GCM ciphertext is truncated" }
        keyAlias?.let(::requireValidDatabaseKeyAlias)
        payloadSchemaVersion?.let {
            require(it in 1..LEDGER_EXPORT_SCHEMA_VERSION) { "Unsupported ledger payload schema version" }
        }
        return json.encodeToString(
            ProtectedLedgerEnvelope(
                formatVersion = if (keyAlias == null) {
                    LEGACY_PROTECTED_LEDGER_FORMAT_VERSION
                } else {
                    PROTECTED_LEDGER_FORMAT_VERSION
                },
                algorithmId = payload.algorithmId,
                nonceBase64 = Base64.encode(payload.nonce),
                ciphertextBase64 = Base64.encode(payload.ciphertext),
                keyAlias = keyAlias,
                payloadSchemaVersion = payloadSchemaVersion,
            ),
        ).also {
            require(fitsUtf8ByteLimit(it, MAX_PROTECTED_LEDGER_BYTES)) {
                "Encrypted ledger exceeds the protected payload limit"
            }
        }
    }

    fun decode(envelope: String): CipherPayload = decodeEnvelope(envelope).payload

    fun activeKeyAlias(envelope: String, legacyFallbackAlias: String): String {
        requireValidDatabaseKeyAlias(legacyFallbackAlias)
        val decoded = decodeEnvelopeHeader(envelope)
        return decoded.keyAlias ?: legacyFallbackAlias
    }

    internal fun decodeWithMetadata(envelope: String, legacyFallbackAlias: String): DecodedProtectedLedgerEnvelope {
        requireValidDatabaseKeyAlias(legacyFallbackAlias)
        val decoded = decodeEnvelopeHeader(envelope)
        return DecodedProtectedLedgerEnvelope(
            payload = decoded.toCipherPayload(),
            activeKeyAlias = decoded.keyAlias ?: legacyFallbackAlias,
            payloadSchemaVersion = decoded.payloadSchemaVersion,
        )
    }

    private fun decodeEnvelope(envelope: String): CipherPayloadResult {
        val decoded = decodeEnvelopeHeader(envelope)
        return CipherPayloadResult(decoded.toCipherPayload())
    }

    private class CipherPayloadResult(val payload: CipherPayload)

    private fun decodeEnvelopeHeader(envelope: String): ProtectedLedgerEnvelope {
        require(fitsUtf8ByteLimit(envelope, MAX_PROTECTED_LEDGER_BYTES)) {
            "Encrypted ledger exceeds the protected payload limit"
        }
        val decoded = json.decodeFromString<ProtectedLedgerEnvelope>(envelope)
        require(
            decoded.formatVersion == LEGACY_PROTECTED_LEDGER_FORMAT_VERSION ||
                decoded.formatVersion == PROTECTED_LEDGER_FORMAT_VERSION,
        ) {
            "Unsupported encrypted ledger format version"
        }
        require(
            (decoded.formatVersion == LEGACY_PROTECTED_LEDGER_FORMAT_VERSION && decoded.keyAlias == null) ||
                (decoded.formatVersion == PROTECTED_LEDGER_FORMAT_VERSION && decoded.keyAlias != null),
        ) { "Encrypted ledger key metadata does not match its format version" }
        decoded.keyAlias?.let(::requireValidDatabaseKeyAlias)
        decoded.payloadSchemaVersion?.let {
            require(it in 1..LEDGER_EXPORT_SCHEMA_VERSION) { "Unsupported ledger payload schema version" }
        }
        return decoded
    }

    private fun ProtectedLedgerEnvelope.toCipherPayload(): CipherPayload {
        require(algorithmId == Aes256GcmPayloadCipher.ALGORITHM_ID) {
            "Unsupported encrypted payload algorithm"
        }
        require(nonceBase64.length <= 32) { "Encrypted ledger nonce is malformed" }
        require(ciphertextBase64.length <= MAX_PROTECTED_LEDGER_BYTES) {
            "Encrypted ledger ciphertext exceeds the protected payload limit"
        }
        val nonce = Base64.decode(nonceBase64)
        val ciphertext = Base64.decode(ciphertextBase64)
        require(nonce.size == AES_GCM_NONCE_BYTES) { "AES-GCM nonce must contain 96 bits" }
        require(ciphertext.size >= AES_GCM_TAG_BYTES) { "AES-GCM ciphertext is truncated" }
        return CipherPayload(algorithmId, nonce, ciphertext)
    }
}

/**
 * Encryption boundary for portable backups or an encrypted snapshot adapter.
 * Missing keys and unauthenticated algorithms fail closed; plaintext fallback is intentionally absent.
 */
class ProtectedLedgerPayloadCodec(
    private val keyAlias: String,
    private val keyProvider: DatabaseKeyProvider,
    private val cipher: PayloadCipher,
) {
    init {
        require(keyAlias.isNotBlank())
        require(cipher.algorithmId.isNotBlank())
        require(cipher.providesAuthenticatedEncryption) { "Payload cipher must provide authenticated encryption" }
    }

    suspend fun export(snapshot: LedgerSnapshot): CipherPayload = withKey { key ->
        val plaintext = LedgerJsonCodec.exportCompact(snapshot).encodeToByteArray()
        try {
            cipher.encrypt(
                plaintext = plaintext,
                associatedData = associatedData(LEDGER_EXPORT_SCHEMA_VERSION),
                key = key,
            ).also { payload ->
                require(payload.algorithmId == cipher.algorithmId) { "Cipher returned an unexpected algorithm id" }
            }
        } finally {
            plaintext.fill(0)
        }
    }

    suspend fun restore(payload: CipherPayload): LedgerSnapshot =
        restore(payload, schemaVersion = LEDGER_EXPORT_SCHEMA_VERSION)

    private suspend fun restore(payload: CipherPayload, schemaVersion: Int): LedgerSnapshot {
        require(payload.algorithmId == cipher.algorithmId) { "Encrypted payload algorithm does not match configured cipher" }
        return withKey { key ->
            val plaintext = cipher.decrypt(payload, associatedData(schemaVersion), key)
            try {
                LedgerJsonCodec.restore(plaintext.decodeToString(throwOnInvalidSequence = true))
            } finally {
                plaintext.fill(0)
            }
        }
    }

    suspend fun exportEnvelope(snapshot: LedgerSnapshot): String =
        ProtectedLedgerEnvelopeCodec.encode(
            payload = export(snapshot),
            keyAlias = keyAlias,
            payloadSchemaVersion = LEDGER_EXPORT_SCHEMA_VERSION,
        )

    suspend fun restoreEnvelope(envelope: String): LedgerSnapshot {
        val decoded = ProtectedLedgerEnvelopeCodec.decodeWithMetadata(envelope, keyAlias)
        require(decoded.activeKeyAlias == keyAlias) {
            "Encrypted ledger key alias does not match the configured key"
        }
        return restore(decoded.payload, schemaVersion = decoded.payloadSchemaVersion ?: LEDGER_EXPORT_SCHEMA_VERSION)
    }

    private suspend fun <T> withKey(block: suspend (ByteArray) -> T): T {
        val material = keyProvider.loadKey(keyAlias)
            ?: throw StorageProtectionException("Database key '$keyAlias' is unavailable; plaintext fallback is forbidden")
        val key = material.copyBytes()
        return try {
            block(key)
        } finally {
            key.fill(0)
            material.destroy()
        }
    }

    private fun associatedData(schemaVersion: Int): ByteArray =
        (
            "hengji|protected-ledger|format=$LEGACY_PROTECTED_LEDGER_FORMAT_VERSION|" +
                "schema=$schemaVersion|key=$keyAlias|algorithm=${cipher.algorithmId}"
        ).encodeToByteArray()
}
