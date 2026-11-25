package com.idmlab.ansimgil.app

import com.idmlab.ansimgil.domain.Place
import com.idmlab.ansimgil.domain.RouteKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 이번 외출 계획. 경로를 선택하면 모의주행·도착 요약·공유가 같은 선택을 참조한다.
 * 실제 경로 자료는 TripController가 준비 시점의 스냅샷으로 가진다.
 */
data class Planning(
    val destination: Place? = null,
    /** 화면에 보여줄 목적지 이름(즐겨찾기 이름 포함). */
    val destinationLabel: String = "",
    val selectedKind: RouteKind? = null,
)

class PlanningState {
    private val _state = MutableStateFlow(Planning())
    val state: StateFlow<Planning> = _state.asStateFlow()

    fun chooseDestination(place: Place, label: String) {
        _state.value = Planning(destination = place, destinationLabel = label)
    }

    fun chooseRoute(kind: RouteKind) {
        _state.update { it.copy(selectedKind = kind) }
    }

    fun reset() {
        _state.value = Planning()
    }
}
