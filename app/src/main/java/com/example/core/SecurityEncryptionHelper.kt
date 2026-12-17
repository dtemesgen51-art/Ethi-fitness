package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object SecurityEncryptionHelper {
    private const val TAG = "EthioSecurityVault"
    private const val KEY_ALIAS = "ethiofitness_aes256_gcm_vault"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFS_NAME = "ethiofitness_encrypted_vault"
    private const val KEY_MEDICAL_PREFIX = "enc_medical_"
    private const val KEY_ALARMS = "enc_alarms_json"

    // Salted SHA-256 verification digest for the owner's Admin unlock passcode.
    private const val ADMIN_SALT = "EthioFitAdminSalt_v1:"
    private const val ADMIN_PASSCODE_SHA256_HEX =
        "42bfe9864bdd035aefed44ba6da5ce09019cad69afb51d4169172084a9491148"

    fun verifyAdminPasscode(input: String): Boolean {
        val candidateBytes = MessageDigest.getInstance("SHA-256")
            .digest((ADMIN_SALT + input.trim()).toByteArray(Charsets.UTF_8))
        val expectedBytes = ADMIN_PASSCODE_SHA256_HEX.chunked(2)
            .map { it.toInt(16).toByte() }
            .toByteArray()
        return MessageDigest.isEqual(candidateBytes, expectedBytes)
    }

    fun generateOneTimeOtpCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        val body = (1..6).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
        return "EF-$body"
    }

    fun isKeystoreEncryptionActive(): Boolean {
        return try {
            getOrCreateSecretKey() != null
        } catch (_: Exception) {
            false
        }
    }

    fun saveEncryptedString(context: Context, key: String, plainText: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encrypted = encrypt(plainText)
        if (encrypted != null) {
            prefs.edit().putString(key, encrypted).apply()
        }
    }

    fun readEncryptedString(context: Context, key: String): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encoded = prefs.getString(key, null) ?: return null
        return decrypt(encoded)
    }

    fun saveEncryptedMedicalCache(
        context: Context,
        uid: String,
        condition: String,
        medications: String
    ) {
        val combined = "${condition.replace("|", " ")}|${medications.replace("|", " ")}"
        saveEncryptedString(context, "$KEY_MEDICAL_PREFIX$uid", combined)
    }

    fun saveEncryptedAlarms(context: Context, serializedAlarms: String) {
        saveEncryptedString(context, KEY_ALARMS, serializedAlarms)
    }

    fun readEncryptedAlarms(context: Context): String? {
        return readEncryptedString(context, KEY_ALARMS)
    }

    fun encrypt(plainText: String): String? {
        return try {
            val key = getOrCreateSecretKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val dataB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            "v1:$ivB64:$dataB64"
        } catch (e: Exception) {
            Log.w(TAG, "Encryption skipped: ${e.message}")
            null
        }
    }

    fun decrypt(payload: String): String? {
        return try {
            val parts = payload.split(":")
            if (parts.size != 3 || parts[0] != "v1") return null
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[2], Base64.NO_WRAP)
            val key = getOrCreateSecretKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.w(TAG, "Decryption skipped: ${e.message}")
            null
        }
    }

    private fun getOrCreateSecretKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}
