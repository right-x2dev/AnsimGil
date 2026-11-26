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

## 완료 확인 항목 현황 (T01~T23)

| ID | 상태 |
|---|---|
| T04, T05, T06, T07, T08, T09, T14, T15, T16(계산 부분), T17, T18 | 순수 계산 단위 시험 통과 — 2026-11-27 Gradle `testDebugUnitTest`로도 통과 (기기 미확인) |
| T02, T03 | 기기 시험 코드 작성(ZoneStorageTest), 미실행 |
| 나머지 | 미실행 |
