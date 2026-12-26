<div align="center">

<img src="docs/images/icon.png" width="96" alt="커밋 한 칸 앱 아이콘">

# 커밋 한 칸

**내 GitHub 기여 그래프(잔디)를 안드로이드 홈 화면 위젯으로 보여 주는 앱**

![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)

<img src="docs/images/home-widget.png" width="200" alt="홈 화면에 놓인 잔디 위젯">&nbsp;
<img src="docs/images/dashboard.png" width="200" alt="연속 기여일과 1년 달력을 보여 주는 잔디 화면">&nbsp;
<img src="docs/images/month.png" width="200" alt="고른 날 한 일을 보여 주는 한 달 화면">&nbsp;
<img src="docs/images/widget-settings.png" width="200" alt="테마·색·배경 불투명도를 고르는 위젯 설정 화면">

</div>

## 주요 기능

### 홈 화면 위젯

- 위젯 크기에 맞춰 보여 주는 주 수가 달라져요. 작게 놓으면 최근 몇 주만, 넓게 놓으면 1년 가까이 보여요.
- 위젯마다 모양을 따로 정해요: 테마(시스템·라이트·다크), 색(초록·파랑·보라·주황), 배경 불투명도, 요약 줄과 월 이름 표시.
- 휴대폰을 다크 모드로 바꾸면 위젯도 바로 어두운 색으로 바뀌어요.
- 위젯을 누르면 앱이 열리면서 기여 기록을 새로 받아 와요.

<p align="center">
  <img src="docs/images/widgets.png" width="720" alt="초록·파랑·보라 색과 라이트·다크 테마로 그린 위젯 네 개">
</p>

### 잔디 화면

- 연속 기여일과 최장 기록, 오늘 기여 수, 최근 7일을 한눈에 보여 줘요.
- 최근 1년을 달마다 나눈 달력으로 보여 줘요.
- 홈 화면에 놓인 위젯 목록에서 위젯마다 설정을 바꿀 수 있어요.

### 한 달 화면

- 날짜별 기여 수와 그 달의 합계, 기여한 날, 하루 최고 기록을 보여 줘요.
- 날짜를 누르면 그날 한 일을 보여 줘요: 커밋한 저장소, 연 PR과 이슈, 리뷰, 새로 만든 저장소.
- 비공개 저장소 기여도 보여 줘요. GitHub에서 앱에 연결한 저장소는 무엇을 했는지까지, 연결하지 않은 저장소는 기여 수만 보여요.

### 잔디 알림

- 오늘 기여가 없으면, 정한 시각(18~22시 중 하나)부터 자정 전까지 30분 또는 1시간마다 알려 줘요.
- 기여가 확인되면 그날 남은 알림은 보내지 않아요. 알림의 '오늘은 그만'으로 멈출 수도 있어요.
- 연속 기록이 끊기기 전에 자정까지 남은 시간을 알려 줘요.

### 그 밖에

- 3시간마다 백그라운드에서 자동으로 새로 받아 와요. 배터리가 부족하면 건너뛰어요.
- 한국어와 영어를 지원해요. Android 13 이상에서는 이 앱의 언어만 따로 고를 수 있어요.
- 큰 글자 설정에서도 화면이 잘리지 않고, 화면 읽기 프로그램(TalkBack)용 설명이 들어 있어요.

## 로그인과 개인정보

- **GitHub App 기기 코드 방식으로 로그인해요.** 앱에 나온 코드를 GitHub 승인 페이지에 입력하고 Authorize를 누르면 돼요. 비밀번호는 앱에 입력하지 않아요.
- **읽기 권한만 요청해요.** 비공개 저장소는 GitHub에서 직접 고른 것만 앱이 볼 수 있어요. 앱 설정의 'GitHub에서 앱 권한 관리'에서 언제든 바꾸거나 끊을 수 있어요.
- **로그인 토큰은 기기 안에 암호화해 저장해요** (AES-256-GCM, 키는 Android Keystore에 보관).
- **별도 서버가 없어요.** 앱은 GitHub(`github.com`, `api.github.com`, 프로필 이미지)하고만 통신해요.
- 로그아웃하면 기기에 저장된 토큰과 기여 기록을 지워요.

### 앱이 요청하는 권한

| 권한 | 쓰는 곳 |
|---|---|
| 인터넷, 네트워크 상태 | GitHub에서 기여 기록 받기 |
| 알림 | 잔디 알림 |
| 정확한 알람 | 정한 시각에 오늘 기여를 확인 |
| 부팅 완료 수신 | 휴대폰을 다시 켠 뒤 잔디 알림 다시 예약 |

## 직접 빌드하기

필요한 것: JDK 17, Android SDK 36 (Android Studio를 쓰면 함께 설치돼요)

```bash
git clone https://github.com/YeongGyu1110/github-grass-widget.git
cd github-grass-widget
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest  # 단위 테스트와 화면 테스트 (Robolectric)
```

## 기술 스택

| 영역 | 사용한 것 |
|---|---|
| 언어 | Kotlin |
| 화면 | Jetpack Compose, Material 3 |
| 위젯 | App Widget (위젯 크기에 맞춰 잔디를 비트맵으로 직접 그려 `RemoteViews`에 넣음) |
| 백그라운드 | WorkManager (주기 동기화), AlarmManager (잔디 알림) |
| 데이터 | GitHub GraphQL API |
| 로그인 | GitHub App Device Flow, Custom Tabs |
| 테스트 | JUnit, Robolectric, Compose UI Test |

```
app/src/main/java/com/ghwidget/app/
├── data/      GitHub API, 로그인과 토큰 암호화, 저장소
├── ui/        Compose 화면 (잔디·한 달·위젯 설정·설정)
├── widget/    홈 화면 위젯과 잔디 그리기
├── work/      백그라운드 동기화
└── reminder/  잔디 알림
```
