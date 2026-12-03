package fr.sonfire.downloader.storage

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import fr.sonfire.downloader.domain.InstagramCookies
import fr.sonfire.downloader.domain.SessionPlatform
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SessionInfo(val importedAt: Long, val expiresAt: Long?)

class InstagramSessionStore(private val context: Context, private val platform: SessionPlatform = SessionPlatform.INSTAGRAM) {
    private val encrypted = File(context.noBackupFilesDir, "${platform.storageId}-session.enc")
    private val alias = "sonfire-${platform.storageId}-session-v1"

    fun exists() = encrypted.exists()

    fun import(uri: Uri) = synchronized(lock) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= 512_000)
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: error("Lecture impossible")
        val validated = InstagramCookies.filter(bytes.toString(Charsets.UTF_8), platform = platform).toByteArray()
        bytes.fill(0)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val atomic = AtomicFile(encrypted)
        val stream = atomic.startWrite()
        try {
            stream.write(cipher.iv.size)
            stream.write(cipher.iv)
            stream.write(cipher.doFinal(validated))
            atomic.finishWrite(stream)
        } catch (failure: Exception) {
            atomic.failWrite(stream)
            throw failure
        } finally { validated.fill(0) }
    }

    fun clear() = synchronized(lock) { AtomicFile(encrypted).delete() }

    fun info(): SessionInfo? = synchronized(lock) {
        val bytes = decrypt() ?: return@synchronized null
        try {
            val expiry = bytes.toString(Charsets.UTF_8).lineSequence()
                .filter { !it.startsWith('#') || it.startsWith("#HttpOnly_") }
                .map { it.removePrefix("#HttpOnly_").split('\t') }
                .filter { it.size == 7 && it[5] in platform.sessionNames }
                .mapNotNull { it[4].toLongOrNull()?.takeIf { time -> time > 0 } }.minOrNull()
            SessionInfo(encrypted.lastModified(), expiry?.times(1000))
        } finally { bytes.fill(0) }
    }

    private fun decrypt(): ByteArray? {
        if (!exists()) return null
        val packed = AtomicFile(encrypted).readFully()
        val ivSize = packed.first().toInt()
        require(ivSize == 12 && packed.size > 29)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, packed.copyOfRange(1, 1 + ivSize)))
        return cipher.doFinal(packed.copyOfRange(1 + ivSize, packed.size))
    }

    /** yt-dlp nécessite un chemin : copie éphémère privée, effacée même en cas d'échec. */
    fun <T> withCookies(url: String, block: (File?) -> T): T {
        if (SessionPlatform.forUrl(url) != platform) return block(null)
        val plaintext = synchronized(lock) {
            decrypt()
        } ?: return block(null)
        val directory = File(context.noBackupFilesDir, "session-runtime").apply { mkdirs() }
        val temporary = File.createTempFile(platform.temporaryFilePrefix, ".txt", directory)
        try {
            temporary.writeBytes(plaintext)
            return block(temporary)
        } finally { plaintext.fill(0); temporary.delete() }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    companion object {
        private val lock = Any()
        fun <T> forUrl(context: Context, url: String, block: (File?) -> T): T {
            val platform = SessionPlatform.forUrl(url) ?: return block(null)
            return InstagramSessionStore(context, platform).withCookies(url, block)
        }
        fun cleanInterruptedCopies(context: Context) {
            File(context.noBackupFilesDir, "session-runtime").listFiles()?.filter { file ->
                file.isFile && SessionPlatform.entries.any {
                    file.name.startsWith(it.temporaryFilePrefix) || file.name.startsWith("${it.storageId}-")
                }
            }?.forEach { it.delete() }
        }
    }
}
