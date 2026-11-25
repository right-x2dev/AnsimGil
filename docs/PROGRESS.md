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
5. P1(F08~F15) 구현.

### 사용자가 할 일
- 노트북: Android Studio 설치(Standard), 프로젝트 열기.
- 휴대폰: 개발자 옵션·USB 디버깅 켜기, 연결 시 허용.
- (선택) 클라우드에서 빌드하려면 조직 관리자 설정의 코드 실행 허용 도메인에 maven.google.com, dl.google.com, repo.maven.apache.org, repo1.maven.org, plugins.gradle.org, plugins-artifacts.gradle.org, services.gradle.org, downloads.gradle.org 추가.

## 완료 확인 항목 현황 (T01~T23)

| ID | 상태 |
|---|---|
| T04, T05, T06, T07, T08, T09, T17, T18 | 순수 계산 단위 시험 통과 (기기 미확인) |
| T02, T03 | 기기 시험 코드 작성(ZoneStorageTest), 미실행 |
| 나머지 | 미실행 |
