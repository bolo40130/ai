package com.personalassistant.ai

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PortableBackupCryptoTest {
    private val directory = Files.createTempDirectory("personal-ai-backup-test").toFile()

    @After
    fun tearDown() { directory.deleteRecursively() }

    @Test
    fun encryptsAndRestoresPortableArchive() {
        val original = ByteArray(2 * 1024 * 1024 + 71) { (it * 31).toByte() }
        val source = File(directory, "snapshot.zip").apply { writeBytes(original) }
        val encrypted = File(directory, "snapshot.paib")
        val restored = File(directory, "restored.zip")
        val password = "correct horse battery".toCharArray()

        PortableBackupCrypto.encryptFile(source, encrypted, password)
        assertTrue(encrypted.isFile)
        assertFalse(encrypted.readBytes().containsSequence(original.copyOfRange(0, 64)))
        PortableBackupCrypto.decryptFile(encrypted, restored, password)
        assertArrayEquals(original, restored.readBytes())
    }

    @Test
    fun rejectsWrongPasswordAndPreservesPreviousDestination() {
        val source = File(directory, "snapshot.zip").apply { writeText("private backup payload") }
        val encrypted = File(directory, "snapshot.paib")
        val destination = File(directory, "restored.zip").apply { writeText("keep old data") }
        PortableBackupCrypto.encryptFile(source, encrypted, "correct horse battery".toCharArray())

        try {
            PortableBackupCrypto.decryptFile(encrypted, destination, "wrong password value".toCharArray())
            throw AssertionError("Wrong password must fail GCM authentication")
        } catch (_: Exception) { /* Expected. */ }

        assertTrue(destination.readText() == "keep old data")
        assertFalse(File(directory, "restored.zip.tmp").exists())
    }

    @Test
    fun rejectsTamperedKdfHeaderAndPreservesDestination() {
        val source = File(directory, "snapshot.zip").apply { writeText("private backup payload") }
        val encrypted = File(directory, "snapshot.paib")
        val destination = File(directory, "restored.zip").apply { writeText("keep old data") }
        PortableBackupCrypto.encryptFile(source, encrypted, "correct horse battery".toCharArray())
        val bytes = encrypted.readBytes()
        bytes[6] = 0
        encrypted.writeBytes(bytes)

        try {
            PortableBackupCrypto.decryptFile(encrypted, destination, "correct horse battery".toCharArray())
            throw AssertionError("Invalid KDF parameters must be rejected")
        } catch (_: IllegalArgumentException) { /* Expected. */ }

        assertTrue(destination.readText() == "keep old data")
    }

    private fun ByteArray.containsSequence(sequence: ByteArray): Boolean =
        indices.any { start ->
            start + sequence.size <= size &&
                sequence.indices.all { offset -> this[start + offset] == sequence[offset] }
        }
}
