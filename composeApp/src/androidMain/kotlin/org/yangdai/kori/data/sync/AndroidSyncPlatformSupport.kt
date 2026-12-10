package org.yangdai.kori.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.yangdai.kori.R
import org.yangdai.kori.presentation.component.main.card.clearNoteCardThumbnailCache
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AndroidSyncPlatformSupport(
    private val context: Context
) : SyncPlatformSupport {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "korinote_webdav_secret_v1"
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val ENC_PREFIX = "KS_V1:"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
    }

    override val defaultOneDriveClientId: String
        get() = runCatching {
            context.getString(R.string.onedrive_default_client_id).trim()
        }.getOrDefault("")

    override fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    override fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_PROVIDER
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    override fun encryptSecret(plain: String): String {
        if (plain.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            ENC_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrElse {
            // Fallback base64 only if Keystore is unavailable on a broken ROM
            "B64:" + Base64.encodeToString(plain.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }
    }

    override fun decryptSecret(cipherText: String): String {
        if (cipherText.isEmpty()) return ""
        return when {
            cipherText.startsWith(ENC_PREFIX) -> runCatching {
                val combined = Base64.decode(cipherText.removePrefix(ENC_PREFIX), Base64.NO_WRAP)
                if (combined.size <= GCM_IV_LENGTH) return@runCatching ""
                val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
                val encrypted = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
                val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
                String(cipher.doFinal(encrypted), Charsets.UTF_8)
            }.getOrDefault("")

            cipherText.startsWith("B64:") -> runCatching {
                String(Base64.decode(cipherText.removePrefix("B64:"), Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrDefault("")

            else -> cipherText
        }
    }

    override fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            hex.append(HEX_CHARS[v ushr 4])
            hex.append(HEX_CHARS[v and 0x0F])
        }
        return hex.toString()
    }

    private fun resolveSafeFile(relativePath: String): File? {
        val cleaned = relativePath.replace('\\', '/').trimStart('/')
        if (cleaned.isEmpty()) return null
        if (cleaned.split('/').any { it.isEmpty() || it == "." || it == ".." }) return null
        return runCatching {
            val rootCanonical = context.filesDir.canonicalPath
            val file = File(context.filesDir, cleaned)
            if (file.canonicalPath.startsWith(rootCanonical)) file else null
        }.getOrNull()
    }

    override fun localMediaSize(relativePath: String): Long? {
        val file = resolveSafeFile(relativePath) ?: return null
        return if (file.exists() && file.isFile && file.length() > 0L) file.length() else null
    }

    override fun copyLocalMedia(sourceRelativePath: String, targetRelativePath: String): Boolean {
        val src = resolveSafeFile(sourceRelativePath) ?: return false
        val dst = resolveSafeFile(targetRelativePath) ?: return false
        if (!src.exists() || !src.isFile) return false
        return runCatching {
            dst.parentFile?.mkdirs()
            src.copyTo(dst, overwrite = true)
            true
        }.getOrDefault(false)
    }

    override fun deleteLocalMediaIfExists(relativePath: String) {
        val file = resolveSafeFile(relativePath) ?: return
        runCatching {
            if (file.exists() && file.isFile) {
                file.delete()
            }
        }
    }

    override fun clearThumbnailCache() {
        clearNoteCardThumbnailCache()
    }
}

private val HEX_CHARS = charArrayOf(
    '0', '1', '2', '3', '4', '5', '6', '7',
    '8', '9', 'a', 'b', 'c', 'd', 'e', 'f'
)
