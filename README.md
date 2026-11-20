# FrameMate — 카메라 & 참고 사진 (담당: 이지현)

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
  참고 사진도 같은 3:4 영역에 Crop으로 겹쳐서, 3주차 좌표 비교(정수영)에서 기준을 맞추기 쉬움
- 투명도 10~90% 조절, 겹치기 켜기/끄기, 참고 사진 변경
- 촬영 즉시 갤러리 `Pictures/FrameMate`에 저장 → 결과 화면에서 비교

## 3주 차: 실시간 구도 가이드 연결
```
analysis/
├── CompositionAnalyzer.kt     # 카메라 ↔ 분석 모듈 약속 (인터페이스 + 결과 데이터)
├── ReferenceImageLoader.kt    # 참고 사진 → 3:4로 자른 분석용 Bitmap
└── DemoCompositionAnalyzer.kt # 화면 테스트용 가짜 분석기 (실제 인식 X)
camera/
├── FrameAnalyzer.kt           # CameraX 프레임 → 분석기 (150ms 간격, 겹치면 건너뜀)
└── GuideOverlay.kt            # 점수 배지, 코칭 카드, 삼분할 격자, 인물/목표 박스
```
- 카메라 화면 오른쪽 위 **격자 / 가이드** 버튼으로 켜고 끄기
- 셔터 누른 순간의 점수가 결과 화면에 표시됨
- 지금은 **데모 분석기**라 점수·문구가 일정 시간마다 바뀌기만 함

### 팀원별로 할 일
- **정수영 (분석):** `CompositionAnalyzer`를 구현하고,
  `MainActivity`의 `DemoCompositionAnalyzer()`를 내 클래스로 바꾸면 끝.
  - `analyze()`에서 **image.close()** 와 **onResult 한 번 호출**은 꼭 지키기
  - 좌표는 카메라 영역(세로 3:4) 기준 **0~1 정규화**. 참고 사진은 이미 3:4로 잘려서 들어옴
  - ML Kit: `InputImage.fromMediaImage(image.image!!, image.imageInfo.rotationDegrees)`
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
  유지될 때 3·2·1 카운트다운 후 자동으로 촬영. 점수가 떨어지면 카운트다운 취소
  (기준 점수는 `CameraScreen.kt`의 `AUTO_CAPTURE_SCORE`)
