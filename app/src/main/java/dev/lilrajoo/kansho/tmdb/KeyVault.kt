package dev.lilrajoo.kansho.tmdb

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// KANSHO -->
/**
 * Encrypts small secrets with a key that Android's Keystore makes on this phone and never hands out, so what is saved
 * can only be read by this app on this phone.
 */
object KeyVault {
    private const val PREFIX = "enc1:"
    private const val STORE = "AndroidKeyStore"
    private const val ALIAS = "kansho_secrets"
    private const val IV_SIZE = 12

    /** The Keystore takes milliseconds and the key is asked for often. */
    @Volatile private var last: Pair<String, String>? = null

    /** [plain] encrypted, or as it is on a phone whose Keystore doesn't work: better than losing the setting. */
    fun seal(plain: String): String {
        if (plain.isBlank() || isSealed(plain)) return plain
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
            PREFIX + Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(plain.toByteArray()))
        }.onSuccess { last = it to plain }.getOrElse {
            logcat(LogPriority.WARN) { "Couldn't encrypt a setting: ${it.javaClass.simpleName}" }
            plain
        }
    }

    /** What was sealed; empty when it was sealed on another phone. Text that isn't sealed comes back unchanged. */
    fun open(stored: String): String {
        if (!isSealed(stored)) return stored
        last?.let { (sealed, plain) -> if (sealed == stored) return plain }
        return runCatching {
            val bytes = Base64.getDecoder().decode(stored.removePrefix(PREFIX))
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_SIZE))
            }
            String(cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE))
        }.onSuccess { last = stored to it }.getOrElse {
            logcat(LogPriority.WARN) { "Couldn't decrypt a setting: ${it.javaClass.simpleName}" }
            ""
        }
    }

    fun isSealed(stored: String) = stored.startsWith(PREFIX)

    @Synchronized
    private fun key(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(spec) }.generateKey()
    }
}
// <-- KANSHO
