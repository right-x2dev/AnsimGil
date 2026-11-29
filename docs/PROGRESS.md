# 진행 기록

'실제 실행함'과 '실행하지 못함/사용자 요청'을 구분해 적는다.

## 2026-11-25 · 1단계 환경 확인 + P0 코드 작성 (Claude, 클라우드 Cowork 세션)

### 환경 확인 결과
- Windows x64, 사용자 폴더 `C:\Users\User`. Android Studio·Android SDK 설치 흔적 없음. 기존 안심길 프로젝트 없음. Claude Code CLI 설치 흔적 있음(`~\.local\share\claude`).
- 작성 환경(클라우드 리눅스)과 노트북 연결 경로 모두 maven.google.com·dl.google.com·Maven Central·services.gradle.org 접속이 정책으로 막혀 **Android Gradle 빌드 불가**. Windows 명령(`.\gradlew.bat`, adb)도 이 세션에서 실행 불가.
- 사용자가 외출 중이라 노트북 조작 불가 → 코드 작성을 먼저 진행.

### 만든 것
- 프로젝트 전체: Gradle Kotlin DSL, 버전 카탈로그, Gradle Wrapper(9.6.0 지정, gradle-wrapper.jar 포함), 매니페스트, 리소스, 번들 음원 10개.
- Android Studio 마법사를 쓰지 않고 Compose Empty Activity 템플릿과 같은 구조로 직접 작성.
- P0 흐름: 시작 안내 → 홈 → 목적지 → 주의 구간 등록(Room) → 경로 비교(R01/R02) → 모의주행(상태 기계·배속·일시정지) → 안내 엔진(1km/500m/200m, 1회, 우회 억제) → 음성(가족 녹음 → 기기 TTS → 번들 음원 대체, 오디오 포커스) → 도착 기록(1회 저장) → 이동 계획 공유(허용 목록).
- 설정: 배속, 권한 상태, 시연 초기화, 전체 삭제. 자동 백업 제외.

