package com.idmlab.ansimgil.service.report

import com.idmlab.ansimgil.domain.BaselineComparison
import com.idmlab.ansimgil.domain.MetricChange
import com.idmlab.ansimgil.domain.RouteKind
import java.util.Locale

/** 공유 항목. 기본값은 모두 꺼짐. 목적지 이름·월간 요약 등은 각각 별도 항목으로 자동 포함하지 않는다. */
data class PlanShareSelection(
    val routeChoice: Boolean = false,
    val zoneNames: Boolean = false,
    val zoneReasons: Boolean = false,
    val destinationName: Boolean = false,
    val monthlySummary: Boolean = false,
    val periodChange: Boolean = false,
) {
    val anyPlanSelected: Boolean get() = routeChoice || zoneNames || zoneReasons || destinationName
    val anyReportSelected: Boolean get() = monthlySummary || periodChange
    val anySelected: Boolean get() = anyPlanSelected || anyReportSelected
}

/** 공유 원본. 이 객체는 앱 안에서만 쓰고 그대로 내보내지 않는다. */
data class PlanShareSource(
    val routeKind: RouteKind,
    val destinationName: String,
    /** 이 계획과 관련된 구간(우회 경로면 피한 구간, 기존 경로면 지나는 구간): 이름 to 이유. */
    val avoidedZones: List<Pair<String, String>>,
)

/** 월간 리포트 원본. 출처 표시(예시 자료/실제 기록)를 함께 둔다. */
data class ReportShareSource(
    val originLabel: String,
    val comparison: BaselineComparison.Compared,
)

/** 허용 목록으로 새로 만든 공유 자료. 미리보기와 실제 공유가 같은 값을 쓴다. */
data class SharePayload(val lines: List<String>) {
    val text: String get() = lines.joinToString("\n")
}

object ShareComposer {

    /** 아무 항목도 고르지 않으면 null(외부 출력 없음). */
    fun composePlan(selection: PlanShareSelection, source: PlanShareSource): SharePayload? =
        compose(selection, source, null)

    /**
     * 선택한 필드만 골라 새 문장을 만든다. 원본 객체 전체를 만든 뒤 화면에서 숨기는 방식을 쓰지 않는다.
     * 원본이 없는 항목은 선택해도 출력하지 않는다.
     */
    fun compose(selection: PlanShareSelection, plan: PlanShareSource?, report: ReportShareSource?): SharePayload? {
        if (!selection.anySelected) return null
        val lines = mutableListOf<String>()
        if (plan != null) lines += planLines(selection, plan)
        if (report != null) lines += reportLines(selection, report)
        if (lines.isEmpty()) return null
        return SharePayload(lines)
    }

    private fun planLines(selection: PlanShareSelection, source: PlanShareSource): List<String> {
        val lines = mutableListOf<String>()
        val names = source.avoidedZones.joinToString(", ") { "'${it.first}'" }
        if (selection.routeChoice) {
            val where = if (selection.destinationName) "${source.destinationName} 갈 때는" else "다음 외출 때는"
            lines += when (source.routeKind) {
                RouteKind.AVOIDANCE ->
                    if (selection.zoneNames && source.avoidedZones.isNotEmpty()) "$where ${names}을(를) 피해서 가기로 했어요."
                    else "$where 등록한 주의 구간을 피해서 가기로 했어요."
                RouteKind.BASELINE ->
                    if (selection.zoneNames && source.avoidedZones.isNotEmpty()) "$where 기존 경로로 가면서 $names 앞에서 미리 안내를 받기로 했어요."
                    else "$where 기존 경로로 가면서 미리 안내를 받기로 했어요."
            }
        } else if (selection.destinationName) {
            lines += "목적지: ${source.destinationName}"
        }
        if (selection.zoneNames && !selection.routeChoice && source.avoidedZones.isNotEmpty()) {
            lines += "주의 구간: " + source.avoidedZones.joinToString(", ") { it.first }
        }
        if (selection.zoneReasons && source.avoidedZones.isNotEmpty()) {
            lines += "주의하는 이유: " + source.avoidedZones.map { it.second }.distinct().joinToString(", ")
        }
        return lines
    }

    private fun reportLines(selection: PlanShareSelection, source: ReportShareSource): List<String> {
        val lines = mutableListOf<String>()
        val c = source.comparison
        if (selection.monthlySummary) {
            val night = c.recent.nightRatio?.let { " · 야간 주행 ${pct(it * 100)}" } ?: ""
            lines += "${c.recent.label} 운전 요약(${source.originLabel}): 주행 ${km(c.recent.distanceKm)}$night"
        }
        if (selection.periodChange) {
            c.metrics.forEach { m ->
                lines += "${m.name}: " + describeChange(m.change, m.previousPer100, m.recentPer100)
            }
        }
        return lines
    }

    fun describeChange(change: MetricChange, prevPer100: Double?, recentPer100: Double?): String = when (change) {
        MetricChange.InsufficientData -> "비교할 기록이 아직 부족해요"
        MetricChange.NewThisPeriod -> "이번 기간에 기록이 생겼어요"
        MetricChange.NoneBoth -> "두 기간 모두 기록이 없어요"
        is MetricChange.Percent -> {
            val dir = if (change.value < 0) "줄었어요" else if (change.value > 0) "늘었어요" else "같아요"
            val detail = if (prevPer100 != null && recentPer100 != null) "100km당 ${num(prevPer100)}회 → ${num(recentPer100)}회, " else ""
            "$detail${pct(kotlin.math.abs(change.value))} $dir"
        }
    }

    private fun num(v: Double): String =
        if (v == Math.rint(v)) String.format(Locale.KOREA, "%.0f", v) else String.format(Locale.KOREA, "%.1f", v)

    private fun pct(v: Double): String = String.format(Locale.KOREA, "%.1f%%", v).replace(".0%", "%")

    private fun km(v: Double): String = String.format(Locale.KOREA, "%.0fkm", v)
}
