# 튼튼 만보기 (Android)

노령층도 쓰기 쉬운 만보기 앱. Kotlin + Jetpack Compose, 최소 Android 8.0.

## 기능
- 휴대폰 걸음 센서(TYPE_STEP_COUNTER)로 걸음 세기, 화면이 꺼져도 계속 (포그라운드 서비스 + 알림창 표시)
- 재부팅 후 자동 재시작, 재부팅 시 센서 초기화 보정 (부팅 횟수 비교)
- 오늘: 큰 원형 진행도, 남은 걸음, 거리·칼로리·시간, **소리로 듣기(TTS)**
- 기록: 최근 7일 막대그래프, 평균, 연속 달성, 30일 목록
- 설정: 글자 크기 3단계, 목표(−/+ 버튼과 빠른 선택), 키·몸무게, 밝게/어둡게
- 목표 달성 알림 (하루 한 번)
- 바탕화면 위젯: 오늘 걸음 수·진행 막대, 크기 조절 가능, 누르면 앱 열림 (걷는 중 20초마다 갱신)
- 인터넷 권한 없음, 모든 기록은 기기 안에만 저장

## 빌드
GitHub에 올리면 Actions(`만보기 앱 빌드`)가 자동으로 빌드합니다.
Actions 실행 결과 화면 아래 Artifacts에서 받으세요.
- `manbogi-debug-apk`: 휴대폰에 바로 설치해 시험해 볼 APK
- `manbogi-release-aab`: Play 스토어에 올릴 파일

Android Studio에서 `pedometer` 폴더를 열어도 됩니다.

## Play 스토어용 서명 키 (처음 한 번)
```
keytool -genkeypair -v -keystore upload.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
base64 -w0 upload.jks   # 출력된 글자를 복사
```
GitHub 저장소 Settings → Secrets and variables → Actions 에 추가:
`MANBOGI_KEYSTORE_BASE64`, `MANBOGI_KEYSTORE_PASSWORD`, `MANBOGI_KEY_ALIAS`(upload), `MANBOGI_KEY_PASSWORD`

**upload.jks 파일과 비밀번호는 잃어버리면 안 됩니다. 저장소에 올리지 마세요.**

## Play Console에서 할 일
1. 앱 만들기 → `release-aab`의 .aab 업로드 (처음엔 '내부 테스트' 권장)
2. 스토어 등록정보: `store/listing-ko.md`, `store/` 이미지 사용
3. 개인정보처리방침 URL: `pedometer/privacy.html` 주소 (GitHub Pages)
   - 앱 안 링크: `MainActivity.PRIVACY_URL`. 실제 주소와 같은지 확인
   - privacy.html 맨 아래 문의 이메일을 채우세요
4. 앱 콘텐츠
   - 데이터 보안: "데이터 수집 안 함 / 공유 안 함"
   - **건강 앱 신고**: 피트니스(걸음 수 측정) 선택
   - **포그라운드 서비스 권한 신고**: 유형 `health`, 이유 "화면이 꺼진 동안 걸음 수를 세고 알림에 표시". 동작 영상 링크(유튜브 일부공개)가 필요합니다
   - 광고 없음, 대상 연령 18세 이상(또는 전체)
5. 개인 개발자 계정은 **비공개 테스트 12명 이상 × 14일**을 거쳐야 프로덕션 출시가 가능합니다

## 바꿀 수 있는 것
- 앱 ID: `app/build.gradle.kts`의 `applicationId` (스토어에 한 번 올리면 못 바꿈)
- 버전: 업데이트마다 `versionCode`를 1씩 올리기
