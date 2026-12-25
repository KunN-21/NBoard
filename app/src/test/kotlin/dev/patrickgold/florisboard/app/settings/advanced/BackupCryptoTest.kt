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

import java.io.File
import java.security.GeneralSecurityException
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupCryptoTest {
    private val dir = kotlin.io.path.createTempDirectory().toFile()
    private val plain = File(dir, "plain")
    private val encrypted = File(dir, "encrypted")
    private val decrypted = File(dir, "decrypted")

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun roundTripsFilesAroundTheChunkSize() {
        for (size in listOf(0, 10, BackupCrypto.CHUNK_SIZE, BackupCrypto.CHUNK_SIZE + 1)) {
            plain.writeBytes(Random(size).nextBytes(size))
            BackupCrypto.encrypt(plain, encrypted, "mật khẩu")
            assertFalse(BackupCrypto.isEncrypted(plain))
            assertTrue(BackupCrypto.isEncrypted(encrypted))
            BackupCrypto.decrypt(encrypted, decrypted, "mật khẩu")
            assertContentEquals(plain.readBytes(), decrypted.readBytes())
        }
    }

    @Test
    fun rejectsWrongPasswordAndDamagedFiles() {
        plain.writeBytes(Random(1).nextBytes(BackupCrypto.CHUNK_SIZE + 10))
        BackupCrypto.encrypt(plain, encrypted, "right")
        assertFailsWith<GeneralSecurityException> { BackupCrypto.decrypt(encrypted, decrypted, "wrong") }

        val bytes = encrypted.readBytes()
        val lastChunk = 10 + 16
        for (damaged in listOf(
            bytes.copyOf().also { it[bytes.size / 2] = (it[bytes.size / 2] + 1).toByte() },
            // Cut exactly between two chunks, and in the middle of one.
            bytes.copyOf(bytes.size - lastChunk),
            bytes.copyOf(bytes.size - 5),
            bytes + 0,
        )) {
            encrypted.writeBytes(damaged)
            assertFailsWith<GeneralSecurityException> { BackupCrypto.decrypt(encrypted, decrypted, "right") }
        }
    }
}
