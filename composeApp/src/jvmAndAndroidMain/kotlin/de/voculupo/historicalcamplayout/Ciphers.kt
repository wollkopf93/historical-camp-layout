package de.voculupo.historicalcamplayout

import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private const val NONCE_BYTES = 12
private const val TAG_BITS = 128

internal actual fun secureRandomBytes(count: Int): ByteArray = ByteArray(count).also(SecureRandom()::nextBytes)

internal actual fun ByteArray.sha256(): ByteArray = MessageDigest.getInstance("SHA-256").digest(this)

private fun aesGcm(
    mode: Int,
    key: ByteArray,
    nonce: ByteArray,
    context: ByteArray,
) = Cipher.getInstance("AES/GCM/NoPadding").apply {
    init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
    updateAAD(context)
}

internal actual fun ByteArray.encrypted(
    key: ByteArray,
    context: ByteArray,
): ByteArray {
    val nonce = secureRandomBytes(NONCE_BYTES)
    return nonce + aesGcm(Cipher.ENCRYPT_MODE, key, nonce, context).doFinal(this)
}

internal actual fun ByteArray.decrypted(
    key: ByteArray,
    context: ByteArray,
): ByteArray? =
    try {
        aesGcm(Cipher.DECRYPT_MODE, key, copyOf(NONCE_BYTES), context).doFinal(copyOfRange(NONCE_BYTES, size))
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        // Shorter than a nonce.
        null
    }
