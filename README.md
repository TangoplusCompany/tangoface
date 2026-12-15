# TangoFace — Android 얼굴분석 & 3D 얼굴 스캔 플랫폼

TangoFace는 **Android 태블릿 얼굴·체형 분석 앱**, **모바일/웹 3D 얼굴 파노라마 스캐너**, 그리고 **Next.js + Supabase + Colab GPU 3D 복원 백엔드**로 구성된 멀티 모듈 프로젝트입니다.

---

## 프로젝트 구조

```text
tangoface/
├── xml/                        # 메인 Android 태블릿 앱 (Kotlin + XML ViewBinding + C++ NDK + OrbbecSDK)
│   ├── app/                    # 메인 애플리케이션 모듈
│   │   ├── src/main/cpp/       # Native C++ 영상/포인트클라우드 처리 (CMake)
│   │   ├── src/main/assets/    # 온디바이스 AI 모델(.task, .onnx) 및 Lottie JSON
│   │   └── libs/               # 로컬 .aar 라이브러리
│   └── obsensor_jni/           # OrbbecSDK 3D 뎁스 센서 JNI 모듈
│
├── compose/                    # Android 앱 Jetpack Compose 버전 모듈
│   ├── app/
│   └── obsensor_jni/
│
└── tangoface-3dscan-rn/        # 3D 얼굴 스캔 웹/모바일 클라이언트 & 서버리스 백엔드
    ├── src/                    # Expo React Native Web 스캐너 (X-Z 평면 자이로 가이드, 영상 첨부)
    └── backend/                # Next.js App Router API (Vercel 배포, Supabase & Colab 워커 연동)
```

---

## 3D 얼굴 스캔 전체 아키텍처

```text
[Android 태블릿 (xml/)]
   │ 1. POST /api/sessions (6자리 일회용 PIN 발급)
   │ 5. GET /api/sessions/{id}/status (2초 폴링 + 네트워크 끊김 자동 재시도)
   │ 6. GET /api/sessions/{id}/result -> GLB 자동 다운로드 (filesDir/models/{id}.glb)
   ▼
[Next.js Backend (Vercel)] ◀── 30초 heartbeat ──▶ [Google Colab FastAPI GPU Worker]
   │ 2. POST /api/sessions/pair                        ▲ (trycloudflare.com 터널)
   │ 3. POST /api/uploads/presign                      │ POST /jobs (영상 다운로드 -> 3D 복원)
   │ 4. POST /api/uploads/complete                     │ PUT results/{id}/model.glb
   ▲                                                   ▼
[스마트폰 웹 스캐너 (tangoface-3dscan-rn/)] ──▶ [Supabase (PostgreSQL & Storage)]
  (X-Z 평면 100° 가이드 촬영 / 최대 30초·50MB 첨부)     - videos 버킷 (Private, max 200MB)
                                                         - results 버킷 (Private, max 100MB, model/gltf-binary)
```

---

## 모듈별 개발 환경

### 1. Android 메인 앱 (`xml/`)

| 항목                            | 버전 / 설정                |
| :------------------------------ | :------------------------- |
| **AGP (Android Gradle Plugin)** | `8.13.2`                   |
| **Kotlin**                      | `2.0.21`                   |
| **Compile / Target SDK**        | `36`                       |
| **Min SDK**                     | `30` (Android 11)          |
| **NDK / CMake**                 | `21.4.7075529` / `3.18.1`  |
| **JVM Target**                  | Java `11`                  |
| **Version Name**                | `2.0.5`                    |
| **지원 ABI**                    | `arm64-v8a`, `armeabi-v7a` |

### 2. Android Compose 모듈 (`compose/`)

| 항목                           | 버전 / 설정        |
| :----------------------------- | :----------------- |
| **AGP / Kotlin**               | `9.1.1` / `2.2.10` |
| **Compile / Target / Min SDK** | `36` / `36` / `31` |
| **NDK**                        | `21.4.7075529`     |

### 3. 3D 스캔 웹 클라이언트 & 백엔드 (`tangoface-3dscan-rn/`)

| 영역                                  | 주요 기술 스택                                                                                          |
| :------------------------------------ | :------------------------------------------------------------------------------------------------------ |
| **Frontend (`tangoface-3dscan-rn/`)** | Expo `~58.0.23`, React `19.3.0`, React Native `0.88.1`, React Native Web `^0.21.4`, TypeScript `~6.0.3` |
| **Backend (`backend/`)**              | Next.js `^15.1.7`, `@supabase/supabase-js` `^2.49.1`, Zod `^3.24.2`, Vitest `^3.0.7`                    |

