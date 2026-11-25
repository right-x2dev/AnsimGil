package com.idmlab.ansimgil.feature.planning

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.idmlab.ansimgil.app.AppContainer
import com.idmlab.ansimgil.domain.AvoidanceStatus
import com.idmlab.ansimgil.domain.CautionZone
import com.idmlab.ansimgil.domain.DemoScenario
import com.idmlab.ansimgil.domain.RouteComparator
import com.idmlab.ansimgil.domain.RouteComparison
import com.idmlab.ansimgil.domain.RouteKind
import com.idmlab.ansimgil.domain.RoutePlan
import com.idmlab.ansimgil.service.route.RouteResult
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.ExperimentalCoroutinesApi

sealed interface CompareUiState {
    data object Loading : CompareUiState
    data object NoDestination : CompareUiState
    data class NoRoute(val message: String) : CompareUiState
    data class Ready(
        val destinationLabel: String,
        val comparison: RouteComparison,
        val zones: List<CautionZone>,
    ) : CompareUiState
}

/** 구간을 추가·수정·삭제하면 경로 결과를 즉시 다시 계산한다. */
@OptIn(ExperimentalCoroutinesApi::class)
class CompareViewModel(private val container: AppContainer) : ViewModel() {

    val state: StateFlow<CompareUiState> =
        combine(container.zoneRepository.zones, container.planning.state) { zones, planning -> zones to planning }
            .mapLatest { (zones, planning) ->
                val dest = planning.destination ?: return@mapLatest CompareUiState.NoDestination
                when (val r = container.routeProvider.candidates(DemoScenario.HOME.id, dest.id)) {
                    is RouteResult.NoRouteData -> CompareUiState.NoRoute(r.message)
                    is RouteResult.Failure -> CompareUiState.NoRoute(r.message)
                    is RouteResult.Success -> {
                        val cmp = RouteComparator.compare(r.candidates, zones)
                        if (cmp == null) CompareUiState.NoRoute("경로를 찾지 못했어요") else CompareUiState.Ready(planning.destinationLabel, cmp, zones)
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CompareUiState.Loading)

    /** 경로를 고르면 모의주행을 준비한다. 이후 화면은 같은 계획을 참조한다. */
    suspend fun choose(plan: RoutePlan, zones: List<CautionZone>, label: String) {
        val speed = container.settingsRepository.settings.first().playbackSpeed
        container.planning.chooseRoute(plan.kind)
        container.tripController.prepare(plan, zones, label, speed)
    }

    fun avoidancePlan(cmp: RouteComparison): RoutePlan? = (cmp.avoidance as? AvoidanceStatus.Found)?.plan

    fun planFor(cmp: RouteComparison, kind: RouteKind): RoutePlan? =
        if (kind == RouteKind.BASELINE) cmp.baseline else avoidancePlan(cmp)
}
