package com.idmlab.ansimgil.app

import android.content.Context
import com.idmlab.ansimgil.data.AppDatabase
import com.idmlab.ansimgil.data.ConditionRepository
import com.idmlab.ansimgil.data.FavoriteRepository
import com.idmlab.ansimgil.data.SettingsRepository
import com.idmlab.ansimgil.data.TripRepository
import com.idmlab.ansimgil.data.VoiceRepository
import com.idmlab.ansimgil.data.ZoneRepository
import com.idmlab.ansimgil.data.settingsDataStore
import com.idmlab.ansimgil.domain.AppClock
import com.idmlab.ansimgil.domain.SystemAppClock
import com.idmlab.ansimgil.service.audio.AudioService
import com.idmlab.ansimgil.service.route.FixtureRouteProvider
import com.idmlab.ansimgil.service.route.RouteProvider
import com.idmlab.ansimgil.service.simulation.TripController
import com.idmlab.ansimgil.service.weather.ExampleWeatherProvider
import com.idmlab.ansimgil.service.weather.WeatherProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import java.io.File

/** 수동 의존성 조립. 앱 전체에서 하나만 만든다. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val clock: AppClock = SystemAppClock()
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val io = Dispatchers.IO

    private val database = AppDatabase.build(appContext)

    val zoneRepository = ZoneRepository(database.zoneDao(), io)
    val favoriteRepository = FavoriteRepository(database.favoriteDao(), io)
    val tripRepository = TripRepository(database.tripDao(), io)
    val voiceRepository = VoiceRepository(database.voiceClipDao(), File(appContext.filesDir, VOICE_DIR), io)
    val settingsRepository = SettingsRepository(appContext.settingsDataStore)
    val conditionRepository = ConditionRepository(database.conditionDao(), io)

    val routeProvider: RouteProvider = FixtureRouteProvider()
    /** P2에서 실제 제공자로 바꿀 때도 화면은 isExample로 '예시 날씨' 표시를 결정한다. */
    val weatherProvider: WeatherProvider = ExampleWeatherProvider(clock)
    val audioService = AudioService(appContext, voiceRepository, appScope)
    val tripController = TripController(appScope, audioService, tripRepository, clock)
    val planning = PlanningState()

    /** 시연 초기화: 시연용 구간·주행·즐겨찾기·공유 설정을 되돌린다. 사용자가 녹음한 음성은 보존한다. */
    suspend fun resetDemo() {
        tripController.clear()
        audioService.stopAll()
        zoneRepository.deleteDemoZones()
        tripRepository.deleteSimulationTrips()
        favoriteRepository.deleteAll()
        settingsRepository.resetDemoSettings()
        planning.reset()
    }

    /** 전체 삭제: 기록·설정·음성 파일·임시 공유 파일까지 지운다. 다음 실행에 예시 자료를 다시 넣지 않는다. */
    suspend fun deleteEverything() {
        tripController.clear()
        audioService.stopAll()
        withContext(io) {
            database.clearAllTables()
            File(appContext.filesDir, VOICE_DIR).deleteRecursively()
            File(appContext.cacheDir, SHARE_DIR).deleteRecursively()
        }
        settingsRepository.clearAll()
        planning.reset()
    }

    companion object {
        const val VOICE_DIR = "voice"
        const val SHARE_DIR = "share"
    }
}
