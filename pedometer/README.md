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
- 모든 걸음 기록은 기기 안에만 저장
- 광고(AdMob): 기록·설정 화면 맨 아래 배너만. 오늘 화면·위젯·알림에는 없음. 유럽 등은 동의 창(UMP)

## 광고 켜기 (AdMob)
1. AdMob → 앱 → 앱 추가 → Android, 'Google Play에 등록됨'(출시 전이면 '아니요') → 이름 `튼튼 만보기`
   - **버스 앱 ID를 같이 쓰면 안 됩니다.** 앱마다 새로 등록해야 수익·정책이 제대로 잡힙니다.
2. 그 앱에서 광고 단위 → **배너** 만들기
3. `pedometer/gradle.properties`에 넣기
   ```
   ADMOB_APP_ID=ca-app-pub-8664581952774136~(앱 ID 뒷자리)
   ADMOB_BANNER_ID=ca-app-pub-8664581952774136/(배너 ID 뒷자리)
   ```
   비어 있으면 출시 빌드는 광고 없이 동작하고, 테스트용(debug) APK는 항상 구글 테스트 광고를 보여 줍니다.
4. AdMob → 개인정보 보호 및 메시지 → GDPR 메시지 만들기 (유럽 동의 창)
5. Play Console: 앱 콘텐츠 → 광고 '예', 데이터 보안에 "기기 또는 기타 ID(광고)" 수집·공유 표시
6. 앱이 Play에 출시되면 AdMob에서 앱을 스토어와 연결

## 빌드
**휴대폰 시험 설치:** https://github.com/kanggun1983/my-scanner/releases/download/manbogi-test/manbogi-test.apk
(빌드할 때마다 이 주소의 파일이 최신으로 바뀝니다)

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
2. 스토어 등록정보: `store/listing-ko.md`, `store/` 이미지 사용, 연락처 이메일 `jeonguk.transit.app@gmail.com`
3. 개인정보처리방침 URL: `pedometer/privacy.html` 주소 (GitHub Pages)
   - 앱 안 링크: `MainActivity.PRIVACY_URL`. 실제 주소와 같은지 확인
4. 앱 콘텐츠
   - 데이터 보안: 걸음·건강 정보는 수집 안 함. 광고를 켰다면 "기기 또는 기타 ID"를 광고 목적으로 수집·공유
   - **건강 앱 신고**: 피트니스(걸음 수 측정) 선택
   - **포그라운드 서비스 권한 신고**: 유형 `health`, 이유 "화면이 꺼진 동안 걸음 수를 세고 알림에 표시". 동작 영상 링크(유튜브 일부공개)가 필요합니다
   - 광고 포함 여부(광고를 켰으면 "예"), 대상 연령 18세 이상 권장(어린이 대상이면 광고 규정이 엄격해짐)
5. 개인 개발자 계정은 **비공개 테스트 12명 이상 × 14일**을 거쳐야 프로덕션 출시가 가능합니다

## 바꿀 수 있는 것
- 앱 ID: `app/build.gradle.kts`의 `applicationId` (스토어에 한 번 올리면 못 바꿈)
- 버전: 업데이트마다 `versionCode`를 1씩 올리기
