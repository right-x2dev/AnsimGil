package com.idmlab.ansimgil.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.idmlab.ansimgil.domain.DemoScenario
import com.idmlab.ansimgil.service.report.PlanShareSelection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

enum class StartMode { DEMO, OWN }

data class VoiceConsent(
    val recorderName: String,
    val consentedAt: Instant,
    val version: Int,
)

data class AppSettings(
    /** null이면 시작 안내를 보여준다. */
    val startMode: StartMode?,
    val playbackSpeed: Int,
    val fixtureVersion: Int,
    val voiceConsent: VoiceConsent?,
    val planShare: PlanShareSelection,
)

class SettingsRepository(private val store: DataStore<Preferences>) {

    val settings: Flow<AppSettings> = store.data.map { p ->
        val consentAt = p[CONSENT_AT]
        val consentName = p[CONSENT_NAME]
        AppSettings(
            startMode = p[START_MODE]?.let { v -> StartMode.entries.firstOrNull { it.name == v } },
            playbackSpeed = p[SPEED]?.takeIf { it in ALLOWED_SPEEDS } ?: DEFAULT_SPEED,
            fixtureVersion = p[FIXTURE_VERSION] ?: DemoScenario.VERSION,
            voiceConsent = if (consentAt != null && consentName != null) {
                VoiceConsent(consentName, Instant.ofEpochMilli(consentAt), p[CONSENT_VERSION] ?: CONSENT_TEXT_VERSION)
            } else {
                null
            },
            planShare = PlanShareSelection(
                routeChoice = p[SHARE_ROUTE] ?: false,
                zoneNames = p[SHARE_ZONE_NAMES] ?: false,
                zoneReasons = p[SHARE_ZONE_REASONS] ?: false,
                destinationName = p[SHARE_DESTINATION] ?: false,
            ),
        )
    }

    suspend fun setStartMode(mode: StartMode) {
        store.edit {
            it[START_MODE] = mode.name
            it[FIXTURE_VERSION] = DemoScenario.VERSION
        }
    }

    suspend fun setPlaybackSpeed(speed: Int) {
        if (speed !in ALLOWED_SPEEDS) return
        store.edit { it[SPEED] = speed }
    }

    suspend fun setVoiceConsent(recorderName: String, at: Instant) {
        store.edit {
            it[CONSENT_NAME] = recorderName.trim()
            it[CONSENT_AT] = at.toEpochMilli()
            it[CONSENT_VERSION] = CONSENT_TEXT_VERSION
        }
    }

    suspend fun clearVoiceConsent() {
        store.edit {
            it.remove(CONSENT_NAME)
            it.remove(CONSENT_AT)
            it.remove(CONSENT_VERSION)
        }
    }

    suspend fun setPlanShare(selection: PlanShareSelection) {
        store.edit {
            it[SHARE_ROUTE] = selection.routeChoice
            it[SHARE_ZONE_NAMES] = selection.zoneNames
            it[SHARE_ZONE_REASONS] = selection.zoneReasons
            it[SHARE_DESTINATION] = selection.destinationName
        }
    }

    /** 시연 초기화: 공유 설정과 배속만 기본값으로. 녹음 동의·시작 모드는 유지. */
    suspend fun resetDemoSettings() {
        store.edit {
            it.remove(SHARE_ROUTE)
            it.remove(SHARE_ZONE_NAMES)
            it.remove(SHARE_ZONE_REASONS)
            it.remove(SHARE_DESTINATION)
            it.remove(SPEED)
        }
    }

    /** 전체 삭제: 모든 설정 제거. 다음 실행은 시작 안내부터. */
    suspend fun clearAll() {
        store.edit { it.clear() }
    }

    companion object {
        const val DEFAULT_SPEED = 10
        val ALLOWED_SPEEDS = listOf(1, 10, 30)
        const val CONSENT_TEXT_VERSION = 1

        private val START_MODE = stringPreferencesKey("start_mode")
        private val SPEED = intPreferencesKey("playback_speed")
        private val FIXTURE_VERSION = intPreferencesKey("fixture_version")
        private val CONSENT_NAME = stringPreferencesKey("voice_consent_name")
        private val CONSENT_AT = longPreferencesKey("voice_consent_at")
        private val CONSENT_VERSION = intPreferencesKey("voice_consent_version")
        private val SHARE_ROUTE = booleanPreferencesKey("share_route_choice")
        private val SHARE_ZONE_NAMES = booleanPreferencesKey("share_zone_names")
        private val SHARE_ZONE_REASONS = booleanPreferencesKey("share_zone_reasons")
        private val SHARE_DESTINATION = booleanPreferencesKey("share_destination")
    }
}
