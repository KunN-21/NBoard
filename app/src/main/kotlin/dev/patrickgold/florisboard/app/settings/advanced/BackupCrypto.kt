/*
 * Copyright (C) 2026 The NBoard Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.app.settings.advanced

import java.io.DataInputStream
import java.io.File
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-protected backups: [MAGIC], a random salt, then AES-GCM chunks, so a large file never has to fit into memory.
 * The nonce of each chunk holds its number and whether it is the last one, so chunks can't be moved or cut off.
 */
internal object BackupCrypto {
    const val CHUNK_SIZE = 64 * 1024
    private val MAGIC = "NBOARD1\n".toByteArray()
    private const val SALT_SIZE = 16
    private const val TAG_SIZE = 16
    private const val ITERATIONS = 600_000

    fun isEncrypted(file: File): Boolean {
        val start = ByteArray(MAGIC.size)
        return file.length() >= MAGIC.size && file.inputStream().use { DataInputStream(it).readFully(start) }
            .let { start.contentEquals(MAGIC) }
    }

    fun encrypt(src: File, dst: File, password: String) {
        val salt = ByteArray(SALT_SIZE).also { SecureRandom().nextBytes(it) }
        dst.outputStream().use { out ->
            out.write(MAGIC)
            out.write(salt)
            transform(Cipher.ENCRYPT_MODE, src, 0, CHUNK_SIZE, key(password, salt), out::write)
        }
    }

    /** @throws java.security.GeneralSecurityException if [password] is wrong or [src] is damaged. */
    fun decrypt(src: File, dst: File, password: String) {
        val salt = ByteArray(SALT_SIZE)
        src.inputStream().use { DataInputStream(it).run { readFully(ByteArray(MAGIC.size)); readFully(salt) } }
        try {
            dst.outputStream().use { out ->
                val header = MAGIC.size + SALT_SIZE
                transform(Cipher.DECRYPT_MODE, src, header, CHUNK_SIZE + TAG_SIZE, key(password, salt), out::write)
            }
        } catch (error: Throwable) {
            dst.delete()
            throw error
        }
    }

    private fun transform(mode: Int, src: File, skip: Int, chunkSize: Int, key: SecretKeySpec, write: (ByteArray) -> Unit) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        DataInputStream(src.inputStream().buffered()).use { input ->
            input.readFully(ByteArray(skip))
            var remaining = src.length() - skip
            var index = 0L
            do {
                val chunk = ByteArray(minOf(remaining, chunkSize.toLong()).toInt())
                input.readFully(chunk)
                remaining -= chunk.size
                // The key is new for every file, so counting is enough to never repeat a nonce.
                val nonce = ByteBuffer.allocate(12).putInt(if (remaining == 0L) 1 else 0).putLong(index++).array()
                cipher.init(mode, key, GCMParameterSpec(TAG_SIZE * 8, nonce))
                write(cipher.doFinal(chunk))
            } while (remaining > 0)
        }
    }

    private fun key(password: String, salt: ByteArray): SecretKeySpec {
        // Another keyboard may compose "ậ" differently.
        val chars = Normalizer.normalize(password, Normalizer.Form.NFC).toCharArray()
        val spec = PBEKeySpec(chars, salt, ITERATIONS, 256)
        return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }
}
