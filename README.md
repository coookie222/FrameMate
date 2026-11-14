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

## 3주 차 연결 포인트
- **구도 분석(정수영)**: `CameraScreen`의 controller에
  `setEnabledUseCases(IMAGE_CAPTURE or IMAGE_ANALYSIS)` +
  `setImageAnalysisAnalyzer(executor) { imageProxy -> ... }` 로 프레임 전달
- **점수·코칭 팝업(정아람)**: `CameraScreen(guideOverlay = { ... })` 슬롯에 그리면
  카메라 영역(3:4) 위에 표시됨
- **포토스팟 연결(김승완)**: `referenceUri`에 포토스팟 이미지 Uri를 넣어주면 바로 따라 찍기 시작

## 알아둘 점
- Photo Picker로 고른 Uri는 앱 실행 중에만 접근 권한이 유지됨.
  나중에 참고 사진을 저장해두고 다시 쓰려면 앱 내부 저장소로 복사하거나 Firebase Storage에 업로드 필요
