# WeatherLive (날씨라이브) 소스 프로젝트

0.72.0 APK를 디컴파일해 복원한 안드로이드 소스입니다. 이 프로젝트에서 0.73.0부터 빌드합니다.

- 패키지: `kr.weathermood.live` (코드 네임스페이스 `kr.weathermood.app`)
- minSdk 26, targetSdk/compileSdk 35, Java 17
- 버전: `app/build.gradle`의 `versionCode` / `versionName`

## 빌드

```bash
./gradlew assembleRelease
```

결과: `app/build/outputs/apk/release/app-release.apk`

## 서명

0.72.0부터 쓰는 서명 키(`weatherlive-release.p12`)로 서명해야 기존 앱 위에 덮어쓰기 업데이트가 됩니다.
키와 비밀번호는 저장소에 올리지 않습니다. 프로젝트 폴더에 `keystore.properties`를 만들어 두면 빌드할 때 자동으로 서명합니다(이 파일은 git에서 제외됨).

```
storeFile=/키/파일/경로/weatherlive-release.p12
storePassword=비밀번호
keyAlias=weatherlive
keyPassword=비밀번호
```

## 복원 시 손으로 고친 부분

jadx가 제대로 복원하지 못한 메서드는 원본 바이트코드와 대조해 다시 작성했습니다:
날씨 수신(`WeatherRepository`), 기상청 응답 검사·오류 메시지(`KmaResponse`, `KmaRequest`),
홈 화면 감지(`ForegroundGate`, `HomeEffectsService`), 번개 모양(`LightningGeometry`),
태양·효과 선택(`MoodRenderer`), 아이콘(`EffectIcon`), 배경화면 그리기(`WallpaperViewport`, `MoodWallpaperService`),
사진 저장(`WallpaperSetupActivity`, `LockScreenSettingsActivity`), 에셋 로딩 등.

## 주간예보 지역 코드

`app/src/main/assets/kma-mid-ta-regions.csv`는 기상청 중기기온예보 구역(도시) 코드와 좌표입니다.
공개 저장소 devchoi-lab/aircheck-server의 `mid-region-latlon.csv`에서 가져왔고, 좌표가 청주 시내로 잘못 들어간 영동(11C10402)은 영동군청 좌표로 고쳤습니다.
앱은 현재 위치에서 가장 가까운 도시를 골라 기온 예보에 쓰고, 그 도시의 권역으로 육상예보와 주간 전망을 가져옵니다.

## 전국날씨 지도

`app/src/main/assets/kr-outline.txt`는 Natural Earth 1:50m 국가 경계(퍼블릭 도메인)에서 대한민국 부분만 뽑은 해안선입니다.
도시 20곳의 현재 기온은 초단기실황, 하늘 상태는 초단기예보 첫 시간 값입니다.
