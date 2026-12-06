package com.example.crypto

import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedPayload(
    val ciphertext: String,
    val iv: String,
    val algorithm: String = "ECDH-P256-AES256-GCM"
)

data class IdentityKeyPair(
    val publicKeyBase64: String,
    val privateKeyBase64: String
)

object CryptoManager {
    private const val AES_GCM = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private val secureRandom = SecureRandom()

    fun generateIdentityKeyPair(): IdentityKeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val kp = kpg.generateKeyPair()
        val pub = Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP)
        val priv = Base64.encodeToString(kp.private.encoded, Base64.NO_WRAP)
        return IdentityKeyPair(publicKeyBase64 = pub, privateKeyBase64 = priv)
    }

    fun generateSymmetricAesKeyBase64(): String {
        val kg = KeyGenerator.getInstance("AES")
        kg.init(256, secureRandom)
        return Base64.encodeToString(kg.generateKey().encoded, Base64.NO_WRAP)
    }

    fun decodePublicKey(base64: String): PublicKey {
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
    }

    fun decodePrivateKey(base64: String): PrivateKey {
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        return KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(bytes))
    }

    fun deriveSharedAesKey(myPrivateKeyBase64: String, peerPublicKeyBase64: String): SecretKey {
        val priv = decodePrivateKey(myPrivateKeyBase64)
        val pub = decodePublicKey(peerPublicKeyBase64)
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(priv)
        agreement.doPhase(pub, true)
        val sharedSecret = agreement.generateSecret()
        // Derive 256-bit AES key via SHA-256 KDF with domain separator
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("Barta-E2EE-v1".toByteArray(Charsets.UTF_8))
        val keyBytes = digest.digest(sharedSecret)
        return SecretKeySpec(keyBytes, "AES")
    }

    fun encryptWithAesKey(plaintext: String, aesKey: SecretKey, algoLabel: String = "ECDH-P256-AES256-GCM"): EncryptedPayload {
        val iv = ByteArray(GCM_IV_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encryptedBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return EncryptedPayload(
            ciphertext = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP),
            iv = Base64.encodeToString(iv, Base64.NO_WRAP),
            algorithm = algoLabel
        )
    }

    fun decryptWithAesKey(ciphertextBase64: String, ivBase64: String, aesKey: SecretKey): String {
        val cipherBytes = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
        val ivBytes = Base64.decode(ivBase64, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, ivBytes))
        val plainBytes = cipher.doFinal(cipherBytes)
        return String(plainBytes, Charsets.UTF_8)
    }

    fun encryptDirectMessage(
        plaintext: String,
        myPrivateKeyBase64: String,
        peerPublicKeyBase64: String
    ): EncryptedPayload {
        val aesKey = deriveSharedAesKey(myPrivateKeyBase64, peerPublicKeyBase64)
        return encryptWithAesKey(plaintext, aesKey, "ECDH-P256-AES256-GCM")
    }

    fun decryptDirectMessage(
        ciphertextBase64: String,
        ivBase64: String,
        myPrivateKeyBase64: String,
        peerPublicKeyBase64: String
    ): String? {
        return runCatching {
            val aesKey = deriveSharedAesKey(myPrivateKeyBase64, peerPublicKeyBase64)
            decryptWithAesKey(ciphertextBase64, ivBase64, aesKey)
        }.getOrNull()
    }

    fun encryptGroupMessage(plaintext: String, groupKeyBase64: String): EncryptedPayload {
        val keyBytes = Base64.decode(groupKeyBase64, Base64.NO_WRAP)
        val aesKey = SecretKeySpec(keyBytes, "AES")
        return encryptWithAesKey(plaintext, aesKey, "GROUP-AES256-GCM")
    }

    fun decryptGroupMessage(ciphertextBase64: String, ivBase64: String, groupKeyBase64: String): String? {
        return runCatching {
            val keyBytes = Base64.decode(groupKeyBase64, Base64.NO_WRAP)
            val aesKey = SecretKeySpec(keyBytes, "AES")
            decryptWithAesKey(ciphertextBase64, ivBase64, aesKey)
        }.getOrNull()
    }

    fun resolveConversationAesKey(
        isGroup: Boolean,
        myPrivateKeyBase64: String,
        myPublicKeyBase64: String,
        peerPublicKeyBase64: String?,
        groupKeyBase64: String?
    ): SecretKey {
        return if (isGroup && !groupKeyBase64.isNullOrBlank()) {
            val keyBytes = Base64.decode(groupKeyBase64, Base64.NO_WRAP)
            SecretKeySpec(keyBytes, "AES")
        } else {
            val targetPub = peerPublicKeyBase64?.takeIf { it.isNotBlank() } ?: myPublicKeyBase64
            deriveSharedAesKey(myPrivateKeyBase64, targetPub)
        }
    }

    fun encryptBytesWithAesKey(plainBytes: ByteArray, length: Int, aesKey: SecretKey): Pair<String, String> {
        val iv = ByteArray(GCM_IV_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encryptedBytes = cipher.doFinal(plainBytes, 0, length)
        return Base64.encodeToString(encryptedBytes, Base64.NO_WRAP) to
            Base64.encodeToString(iv, Base64.NO_WRAP)
    }

    fun decryptBytesWithAesKey(ciphertextBase64: String, ivBase64: String, aesKey: SecretKey): ByteArray {
        val cipherBytes = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
        val ivBytes = Base64.decode(ivBase64, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, ivBytes))
        return cipher.doFinal(cipherBytes)
    }

    fun wrapGroupKeyForMember(
        groupKeyBase64: String,
        senderPrivateKeyBase64: String,
        memberPublicKeyBase64: String
    ): String {
        val payload = encryptDirectMessage(groupKeyBase64, senderPrivateKeyBase64, memberPublicKeyBase64)
        // Store compact iv:ciphertext string inside map
        return "${payload.iv}:${payload.ciphertext}"
    }

    fun unwrapGroupKey(
        wrappedString: String,
        myPrivateKeyBase64: String,
        creatorPublicKeyBase64: String
    ): String? {
        val parts = wrappedString.split(":", limit = 2)
        if (parts.size != 2) return null
        return decryptDirectMessage(parts[1], parts[0], myPrivateKeyBase64, creatorPublicKeyBase64)
    }

    // Wrap user's own private key for multi-device sync inside /users/{uid}
    fun wrapPrivateKeyForMultiDeviceSync(keyPair: IdentityKeyPair, uid: String): String {
        val aesKey = deriveAccountSyncKey(uid)
        val combined = "${keyPair.publicKeyBase64}|${keyPair.privateKeyBase64}"
        val payload = encryptWithAesKey(combined, aesKey, "ACCOUNT-SYNC-AES256")
        return "${payload.iv}:${payload.ciphertext}"
    }

    fun unwrapPrivateKeyFromMultiDeviceSync(blob: String, uid: String): IdentityKeyPair? {
        return runCatching {
            val parts = blob.split(":", limit = 2)
            if (parts.size != 2) return null
            val aesKey = deriveAccountSyncKey(uid)
            val plain = decryptWithAesKey(parts[1], parts[0], aesKey)
            val keyParts = plain.split("|", limit = 2)
            if (keyParts.size != 2) return null
            IdentityKeyPair(publicKeyBase64 = keyParts[0], privateKeyBase64 = keyParts[1])
        }.getOrNull()
    }

    fun encryptBackupPayload(json: String, uid: String): String {
        val aesKey = deriveAccountSyncKey("backup-$uid")
        val payload = encryptWithAesKey(json, aesKey, "BACKUP-AES256-GCM")
        return "${payload.iv}:${payload.ciphertext}"
    }

    fun decryptBackupPayload(blob: String, uid: String): String? {
        return runCatching {
            val parts = blob.split(":", limit = 2)
            if (parts.size != 2) return null
            val aesKey = deriveAccountSyncKey("backup-$uid")
            decryptWithAesKey(parts[1], parts[0], aesKey)
        }.getOrNull()
    }

    private fun deriveAccountSyncKey(seed: String): SecretKey {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("Barta-Account-Sync-v1-$seed".toByteArray(Charsets.UTF_8))
        return SecretKeySpec(digest.digest(), "AES")
    }

    fun derivePersonalVaultAesKey(uid: String): SecretKey {
        return deriveAccountSyncKey("vault-$uid")
    }

    fun encryptPersonalText(plaintext: String, uid: String, contextTag: String = "vault"): EncryptedPayload {
        val key = deriveAccountSyncKey("$contextTag-$uid")
        return encryptWithAesKey(plaintext, key, "VAULT-AES256-GCM")
    }

    fun decryptPersonalText(ciphertextBase64: String, ivBase64: String, uid: String, contextTag: String = "vault"): String? {
        return runCatching {
            val key = deriveAccountSyncKey("$contextTag-$uid")
            decryptWithAesKey(ciphertextBase64, ivBase64, key)
        }.getOrNull()
    }

    fun hashTwoFactorPin(pin: String, uid: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("Barta-2FA-$uid-$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun verifyTwoFactorPin(pin: String, uid: String, expectedHash: String?): Boolean {
        if (expectedHash.isNullOrBlank()) return false
        return hashTwoFactorPin(pin, uid) == expectedHash
    }

    fun computeSafetyFingerprint(pubKeyA: String, pubKeyB: String): String {
        val sorted = listOf(pubKeyA, pubKeyB).sorted()
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest((sorted[0] + "|" + sorted[1]).toByteArray(Charsets.UTF_8))
        // Build 12 blocks of 5 digits (60-digit safety number)
        val digits = StringBuilder()
        for (i in 0 until 12) {
            val b1 = hash[i % hash.size].toInt() and 0xFF
            val b2 = hash[(i + 7) % hash.size].toInt() and 0xFF
            val b3 = hash[(i + 13) % hash.size].toInt() and 0xFF
            val num = ((b1 shl 16) or (b2 shl 8) or b3) % 100000
            digits.append("%05d".format(num))
            if (i % 4 == 3 && i != 11) digits.append("\n") else if (i != 11) digits.append("  ")
        }
        return digits.toString()
    }
}
