package com.idmlab.ansimgil.service.location

import com.idmlab.ansimgil.domain.DiagramPoint
import com.idmlab.ansimgil.domain.GeoPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 위치 표본. 모의 위치와 실제 위치를 같은 스트림 형태로 제공한다. 출처를 섞지 않도록 종류를 구분한다. */
sealed interface LocationSample {
    val timeMillis: Long

    /** 모의주행 위치(도식 좌표). 실제 GPS로 표시하지 않는다. */
    data class Simulated(val point: DiagramPoint, val alongMeters: Double, override val timeMillis: Long) : LocationSample

    /** 실제 위치(P2). 정확도·속도 유효성을 함께 둔다. */
    data class Measured(
        val point: GeoPoint,
        val accuracyMeters: Float?,
        val speedMps: Float?,
        override val timeMillis: Long,
    ) : LocationSample
}

interface LocationProvider {
    val samples: Flow<LocationSample>
}

/** 모의주행 진행 거리에서 도식 위치를 만드는 제공자. */
class SimulatedLocationProvider(
    private val route: List<DiagramPoint>,
    progressMeters: Flow<Pair<Double, Long>>,
) : LocationProvider {
    override val samples: Flow<LocationSample> = progressMeters.map { (along, t) ->
        LocationSample.Simulated(com.idmlab.ansimgil.domain.Geometry.pointAt(route, along), along, t)
    }
}

// 실제 위치(LocationManager) 제공자는 P2에서 추가한다. 앱 화면 사용 중 위치부터 구현하고
// ACCESS_BACKGROUND_LOCATION은 요청하지 않는다.