---

## 온디바이스 AI / ML 모델 (`app/src/main/assets/`)

| 모델 / 에셋                                | 용도                                    | 비고                                                                                                                                                             |
| :----------------------------------------- | :-------------------------------------- | :--------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `face_landmarker.task`                     | 얼굴 랜드마크 및 표정/대칭 추출         | [MediaPipe Face Landmarker](https://github.com/google-ai-edge/mediapipe-samples/blob/main/examples/face_landmarker/ios/FaceLandmarker/face_landmarker.task)      |
| `pose_landmarker_full.task`                | 전신·자세 랜드마크 인식                 | [MediaPipe Pose Landmarker](https://github.com/google-ai-edge/mediapipe-samples/blob/main/examples/pose_landmarker/ios/PoseLandmarker/pose_landmarker_full.task) |
| `modnet.onnx`                              | 인물 배경 분리 (Matting / Segmentation) | ONNX Runtime (`1.17.0`)                                                                                                                                          |
| `focusing_screen.json`, `jaw_guide_*.json` | 촬영 가이드 UI 애니메이션               | Lottie (`6.4.0`)                                                                                                                                                 |

---

## Android 주요 라이브러리 (`xml/`)

### UI / 시각화

| 라이브러리                      | 버전               | 용도                    |
| :------------------------------ | :----------------- | :---------------------- |
| Material Components / AppCompat | `1.12.0` / `1.7.1` | Android UI 컴포넌트     |
| Lottie                          | `6.4.0`            | 벡터 가이드 애니메이션  |
| Shimmer                         | `0.5.0`            | 로딩 스켈레톤 효과      |
| Balloon                         | `1.6.4`            | 툴팁 UI                 |
| ProgressView                    | `1.1.3`            | 진행률 프로그레스 바    |
| MPAndroidChart                  | `v3.1.0`           | 분석 차트 시각화        |
| SubsamplingScaleImageView       | `3.10.0`           | 고해상도 이미지 줌 뷰어 |
| BlurView                        | `3.2.0`            | 실시간 블러 오버레이    |

### 카메라 / 미디어 / 3D 센서

| 라이브러리                 | 버전       | 용도                     |
| :------------------------- | :--------- | :----------------------- |
| CameraX                    | `1.5.0`    | 카메라 캡처 및 녹화      |
| Media3 ExoPlayer           | `1.5.1`    | 미디어/가이드 영상 재생  |
| OrbbecSDK (`obsensor_jni`) | Native JNI | 3D 뎁스/컬러 카메라 연동 |

### 네트워크 / DB / AI / Firebase

| 라이브러리                                | 버전                          | 용도                                         |
| :---------------------------------------- | :---------------------------- | :------------------------------------------- |
| Retrofit2 / OkHttp3 Logging / Gson        | `2.9.0` / `4.12.0` / `2.11.0` | REST API 통신, 폴링 및 GLB 스트리밍 다운로드 |
| Room / SQLCipher                          | `2.8.1` / `4.5.4`             | 로컬 ORM 데이터베이스 및 암호화              |
| MediaPipe Tasks Vision                    | `0.10.26`                     | 온디바이스 얼굴/자세 인식                    |
| ONNX Runtime Android                      | `1.17.0`                      | `modnet.onnx` 세그멘테이션 추론              |
| Google Generative AI SDK                  | `0.9.0`                       | Gemini API 연동                              |
| Firebase BOM (Analytics, Crashlytics NDK) | `34.1.0`                      | 분석 및 네이티브 크래시 모니터링             |

---

## 빌드 및 실행 방법

### 1. Android 앱 (`xml/`)

**사전 요구사항**

- Android Studio에서 NDK `21.4.7075529`, CMake `3.18.1` 설치 (SDK Manager → SDK Tools)
- `xml/local.properties`에 `GEMINI_API_KEY=...` 설정 및 `xml/keystore/` 서명 키 파일 확인

```bash
cd xml
./gradlew.bat compileDebugKotlin   # Kotlin 컴파일 검증
./gradlew.bat assembleDebug        # Debug APK 빌드
```

### 2. 3D 스캔 웹 클라이언트 (`tangoface-3dscan-rn/`)

```bash
cd tangoface-3dscan-rn
npm install
npm run web          # 로컬 개발 서버 실행
npm run build:web    # 웹 정적 번들 빌드 (dist/)
```

### 3. Next.js 백엔드 (`tangoface-3dscan-rn/backend/`)

환경변수 템플릿은 `tangoface-3dscan-rn/backend/.env.example`을 참고하세요. (Supabase 키, `TABLET_API_KEY`, `WORKER_SECRET`, `WORKER_REGISTER_SECRET` 등 필요)

```bash
cd tangoface-3dscan-rn/backend
npm install
npm run typecheck    # TypeScript 타입 검사
npm test             # Vitest 단위 테스트 실행
npm run build        # Next.js 프로덕션 빌드
```

---

## 프로젝트 가이드 2026.12

### 1. Android 앱 화면 구조 (`xml/`)

앱의 메인 진입점은 `MainActivity`이며, 하단 탭(`BottomNavigationView`)과 서브 프래그먼트(`navigateToSubFragment`), 그리고 3D 뎁스 카메라 전용 액티비티(`DepthCameraActivity`)로 구성됩니다.

> **네이밍 규칙**: `M*Fragment`는 **측정(Measure)** 화면, `I*Fragment`는 **결과 조회(Info)** 화면입니다.

```text
MainActivity (바텀 탭 컨테이너: flMain)
├── [탭 1] MainFragment (홈 / 검사 선택)
│   ├── 간편 검사 / 정밀 검사 / 페이스 보우 ──▶ DepthCameraActivity (Orbbec 3D 뎁스 카메라 측정)
│   │   ├── OnBoardingDialogFragment / UserSetupDialogFragment (측정자 정보 입력)
│   │   ├── MNormalFragment       (간편 검사: 정면 -> 목 폄)
│   │   ├── MExpertFragment       (정밀 검사: 정면 -> 턱 좌/우 가측 이동 -> 목 폄, JawGuideDialogFragment)
│   │   └── MBowFragment          (페이스 보우: HSV 마커 트래킹)
│   │   └── (완료 시 DB 저장 후 MainActivity 복귀 -> InfoContainerFragment 자동 이동)
│   │
│   ├── 사진 검사 ──────────────────────────▶ MImageFragment (갤러리 사진 기반 분석, 뎁스 카메라 미사용)
│   ├── 3D 얼굴 스캔 ───────────────────────▶ ModelScanFragment (QR + 6자리 PIN 발급 및 3D 복원 대기)
│   │   ├── DirectScanCameraDialogFragment  (태블릿 직접 촬영 / 로컬 영상 업로드)
│   │   └── UserSetupDialogFragment         (복원 진행 3초 후 자동 노출)
│   └── 대기 화면 슬라이드 ─────────────────▶ WaitingDialogFragment (포스터 롤링)
│
├── [탭 2] MeasureHistoryFragment (측정 이력 검색/목록)
│   └── InfoContainerFragment (measureType별 결과 화면 분기: flIC)
│       ├── 0 (NORMAL) ──▶ INormalFragment      (간편 검사 결과)
│       ├── 1 (EXPERT) ──▶ IExpertFragment      (정밀 검사 결과 + 턱 궤적/영상 재생)
│       ├── 2 (BOW)    ──▶ IBowDialogFragment / IBowSelectDialogFragment
│       ├── 3 (IMAGE)  ──▶ IImageFragment       (사진 검사 결과)
│       └── 4 (SCAN)   ──▶ IModelScanFragment   (WebView 기반 Three.js 3D .glb 뷰어)
│
└── [탭 3] SettingsFragment (설정)
    ├── PosterManageFragment        (슬라이드 포스터 관리)
    ├── StatisticsFragment          (사전 체크리스트 통계)
    ├── BackupFragment              (측정 데이터 ZIP 내보내기/불러오기)
    └── DepthCameraSettingsActivity (뎁스 카메라 각도 조정, 현재 메뉴 주석 처리)
```

- **`NormalCameraActivity`**: 일반 카메라 테스트/보조용 액티비티 (`AndroidManifest.xml` 등록, 현재 메인 플로우에서는 `DepthCameraActivity` 사용).

---

### 2. 건드리면 안 되는 영역 (OrbbecSDK / Native / 핵심 인프라)

아래 모듈과 파일은 하드웨어 SDK, JNI 네이티브 빌드, 앱 서명 및 전역 제어와 강하게 결합되어 있으므로 **원인을 정확히 파악하지 않은 상태에서 임의 수정·업그레이드·삭제하지 마세요.**

| 경로                                                                                                                                               | 역할                                                                   | 주의사항                                                                                                                                                                                                                                                                                                                                                                                           |
| :------------------------------------------------------------------------------------------------------------------------------------------------- | :--------------------------------------------------------------------- | :------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `xml/obsensor_jni/`<br>`compose/obsensor_jni/`                                                                                                     | **OrbbecSDK 공식 Android JNI 라이브러리 모듈** (`com.orbbec.obsensor`) | 벤더 제공 모듈입니다. 내부 `libs/`(`.so` 바이너리), `src/main/cpp/` JNI 브릿지, `build.gradle`의 CMake/ABI 설정을 수정하면 뎁스 카메라 인식이 깨집니다.                                                                                                                                                                                                                                            |
| `xml/gradle.properties`<br>(`ob_ndk_version=21.4.7075529`)<br>`xml/app/build.gradle.kts` (`ndkVersion`, `cmake 3.18.1`, `abiFilters`, `pickFirst`) | **NDK / CMake / STL 링크 설정**                                        | NDK 버전(`21.4.7075529`)이나 CMake(`3.18.1`), `c++_shared` / `pickFirst("lib/.../libc++_shared.so")` 설정을 변경하면 `obsensor_jni` 및 `libtangoface.so` 빌드·런타임 링크 에러가 발생합니다.                                                                                                                                                                                                       |
| `xml/app/src/main/java/.../orbbec/`                                                                                                                | **Orbbec 카메라 기반 클래스 및 OpenGL 렌더러**                         | - `BaseActivity.java`: USB 뎁스 카메라 연결/해제(`DeviceChangedCallback`) 및 `initSDK()` 관리 (`DepthCameraActivity`가 상속)<br>- `MyApplication.java`: `AndroidManifest.xml`의 `Application` 클래스 (`GlbBakingLockManager.init(this)` 호출)<br>- `view/` (`OBGLView`, `OBRender`, `OpenGlColorMultiView`), `bean/FrameCopy.java`, `utils/GlUtil.java`: OpenGL ES 실시간 프레임 렌더링 파이프라인 |
| `xml/app/src/main/cpp/` (`CMakeLists.txt`, `tangoface.cpp`)                                                                                        | **앱 자체 Native C++ 라이브러리 (`libtangoface.so`)**                  | JNI 메서드 시그니처 변경 시 Kotlin/Java 바인딩과 반드시 동기화해야 합니다.                                                                                                                                                                                                                                                                                                                         |
| `xml/app/src/main/assets/` (`face_landmarker.task`, `pose_landmarker_full.task`, `modnet.onnx`)                                                    | **온디바이스 AI 추론 모델 파일**                                       | 파일명 변경·삭제 시 `FaceLandmarkerHelper`, `PoseLandmarkerHelper`, `OrtSession` 초기화가 실패합니다.                                                                                                                                                                                                                                                                                              |
| `xml/keystore/` (`tangoface.jks`, `debug.jks`, `signature.properties`)                                                                             | **APK 서명 키스토어**                                                  | 분실 시 기존 설치 앱 위에 업데이트 설치가 불가능하며, 외부 저장소에 유출되지 않도록 주의하세요.                                                                                                                                                                                                                                                                                                    |
| `xml/app/google-services.json`<br>`xml/local.properties`<br>`strings.xml` (`x_tablet_key`)                                                         | **Firebase / Gemini / 3D 스캔 백엔드 인증 키**                         | `local.properties`의 `GEMINI_API_KEY`가 없으면 `BuildConfig` 생성 단계에서 빌드가 실패합니다. `x_tablet_key`는 백엔드 `TABLET_API_KEY`와 일치해야 합니다.                                                                                                                                                                                                                                          |

---

### 3. 유지보수 시 주요 주의사항

1. **태블릿 가로/기본 레이아웃 동시 관리**
   - `xml/app/src/main/res/layout/`과 `xml/app/src/main/res/layout-sw600dp-land/`(및 `layout-sw600dp/`)에 동일 이름의 XML이 공존합니다.
   - View ID를 추가/변경할 때는 양쪽 폴더의 XML을 모두 맞춰야 ViewBinding 오류나 특정 화면 비율에서의 누락을 막을 수 있습니다.
   - `CardView`/`FrameLayout` 내부에서는 **뒤에 선언된 뷰가 위에 그려지므로** 이미지(`ivMEFrame`/`ivMNFrame`) 위에 텍스트(`tvMESeq`/`tvMNSeq`)가 와야 합니다.

2. **`InputViewModel.isFinishInput` 사용 규칙**
   - 사용자 정보 입력 완료 알림은 `ivm.completeInput()`(`true`), 상태 초기화/소비는 반드시 `ivm.resetInput()`(`false`)을 사용하세요.
   - 옵저버 내부에서 `completeInput()`을 호출하면 `LiveData`가 메인 스레드 무한 루프(ANR)에 빠집니다.

3. **3D 스캔 백엔드 & 웹 배포 연동**
   - Android 앱(`FaceScanApiClient.BASE_URL`)은 `https://tangoface-backend.vercel.app/`을 바라봅니다.
   - `tangoface-3dscan-rn/`(스마트폰 웹 스캐너)과 `tangoface-3dscan-rn/backend/`(Next.js API)는 `develop` 브랜치 푸시 시 Vercel에 자동 배포됩니다.
   - 3D 모델 생성 중(`UPLOADED`, `PROCESSING`, `DONE` 저장 전)에는 `GlbBakingLockManager`가 앱 전역 터치·뒤로가기·화면 회전을 잠그며, `ModelScanFragment`의 `BAKING_CANCEL_DELAY_MS`(360초) 이후에만 대기 취소 버튼 터치가 허용됩니다.

4. **로컬 DB (`Room` + `SQLCipher`)**
   - 측정 데이터는 `FaceDatabase`에 저장되며, 앱 내 `BackupFragment`를 통해 ZIP 형태로 내보내기/불러오기가 가능합니다.
   - `FaceStatic` 등 엔티티 스키마 변경 시 기존 태블릿 데이터 호환성(Migration 또는 백업/복원)을 반드시 확인하세요.

---

### 4. 현재 태블릿, 뎁스카메라 위치

#### 태블릿 (총 3대)

| 번호 | 구분           | 현재 위치                                           | 비고                             |
| :--- | :------------- | :-------------------------------------------------- | :------------------------------- |
| 1    | 제품 제작용 #1 | 보유중                                              |                                  |
| 2    | 제품 제작용 #2 | 리얼라인 (서울 강남구 청담동 12-12, 리알토건물)     | 24인치 모니터 + 스탠드 같이 구비 |
| 3    | 제품 제작용 #3 | 리얼라인 (리얼라인 필라테스 청담본점 : 네이버 지도) |                                  |

#### 뎁스 카메라 (총 4대)

| 번호 | 구분                | 현재 위치                                           | 비고                             |
| :--- | :------------------ | :-------------------------------------------------- | :------------------------------- |
| 1    | 테스트용 사전 구매  | 리얼라인 (서울 강남구 청담동 12-12, 리알토건물)     | 24인치 모니터 + 스탠드 같이 구비 |
| 2    | 제품 제작용 구매 #1 | 리얼라인 (리얼라인 필라테스 청담본점 : 네이버 지도) |                                  |
| 3    | 제품 제작용 구매 #2 | 보유중                                              |                                  |
| 4    | 제품 제작용 구매 #3 | 보유중                                              |                                  |

#### USB 허브 (총 3대)

| 번호 | 구분           | 현재 위치                                           | 비고 |
| :--- | :------------- | :-------------------------------------------------- | :--- |
| 1    | 제품 제작용 #1 | 보유중                                              |      |
| 2    | 제품 제작용 #2 | 리얼라인 (리알토 건물)                              |      |
| 3    | 제품 제작용 #3 | 리얼라인 (리얼라인 필라테스 청담본점 : 네이버 지도) |      |

#### 페이스 보우 (총 2대)

| 번호 | 구분                      | 현재 위치              | 비고 |
| :--- | :------------------------ | :--------------------- | :--- |
| 1    | 적색 필라멘트             | 리얼라인 (리알토 건물) |      |
| 2    | 흰색 필라멘트 (적색 도색) | 보유중                 |      |

---

### 참고한 자료

https://m.blog.naver.com/rarelee19/221848903117
https://m.blog.naver.com/bonamy/222706735066
