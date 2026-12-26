// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import de.studapp2.open.data.auth.attestation.KnownDeviceKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Encrypted token storage: one [SealedPreferences] file per organisation, its
 * values sealed with an AES-GCM key held in the Android Keystore
 * ([openSecurePreferences]; files of the old `EncryptedSharedPreferences`
 * format are migrated on first open). Service name is the organisation ID –
 * ensures tenant isolation per organisation.
 *
 * Instances are cached in [prefsCache] to avoid repeated Keystore operations
 * on every token access.
 */
class TokenStorage internal constructor(
    private val context: Context,
    private val openStore: (name: String, onReset: () -> Unit) -> SharedPreferences,
) : KnownDeviceKeys {
    constructor(context: Context) : this(context, { name, onReset -> openSecurePreferences(context, name, onReset) })

    private val prefsCache = ConcurrentHashMap<String, SharedPreferences>()

    /**
     * Called with the org whose token store the keystore could no longer
     * decrypt and which was therefore recreated empty: its session has ended.
     * [AuthService] turns it into a session-expired signal.
     */
    internal var onStoreReset: (orgId: String) -> Unit = {}

    private fun prefs(orgId: String): SharedPreferences = prefsCache.getOrPut(orgId) {
        openStore(tokenPrefsName(orgId)) { onStoreReset(orgId) }
    }

    /**
     * Written with `commit()` on the IO dispatcher, not `apply()`: a refresh may
     * rotate the refresh token, and a queued write lost to process death leaves
     * only the old one – which the server has already invalidated.
     *
     * @param accessExpiresAtMs Absolute access-token expiry in epoch millis, or
     *   null if the server did not provide one (treated as never-expiring).
     * @param newDeviceKey The key these tokens are bound to from now on, or null when it stays the same.
     */
    suspend fun saveTokens(
        orgId: String,
        accessToken: String,
        refreshToken: String?,
        accessExpiresAtMs: Long? = null,
        newDeviceKey: String? = null,
    ): Unit = withContext(Dispatchers.IO) {
        val editor = prefs(orgId).edit().putTokens(accessToken, refreshToken, accessExpiresAtMs)
        if (newDeviceKey != null) editor.putString(KEY_DEVICE_KEY, newDeviceKey)
        // The site has replaced the old tokens, so the new ones stay in use. They
        // are in memory, and the next write that succeeds takes them along.
        if (!editor.commit()) Log.w(TAG, "refreshed tokens not on disk yet")
    }

    /**
     * Writes everything a sign-in leaves behind at once: tokens without their
     * token endpoint or device key could never be refreshed. When the disk does
     * not take it, the sign-in fails as a whole: nothing of it stays, and it throws.
     */
    suspend fun saveSignIn(orgId: String, signIn: StoredSignIn): Unit = withContext(Dispatchers.IO) {
        val written = prefs(orgId).edit()
            .putTokens(signIn.accessToken, signIn.refreshToken, signIn.accessExpiresAtMs)
            .putString(KEY_TOKEN_URL, signIn.tokenUrl)
            .putString(KEY_CLIENT_ID, signIn.clientId)
            .putString(KEY_REVOCATION_URL, signIn.revocationUrl)
            .putString(KEY_DEVICE_KEY, signIn.deviceKey)
            .commit()
        if (!written) {
            clearTokens(orgId)
            throw IOException("sign-in not stored")
        }
    }

    private fun SharedPreferences.Editor.putTokens(access: String, refresh: String?, expiresAtMs: Long?) = apply {
        putString(KEY_ACCESS, access)
        putString(KEY_REFRESH, refresh)
        if (expiresAtMs != null) putLong(KEY_ACCESS_EXPIRY, expiresAtMs) else remove(KEY_ACCESS_EXPIRY)
    }

    /**
     * The device id this site knows the app by: a random UUID, created on first
     * use and kept with the site's tokens, so it goes with them on sign-out and
     * a later connection starts as a new device.
     */
    suspend fun deviceId(orgId: String): String = withContext(Dispatchers.IO) {
        synchronized(this@TokenStorage) {
            val prefs = prefs(orgId)
            prefs.getString(KEY_DEVICE_ID, null) ?: UUID.randomUUID().toString().also {
                prefs.edit().putString(KEY_DEVICE_ID, it).commit()
            }
        }
    }

    override fun deviceKey(orgId: String): String? = prefs(orgId).getString(KEY_DEVICE_KEY, null)

    override suspend fun saveDeviceKey(orgId: String, alias: String?): Unit = withContext(Dispatchers.IO) {
        prefs(orgId).edit().putString(KEY_DEVICE_KEY, alias).commit()
    }

    fun getTokenUrl(orgId: String): String? = prefs(orgId).getString(KEY_TOKEN_URL, null)

    fun getClientId(orgId: String): String? = prefs(orgId).getString(KEY_CLIENT_ID, null)

    fun getRevocationUrl(orgId: String): String? = prefs(orgId).getString(KEY_REVOCATION_URL, null)

    fun getAccessToken(orgId: String): String? = prefs(orgId).getString(KEY_ACCESS, null)

    fun getRefreshToken(orgId: String): String? = prefs(orgId).getString(KEY_REFRESH, null)

    /** Absolute access-token expiry in epoch millis, or null if unknown. */
    fun getAccessExpiry(orgId: String): Long? = prefs(orgId).getLong(KEY_ACCESS_EXPIRY, -1L).takeIf { it > 0 }

    /**
     * True when there is a valid (non-expired, with a 60 s skew) access token.
     * An unknown expiry is treated as still valid.
     */
    fun hasValidAccessToken(orgId: String): Boolean = isAccessTokenUsable(
        hasAccessToken = getAccessToken(orgId) != null,
        expiresAtMs = getAccessExpiry(orgId),
        nowMs = System.currentTimeMillis(),
    )

    /** Committed for the same reason as [saveTokens]: a wipe must survive process death. */
    suspend fun clearTokens(orgId: String): Unit = withContext(Dispatchers.IO) {
        val cleared = try {
            prefs(orgId).edit().clear().commit()
        } catch (_: KeystoreUnavailableException) {
            false
        }
        // What cannot be opened or rewritten can still be deleted.
        if (!cleared) context.deleteSharedPreferences(tokenPrefsName(orgId))
        prefsCache.remove(orgId) // Evict cached instance after clear
    }

    /**
     * Deletes the token file of **every** org on the device (logout
     * belt-and-suspenders: wipes tokens even when the active orgId cannot be
     * resolved). Goes by the files in `shared_prefs`, not by [prefsCache]: an org
     * signed in to in an earlier process was never opened in this one.
     */
    suspend fun clearAll(): Unit = withContext(Dispatchers.IO) {
        prefsCache.keys.toList().forEach { clearTokens(it) }
        storeNames().forEach { context.deleteSharedPreferences(it) }
        prefsCache.clear()
    }

    /**
     * The ids of all organisations with tokens on the device, also from an
     * earlier process. A store the Keystore cannot open right now counts.
     */
    suspend fun signedInOrgIds(): List<String> = withContext(Dispatchers.IO) {
        storeNames().map(::tokenPrefsOrgId).filter(::mayHoldTokens)
    }

    private fun mayHoldTokens(orgId: String): Boolean = try {
        getAccessToken(orgId) != null || getRefreshToken(orgId) != null
    } catch (_: KeystoreUnavailableException) {
        true
    }

    private fun storeNames(): List<String> =
        tokenPrefsNames(File(context.applicationInfo.dataDir, "shared_prefs").list().orEmpty().toList())

    companion object {
        private const val TAG = "TokenStorage"
        internal const val PREFS_PREFIX = "studapp_tokens_"
        private const val KEY_ACCESS = "access_token"
        private const val KEY_REFRESH = "refresh_token"
        private const val KEY_ACCESS_EXPIRY = "access_token_expiry"
        private const val KEY_TOKEN_URL = "oauth_token_url"
        private const val KEY_CLIENT_ID = "oauth_client_id"
        private const val KEY_REVOCATION_URL = "oauth_revocation_url"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_DEVICE_KEY = "device_key"
    }
}

