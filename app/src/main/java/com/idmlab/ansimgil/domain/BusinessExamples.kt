package com.idmlab.ansimgil.domain

/** 자율 운전 약속(F11). 법적 조건부 면허가 아니다. */
enum class PledgeType(val title: String, val description: String) {
    DAYTIME("낮 시간에 운전하기", "해가 있을 때만 운전해요"),
    MAX_TWO_HOURS("한 번에 2시간 넘기지 않기", "2시간마다 쉬어 가요"),
    NEAR_HOME("집 근처에서 운전하기", "정한 반경 안에서 운전해요"),
}

data class PledgeSettings(
    val enabled: Set<PledgeType> = emptySet(),
    val radiusKm: Int = 10,
)

enum class PledgeStatus(val label: String) {
    CHECKED_OK("지켰어요"),
    CHECKED_MISSED("다시 살펴봐요"),
    UNCHECKED("아직 확인하지 않았어요"),
}

object PledgeChecker {
    /**
     * 실제 측정 기록이 없거나(모의주행만 있음) 반경 약속에 필요한 위치 권한이 없으면 미확인으로 둔다.
     * 모의주행으로 약속 준수를 판정하지 않는다.
     */
    fun status(type: PledgeType, hasMeasuredTrips: Boolean, hasLocationPermission: Boolean): PledgeStatus = when {
        !hasMeasuredTrips -> PledgeStatus.UNCHECKED
        type == PledgeType.NEAR_HOME && !hasLocationPermission -> PledgeStatus.UNCHECKED
        else -> PledgeStatus.UNCHECKED // P2 실제 측정 연동 후 판정 규칙을 추가한다.
    }
}

/** 안심 노력 할인 예시 항목(F13). 독립된 예시 평가 자료이며 실제 기록과 연결하지 않는다. */
data class BenefitItem(val name: String, val maxPoints: Int, val examplePoints: Int)

data class BenefitExample(val items: List<BenefitItem>, val isExample: Boolean = true) {
    val maxTotal: Int get() = items.sumOf { it.maxPoints }
    val exampleTotal: Int get() = items.sumOf { it.examplePoints }
    fun meetsExampleThreshold(): Boolean = exampleTotal >= EXAMPLE_THRESHOLD

    companion object {
        /** 사업안의 예시 기준. 할인 확정이 아니다. */
        const val EXAMPLE_THRESHOLD = 70

        val DEMO = BenefitExample(
            listOf(
                BenefitItem("등록 구간 우회 선택", 25, 22),
                BenefitItem("위험 시간 회피", 20, 14),
                BenefitItem("개인 기준선 개선", 20, 16),
                BenefitItem("컨디션 체크 참여", 15, 12),
                BenefitItem("휴식 준수", 10, 8),
                BenefitItem("운전 중 휴대폰 미사용 (이 앱 화면 조작 기준)", 10, 8),
            ),
        )
    }
}

data class PartnerIdea(val title: String, val description: String)

object PartnerIdeas {
    val all = listOf(
        PartnerIdea("개선 노력 보상", "첫 한 달 기준선보다 나아지면 보상하는 구상이에요."),
        PartnerIdea("자율 운전 약속", "낮 시간 운전처럼 스스로 정한 약속을 지키면 추가 혜택을 주는 구상이에요."),
        PartnerIdea("경고 후 행동 조정", "주의 안내 뒤 2주 안에 운전 습관을 바꾸면 혜택을 유지하는 구상이에요."),
        PartnerIdea("교육 이수 연계", "고령 운전자 교통안전교육 이수와 연결하는 구상이에요."),
        PartnerIdea("가족 결합", "가족이 함께 가입하면 혜택을 더하는 구상이에요."),
        PartnerIdea("포인트·이동 크레딧", "운전을 줄이면 이동 서비스에 쓸 수 있는 크레딧으로 바꾸는 구상이에요."),
    )
}

/** 쉬운 주차장 예시(F14). 확인되지 않은 조건은 null(정보 없음). */
data class ParkingExample(
    val name: String,
    val entranceWidth: String?,
    val turningSpace: String?,
    val reversingBurden: String?,
    val walkMinutes: Int?,
    val frontParkingAllowed: Boolean?,
    val forwardExitPossible: Boolean?,
)

object ParkingExamples {
    val all = listOf(
        ParkingExample("예시 병원 지상 주차장", "넓음", "넉넉함", "낮음", 2, true, true),
        ParkingExample("예시 공영 주차장", "보통", "보통", "보통", 6, true, null),
        ParkingExample("예시 상가 지하 주차장", "좁음", null, "높음", 4, null, false),
    )
}

data class ProductExample(
    val name: String,
    val description: String,
    /** 예시 가격(원). 실제 판매가가 아니다. */
    val examplePriceWon: Int?,
)

object StoreExamples {
    val products = listOf(
        ProductExample("어르신 운전 중 차량 스티커", "뒤 차량에 천천히 운전 중임을 알리는 반사 스티커 예시예요.", 9_900),
        ProductExample("페달 구분 스티커", "가속·브레이크 페달 위치를 색과 글자로 구분하는 스티커 예시예요.", 6_900),
        ProductExample("큰 글씨 차량용 휴대폰 거치대", "화면을 눈높이에 고정하는 거치대 예시예요.", null),
    )
}

/** 구독 구상(F12). 노션 사업안: 1개월 무료 후 월 5,900원. 실제 청구 없음. */
object SubscriptionPlan {
    const val FREE_MONTHS = 1
    const val MONTHLY_PRICE_WON = 5_900
    val features = listOf(
        "주의 구간 등록과 우회 경로 비교",
        "1km·500m·200m 미리 안내와 가족 음성",
        "출발 시간 추천과 컨디션 체크",
        "개인 기준선 비교와 월간 요약",
        "가족에게 보낼 내용 직접 선택",
    )
}

fun formatWon(won: Int): String = "%,d원".format(won)
