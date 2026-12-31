package com.containergate.ocr.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UserSessionState(
    val serverUrl: String = DEFAULT_SERVER_URL,
    val authToken: String = "",
    val userEmail: String = "",
    val officerName: String = "",
    val userRole: String = "officer",
    val isOfflineOnly: Boolean = false
) {
    val isAuthenticated: Boolean
        get() = authToken.isNotBlank()

    val isConfigured: Boolean
        get() = isAuthenticated || isOfflineOnly

    val isGuest: Boolean
        get() = userRole.equals("guest", ignoreCase = true)

    val isAdmin: Boolean
        get() = userRole.equals("admin", ignoreCase = true)

    val normalizedServerUrl: String
        get() = serverUrl.trim().trimEnd('/')

    companion object {
        const val DEFAULT_SERVER_URL = "https://gate.rilah.site"
    }
}

class SessionPreferences(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _session = MutableStateFlow(loadSession())
    val session: StateFlow<UserSessionState> = _session.asStateFlow()

    private fun loadSession(): UserSessionState {
        return UserSessionState(
            serverUrl = prefs.getString(KEY_SERVER_URL, UserSessionState.DEFAULT_SERVER_URL)
                ?: UserSessionState.DEFAULT_SERVER_URL,
            authToken = prefs.getString(KEY_AUTH_TOKEN, "") ?: "",
            userEmail = prefs.getString(KEY_USER_EMAIL, "") ?: "",
            officerName = prefs.getString(KEY_OFFICER_NAME, "") ?: "",
            userRole = prefs.getString(KEY_USER_ROLE, "officer") ?: "officer",
            isOfflineOnly = prefs.getBoolean(KEY_OFFLINE_ONLY, false)
        )
    }

    fun getCurrent(): UserSessionState = _session.value

    fun saveLoginSession(
        serverUrl: String,
        authToken: String,
        userEmail: String,
        officerName: String,
        userRole: String
    ) {
        val cleanedUrl = serverUrl.trim().trimEnd('/')
        prefs.edit()
            .putString(KEY_SERVER_URL, cleanedUrl)
            .putString(KEY_AUTH_TOKEN, authToken)
            .putString(KEY_USER_EMAIL, userEmail)
            .putString(KEY_OFFICER_NAME, officerName)
            .putString(KEY_USER_ROLE, userRole)
            .putBoolean(KEY_OFFLINE_ONLY, false)
            .apply()
        _session.value = loadSession()
    }

    fun enableOfflineMode(officerName: String, serverUrl: String) {
        val cleanedUrl = serverUrl.trim().trimEnd('/').ifBlank { UserSessionState.DEFAULT_SERVER_URL }
        prefs.edit()
            .putString(KEY_SERVER_URL, cleanedUrl)
            .putString(KEY_AUTH_TOKEN, "")
            .putString(KEY_OFFICER_NAME, officerName.ifBlank { "Petugas Gerbang" })
            .putBoolean(KEY_OFFLINE_ONLY, true)
            .apply()
        _session.value = loadSession()
    }

    fun updateOfficerName(name: String) {
        prefs.edit().putString(KEY_OFFICER_NAME, name.trim()).apply()
        _session.value = loadSession()
    }

    fun updateUserRole(role: String) {
        val normalized = role.trim().lowercase()
        if (normalized.isBlank() || normalized == _session.value.userRole.lowercase()) return
        prefs.edit().putString(KEY_USER_ROLE, normalized).apply()
        _session.value = loadSession()
    }

    fun getLastAuthRefreshMillis(): Long = prefs.getLong(KEY_LAST_AUTH_REFRESH, 0L)

    fun setLastAuthRefreshMillis(millis: Long) {
        prefs.edit().putLong(KEY_LAST_AUTH_REFRESH, millis).apply()
    }

    fun getLastPhotoCleanupMillis(): Long = prefs.getLong(KEY_LAST_PHOTO_CLEANUP, 0L)

    fun setLastPhotoCleanupMillis(millis: Long) {
        prefs.edit().putLong(KEY_LAST_PHOTO_CLEANUP, millis).apply()
    }

    fun logout() {
        prefs.edit()
            .remove(KEY_AUTH_TOKEN)
            .remove(KEY_LAST_AUTH_REFRESH)
            .putBoolean(KEY_OFFLINE_ONLY, false)
            .apply()
        _session.value = loadSession()
    }

    companion object {
        private const val PREFS_NAME = "containergate_session"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_OFFICER_NAME = "officer_name"
        private const val KEY_USER_ROLE = "user_role"
        private const val KEY_OFFLINE_ONLY = "offline_only"
        private const val KEY_LAST_AUTH_REFRESH = "last_auth_refresh_millis"
        private const val KEY_LAST_PHOTO_CLEANUP = "last_photo_cleanup_millis"
    }
}
