package com.dasisiheung.android.core.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.AccessDeniedException
import java.nio.file.Path
import javax.crypto.KeyGenerator

/** The cipher and file handling, with a plain JVM key standing in for the Android Keystore key. */
class EncryptedFileSessionStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val key = aesKey()
    private fun aesKey() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private fun file() = File(folder.root, "session.bin")
    private fun store() = EncryptedFileSessionStore(file()) { key }
    private val tokens = SessionTokens("Bearer", "secret-access", "secret-refresh", 7, "PROVIDER")

    @Test fun restartReadsTheSameSession() = runTest {
        store().replace(tokens)
        val read = store().read()!! // a new instance, as after a process restart
        assertEquals("secret-access", read.accessToken); assertEquals("secret-refresh", read.refreshToken)
        assertEquals("Bearer", read.tokenType); assertEquals(7L, read.memberId); assertEquals("PROVIDER", read.role)
    }
    @Test fun noPlaintextOnDiskOrInToString() = runTest {
        store().replace(tokens)
        val raw = String(file().readBytes(), Charsets.ISO_8859_1)
        for (secret in listOf("secret-access", "secret-refresh", "PROVIDER")) assertFalse(secret, raw.contains(secret))
        assertEquals(listOf("session.bin"), folder.root.list()!!.toList()) // no temp file left behind
        assertFalse(tokens.toString().contains("secret"))
    }
    @Test fun missingFileIsNoSession() = runTest { assertNull(store().read()) }
    @Test fun replaceOverwritesAndNullDeletes() = runTest {
        store().replace(tokens); store().replace(SessionTokens("Bearer", "a2", "r2", 7, "PROVIDER"))
        assertEquals("r2", store().read()?.refreshToken)
        store().replace(null); assertFalse(file().exists()); assertNull(store().read())
        store().replace(null) // already empty: still fine
    }
    @Test fun unreadableFileIsDiscardedAsNoSession() = runTest {
        val cases = listOf<(ByteArray) -> ByteArray>(
            { b -> b.also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() } }, // tampered tag
            { b -> b.copyOf(5) }, // shorter than the IV
            { _ -> ByteArray(0) },
        )
        for (corrupt in cases) {
            store().replace(tokens)
            file().writeBytes(corrupt(file().readBytes()))
            assertNull(store().read()); assertFalse(file().exists())
        }
    }
    @Test fun lostKeyIsDiscardedAsNoSession() = runTest {
        store().replace(tokens)
        val other = aesKey()
        assertNull(EncryptedFileSessionStore(file()) { other }.read()); assertFalse(file().exists())
    }
    @Test fun transientKeystoreFailureKeepsTheFile() = runTest {
        store().replace(tokens)
        val before = file().readBytes()
        for (failure in listOf<Exception>(java.security.ProviderException("keystore busy"), java.security.UnrecoverableKeyException("locked"))) {
            val flaky = EncryptedFileSessionStore(file()) { throw failure }
            assertThrows(failure.javaClass) { kotlinx.coroutines.runBlocking { flaky.read() } }
            assertArrayEquals(before, file().readBytes())
        }
        assertEquals("secret-refresh", store().read()?.refreshToken) // the key came back
    }
    @Test fun failedDeleteWhileDiscardingStillReadsAsNoSession() = runTest {
        store().replace(tokens)
        file().writeBytes(ByteArray(5))
        var deleteAttempted = false
        val undeletableFile = object : File(file().path) {
            override fun toPath(): Path {
                deleteAttempted = true
                throw AccessDeniedException(path)
            }
        }
        assertNull(EncryptedFileSessionStore(undeletableFile) { key }.read())
        assertTrue(deleteAttempted)
        assertTrue(file().exists())
    }
    @Test fun failedWriteKeepsThePreviousSession() = runTest {
        store().replace(tokens)
        val failing = EncryptedFileSessionStore(file()) { throw java.security.GeneralSecurityException("keystore") }
        assertThrows(java.security.GeneralSecurityException::class.java) { kotlinx.coroutines.runBlocking { failing.replace(SessionTokens("Bearer", "x", "y")) } }
        assertEquals("secret-refresh", store().read()?.refreshToken)
    }
}
