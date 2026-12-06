package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.crypto.IdentityKeyPair
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.bartaDataStore: DataStore<Preferences> by preferencesDataStore(name = "barta_prefs")

class LocalPreferences(private val context: Context) {

    private object Keys {
        val DEVICE_ID = stringPreferencesKey("device_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ENERGY_SAVER = booleanPreferencesKey("energy_saver")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val SCREENSHOT_PROTECTION = booleanPreferencesKey("screenshot_protection")
        val AUTO_TRANSLATE_BN = booleanPreferencesKey("auto_translate_bn")
    }

    val themeModeFlow: Flow<String> = context.bartaDataStore.data.map { prefs ->
        prefs[Keys.THEME_MODE] ?: "amoled"
    }

    val energySaverFlow: Flow<Boolean> = context.bartaDataStore.data.map { prefs ->
        prefs[Keys.ENERGY_SAVER] ?: true
    }

    val languageCodeFlow: Flow<String> = context.bartaDataStore.data.map { prefs ->
        prefs[Keys.LANGUAGE_CODE] ?: "en"
    }

    val biometricLockFlow: Flow<Boolean> = context.bartaDataStore.data.map { prefs ->
        prefs[Keys.BIOMETRIC_LOCK] ?: false
    }

    val screenshotProtectionFlow: Flow<Boolean> = context.bartaDataStore.data.map { prefs ->
        prefs[Keys.SCREENSHOT_PROTECTION] ?: false
    }

    val autoTranslateFlow: Flow<Boolean> = context.bartaDataStore.data.map { prefs ->
        prefs[Keys.AUTO_TRANSLATE_BN] ?: false
    }

    suspend fun getOrCreateDeviceId(): String {
        val current = context.bartaDataStore.data.first()[Keys.DEVICE_ID]
        if (!current.isNullOrBlank()) return current
        val generated = "dev_" + UUID.randomUUID().toString().replace("-", "").take(20)
        context.bartaDataStore.edit { it[Keys.DEVICE_ID] = generated }
        return generated
    }

    suspend fun getIdentityKeyPair(uid: String): IdentityKeyPair? {
        val prefs = context.bartaDataStore.data.first()
        val pub = prefs[stringPreferencesKey("e2ee_pub_$uid")]
        val priv = prefs[stringPreferencesKey("e2ee_priv_$uid")]
        return if (!pub.isNullOrBlank() && !priv.isNullOrBlank()) {
            IdentityKeyPair(publicKeyBase64 = pub, privateKeyBase64 = priv)
        } else null
    }

    suspend fun saveIdentityKeyPair(uid: String, pair: IdentityKeyPair) {
        context.bartaDataStore.edit { prefs ->
            prefs[stringPreferencesKey("e2ee_pub_$uid")] = pair.publicKeyBase64
            prefs[stringPreferencesKey("e2ee_priv_$uid")] = pair.privateKeyBase64
        }
    }

    suspend fun saveThemeMode(mode: String) {
        context.bartaDataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun saveEnergySaver(enabled: Boolean) {
        context.bartaDataStore.edit { it[Keys.ENERGY_SAVER] = enabled }
    }

    suspend fun saveLanguageCode(code: String) {
        context.bartaDataStore.edit { it[Keys.LANGUAGE_CODE] = code }
    }

    suspend fun saveBiometricLock(enabled: Boolean) {
        context.bartaDataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun saveScreenshotProtection(enabled: Boolean) {
        context.bartaDataStore.edit { it[Keys.SCREENSHOT_PROTECTION] = enabled }
    }

    suspend fun saveAutoTranslate(enabled: Boolean) {
        context.bartaDataStore.edit { it[Keys.AUTO_TRANSLATE_BN] = enabled }
    }
}
