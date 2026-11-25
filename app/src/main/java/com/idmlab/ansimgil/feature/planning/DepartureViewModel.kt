package com.idmlab.ansimgil.feature.planning

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.idmlab.ansimgil.app.AppContainer
import com.idmlab.ansimgil.data.SaveResult
import com.idmlab.ansimgil.domain.AvoidanceStatus
import com.idmlab.ansimgil.domain.ConditionAnswers
import com.idmlab.ansimgil.domain.ConditionQuestion
import com.idmlab.ansimgil.domain.DemoScenario
import com.idmlab.ansimgil.domain.DepartureAdvisor
import com.idmlab.ansimgil.domain.DepartureResult
import com.idmlab.ansimgil.domain.RouteComparator
import com.idmlab.ansimgil.domain.RouteKind
import com.idmlab.ansimgil.service.route.RouteResult
import com.idmlab.ansimgil.service.weather.WeatherResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

data class DepartureUiState(
    val loading: Boolean = true,
    val departure: Instant,
    val destinationLabel: String = "",
    val routeTitle: String = "",
    val routeMinutes: Int = 0,
    val result: DepartureResult? = null,
    val sunset: Instant? = null,
    val answers: Map<ConditionQuestion, Int?> = ConditionQuestion.entries.associateWith { null },
    val conditionSaved: ConditionAnswers? = null,
    val message: String? = null,
)

/** 출발 준비(F08). 날씨는 예시 제공자에서 받으며 화면에 '예시 날씨'로 표시한다. */
class DepartureViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(DepartureUiState(departure = roundUp(container.clock.now())))
    val state: StateFlow<DepartureUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { loadRoute() }
    }

    private suspend fun loadRoute() {
        val planning = container.planning.state.value
        val dest = planning.destination ?: DemoScenario.HOSPITAL
        val label = planning.destinationLabel.ifBlank { dest.name }
        // 목적지를 아직 고르지 않았으면 예시 병원으로 계획을 잡아 이후 경로 비교와 같은 목적지를 쓰게 한다.
        if (planning.destination == null) container.planning.chooseDestination(dest, label)
        val zones = container.zoneRepository.zones.first()
        val result = container.routeProvider.candidates(DemoScenario.HOME.id, dest.id)
        if (result !is RouteResult.Success) {
            _state.update { it.copy(loading = false, destinationLabel = label, message = "이 목적지는 아직 예시 경로가 없어요") }
            return
        }
        val cmp = RouteComparator.compare(result.candidates, zones)
        if (cmp == null) {
            _state.update { it.copy(loading = false, destinationLabel = label, message = "경로를 찾지 못했어요") }
            return
        }
        val avoid = (cmp.avoidance as? AvoidanceStatus.Found)?.plan
        val plan = when (planning.selectedKind) {
            RouteKind.BASELINE -> cmp.baseline
            RouteKind.AVOIDANCE -> avoid ?: cmp.baseline
            null -> avoid ?: cmp.baseline
        }
        _state.update {
            it.copy(loading = false, destinationLabel = label, routeTitle = plan.kind.title, routeMinutes = plan.minutes)
        }
        recompute()
    }

    fun shift(minutes: Long) {
        _state.update { it.copy(departure = it.departure.plus(Duration.ofMinutes(minutes))) }
        viewModelScope.launch { recompute() }
    }

    fun setNow() {
        _state.update { it.copy(departure = roundUp(container.clock.now())) }
        viewModelScope.launch { recompute() }
    }

    fun setDeparture(instant: Instant) {
        _state.update { it.copy(departure = instant) }
        viewModelScope.launch { recompute() }
    }

    private suspend fun recompute() {
        val s = _state.value
        if (s.routeMinutes <= 0) return
        val date = DepartureAdvisor.localDateOf(s.departure, container.clock.zone)
        val weather = when (val w = container.weatherProvider.forecast(date)) {
            is WeatherResult.Available -> w.info
            is WeatherResult.Unavailable -> null
        }
        val result = DepartureAdvisor.advise(s.departure, s.routeMinutes, weather, container.clock.now())
        _state.update { it.copy(result = result, sunset = weather?.sunset) }
    }

    fun answer(q: ConditionQuestion, index: Int) {
        _state.update { it.copy(answers = it.answers + (q to index), conditionSaved = null) }
    }

    fun saveCondition(skip: Boolean) {
        val answers = if (skip) ConditionAnswers.skippedAll() else ConditionAnswers(_state.value.answers, skipped = false)
        viewModelScope.launch {
            when (val r = container.conditionRepository.save(answers, container.clock.now())) {
                SaveResult.Saved -> _state.update {
                    it.copy(conditionSaved = answers, message = if (skip) "컨디션 체크를 건너뛰었어요" else "컨디션 체크를 저장했어요")
                }
                is SaveResult.Failed -> _state.update { it.copy(message = r.message) }
            }
        }
    }

    companion object {
        /** 다음 10분 단위로 올린다. */
        fun roundUp(t: Instant): Instant {
            val m = t.truncatedTo(ChronoUnit.MINUTES)
            val epochMin = m.epochSecond / 60
            val rem = epochMin % 10
            return if (rem == 0L) m else m.plus(Duration.ofMinutes(10 - rem))
        }
    }
}
