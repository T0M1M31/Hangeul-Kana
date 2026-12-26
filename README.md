# Hangeul-Kana

**Android용 한국어 두벌식 기반 일본어 가나 입력 Morphe 패치** (공식 Gboard `18.8.3` 대상)

[nanbeimerco/Panta-Morphe](https://github.com/nanbeimerco/Panta-Morphe)의 포크로, **PixelBoard + Mozkey / Zenz / SoftCommit / SegmentStrip / Sumire / Meltype / 리퀴드 글래스** 등 상류 기능을 그대로 유지하면서 한국어 두벌식 배열을 보며 일본어 가나를 입력하고 자동 변환할 수 있는 오버레이를 추가한 저장소입니다.

> [!IMPORTANT]
> - 이 프로젝트는 비공식 패치 소스이며, **Google·Gboard·Google 일본어 입력과 관계없습니다**.
> - 이 저장소와 릴리스에서는 **개조된 Gboard APK나 Google 독점 바이너리를 배포하지 않습니다**. 사용자가 본인 기기에서 Morphe Manager로 공식 Gboard에 직접 패치를 적용해 사용합니다.

> **Upstream**: This repository is a fork of [nanbeimerco/Panta-Morphe](https://github.com/nanbeimerco/Panta-Morphe) (`dev.mozkey.panta.gboard`). For full documentation of upstream Panta-Morphe features (SoftCommit, SegmentStrip, Zenz, Sumire, Meltype, 12-key customization, Liquid Glass, offline mode), refer to the upstream README.

---

## 현재 상태 (2026-12-27)

- **실기기 검증 환경**: Samsung Galaxy (Android, 한국어 UI) / Gboard `18.8.3.1022711984-release-arm64-v8a` (`BUNDLE 3 S`) / Morphe Manager `v2.12.0` / `patches-1.10.2.mpp` (6개 패치 적용)
- **확인 완료**
  - 일본어 가나 입력 및 Mozkey 한자 변환 (`日本語で入力してみる`, `いいかも？`)
  - 숫자 행 ON 상태에서 두벌식 오버레이 정상 정렬
  - 런타임 `ー` 키 숨김 + 가운데 줄 9키 정렬 + 단독 `ㅡ`(`m`) → `ー` 입력
  - 첫 글자 `ㅇ`/`ㄴ`/`ㅅ` 누락 수정 (`d`/`s`/`t` 버퍼 대기 방식, 웹 입력창에서 정상 입력 확인)
  - Morphe Manager 덮어쓰기 업데이트 (설정·`mozc.data`·학습 이력 유지)
- **진행 중 (WIP)**
  - 입력칸 내 `ㅇ → あ → あㅇ → あい` 조합 미리보기 (현재는 대기 중인 키 아래 밑줄 표시기만 제공)

---

## 주요 기능

### 한국어 두벌식 → 일본어 가나 입력 (추가 기능)

- **128개 가나 / 141개 영문 키 시퀀스** (대소문자 무관, 예: `Xhdhalapdl` → `とおみめい`)
- **`ㅇ`/`ㄴ`/`ㅅ` (`d`/`s`/`t`) 버퍼 대기 방식**:
  - 선행 `ん`/`っ`을 바로 찍지 않고 대기시켜 모음 등과 결합할 때 `bs=0`으로 확정합니다(일부 웹 입력창의 첫 글자 `BS` 누락 회피).
  - `Space` / `Enter` / 문장부호 / `ー` / 상단 `✓` 입력 시 버퍼의 `ん`/`っ`을 먼저 내보내며, `BS`는 버퍼를 조용히 취소합니다.
  - 조합 대기 중인 키 아래에 얇은 밑줄(`14dp × 2.5dp`) 표시기를 띄웁니다.
- **가운데 줄 9키 정렬 및 `ー` 키 숨김**:
  - 일본어 두벌식 모드일 때 런타임에 가운데 줄 `ー` 키를 숨기고 `a..l`을 `+0.5`키 폭만큼 오른쪽으로 이동해 한글 두벌식 9키 배열에 맞춥니다(영어/기호/한국어/OFF 전환 시 원복, 오터치 흡수 영역 포함).
  - 단독 `ㅡ`(`m`) 입력 시 `ー`를 출력합니다.
- **주요 확정 규칙 요약**

| 항목 | 규칙 / 동작 | 비고 |
| --- | --- | --- |
| 장음 `ー` | 단독 `ㅡ`(`m`) | `んー`는 `sm`+`m`(`느`+`ㅡ`) |
| 작은 `ぅ` | 단독 `ㅜ`(`n`) | `m`을 장음으로 쓰기 위해 분리 |
| 촉음 `っ` | 단독 또는 자음 앞 `ㅅ`(`t`) | 버퍼 대기 후 다음 키와 처리 |
| 추가 요음 | `뱌`/`뷰`/`뵤` → `びゃ`/`びゅ`/`びょ` | 대응표에 추가 반영 |
| 외래어 조합 | 단독 작은 모음 활용 | 예: `우+ㅣ` → `うぃ`, `후+ㅣ` → `ふぃ` |
| 고어 가나 | `ゐ`/`ゑ` 매핑 유지 | `의`(`dml` → `wyi`)는 `libmozkey.so`에서 `ウィ`로 출력 |

세부 변환 테이블과 엔진 코드는 아래 경로에서 확인할 수 있습니다.

- [`DubeolsikTable.java`](extensions/panta-extension/src/main/java/dev/mozkey/bridge/DubeolsikTable.java)
- [`DubeolsikEngine.java`](extensions/panta-extension/src/main/java/dev/mozkey/bridge/DubeolsikEngine.java)
- [`DubeolsikOverlay.java`](extensions/panta-extension/src/main/java/dev/mozkey/bridge/DubeolsikOverlay.java)
- [`DubeolsikEngineTest.java`](extensions/panta-extension/src/test/java/dev/mozkey/bridge/DubeolsikEngineTest.java)

### 상류 Panta-Morphe에서 유지되는 기능

- **PixelBoard 기능**: AI Writing Tools, Advanced Voice Typing (Rambler), Material 3 Expressive, 확장 클립보드 기록
- **Mozkey + Zenz 일본어 변환**: 라이브 변환, SoftCommit, 문절 편집 바(SegmentStrip), 기기 내 Zenz 신경망 보정(`llama.cpp`), 단어 등록, 미완성어 보완
- **기타**: Sumire 글라이드 입력, Meltype 영·일 자동 판별(실험적), 12키 형태 맞춤, 리퀴드 글래스 테마(Android 13+), 키 길게 누르기 팝업 커스텀, 오프라인 모드 패치(선택), 독립 패키지(`dev.mozkey.panta.gboard`)로 공식 Gboard와 공존

---

## 설치 및 업데이트 (Morphe Manager)

### 1. 패치 파일(`.mpp`) 받기

1. [GitHub Actions](https://github.com/T0M1M31/Hangeul-Kana/actions)에서 성공한 최신 **CI** 실행을 엽니다.
2. **`hangeul-kana-mpp`** 아티팩트를 다운로드해 압축을 풀고 **`patches-1.10.2.mpp`** 파일을 준비합니다. (버전은 [`gradle.properties`](gradle.properties) 기준)

### 2. 공식 Gboard 준비 (APKMirror)

1. [APKMirror — Gboard 18.8.3.1022711984-release](https://www.apkmirror.com/apk/google-inc/gboard/gboard-the-google-keyboard-18-8-3-1022711984-release/)를 엽니다.
2. **`arm64-v8a`용 `.apkm` (BUNDLE)** 또는 단일 `.apk`를 다운로드합니다.
   - 스마트폰 기준 검증 버전: **`BUNDLE 3 S`** (`Android 10+`, `480-640dpi`)

### 3. Morphe Manager로 패치 및 설치

1. [Morphe Manager `v2.12.0`](https://github.com/MorpheApp/morphe-manager/releases/tag/v2.12.0)를 설치하고 실행합니다.
2. 준비한 `patches-1.10.2.mpp`와 Gboard `18.8.3` 파일을 선택해 패치를 실행합니다.
   - Gboard `18.8.3` 기준 기본 6개 패치가 적용됩니다(`Add Gboard Signature Bypass`는 자동 건너뜀, `Panta Offline Mode`는 기본 OFF).
3. 생성된 **Panta** APK를 설치합니다.

### 4. 초기 설정 (한국어 UI 기준)

1. 안드로이드 설정 → 키보드에서 **Panta**를 활성화합니다.
2. **Panta Settings** → `고급 설정` 아래로 스크롤 → **`日本語入力`** → **`mozc.data`** (약 19 MB) 다운로드 (선택: AI 보정용 **`zenz.gguf`** 약 74 MB).
3. 같은 화면의 **`キー`** 항목 → **`ハングル2ボル式かな入力`**을 켭니다.
4. **Panta Settings** → **`언어`** → **`日本語 (QWERTY)`**를 추가합니다.
5. *(선택)* **Panta Settings** → **`환경설정`** → **`숫자 행`**을 켭니다.

> [!NOTE]
> `mozc.data` 및 `zenz.gguf`는 상류 [nanbeimerco/Panta-Morphe `v1.0.0` Releases](https://github.com/nanbeimerco/Panta-Morphe/releases/tag/v1.0.0)에서 받으며, 오프라인 모드(`Panta Offline Mode`) 사용 시 파일로 직접 저장한 뒤 앱 내 SAF 가져오기로 등록합니다.

### 업데이트

기존 Panta 앱을 삭제하지 않고 Morphe Manager에서 새 `.mpp`로 다시 패치해 **덮어쓰기 설치**하면 설정·`mozc.data`·학습 이력이 그대로 유지됩니다.

---

## 알려진 제한 및 기술 메모

- **런타임 레이아웃 방식**: 가운데 줄 `ー` 키 숨김과 9키 정렬은 Gboard XML 리소스 패치가 아니라 런타임 뷰 조정으로 처리합니다.
- **3탭 업그레이드 지연**: `お→わ`, `う→ゐ`, `づ→ぢ`, `ほ→ふぁ`, `こ→くぁ` 5개 조합은 `40ms` 백스페이스 큐를 사용합니다.
- **`의` 출력**: `dml` → `wyi` 시퀀스는 `libmozkey.so` 기본 동작상 `ウィ`로 출력됩니다(현행 유지).
- **CI / 빌드**: 로컬 JDK·Android SDK 없이 GitHub Actions(`CI` / `Release` 워크플로, JDK 21)로 빌드하며, 네이티브 바이너리(`libmozkey.so`, `libzenz.so`, `libsumire.so`)와 글라이드 모델은 상류 [native-libs-v35](https://github.com/nanbeimerco/Panta-Morphe/releases/tag/native-libs-v35) · [native-libs-v15](https://github.com/nanbeimerco/Panta-Morphe/releases/tag/native-libs-v15)에서 SHA-256 검증 후 내려받습니다.
- **Android 2027년 개발자 인증 정책 참고**: 2027년부터 단계적으로 적용될 미인증 APK 제한 아래에서는 일반 설치 시 개발자 모드·경고·24시간 대기 등이 필요해질 수 있으나, ADB 설치 및 제한 배포 계정은 예외입니다.

---

## 소스에서 빌드

1. 네이티브 라이브러리와 글라이드 모델을 아래 위치에 배치합니다([native-libs-v35](https://github.com/nanbeimerco/Panta-Morphe/releases/tag/native-libs-v35), [native-libs-v15](https://github.com/nanbeimerco/Panta-Morphe/releases/tag/native-libs-v15)):
   ```text
   patches/src/main/resources/panta/libs/arm64-v8a/libmozkey.so
   patches/src/main/resources/panta/libs/arm64-v8a/libzenz.so
   patches/src/main/resources/panta/libs/arm64-v8a/libsumire.so
   patches/src/main/resources/panta/glide/sumire_glide_v1.sgm
   patches/src/main/resources/panta/glide/sumire_kana_v1.slm
   ```
2. GitHub Packages(`app.morphe.patches`) 참조를 위해 `gradle.properties` 또는 환경 변수에 `GITHUB_ACTOR` / `GITHUB_TOKEN`(`read:packages` 권한)을 설정합니다.
3. 테스트 및 Android `.mpp`를 빌드합니다:
   ```bash
   ./gradlew :patches:test :patches:generatePatchesList
   ./gradlew :patches:buildAndroid
   ```
   생성물: `patches/build/libs/patches-<version>.mpp`

---

## 감사 및 크레딧 (Credits & Acknowledgements)

이 저장소는 아래 오픈소스 프로젝트와 개발자들의 작업 위에 만들어졌습니다.

- **[Panta-Morphe](https://github.com/nanbeimerco/Panta-Morphe)** — **nanbeimerco** ([@nanbeimerco](https://github.com/nanbeimerco))
  본 포크의 상류 프로젝트(PixelBoard + Mozkey/Zenz 통합 Morphe 패치, GPL-3.0).
- **[PixelBoard](https://github.com/Akshayykadam/PixelBoard)** — **Akshay Kadam** ([@Akshayykadam](https://github.com/Akshayykadam))
  Gboard용 Morphe 패치 기반 및 기능 패치(GPL-3.0).
  - Original Gboard Patches: **Jason Wu** ([@jasonwu1994](https://github.com/jasonwu1994))
  - PixelBoard 상류 기여자: **Francisco Valentim Castilho** ([@franciscovalentim](https://github.com/franciscovalentim)), **AnhDuck** ([@AnhDuck](https://github.com/AnhDuck)), **Akash Mahedy** ([@akashmahedy](https://github.com/akashmahedy)), **Paolo Del Casale** ([@PaoloDelCasale](https://github.com/PaoloDelCasale)), **Animesh Ahilya** ([@animeshahilya](https://github.com/animeshahilya)), **AbdulAziz Hatem** ([@AbdulAziz-Hatem](https://github.com/AbdulAziz-Hatem)), **Alin Cornel** ([@alincornel](https://github.com/alincornel))
- **[Mozkey（もずきー）](https://github.com/koyasi777/mozkey)** — **koyasi777** ([@koyasi777](https://github.com/koyasi777))
  라이브 변환·로컬 Zenz 문맥 보정·변환 제어를 갖춘 일본어 입력 엔진 및 사전 구성.
- **[Google Mozc](https://github.com/google/mozc)** — Google Inc. & Contributors
  Mozkey 기반 오픈소스 일본어 입력 엔진 및 OSS 사전(BSD 3-Clause / NAIST / ICOT / 오키나와 사전).
- **[Zenz (`zenz-v3.2-small-gguf`)](https://huggingface.co/Miwa-Keita/zenz-v3.2-small-gguf)** — **Keita Miwa** ([@Miwa-Keita](https://github.com/Miwa-Keita) / [azooKey](https://github.com/azooKey))
  기기 내 신경망 가나-한자 변환 모델([CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)).
- **[llama.cpp / ggml](https://github.com/ggml-org/llama.cpp)** — Georgi Gerganov & llama.cpp Contributors
  Zenz 모델 로컬 추론 런타임(MIT License).
- **[Sumire（KazumaProject/JapaneseKeyboard）](https://github.com/KazumaProject/JapaneseKeyboard)** — **Kazuma Naka** ([@KazumaProject](https://github.com/KazumaProject))
  글라이드 입력 디코드 엔진(MIT / [sumire-glide](https://github.com/KazumaProject/sumire-glide) Apache-2.0), 모델 [sumire-glide-v1](https://huggingface.co/KazumaNaka/sumire-glide-v1)(Apache-2.0), 읽기 언어 모델 [sumire-glide-ja-synth](https://huggingface.co/datasets/KazumaNaka/sumire-glide-ja-synth)([CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)).
- **[Meltype](https://github.com/yksr-melt/Meltype)** — Meltype Contributors
  일본어·영어 자동 판별 로직 및 사전(GPL-3.0-or-later; JMdict, SCOWL, Unicode CLDR, Mozc 사전, SKK-JISYO.jinmei 유래 포함).
- **[Morphe](https://github.com/MorpheApp)** — Morphe Contributors
  Android 패치 적용 프레임워크 및 빌드 툴체인(GPL-3.0).
- **[liquid-glass](https://github.com/bilalgursen/liquid-glass)** — **Bilal Abdullah Gürşen** ([@bilalgursen](https://github.com/bilalgursen))
  리퀴드 글래스 참고 구현(MIT License). 관련 프로젝트([Glisse](https://github.com/0kzh/glisse), [unzoid/liquid-glass](https://github.com/unzoid/liquid-glass), [Glass-HQ/liquid-glass](https://github.com/Glass-HQ/liquid-glass), [AndroidLiquidGlassView](https://github.com/QmDeve/AndroidLiquidGlassView)) 안내는 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 참고.
- **[Lucide Icons](https://lucide.dev)** — Lucide Contributors
  설정 화면·문절 편집 바 아이콘(ISC License).

---

## 라이선스

- 이 저장소의 패치 소스는 **GNU General Public License v3.0** ([LICENSE](LICENSE)) 하에 공개됩니다.
- 포함된 각 구성 요소의 저작권 표시·라이선스 전문·면책 사항은 **[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)**를 참고하세요.
