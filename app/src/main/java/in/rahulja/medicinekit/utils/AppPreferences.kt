package `in`.rahulja.medicinekit.utils

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import `in`.rahulja.medicinekit.network.models.auth.Token
import `in`.rahulja.medicinekit.utils.BLANK
import `in`.rahulja.medicinekit.utils.SecureStore
import `in`.rahulja.medicinekit.utils.enums.AiMode
import `in`.rahulja.medicinekit.utils.enums.MedicineListView
import `in`.rahulja.medicinekit.utils.enums.Page
import `in`.rahulja.medicinekit.utils.enums.Sorting
import `in`.rahulja.medicinekit.utils.enums.Theme
import `in`.rahulja.medicinekit.utils.extensions.getEnum
import `in`.rahulja.medicinekit.utils.extensions.getEnumFlow
import `in`.rahulja.medicinekit.utils.extensions.getFlow
import `in`.rahulja.medicinekit.utils.extensions.putEnum

class AppPreferences internal constructor(
    private val context: Context,
    private val secureStore: SecureStore,
    private val scope: CoroutineScope
) {
    private val preferences = context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE)

    companion object {
        private const val MIGRATED_KEY = "secure_migrated_v1"
        @Volatile
        private var INSTANCE: AppPreferences? = null

        fun getInstance(context: Context, scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)): AppPreferences =
            INSTANCE ?: synchronized(this) {
                AppPreferences(context, SecureStore.getInstance(context), scope).also { INSTANCE = it }
            }
    }

    val kitsFilter: Set<String>?
        get() = preferences.getStringSet(KEY_KITS_FILTER, emptySet())

    val startPage: Page
        get() = preferences.getEnum(KEY_START_PAGE, Page.MEDICINES)

    val startPageFlow: Flow<Page>
        get() = preferences.getEnumFlow(KEY_START_PAGE, Page.MEDICINES)

    val sortingOrder: Sorting
        get() = preferences.getEnum(KEY_ORDER, Sorting.IN_NAME)

    val sortingOrderFlow: Flow<Sorting>
        get() = preferences.getEnumFlow(KEY_ORDER, Sorting.IN_NAME)

    val hideEmptyMedicines: Boolean
        get() = preferences.getBoolean(KEY_HIDE_EMPTY_MEDICINES, false)

    val medicinesListView: MedicineListView
        get() = preferences.getEnum(KEY_MEDICINES_LIST_VIEW, MedicineListView.LIST)

    val confirmExit: Boolean
        get() = preferences.getBoolean(KEY_CONFIRM_EXIT, true)

    val useVibrationScan: Boolean
        get() = preferences.getBoolean(KEY_USE_VIBRATION_SCAN, false)

    val imageFetch: Boolean
        get() = preferences.getBoolean(KEY_DOWNLOAD, true)

    val useAi: Boolean
        get() = preferences.getBoolean(KEY_USE_AI, true)

    val useAiFlow: Flow<Boolean>
        get() = preferences.getFlow(KEY_USE_AI, true)

    val aiMode: AiMode
        get() = preferences.getEnum(KEY_AI_MODE, AiMode.ML_KIT)

    val aiModeFlow: Flow<AiMode>
        get() = preferences.getEnumFlow(KEY_AI_MODE, AiMode.ML_KIT)

    val geminiApiKey: String
        get() = runBlocking { secureStore.getString(KEY_GEMINI_API_KEY, BLANK) }.also { migrateIfNeeded() }

    val checkExpiration: Boolean
        get() = preferences.getBoolean(KEY_CHECK_EXP_DATE, false)

    val checkExpirationFlow: Flow<Boolean>
        get() = preferences.getFlow(KEY_CHECK_EXP_DATE, false)

    val useAlarmClock: Boolean
        get() = preferences.getBoolean(KEY_USE_ALARM_CLOCK, false)

    val autoIntakeReschedule: Boolean
        get() = preferences.getBoolean(KEY_AUTO_CHANGE_INTAKE_WHEN_TIME_CHANGE, false)

    val language: String?
        get() = preferences.getString(KEY_LANGUAGE, null)

    val theme: Flow<Theme>
        get() = preferences.getEnumFlow(KEY_APP_THEME, Theme.SYSTEM)

    val dynamicColors: Flow<Boolean>
        get() = preferences.getFlow(KEY_DYNAMIC_COLOR, false)

    val isFirstLaunch: Boolean
        get() = preferences.getBoolean(KEY_FIRST_LAUNCH_INTAKE, true)

    val wasDataImported: Boolean
        get() = preferences.getBoolean(KEY_IMPORTED_DATA, false)

    val codeVerifier: String?
        get() = preferences.getString(KEY_CODE_VERIFIER, null)

    val authIsYandex: Boolean
        get() = preferences.getBoolean(KEY_AUTH_IS_YANDEX, false)

    val lastSyncMillis: Long
        get() = preferences.getLong(KEY_LAST_SYNC_MILLIS, -1L)

    val lastSyncMillisFlow: Flow<Long>
        get() = preferences.getFlow(KEY_LAST_SYNC_MILLIS, -1L)

    val isAutoSyncEnabled: Boolean
        get() = preferences.getBoolean(KEY_AUTO_SYNC_ENABLED, false)

    val token: Token?
        get() = runBlocking {
            secureStore.getString(KEY_ACCESS_TOKEN, BLANK).let { accessToken ->
                secureStore.getString(KEY_REFRESH_TOKEN, BLANK).let { refreshToken ->
                    if (accessToken.isNullOrBlank() || refreshToken.isNullOrBlank()) null
                    else Token(accessToken, refreshToken)
                }
            }
        }.also { migrateIfNeeded() }

    private fun migrateIfNeeded() {
        if (preferences.getBoolean(MIGRATED_KEY, false)) return
        scope.launch(Dispatchers.IO) {
            val plainAccess = preferences.getString(KEY_ACCESS_TOKEN, BLANK) ?: BLANK
            val plainRefresh = preferences.getString(KEY_REFRESH_TOKEN, BLANK) ?: BLANK
            val plainGemini = preferences.getString(KEY_GEMINI_API_KEY, BLANK) ?: BLANK

            if (plainAccess.isNotBlank()) secureStore.putString(KEY_ACCESS_TOKEN, plainAccess)
            if (plainRefresh.isNotBlank()) secureStore.putString(KEY_REFRESH_TOKEN, plainRefresh)
            if (plainGemini.isNotBlank()) secureStore.putString(KEY_GEMINI_API_KEY, plainGemini)

            preferences.edit {
                remove(KEY_ACCESS_TOKEN)
                remove(KEY_REFRESH_TOKEN)
                remove(KEY_GEMINI_API_KEY)
                putBoolean(MIGRATED_KEY, true)
            }
        }
    }

    fun setHideEmptyMedicines(hide: Boolean) = preferences.edit { putBoolean(KEY_HIDE_EMPTY_MEDICINES, hide) }

    fun setStartPage(page: Page) = preferences.edit { putEnum(KEY_START_PAGE, page) }

    fun setSortingType(type: Sorting) = preferences.edit { putEnum(KEY_ORDER, type) }

    fun setHasLaunched() = preferences.edit { putBoolean(KEY_FIRST_LAUNCH_INTAKE, false) }

    fun setMedicinesListView(view: MedicineListView) = preferences.edit { putEnum(KEY_MEDICINES_LIST_VIEW, view) }

    fun setUseAi(useAi: Boolean) = preferences.edit { putBoolean(KEY_USE_AI, useAi) }

    fun setAiMode(mode: AiMode) = preferences.edit { putEnum(KEY_AI_MODE, mode) }

    suspend fun setGeminiApiKey(key: String) { secureStore.putString(KEY_GEMINI_API_KEY, key) }

    fun saveKitsFilter(kitsId: Set<String>) = preferences.edit { putStringSet(KEY_KITS_FILTER, kitsId) }

    fun setCheckExpDate(check: Boolean) = preferences.edit { putBoolean(KEY_CHECK_EXP_DATE, check) }

    fun setLanguage(locale: String) = preferences.edit { putString(KEY_LANGUAGE, locale) }

    fun addImportedKey() = preferences.edit(commit = true) { putBoolean(KEY_IMPORTED_DATA, true) }

    fun removeImportedKey() = preferences.edit { remove(KEY_IMPORTED_DATA) }

    fun updateSyncMillis(millis: Long = System.currentTimeMillis()) = preferences.edit { putLong(KEY_LAST_SYNC_MILLIS, millis) }

    fun setAutoSync(enabled: Boolean = false) = preferences.edit { putBoolean(KEY_AUTO_SYNC_ENABLED, enabled) }

    fun setTheme(theme: Theme) = preferences.edit { putEnum(KEY_APP_THEME, theme) }

    fun saveCodeVerifier(verifier: String) = preferences.edit { putString(KEY_CODE_VERIFIER, verifier) }

    fun removeCodeVerifier() = preferences.edit { remove(KEY_CODE_VERIFIER) }

    suspend fun saveToken(token: Token) {
        secureStore.putString(KEY_ACCESS_TOKEN, token.accessToken)
        secureStore.putString(KEY_REFRESH_TOKEN, token.refreshToken)
    }

    fun setAuthYandex(flag: Boolean) = preferences.edit { putBoolean(KEY_AUTH_IS_YANDEX, flag) }
}