### 실제로 실행한 시험
| 명령 | 결과 |
|---|---|
| `kotlinc 2.2.20`으로 domain/*.kt + ShareComposer.kt + test/*.kt 컴파일 | 성공 |
| `java org.junit.runner.JUnitCore` (JUnit 4.13.2) 3개 시험 클래스 | **27개 통과** |

시험 범위: T04(경로 도형), T05(8.2/9.5km·18/24분·추가 6분), T06(우회 경로에서 J01 안내 없음), T07(단계별 1회·경계 흔들림), T08(위치 도약 시 지난 안내 생략), T09(상태 전이), T17·T18(공유 필드 누출), 구간 입력 검사, 여러 구간 모두 우회 확인.

### 실행하지 못한 것 (완료 아님)
- `.\gradlew.bat assembleDebug` / `testDebugUnitTest` / `lintDebug` / `connectedDebugAndroidTest` — **미실행**
- Android·Compose 코드 컴파일 — **미확인** (오류가 있을 수 있음)
- 라이브러리 버전 실제 존재·호환 — **미확인** (README 버전 표 참고)
- APK — **없음**
- 실기기·에뮬레이터 실행, 음성 재생, 녹음 — **미확인**

### 남은 일 (다음 세션 순서)
1. Windows에서 Android Studio로 프로젝트 열기 → Gradle 동기화 → 버전 오류 수정.
2. `.\gradlew.bat assembleDebug` 컴파일 오류 수정 → APK 생성.
3. `testDebugUnitTest`, `lintDebug` 실행·수정.
4. 실기기 설치, 장면 A·B 확인, T01~T23 기록.
5. P1 화면 실기기 확인 → P2(실제 위치·지도·날씨) 비용·범위 설명 후 결정.

### 사용자가 할 일
- 노트북: Android Studio 설치(Standard), 프로젝트 열기.
- 휴대폰: 개발자 옵션·USB 디버깅 켜기, 연결 시 허용.
- (선택) 클라우드에서 빌드하려면 조직 관리자 설정의 코드 실행 허용 도메인에 maven.google.com, dl.google.com, repo.maven.apache.org, repo1.maven.org, plugins.gradle.org, plugins-artifacts.gradle.org, services.gradle.org, downloads.gradle.org 추가.

## 2026-11-26 · P1 코드 작성 (Claude, 클라우드 Cowork 세션)

사용자 요청: 노트북 없이 P1 기능 추가. 네트워크는 여전히 막혀 Gradle 빌드 불가.

### 만든 것
- domain: `Departure.kt`(출발 추천·컨디션·휴식 안내), `Baseline.kt`(기준선 비교·예시 기록), `BusinessExamples.kt`(운전 약속·예시 점수·주차장·용품·구독 구상)
- service: `ExampleWeatherProvider`(예시 날씨), `ShareComposer`에 월간 요약·기간 변화 항목 추가
- data: `condition_checks` 테이블(Room, DB 버전 1 유지 — 아직 설치된 적 없음), 운전 약속·공유 항목 DataStore 키
- 화면: 출발 준비, 내 기록(기준선·예시 비교·컨디션), 가족 공유(리포트 항목·가족 보기 예시), 운전 약속, 요금제 안내, 안심 노력 혜택, 쉬운 주차장, 안전용품·이동 지원. 더보기 메뉴 정리
- 길안내: 연속 운전 2시간 휴식 안내(1회) + 시연 도구, 번들 음원 1개 추가
- 노션 '기능·차별점' 페이지를 참고해 문구 방향을 맞춤. 명세서와 다른 표현(예: 인지능력 향상)은 명세서 기준으로 쓰지 않음

### 실제로 실행한 시험
| 명령 | 결과 |
|---|---|
| kotlinc 2.2.20: domain + report + weather/route/location 제공자 + test 컴파일 | 성공 |
| JUnit 4.13.2: 4개 시험 클래스 | **43개 통과** (P1 16개 추가: T14 자정·일몰·과거 시각, T15 거리 보정·0km·기준 0회, T16 출처 혼합 거부, T18 리포트 필드) |

### 실행하지 못한 것
- Gradle 빌드·Lint·기기 시험·APK — 미실행. Compose 화면 코드 컴파일 미확인.

## 2026-11-26 · 첫 빌드 대비 점검

- 네트워크 재확인: 여전히 차단(빌드 불가).
- 화면·Android 코드 정밀 점검(API 서명, import, Lint 오류 가능성). 수정: 녹음 시작 전 마이크 권한 확인 추가(VoiceRecorder).
- 이 점검은 사람이 읽는 검토이며 컴파일을 대신하지 않는다.

## 2026-11-27 · 첫 Gradle 빌드·단위 시험·Lint (Claude Code, Windows 노트북 로컬)

### 환경 점검 (실제 실행함)
| 항목 | 결과 |
|---|---|
| OS | Windows 11 Home 10.0.26200, x64, 메모리 16GB, C: 여유 약 131GB |
| JDK | Android Studio 내장 JBR `openjdk 25.0.4` (`C:\Program Files\Android\Android Studio\jbr`) |
| Android SDK | `%LOCALAPPDATA%\Android\Sdk` — platforms `android-37.0`, build-tools `36.0.0`·`37.0.0`, platform-tools 있음 |
| Gradle | Wrapper 9.6.0 배포본 내려받아져 있음 |
| 네트워크 | 이 노트북에서는 Google Maven·Maven Central 접속 가능(의존성 내려받기 성공) |

버전 카탈로그(AGP 9.5.0, Kotlin 2.4.20, KSP 2.3.7, Compose BOM 2026.09.00, Room 2.8.5 등)는 **바꾸지 않았고** 그대로 모두 내려받아져 빌드됨.

### 실제로 실행한 명령과 결과
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleDebug        # 1회차
.\gradlew.bat assembleDebug        # 2회차(경고 정리 후)
.\gradlew.bat testDebugUnitTest
.\gradlew.bat lintDebug
```
| 명령 | 결과 |
|---|---|
| `assembleDebug` 1회차 | **BUILD SUCCESSFUL** (1분 8초). 컴파일 오류 없음. Kotlin 경고 1개: `DriveScreen.kt:119` 조건이 항상 참 |
| 수정 | `DriveScreen.kt:119` `if (cueVisible && cue != null)` → `if (cueVisible)` (`cueVisible` 안에 이미 null 확인이 있음) |
| `assembleDebug` 2회차 | **BUILD SUCCESSFUL**, Kotlin 경고 0. APK `app\build\outputs\apk\debug\app-debug.apk` (약 14MB) |
| `testDebugUnitTest` | **BUILD SUCCESSFUL. 43개 통과, 실패 0** (GuidanceEngineTest 11, P1LogicTest 16, RouteAndGeometryTest 11, TripAndShareTest 5) |
| `lintDebug` | **BUILD SUCCESSFUL. 오류 0, 경고 7** (보고서 `app\build\reports\lint-results-debug.html`) |

Lint 경고 7개 (그대로 둠):
- 버전 안내 4개: Gradle 9.9.2, AGP 9.5.3, Compose BOM 2026.11.01, Kotlin compose 플러그인 2.4.21이 나와 있음. 현재 조합으로 빌드·시험이 통과했으므로 올리지 않음(올리면 README 버전 표 갱신과 재검증 필요).
- `VoiceViewModel.kt:145` EmptySuperCall(`super.onCleared()` 호출 불필요) — 동작 영향 없음.
- `res/mipmap-anydpi-v26` ObsoleteSdkInt(minSdk 26이라 `-v26` 불필요) — 동작 영향 없음.
- `colors.xml:3` `ansim_primary` 미사용 — 동작 영향 없음.

참고: `gradle/gradle-daemon-jvm.properties`(Android Studio가 만든 데몬 JVM 25 지정 파일)는 git에 아직 올리지 않음.

### 실행하지 못한 것
- `connectedDebugAndroidTest`, 실기기·에뮬레이터 설치, 음성 재생·녹음, T01~T23 기기 확인 — **미실행** (휴대폰 미연결).

### 다음 순서
1. 휴대폰 USB 연결(USB 디버깅 허용) → APK 설치 → `connectedDebugAndroidTest`(T02·T03).
2. 장면 A·B 실기기 확인, T01~T23 기록.

## 2026-11-27 · 실기기 설치·기기 시험 (Claude Code, Windows 노트북 + USB 휴대폰)

### 기기
- Samsung Galaxy S10 5G (SM-G977N), Android 12 (API 31), arm64-v8a. adb 일련번호 (일련번호 생략).
- 휴대폰 소리는 무음 상태 → 음성은 '재생 요청이 나갔는지'만 확인했고, 귀로 들은 확인은 아님.

### 실제로 실행한 명령과 결과
| 명령 | 결과 |
|---|---|
| `adb devices -l` | 기기 1대 연결(`device`) |
| `adb install -r app\build\outputs\apk\debug\app-debug.apk` | **Success** |
| `.\gradlew.bat connectedDebugAndroidTest` | **BUILD SUCCESSFUL. ZoneStorageTest.saveEditDelete 1개 통과** (실행 후 Gradle이 앱을 지워서 `adb install -r`로 다시 설치함) |
| 앱 실행(`monkey -p com.idmlab.ansimgil`) | 실행됨. 시험 전체 동안 crash 로그 없음 |

화면 조작은 adb(`uiautomator dump`로 화면 글자 읽기 + `input tap`)로 Claude가 직접 했다. 보조 스크립트는 저장소에 넣지 않음.

### 기기에서 확인한 항목
| ID | 기기 결과 | 확인 내용 |
|---|---|---|
| T01 | 통과 | 시작 → '예시로 둘러보기' → 홈. 권한 요청 창 없음, 계정·키 없음 |
| T02 | 통과 | 구간 등록 후 `am force-stop` → 재실행: 이름·이유·우회/안내 스위치·음성 선택 유지. 기기 시험 ZoneStorageTest도 통과 |
| T03 | 통과 | 편집에서 우회 끔 → 경로 비교에서 우회 카드 사라짐(기존 경로에는 '지나는 등록 구간' 유지). 삭제 → '지나는 등록 구간: 없음' |
| T04 | 통과(눈으로 확인) | 경로 그림에서 우회 실선이 J01 원 밖으로 지나감 |
| T05 | 통과 | 기존 18분·8.2km / 우회 24분·9.5km / 추가 6분·1.3km |
| T06 | 통과 | 우회 경로 10배속 주행(약 2분 18초) 동안 2초 간격으로 화면 확인: J01 안내 카드 0회, 도착 화면 '주의 구간 안내: 0회' |
| T07 | 통과 | 기존 경로 주행: 1km('앞에 등록한 주의 구간이 있어요')·500m·200m 문구가 각 1회, 도착 화면 '안내 3회'. 안내마다 앱이 내비게이션 음성 용도로 오디오 포커스 요청/해제(시스템 로그) |
| T08 | 기기 미확인 | '다음 안내 지점 직전으로 이동'은 안내를 건너뛰지 않는 도구라 위치 도약 시험이 되지 않음. 이동 후 안내 횟수가 3회에서 늘지 않음만 확인. 단위 시험으로만 통과 |
| T09 | 통과 | 멈춤 10초 동안 남은 거리 7.5km 그대로, 재개 후 감소. 안내가 나온 뒤 '처음부터 다시' → 8.0km·'안내 0회'·안내 카드 없음(재시작은 바로 새 주행을 출발시킴) |
| T10 | 통과 | 도착 시 '기록을 저장했어요' 1회, 내 기록에 주행당 1건 |
| T14 | 통과 | 새벽 1:30 기준 '해 뜨기 전이에요 · 7:20 이후 출발' → '이 시각으로 바꾸기' → 7:20 출발/7:38 도착 '해 지기 30분 전까지 도착해요' |
| T16 | 통과 | 내 기록: 실제 기록(모으는 중) / 예시 자료 비교('실제 기록 아님') / 모의주행 기록(각 건 '모의주행 · 실제 운전 아님') / 컨디션 '직접 답한 내용'이 따로 표시 |
| T17 | 통과 | 공유 항목 모두 꺼짐에서 '공유하기' → 공유 창 안 열림(앱 화면 유지) |
| T18 | 통과 | '어떤 길로 가는지'+'목적지 이름'만 켬 → 확인 창 → Android 공유 창에 넘어간 문장이 미리보기와 같은 한 문장뿐, 구간 이름·이유 없음. 실제 전송은 하지 않고 닫음 |
| T19 | 통과 | 시연 초기화: 구간·모의주행 기록·공유 설정 초기화, 컨디션 기록·시작 모드 유지. 모든 자료 삭제: 시작 안내 화면으로, 컨디션 기록까지 삭제, 앱 files에 voice 폴더 없음 |
| T20 | 일부 통과 | 글꼴 1.5배(원래 1.1, 시험 후 되돌림)에서 홈·경로 비교·길안내 버튼과 문구 잘림 없음. **경로 그림 글자가 겹침**(아래 문제 1). TalkBack 미확인 |
| T21 | 일부 통과 | 주행 중 홈 버튼 → 8초 후 복귀: 자동으로 멈춤 상태, 위치 그대로, 그동안 음성 0회. 전화 수신은 미확인 |
| T22 | 통과 | 요금제 안내·구독 화면 예시('무료로 시작하기 (예시)' 누르면 '가입이나 결제가 진행되지 않아요'만 표시), 혜택 구상, 주차장, 용품 모두 '예시·결제/주문 없음' 표시. 외부 화면 이동 없음 |

### 발견한 문제 (수정 안 함)
1. (2026-11-27 수정함) 경로 그림(`RoadDiagram`) 글자 겹침: 경로 비교에서 '기존'·'우회'·'예시 병원'이 오른쪽 위에서 겹침, '우리 집'·'예시 시장' 글자가 점 표시와 겹침. 큰 글씨에서 더 심함.
2. 예시 비교의 기간이 고정 기준일(`Baseline.kt` REFERENCE_DATE = 2026-12-01)이라 12월 1일 전에는 '최근 30일 11월 1일~11월 30일'처럼 미래 날짜가 보임. '예시 자료'로 표시되어 있어 자료 혼합 문제는 아님.
3. 강제 종료(`force-stop`)된 주행은 기록이 남지 않음. 명세상 '앱이 꺼져도 기록'을 약속하지 않으므로 허용 범위로 봄.

### 아직 확인하지 못한 것 (사용자 조작 필요)
- T11·T12 음성 녹음·재생·삭제: 본인 목소리 녹음과 마이크 권한 허용이 필요.
- T13 권한 거절: 마이크 권한 창에서 '허용 안 함'을 사용자가 직접 선택.
- T07·T11 소리를 귀로 확인(휴대폰 무음 해제 필요), T21 전화 수신, T20 TalkBack, T23 화면 녹화.

## 2026-11-27 · 경로 그림 글자 겹침 수정

### 바꾼 것
- 새 파일 `ui/DiagramLabels.kt`: 글자 크기를 실제로 잰 뒤, 도로·장소 점·주의 구간 원·먼저 놓인 글자와 겹치지 않는 후보 위치(위·아래·옆, 그다음 한 줄 떨어진 곳)를 고른다. 모두 겹치면 겹치는 넓이가 가장 작은 곳. 순서는 주의 구간 → 장소 → 경로 이름.
- 경로 이름('기존'·'우회')은 다른 경로와 함께 쓰지 않는 구간 중 가장 긴 구간의 가운데(막히면 30%·70% 지점)에 붙인다. 전에는 점 목록의 가운데 점에 붙어 병원 쪽 글자와 겹쳤다.
- `RoadDiagram.kt`: 도형을 먼저 다 그리고 글자를 마지막에 그림. 그림 속 글자는 시스템 글자 크기를 따르되 1.5배에서 멈춤. 고정 dp 간격으로 놓던 `safeText` 제거.
- 시험 `ui/DiagramLabelsTest.kt` 7개: 경로 비교·길안내·구간 등록 그림을 폭 371dp/320dp × 글자 1배/1.5배에서 배치해 글자끼리, 그리고 도로·점·원과 겹침 0, 그림 밖으로 안 나감.

### 실제로 실행한 명령과 결과
| 명령 | 결과 |
|---|---|
| `testDebugUnitTest` 1회차 | 실패 2: 371dp·1.5배에서 '! 병원 앞 교차로'가 놓일 자리 없음 → 주의 구간 먼저 배치 + 한 줄 떨어진 후보 추가 |
| `testDebugUnitTest` 2회차 | 통과 |
| 경로 이름을 함께 쓰지 않는 구간으로 옮긴 뒤 `testDebugUnitTest` | 실패 1: 320dp·1.5배에서 '기존'과 '우회' 겹침 → 같은 구간 30%·70% 지점 후보 추가 |
| `testDebugUnitTest` 최종 | **50개 통과, 실패 0** (새 7개 포함) |
| `assembleDebug` | 성공, Kotlin 경고 0 |
| `lintDebug` | 오류 0, 경고 7 (이전과 같은 항목, 새 경고 없음) |
| `adb install -r` | Success. 사용자가 녹음한 파일 5개 유지 확인(`run-as ... ls files/voice`) |

기기 확인(Galaxy S10 5G): 경로 비교(글꼴 1.1·1.5), 길안내(1.5) 화면을 찍어 글자 겹침이 없어진 것을 눈으로 확인. 글꼴 설정은 1.1로 되돌림.
주의: `connectedDebugAndroidTest`는 끝날 때 앱을 지워 녹음까지 지워지므로, 녹음이 있는 동안에는 실행하지 않는다.

## 2026-11-27 · 가족 음성 확인 (T11)

사용자가 음성 관리에서 동의 후 5개 문장을 직접 녹음함(파일 5개, `files/voice/*.m4a`). 이후 확인은 Claude가 adb로 진행.

| 확인 | 결과 |
|---|---|
| 음성 관리 화면 | 녹음한 분·동의 시각 표시, 5개 문장 모두 '가족 음성 사용 중' |
| '가족 음성 듣기' | 앱이 내비게이션 음성 용도로 오디오 포커스를 약 7.8초 유지(녹음 7초) — 재생됨 |
| 적용 | 구간 편집에서 바로 앞(200m) 음성을 '가족 음성'으로 저장 → 목록에 '가족 음성' 표시 |
| 주행 | 기존 경로 + 시연 도구로 1km·500m·200m 안내. 시스템 로그상 출발·1km·500m는 기기 TTS 합성 요청 3회, 200m 안내는 TTS 요청 없이 7.6초 재생 → 가족 녹음으로 안내됨 |
| 재실행 | `am force-stop` 후 재실행: 녹음 정보 유지, '가족 음성 듣기' 다시 재생(7.7초, TTS 없음) |

판정: T11 기기 통과. 소리를 귀로 들은 확인은 사용자 몫(휴대폰 무음 해제 상태에서 재생됨).

발견한 문제(수정 안 함): 길안내 화면을 열기만 하고 출발하지 않은 주행도 홈에 '진행 중인 모의주행이 있어요'로 표시됨.

## 2026-11-27 · 녹음 삭제(T12)·마이크 거절(T13)

### T12 녹음 삭제 → 기본 음성 대체 (사용자 동의: '주차' 문장 녹음만 삭제)
| 확인 | 결과 |
|---|---|
| 시험 구간 이유를 '주차가 어려워요'(음성: 가족)로 변경 | 저장됨 |
| 음성 관리 → 주차 문장 '녹음 삭제' → 확인 | `files/voice`에서 `CLOSE_PARKING_*.m4a`만 사라지고 나머지 4개 유지, 화면은 '녹음하기'로 바뀜 |
| 기존 경로 주행(시연 도구로 안내 지점 이동) | 출발·1km·500m·200m 모두 기기 TTS 합성 요청(4회) → 녹음이 없으면 기본 음성으로 대체 |
| 시험 구간을 '시야가 좁아요 · 가족 음성'으로 되돌림 | 저장됨(발표 장면 B용) |
'동의 철회하고 녹음 모두 지우기'는 사용자 녹음이 전부 지워져 Claude가 실행하지 않음.

### 그사이 사용자 쪽에서 생긴 변화
- 02:08 Claude가 권한 창을 띄운 뒤 02:14 확인했을 때: 권한 허용 상태, 녹음은 02:13에 새로 녹음된 '시야가 좁은 교차로' 1개만 남고 나머지 3개 없음, 동의자 '녹음한 가족 · 02:13'.
- 앱 코드에서 녹음을 한꺼번에 지우는 경로는 '동의 철회' 확인 창뿐이라 휴대폰에서 직접 조작된 것으로 판단(사용자 확인 대기).

### T13 마이크 권한 거절
| 단계 | 결과 |
|---|---|
| `adb shell pm revoke com.idmlab.ansimgil android.permission.RECORD_AUDIO` | 권한 거부 상태로 바뀜(앱 종료됨), 녹음 파일 유지 |
| 사용자: 음성 관리 → 녹음하기 → 권한 창에서 '허용 안함' | 권한 `granted=false`(USER_FIXED), 앱 종료 없음, crash 로그 없음 |
| 화면 | '마이크를 허용하지 않아 녹음할 수 없어요. 안내는 기본 음성으로 계속돼요.' + '설정에서 마이크 허용하기' |
| 녹음하기 다시 누름 | 권한 창 안 뜸, 녹음 시작 안 함, 파일 변화 없음 |
| 남은 가족 녹음 재생 | 7.7초 재생(TTS 없음) |
| 예시 주행 | 출발 → 남은 거리 감소 → 주행 종료 정상 |
위치 권한: 이번 버전은 매니페스트에 RECORD_AUDIO만 선언, 위치 권한 요청 없음 → 위치 거절 시험은 해당 없음(P2에서 실제 위치를 붙일 때 다시 확인).

## 2026-11-29 · 디자인 적용 (design 브랜치, Claude 클라우드 세션 — 빌드 미실행)

사용자 요청: 기능은 건드리지 말고 디자인만. 방향 '따뜻하고 친근하게'. 시안: https://claude.ai/artifact/WBzAjiqVTwr1rxV4o4o65b

### 바꾼 것 (디자인 코드만, 기능·로직 변경 없음)
- `ui/Theme.kt`: 색 토큰 교체(바탕 #FBF6EE, Primary #1F5F5B, 주의 #9A3A0B/#FDE7D3/테두리 #C2410C, 글자 #2B2420/#5E534A 등), 새 토큰(MapBackground·CardBorder·ButtonBorder·Warm·TagBackground), 모서리 둥글기(Shapes), 제목 굵기 ExtraBold, 하단 탭 선택 표시 색
- `ui/Components.kt`: 큰 버튼 둥글기 18, 보조 버튼 2dp 테두리·흰 바탕, 카드는 그림자 대신 테두리(주의 카드 3dp 진한 테두리), 예시 꼬리표를 알약 모양으로
- `ui/RoadDiagram.kt`: 도로 그림 바탕색만 MapBackground로
- 화면 3곳 스타일: 길안내 방향 표시를 초록 카드로(남은 거리·시간은 아래로), 홈의 병원·시장·집 버튼 모양, 홈 '출발 전 안내'·가족 보기 예시 카드를 따뜻한 색으로

### 실행하지 못한 것
- Gradle 빌드·Lint·기기 확인 — 미실행(클라우드 세션은 Android 빌드 불가). 노트북에서 `assembleDebug` → `lintDebug` → 폰 설치로 확인 필요.
- 글꼴(Noto Sans KR)은 앱에 넣지 않음. 기기 기본 한국어 글꼴 사용.

## 2026-11-29 · 디자인 패치 빌드·설치 확인 (Claude Code, Windows 노트북 + USB 휴대폰)

사용자 상황: 독서실(소리·말 불가). 요청: 빌드·Lint 확인 후 미디어 음량 0으로 내리고 설치. 녹음 삭제 금지, `connectedDebugAndroidTest` 금지.

### 실제로 실행한 명령과 결과
| 명령 | 결과 |
|---|---|
| `git status` | 추적 파일 변경 없음(`gradle/gradle-daemon-jvm.properties`만 미추적) |
| `git switch -c design` → `git am --3way ..\AnsimGil_setup\design_2026-11-29.patch` | 충돌 없이 적용(커밋 e7aafb8) |
| `.\gradlew.bat assembleDebug` (JAVA_HOME = Android Studio JBR) | **BUILD SUCCESSFUL**, Kotlin 경고 0. 수정할 오류 없음 |
| `.\gradlew.bat lintDebug` | **BUILD SUCCESSFUL. 오류 0, 경고 7** — 이전과 같은 항목(EmptySuperCall, 버전 안내 4, ObsoleteSdkInt, 미사용 `ansim_primary`). 새 경고 없음 |
| `.\gradlew.bat testDebugUnitTest` (JVM 단위 시험, 기기 안 씀) | **50개 통과, 실패 0** |
| `adb devices -l` | 처음 `unauthorized` → adb 재시작·케이블 재연결 후 `device`. 작업 중 연결이 몇 번 끊겼다 붙음(transport id 바뀜) |
| `adb shell cmd media_session volume --stream 3 --set 0` | 미디어 음량 0/15 확인(설치 전·후 모두 0) |
| `adb shell run-as com.idmlab.ansimgil ls -l files/voice` (설치 전) | 녹음 1개 `CLOSE_NARROW_VIEW_*.m4a` 89,010바이트 |
| `adb install -r app\build\outputs\apk\debug\app-debug.apk` | **Success** (lastUpdateTime 2026-11-29 18:24:30) |
| 같은 `ls` (설치 후) | 녹음 1개 그대로(같은 이름·크기·시각) |

- 코드 수정 없음(디자인·기능 코드 모두). `connectedDebugAndroidTest` 실행 안 함.
- 앱을 실행하거나 화면을 조작하지 않음 → **새 디자인을 기기 화면으로 확인하지는 않음**. 글꼴 1.5배에서 길안내 초록 카드·홈 버튼 줄바꿈, 경로 그림 새 바탕색에서 글자 대비는 다음에 눈으로 확인 필요.

## 2026-11-29 · 남은 작은 문제 수정 + 위치 도약 시연 도구 (master)

### 바꾼 것
- 홈: 출발 전(READY) 주행은 '진행 중인 모의주행'이 아니라 '출발 전인 모의주행이 있어요' + '길안내 화면으로 가기'로 따로 표시.
- 음성 관리: '녹음 삭제' 확인 창 첫 줄에 지울 문장을 보여줌.
- 내 기록 예시 비교: 기간을 고정일(12월 1일) 대신 앱 시계의 오늘 전날까지로 잡음(수치는 그대로). 오늘이 11월 29일이면 최근 30일 = 10월 30일~11월 28일. 미래 날짜가 보이지 않음.
- 길안내 시연 도구 '주의 구간 바로 앞으로 건너뛰기': 다음 구간 150m 앞으로 위치를 한 번에 옮김(T08 기기 확인용). `GuidanceEngine.skipAheadPoint`, `TripController.skipAheadPastCues`. 안내 판단 규칙은 바꾸지 않음.
- 시험 2개 추가: `t08_skip_ahead_point_jumps_over_earlier_stages`, `example_periods_end_before_today_and_keep_values`.

### 실제로 실행한 명령과 결과
| 명령 | 결과 |
|---|---|
| `.\gradlew.bat assembleDebug testDebugUnitTest` | **BUILD SUCCESSFUL**, Kotlin 경고 0, 단위 시험 **52개 통과, 실패 0** |
| `.\gradlew.bat lintDebug` | 오류 0, 경고 7(이전과 같은 항목) |

## 2026-11-29 · 기기 연결 끊김으로 기기 시험 중단

- 사용자 확인(2026-11-29): 11월 27일 02:08~02:13 녹음 3개 삭제·'녹음한 가족' 재동의·재녹음은 **사용자가 직접 한 것**. 앱 문제 아님 → 확인 완료.
- 수정 코드를 `design` 브랜치에 합친 뒤(커밋 1ec955f) 설치하려 했으나, 휴대폰이 USB에서 완전히 사라짐.
  - `adb devices -l` 빈 목록, `adb wait-for-device` 45초·30초 시간 초과.
  - Windows 장치 목록(`Get-PnpDevice`)에도 Samsung USB 장치 없음(오류 장치도 없음) → 충전만 되는 연결로 보임. 사용자가 다시 꽂았지만 인식 안 됨. `pnputil /scan-devices`는 관리자 권한이 없어 실패.
- 그래서 오늘 수정한 내용(홈 표시·녹음 삭제 문장·예시 기간·건너뛰기 도구)은 그때 기기에 설치·확인하지 못함(아래 재연결 후 확인).

## 2026-11-29 · 재연결 후 설치·소리 없는 기기 시험 (design 빌드 = 디자인 + 수정)

사용자 상황: 독서실(소리 불가). 소리가 나는 시험(TalkBack·전화·귀로 듣기)은 하지 않음.

### 소리 조건 확인 (실제 실행함)
- `dumpsys audio`: 무음 모드(STREAM_SYSTEM·RING·NOTIFICATION 음소거, 0), STREAM_MUSIC 0, `sound_effects_enabled` 0(터치음 꺼짐). 앱 음성은 `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE`라 미디어 음량을 따름.
- 접근성 음량은 1(0으로 내려가지 않음) → TalkBack은 켜지 않음.
- 미디어 음량은 18:2x에 0으로 내리기 전 값을 기록하지 못함(그때 기기가 `unauthorized`라 읽을 수 없었음). 사용자가 필요할 때 직접 올려야 함.

### 실제로 실행한 명령과 결과
| 명령/조작 | 결과 |
|---|---|
| `adb install -r` (design 빌드, 1ec955f 기준) | **Success**, lastUpdateTime 23:26:54. 녹음 1개(89,010바이트) 설치 전후 그대로 |
| 조작은 adb `uiautomator dump`·`input tap`·`screencap`으로 Claude가 함 | 주행 중에는 화면이 계속 바뀌어 `uiautomator dump`가 `could not get idle state`로 실패 → 주행 중 확인은 `screencap` 그림과 시스템 로그로 함 |

### 기기에서 확인한 항목
| 항목 | 결과 |
|---|---|
| 홈 출발 전 표시(수정) | 우회 경로 선택 → 길안내(출발 전) → 뒤로 → 홈에 **'출발 전인 모의주행이 있어요' + '길안내 화면으로 가기'**. '진행 중' 문구 없음. 버튼으로 길안내 복귀 후 출발 정상 |
| 녹음 삭제 창(수정) | 창 첫 줄에 **“앞에 시야가 좁은 교차로예요. 속도를 줄여 주세요.”** 표시. 뒤로 가기로 닫음 → 녹음 그대로(89,010바이트) |
| 예시 기간(수정) | 내 기록: '이전 30일 9월 30일~10월 29일', '최근 30일 10월 30일~11월 28일' — 미래 날짜 없음 |
| 장면 A(T06 재확인) | 우회 경로 10배속 도착: '주의 구간 안내: 0회', '기록을 저장했어요'. 시스템 로그상 출발 뒤 음성 합성은 도착 안내 1회뿐(J01 안내 음성 없음). 녹화 1분·2분 55초 장면에 안내 카드 없음 |
| 장면 A 공유 | '어떤 길로 가는지'만 켬 → 미리보기 '다음 외출 때는 등록한 주의 구간을 피해서 가기로 했어요.' → Android 공유 창에 이 한 문장만. 보내지 않고 닫음 |
| 공유 확인 창 | 첫 시도에서 확인 창이 화면 읽기에 잡히지 않고 공유 창이 바로 보임. 다시 2회 해 보니 둘 다 '공유 전에 확인해 주세요' 창이 정상으로 뜸. 코드상 확인 창의 '공유 창 열기'로만 공유 창이 열림 → 첫 시도는 확인 창 버튼을 누른 다른 터치이거나 화면 읽기 타이밍으로 추정(원인 확정 못 함) |
| 장면 B(T07·T11 재확인) | 기존 경로 + '다음 안내 지점 직전으로 이동': 1km(23:35:38)·500m(23:35:45)는 기기 TTS 합성, 200m(23:35:49)는 가족 녹음 파일(89,010바이트, 7.2초) 재생 완료. 화면 '가족 녹음 재생 중'. 도착 '주의 구간 안내: 3회' |
| **T08 위치 도약** | 새 주행 → 멈춤 → '주의 구간 바로 앞으로 건너뛰기'(구간 150m 앞) → 다시 출발: 화면 '지금까지 안내 1회', 200m 가족 녹음 1회만 재생(오디오 포커스 요청 1회, TTS 0회). 1km·500m 안내 밀려 나오지 않음. 도착 '주의 구간 안내: 1회' → **기기 통과** |
| **T23 화면 부분** | `adb shell screenrecord`(/data/local/tmp) → PC `..\AnsimGil_setup\recordings\`로 옮김: `2026-11-29_sceneA.mp4`(3:00, 15.4MB), `2026-11-29_sceneB.mp4`(2:59, 34.8MB), `2026-11-29_sharecheck.mp4`(0:14). Windows 재생 엔진(WPF MediaPlayer)으로 1080×2280 프레임을 뽑아 화면 확인 → 재생 가능. 녹화에는 소리가 없음(screenrecord는 화면만) |
| 정리 | 휴대폰 `/data/local/tmp`의 녹화·캡처·화면 정보 파일(Claude가 만든 것)만 삭제. 앱 녹음 파일은 그대로 |

참고: 장면 B 시작 직후 좌표로 '잠시 멈춤'을 누르려다 '처음부터 다시'가 눌려 새 주행으로 다시 시작됨(출발 음성 2회). 이후 결과는 새 주행 기준.

## 2026-11-29~30 · 소리 있는 기기 시험 (사용자 집, 같은 design 빌드)

사용자 확인: 이 휴대폰은 공기계(유심 없음) → 실제 전화 수신 불가.

| 항목 | 방법 | 결과 |
|---|---|---|
| 음량 | 미디어 음량 0 → 7/15 (adb) | 무음 모드(벨·알림)는 그대로 둠 |
| T07·T11 귀로 듣기 + T23 음성 | 사용자가 휴대폰 자체 '화면 녹화'(미디어 소리) 시작 → 기존 경로 10배속 주행(시연 도구 없음) | 로그: 출발 23:47:38·1km 23:48:44·500m 23:48:50 기기 TTS, 200m 23:48:54 가족 녹음 7.2초 재생 완료, 도착 23:49:26 TTS. 도착 '안내 3회'. **사용자: 다섯 개 모두 들림** |
| T23 녹화 파일 | `/sdcard/DCIM/Screen recordings/Screen_Recording_20261129_235033.mp4`를 `..\AnsimGil_setup\recordings\2026-11-29_sceneB_sound.mp4`로 복사(4:58, 52MB) | 파일 안에 오디오 트랙(mp4a, 191kbps) 있음. **사용자가 휴대폰 갤러리에서 재생해 안내 목소리 들림 확인** → T23 통과 |
| T21 (전화 대신 타이머 알람) | 주행을 멈추고 1km 지점 직전으로 이동 → `am start -a android.intent.action.SET_TIMER`(3초, 화면 없이) → 알람이 울리는 중(USAGE_ALARM 포커스) 주행 재개 | 알람 도중 1km(재개 직후)·500m 기기 음성, 200m 가족 녹음이 제때 각 1회. 알람 끈 뒤 뒤늦게 나온 음성 없음. 도착 '안내 3회'. **사용자: 알람 위로 안내도 들림**. 휴대폰 시계가 PC보다 약 4초 빠름(로그 시각 해석 시 반영) |
| T20 TalkBack | adb로 TalkBack 켬(`enabled_accessibility_services`에 추가, 원래 값 저장) + 접근성 음량 8 → 사용자가 직접 조작 | **사용자: 병원 → 경로 비교(그림 설명·'기존 경로로 가기') → 길안내(화살표·'출발하기') → 주의 안내 카드 자동 읽기 모두 잘 읽고 실행됨** → T20 통과 |
| 되돌리기 | `enabled_accessibility_services`를 원래 값(Microsoft 화면 미러링 서비스만)으로 | TalkBack 꺼짐 확인. **접근성 음량은 8에서 1로 되돌리지 못함**(이 기기는 adb로 이 음량이 바뀌지 않음, TalkBack을 잠깐 다시 켜고 시도해도 같음). TalkBack을 쓰지 않으면 쓰이지 않는 음량 |
| 녹음 | `run-as ... ls files/voice` | 가족 녹음 1개(89,010바이트) 그대로 |

T21은 실제 전화 수신이 아니라 알람 끼어들기로 대신 확인함. 실제 통화 중에는 Android가 다른 앱의 오디오 포커스 요청을 거절하므로 앱은 안내를 건너뛰는 쪽으로 동작할 것으로 보이나 **기기 확인은 안 됨**.

### 사용자 결정 (2026-11-30)
- 디자인: `design`을 `master`에 합침(아래 기록).
- **P2는 아직 하지 않음.** 조사 요약(웹 조사, 계약 전 재확인 필요): 위치는 휴대폰 기본 기능(무료), 지도·장소 검색·길찾기는 카카오(하루 무료 범위, 비상업 기준), 날씨는 기상청(무료, 키 필요), 해 지는 시각은 휴대폰 안 계산. 구글은 한국 운전 길찾기 미지원. 특정 구간 회피를 직접 지원하는 길찾기는 없어 여러 경로 중 구간을 안 지나는 경로를 앱이 골라야 함. 출발·도착 좌표가 외부로 전송됨.

## 2026-11-30 · 디자인을 master에 적용

- 디자인 화면 9장을 기기에서 찍어 `..\AnsimGil_setup\design_screens\`에 저장하고 노트북에서 폴더를 열어 사용자에게 보여줌(홈·경로 비교·길안내 출발 전/주의 안내·도착·내 기록·가족 공유·더보기).
- 장면 A 시험에서 켰던 공유 항목 '어떤 길로 가는지'를 다시 꺼서 모든 공유 항목을 꺼짐으로 되돌림.
- `git merge --ff-only design` → master = f21f5a2(디자인 + 기능 수정 + 기록).

| 명령 | 결과 |
|---|---|
| `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug` (master) | **BUILD SUCCESSFUL**, Kotlin 경고 0, 단위 시험 **52개 통과**, Lint 오류 0·경고 7(이전과 같음) |

휴대폰에 설치된 빌드(2026-11-29 23:26)는 지금 master와 같은 코드라 다시 설치하지 않음(dex 작업 UP-TO-DATE).

## 2026-11-30 · GitHub·Notion 정리 업로드 (사용자 요청)

- README '현재 상태'를 2026-11-30 기준으로 갱신(52개 시험 통과, T01~T23 중 21개 통과, P2 보류).
- `gh repo create right-x2dev/AnsimGil --private` → `git push -u origin master` 성공. 저장소: https://github.com/right-x2dev/AnsimGil (비공개, 기본 브랜치 master). `design` 브랜치는 master에 모두 합쳐져 올리지 않음. 미추적 `gradle/gradle-daemon-jvm.properties`는 올리지 않음.
- GitHub 릴리스 `v0.1-prototype`: 날짜별 작업·검증 결과·결정·남은 일 요약 + `AnsimGil-v0.1-debug.apk`(14.3MB) 첨부.
- Notion '소셜벤처 기말 대체 팀프로젝트 / 구현' 아래에 '안드로이드 시제품 개발 진행 정리 (11/25~11/30)' 페이지 생성. 팀원도 보는 곳이라 가족 녹음자 이름·휴대폰 일련번호는 넣지 않음.
- 화면 녹화·녹음 파일(가족 목소리 포함)은 GitHub·Notion 어디에도 올리지 않음.
- (추가) 사용자 요청으로 Notion 정리 페이지 '새 디자인' 아래에 기기 화면 캡처 6장(홈·경로 비교·길안내 주의 안내·도착·내 기록·가족 공유)을 3장씩 두 줄로 넣음. 올리기 전 9장을 모아 보고 이름·번호 같은 개인 정보가 없음을 확인.

## 2026-11-30 · GitHub 저장소 공개 전환 (사용자 요청)

사용자 결정: 공개 전에 녹음자 이름·휴대폰 일련번호를 예전 커밋까지 지움.

| 명령 | 결과 |
|---|---|
| `git bundle create ..\AnsimGil_setup\AnsimGil_backup_before_public_2026-11-30.bundle --all` | 재작성 전 전체 백업 |
| 점검: 작성자 이메일 | GitHub noreply·Claude noreply만 있음(개인 이메일 없음) |
| `git -c core.autocrlf=false filter-branch --tree-filter 'sed …' -- --all` | 23개 커밋의 `docs/PROGRESS.md`에서 이름 → '녹음한 가족', 일련번호 → '(일련번호 생략)' |
| 확인: 재작성 전후 비교 | 바뀐 파일 PROGRESS.md 1개, 3줄만 바뀜. 모든 커밋에서 두 값 0건 |
| `git push --force-with-lease=master:b118406 origin master` | 강제 푸시 성공(b118406 → f310edd) |
| `gh release delete v0.1-prototype --cleanup-tag` → `gh release create v0.1-prototype` | 예전 커밋을 가리키던 릴리스·태그를 지우고 새 master에 다시 만듦(APK 다시 첨부) |
| `gh repo edit --visibility public` | **PUBLIC**. 로그인 없이 저장소·릴리스 페이지 HTTP 200 |
| 로컬 정리 | `refs/original` 삭제, 합쳐진 `design` 브랜치 삭제 |

- Notion 정리 페이지의 저장소 설명을 '공개 저장소'로 고침.
- 커밋 번호가 모두 바뀌어 이 기록의 예전 커밋 번호(e7aafb8, 1ec955f 등)는 지금 저장소의 번호와 다름.
- 남은 점: 커밋 메시지에 남은 `Claude-Session` 링크는 로그인한 본인만 열 수 있는 주소라 그대로 둠.

## 2026-11-30 · README 화면 미리보기 (사용자 요청)

- Notion에 넣은 기기 화면 6장을 540×1140으로 줄여 `docs/screenshots/`에 추가(장당 96~145KB, 합계 약 0.7MB). 개인 정보 없음(예시 자료만).
- README '현재 상태' 아래에 '화면 미리보기' 표(3장×2줄, 각 240px, 설명 포함) 추가.

## 다음 세션에서 이어갈 일 (2026-11-30 기준)

현재 상태: 디자인을 `master`에 합침. 휴대폰에 같은 코드의 빌드 설치됨(2026-11-29 23:26).
휴대폰 앱 상태: 주의 구간 '병원 앞 교차로'(시야가 좁아요·우회/안내 켜짐·가족 음성), 가족 녹음 '시야가 좁은 교차로' 1개, 마이크 권한 '거부'(USER_FIXED). 미디어 음량 7, 무음 모드, 접근성 음량 8.

1. 실제 전화 수신(T21): 유심 있는 휴대폰이 생기면 확인.
2. 새 디자인에서 글꼴 1.5배 화면 잘림 확인(디자인 적용 후 아직 안 봄).
3. P2는 사용자가 다시 요청할 때까지 시작하지 않음.
4. 녹음이 있는 동안 `connectedDebugAndroidTest` 금지(끝날 때 앱을 지워 녹음까지 삭제). APK 갱신은 `adb install -r`.
5. USB 연결이 자주 끊김 → 다른 케이블 권장.

## 완료 확인 항목 현황 (T01~T23)

| ID | 상태 |
|---|---|
| T01, T02, T03, T04, T05, T06, T07, T09, T10, T14, T16, T17, T18, T19, T22 | 2026-11-27 실기기(Galaxy S10 5G, Android 12) 확인 통과 |
| T20 | 2026-11-30 실기기 통과 (큰 글씨 2026-11-27 확인, TalkBack은 사용자가 직접 조작해 확인. 새 디자인에서 1.5배는 미확인) |
| T21 | 일부 통과 (백그라운드 복귀 2026-11-27, 알람 끼어들기 2026-11-30 통과. 실제 전화 수신은 공기계라 미확인) |
| T08 | 2026-11-29 실기기 통과 (시연 도구로 구간 150m 앞 도약 → 200m 안내 1회만) |
| T15 | 단위 시험 통과, 기기 확인 안 됨(실제 기록이 없어 예시 비교 화면만 확인) |
| T11, T12, T13 | 2026-11-27 실기기 통과 (T12는 문장 1개 삭제로 확인, 동의 철회 전체 삭제는 미실행. T13은 마이크만 해당, 위치 권한 없음). T11은 2026-11-29 장면 B에서 재확인 |
| T23 | 2026-11-30 통과 (설치·화면·음성·저장 확인, 소리 포함 녹화 파일을 사용자가 재생해 확인) |
