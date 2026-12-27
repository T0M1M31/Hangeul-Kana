# Hangeul-Kana

**한국어 두벌식 일본어 가나 입력 + PixelBoard + Mozkey / Zenz 통합 Morphe 패치** (공식 Gboard 대상)

[nanbeimerco/Panta-Morphe](https://github.com/nanbeimerco/Panta-Morphe)의 포크로, Panta-Morphe의 기능은 그대로 유지하고 **한국어 두벌식 배열을 보며 일본어를 입력하는 기능**을 더한 패치 소스입니다.

> [!IMPORTANT]
> - 이 프로젝트는 비공식 패치 소스이며, **Google·Gboard·Google 일본어 입력과는 관계없습니다**.
> - 이 저장소와 GitHub Releases에서는 **개조된 Gboard APK나 Google 독점 바이너리를 배포하지 않습니다**. 사용자가 본인 단말(Morphe Manager)에서 공식 Gboard APK에 이 패치를 적용해 사용합니다.

---

## 주요 기능

- **한국어 두벌식 가나 입력**: 한글 두벌식 배열 그대로 치면 일본어 가나로 입력·변환됩니다([자세히](#한국어-두벌식-가나-입력))
- **PixelBoard의 모든 기능**: AI Writing Tools, Advanced Voice Typing(Rambler), Material 3 Expressive, 확장 클립보드 기록, 서명 체크 우회
- **Mozkey + Zenz 일본어 변환 엔진**: 라이브 변환, 문절 편집 바(SegmentStrip: 구분선 탭으로 결합, 드래그로 이동, `＋`로 추가), SoftCommit, 단말 내 Zenz 신경망 변환(`llama.cpp`)
- **입력 방식 선택**: 「ライブ変換」 외에 Gboard 변환을 그대로 쓰는 「シンプル」를 고를 수 있습니다. シンプル에서는 Gboard 후보에 없는 단어를 Mozkey 사전에서 보충합니다([자세히](#입력-방식심플))
- **입력 중인 단어 보완**: 입력을 잠깐 멈추면 문절 편집 바 끝에 이어질 말을 표시하고 탭으로 입력합니다(`めぞ → めぞん一刻`, `かぐや様 → かぐや様は告らせたい`). 길게 누르면 다른 후보 목록이 나옵니다([자세히](#입력-중인-단어-보완))
- **단어 등록**: 변환에 안 나오는 단어는 상단에서 문절을 고르고 책 버튼을 누르면 그 자리에서 등록됩니다. 다음부터는 첫 번째 후보로 나옵니다([자세히](#단어-등록))
- **사용법(튜토리얼)**: 변환·후보 선택·구간 조정·단어 등록을 직접 치면서 약 2분 만에 익힐 수 있습니다. 처음 「日本語入力」을 열 때 표시되며, 키보드를 열 때 상단에서 안내합니다(최대 3회, 입력을 시작하면 사라지고 `✕`로 끔). 언제든 설정의 「日本語入力」>「使い方」에서 다시 볼 수 있습니다
- **키 길게 누르기 팝업**: 키마다 길게 눌렀을 때 나오는 팝업 내용(기호·단어·상용구)을 직접 정할 수 있습니다. 넣은 단어는 하나의 문절로 취급되며 뒤에 치는 글자로 바뀌지 않습니다. 괄호(`（）`, `【】` 등)는 커서를 안에 둘 수 있습니다([자세히](#키-길게-누르기-팝업))
- **Gboard 후보도 표시**: 아래 후보란에 Gboard 자체 변환 엔진의 후보도 같이 나열합니다. QWERTY와 12키 모두 지원하며 기본값은 꺼짐입니다([자세히](#gboard-후보도-표시))
- **12키 형태를 손가락에 맞춤**: 일본어 12키를 본인 손가락 위치와 방향에 맞춰 바꿀 수 있습니다. 키 사이가 빈틈없이 넓어져 휜 배열에서도 오터치가 줄어듭니다. 기본값은 꺼짐입니다([자세히](#12키-형태를-손가락에-맞춤))
- **액체 유리(Liquid Glass)**: 키보드 뒤에 그림이나 본인 사진을 깔고, 그 위 키를 뒤가 굴절되어 보이는 유리처럼 표현합니다. Android 13 이상에서 쓸 수 있으며 테마 중 하나라 고르지 않으면 기존과 같습니다([자세히](#액체-유리liquid-glass))
- **오타 자동 교정(실험적)**: QWERTY 로마자 입력에서 손을 잠깐 멈추면 오타를 자동으로 고칩니다(`dekirkoto → できること`). 기본값은 꺼짐입니다([자세히](#오타-자동-교정실험적-기능))
- **글라이드 입력(Sumire)**: 로마자 QWERTY를 그어 일본어를 입력합니다([KazumaProject/JapaneseKeyboard](https://github.com/KazumaProject/JapaneseKeyboard)의 Sumire 엔진, 단말 내 동작). Gboard의 글라이드 입력·궤적 설정을 따르며, 후보는 Mozc 변환 비용으로 다시 고릅니다(설정 「日本語入力」> 글라이드 입력에서 끌 수 있음)
- **일·영 자동 판별(Meltype·실험적)**: QWERTY 로마자 입력·물리 키보드에서 `google`, `I want` 같은 영어를 자동 판별해 영문으로 남깁니다([Meltype](https://github.com/yksr-melt/Meltype) 이식, 단말 내 동작). `iphone → iPhone` 대소문자 보정과 문절 편집 바의 영문·가나 전환 학습도 수행합니다. `v1.10`·`120,000円`처럼 숫자 사이 `.`, `,`는 반각이 되고, 영문 모드에서 친 글자는 그대로 유지됩니다. 12키·글라이드 입력에는 영향이 없습니다(기본값 꺼짐, 「日本語入力」> 日英自動判別)
- **가벼운 패치 본체(약 11 MB)**:
  - 실행 바이너리(strip 완료 `libmozkey.so` / `libzenz.so` / `libsumire.so`)는 `.mpp`를 통해 APK 내 `lib/arm64-v8a/`에 배치됩니다(Android 10~16 SELinux W^X 준수). 글라이드 모델(약 3.3 MB)은 `assets/mozkey/glide/`, 일·영 판별 사전(약 1.4 MB)은 `assets/mozkey/meltype/`에 동봉됩니다
  - 용량이 큰 사전 **`mozc.data`(약 19 MB)**와 AI 모델 **`zenz-v3.2-small-Q5_K_M.gguf`(약 74 MB)**는 상류 [GitHub Releases (`v1.0.0`)](https://github.com/nanbeimerco/Panta-Morphe/releases/tag/v1.0.0)에 분리 배치되어 앱 내 「日本語入力」에서 원탭 다운로드(SHA-256 검증) 또는 로컬 파일(SAF) 가져오기가 가능합니다
- **완전 오프라인 모드(선택)**: `Panta Offline Mode` 패치를 고르면 인터넷 권한 자체를 제거한 키보드를 만들 수 있습니다(기본값 꺼짐, [선택 방법](#4-선택-완전-오프라인-모드panta-offline-mode))
- **완전 공존 패키지 (`dev.mozkey.panta.gboard`)**: 공식 Gboard(`com.google.android.inputmethod.latin`), 원조 PixelBoard, 다른 버전의 Panta와 충돌하지 않고 함께 설치됩니다
- **커스텀 테마 동적 생성**: Gboard 내 Blue 테마에서 패치 시점에 커스텀 블루 테마(`Science`)를 동적 생성합니다

### 한국어 두벌식 가나 입력

`日本語 (QWERTY)` 레이아웃에서 한글 두벌식 배열 그대로 일본어 가나를 치고 변환하는 기능입니다. 예를 들어 영문 두벌식 위치로 `Xhdhalapdl`을 치면 `とおみめい`가 입력됩니다.

- **켜는 방법**:
  1. `Panta Settings` → **「언어」**에서 **`日本語 (QWERTY)`**를 추가합니다.
  2. `Panta Settings` → **「日本語入力」** → **「キー」**에서 **`ハングル2ボル式かな入力`**을 켭니다.
- **키 배열**: 일본어 두벌식 모드에서는 가운데 줄의 `ー` 키를 숨기고 한글 두벌식과 같은 9키 정렬로 맞춥니다. 장음(`ー`)은 자음 없이 `ㅡ`(`m`)를 치면 입력됩니다. 영어·기호·한국어 모드나 기능을 끈 상태에서는 원래 QWERTY 배열로 돌아옵니다.
- **입력 규칙**:
  - **`ㅁ` / `ㄴ` / `ㅇ` / `ㅅ` 대기 표시**: 단독으로 누르면 바로 확정하지 않고 키보드 위 작은 배지로 대기합니다. 뒤에 모음이 오면 합쳐지고, 다른 자음·스페이스·엔터·문장부호·`✓`를 누르면 `ん`(`ㅁ`·`ㄴ`·`ㅇ`) 또는 `っ`(`ㅅ`)로 확정됩니다. `Backspace`는 대기 중인 자음을 지웁니다.
  - **발음(`ん`)**: `ㅁ`, `ㄴ`, `ㅇ` 단독(또는 자음 앞), `느`.
  - **촉음(`っ`)**: `ㅅ` 단독(또는 자음 앞), 또는 `ㅁ`·`ㄴ`·`ㅇ`을 제외한 **같은 자음 두 번 연속**(예: `ㄱㄱ`+`ㅜ`→`っぐ`, `ㄷㄷ`+`ㅗ`→`っど`, `ㅋㅋ`+`ㅏ`→`っか`, `ㅌㅌ`+`ㅗ`→`っと`, `ㅍㅍ`+`ㅜ`→`っぷ`).
  - **장음(`ー`)과 `ぅ`**: 장음은 `ㅡ`(`m`) 단독, 작은 `ぅ`는 `ㅜ`(`n`) 단독입니다. `んー`는 `느`+`ㅡ`로 입력합니다.
  - **외래어·작은 모음**: `ㅏ/ㅔ/ㅣ/ㅗ/ㅜ`를 자음 없이 치면 작은 모음이 되어 `우+ㅣ → うぃ`, `후+ㅣ → ふぃ`처럼 입력할 수 있습니다.
  - **`ゐ` / `ゑ`**: `의` / `애`로 대응합니다(`의`는 변환 엔진 동작상 `ウィ`로 출력됩니다).
- **숫자 행**: `Panta Settings` → **「환경설정」** → **「숫자 행」**을 켜면 숫자 행과 함께 쓸 수 있습니다.

#### 한글-가나 대응표

<details>
<summary>전체 대응표 펼치기</summary>

**기본 50음 · 탁음 · 반탁음**

| 행 | あ단 | い단 | う단 | え단 | お단 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| あ행 | あ `아` | い `이` | う `우`/`으` | え `에` | お `오` |
| か행 | か `카` | き `키` | く `쿠`/`크` | け `케` | こ `코` |
| さ행 | さ `사` | し `시` | す `수`/`스` | せ `세` | そ `소` |
| た행 | た `타` | ち `치` | つ `츠` | て `테` | と `토` |
| な행 | な `나` | に `니` | ぬ `누` | ね `네` | の `노` |
| は행 | は `하` | ひ `히` | ふ `후`/`흐` | へ `헤` | ほ `호` |
| ま행 | ま `마` | み `미` | む `무`/`므` | め `메` | も `모` |
| や행 | や `야` | — | ゆ `유` | — | よ `요` |
| ら행 | ら `라` | り `리` | る `루` | れ `레` | ろ `로` |
| わ행 | わ `와` | ゐ `의` | — | ゑ `애` | を `어` |
| が행 | が `가` | ぎ `기` | ぐ `구`/`그` | げ `게` | ご `고` |
| ざ행 | ざ `자` | じ `지` | ず `즈` | ぜ `제` | ぞ `조` |
| だ행 | だ `다` | ぢ `듸` | づ `드` | で `데` | ど `도` |
| ば행 | ば `바` | び `비` | ぶ `부` | べ `베` | ぼ `보` |
| ぱ행 | ぱ `파` | ぴ `피` | ぷ `푸`/`프` | ぺ `페` | ぽ `포` |
| ゔ | — | — | ゔ `브` | — | — |

**특수 문자 · 작은 모음**

| 가나 | 입력 | 비고 |
| :--- | :--- | :--- |
| ん | `ㅁ` / `ㄴ` / `ㅇ` / `느` | `ㅁ`·`ㄴ`·`ㅇ`은 대기 후 모음 없을 때 `ん` 확정(`ㅁ`+`ㅡ`는 `む`) |
| っ | `ㅅ` / 같은 자음 2회 | `ㅁ`·`ㄴ`·`ㅇ` 외 자음을 같은 키로 두 번(`ㅋㅋ`·`ㅌㅌ`·`ㄱㄱ` 등) |
| ー | `ㅡ` | 단독 입력 시 장음(`んー`는 `느`+`ㅡ`) |
| ぁ / ぃ / ぅ / ぇ / ぉ | `ㅏ` / `ㅣ` / `ㅜ` / `ㅔ` / `ㅗ` | 단독 모음 입력 |
| ゃ / ゅ / ょ | `ㅑ` / `ㅠ` / `ㅛ` | 단독 모음 입력 |

**요음 · 외래음**

| 행 | 매핑 |
| :--- | :--- |
| きゃ행 | きゃ `캬` · きゅ `큐` · きょ `쿄` |
| くぁ행 | くぁ `콰` · くぃ `퀴` · くぇ `퀘` |
| ぎゃ행 | ぎゃ `갸` · ぎゅ `규` · ぎょ `교` |
| しゃ행 | しゃ `샤` · しゅ `슈` · しょ `쇼` |
| じゃ행 | じゃ `쟈` · じゅ `주`/`쥬` · じょ `죠` |
| ちゃ행 | ちゃ `차`/`챠` · ちゅ `추`/`츄` · ちぇ `체` · ちょ `초`/`쵸` |
| てぃ / とぅ | てぃ `티` · とぅ `투` |
| でぃ / どぅ | でぃ `디` · どぅ `두` |
| にゃ행 | にゃ `냐` · にゅ `뉴` · にょ `뇨` |
| ひゃ행 | ひゃ `햐` · ひゅ `휴` · ひょ `효` |
| びゃ행 | びゃ `뱌` · びゅ `뷰` · びょ `뵤` |
| ふぁ행 | ふぁ `화` · ふぃ `휘` · ふぇ `훼` |
| ぴゃ행 | ぴゃ `퍄` · ぴゅ `퓨` · ぴょ `표` |
| みゃ행 | みゃ `먀` · みゅ `뮤` · みょ `묘` |
| りゃ행 | りゃ `랴` · りゅ `류` · りょ `료` |

</details>

### 확정 상태 입력(SoftCommit)

일반적인 일본어 입력에서는 입력 중인 문장이 밑줄 달린 「미확정 문자열」로 앱에 전달되고 확정해야 본문이 됩니다. Panta에서는 **친 문장을 처음부터 일반(확정된) 텍스트로 앱에 적고**, 키보드 쪽에서 그 문장을 「열린 문장」으로 계속 편집합니다.

- **보이는 모습**: 입력 중인 문장에 밑줄이 붙지 않습니다. 앱 입장에서는 한 글자씩 본문이 갱신됩니다.
- **열려 있는 동안 가능한 작업**: 후보 선택, 이어 치기, 상단(문절 편집 바)의 문절·구분선 조작, Zenz 보정이 이미 적힌 범위를 그 자리에서 고칩니다.
- **문장 안 탭**: 문장은 열린 채 커서가 그 위치로 옮겨집니다. 거기서 친 글자는 해당 위치에 들어가고 문장 전체를 다시 변환할 수 있습니다(「今日」처럼 나뉘지 않는 한자어 중간을 탭하면 단어 끝으로 이동). 영문 단어는 한 글자 단위로 커서를 둘 수 있습니다.
- **단어 중간에 넣은 글자**: 입력하는 동안 커서는 그 자리에 남습니다. 한자 중간이면 넣은 글자부터 단어 끝까지 히라가나로 보이고(`山な｜し`), 커서가 단어 밖으로 나가면 전체를 다시 변환합니다(`山梨`). 그전에 엔터나 `✓`를 누르면 보이는 대로 확정됩니다.
- **문장이 닫힐 때**(적힌 텍스트는 그대로 남음):
  - 상단 `✓`(문절을 고른 동안에는 단어 등록 책 버튼으로 바뀜)
  - **엔터**: 문장을 확정하고 같은 한 번의 입력으로 앱에도 엔터를 보냅니다(여러 줄 칸은 줄바꿈, 검색·전송 버튼이 있는 칸은 해당 동작). 미확정 문자열만 확정하는 「첫 번째 엔터」가 없습니다
  - 스페이스(설정 「スペースキー」가 확정일 때. 확정 후 공백 입력. 문절 선택 중에도 확정하며, 후보 전환으로 쓰려면 「文節を選んでいるときもスペースで確定」을 끔)
  - 문장 바깥 탭, 화살표 키로 문장 밖 이동, 다른 입력칸·앱 전환
- **확정 시 변환**: 「確定するときは変換してから」(기본 켜짐)에서는 라이브 변환 지연 중 엔터나 `✓`를 눌러도 히라가나가 아니라 변환 결과로 확정합니다.
- **지우는 동안 변환 안 함**: 「消している間は変換しない」(기본 꺼짐)를 켜면 백스페이스로 지우는 문절은 이어 칠 때까지 다시 변환하지 않습니다. 조사나 오쿠리가나만 지우면 한자가 남고(`今日は → 今日`, `食べます → 食べま → 食べ`), 한자 읽기까지 지우면 히라가나가 됩니다(`今日 → きょ`). 다른 문절은 바뀌지 않습니다.
- **일반 미확정 입력으로 돌아가는 경우**: 커서 위치를 알려 주지 않는 입력칸이나 앱이 재변환(미확정 범위 지정)을 요청한 경우에는 그 문장만 일반 Gboard와 같은 미확정 입력으로 동작합니다.
- **주의**:
  - 입력 중인 글자(히라가나·변환 중 한자)도 본문으로 취급되므로 실시간 검색 앱에서는 중간 상태로 검색이 돌거나 글자 수·「입력 중」 표시가 반응할 수 있습니다.
  - 앱이 직접 텍스트를 지우거나 바꾸면(게시 후 칸을 비우는 등) 그 문장은 닫힌 것으로 처리합니다.

### 입력 방식(심플)

설정 「日本語入力」의 **「入力方式」**에서 고릅니다. 기본값은 「ライブ変換」이며 바꾸면 키보드가 재시작됩니다.

- **シンプル(Gboard 변환)**: Gboard 변환 엔진과 일반 미확정 입력으로 동작합니다. 문절 편집 바·SoftCommit·Zenz·일·영 자동 판별·보완·글라이드 입력(Sumire)은 쓰지 않습니다. 키 길게 누르기 팝업, 12키 형태, 액체 유리는 그대로 쓸 수 있습니다.
- **복합 사전**: シンプル에서 읽기가 같고 Gboard 후보에 없는 단어를 Mozkey 사전(`mozc.data`)에서 보충합니다(주로 신조어·고유명사). Gboard 후보끼리의 순서는 바뀌지 않습니다. 기본 켜짐이며 `mozc.data`가 없으면 Gboard 후보만 나옵니다.
  - 보충된 단어를 고르면 다음부터 2순위로 나옵니다. 선택한 단어는 단말에만 저장되며 시크릿 모드에서는 저장하지 않습니다. Gboard 학습 데이터를 지우면 함께 사라집니다.
- **설정**: シンプル 동안에는 라이브 변환용 설정을 숨깁니다. 설정값은 남아 있으므로 ライブ変換으로 돌아가면 그대로 복원됩니다.

### 입력 중인 단어 보완

입력을 잠시(약 0.3초) 멈추면 상단(문절 편집 바) 끝에 이어질 말을 옅은 글자·점선 밑줄로 표시합니다. 후보는 Mozc 사전 예측과 확정했던 단어 학습에서 단말 내 검색합니다.

- **탭**: 표시된 단어를 그대로 입력합니다. 어느 부분을 탭해도 전체가 들어갑니다.
- **길게 누르기**: 후보(최대 4건)가 Gboard 후보란에 나열되어 고를 수 있습니다.
- **부제가 달린 작품명 등**: 「〜」「：」「（」 등으로 부제가 붙는 단어는 부제 앞에서 자른 형태도 후보로 만들어 짧은 쪽을 먼저 보여 줍니다(`かぐや様は告らせたい〜天才たちの恋愛頭脳戦〜`에 대해 `かぐや様は告らせたい`). 전체가 필요하면 길게 누르기 목록에서 고릅니다.
- **표시**: 친 부분을 바꾸는 형태(`メゾンイ → めぞん一刻` 등)는 친 부분에 해당하는 앞머리를 작게 보여 줍니다.
- **입력 후**: 보완된 단어도 일반 문절로 취급되어 중간 탭 편집이나 구간 조정이 가능합니다.
- **끄는 법**: 「日本語入力」> 상단(문절란) > 「打ちかけの語の続きを表示」(기본 켜짐).

### 단어 등록

변환에 나오지 않는 단어(인명·작품명·약칭 등)를 입력 도중 바로 등록할 수 있습니다. 문장을 지우거나 설정을 열 필요가 없습니다.

**사용법**(예: 카페 이름 `木漏れ日珈琲` 등록)

1. `komorebiko-hi-`를 칩니다. `木漏れ日｜コーヒー`처럼 나뉘면 상단 구분선을 탭해 한 문절로 합칩니다.
2. 그 문절을 탭해 고르면 오른쪽 `✓`가 **책 버튼**으로 바뀝니다.
3. 책 버튼을 누르면 「単語」와 「読み」 칸이 열립니다. 「単語」 칸에는 고른 단어(`木漏れ日コーヒー`)가 선택된 상태로 들어 있습니다.
   - **일부만 수정**: `⌫`를 누르면 선택이 풀리며 끝에서 한 글자씩 지워집니다. `コーヒー`를 지우고 `珈琲`를 칩니다. 고칠 위치를 탭해서 바꿀 수도 있습니다.
   - **전체 다시 입력**: 그대로 치면 기존 단어가 교체됩니다.
   - 「読み」 칸을 탭하면 읽기도 고칠 수 있습니다.
4. 「登録」을 누르면 문장 속 해당 문절이 등록한 단어로 바뀌고 이어 칠 수 있습니다. `✕`를 누르면 등록하지 않고 돌아갑니다.

문절 끝에 `を`, `は` 등이 붙어 있으면 그 부분을 뺀 단어만 칸에 들어갑니다. 등록해도 문장 속 `を`, `は`는 그대로 남습니다.

**등록된 단어 취급**

- 같은 읽기의 첫 번째 후보가 됩니다. 다른 후보를 골라 확정하면 그 읽기에서는 고른 후보가 우선합니다.
- 오타 자동 교정이나 Zenz 보정으로 다른 단어로 바뀌지 않습니다.
- Gboard 단어 목록(단어 등록)에 넣은 단어도 같은 방식으로 우선합니다.
- 등록한 단어는 단말에만 저장되며 Gboard 단어 목록에는 추가되지 않습니다.

**확인 및 삭제**: 「日本語入力」>「単語の登録」>「登録した単語」.

**주의**: 비밀번호 칸에서는 등록할 수 없습니다.

### Gboard 후보도 표시

아래 후보란에 Gboard 자체 변환 엔진의 후보도 같이 보여 줍니다. 문절 구간과 상단 동작은 Panta 그대로 유지됩니다.

- **켜는 법**: 「日本語入力」> 상단(문절란) > 「Gboardの候補も出す」(기본 꺼짐).
- **문절을 고르지 않았을 때**: 아래 후보란에 Gboard 후보가 나옵니다. 등록한 단어가 있으면 맨 앞에 나옵니다. 「文節を選ぶまで下の候補欄を隠す」가 켜져 있으면 기존처럼 숨겨진 채 유지됩니다(등록 단어가 있을 때만 표시).
- **문절을 골랐을 때**: Panta 후보 뒤에 Gboard에만 있는 후보가 이어집니다.
- **선택 후**: 고른 단어가 문장에 들어가고 문장은 열린 채로 남아 이어 치거나 고칠 수 있습니다.
- **필요한 데이터**: Gboard가 자동으로 받는 데이터를 씁니다(Panta에는 미포함). 아직 내려받아지지 않았으면 기존 후보만 나옵니다.
- **주의**: 메모리 사용량이 약 40 MB 늘어납니다(「打ち間違いを自動で直す」가 켜져 있으면 거의 늘지 않음). 한자 중간에 글자를 넣는 중이거나 단어 등록 중에는 Panta 후보만 나옵니다.

### 12키 형태를 손가락에 맞춤

Gboard 일본어 12키의 배열과 모양을 본인 손가락에 맞춰 바꿀 수 있습니다. 글자 입력 방식, 후보, 눌렀을 때 색·말풍선은 Gboard 12키 그대로입니다.

**사용법**

1. Panta 설정 화면의 **「12キーの形」**을 엽니다(「テーマ」 아래).
2. 다음 중 하나로 형태를 고릅니다.
   - **견본 선택**: 「標準」「右手の親指」「左手の親指」「両手の親指」「斜め」 5가지 중 오른쪽 동그라미로 선택.
   - **내 손가락으로 측정**: 안내에 따라 키보드 위에서 59회 탭·플릭을 수행합니다. 손가락이 자연스럽게 닿는 위치와 플릭 방향 버릇이 키 위치·기울기·판정에 반영됩니다.
   - **탭만으로 측정**: 12회 탭으로 끝납니다. 플릭 방향은 키 배열에서 계산합니다.
3. 맨 위 **「12キーの形を指に合わせる」**를 켭니다(측정 후 「この形を使う」를 누르면 자동으로 켜짐).

- **측정 시 점선**: 표준 키 위치를 점선으로 보여 줍니다. 「点線を消す」「文字を隠す」로 끌 수 있습니다.
- **조정**: 목록에서 형태 이름을 누르면 키를 드래그해 옮기거나 기울기·크기를 바꿀 수 있습니다. 주변 키는 찌그러지지 않게 비켜 납니다. 견본을 조정하면 사본이 「自分の形」에 저장됩니다.
- **표준 키로 돌아가는 경우**: 가로 모드 등 넓은 키보드, 플로팅 키보드, TalkBack 사용 중.
- **대상**: Gboard 18.8.3 일본어 12키(「三状態キーボードの使用」 켜짐·꺼짐 모두 지원). QWERTY 형태는 바뀌지 않습니다.

### 액체 유리(Liquid Glass)

키보드 뒤에 그림을 깔고 키·문절·팝업을 유리처럼 보이게 하는 테마입니다. 유리 가장자리에서 뒤 그림이 굴절되고 눌린 곳이 빛납니다. 키 배열과 입력 방식은 바뀌지 않습니다.

**사용법**

1. Panta 설정 화면의 **「テーマ」**를 엽니다. 「液体ガラス」 항목은 컬러 위에 있습니다.
2. 그림을 고릅니다. 「柑橘」「青海波」「夜の街」「花」「夕焼け」 5장이 있습니다.
3. 열린 화면 아래 칸에 시험 삼아 입력하면서 조정합니다.

**내 이미지**: 「画像を追加」로 원하는 만큼 추가할 수 있으며 단말에만 저장됩니다.

**조정 가능 항목**(이미지별 저장)

- **유리 종류**: 「クリア」「ハイブリッド」「すりガラス」. 굴절 강도, 블러, 색 번짐, 탁함, 테두리 광, 탭 광, 움직임 크기도 개별 조정.
- **배경**: 크기, 위치, 어두움. 아이콘 바·후보 뒤와 키보드 하단 띠의 블러·페이드 길이를 따로 지정.
- **팝업**: 길게 누르기 팝업과 문절 구간 이동 팝업에서 유리 렌즈가 손가락을 따라 움직입니다. 바탕과 렌즈 블러를 조절할 수 있습니다.
- **강조 색**: Enter 키, `✓` 버튼, 선택된 문절 등의 색. 「自動」은 이미지에서 두드러지는 색을 쓰며 추천 색·고정 색 선택도 가능.
- **글자와 유리 색**: 「自動」「黒」「白」 외에 「個別」로 글자 색과 유리 밝기를 따로 설정.

**되돌리기**: 조정 화면 맨 아래 「液体ガラスをやめる」를 누르면 이전 테마로 돌아갑니다.

**대상**: Gboard 18.8.3 및 Android 13 이상(Android 12 이하에서는 테마 목록에 나오지 않음).

### 오타 자동 교정(실험적 기능)

QWERTY 로마자 입력에서 손을 잠시(기본 0.5초) 멈추면 문장 속 오타를 단말 내에서 찾아 고칩니다(`dekirkoto → できること`). `、`, `。`, `！`, `？`를 치면 기다리지 않고 바로 확인합니다.

- **켜는 법**: Panta 설정 >「修正と候補」>「自動修正」>「日本語」의 「打ち間違いを自動で直す（実験的機能）」(기본 꺼짐). 대기 시간도 같은 화면에서 선택.
- **교정 범위**: 영문자가 남은 오타(`やっtrない` 등)는 망가진 부분만 고치고 나머지는 둡니다. 전체가 가나면 고친 편이 확실히 자연스러울 때만 고칩니다.
- **되돌리기**: 교정 직후 Backspace를 누르면 이전 상태로 돌아갑니다(「Backspace で自動修正を元に戻す」 켜짐 시).
- **필요 모델**: Gboard 자체 교정 엔진과 **Gboard가 자동으로 내려받는 모델**을 사용합니다(Panta에는 미포함). 다운로드 여부는 같은 화면에 표시되며 단말에 따라 배포되지 않을 수 있습니다.
- **주의**: 실험적 기능이라 올바른 글자가 바뀌거나 오타가 안 고쳐질 수 있습니다. 켜면 메모리 사용량이 약 130 MB 늘어납니다(「Gboardの候補も出す」 포함). 12키·글라이드 입력은 미지원.

### 키 길게 누르기 팝업

QWERTY와 기호(`?123`)의 각 키를 길게 눌렀을 때 나오는 팝업 내용을 직접 정할 수 있습니다. 지정하지 않은 키는 Gboard 기본 길게 누르기로 동작합니다.

- **설정 위치**: 「日本語入力」> キー > 「キーの長押し」. 먼저 「キーの長押しカスタム」을 켭니다(기본 꺼짐).
- **내용 설정**: 키보드 그림에서 키를 고르고 슬롯(팝업 한 칸)을 추가해 「入力する文字」를 적습니다. 「表示名」을 적으면 팝업에는 그 이름이 표시됩니다(긴 상용구를 「署名」으로 표시 등).
- **정렬**: 위 미리보기 팝업에서 칸을 길게 눌러 순서를 바꿉니다. 색칠된 첫 칸은 길게 눌렀다 떼는 것만으로 입력됩니다.
- **입력**: 키를 길게 누른 채 원하는 칸으로 손가락을 밀고 뗍니다. 팝업 색상은 키보드 테마를 따릅니다.
- **넣은 단어 취급**: 입력 중인 문장에 넣으면 한 문절이 되어 뒤의 글자나 AI 보정으로 바뀌지 않습니다. 문장 중간(커서 위치)에도 넣을 수 있습니다.
- **그대로 확정해 입력**: 칸별로 켜면 입력 중인 문장을 확정한 뒤 일반 글자로 넣습니다. 나중에 일부를 지워도 구간이 다시 나뉘지 않습니다.
- **커서를 괄호 안에 넣기**: 괄호 쌍(`（）`, `【】`, `「」` 등)이 든 칸에 나오는 스위치(기본 켜짐). 넣은 뒤 커서가 괄호 사이에 놓이고 오른쪽 화살표로 빠져나올 수 있습니다.
- **제외 키**: Shift, 삭제, `?123`, `、`, 공백, 줄바꿈 등 Gboard 기능이 동작하는 키는 고를 수 없습니다. 비밀번호 칸에서는 기본 길게 누르기로 동작합니다.

---

## 도입 절차 (Morphe Manager)

### 1. 공식 Gboard 준비 (APKMirror)

1. **[APKMirror — Gboard 18.8.3.1022711984-release](https://www.apkmirror.com/apk/google-inc/gboard/gboard-the-google-keyboard-18-8-3-1022711984-release/)**를 엽니다.
2. **`arm64-v8a`용 `.apkm`(BUNDLE) 또는 단일 `.apk`**를 다운로드합니다.
   - **권장**: 음성 입력 라이브러리(`libdictation_jni.so`)가 포함된 **`BUNDLE`(`.apkm`)** 또는 단일 `.apk` 모두 Morphe Manager에서 바로 패치할 수 있습니다.
   - **주의**: Morphe Manager의 자동 다운로드 버튼은 외부 검색 결과(Uptodown 등)를 열 수 있으므로 위 APKMirror 링크에서 직접 받는 것을 권장합니다.

### 2. Morphe Manager로 패치 적용

1. [GitHub Actions](https://github.com/T0M1M31/Hangeul-Kana/actions)의 최신 성공 실행에서 **`hangeul-kana-mpp`** 아티팩트를 받아 압축을 풀고 **`patches-1.10.2-hk.3.mpp`**를 준비합니다.
2. **[Morphe Manager](https://github.com/MorpheApp/morphe-manager/releases/latest)**를 열고 위 `.mpp` 파일을 불러옵니다.
3. 「저장소에서 선택」으로 절차 1에서 받은 **Gboard `18.8.3.1022711984-release-arm64-v8a`(`.apkm` 또는 `.apk`)**를 선택합니다.
4. 적용할 패치를 확인합니다(Gboard 18.8.3에서는 기본 6개 패치가 적용되며 `Add Gboard Signature Bypass`는 자동 건너뜀, `Panta Offline Mode`는 기본 OFF):
   - `Advanced Voice Typing`
   - `AI Writing Tools`
   - `Package Rename` (기본 패키지: `dev.mozkey.panta.gboard` / 표시명: `Panta`)
   - `Mozkey Japanese Engine`
   - `Panta Science Theme`
   - `Panta Branding`
   - `Add Gboard Signature Bypass` (Gboard 18.6.3 이전용, 18.8.3에서는 자동 건너뜀)
   - `Panta Offline Mode` (기본 OFF·선택, [절차 4](#4-선택-완전-오프라인-모드panta-offline-mode) 참고)
5. 패치를 실행하고 생성된 APK를 단말에 설치합니다.

### 3. 초기 설정 (사전·Zenz 모델·두벌식 켜기)

1. 단말의 「설정」→「키보드」에서 **Panta**를 활성화합니다.
2. Panta 설정 화면 → **「日本語入力」**을 엽니다.
3. **「データ管理（辞書・AI モデル）」**에서 아래 항목을 받습니다:
   - **Mozkey 변환 사전 (`mozc.data`, 약 19 MB)**: 「GitHub Releases からダウンロード」 탭(또는 [상류 `v1.0.0` Releases](https://github.com/nanbeimerco/Panta-Morphe/releases/tag/v1.0.0)에서 받아 SAF로 선택)
   - **Zenz AI 변환 모델 (`zenz.gguf`, 약 74 MB·선택)**: AI 변환 보정을 쓸 때만 동일하게 받거나 SAF로 선택
4. 같은 화면의 **「キー」**에서 **`ハングル2ボル式かな入力`**을 켭니다.
5. Panta 설정 화면 → **「언어」**에서 **`日本語 (QWERTY)`**를 추가합니다.
6. *(선택)* Panta 설정 화면 → **「환경설정」**에서 **「숫자 행」**을 켭니다.

> [!NOTE]
> `mozc.data`를 넣기 전에도 키보드 자체는 Gboard 기본 일본어 엔진으로 안전하게 동작합니다. 앞으로 패치를 업데이트할 때는 기존 앱을 지우지 않고 같은 Morphe Manager로 **덮어쓰기 설치**하면 사전·Zenz 모델·학습 기록·설정이 모두 유지됩니다.

### 4. (선택) 완전 오프라인 모드 (Panta Offline Mode)

외부 통신을 일절 하지 않는 키보드를 쓰고 싶다면 `Panta Offline Mode` 패치를 추가로 골라 적용합니다.

- **동작 원리**: 앱에서 인터넷 권한(`android.permission.INTERNET`)을 제거합니다. OS 수준에서 통신을 차단하므로 Gboard·Panta의 어떤 코드도 외부 서버에 접속할 수 없습니다.
- **사용할 수 없는 기능**: 온라인 음성 입력, GIF·스티커 검색, 번역, 언어 팩 다운로드, 오타 자동 교정용 모델 다운로드, 「日本語入力」에서의 사전·모델 다운로드.
- **사전·Zenz 모델 도입**: [상류 `v1.0.0` Releases](https://github.com/nanbeimerco/Panta-Morphe/releases/tag/v1.0.0)에서 `mozc.data`(선택: `zenz.gguf`)를 미리 저장한 뒤 「日本語入力」의 SAF 가져오기로 넣습니다. 일본어 변환·Zenz·글라이드 입력은 모두 단말 안에서 돌아가므로 오프라인에서도 그대로 쓸 수 있습니다.

**선택 방법**(Morphe Manager 기본 「심플 모드」는 패치 선택 화면을 띄우지 않음):

1. Morphe Manager **설정 → 「패치 적용(Patching)」 → 「전문가 모드(Expert mode)」**를 켭니다.
2. 절차 2대로 진행하면 패치 선택 화면이 나옵니다. **`Panta Offline Mode` 카드를 탭해 켜고** 나머지 패치도 그대로 실행합니다.
3. 생성된 APK를 덮어쓰기 설치합니다(사전·모델·학습 기록 유지).

오프라인 모드를 끄려면 `Panta Offline Mode`를 끈 채 다시 패치해 덮어쓰기 설치합니다(앱 내 설정에서는 바꿀 수 없음).

> [!NOTE]
> Gboard가 Google Play 서비스(GMS)를 통해 보내려 하는 이용 통계는 GMS 측 통신이라 인터넷 권한을 빼도 요청 자체는 남지만, 재서명된 Panta의 요청은 GMS가 거부합니다(`Caller is restricted`). 신경 쓰이면 Gboard 설정에서 사용 통계 공유도 꺼 두세요.

---

## 소스에서 빌드

1. 네이티브 라이브러리와 글라이드 모델을 아래 경로에 배치합니다(`libmozkey.so`는 [native-libs-v35](https://github.com/nanbeimerco/Panta-Morphe/releases/tag/native-libs-v35), 나머지는 [native-libs-v15](https://github.com/nanbeimerco/Panta-Morphe/releases/tag/native-libs-v15)):
   ```text
   patches/src/main/resources/panta/libs/arm64-v8a/libmozkey.so
   patches/src/main/resources/panta/libs/arm64-v8a/libzenz.so
   patches/src/main/resources/panta/libs/arm64-v8a/libsumire.so
   patches/src/main/resources/panta/glide/sumire_glide_v1.sgm
   patches/src/main/resources/panta/glide/sumire_kana_v1.slm
   ```
2. GitHub Packages(`app.morphe.patches`) 참조를 위해 `gradle.properties` 또는 환경 변수에 `GITHUB_ACTOR` / `GITHUB_TOKEN`(`read:packages` 권한)을 설정합니다.
3. 테스트, 패치 목록 생성, Android용 `.mpp`(`classes.dex` 포함) 빌드를 순서대로 실행합니다:
   ```bash
   ./gradlew :patches:test :patches:generatePatchesList
   ./gradlew :patches:buildAndroid
   ```
   생성물: `patches/build/libs/patches-<version>.mpp`

---

## 감사 및 크레딧 (Credits & Acknowledgements)

이 프로젝트는 아래 오픈소스 프로젝트와 개발자들의 결과물 위에 만들어졌습니다.

- **[Panta-Morphe](https://github.com/nanbeimerco/Panta-Morphe)** — **nanbeimerco** ([@nanbeimerco](https://github.com/nanbeimerco))
  이 포크의 상류 프로젝트(PixelBoard + Mozkey / Zenz 일본어 입력 엔진 통합 Morphe 패치, GPL-3.0).
- **[PixelBoard](https://github.com/Akshayykadam/PixelBoard)** — **Akshay Kadam** ([@Akshayykadam](https://github.com/Akshayykadam))
  Gboard용 Morphe 패치 기반 및 기능 패치(GPL-3.0).
  - Original Gboard Patches: **Jason Wu** ([@jasonwu1994](https://github.com/jasonwu1994))
  - PixelBoard 상류 기여자: **Francisco Valentim Castilho** ([@franciscovalentim](https://github.com/franciscovalentim)), **AnhDuck** ([@AnhDuck](https://github.com/AnhDuck)), **Akash Mahedy** ([@akashmahedy](https://github.com/akashmahedy)), **Paolo Del Casale** ([@PaoloDelCasale](https://github.com/PaoloDelCasale)), **Animesh Ahilya** ([@animeshahilya](https://github.com/animeshahilya)), **AbdulAziz Hatem** ([@AbdulAziz-Hatem](https://github.com/AbdulAziz-Hatem)), **Alin Cornel** ([@alincornel](https://github.com/alincornel))
- **[Mozkey（もずきー）](https://github.com/koyasi777/mozkey)** — **koyasi777** ([@koyasi777](https://github.com/koyasi777))
  라이브 변환·로컬 Zenz 문맥 보정·변환 제어를 갖춘 일본어 입력 엔진 및 사전 구성.
- **[Google Mozc](https://github.com/google/mozc)** — Google Inc. & Contributors
  Mozkey 기반 오픈소스 일본어 입력 엔진 및 OSS 사전(BSD 3-Clause / NAIST / ICOT / 오키나와 사전).
- **[Zenz (`zenz-v3.2-small-gguf`)](https://huggingface.co/Miwa-Keita/zenz-v3.2-small-gguf)** — **Keita Miwa** ([@Miwa-Keita](https://github.com/Miwa-Keita) / [azooKey](https://github.com/azooKey))
  단말 내 신경망 가나-한자 변환 모델([CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)·가중치 무수정 재배포).
- **[llama.cpp / ggml](https://github.com/ggml-org/llama.cpp)** — Georgi Gerganov & llama.cpp Contributors
  Zenz 모델 로컬 추론 런타임(MIT License).
- **[Sumire（KazumaProject/JapaneseKeyboard）](https://github.com/KazumaProject/JapaneseKeyboard)** — **Kazuma Naka** ([@KazumaProject](https://github.com/KazumaProject))
  글라이드 입력 디코드 엔진(MIT License / [sumire-glide](https://github.com/KazumaProject/sumire-glide)는 Apache-2.0), 글라이드 모델 [sumire-glide-v1](https://huggingface.co/KazumaNaka/sumire-glide-v1)(Apache-2.0), 읽기 언어 모델 [sumire-glide-ja-synth](https://huggingface.co/datasets/KazumaNaka/sumire-glide-ja-synth)([CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)). 상세 내용은 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 참고.
- **[Meltype](https://github.com/yksr-melt/Meltype)** — Meltype Contributors
  일본어·영어 자동 판별 처리 및 사전(GPL-3.0-or-later). Java로 이식해 Mozkey와 문절 편집 바에 맞춰 수정했으며, 사전에는 JMdict(EDRDG, CC BY-SA 4.0), SCOWL, Unicode CLDR, Mozc 사전, SKK 사전(`SKK-JISYO.jinmei`) 유래 항목이 포함됩니다(상세 내용은 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 참고).
- **[Morphe](https://github.com/MorpheApp)** — Morphe Contributors
  Android 패치 적용 프레임워크 및 빌드 툴체인(GPL-3.0).
- **[liquid-glass](https://github.com/bilalgursen/liquid-glass)** — **Bilal Abdullah Gürşen** ([@bilalgursen](https://github.com/bilalgursen))
  「액체 유리」 모양과 움직임의 원본(MIT License). 관련 프로젝트([Glisse](https://github.com/0kzh/glisse), [unzoid/liquid-glass](https://github.com/unzoid/liquid-glass), [Glass-HQ/liquid-glass](https://github.com/Glass-HQ/liquid-glass), [AndroidLiquidGlassView](https://github.com/QmDeve/AndroidLiquidGlassView), 모두 MIT License)는 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 참고.
- **[Lucide Icons](https://lucide.dev)** — Lucide Contributors
  설정 화면·문절 편집 바 아이콘(ISC License).

---

## 라이선스

- 이 저장소의 패치 소스는 **GNU General Public License v3.0** ([LICENSE](LICENSE)) 하에 공개됩니다.
- 동봉·배포되는 각 구성 요소(PixelBoard, Mozkey / Mozc, NAIST·ICOT 사전 조항, 오키나와 사전, `llama.cpp`, Zenz 모델, Sumire, Meltype 및 사전, 액체 유리 참고 프로젝트, Lucide, Gson, smali/dexlib2)의 저작권 표시·라이선스 전문·면책 사항은 **[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)**를 참고하세요.
