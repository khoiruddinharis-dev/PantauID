package com.pantau.cctv.data.repository

import android.content.Context
import java.security.MessageDigest

/**
 * Tracks the SHA-256 signature of the last bundled catalog_seed.json merged into Room
 * so APK updates automatically refresh city/alias metadata without wiping user state.
 */
interface CatalogSeedSignatureStore {
    fun getLastAppliedSignature(): String?
    fun saveAppliedSignature(signature: String)
}

class SharedPrefsCatalogSeedSignatureStore(context: Context) : CatalogSeedSignatureStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun getLastAppliedSignature(): String? = prefs.getString(KEY_SEED_SIGNATURE, null)

    override fun saveAppliedSignature(signature: String) {
        prefs.edit().putString(KEY_SEED_SIGNATURE, signature).apply()
    }

    companion object {
        private const val PREFS_NAME = "pantau_catalog_meta"
        private const val KEY_SEED_SIGNATURE = "last_seed_sha256"
    }
}

internal fun computeCatalogSha256(rawJson: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(rawJson.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
}
