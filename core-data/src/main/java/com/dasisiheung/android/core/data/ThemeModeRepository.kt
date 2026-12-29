package com.dasisiheung.android.core.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** 설정 > 화면 모드. 기본값은 시스템. */
enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    /** [systemDark] is the device's dark-mode setting; it only matters for [SYSTEM]. */
    fun isDark(systemDark: Boolean) = when (this) { SYSTEM -> systemDark; LIGHT -> false; DARK -> true }

    companion object {
        /** Unknown or missing stored values fall back to [SYSTEM]. */
        fun fromStored(name: String?): ThemeMode = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

private val Context.settingsStore by preferencesDataStore(name = "settings")

/** 화면 모드 저장소 계약. 테스트와 DI에서 구현체를 교체할 수 있다. */
interface ThemeModeStore {
    val themeMode: Flow<ThemeMode>
    suspend fun setThemeMode(mode: ThemeMode)
}

/** 화면 모드는 기기(DataStore)에 저장한다. */
@Singleton
class ThemeModeRepository @Inject constructor(@param:ApplicationContext private val context: Context) : ThemeModeStore {
    private val key = stringPreferencesKey("theme_mode")

    override val themeMode: Flow<ThemeMode> = context.settingsStore.data.map { prefs ->
        ThemeMode.fromStored(prefs[key])
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsStore.edit { it[key] = mode.name }
    }
}
