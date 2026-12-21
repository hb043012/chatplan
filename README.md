# 챗플랜 (ChatPlan) — 대화 속 약속을 바로 일정으로

카카오톡·디스코드·문자·라인·텔레그램 알림에서 약속을 AI(Gemini)가 찾아내고, 알림의 **[등록] 한 번**으로 일정에 넣어 주는 안드로이드 앱입니다.
(스마트 앱 프로그래밍 개인 프로젝트)

## 주요 기능
| 기능 | 설명 |
|---|---|
| 메신저 알림 자동 감지 | `NotificationListenerService`로 고른 앱·채팅방의 알림만 읽고, 날짜·시간 키워드가 있을 때만 AI를 호출 |
| AI 일정 추출 | Gemini가 최근 대화 5개를 문맥으로 제목·날짜·시간·장소·확정/미정을 JSON으로 추출 |
| 제안 알림 · 원터치 등록 | "📅 [카톡 · 팀플방] 12/12(토) 15:00 도서관 회의" 알림에서 [등록] / [수정] / [무시] |
| 일정 관리 | 등록·조회·수정·삭제, 월간 캘린더, 다가오는 일정, 출처 앱 아이콘과 원본 메시지 표시, 리마인드 알림 |
| 감지 대상 설정 | 앱별 켜기/끄기, 채팅방 선택 (알림이 온 채팅방은 자동으로 목록에 추가) |
| 수동 분석 | 메시지 복사 → 빠른 설정 [일정 만들기] 타일, 또는 메신저 [공유] → 챗플랜 |
| 일정 충돌 감지 | 시간이 겹치는 일정이 있으면 제안 알림과 등록 화면에 경고 |
| 변경·취소 제안 | 같은 채팅방에서 등록한 일정을 바꾸거나 취소하는 메시지가 오면 기존 일정의 변경·취소를 제안 |
| 기기 캘린더 연동 | 설정에서 켜면 등록·수정·삭제를 구글·삼성 캘린더에 함께 반영 |
| 대화 파일 분석 | 감지함 → [대화 파일 분석]에서 메신저 대화 내보내기 파일(.txt)을 골라 앞으로의 일정을 한꺼번에 찾기 |
| 출처 앱 필터 | 홈에서 일정을 출처 앱별로 골라 보기 |

## 기술 스택
Kotlin · Jetpack Compose(Material 3) · Navigation Compose · ViewModel + StateFlow · Room · DataStore · Gemini API(REST) · Firebase AI Logic · NotificationListenerService · TileService · AlarmManager

## 프로젝트 구조
```
app/src/main/java/com/chatplan/
├─ MainActivity.kt          단일 액티비티 + 내비게이션(홈·캘린더·감지함·설정)
├─ QuickAnalyzeActivity.kt  빠른 설정 타일·공유하기로 여는 투명 분석 창
├─ ChatPlanApp.kt           Application (Room DB, 알림 채널)
├─ ai/Extractor.kt          키워드 1차 필터, Gemini 프롬프트, JSON 파싱
├─ core/Pipeline.kt         감지 → 분석 → 제안 → 등록, 충돌 확인, 재시도
├─ core/Notifier.kt         제안·리마인드 알림, 알림 버튼 수신기
├─ core/DeviceCalendar.kt   기기 캘린더에 일정 저장·수정·삭제
├─ core/Prefs.kt            DataStore 설정
├─ data/Data.kt             Room 엔티티(Schedule, DetectedCandidate, MonitoredSource)와 DAO
├─ service/                 알림 감지 서비스, 빠른 설정 타일
└─ ui/                      Compose 화면과 ViewModel
```

## 실행 방법
1. 압축을 **한글이 없는 경로**(예: `C:\dev\ChatPlan`)에 풀고 Android Studio로 엽니다. 경로에 한글이 있으면 빌드가 실패합니다. 처음 열면 SDK와 Gradle을 자동으로 내려받습니다.
2. **Gemini 연결** (둘 중 하나. 키와 설정 파일은 개인 정보라 소스에 넣지 않았습니다.)
   - **API 키 (간단함)**: [Google AI Studio](https://aistudio.google.com/apikey)에서 키를 발급받아, 프로젝트 맨 위 폴더의 `local.properties`에 아래 한 줄을 추가하고 다시 빌드합니다. 이 키가 있으면 Firebase보다 먼저 쓰입니다.
     ```
     GEMINI_API_KEY=발급받은_키
     ```
   - **Firebase AI Logic**: [Firebase 콘솔](https://console.firebase.google.com)에서 Android 앱(패키지명 `com.chatplan`)을 추가하고 `google-services.json`을 `app/` 폴더에 넣은 뒤, 콘솔의 **AI Logic**에서 *Gemini Developer API*를 사용 설정합니다.
   - 둘 다 없어도 빌드와 실행은 됩니다. 이때 AI 분석은 실패해서 감지함에 '분석 대기'로 쌓이고, 직접 입력으로 등록할 수 있습니다.
3. 실기기(Android 8.0 이상)에서 실행 → 권한 안내 화면에서 **알림 접근**과 **알림 표시**를 허용합니다.
   - 알림 접근 목록에서 챗플랜이 회색으로 막혀 있으면: 설정 → 애플리케이션 → 챗플랜 → ⋮ → **제한된 설정 허용**
4. 빠른 설정 타일: 상단 알림창 → 연필(편집) → **일정 만들기** 타일을 끌어다 놓습니다.

## 테스트
```
gradlew test   # 키워드 필터, AI 응답 파싱, 시간 충돌, 날짜 표기 단위 테스트
node tools/accuracy_test.mjs   # AI 추출 정확도 측정 (GEMINI_API_KEY 필요, 24개 중 22개 정답 = 91.7%)
```

## 기획서 대비 구현 범위
- 구현: 필수 기능 1~6, 선택 기능 7(일정 충돌 감지), 8(구글·삼성 캘린더 연동), 9(변경·취소 감지), 10(대화 내보내기 파일 분석)
- 알려진 제한: 재부팅하면 예약된 리마인드가 사라짐. 감지 대상 앱 목록은 기본 7개로 고정. 대화 파일은 마지막 15,000자만 분석.