/**
 * What a sign-in leaves on the device. [tokenUrl] and [clientId] let a later
 * refresh run without the discovery, [revocationUrl] ends the grant at the
 * site, and [deviceKey] names the attested key the site knows the device by.
 */
data class StoredSignIn(
    val accessToken: String,
    val refreshToken: String?,
    val accessExpiresAtMs: Long?,
    val tokenUrl: String,
    val clientId: String,
    val revocationUrl: String?,
    val deviceKey: String?,
)

/**
 * The name of [orgId]'s token store. A file name holds no `/`, but the id of a
 * site below a path does (`example.org/studip`): `/` is written as `~2F` and
 * `~` itself as `~7E`, so different ids never share a file. Ids of sites at
 * the root of a host contain neither and keep the file they always had.
 */
internal fun tokenPrefsName(orgId: String): String =
    TokenStorage.PREFS_PREFIX + orgId.replace("~", "~7E").replace("/", "~2F")

/** The organisation id behind a [tokenPrefsName]. */
internal fun tokenPrefsOrgId(name: String): String =
    name.removePrefix(TokenStorage.PREFS_PREFIX).replace("~2F", "/").replace("~7E", "~")

/** The token stores among the files in `shared_prefs`, as names for `deleteSharedPreferences`. */
internal fun tokenPrefsNames(fileNames: List<String>): List<String> = fileNames
    .filter { it.startsWith(TokenStorage.PREFS_PREFIX) && it.endsWith(".xml") }
    .map { it.removeSuffix(".xml") }
