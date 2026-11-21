# FrameMate — 카메라·참고 사진·인물 구도 분석

1~2주 차 범위: CameraX 촬영, 참고 사진 불러오기, 반투명 오버레이·투명도 조절, 촬영 결과 저장·비교.

## 실행 방법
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
  Firebase Storage 이미지(https URL)를 쓰려면 먼저 기기에 내려받아 Uri로 넘기는 처리 필요

## 안정성 개선 + 자동 촬영
- **카메라 권한:** "다시 묻지 않음"으로 거절하면 **설정 열기** 버튼 표시.
  설정에서 허용하고 돌아오면 자동으로 카메라 화면으로 이동
- **참고 사진 유지:** 고른 사진을 앱 전용 폴더(`files/references`)에 복사해서 사용
  → 앱을 껐다 켜도 마지막 참고 사진이 그대로 남음. 오른쪽 위 **참고 해제 ✕**로 지우기
  (`camera/ReferenceStore.kt`, 다른 곳에서 받은 사진도 `ReferenceStore.import()`로 넣으면 됨)
- **자동 촬영:** 오른쪽 위 **자동** 버튼을 켜면, 구도 점수가 **85점 이상**으로
  유지될 때 2·1 카운트다운 후 자동으로 촬영. 점수가 떨어지면 카운트다운 취소
  (기준 점수는 `CameraScreen.kt`의 `AUTO_CAPTURE_SCORE`)

## 인물 분석 (1~3주 차)

- 지원 범위: 후면 카메라, 한 명의 인물. 얼굴의 신원을 식별하는 기능은 없습니다.
- 참고 사진은 SINGLE_IMAGE_MODE, 카메라는 STREAM_MODE로 분석합니다.
- 신뢰도 0.65 이상 관절 중 어깨·골반 네 점과 총 8개 이상이 화면에 있어야 유효합니다.
  박스는 보이는 관절의 외곽이며 머리카락·옷까지 포함하는 정확한 실루엣은 아닙니다.
- 참고 비교 점수: `round(100 × (1 − (0.65 × 위치오차 + 0.35 × 크기오차)))`.
  위치오차는 중심 거리 / √2, 크기오차는 가로·세로 상대 오차의 평균입니다.
  점수는 0~100으로 제한하며, 인식 실패·참고 사진 미준비 시 점수를 내지 않습니다.
- 학습 목표: 인물 중심, 풍경+인물, 삼분할. 중심·삼분할은 위치만 평가하고,
  풍경+인물은 중심 (0.5, 0.62), 너비 0.18, 높이 0.36의 기본 규칙을 사용합니다.
- 코칭은 위치 → 크기 순서입니다. 좌우·상하 안내는 화면 속 **인물의 이동 방향**입니다.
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
