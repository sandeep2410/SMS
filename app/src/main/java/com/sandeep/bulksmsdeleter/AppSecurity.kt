package com.sandeep.bulksmsdeleter

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Lightweight, zero-dependency security utilities:
 * - AES-256-GCM authenticated encryption for offline Walkie-Talkie voice packets
 * - App lock check using Android's built-in device credential (PIN/Pattern/Biometric)
 * - Basic runtime integrity checks (package identity, signature SHA-256, debugger state)
 */
object AppSecurity {

    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val KDF_SALT = "SMS-Vault-WT-v2.4-LocalOnly"
    private const val KDF_ITERATIONS = 10_000
    private val secureRandom = SecureRandom()

    fun deriveChannelKey(passphrase: String): SecretKeySpec? {
        val clean = passphrase.trim()
        if (clean.length < 4) return null
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(
            clean.toCharArray(),
            KDF_SALT.toByteArray(Charsets.UTF_8),
            KDF_ITERATIONS,
            256
        )
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    /**
     * Encrypts [plaintext] with AES-256-GCM using a fresh random 12-byte IV.
     * Output format: [12-byte IV][ciphertext + 16-byte GCM authentication tag].
     */
    fun encryptPacket(plaintext: ByteArray, key: SecretKeySpec): ByteArray {
        val iv = ByteArray(GCM_IV_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext)
        val out = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, out, 0, iv.size)
        System.arraycopy(ciphertext, 0, out, iv.size, ciphertext.size)
        return out
    }

    /**
     * Decrypts and authenticates an AES-256-GCM packet.
     * Returns null immediately if tampered, corrupted, or encrypted with a different PIN.
     */
    fun decryptPacket(packet: ByteArray, length: Int, key: SecretKeySpec): ByteArray? {
        if (length <= GCM_IV_BYTES + 16) return null
        return try {
            val iv = packet.copyOfRange(0, GCM_IV_BYTES)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(packet, GCM_IV_BYTES, length - GCM_IV_BYTES)
        } catch (_: Exception) {
            null
        }
    }

    fun isDeviceLockAvailable(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isDeviceSecure
    }

    @Suppress("DEPRECATION")
    fun createUnlockIntent(context: Context, title: String, desc: String): Intent? {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return null
        if (!km.isDeviceSecure) return null
        return km.createConfirmDeviceCredentialIntent(title, desc)
    }

    fun isDebuggerAttached(): Boolean = Debug.isDebuggerConnected() || Debug.waitingForDebugger()

    fun getSigningCertSha256(context: Context): String {
        return try {
            val pm = context.packageManager
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val sigs = info.signingInfo?.apkContentsSigners
                sigs?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures?.firstOrNull()?.toByteArray()
            } ?: return "unknown"
            val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        } catch (_: Exception) {
            "unknown"
        }
    }

    fun isPackageNameValid(context: Context): Boolean =
        context.packageName == "com.sandeep.bulksmsdeleter"
}
