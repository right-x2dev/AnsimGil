package com.idmlab.ansimgil.feature.zones

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.idmlab.ansimgil.app.AppContainer
import com.idmlab.ansimgil.data.SaveResult
import com.idmlab.ansimgil.domain.CautionZone
import com.idmlab.ansimgil.domain.DataOrigin
import com.idmlab.ansimgil.domain.DemoScenario
import com.idmlab.ansimgil.domain.DiagramPoint
import com.idmlab.ansimgil.domain.Geometry
import com.idmlab.ansimgil.domain.VoiceChoice
import com.idmlab.ansimgil.domain.ZoneField
import com.idmlab.ansimgil.domain.ZoneLocation
import com.idmlab.ansimgil.domain.ZoneReason
import com.idmlab.ansimgil.domain.ZoneRules
import com.idmlab.ansimgil.domain.validateZoneDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

data class ZoneDraft(
    val loading: Boolean = false,
    val existingId: String? = null,
    val createdAt: Instant? = null,
    val origin: DataOrigin = DataOrigin.SELF_REPORTED,
    val name: String = "",
    val point: DiagramPoint? = null,
    val radius: Double = ZoneRules.DEFAULT_RADIUS,
    val reason: ZoneReason = ZoneReason.NARROW_VIEW,
    val customReason: String = "",
    val memo: String = "",
    val avoidEnabled: Boolean = true,
    val guidanceEnabled: Boolean = true,
    val voiceChoice: VoiceChoice = VoiceChoice.DEFAULT,
    val errors: Map<ZoneField, String> = emptyMap(),
    val saving: Boolean = false,
    val saveError: String? = null,
    val saved: Boolean = false,
    val deleted: Boolean = false,
    val locationHint: String? = null,
)

/** 저장 버튼을 눌러야만 반영한다. 취소하면 원본을 그대로 둔다. */
class ZoneEditViewModel(
    private val container: AppContainer,
    zoneId: String?,
) : ViewModel() {

    private val _draft = MutableStateFlow(ZoneDraft(loading = zoneId != null))
    val draft: StateFlow<ZoneDraft> = _draft.asStateFlow()

    init {
        if (zoneId != null) {
            viewModelScope.launch {
                val z = container.zoneRepository.get(zoneId)
                _draft.value = if (z == null) {
                    ZoneDraft(saveError = "이 구간을 찾지 못했어요")
                } else {
                    ZoneDraft(
                        existingId = z.id,
                        createdAt = z.createdAt,
                        origin = z.origin,
                        name = z.name,
                        point = z.diagramPoint,
                        radius = z.radiusMeters,
                        reason = z.reason,
                        customReason = z.customReason.orEmpty(),
                        memo = z.memo,
                        avoidEnabled = z.avoidEnabled,
                        guidanceEnabled = z.guidanceEnabled,
                        voiceChoice = z.voiceChoice,
                    )
                }
            }
        }
    }

    fun setName(v: String) = _draft.update { it.copy(name = v.take(ZoneRules.NAME_MAX), errors = it.errors - ZoneField.NAME) }
    fun setRadius(v: Double) = _draft.update { it.copy(radius = v.coerceIn(ZoneRules.MIN_RADIUS, ZoneRules.MAX_RADIUS)) }
    fun setReason(v: ZoneReason) = _draft.update { it.copy(reason = v, errors = it.errors - ZoneField.CUSTOM_REASON) }
    fun setCustomReason(v: String) = _draft.update { it.copy(customReason = v.take(ZoneRules.CUSTOM_REASON_MAX)) }
    fun setMemo(v: String) = _draft.update { it.copy(memo = v.take(ZoneRules.MEMO_MAX)) }
    fun setAvoid(v: Boolean) = _draft.update { it.copy(avoidEnabled = v) }
    fun setGuidance(v: Boolean) = _draft.update { it.copy(guidanceEnabled = v) }
    fun setVoice(v: VoiceChoice) = _draft.update { it.copy(voiceChoice = v) }

    /** 도로 그림을 누른 위치를 가장 가까운 도로 위로 맞춘다. 도로에서 너무 멀면 다시 고르게 한다. */
    fun tapDiagram(p: DiagramPoint) {
        var best: DiagramPoint? = null
        var bestDist = Double.MAX_VALUE
        DemoScenario.roadPolylines.forEach { line ->
            val proj = Geometry.project(line, p)
            if (proj.distanceMeters < bestDist) {
                bestDist = proj.distanceMeters
                best = Geometry.pointAt(line, proj.alongMeters)
            }
        }
        val snapped = best
        if (snapped == null || bestDist > SNAP_LIMIT_METERS) {
            _draft.update { it.copy(locationHint = "도로 선 위를 눌러 주세요") }
            return
        }
        val rounded = DiagramPoint(Math.round(snapped.x / 10.0) * 10.0, Math.round(snapped.y / 10.0) * 10.0)
        _draft.update { it.copy(point = rounded, locationHint = null, errors = it.errors - ZoneField.LOCATION) }
    }

    fun useExampleLocation() {
        _draft.update {
            it.copy(
                point = DemoScenario.J01_POINT,
                name = it.name.ifBlank { DemoScenario.J01_NAME },
                locationHint = null,
                errors = it.errors - ZoneField.LOCATION - ZoneField.NAME,
            )
        }
    }

    fun save() {
        val d = _draft.value
        if (d.saving) return
        val errors = validateZoneDraft(d.name, d.point?.let { ZoneLocation.Diagram(it) }, d.reason, d.customReason, d.memo)
        if (errors.isNotEmpty()) {
            _draft.update { it.copy(errors = errors, saveError = null) }
            return
        }
        val point = d.point ?: return
        val now = container.clock.now()
        val zone = CautionZone(
            id = d.existingId ?: container.zoneRepository.newId(),
            name = d.name.trim(),
            location = ZoneLocation.Diagram(point),
            radiusMeters = d.radius,
            reason = d.reason,
            customReason = if (d.reason == ZoneReason.CUSTOM) d.customReason.trim() else null,
            memo = d.memo.trim(),
            avoidEnabled = d.avoidEnabled,
            guidanceEnabled = d.guidanceEnabled,
            voiceChoice = d.voiceChoice,
            origin = d.origin,
            createdAt = d.createdAt ?: now,
            updatedAt = now,
        )
        _draft.update { it.copy(saving = true, saveError = null) }
        viewModelScope.launch {
            when (val r = container.zoneRepository.save(zone)) {
                SaveResult.Saved -> _draft.update { it.copy(saving = false, saved = true) }
                is SaveResult.Failed -> _draft.update { it.copy(saving = false, saveError = r.message) }
            }
        }
    }

    fun delete() {
        val id = _draft.value.existingId ?: return
        viewModelScope.launch {
            if (container.zoneRepository.delete(id)) {
                _draft.update { it.copy(deleted = true) }
            } else {
                _draft.update { it.copy(saveError = "삭제하지 못했어요. 다시 시도해 주세요") }
            }
        }
    }

    companion object {
        const val SNAP_LIMIT_METERS = 450.0
    }
}
