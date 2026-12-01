# 주식 지수 위젯 (안드로이드 홈 화면 위젯)

코스피 · 코스닥 · 미니나스닥 · 반도체(SOX) · 비트코인 5가지를 세로 1열로, 지수와 등락률(%)을 홈 화면에서 보여주는 위젯 전용 앱입니다.
자산관리 PWA(`https://amoledian-rgb.github.io/assert-traker-pwa/`)가 30분/1시간마다 갱신하는
공개 JSON `market.json` 만 읽습니다. 계좌·수량 같은 개인 데이터는 다루지 않습니다.

## 표시 내용
- 1열 5줄: `코스피` / `코스닥` / `미니나스닥` / `반도체(SOX)` / `비트코인`
- `sections.index.rows` → `key` 가 `KOSPI`, `KOSDAQ`, `NQ` 인 행
- `sections.us.rows` → `key` 가 `SOX` 인 행 (표시명은 `반도체(SOX)`)
- `coins.rows` → `sym` 이 `BTC` 인 행 (원화 가격을 만원 단위로: `81,260,000` → `8,126만`, 등락률은 `pct24`)
- 지수 값(천 단위 콤마, 소수점 2자리) + 등락률 `▲ 1.21%` / `▼ 0.66%`
- 한국 증시 색 관례: 상승 빨강(`#F87171`), 하락 파랑(`#60A5FA`), 보합 회색(`#94A3B8`)
- 헤더에 갱신 기준 시각(HH:mm)과 ↻ 새로고침 버튼
- 본문 탭 → 자산관리 PWA 열기

## 동작
- `updatePeriodMillis="1800000"` (30분 자동 갱신)
- ↻ 를 누르면 백그라운드 스레드에서 즉시 fetch → 위젯 갱신, 누른 즉시 "갱신 중…" 표시
- 네트워크 실패 시 마지막 성공 값을 그대로 두고 "연결 실패" 표시
- 기본 5칸 x 3칸 (`targetCellWidth="5"`, `targetCellHeight="3"`, `minHeight="210dp"`), 가로·세로 조절 가능 (`resizeMode="horizontal|vertical"`)
  - 5줄을 30sp 값과 함께 잘리지 않게 두려면 가로를 꽉 채우는 폭이 필요하다 (좁게 줄이면 이름이 …로 줄어든다)

## 구성
- 순수 Android SDK 만 사용 (Java, 외부 라이브러리 없음)
- `compileSdk 34` · `minSdk 26` · `targetSdk 34`, JDK 17, AGP 8.4.1 / Gradle 8.7
- `INTERNET` 권한 사용

```
android-widget/
  app/src/main/java/com/danam/stockwidget/
    StockIndexWidgetProvider.java   위젯 리시버·렌더링·새로고침
    MarketData.java                 market.json fetch/파싱/캐시/포맷
    MainActivity.java               홈 화면 추가 안내 화면
  app/src/main/res/layout/widget_stock_index.xml
  app/src/main/res/xml/stock_index_widget_info.xml
```

## 빌드
GitHub Actions `.github/workflows/build-widget.yml` 이 `android-widget/**` 가 바뀌면 자동으로
debug 서명 APK 를 만들어 `widget-latest` 릴리스와 artifact 로 올립니다.

로컬에서 빌드하려면:

```
cd android-widget
gradle assembleDebug     # 또는 Android Studio 에서 열기
# 결과: app/build/outputs/apk/debug/app-debug.apk
```
