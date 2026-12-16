# FrameMate — 스마트 구도 카메라 (Android)

어디에 서고, 어디를 비추고, 언제 찍을지 알려 주는 카메라 앱입니다.
참고 사진을 겹쳐 따라 찍는 **따라 찍기**, 포토스팟의 추천 구도로 찍는 **여행지 가이드**,
목표별 기준으로 구도를 연습하는 **사진 찍기 학습** 세 가지 모드가 있습니다.

## APK 다운로드
실행 가능한 APK는 [Releases](https://github.com/coookie222/FrameMate/releases/latest)에 있습니다.
`app-debug.apk`를 안드로이드 폰(Android 10 이상)에 받아 설치하세요.
(APK 크기가 100MB를 넘어 GitHub 저장소 파일 제한 때문에 Releases에 첨부했습니다.)

팀: 정아람 · 이지현 · 정수영 · 김승완

## 실행 방법
Firebase 콘솔에서 Android 앱 `com.framemate.app`을 등록한 뒤 해당 프로젝트의
`google-services.json`을 `app/google-services.json`에 두세요. 이 파일은 Git에 포함하지 않습니다.
Authentication에서 이메일/비밀번호 로그인을 활성화하고 Cloud Firestore 데이터베이스를 만드세요.
`photoSpots` 컬렉션은 로그인한 사용자는 읽고, 문서 작성자만 수정·삭제하도록,
학습 기록(`users/{uid}/practiceRecords`)은 본인만 읽고 쓰도록 다음 규칙을 적용하세요.

```text
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /photoSpots/{spotId} {
      allow read: if request.auth != null;
      allow create: if request.auth != null
                    && request.resource.data.createdBy == request.auth.uid;
      allow update: if request.auth != null
                    && resource.data.createdBy == request.auth.uid
                    && request.resource.data.createdBy == resource.data.createdBy;
      allow delete: if request.auth != null
                    && resource.data.createdBy == request.auth.uid;
    }
    match /users/{uid}/practiceRecords/{recordId} {
      allow read, write: if request.auth != null && request.auth.uid == uid;
    }
  }
}
```

앱에서 회원가입·로그인한 뒤 포토스팟을 저장하면 이름, 위치, HTTPS 사진 주소가 Firestore에 기록됩니다.
기기에서 고른 사진 파일은 Firebase Storage에 올라가지 않고 이 기기에만 남습니다.
여러 기기에서 같은 사진을 보려면 HTTPS 이미지 주소를 입력하세요.
학습 촬영 기록은 점수·체크 항목 같은 메타데이터만 `users/{uid}/practiceRecords`에 저장하고,
사진 파일은 찍은 기기 안에만 남습니다(다른 기기에서는 사진 없이 기록만 보입니다).

### 지도 키 (여행지 탭)
여행지 탭의 Google 지도는 `local.properties`에 넣은 키로 표시됩니다. 키가 없어도 빌드·실행되며, 지도 자리에 안내 문구가 나옵니다.

```properties
MAPS_API_KEY=발급받은_지도_키
```

- 키는 팀 채널로 따로 받고, `local.properties`는 Git에 커밋하지 마세요.
- 키는 패키지 이름 `com.framemate.app`과 SHA-1로 제한되어 있습니다. 내 기기에서 지도가 회색으로만 보이면
  Android Studio 터미널에서 `./gradlew signingReport`를 실행해 `debug`의 `SHA1` 값을 키 관리자에게 보내 추가를 요청하세요.

### 지도 키 (여행지 탭)
여행지 탭의 Google 지도는 `local.properties`에 넣은 키로 표시됩니다. 키가 없어도 빌드·실행되며, 지도 자리에 안내 문구가 나옵니다.

```properties
MAPS_API_KEY=발급받은_지도_키
```

- 키는 팀 채널로 따로 받고, `local.properties`는 Git에 커밋하지 마세요.
- 키는 패키지 이름 `com.framemate.app`과 SHA-1로 제한되어 있습니다. 내 기기에서 지도가 회색으로만 보이면
  Android Studio 터미널에서 `./gradlew signingReport`를 실행해 `debug`의 `SHA1` 값을 키 관리자에게 보내 추가를 요청하세요.

1. Android Studio → **File > Open** → 이 `FrameMate` 폴더 선택
2. Gradle Wrapper가 없다고 나오면 안내에 따라 생성(또는 **OK / Use Gradle wrapper**)
3. 버전 업그레이드 제안이 나오면 받아도 됨
4. **실제 기기**로 실행 권장 (에뮬레이터 카메라는 가짜 화면)

- minSdk 29 (Android 10+) — 저장소 권한 없이 갤러리에 저장 가능

## 파일 구조
```
app/src/main/java/com/framemate/app/
├── MainActivity.kt            # 카메라 ↔ 결과 화면 전환
├── camera/
│   ├── CameraPermission.kt    # 카메라 권한 요청
│   ├── CameraScreen.kt        # 미리보기, 참고 사진 오버레이, 투명도 슬라이더, 셔터
│   └── PhotoCapture.kt        # 촬영 → Pictures/FrameMate 에 JPEG 저장
└── result/
    └── ResultScreen.kt        # 나란히 보기 / 겹쳐 보기 비교, 다시 찍기
```

## 동작
- 카메라 영역은 **3:4 고정** → 화면에 보이는 범위 = 실제 찍히는 범위.
  참고 사진도 같은 3:4 영역에 Crop으로 겹쳐서, 3주차 좌표 비교에서 기준을 맞추기 쉬움
- 투명도 10~90% 조절, 겹치기 켜기/끄기, 참고 사진 변경
- 촬영 즉시 갤러리 `Pictures/FrameMate`에 저장 → 결과 화면에서 비교

## 3주 차: 실시간 구도 가이드 연결
```
analysis/
├── CompositionAnalyzer.kt     # 카메라 ↔ 분석 모듈 약속 (인터페이스 + 결과 데이터)
├── MlKitCompositionAnalyzer.kt # ML Kit 인식·비동기 처리·결과 생성
├── CompositionScorer.kt       # 정규화 인물 정보·점수·코칭·좌표 안정화
├── PersonGeometry.kt          # 관절 외곽과 카메라 좌표 보정
├── ReferenceImageLoader.kt    # 참고 사진 → 3:4로 자른 분석용 Bitmap
└── DemoCompositionAnalyzer.kt # 화면 테스트용 가짜 분석기 (실제 인식 X)
camera/
├── FrameAnalyzer.kt           # CameraX 프레임 → 분석기 (150ms 간격, 겹치면 건너뜀)
└── GuideOverlay.kt            # 점수 배지, 코칭 카드, 삼분할 격자, 인물/목표 박스
```
- 카메라 화면 오른쪽 위 **격자 / 가이드** 버튼으로 켜고 끄기
- 셔터 누른 순간의 점수가 결과 화면에 표시됨
- 기본 분석기는 **ML Kit Pose Detection**을 사용하는 `MlKitCompositionAnalyzer`입니다. 데모 분석기는 화면 개발용으로만 남겨 두었습니다.

### 팀원별로 할 일
- **분석 담당:** `MlKitCompositionAnalyzer`가 기존 인터페이스를 구현하며 `MainActivity`에 연결되어 있습니다.
  - 결과의 `subject`, `target`은 중심·크기·여백을 계산할 수 있는 정규화 `PersonFrame`입니다.
  - `subjectBox`, `targetBox`, `score`, `tips`는 기존 가이드 UI와 호환됩니다.
  - `setViewport`와 CameraX의 sensor→view 변환으로 회전·미리보기 크롭을 보정합니다.
  - 프레임은 분석 완료 후 해제하고, 참고 사진·목표 변경 전의 오래된 결과는 표시하지 않습니다.
- **정아람 (UI):** 코칭 카드 디자인을 바꾸려면
  `CameraScreen(guideOverlay = { result, showGrid -> 내 컴포저블(result) })`로 교체.
  `CompositionResult`의 `score`, `tips`, `personDetected`를 쓰면 됨
- **김승완 (포토스팟):** `referenceUri`에 포토스팟 이미지 Uri를 넣어주면 바로 따라 찍기 시작.
  Firebase Storage의 HTTPS 다운로드 URL은 `cacheReferencePhoto(context, imageUrl)`로 앱 캐시에 저장한 뒤 받은 Uri를 `referenceUri`에 넘기면 됨

```kotlin
val referenceUri = cacheReferencePhoto(context, spot.imageUrl)
if (referenceUri != null) {
    // CameraScreen(referenceUri = referenceUri, ...)
}
```

이 함수는 HTTPS 이미지 URL만 허용하고, 12 MB 이하 이미지 파일을 앱 캐시에 저장합니다.
앱 캐시를 공유할 수 있도록 `FileProvider`가 반환한 `content://` Uri를 사용합니다.

포토스팟 정보는 Firestore에서 실시간으로 불러오고 추가·수정·삭제합니다. 선택한 갤러리 사진 Uri는 로컬에 저장하며, HTTPS 사진은 앱 캐시에 내려받아 카메라 참고 사진으로 사용합니다.

## 안정성 개선 + 자동 촬영
- **카메라 권한:** "다시 묻지 않음"으로 거절하면 **설정 열기** 버튼 표시.
  설정에서 허용하고 돌아오면 자동으로 카메라 화면으로 이동
- **참고 사진 유지:** 고른 사진을 앱 전용 폴더(`files/references`)에 복사해서 사용
  → 앱을 껐다 켜도 마지막 참고 사진이 그대로 남음. 오른쪽 **참고 사진** 칩으로 껐다 켜기 (꺼도 사진은 남아서 다시 켜면 바로 돌아옴)
  (`camera/ReferenceStore.kt`, 다른 곳에서 받은 사진도 `ReferenceStore.import()`로 넣으면 됨)
- **자동 촬영:** 오른쪽 위 **자동** 버튼을 켜면, 구도 점수가 **85점 이상**으로
  유지될 때 2·1 카운트다운 후 자동으로 촬영. 점수가 떨어지면 카운트다운 취소
  (기준 점수는 `CameraScreen.kt`의 `AUTO_CAPTURE_SCORE`)

## 알아둘 점
- Firebase 프로젝트에 앱을 등록하고 `google-services.json`을 넣어야 앱을 실행할 수 있습니다.
- `google-services.json`은 기기별 Firebase 설정 파일이므로 Git에 커밋하지 마세요.
- 지도 키(`MAPS_API_KEY`)도 `local.properties`에만 두고 Git에 커밋하지 마세요.

## 인물 분석 (1~3주 차)

- 지원 범위: 후면 카메라, 한 명의 인물. 얼굴의 신원을 식별하는 기능은 없습니다.
- 참고 사진은 SINGLE_IMAGE_MODE, 카메라는 STREAM_MODE로 분석합니다.
- 신뢰도 0.65 이상인 양쪽 어깨·골반과 총 8개 이상 관절, 또는 양쪽 어깨와
  얼굴 기준점(코·양쪽 눈·양쪽 귀 중 3개 이상)이 보이면 유효합니다. 골반이 잘린 상반신도 지원합니다.
- 얼굴이 보이면 얼굴 중심~어깨 세로 거리의 0.65배만큼(PersonGeometry.CROWN_FACE_RATIO) 얼굴 최상단을 위로 확장하여
  정수리와 머리 위 여백(`PersonFrame.headroom`)을 추정합니다. 화면 밖은 0으로 제한합니다.
  머리보다 손을 높이 들어도 머리 여백은 손끝 여백과 분리해서 유지합니다.
  머리카락·모자·옷의 정확한 실루엣이 아니며, 얼굴이 안 보이면 관절 외곽을 사용합니다.
- 참고 비교 점수: `round(100 × (1 − (0.55 × 위치오차 + 0.30 × 크기오차 + 0.15 × 머리여백오차)))`.
  위치오차는 3 × 중심 거리 / √2, 크기오차는 가로·세로 상대 오차의 평균,
  머리여백오차는 3 × 머리 위 여백 차이의 절댓값입니다.
  중심 모드에서 가로 20% 이탈은 58점, 같은 크기 참고 비교에서는 77점으로 85점 미만입니다.
  점수는 0~100으로 제한하며, 인식 실패·참고 사진 미준비 시 점수를 내지 않습니다.
- 학습 목표: 인물 중심, 풍경+인물, 삼분할. 중심은 가로·세로 위치, 삼분할은 가까운 좌우 1/3선까지의 가로 위치만 평가하고,
  풍경+인물은 중심 (0.5, 0.62), 너비 0.18, 높이 0.36의 기본 규칙을 사용합니다.
- 코칭은 위치 → 크기 → 머리 위 여백 순서입니다. 삼분할에서는 세로·크기·여백을 평가하지 않습니다. 좌우·상하 안내는 화면 속 **인물의 이동 방향**입니다.
- 150ms 최소 분석 간격, 640×480 기본 요청 해상도, KEEP_ONLY_LATEST,
  동시 추론 제한, 좌표 EMA(새 좌표 35%)로 실시간 부하와 흔들림을 줄입니다.
  실제 분석 해상도·속도는 기기에 따라 달라집니다.

### 검증

Android SDK와 JDK를 설정한 뒤 저장소 루트에서 실행합니다.

```sh
bash gradlew testDebugUnitTest assembleDebug lintDebug
```

단위 테스트는 점수·코칭, 회전·크롭 좌표, 참고 사진 교체 순서, 인식 실패,
프레임 해제와 종료 이후 콜백을 확인합니다. 테스트의 인식 결과는 가짜 관절 데이터입니다.
실제 기기에서 세로/가로 회전, 인물 가림·이탈·재등장, 빠른 사진 교체,
장시간 촬영의 지연·발열을 확인하고 임계값을 조정해야 합니다.

## 이슈·PR·자동 검사

작업 유형별 이슈 템플릿, Android CI, CodeRabbit 연결 방법은 [GitHub 작업 흐름](docs/github-workflow.md)을 참고하세요.

## 학습 UI 분석 연동

실제 분석기 연결, 학습 점수와 따라 찍기 점수의 구분, 자동 테스트 범위와 실기기 검증표는 [학습 분석 검증](docs/learning-analysis-validation.md)을 참고하세요.
