package com.idmlab.ansimgil.service.report

import com.idmlab.ansimgil.domain.RouteKind

/** 공유 항목. 기본값은 모두 꺼짐. 목적지 이름은 별도 항목으로 자동 포함하지 않는다. */
data class PlanShareSelection(
    val routeChoice: Boolean = false,
    val zoneNames: Boolean = false,
    val zoneReasons: Boolean = false,
    val destinationName: Boolean = false,
) {
    val anySelected: Boolean get() = routeChoice || zoneNames || zoneReasons || destinationName
}

/** 공유 원본. 이 객체는 앱 안에서만 쓰고 그대로 내보내지 않는다. */
data class PlanShareSource(
    val routeKind: RouteKind,
    val destinationName: String,
    val avoidedZones: List<Pair<String, String>>,
)

/** 허용 목록으로 새로 만든 공유 자료. 미리보기와 실제 공유가 같은 값을 쓴다. */
data class SharePayload(val lines: List<String>) {
    val text: String get() = lines.joinToString("\n")
}

object ShareComposer {
    /** 아무 항목도 고르지 않으면 null(외부 출력 없음). */
    fun composePlan(selection: PlanShareSelection, source: PlanShareSource): SharePayload? {
        if (!selection.anySelected) return null
        val lines = mutableListOf<String>()
        if (selection.routeChoice) {
            val where = if (selection.destinationName) "${source.destinationName} 갈 때는" else "다음 외출 때는"
            val sentence = when (source.routeKind) {
                RouteKind.AVOIDANCE ->
                    if (selection.zoneNames && source.avoidedZones.isNotEmpty()) {
                        "$where ${source.avoidedZones.joinToString(", ") { "'${it.first}'" }}을(를) 피해서 가기로 했어요."
                    } else {
                        "$where 등록한 주의 구간을 피해서 가기로 했어요."
                    }
                RouteKind.BASELINE ->
                    if (selection.zoneNames && source.avoidedZones.isNotEmpty()) {
                        "$where 기존 경로로 가면서 ${source.avoidedZones.joinToString(", ") { "'${it.first}'" }} 앞에서 미리 안내를 받기로 했어요."
                    } else {
                        "$where 기존 경로로 가면서 미리 안내를 받기로 했어요."
                    }
            }
            lines += sentence
        } else if (selection.destinationName) {
            lines += "목적지: ${source.destinationName}"
        }
        if (selection.zoneNames && !selection.routeChoice && source.avoidedZones.isNotEmpty()) {
            lines += "주의 구간: " + source.avoidedZones.joinToString(", ") { it.first }
        }
        if (selection.zoneReasons && source.avoidedZones.isNotEmpty()) {
            lines += "주의하는 이유: " + source.avoidedZones.map { it.second }.distinct().joinToString(", ")
        }
        if (lines.isEmpty()) return null
        return SharePayload(lines)
    }
}
