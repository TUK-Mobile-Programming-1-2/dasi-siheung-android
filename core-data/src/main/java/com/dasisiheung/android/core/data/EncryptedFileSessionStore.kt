package com.dasisiheung.android.core.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileNotFoundException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256-GCM file: `[12-byte IV][ciphertext + tag]`. [file] belongs in noBackupFilesDir, because the Keystore key
 * never leaves the device and a restored copy could not be decrypted anyway. One instance per file (see [SessionRepository]).
 * A file that can never decrypt (bad tag, invalidated key, too short or undecodable content) is deleted and reads as
 * "no session": the user logs in again. Any other Keystore failure may be transient, so it propagates and the file stays.
 */
class EncryptedFileSessionStore(private val file: File, private val key: () -> SecretKey) : SessionStore {
    override suspend fun read(): SessionTokens? = withContext(Dispatchers.IO) {
        val bytes = try { file.readBytes() } catch (_: FileNotFoundException) { return@withContext null }
        if (bytes.size <= IV_BYTES) return@withContext discard()
        val plain = try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
        } catch (_: AEADBadTagException) { // tampered, truncated, or encrypted under a key that is gone
            return@withContext discard()
        } catch (_: KeyPermanentlyInvalidatedException) {
            return@withContext discard()
        } // any other Keystore/provider failure may be transient: it propagates and the file is kept
        try {
            Json.decodeFromString<SessionTokens>(plain.decodeToString())
        } catch (_: SerializationException) {
            discard()
        }
    }

    override suspend fun replace(tokens: SessionTokens?): Unit = withContext(Dispatchers.IO) {
        if (tokens == null) { Files.deleteIfExists(file.toPath()); return@withContext }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.iv + cipher.doFinal(Json.encodeToString(tokens).encodeToByteArray())
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.outputStream().use { it.write(encrypted); it.fd.sync() }
        Files.move(temp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }

    /** A failed delete must not turn "no session" into a crash; the next read discards it again. */
    private fun discard(): SessionTokens? { runCatching { Files.deleteIfExists(file.toPath()) }; return null }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}

/** Non-exportable AES key, created on first use. */
internal fun keystoreSessionKey(alias: String = "dasi_session_v1"): SecretKey {
    val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
        init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
    }.generateKey()
}
