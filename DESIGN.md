# Minis Weather + правки Minis Launcher — проект (DESIGN)

Статус: проект согласован с владельцем, код не писан.
Дата: 2026-12-25. Автор: архитектор.
Проверки: все URL/поля ниже подтверждены `curl` 2026-12-25 из песочницы Minis (выводы — в разделе 3).
Связанные скилы: `coding` (сборка APK), `fdroid-repo` (свой F-Droid), `signing` (`/var/minis/shared/projects/signing/env-keys.sh`).

---

## 1. Обзор и границы

### 1.1 Что делаем

**A. Minis Weather** — новое отдельное Android-приложение.

| Параметр | Значение |
|---|---|
| Пакет | `com.minis.weather` |
| Название | «Minis Weather» (`@string/app_name`, ru: «Minis Weather» — не переводим) |
| Язык | Java, без Gradle, без AndroidX (как SysLine) |
| Сборка | `aapt2` + `javac` + `d8` + `zipalign` + `apksigner` через `build.sh` |
| minSdk / targetSdk | 26 / 34 |
| Разрешения | `INTERNET`, `ACCESS_COARSE_LOCATION`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED` |
| Экраны | Погода (главный), Карта, Настройки, Диалог/экран предупреждения |
| Виджет | одна плоская строка текста, породы SysLine |
| Аккаунты/ключи | нет (все API без ключей) |

**B. Minis Launcher** (`io.github.agaruppa.minislauncher`, репо на Mac `~/projects/ol-rename`, remote `minis` → `agaruppa/minis-launcher`, Kotlin/Compose, Gradle):

1. новый слот цвета в цветовой схеме — **цвет текста** (в `OverrideSlot`/`PaletteOverride`, в UI Settings → Colors, в бэкап настроек);
2. read-only `ContentProvider` — экспортёр активной темы для Minis Weather.

### 1.2 Что НЕ входит

- Никаких изменений в самом лончере, кроме п. B (погодная строка лончера, его собственный Open-Meteo-клиент, иконки, жесты — не трогаем).
- Никакого Play Services, FusedLocation, WorkManager, AndroidX, Kotlin, Compose в погодном приложении.
- Никаких push через сервер, никаких аккаунтов, никакой телеметрии.
- Никакого изменения экрана телефона владельца: установка APK, `am start`, тапы, скриншоты — только по отдельной команде владельца.
- Локализация ограничена `en` (values) + `ru` (values-ru). Канадский французский не добавляем (ECCC-поля `*_fr` игнорируем).
- iOS/Web-версии нет.

### 1.3 Критерий «готово»

1. `sh build.sh` в песочнице даёт подписанный `minis-weather-1.0.apk` (v1+v2+v3), `apksigner verify` проходит.
2. APK устанавливается на телефон (по команде владельца), приложение открывается, показывает текущую погоду по геолокации или по выбранному городу.
3. Виджет добавляется на домашний экран лончера, строка по высоте/ширине совпадает с SysLine, тап открывает приложение, двойной тап — настройки.
4. Предупреждения ECCC: баннер в приложении с полным текстом + цветной значок в виджете.
5. Уведомление «скоро дождь» приходит один раз на дождевое событие.
6. В режиме «Авто (как лончер)» цвета приложения меняются вслед за схемой лончера без перезапуска (через ContentProvider).
7. В лончере Settings → Colors появился слот «Текст», значение попадает в бэкап и переживает восстановление; старые бэкапы читаются.
8. Выпущены: GitHub-релиз `agaruppa/minis-weather` и запись в собственном F-Droid-репозитории владельца.

---

## 2. Проверенные факты окружения (сборка)

Проверено командами в песочнице и по ssh, 2026-12-25. Расхождение с брифом — см. «Риски» (12.1).

| Что | Факт | Команда |
|---|---|---|
| build-tools в песочнице | `/opt/android-sdk/build-tools/36.0.0` (есть `aapt2`, `d8`, `zipalign`, `apksigner`) | `ls /opt/android-sdk/build-tools/` |
| build-tools 35.0.0 | **нет** | там же |
| platforms/android.jar | **нет**: `/opt/android-sdk/platforms/` отсутствует, `find / -name android.jar` — пусто | `ls /opt/android-sdk/platforms/` |
| JDK в песочнице | 11.0.30 и 17.0.18 работают; **21 падает**: `Error occurred during initialization of VM / Failed to mark memory page as executable` | `for j in /usr/lib/jvm/*/bin/java; do $j -version; done` |
| VPS (`ssh vps`) | java 21.0.13 есть, **Android SDK нет вообще** (`/opt/android-sdk`, `/root/sysline-build`, `/root/sysline-signing` — отсутствуют) | `ssh vps 'ls -d /opt/android-sdk ...'` |
| android.jar скачать | `https://dl.google.com/android/repository/platform-35_r01.zip` → **HTTP 200**, 64 281 654 байт. `platform-34_r03.zip` и `platform-34_r02.zip` → 404. `platform-34-ext7_r03.zip` → 200 | `curl -sI` |
| SysLine keystore | `/var/minis/shared/projects/sysline/signing/sysline-release.p12` + `.keypass`, SHA-256 `c617a62f…5f294cff` — **не переиспользовать** | файл README |

**Вывод для сборки:** сборка идёт **в песочнице** (не на VPS), `BT=/opt/android-sdk/build-tools/36.0.0`, JDK 17 (`JAVA_HOME=/usr/lib/jvm/java-17-openjdk`, `PATH=$JAVA_HOME/bin:$PATH`), `PLATFORM=/opt/android-sdk/platforms/android-35/android.jar`, который надо один раз положить из `platform-35_r01.zip`. `build.sh` уже умеет `SDK`/`BT`/`PLATFORM`/`JAVA`-переменные (см. 10.1). `-source 8 -target 8 -bootclasspath android.jar` от API 35 при `--min-sdk-version 26 --target-sdk-version 34` — рабочий путь (так собран SysLine).

---

## 3. Источники данных

Общие правила для всех сетевых вызовов:

- Только HTTPS, `HttpURLConnection`, `connectTimeout=8000`, `readTimeout=12000`, `Accept: application/json`, `User-Agent: MinisWeather/1.0 (Android; com.minis.weather)`.
- Ответ **целиком** сохраняется в файл кэша (см. 4.2) до разбора; при ошибке разбора файл помечается как испорченный и удаляется.
- Любой сбой сети/HTTP/разбора → используем кэш, помечаем данные «устаревшими» (в UI — приглушённый цвет времени обновления, в виджете — ничего особенного, показываем что есть).
- Все запросы — в фоновом потоке (`ExecutorService` на 3 потока: `forecast`, `alerts`, `map`). В `BroadcastReceiver` — `goAsync()` + `PendingResult.finish()`, как в SysLine (`Widget.onTap`).
- Кэш-«свежесть»: `current` 10 мин, `hourly` 60 мин, `daily` 3 ч, `alerts` 15 мин, `aqhi` 60 мин, `citypage` 60 мин, `radar index` 10 мин.

### 3.1 Open-Meteo — прогноз (основные цифры)

```
GET https://api.open-meteo.com/v1/forecast
  ?latitude=<lat>&longitude=<lon>
  &current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,rain,showers,snowfall,weather_code,cloud_cover,pressure_msl,surface_pressure,wind_speed_10m,wind_direction_10m,wind_gusts_10m
  &hourly=temperature_2m,precipitation_probability,precipitation,weather_code,uv_index,visibility,wind_speed_10m
  &daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_sum,precipitation_probability_max,wind_speed_10m_max
  &timezone=auto&forecast_days=10&past_days=0
```

Проверено (Торонто 43.65/-79.38), фактический ответ:

```json
{"latitude":…,"longitude":…,"timezone":"America/Toronto","utc_offset_seconds":-18000,"elevation":87.0,
 "current_units":{"temperature_2m":"°C","wind_speed_10m":"km/h","pressure_msl":"hPa","precipitation":"mm","snowfall":"cm","wind_direction_10m":"°","relative_humidity_2m":"%","cloud_cover":"%"},
 "current":{"time":"2026-12-25T06:15","interval":900,"temperature_2m":-1.5,"relative_humidity_2m":63,
   "apparent_temperature":-8.5,"is_day":0,"precipitation":0.0,"rain":0.0,"showers":0.0,"snowfall":0.0,
   "weather_code":1,"cloud_cover":25,"pressure_msl":1006.7,"surface_pressure":995.8,
   "wind_speed_10m":27.5,"wind_direction_10m":256,"wind_gusts_10m":57.2},
 "hourly":{"time":[…240 значений…],"temperature_2m":[…],"precipitation_probability":[…],
   "precipitation":[…],"weather_code":[…],"uv_index":[…],"visibility":[…],"wind_speed_10m":[…]},
 "daily":{"time":[…10 дат…],"weather_code":[…],"temperature_2m_max":[…],"temperature_2m_min":[…],
   "sunrise":[…],"sunset":[…],"uv_index_max":[…],"precipitation_sum":[…],
   "precipitation_probability_max":[…],"wind_speed_10m_max":[…]}}
```

Что берём:

| Поле | Куда |
|---|---|
| `current.temperature_2m` | крупная температура в приложении, виджет |
| `current.apparent_temperature` | «ощущается», виджет |
| `current.weather_code` + `is_day` | иконка/состояние, виджет |
| `current.relative_humidity_2m` | детали, виджет |
| `current.wind_speed_10m`, `wind_direction_10m`, `wind_gusts_10m` | детали (ветер, порывы, направление → 16 румбов ru/en), виджет |
| `current.pressure_msl` | детали (давление) |
| `current.cloud_cover`, `current.precipitation` | детали (облачность, осадки сейчас) |
| `hourly.*` (24 значения вперёд от текущего часа) | почасовая лента (темп., код, вероятность осадков) |
| `hourly.uv_index` (текущий час) | УФ; если 0 — берём `daily.uv_index_max[0]` как «макс. за день» |
| `hourly.visibility` (текущий час) | видимость (м → км) |
| `daily.*[0..9]` | 10 дней: иконка, max/min, вероятность осадков, сумма осадков |
| `daily.sunrise/sunset[0]` | восход/закат в деталях |

Лимиты: бесплатный тариф Open-Meteo — 10 000 вызовов/сутки, 600/мин, 5000/час (не проверялось запросом; приложение укладывается с запасом: 1 вызов на город на обновление). Частота: 30 мин при активном виджете/уведомлениях, иначе — при открытии приложения.

При сбое: кэш (`forecast_<key>.json`), в UI — «Данные на HH:MM».

### 3.2 Open-Meteo — minutely_15 (дождь «вот-вот»)

```
GET https://api.open-meteo.com/v1/forecast?latitude=<lat>&longitude=<lon>
  &minutely_15=precipitation,weather_code,precipitation_probability
  &timezone=auto&forecast_minutely_15=8
```

Проверено: `minutely_15.time` — 8 меток с шагом 15 мин от текущего 15-минутного слота; `minutely_15.precipitation` в мм; `minutely_15.precipitation_probability` в %; единицы приходят в `minutely_15_units`.

**Важно (проверено):** переменная `radar_precipitation` в `minutely_15` не поддерживается — API отвечает
`{"error":true,"reason":"Invalid value: Cannot initialize SurfacePressureAndHeightVariable<…> from invalid String value radar_precipitation"}`. Использовать только `precipitation, weather_code, precipitation_probability`.

Правило «скоро дождь» (порог и логика — в 4.4).

### 3.3 Open-Meteo — geocoding (поиск города)

```
GET https://geocoding-api.open-meteo.com/v1/search?name=<query>&count=5&language=en&format=json
```

Проверено: `{"results":[{"id":6167865,"name":"Toronto","latitude":43.65333,"longitude":-79.38389,"elevation":92.0,"feature_code":"PPLA","country_code":"CA","admin1":"Ontario","country":"Canada","timezone":"America/Toronto","population":2794356}]}`.

Берём: `id` (стабильный ключ города), `name`, `admin1`, `country_code`, `latitude`, `longitude`, `timezone`. Сортировка — как отдал API (по населению). Язык запроса: `language=en` (нейтральные названия; при `ru` приходят транслитерации — проверено на `count=3`, поле `name` остаётся латиницей для большинства городов; для простоты фиксируем `en`).

Ограничение: `count` максимум 100, но берём 5. Лимит — тот же тариф.

### 3.4 ECCC — предупреждения (`weather-alerts`)

```
GET https://api.weather.gc.ca/collections/weather-alerts/items
  ?f=json&bbox=<lon-0.5>,<lat-0.4>,<lon+0.5>,<lat+0.4>&limit=50
```

Проверено (bbox Торонто): `numberMatched: 8`, `numberReturned: 8`.

Структура: `FeatureCollection`; `features[].geometry` — `Polygon`/`MultiPolygon` (контур зоны предупреждения в WGS84 — годится и для карты); `features[].properties`:

| Поле | Пример | Назначение |
|---|---|---|
| `alert_code` | `SPS`, `WSW`, `RFW`, `SFW`, `BZW`, `FW…` | код типа явления |
| `alert_type` | `warning` \| `watch` \| `statement` | **важность (основа цвета)** |
| `alert_name_en` / `_fr` | `special weather statement` | тип словами |
| `alert_short_name_en` | `Special weather` | короткий заголовок для баннера/виджета |
| `alert_text_en` / `_fr` | полный текст (несколько абзацев) | тело предупреждения |
| `publication_datetime` | `2026-12-24T19:23:43.019Z` | время публикации |
| `expiration_datetime` | `2026-12-25T11:23:43.019Z` | **время окончания** |
| `validity_datetime`, `event_end_datetime` | | дополнительно (не показываем в 1.0, храним) |
| `status_en` | `issued` \| `continued` \| `ended` \| `changed_from` | активность |
| `feature_name_en` | `City of Toronto`, `Caledon` | имя зоны |
| `province` | `ON` | провинция |
| `feature_id` | `fea1-859` | id зоны |
| `risk_colour_en`, `confidence_en`, `impact_en` | `null` в проверенном ответе | не используем |

Проверенные факты по статусам (полная выборка `limit=1000`, `numberMatched: 302`): `status_en` распределён как `continued: 243, issued: 46, ended: 12, changed_from: 1`; `alert_type` — `warning: 198, statement: 100, watch: 4`.

**CQL-фильтр `filter=status_en='active'` возвращает 0 записей** (проверено: `{"features":[],"numberMatched":0}`) — статуса `active` в данных нет. Поэтому фильтрация **на клиенте**:

```
активно, если  status_en ∈ {issued, continued}
            и expiration_datetime > now
            и (точка внутри geometry) — точное попадание
```

Порядок определения «мои предупреждения» для точки `(lat,lon)`:

1. Запрос по bbox `±0.5°` по долготе, `±0.4°` по широте (≈ ±40 км — покрывает зону города).
2. Клиентская фильтрация по статусу и сроку.
3. Проверка попадания точки в полигон (ray casting; для `MultiPolygon` — по любому кольцу). Если ни один полигон точку не накрыл — берём записи, у которых `feature_name_en` совпал с названием города из `citypageweather-realtime` (п. 3.5) или расстояние от точки до ближайшей вершины полигона < 25 км (fallback, чтобы не терять предупреждение на границе зоны).
4. Сортировка по важности: `warning` (1) → `watch` (2) → `statement` (3), внутри — по `expiration_datetime` убыв.

Важность → цвет (одинаково в приложении и в значке виджета):

| `alert_type` | Уровень | Цвет (ARGB) | Название |
|---|---|---|---|
| `warning` | 3 | `#E53935` (красный) | warning |
| `watch` | 2 | `#FB8C00` (оранжевый) | watch |
| `statement` | 1 | `#FDD835` (жёлтый) | statement |

Если поле `alert_type` неожиданное — считаем `statement`.

Заголовок баннера: `alert_short_name_en` + `feature_name_en`; для `ru`-локали показываем `alert_name_en` (официальный текст ECCC не переводим — в документе это оговорено: ECCC даёт `_fr`, но не `_ru`).

Лимиты: GeoMet (pygeoapi) — без ключа, практический лимит `limit ≤ 10000`; берём 50. Частота: 15 мин (в приложении при открытии; в фоне — вместе с общим обновлением, см. 4.4).

При сбое: показываем последний сохранённый набор предупреждений с его временем; если кэша нет — баннера нет, значок в виджете не рисуется.

### 3.5 ECCC — официальные текущие условия и текст прогноза (`citypageweather-realtime`)

```
GET https://api.weather.gc.ca/collections/citypageweather-realtime/items
  ?f=json&bbox=<lon-0.15>,<lat-0.15>,<lon+0.15>,<lat+0.15>&limit=5
```

Проверено: для Торонто нашлись `on-143` (Toronto, `[-79.38, 43.65]`) и `on-128` (Toronto Island). Выбор записи — ближайшая по расстоянию к точке (haversine по `geometry.coordinates`).

Поля `properties` (проверено):

- `lastUpdated` — `2026-12-25T11:01:11Z`
- `identifier` — `on-143`, `name.en`, `region.en`, `url.en`
- `currentConditions`:
  - `condition.en` / `.fr` — `Light Snowshower` (текст состояния)
  - `temperature.value.en` (`-2.5`, °C), `dewpoint`, `windChill.value.en`
  - `relativeHumidity.value.en` (58, %)
  - `wind.speed.value.en` (39 km/h), `wind.gust.value.en` (49), `wind.direction.value.en` (`WSW`), `wind.bearing.value.en` (257.0)
  - `pressure.value.en` (100.5 kPa), `pressure.tendency.en` (`falling`), `pressure.change.en`
  - `station.value.en` (`Toronto Pearson Int'l Airport`), `station.lat/lon`
  - `iconCode.value` (38), `iconCode.url`
- `forecastGroup.forecasts[]` — официальные тексты по периодам: `period.textForecastName.en`, `textSummary.en`, `temperatures.temperature[].value.en`
- `warnings[]` — краткий список для города: `{type:{en}, description:{en:"SPECIAL WEATHER STATEMENT"}, expiryTime:{en}, url:{en}, eventIssue:{en}}` (**текста нет** — только заголовок и ссылка; полный текст берём из 3.4)
- `hourlyForecastGroup`, `riseSet` — не используем в 1.0

Что берём: `currentConditions.condition.en` (официальная строка состояния для деталей и виджета в режиме «ECCC»), `station.value.en`, `lastUpdated`, первый `forecastGroup.forecasts[0].textSummary.en` (официальный текст прогноза на экране деталей), `warnings[]` — как быстрый список заголовков и как fallback-название зоны для фильтра предупреждений (п. 3.4.3).

Вне Канады коллекция пуста → раздел «Официально от ECCC» в UI скрывается, всё остальное работает на Open-Meteo. Это же — признак «не Канада» для AQHI.

Частота: 60 мин. При сбое — кэш, при отсутствии кэша — блок скрыт.

### 3.6 ECCC — AQHI (индекс качества воздуха)

Наблюдения:

```
GET https://api.weather.gc.ca/collections/aqhi-observations-realtime/items
  ?f=json&bbox=<lon-0.6>,<lat-0.6>,<lon+0.6>,<lat+0.6>&limit=20
```
Проверено: `numberMatched: 531`; `properties` = `location_id` (`FEUZB`), `location_name_en` (`Toronto`), `observation_datetime` (`2026-12-23T22:00:00Z`), `aqhi` (`2.55`), `latest` (`false`), `observation_type` (`original`), `special_notes_en`.

Прогноз (fallback, если наблюдений рядом нет):

```
GET https://api.weather.gc.ca/collections/aqhi-forecasts-realtime/items
  ?f=json&bbox=<…>&limit=20
```
Проверено: `properties` = `location_id`, `location_name_en`, `forecast_datetime`, `aqhi` (`3`), `forecast_type`.

Выбор записи: из наблюдений — фильтр `latest == true`; если таких нет — максимальный `observation_datetime`; затем ближайшая к точке станция (`geometry.coordinates`). Если расстояние > 75 км — AQHI не показываем.

Шкала (стандарт Канады): 1–3 низкий, 4–6 умеренный, 7–10 высокий, 11+ очень высокий. Цвета: `#4CAF50` / `#FDD835` / `#FB8C00` / `#E53935`.
Частота: 60 мин. Вне Канады — блока нет.

### 3.7 Радар осадков

**Основной источник — RainViewer** (тайлы PNG, готовая анимация).

Индекс:
```
GET https://api.rainviewer.com/public/weather-maps.json
```
Проверено: `{"version":"2.0","generated":1798197326,"host":"https://tilecache.rainviewer.com","radar":{"past":[{"time":1798195800,"path":"/v2/radar/b4f1fe7c871f"},…13 кадров…],"nowcast":[]},"satellite":{"infrared":[…]}}`.

- `radar.past` — 13 кадров с шагом 600 с (≈ 2 ч назад); **`radar.nowcast` в проверенном ответе пуст** (бесплатный тариф больше не отдаёт «вперёд») → анимация только по прошлым кадрам, кнопка play листает 13 кадров, последний = «сейчас».
- Шаблон тайла: `{host}{path}/{size}/{z}/{x}/{y}/{color}/{smooth}_{snow}.png`, проверено:
  `https://tilecache.rainviewer.com/v2/radar/d468fbaddc05/256/6/18/76/2/1_1.png` → **HTTP 200**.
  `size`=256, `color`=2 (универсальная схема), `smooth`=1, `snow`=1 (снег отдельным цветом).

**Запасной источник — ECCC GeoMet WMS** (если RainViewer недоступен):
```
GET https://geo.weather.gc.ca/geomet?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap
  &LAYERS=RADAR_1KM_RRAI&STYLES=&FORMAT=image/png&TRANSPARENT=true
  &CRS=EPSG:3857&BBOX=<xmin>,<ymin>,<xmax>,<ymax>&WIDTH=256&HEIGHT=256
```
Проверено: HTTP 200, 26 154 байта. Слои (из GetCapabilities, 39 МБ XML): `RADAR_1KM_RRAI` (дождь), `RADAR_1KM_RSNO` (снег), стили `Radar-Rain`, `Radar-Rain_8colors`, `Radar-Rain_14colors`; покрытие — `RADAR_COVERAGE_RRAI`. **В одном запросе допустим только один `LAYERS`** (иначе `InvalidLayersParameter`, проверено). Анимации «вперёд» нет; в 1.0 GeoMet используется только как fallback-слой текущего кадра (один слой, без play) и как источник контуров покрытия.

Приоритет: RainViewer → при ошибке GeoMet. Оба недоступны → показываем базовую карту с меткой города и подписью «Радар недоступен».

### 3.8 Базовая карта (тайлы OSM)

```
GET https://tile.openstreetmap.org/{z}/{x}/{y}.png
```
Проверено: `.../6/18/23.png` с `User-Agent: MinisWeather/1.0 (android; agaruppa)` → HTTP 200, 34 448 байт.

Требования OSM: обязательный внятный `User-Agent`, без массового скачивания. Отсюда: кэш тайлов на диске (`filesDir/tiles/`), лимит 400 МБ, LRU-чистка при превышении; в WebView заголовок задаётся через `loadUrl(url, headers)` для стартовой страницы, а для XHR/картинок из JS — только `User-Agent` WebView (см. 7.3, там же обход).

### 3.9 Сводка источников

| Источник | URL | Частота | Таймаут | Ключ | При сбое |
|---|---|---|---|---|---|
| Прогноз | `api.open-meteo.com/v1/forecast` | 30 мин / открытие | 8+12 с | нет | кэш `forecast.json` |
| Дождь 15-мин | тот же, `minutely_15` | 15 мин при вкл. уведомлениях | 8+12 с | нет | кэш `minutely.json` |
| Геокодинг | `geocoding-api.open-meteo.com/v1/search` | по вводу (debounce 400 мс) | 8+12 с | нет | сообщение «нет сети» |
| Предупреждения | `api.weather.gc.ca/collections/weather-alerts/items` | 15 мин | 8+12 с | нет | кэш `alerts.json` |
| ECCC citypage | `api.weather.gc.ca/collections/citypageweather-realtime/items` | 60 мин | 8+12 с | нет | кэш `citypage.json` |
| AQHI | `…/aqhi-observations-realtime/items`, `…/aqhi-forecasts-realtime/items` | 60 мин | 8+12 с | нет | кэш `aqhi.json` |
| Радар-индекс | `api.rainviewer.com/public/weather-maps.json` | 10 мин (пока открыта карта) | 8+12 с | нет | GeoMet WMS |
| Тайлы радара | `tilecache.rainviewer.com/v2/radar/...` | по кадру | — | нет | GeoMet WMS |
| Тайлы карты | `tile.openstreetmap.org` | по виду | — | нет | диск-кэш |

### 3.10 Коды WMO → иконка и строка

`weather_code` Open-Meteo (WMO). Таблица (ru / en), используется в приложении (векторные `VectorDrawable` в `res/drawable`, рисуются кодом в `Canvas` или как XML-path) и в виджете (PNG, см. 6.4):

| Код | ru | en | иконка (группа) |
|---|---|---|---|
| 0 | Ясно | Clear | sun / moon (`is_day`) |
| 1 | Преимущественно ясно | Mainly clear | sun-cloud |
| 2 | Переменная облачность | Partly cloudy | sun-cloud |
| 3 | Пасмурно | Overcast | cloud |
| 45, 48 | Туман | Fog | fog |
| 51, 53, 55 | Морось | Drizzle | drizzle |
| 56, 57 | Ледяная морось | Freezing drizzle | drizzle-ice |
| 61, 63, 65 | Дождь | Rain | rain |
| 66, 67 | Ледяной дождь | Freezing rain | rain-ice |
| 71, 73, 75 | Снег | Snow | snow |
| 77 | Снежная крупа | Snow grains | snow |
| 80, 81, 82 | Ливни | Rain showers | rain |
| 85, 86 | Снежные ливни | Snow showers | snow |
| 95 | Гроза | Thunderstorm | storm |
| 96, 99 | Гроза с градом | Thunderstorm with hail | storm |
| прочее | — | — | cloud |

Виджет в одну строку берёт короткую форму: `Ясно`, `Облачно`, `Дождь`, `Снег`, `Гроза`, `Туман`, `Морось`, `Ливень`, `Гроза с градом`.

---

## 4. Модель данных и кэш

### 4.1 Классы модели (`com.minis.weather.data`)

```java
final class WeatherNow { double tempC, feelsC; int weatherCode, humidity, cloudCover, windDirDeg, pressureHpa;
                         double windKmh, gustKmh, precipMm, snowfallCm; boolean isDay; String timeIso; }
final class HourPoint  { String timeIso; double tempC, precipMm; int probPrecip, weatherCode; double uvIndex, visibilityM, windKmh; }
final class DayPoint   { String dateIso, sunriseIso, sunsetIso; int weatherCode, probPrecip;
                         double tMax, tMin, precipSum, uvMax, windMaxKmh; }
final class Forecast   { long fetchedAt; String tz; int utcOffsetSec; double lat, lon;
                         WeatherNow now; HourPoint[] hourly; DayPoint[] daily; }
final class MinutelyRain { long fetchedAt; String[] timeIso; double[] precipMm; int[] prob; int[] code; }
final class AlertItem  { String id, code, type, nameEn, shortNameEn, textEn, featureName, province, status;
                         long publishedAt, expiresAt; double[][] ring; boolean inside; }
final class Alerts     { long fetchedAt; String bbox; AlertItem[] items; boolean official; }
final class CityPage   { long fetchedAt; String identifier, cityName, station, conditionEn, forecastText;
                         double tempC, dewpointC, windChillC, pressureKpa; int humidity, windKmh, gustKmh, bearing;
                         long updatedAt; String[] warnTitles; }
final class Aqhi       { long fetchedAt; String locationName, locationId, kind /*obs|fcst*/; long observedAt; double value; }
final class City       { long id; String name, admin1, country; double lat, lon; String tz; boolean current; }
```

### 4.2 Файловый кэш

Каталог: `getFilesDir()/cache/`. Имена — по ключу города: `cur` для текущего местоположения, `c<id>` для избранных (`City.id` из геокодинга).

| Файл | Содержимое | Кто пишет | Кто читает |
|---|---|---|---|
| `forecast_<key>.json` | сырой ответ Open-Meteo | `ForecastFetcher` | `Store.loadForecast` |
| `minutely_<key>.json` | сырой ответ `minutely_15` | `MinutelyFetcher` | уведомления |
| `alerts_<key>.json` | сырой ответ weather-alerts + `bbox` | `AlertsFetcher` | `Store.loadAlerts` |
| `citypage_<key>.json` | сырой ответ citypage | `CityPageFetcher` | детали |
| `aqhi_<key>.json` | сырой ответ AQHI | `AqhiFetcher` | детали |
| `radar.json` | индекс RainViewer | `MapScreen` | карта |
| `tiles/` | PNG-тайлы OSM/радара | WebView-кэш + `TileStore` | карта |

Пишем атомарно: `<имя>.tmp` → `renameTo`. Время получения — `System.currentTimeMillis()` в `SharedPreferences` (`cache_ts_<file>`), чтобы не переписывать JSON.

### 4.3 SharedPreferences `weather_prefs`

| Ключ | Тип | По умолчанию | Смысл |
|---|---|---|---|
| `cities` | String | `""` | избранные города, формат `id;name;admin1;cc;lat;lon;tz` через `\n` (до 5 строк) |
| `active_city` | String | `"cur"` | `cur` = текущее местоположение, иначе `c<id>` |
| `use_location` | boolean | `true` | разрешено ли брать геолокацию |
| `last_lat`, `last_lon` | String | `""` | последние координаты (для виджета/фона без GPS-запроса) |
| `last_city_name` | String | `""` | имя для показа |
| `theme_mode` | String | `auto` | `auto` \| `minis` \| `graphite` \| `midnight` \| `oled` \| `warm` \| `cool` \| `dynamic` \| `custom` |
| `custom_bg`, `custom_accent` | String | `#FF12131A`, `#FFB388FF` | свои цвета для `custom` |
| `text_color_mode` | String | `auto` | `auto` \| `light` \| `dark` \| `custom` (ручной ручки в UI нет, поле читается из лончера/бэкапа) |
| `text_color_custom` | String | `""` | `#RRGGBB` |
| `refresh_min` | int | `30` | интервал фонового обновления, 15/30/60/120 |
| `rain_alerts` | boolean | `false` | уведомления «скоро дождь» |
| `rain_threshold_mm` | float | `0.1` | порог осадков за 15-мин слот, мм |
| `rain_last_notified` | long | `0` | время последнего уведомления (анти-спам) |
| `rain_event_active` | boolean | `false` | был ли дождь в прошлом цикле |
| `unit_temp` | String | `c` | `c` \| `f` (в 1.0 только `c`; поле заводим, UI скрыт) |
| `widget_*` | — | — | настройки виджета, см. 6.3 |

Ключи виджета — с префиксом `w_`, как в SysLine (там один виджет на все экземпляры; в 1.0 у нас тоже один экземпляр, id хранится в `w_id`).

### 4.4 Расписание обновлений и уведомление «скоро дождь»

Три независимых механизма:

1. **Виджет** — `AlarmManager.setExactAndAllowWhileIdle`? Нет: `setAndAllowWhileIdle` (неточный, без `SCHEDULE_EXACT_ALARM`) на `refresh_min` минут; при выключенном виджете и выключенных уведомлениях — тревога снимается. Действие `com.minis.weather.REFRESH`. Это же и «фоновая тревога» для дождя.
2. **Открытие приложения** — `onResume` главного экрана: если `now - fetchedAt > 10 мин` → обновить (прогноз + предупреждения; карта — по своей логике).
3. **BOOT_COMPLETED** — переставить тревогу.

Правило уведомления (выполняется в `RefreshReceiver` после загрузки `minutely_15`):

```
если !rain_alerts  → выход
если use_location==false и активный город не «cur» → всё равно работаем (для города тоже полезно)
сухо сейчас := precip[0] <= threshold
идём по слотам i=1..4 (следующие 60 мин):
    если precip[i] > threshold:
        если !rain_event_active и now - rain_last_notified > 3 ч:
            показать уведомление «Скоро дождь» с текстом
              ru: «Дождь ожидается около HH:MM, интенсивность ~X мм/15 мин»
              en: "Rain expected around HH:MM, ~X mm/15 min"
            rain_last_notified = now; rain_event_active = true
        выход
rain_event_active = false   // дождевого события впереди нет → сброс
```

Анти-спам: одно уведомление на событие (`rain_event_active`) + жёсткий минимум 3 ч между уведомлениями. Для снега (`weather_code` ∈ 71..77, 85, 86) текст «Скоро снег» — по тому же порогу в мм водного эквивалента.

Канал уведомлений: `rain` — «Осадки», важность `IMPORTANCE_DEFAULT`, звук по умолчанию, без вибрации; создаётся лениво при первом показе (и в `Application.onCreate`). Разрешение `POST_NOTIFICATIONS` (Android 13+): просим на главном экране при первом включении тумблера «Уведомления о дожде» (`ActivityCompat` нет → `requestPermissions(new String[]{...}, REQ)`), при отказе — тумблер возвращается в off и показывается строка-объяснение.

Расход: при включённых уведомлениях или виджете — 1 запрос `minutely_15` + 1 запрос `forecast` + 1 `alerts` каждые `refresh_min` минут ≈ 96 циклов/сутки ≈ 300 вызовов Open-Meteo/сутки на город — в пределах лимита.

---

## 5. Структура приложения

### 5.1 Пакеты и классы

```
com.minis.weather
├── App.java                     Application: создаёт каналы уведомлений, регистрирует AlarmManager-тревогу
├── MainActivity.java            экран «Погода» (погода + вкладки/нижняя панель: Погода | Карта | Настройки)
├── MapActivity.java             экран карты (WebView) — либо фрагмент в MainActivity; в 1.0 отдельная Activity
├── SettingsActivity.java        настройки (портирован из SysLine SettingsActivity, M3 на чистом Java)
├── AlertActivity.java           полный текст предупреждения (список + один)
├── CityPickerActivity.java      поиск/добавление города (geocoding)
├── widget/
│   ├── WeatherWidget.java       AppWidgetProvider (порт SysLine Widget.java)
│   └── WidgetRender.java        сборка строки и RemoteViews (вынесено, чтобы тестировать без Android)
├── data/
│   ├── Store.java               SharedPreferences + файловый кэш (единая точка)
│   ├── Http.java                HttpURLConnection-обёртка (GET, таймауты, UA, коды)
│   ├── Json.java                мини-парсер JSON (как в SysLine/SysLine-подобных: рекурсивный спуск)
│   ├── ForecastFetcher.java     Open-Meteo forecast
│   ├── MinutelyFetcher.java     Open-Meteo minutely_15
│   ├── GeoFetcher.java          Open-Meteo geocoding
│   ├── AlertsFetcher.java       ECCC weather-alerts (+ point-in-polygon)
│   ├── CityPageFetcher.java     ECCC citypageweather-realtime
│   ├── AqhiFetcher.java         ECCC aqhi-*
│   ├── RadarIndexFetcher.java   RainViewer index
│   ├── City.java / Cities.java  список избранных, сериализация
│   └── Wmo.java                 коды → строки/иконки
├── location/
│   └── Locator.java             LocationManager: last known → getCurrentLocation (API 30+) → requestSingleUpdate (26–29)
├── theme/
│   ├── Theme.java               выбор пресета, применение, резолв цвета текста
│   ├── Palette.java             пресеты Minis/Graphite/Midnight/OLED/Warm/Cool/Dynamic/Custom (значения — из лончера, см. 8.4)
│   ├── LauncherThemeClient.java ContentResolver → ContentProvider лончера + ContentObserver
│   └── Contrast.java            расчёт цвета текста по яркости фона
├── ui/
│   ├── M3Switch.java, M3Slider.java, SegmentedControl.java, Ui.java, PrefsOverlay.java  (копии из SysLine)
│   ├── HourlyStrip.java         горизонтальная лента часов (LinearLayout внутри HorizontalScrollView)
│   ├── DailyList.java           10 дней
│   ├── DetailsGrid.java         ветер/осадки/давление/УФ/видимость/AQHI
│   └── AlertBanner.java         баннер предупреждения
└── notify/
    ├── RefreshReceiver.java     AlarmManager → обновление + дождь
    ├── BootReceiver.java        BOOT_COMPLETED → переставить тревогу
    └── RainNotifier.java        канал + показ уведомления
```

Никаких сторонних библиотек: JSON парсим своим классом `Json` (в SysLine такой же подход — только `org.json` из Android SDK, он есть в `android.jar`; используем `org.json.JSONObject/JSONArray` — он входит в платформу, лишних зависимостей нет).

### 5.2 Экраны и навигация

```
MainActivity (Погода)
  ├─ [ ⋮ / шестерёнка ] → SettingsActivity
  ├─ [ кнопка «города» в заголовке ] → CityPickerActivity (поиск/добавить; список избранных с удалением)
  ├─ [ баннер предупреждения ] → AlertActivity (полный текст, список при нескольких)
  ├─ [ нижняя панель: Погода | Карта ] → MapActivity (или переключение вкладки)
  └─ [ долгий тап по температуре ] → копирование «−1.5°C» в буфер (мелочь, опционально)
```

**Главный экран (Погода)** — сверху вниз:

1. Заголовок: имя города (`Toronto`), под ним — «Обновлено в HH:MM» (при кэше — «Данные на HH:MM»).
2. Крупно: `−1°` (`textSize 72sp`, `sans-serif-light`), рядом — иконка состояния, под ней `Ощущается −9°`, `Снег` (или `Light Snowshower` из ECCC, если есть).
3. **Баннер предупреждения** (если `Alerts.items.length > 0`): фон по важности (`#E53935`/`#FB8C00`/`#FDD835` с 0.18 alpha), слева значок-треугольник, текст: `СПЕЦИАЛЬНОЕ СООБЩЕНИЕ О ПОГОДЕ · City of Toronto · до 06:38` + шеврон. Тап → `AlertActivity`.
4. Почасовая лента: 24 часа, столбик: час (`14`), иконка, температура; горизонтальный скролл, при наличии осадков — под температурой `%` и капля.
5. 10 дней: строка = `Пт` | иконка | `мин  макс` | полоса-диапазон (min/max за 10 дней) | `%` осадков.
6. Детали (сетка 2×N карточек): Ветер (`27 км/ч WSW, порывы 57`), Осадки (`0 мм / 0%`), Влажность (`63%`), Давление (`1007 гПа`), УФ (`0 из 11`), Видимость (`31 км`), Восход/Закат, AQHI (`2.5 — низкий`) — блок AQHI только если есть данные.
7. «Официально от ECCC» (если `CityPage != null`): `Light Snowshower · Toronto Pearson Int'l Airport · 11:00 UTC` + первый текст прогноза (`forecastGroup.forecasts[0]`).
8. Ошибка сети: жёлтая строка сверху «Нет связи — показаны сохранённые данные» + кнопка «Обновить».

**AlertActivity** — прокручиваемый список карточек предупреждений. Карточка: цветная полоса важности слева, `alert_name_en` (заголовок), `feature_name_en · province`, `Опубликовано: … · Действует до: …`, затем полный `alert_text_en` (с переносами строк как в ответе), внизу — кнопка «Открыть на weather.gc.ca» (ссылка `https://weather.gc.ca/warnings/report_e.html?...` берётся из `citypage.warnings[].url.en`, если есть; иначе `https://weather.gc.ca/warnings/index_e.html`). Свайп/кнопка «Назад» — возврат.

**CityPickerActivity**: поле поиска (EditText с debounce 400 мс), список результатов `name, admin1, country`, тап → добавить в избранные (если уже 5 — тост «Можно не больше 5 городов»), тап по строке избранного → сделать активным, долгий тап → удалить. Отдельная строка сверху: «Моё местоположение» (активирует `cur`, просит разрешение, если нужно).

**SettingsActivity** — секции (все на M3-компонентах из SysLine):

| Секция | Что |
|---|---|
| Города | активный город, список избранных (переход в CityPicker), «Использовать геолокацию» (switch; при включении — запрос `ACCESS_COARSE_LOCATION`) |
| Оформление | сегмент: Авто (как лончер) \| Minis \| Graphite \| Midnight \| OLED \| Warm \| Cool \| Dynamic \| Custom; при Custom — два поля HEX (фон, акцент); строка «Текст: авто по контрасту» (только чтение, серым) |
| Обновление | слайдер «Каждые N мин» (15–120, шаг 15), кнопка «Обновить сейчас» |
| Уведомления | «Сообщать о начале дождя» (switch → запрос `POST_NOTIFICATIONS`), порог мм (слайдер 0.1–1.0, шаг 0.1) |
| Виджет | переход к настройкам виджета (тот же экран, что по двойному тапу — `SettingsActivity` с `EXTRA_WIDGET=true`) |
| О программе | версия, ссылка на исходники (`github.com/agaruppa/minis-weather`), лицензия |

Живой предпросмотр (как в SysLine `PrefsOverlay`): слайдер размера/сдвига виджета перерисовывает превью в настройках, не пишет prefs до отпускания.

### 5.3 Разрешения (манифест)

```xml
<uses-permission android:name="android.permission.INTERNET"/>
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION"/>
<uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED"/>
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"/>
```

`ACCESS_NETWORK_STATE` — чтобы не будить сеть в офлайне (быстрая проверка `ConnectivityManager`). `ACCESS_FINE_LOCATION` не просим. `SCHEDULE_EXACT_ALARM` не просим (используем неточный `setAndAllowWhileIdle`).

### 5.4 Локация (`Locator`)

Порядок:
1. `use_location == false` → активный город из списка.
2. `LocationManager.getLastKnownLocation(NETWORK_PROVIDER)` (без разрешения — пропуск).
3. API ≥ 30: `getCurrentLocation(NETWORK_PROVIDER, CancellationSignal, executor, consumer)`; API 26–29: `requestSingleUpdate(NETWORK_PROVIDER, listener, looper)`.
4. Таймаут 8 с → берём last known; если его нет → откат на активный город из списка + тост «Не удалось определить местоположение».
5. Координаты кэшируем в `last_lat/last_lon`; в сеть уходят округлёнными до 2 знаков (≈1 км) — этого достаточно для погоды и меньше раскрывает точку.

Разрешение: запрос при первом включении `use_location` (и при первом запуске, если список городов пуст). Отказ → приложение работает по ручному городу, `use_location=false`.

---

## 6. Виджет

### 6.1 Порода и геометрия — ровно как SysLine

Берём один-в-один из `sysline/src-restored/proj`:

| Что | SysLine (эталон) | Minis Weather |
|---|---|---|
| `appwidget-provider` | `minWidth=250dp`, `minHeight=56dp`, `updatePeriodMillis=1800000`, `resizeMode=vertical\|horizontal`, `minResizeWidth=180dp`, `minResizeHeight=40dp`, `widgetCategory=home_screen` | **те же значения** |
| Корень | `LinearLayout`, `orientation=horizontal`, `gravity=top`, `layout_width=match_parent`, `layout_height=wrap_content` | то же |
| Отступы | `paddingTop=2dp`, `paddingBottom=2dp`, `paddingStart=8dp`, `paddingEnd=2dp` | **те же** |
| Текст | `TextView`, `textSize=15sp`, `maxLines=2`, `ellipsize=end`, `includeFontPadding=false`, `lineSpacingExtra=1dp`, `fontFamily=sans-serif`, `layout_weight=1` | **то же** (размер меняется настройкой 12–20 sp, по умолчанию 15 sp) |
| Правый край | `TextView id=gear`, `layout_width=24dp`, `layout_height=match_parent` | то же, но роль другая (см. 6.2) |

Никаких карточек, фонов, скруглений, теней: `android:background` не задаём (прозрачный), как в SysLine.

### 6.2 Раскладка строки

```
┌───────────────────────────────────────────────────────┐
│ [⚠]  −1°  Снег  −3/−6  В 27  40%  63%  AQHI 2         │  ← одна строка, ellipsize=end
└───────────────────────────────────────────────────────┘
```

`res/layout/widget_weather.xml` — `LinearLayout` (корень как в SysLine) с тремя детьми:

1. `ImageView id=alert_badge` — **значок предупреждения**, `layout_width=16dp`, `layout_height=16dp`, `layout_marginEnd=4dp`, `layout_gravity=center_vertical`, `scaleType=fitCenter`. Видимость: `View.GONE`, если активных предупреждений нет; `View.VISIBLE` и `setImageViewBitmap(id, bmp)` — если есть.
2. `TextView id=line` — вся строка текста (`layout_weight=1`, параметры из 6.1).
3. `TextView id=gear` — `24dp` справа, пустой, как в SysLine; нужен, чтобы ширина строки и перенос совпадали с SysLine (он «съедает» те же 24dp). На него не вешаем отдельный `PendingIntent` — по решению владельца одиночный тап в любом месте открывает приложение, двойной — настройки.

**Значок предупреждения (важно, RemoteViews):**

- Векторный `VectorDrawable` в `ImageView` через `RemoteViews.setImageViewResource()` на API 26 работает нестабильно у части лончеров (и точно не даёт цвет по важности). Поэтому — **три предрендеренных PNG** в `res/drawable-nodpi/`:
  - `ic_alert_warning.png` — треугольник с восклицательным знаком, `#E53935`, 48×48 px (рисуется 16dp при xxhdpi; кладём 96×96 для запаса);
  - `ic_alert_watch.png` — `#FB8C00`;
  - `ic_alert_statement.png` — `#FDD835`.
- Рисуем их один раз скриптом (генерация в `tools/gen_icons.py`, кладём результат в репозиторий, при сборке ничего не генерируем) — три PNG, 96×96, с лёгкой тёмной обводкой 2px для читаемости на любом фоне.
- В коде: `RemoteViews.setImageViewBitmap(R.id.alert_badge, BitmapFactory.decodeResource(ctx.getResources(), resId))` — надёжнее, чем `setImageViewResource` (не зависит от того, как лончер грузит ресурсы чужого пакета). `Bitmap` масштабируется в `16dp` самим `ImageView`.
- `setViewVisibility(R.id.alert_badge, alerts.isEmpty() ? View.GONE : View.VISIBLE)`.
- Важность берётся максимальная из активных предупреждений (3/2/1 → warning/watch/statement).
- Дополнительно: если предупреждение есть, в начале текста строки ставим символ `⚠ ` (U+26A0 + пробел) — страховка на случай, если лончер проигнорирует `ImageView` (некоторые сторонние лончеры пересобирают RemoteViews). Настройка `w_alert_mark` (вкл по умолчанию) это отключает.

Итого в `RemoteViews` уходит 1 `setImageViewBitmap` + 1 `setViewVisibility` + 1 `setTextViewText` + `setOnClickPendingIntent` — минимум.

### 6.3 Поля и настройки виджета

Строка собирается из включённых полей в фиксированном порядке, разделитель — два пробела:

| № | Ключ prefs | Поле | Пример | По умолч. |
|---|---|---|---|---|
| 1 | `w_temp` | температура | `−1°` | **вкл** |
| 2 | `w_feels` | ощущается | `ощ. −9°` / `feels −9°` | выкл |
| 3 | `w_cond` | условия (Wmo, короткая форма) | `Снег` | **вкл** |
| 4 | `w_minmax` | макс/мин дня | `−3/−6` | **вкл** |
| 5 | `w_wind` | ветер + порыв | `В 27` (или `В 27 п.57`) | выкл |
| 6 | `w_precip` | вероятность осадков | `40%` | выкл |
| 7 | `w_hum` | влажность | `63%` | выкл |
| 8 | `w_aqhi` | AQHI | `AQHI 2` | выкл |
| 9 | `w_alert` | предупреждение (значок + слово) | значок + `Предупреждение` | **вкл** (значок рисуется всегда, когда предупреждение есть, независимо от этой настройки; настройка добавляет слово) |

Оформление (как в SysLine, те же слайдеры/сегменты):

| Ключ | Тип | Диапазон | По умолч. |
|---|---|---|---|
| `w_font` | String | `sans` \| `sans_condensed` \| `sans_medium` \| `sans_light` \| `serif` \| `mono` | `sans` |
| `w_size` | int (sp) | 12–20 | 15 |
| `w_shift` | int (dp) | −24…+24 | 0 |
| `w_align` | String | `left` \| `center` \| `right` | `left` |
| `w_refresh` | int (мин) | 15/30/60/120 | 30 |
| `w_color_mode` | String | `auto` (как лончер) \| `light` \| `dark` | `auto` |
| `w_alert_mark` | boolean | символ ⚠ в тексте | true |
| `w_id` | int | id экземпляра виджета | — |

Цвет текста виджета: `auto` → из темы лончера (ContentProvider, п. 8.2), при недоступности — по системной тёмной/светлой теме; `light`/`dark` — принудительно. `setTextColor(id, color)` в `RemoteViews` работает на API 26+ без ограничений.

### 6.4 Тапы (как в SysLine)

`Widget.java` — прямой порт `sysline/Widget.java`:

- `onUpdate` → `updateAll(ctx)`.
- `onReceive`: действия `APPWIDGET_UPDATE`, `com.minis.weather.REFRESH`, `com.minis.weather.TAP`.
- `TAP` (одиночный тап): открыть `MainActivity` через `PendingIntent.getActivity(...)` **непосредственно** (как SysLine открывает приложение — без задержки).
- Двойной тап: `TAP` приходит дважды в пределах `DOUBLE_TAP_MS = 400` → второй раз открываем `SettingsActivity` с `EXTRA_WIDGET=true` (в SysLine так же: `onTap` считает `lastTap`). Поскольку `PendingIntent` на `TAP` — `getBroadcast`, одиночный тап в SysLine реализован так: `onTap` при первом нажатии запускает `PendingIntent` открытия приложения, при втором — гасит и открывает настройки. Проверенный код SysLine:
  ```java
  if (now - lastTap < DOUBLE_TAP_MS) { lastTap = 0; openSettings(ctx); }
  else { lastTap = now; openApp(ctx); }
  ```
  Ограничение: при `openApp` приложение уже стартует, и второй тап приведёт к `SettingsActivity` поверх. Это ровно поведение SysLine — сохраняем (владелец подтвердил «как в SysLine»).
- Клик по `R.id.root` и по `R.id.line` — оба на `TAP` (`setOnClickPendingIntent`).

### 6.5 Обновление и кэш

1. `AlarmManager.setAndAllowWhileIdle(RTC, now + w_refresh*60_000, piRefresh)` — `PendingIntent.getBroadcast(..., FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE)`.
2. `RefreshReceiver.onReceive` → `goAsync()` → `ExecutorService`: `ForecastFetcher` + `AlertsFetcher` (+ `MinutelyFetcher` если включены уведомления, + `AqhiFetcher` если включён `w_aqhi`) → `Store` пишет кэш → `WeatherWidget.updateAll(ctx)` → `PendingResult.finish()`.
3. Сеть недоступна → `Store` отдаёт кэш, виджет рисуется по кэшу; в `RemoteViews` ничего не меняем кроме текста.
4. Смена настроек виджета (или темы лончера через `ContentObserver`) → `updateAll(ctx)` немедленно + переставить тревогу.
5. `onEnabled` — поставить тревогу; `onDisabled` — снять тревогу и, если `rain_alerts==false`, снять `RefreshReceiver`-тревогу совсем.
6. `BOOT_COMPLETED` → переставить тревогу (если виджет есть или включены уведомления).

`updatePeriodMillis=1800000` в `widget_info` оставляем как страховку от системного обновления (30 мин), но основной ритм — AlarmManager.

---

## 7. Карта: WebView + локальный Leaflet

### 7.1 Ассеты в APK

`assets/leaflet/` — копия `leaflet.zip` v1.9.4 (проверено: `https://unpkg.com/leaflet@1.9.4/dist/leaflet.js` → 200; `https://github.com/Leaflet/Leaflet/releases/download/v1.9.4/leaflet.zip` → 302 на CDN):

```
assets/leaflet/leaflet.js          (~145 КБ)
assets/leaflet/leaflet.css
assets/leaflet/images/marker-icon.png, marker-icon-2x.png, marker-shadow.png, layers.png
assets/map/index.html              наша страница
assets/map/map.css
assets/map/map.js
```

Всё грузится с `file:///android_asset/map/index.html` — интернет нужен только для тайлов. Никаких CDN.

### 7.2 HTML/JS-контракт

`index.html` подключает `../leaflet/leaflet.js|css`, создаёт `#map`, `#controls`, `#status`. `map.js` ждёт вызовов из Java через `evaluateJavascript`:

| Вызов Java → JS | Параметры | Что делает JS |
|---|---|---|
| `MW.setCity(lat, lon, name)` | числа, строка | `map.setView([lat,lon], 9)` (или `fitBounds` если передан bbox), ставит/двигает маркер с подписью `name` |
| `MW.setAlerts(json)` | JSON-массив `[{level, type, title, text, ring:[[lat,lon],…]}]` | рисует `L.polygon(ring, {color, weight:2, fillOpacity:0.15})` для каждого, клик по полигону → `window.MW.onAlertClick(i)`; обновляет список в `#controls` |
| `MW.setRadar(json)` | `{"host":"https://tilecache.rainviewer.com","frames":[{"path":"/v2/radar/…","time":1798195800},…],"mode":"rainviewer"}` | создаёт/пересоздаёт слой радара: для каждого кадра `L.tileLayer(host+path+'/256/{z}/{x}/{y}/2/1_1.png', {opacity:0.7, zIndex:5})`, держит массив слоёв, показывает один, анимация — `setInterval` 500 мс по кругу |
| `MW.play()` / `MW.pause()` / `MW.frame(i)` | — | управление анимацией |
| `MW.setTheme(bg, accent, textColor)` | hex | перекрашивает `#controls`, подписи (тёмная/светлая подложка) |
| `MW.setRadarFallback(mode)` | `"geomet"` \| `"none"` | если RainViewer недоступен: один `L.tileLayer.wms`-подобный слой через `L.tileLayer('https://geo.weather.gc.ca/geomet?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap&LAYERS=RADAR_1KM_RRAI&STYLES=&FORMAT=image/png&TRANSPARENT=true&CRS=EPSG:3857&BBOX={bbox-epsg-3857}&WIDTH=256&HEIGHT=256', {tms:false})`; `"none"` — без радара, статус «Радар недоступен» |

Обратные вызовы JS → Java (через `@JavascriptInterface`-мост `MWBridge`):

| Метод моста | Когда |
|---|---|
| `onReady()` | страница загрузилась → Java шлёт `setTheme`, `setCity`, `setAlerts`, `setRadar` |
| `onAlertClick(i)` | тап по полигону предупреждения → Java открывает `AlertActivity` с индексом |
| `onTileError(count)` | >20 ошибок тайлов → Java показывает статус «Нет сети — карта без подложки» |
| `onNeedRadar()` | JS просит обновить радар (кнопка «Обновить» на карте) |

Мост: `webView.addJavascriptInterface(new MWBridge(this), "MWAndroid")`, `WebSettings.setJavaScriptEnabled(true)`, `setAllowFileAccess(true)`, `setDomStorageEnabled(false)`, `setCacheMode(LOAD_DEFAULT)`, `setMediaPlaybackRequiresUserGesture(false)`. Никаких `setAllowUniversalAccessFromFileURLs` (тайлы грузятся по https из JS — CORS не нужен для `<img>`/tile-запросов Leaflet; проверено поведением Leaflet: тайлы — обычные `img`, CORS не требуется). `WebView` — единственный тяжёлый компонент; в манифесте `android:usesCleartextTraffic="false"`.

### 7.3 Тайлы и кэш

- Базовая подложка: `https://tile.openstreetmap.org/{z}/{x}/{y}.png`, `attribution: '© OpenStreetMap'`, `maxZoom: 19`.
- `User-Agent`: WebView отдаёт свой; чтобы соответствовать OSM-политике, ставим `WebSettings.setUserAgentString("MinisWeather/1.0 (Android; com.minis.weather)")`.
- Дисковый кэш: собственный `WebView`-кэш (по умолчанию в `app_webview/`) + `setCacheMode(LOAD_DEFAULT)`; отдельная LRU-чистка не пишется в 1.0 (см. 12, риск R7). Ограничение объёма — стандартный кэш WebView (по умолчанию доля диска).
- Оффлайн: `onReceivedError` для основного кадра → показать `assets/map/offline.html`? Нет: основной кадр локальный, поэтому просто остаётся карта с серым фоном и меткой города; статус-плашка «Нет сети: подложка и радар недоступны».
- Кнопки на экране карты (нативные, не в WebView): «⟳ Радар» (перезапросить индекс), «▶/⏸» (play/pause анимации), выбор города (тот же, что активен в приложении). Кнопки нативные — надёжнее, чем HTML-контролы под тапами.

### 7.4 Обновление радара

1. При открытии `MapActivity`: `RadarIndexFetcher` → `radar.json` (кэш 10 мин) → `MW.setRadar(...)`.
2. Каждые 5 мин, пока активность на переднем плане (`Handler.postDelayed`, снимается в `onPause`): перезапрос индекса, если `generated` изменился — `MW.setRadar` заново (JS пересоздаёт слои, сохраняя текущий индекс кадра).
3. При смене города — `MW.setCity`, радар остаётся (он глобальный).
4. Ошибка индекса → `MW.setRadarFallback("geomet")`; ошибка и GeoMet → `MW.setRadarFallback("none")`.
5. Анимация: 13 кадров × 500 мс ≈ 6.5 с цикла, кнопка play/pause; при `onPause` — `MW.pause()`.

### 7.5 Предупреждения на карте

Полигоны из `weather-alerts` (`geometry` — `Polygon`/`MultiPolygon`) передаются как есть, в WGS84. Цвет и толщина — по важности (та же таблица 3.4). Клик → `onAlertClick(i)` → `AlertActivity`. Если полигонов нет (предупреждение пришло только через `citypage.warnings`), рисуем круг радиусом 25 км вокруг города цветом важности.

---

## 8. Цветовая система погоды и протокол с лончером

### 8.1 Пресеты в погоде

`ThemeManager.java` + `res/values/colors.xml`: те же 8 пресетов, что в лончере (`minis`, `graphite`, `midnight`, `oled`, `warm`, `cool`, `dynamic`, `custom`) — но в погоде «dynamic» = «как лончер» (значения приходят из провайдера), а не Material You напрямую.

Настройка `theme_mode` (3 значения):

| Значение | Поведение |
|---|---|
| `auto` (**по умолчанию**) | Прочитать тему лончера через ContentProvider (8.2). Недоступно → системная тёмная/светлая (`Configuration.UI_MODE_NIGHT_MASK`) + пресет Minis |
| `preset` | Взять пресет по id из `theme_preset`; фон/акцент/текст считаются локально по тем же формулам, что в лончере (`paletteFromColors`: `ink = 0xFFEDEAF2` на тёмном, `0xFF14121A` на светлом) |
| `custom` | Свои `theme_bg` и `theme_accent` (`#RRGGBB`) + текст по контрасту |

Пресеты (background / accent, значения из `AppPalettes` лончера — исполнитель копирует точные hex из `AppColorScheme.kt`, строки 249–420; в документе они не дублируются, чтобы не разъехались).

**Цвет текста в погоде — только автоматический по контрасту** (решение владельца): `TextColors.on(background)`:

```java
double L = relativeLuminance(bg);            // WCAG, sRGB→linear
double contrastWhite = 1.05 / (L + 0.05);
double contrastDark  = (L + 0.05) / 0.05;    // против #14121A, L≈0.005
return contrastWhite >= contrastDark ? 0xFFFFFFFF : 0xFF14121A;
```
Три уровня: `text` (100 %), `textDim` (78 % альфы), `textFaint` (55 %) — как `onSurface` / `onSurfaceVariant` в лончере. При теме из провайдера берём `textColor` оттуда (лончер уже посчитал), но если контраст `textColor` к нашему фону < 3.0 — пересчитываем локально (страховка).

### 8.2 Протокол с лончером (ContentProvider)

| Что | Значение |
|---|---|
| Authority | `io.github.agaruppa.minislauncher.theme` |
| URI | `content://io.github.agaruppa.minislauncher.theme/v1/theme` |
| Метод | только `query()`; `insert/update/delete` бросают `UnsupportedOperationException`, `getType` → `vnd.android.cursor.item/v1.theme` |
| Доступ | `android:exported="true"`, `android:readPermission` **не задаётся** (данные — цвета, не секреты; signature-permission не сработает, ключи подписи у приложений разные). Запись невозможна: только `query` |
| Форма ответа | одна строка `MatrixCursor`, колонки ниже |
| Уведомления | провайдер вызывает `getContext().getContentResolver().notifyChange(URI, null)` при изменении любого из ключей темы |

Колонки (все `String`, кроме `dark`/`updatedAt`):

| Колонка | Пример | Смысл |
|---|---|---|
| `preset` | `graphite` | id пресета (`minis`…`custom`) |
| `dark` | `1` | полярность (0/1) |
| `background` | `#FF101418` | `#AARRGGBB` |
| `surface` | `#FF171C21` | |
| `surfaceVariant` | `#FF1E242B` | |
| `primary` | `#FF9FD4FF` | акцент |
| `onPrimary` | `#FF00344F` | |
| `cardContainer` | `#FF1A2027` | |
| `textColor` | `#FFE6E0E9` | **эффективный цвет текста** (после `text_color`) |
| `textColorMode` | `auto` | `auto\|light\|dark\|custom` |
| `updatedAt` | `1798197000000` | millis, для отладки/кэша |

Клиент (погода) — `LauncherThemeClient.java`:

1. `ContentResolver.query(URI, null, null, null, null)` в `ExecutorService`, таймаут не контролируется — оборачиваем в `Future.get(1500 ms)`, при таймауте/исключении/пустом курсоре → откат (8.1).
2. Ответ кэшируется в `SharedPreferences("weather_prefs")` в ключ `launcher_theme` (одна строка `k=v;k=v;…`, разбор тривиальный) + `launcher_theme_at` (millis). Кэш живёт 12 часов; при недоступности провайдера используем кэш (даже протухший), затем откат.
3. `ContentObserver` на URI регистрируется в `WeatherApp.onCreate()` (`registerContentObserver(URI, true, observer)`) — при `onChange` инвалидируем кэш, перекрашиваем открытые экраны и вызываем `WeatherWidget.updateAll(ctx)`.
4. При недоступности провайдера **и** отсутствии кэша: системная полярность + пресет Minis (`#0F1115` фон, `#8AB4F8` акцент — взять точные значения Minis из лончера).

Откат в лончере не нужен: провайдер только читает prefs и ничего не пишет.

---

## 9. Правки лончера (Minis Launcher, Kotlin/Compose, Gradle)

Репозиторий на Mac: `~/projects/ol-rename`, remote `minis` → `agaruppa/minis-launcher` (проверено `git remote -v`; `origin` — апстрим openlauncher с токеном, пушить туда нельзя). HEAD на момент проектирования: `b16687d`, version 1.0.23. Правки — отдельной веткой `feat/theme-text-color-and-export`.

### 9.1 Цвет текста — минимальный набор

**Рекомендуемое решение (одно поле, одна точка применения):**

1. `ui/theme/TextColorChoice.kt` (новый файл, ~40 строк):
   ```kotlin
   enum class TextColorChoice(val id: String) { AUTO("auto"), LIGHT("light"), DARK("dark"), CUSTOM("custom") }
   ```
   + `TextColorChoice.fromId(raw)`, `fun normalize(raw: String?): String?` — принимает `auto|light|dark` или `#RRGGBB` (через существующий `parseHexColor` → `toHex()`), иначе `null`. Хранение: `auto|light|dark|<hex>`. Отдельного enum-значения `custom` в хранимом виде нет: `custom` = любой hex.
2. `PrefsRepository.kt`:
   - `val TEXT_COLOR = stringPreferencesKey("text_color")` в `companion object Keys` (рядом с `PALETTE_OVERRIDES`, строка ~283);
   - добавить `TEXT_COLOR` в список ключей темы (тот, что на строках ~410–415: `COLOR_SCHEME, COLOR_SCHEME_DARK, PALETTE_OVERRIDES, CUSTOM_COLOR_SCHEME, …`) — от него зависит пересборка состояния;
   - `suspend fun setTextColor(raw: String)`: `TextColorChoice.normalize(raw)?.let { dataStore.edit { p -> p[TEXT_COLOR] = it } }`;
   - в data-классе состояния темы (там, где `paletteOverrides = PaletteOverrides.parse(p[PALETTE_OVERRIDES]).serialize()`, строка ~563) добавить `textColor = p[TEXT_COLOR] ?: "auto"`.
3. `AppColorScheme.kt`:
   - `fun AppPalette.withTextColor(choice: String?): AppPalette` — `auto` → `this`; `light` → `Color(0xFFF3F1F6)`; `dark` → `Color(0xFF14121A)`; hex → `parseHexColor`; результат: `copy(onSurface = ink, onBackground = ink, onSurfaceVariant = ink.copy(alpha = 0.78f))`. `outline` и `surfaceContainer*` в `toColorScheme()` уже выводятся из `onSurfaceVariant` (строки 132/160), так что правка одна;
   - в `paletteFor(...)` добавить параметр `textColor: String? = null` и последним шагом `.applyOverrides(overrides).withTextColor(textColor)`. Дефолт `null` = `auto` → существующие вызовы компилируются без изменений;
   - в `Theme.kt` (единственное место, где `paletteFor` вызывается с prefs) передать `textColor` из состояния.
4. `ui/settings/ColorsSettings.kt` — новая секция «Текст» под существующей `SchemeTuning`:
   - `SegmentedControl` из 4 сегментов: Авто / Светлый / Тёмный / Свой (строки `text_color_auto|light|dark|custom`);
   - при «Свой» — та же `OverrideColorRow`/пикер, что уже используется для слотов (переиспользовать готовый composable, не писать новый);
   - подпись-пояснение: «Авто подбирает цвет по контрасту с фоном».
5. `data/backup/BackupSetting.kt` — одна строка в `all`:
   ```kotlin
   Choice(PrefsRepository.TEXT_COLOR) { value -> TextColorChoice.normalize(value) },
   ```
   `exportSettings`/`planRestore` уже обходят `all` через `when (spec)`, поэтому больше ничего не правится. Старые бэкапы без ключа → значение не восстанавливается (остаётся текущее), это безопасно.
6. Миграция prefs **не нужна**: ключа раньше не было, дефолт `auto` = текущее поведение.

**Запасное решение** (если владелец захочет цвет текста отдельно для каждого пресета): добавить `OverrideSlot.TEXT("text")` в `PaletteOverrides` — тогда значение хранится в существующем `palette_overrides` (`graphite.d.text=#RRGGBB`), UI получает готовую строку в списке слотов, бэкап уже покрыт. Минус: настройка привязана к пресету и полярности, при смене схемы цвет текста «теряется» — поэтому не рекомендуется.

### 9.2 ContentProvider

Новый файл `theme/ThemeExportProvider.kt` (~90 строк) в `io.github.agaruppa.minislauncher.theme`:

- `onCreate()`: `repo = PrefsRepository(context)` (публичный конструктор `PrefsRepository(context)` уже есть), `scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)`; запускает сбор `repo.themeSignature` (новый `Flow<String>` в репозитории: `dataStore.data.map { p -> listOf(THEME_MODE, COLOR_SCHEME, COLOR_SCHEME_DARK, PALETTE_OVERRIDES, CUSTOM_COLOR_SCHEME, TEXT_COLOR).joinToString("|") { k -> p[k].toString() } }.distinctUntilChanged()`) → `context.contentResolver.notifyChange(URI, null)`.
- `query(uri, projection, selection, selectionArgs, sortOrder)`: `runBlocking { repo.readThemeSnapshot() }` (новая suspend-функция, возвращает готовый `ThemeSnapshot` с уже разрешённым `AppPalette`), затем `MatrixCursor(COLUMNS).apply { addRow(arrayOf(...)) }`.
- Разрешение палитры: `resolveColorScheme(themeMode, dayPreset, nightPreset, systemDark)` (функция уже есть, строка ~573), затем `paletteFor(preset, custom, dark, dynamic = if (SDK>=31) dynamicDarkColorScheme/dynamicLightColorScheme(context) else null, overrides = paletteOverrides.forPreset(preset.id, dark)).withTextColor(textColor)`. `dynamicDarkColorScheme(context)` — не `@Composable`, вызывается из обычного кода (так уже сделано в `rememberDynamicPalette`).
- `getType`, `insert/update/delete` → `UnsupportedOperationException`; `shutdown()` → `scope.cancel()`.
- Манифест (`app/src/main/AndroidManifest.xml`), внутри `<application>`:
  ```xml
  <provider
      android:name=".theme.ThemeExportProvider"
      android:authorities="io.github.agaruppa.minislauncher.theme"
      android:exported="true"
      android:enabled="true" />
  ```
  Разрешений не добавляем; новых permissions в манифест не нужно.

### 9.3 Риски правок лончера

| Риск | Митигация |
|---|---|
| `withTextColor` меняет `onSurface`/`onBackground` → контраст иконок/текста в лончере падает при выборе неподходящего цвета | `auto` по умолчанию; в UI предупреждение при контрасте < 3.0 (`contrastRatio` уже есть); лончер не даёт сохранить цвет с контрастом < 1.5 (мягкая проверка в `setTextColor`) |
| Провайдер в том же процессе, что и лончер; блокирующий `runBlocking` в `query` | `query` вызывается на binder-потоке; чтение DataStore — миллисекунды; клиент имеет таймаут 1.5 с |
| `dynamicDarkColorScheme` требует API 31 | проверка `Build.VERSION.SDK_INT >= S` (как в `rememberDynamicPalette`) |
| Hilt: провайдер создаётся системой без инъекции | используем публичный конструктор `PrefsRepository(context)`, Hilt не нужен |
| Публичный exported-провайдер | только `query`, только цвета; никаких ключей/токенов; запись невозможна |
| Поломка бэкапа | `Choice` c `normalize`, возвращающим `null` для мусора — уже штатное поведение |

Проверка после правок: `./gradlew :app:assembleDebug`, `./gradlew :app:testDebugUnitTest` (юнит-тесты `PaletteOverrides`/`BackupSetting` уже есть — добавить кейсы на `TextColorChoice.normalize`), затем `adb shell content query --uri content://io.github.agaruppa.minislauncher.theme/v1/theme` — **только по разрешению владельца** (это команда на устройство; без разрешения проверяем на эмуляторе/юнит-тестом).

---

## 10. Сборка, подпись, установка, выпуск

### 10.1 Что реально есть в окружении (проверено командами, 2026-12-25)

| Факт | Проверка | Вывод |
|---|---|---|
| `build-tools` в песочнице: **36.0.0** (не 35.0.0) | `ls /opt/android-sdk/build-tools/` | `build.sh` берёт последнюю версию сам (`ls -d "$SDK"/build-tools/* \| sort -V \| tail -1`) — правки не нужны |
| `/opt/android-sdk/platforms/` **отсутствует**, `android.jar` в системе не найден | `ls /opt/android-sdk/platforms/`, `find / -name android.jar` | **блокер сборки**: нужно скачать платформу (10.2) |
| JDK: 11 и 17 работают, **21 падает** | `for j in /usr/lib/jvm/*/bin/java; do $j -version; done` → `Failed to mark memory page as executable` | собирать на **JDK 17** (`JAVA_HOME=/usr/lib/jvm/java-17-openjdk`), как и рекомендует `fdroid-repo` |
| VPS: `java 21`, **Android SDK нет вообще** (нет `/opt/android-sdk`, нет `/root/sysline-build`) | `ssh vps 'ls /opt/android-sdk …'` | **собирать не на VPS**, а в песочнице Minis; «build.sh на VPS» из задания — устарело, результат одинаков, а SDK есть только в песочнице |
| `platform-35_r01.zip` доступен | `curl -sI https://dl.google.com/android/repository/platform-35_r01.zip` → `200`, 64 281 654 байт | источник `android.jar` (API 35) |
| `platform-34_r03.zip` и `platform-34_r02.zip` — 404; `platform-34-ext7_r03.zip` — 200 | `curl -sI` | берём API 35 как `-I` для aapt2, а `minSdk 26 / targetSdk 34` задаются флагами `--min-sdk-version`/`--target-sdk-version`, как в SysLine |

### 10.2 Подготовка окружения сборки (однократно)

```sh
mkdir -p /opt/android-sdk/platforms
curl -L -o /tmp/platform-35.zip https://dl.google.com/android/repository/platform-35_r01.zip
unzip -q /tmp/platform-35.zip -d /tmp/pf && mv /tmp/pf/android-* /opt/android-sdk/platforms/android-35
ls /opt/android-sdk/platforms/android-35/android.jar   # проверка
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk; export PATH=$JAVA_HOME/bin:$PATH
```

`build.sh` из SysLine уже умеет: `SDK=/opt/android-sdk`, автопоиск `build-tools`, автопоиск `platforms/android-*/android.jar`, `aapt2 compile/link`, `javac -source 8 -target 8 -bootclasspath android.jar`, `d8 --min-api 26`, `zipalign -p 4`, `apksigner` (v1+v2+v3). Копируем почти без изменений: `NAME=minisweather-$VERSION_NAME.apk`, `VERSION_CODE=1`, `VERSION_NAME=1.0`, `KS_ALIAS=minisweather`, пароль — из файла/переменной (см. 10.3).

### 10.3 Ключ подписи (новый, НЕ sysline)

1. `keytool -genkeypair -v -keystore /var/minis/shared/projects/signing/minisweather.p12 -storetype PKCS12 -alias minisweather -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Minis Weather, O=agaruppa, C=CA"` (JDK 17).
2. Пароль генерируется случайно (`openssl rand -base64 24`), **не печатается в чат**, кладётся в `/var/minis/shared/projects/signing/minisweather.keypass` (mode 600). Владелец заводит env-переменную **`MINISWEATHER`** в формате `env-keys.sh` (app/keystore/alias/store_password/cert_sha256…), чтобы дальше работать штатным `env-keys.sh get minisweather store_password`. Это **единственный шаг, требующий действия владельца** (ключи/доступы).
3. Бэкап keystore — по образцу `signing/README.md` (cold backup); в `README.md` подписей добавить строку про `minisweather.p12`.
4. Проверка: `apksigner verify --verbose --print-certs MinisWeather-1.0.apk`; `aapt2 dump badging MinisWeather-1.0.apk` → `package: name='com.minis.weather' versionCode='1' versionName='1.0' sdkVersion:'26' targetSdkVersion:'34'`.

### 10.4 Установка

Только по прямой команде владельца в текущем сообщении. До неё APK лежит в `/var/minis/shared/projects/weather/out/` и проверяется без устройства (`apksigner verify`, `aapt2 dump badging`). Никаких `am start`, тапов, скриншотов.

### 10.5 Выпуск

**GitHub** — новый репозиторий `agaruppa/minis-weather` (public, GPL-3.0-only, как SysLine):
- структура: `build.sh`, `AndroidManifest.xml`, `src/`, `res/`, `assets/`, `tools/gen_icons.py`, `tools/fixtures/`, `README.md`, `LICENSE`, `docs/DESIGN.md` (копия этого файла);
- ветка `main`, тег `v1.0.0`, GitHub Release `v1.0.0` с ассетом `minisweather-1.0.apk` (имя под `Binaries:` в F-Droid-метаданных: `.../releases/download/v%v/minisweather-%v.apk`);
- remote/токен: проверить `gh auth status`; если токена нет — попросить владельца создать пустой репозиторий и запушить (в задании — «новый репозиторий», доступы не расширяю).

**F-Droid (свой репозиторий)** — по `/var/minis/skills/fdroid-repo/SKILL.md`, каталог `/var/minis/shared/mynews/fdroid`:

1. `metadata/com.minis.weather.yml`:
   ```yaml
   Categories: [Weather]
   License: GPL-3.0-only
   AuthorName: agaruppa
   AuthorEmail: agaruppa@users.noreply.github.com
   SourceCode: https://github.com/agaruppa/minis-weather
   IssueTracker: https://github.com/agaruppa/minis-weather/issues
   AutoName: Minis Weather
   Summary: Погода, предупреждения ECCC и радар в виджете
   Description: |-
     ...
   RepoType: git
   Repo: https://github.com/agaruppa/minis-weather.git
   Binaries: https://github.com/agaruppa/minis-weather/releases/download/v%v/minisweather-%v.apk
   Builds:
     - versionName: 1.0.0
       versionCode: 1
       commit: <full sha тега v1.0.0>
   AutoUpdateMode: Version
   UpdateCheckMode: Tags ^v[0-9]+\.[0-9]+\.[0-9]+$
   CurrentVersion: 1.0.0
   CurrentVersionCode: 1
   ```
2. `cp MinisWeather-1.0.apk /var/minis/shared/mynews/fdroid/repo/`
3. `export PATH=/usr/lib/jvm/java-17-openjdk/bin:/opt/android-sdk/build-tools/36.0.0:$PATH; export JAVA_HOME=/usr/lib/jvm/java-17-openjdk` (JDK 17 обязателен — на 21 `fdroid update` падает; `apksigner` 36.0.0 обязателен, иначе v2/v3-подпись читается неверно)
4. `fdroid update && sh publish.sh`
5. Проверка: `curl -s https://agaruppa.github.io/fdroid/repo/index-v1.json | python3 -c "import json,sys; d=json.load(sys.stdin); print('com.minis.weather' in d['packages'])"` → `True`; добавить строку в таблицу «Apps in this repository» в `README.md` сайта.
6. В `KEY-BACKUP.md` — упомянуть новый ключ приложения.

**Minis Launcher** (правки п. 9) выпускается как обычно: `./gradlew :app:assembleRelease` на Mac → тег → GitHub Release → `fdroid update` с новым APK лончера тем же `publish.sh`. Версия 1.0.23 → 1.0.24.

---

## 11. Разбивка работ для исполнителя

Порядок и параллельность (A = приложение, B = лончер):

| # | Задача | Зависит от | Параллельно |
|---|---|---|---|
| T0 | Окружение: скачать `platform-35_r01.zip`, распаковать `android.jar`, проверить `aapt2`/`d8`/`apksigner` на JDK 17; сгенерировать `minisweather.p12` (пароль — владельцу) | — | с B1 |
| B1 | Лончер: `TextColorChoice.kt`, ключ `TEXT_COLOR` в `PrefsRepository` (+ список ключей темы, сеттер), `AppPalette.withTextColor`, параметр `textColor` в `paletteFor`, проброс в `Theme.kt`, `Choice` в `BackupSetting.all` | — | с A1–A3 |
| B2 | Лончер: `ColorsSettings.kt` — секция «Текст» (SegmentedControl 4 сегмента + пикер), строки в `values/strings.xml` и `values-ru/strings.xml` | B1 | с A4 |
| B3 | Лончер: `ThemeExportProvider.kt` + `themeSignature` + `readThemeSnapshot()` + запись в манифест | B1 | с A4 |
| B4 | Лончер: `./gradlew :app:assembleDebug :app:testDebugUnitTest`; проверка провайдера без устройства (юнит-тест на снапшот) | B2, B3 | — |
| A1 | Каркас: `AndroidManifest.xml`, `build.sh` (копия SysLine), `res/values`, `res/values-ru`, иконка, `tools/gen_icons.py` (3 PNG предупреждений), `res/xml/widget_info.xml`, `res/layout/widget_weather.xml` | T0 | с B1 |
| A2 | Сеть и модель: `net/Http.java`, `net/OpenMeteo.java`, `net/EcccAlerts.java`, `net/EcccCityPage.java`, `net/Aqhi.java`, `net/RadarIndex.java`, `model/*`, `Wmo.java` | A1 | с B1 |
| A3 | Хранилище: `Store.java` (prefs + файловый кэш JSON, TTL), `Fmt.java` (единицы/локализация) | A2 | — |
| A4 | Тема: `ThemeManager.java`, `LauncherThemeClient.java` (query + ContentObserver + кэш + откат), палитры 8 пресетов | A3 | с B2/B3 |
| A5 | UI приложения: `MainActivity` (Погода / Карта / Настройки), `WeatherView.java` (шапка, почасовой график на Canvas, 10 дней, детали), `AlertActivity.java` | A3, A4 | — |
| A6 | Виджет: `Widget.java` (порт SysLine: `onTap` с двойным тапом, `scheduleSoon`, `RemoteViews`), `WidgetConfigActivity.java` (M3-настройки из SysLine: `M3Slider`/`M3Switch`/`SegmentedControl`/`Ui`/`PrefsOverlay`) | A3, A4 | с A5 |
| A7 | Обновление и уведомления: `RefreshReceiver.java`, `Schedule.java` (AlarmManager, интервалы, boot), `RainAlert.java` (minutely_15, анти-спам, канал, `POST_NOTIFICATIONS`) | A3 | с A6 |
| A8 | Карта: `MapActivity.java` (WebView + `MWBridge`), `assets/map/{index.html,map.css,map.js}`, `assets/leaflet/*` (1.9.4), `RadarIndexFetcher` | A4 | с A6/A7 |
| A9 | Строки ru/en, полировка, `README.md`, `LICENSE` | A5–A8 | — |
| A10 | Сборка, подпись, `apksigner verify`, `aapt2 dump badging`, GitHub-релиз, F-Droid-метаданные, `fdroid update && publish.sh` | T0, A9 | — |
| A11 | Установка на телефон — **только по команде владельца** | A10 | — |

Критический путь: T0 → A1 → A2 → A3 → A4 → (A6/A7/A8) → A9 → A10.

### 11.1 Что тестировать (без устройства, в песочнице)

- `tools/SelfTest.java` (в APK не входит; `javac` + `java` на JDK 17): парсинг сохранённых фикстур в `tools/fixtures/` — ответы Open-Meteo forecast, `minutely_15`, `weather-alerts` с активным предупреждением, `citypageweather-realtime`, `aqhi-observations-realtime`, `weather-maps.json` RainViewer.
- `RainAlert`: табличный тест на последовательностях `precipitation` (сухо→дождь, дождь→сухо, ложные срабатывания, порог 0.1/0.2).
- `TextColors`: контраст на 8 фонах × 2 полярности (проверить, что выбранный текст ≥ 4.5:1).
- `Wmo`: все 28 кодов → строка ru/en и имя иконки (нет «дыр»).
- `aapt2 dump badging` + `apksigner verify` — обязательно до релиза.
- Проверка, что `values-ru` содержит все ключи `values`: `aapt2 dump resources` или сравнение ключей `rg -o 'name="[^"]+"' res/values/strings.xml`.

---

## 12. Риски и ограничения

| # | Риск | Влияние | Митигация |
|---|---|---|---|
| R1 | **Нет `android.jar` в песочнице**, на VPS SDK нет вообще | сборка не запускается | T0: скачать `platform-35_r01.zip` (проверено 200). Если качать 64 МБ нельзя — блокер, эскалация |
| R2 | JDK 21 в песочнице не работает | `javac`/`keytool` падают | JDK 17 (проверено) |
| R3 | `weather-alerts` по bbox может вернуть предупреждение чужой зоны | лишний баннер | проверка точки по `geometry` (`pointInPolygon`); нет геометрии — принимать по bbox |
| R4 | `citypageweather-realtime` может не иметь `warnings` для города | нет официального текста | основной источник текста — `weather-alerts.alert_text_en/fr`, `citypage.warnings` — дополнительный |
| R5 | RainViewer: `nowcast` пуст (проверено), бесплатный тариф может ограничить | нет прогноза радара вперёд | анимация только по прошлым кадрам (13 шт., ~2 ч); при недоступности — GeoMet WMS (проверено 200) или без радара |
| R6 | OSM-тайлы: политика требует валидный UA и умеренный объём | бан IP | UA `MinisWeather/1.0 (Android; com.minis.weather)`, без массовых загрузок; в 1.0 без оффлайн-кэша тайлов |
| R7 | WebView-кэш растёт | место на диске | `WebView.clearCache` по кнопке в настройках; LRU — v1.1 |
| R8 | `POST_NOTIFICATIONS` (Android 13+) не выдан | уведомления не приходят | запрос при включении тумблера; при отказе показываем «Разрешите уведомления» и не падаем |
| R9 | Doze режет AlarmManager (30 мин) | «скоро дождь» может опоздать | `setAndAllowWhileIdle`, окно 45 мин; при `w_refresh` 15 мин точность выше; секундная точность не гарантируется |
| R10 | Сторонние лончеры игнорируют `ImageView` в RemoteViews | значок не виден | дублирующий символ `⚠` в тексте (настройка `w_alert_mark`, по умолчанию вкл) |
| R11 | Ручной цвет текста в лончере ломает контраст | нечитаемый UI | предупреждение в UI; мягкий порог контраста при сохранении |
| R12 | Экспортированный ContentProvider | поверхность атаки | только `query`, только цвета, без записи и без персональных данных |
| R13 | Потеря ключа подписи = переустановка | потеря пользователей | бэкап `minisweather.p12` + `.keypass`, запись в `KEY-BACKUP.md` |
| R14 | `LocationManager` в помещении не даёт фикса | нет координат | `getLastKnownLocation` всех провайдеров → null → ручной город |
| R15 | Забыты ru-строки | «английский» UI у владельца | чек-лист в A9: сверка ключей `values` / `values-ru` |
| R16 | Два независимых источника температуры (лончер и погода) | расхождение цифр на домашнем экране | не технический риск; см. 13.1 — решение владельца |

Ограничения 1.0 (сознательно не делаем): поминутный график осадков на главном экране (только текст в деталях + уведомление), оффлайн-карта и оффлайн-кэш тайлов, другие размеры виджета, разные настройки для нескольких виджетов (настройки общие; id запоминается), пуш-уведомления о предупреждениях ECCC (в 1.0 — баннер + значок в виджете), AQHI по часам (только текущий + максимум на сегодня), виджет-график.

---

## 13. Замечено, не трогал

1. **Лончер уже показывает погоду**: в `PrefsRepository` есть `WEATHER_ENABLED`, `MIN/MAX_WEATHER_TEXT_SIZE_SP` (и в бэкапе), в лончере есть строка погоды под датой (Open-Meteo). С отдельным приложением не конфликтует, но владельцу стоит решить, оставлять ли её (дублирование). Не менял.
2. **`build-tools` 35.0.0 в задании vs 36.0.0 в системе** и **«сборка на VPS» vs отсутствие SDK на VPS** — учтено в п. 10, ничего не переустанавливал.
3. `signing/README.md` и `sysline/signing/README.md` описывают `build.sh` на VPS и `/root/sysline-build` — на VPS этих каталогов сейчас нет (проверено). Документы устарели; не правил.
4. `env-keys.sh` знает 4 приложения (minis-launcher, mynews, sysline, fdroid-repo); для нового ключа нужна env-переменная `MINISWEATHER` — создаёт владелец.
5. `fdroid-repo` скил упоминает `/opt/android-sdk/build-tools/36.0.0` и JDK 17 — совпадает с фактом, кроме отсутствующих `platforms/`.
6. В лончере remote `origin` — апстрим openlauncher (с токеном), `minis` → `agaruppa/minis-launcher`. Пушить правки только в `minis`.
7. Лончер уже имеет разрешение `ACCESS_COARSE_LOCATION` в манифесте (проверено) — конфликта разрешений с погодой нет.

---

## 14. Предположения и открытые вопросы

**Предположения** (не проверены, подтвердить при реализации):

1. Провайдер лончера создаёт `PrefsRepository(context)` — вторичный конструктор публичный (проверено чтением `PrefsRepository.kt:254`), доступ к `Context.dataStore` из другого файла не нужен.
2. `dynamicDarkColorScheme(context)` вызывается вне `@Composable` (в коде уже так — внутри `remember`-лямбды `rememberDynamicPalette`), значит доступна и из провайдера.
3. Точные hex пресетов берутся из `AppPalettes` в `AppColorScheme.kt` (строки ~249–420); в документе намеренно не дублируются, чтобы не разъехались с кодом.
4. Вложенность `citypageweather-realtime` (`currentConditions`, `warnings[]`, `hourlyForecastGroup`) соответствует примеру из offload-проверки; исполнитель обязан сверить с реальным ответом на момент кодирования и положить ответ в `tools/fixtures/`.
5. Ключ подписи создаётся в песочнице Minis (`/var/minis/shared/projects/signing/`), а не на VPS.

**Открытые вопросы** (не блокируют проектирование, решение — за владельцем/оркестратором):

1. Остаётся ли строка погоды в самом лончере после появления Minis Weather (п. 13.1)?
2. Кто и когда создаёт env-переменную `MINISWEATHER` с паролем нового keystore — нужно до подписи релиза (п. 10.3). Это единственный шаг с доступом/ключом.
3. Разрешение владельца на установку APK и любые проверки на устройстве запрашивается отдельно в момент T10/T11.

---

## 12. Дополнения после приёмки (2026-12-25)

### 12.1 Единицы измерения
В настройках — переключатель «Единицы» (SegmentedControl):
- `units = metric` (ПО УМОЛЧАНИЮ) — «Канадская (метрическая)»: °C, км/ч, мм, кПа, км, см;
- `units = imperial` — «Имперская (США)»: °F, миль/ч, дюймы, inHg, мили.

Ключ в prefs: `units` (`metric|imperial`), default `metric`. Внутренние данные хранятся в единицах API
(°C, км/ч, мм, hPa, м), конвертация — только при отображении (класс `data/Fmt.java`).
Влияет на главный экран, детали, 10 дней, почасовой график, виджет и уведомления.

### 12.2 Иконка приложения
- Исходник: `tools/icon/icon-source.jpg` (вариант владельца, 1024×1024: синий градиентный скруглённый квадрат,
  солнце за облаком, красный кленовый лист, снежинки, капли, ветер). Золотой вариант и сгенерированная
  мной альтернатива оставлены только в `tools/icon/alternative/` и в APK не попадают.
- `tools/gen_icons_owner.py` делает: legacy `mipmap-*/ic_launcher.png` (48/72/96/144/192),
  адаптивный слой `mipmap-*/ic_launcher_foreground.png` (мотив в safe zone 66/108, прозрачный фон),
  фон `mipmap-*/ic_launcher_bg.png` (синий градиент, восстановленный по краям исходника),
  `mipmap-*/ic_launcher_mono.png` (monochrome для Android 13+), `drawable-*/ic_stat_notify.png` (24dp,
  белый силуэт для уведомлений), `drawable-*/ic_header.png` (иконка в шапке приложения).
- `mipmap-anydpi-v26/ic_launcher.xml` — adaptive-icon с background/foreground/monochrome.
- Превью: `build/icon-preview.png` (48dp legacy + 108dp adaptive под круглой маской).

### 12.3 Описание и источники данных
Везде, где есть описание приложения (README, `tools/store/description-ru.txt`, `description-en.txt`,
раздел «О приложении» в настройках), явно указано:
- поддержка официальных данных Environment and Climate Change Canada (ECCC): официальные предупреждения
  (weather alerts), официальный прогноз и текущие условия (citypageweather-realtime), канадский AQHI;
- предупреждения, официальный прогноз и AQHI — для Канады; прогноз Open-Meteo — по всему миру;
- полный список источников с назначением и лицензией: ECCC (Open Government Licence – Canada),
  Open-Meteo (CC BY 4.0), RainViewer, OpenStreetMap (ODbL), Leaflet (BSD-2-Clause).
В приложении — раздел «О приложении» → «Источники данных и благодарности» со ссылками.

### 12.4 Отступления от проекта (фактические)
1. `org.json` заменён собственным парсером `data/Json.java` — иначе `tools/SelfTest.java` не может
   разбирать фикстуры на обычной JVM (android.jar — заглушки).
2. Модели — вложенные классы в `data/Models.java` (WeatherNow, HourPoint, DayPoint, Forecast,
   MinutelyRain, AlertItem, Alerts, CityPage, Aqhi, City, City) вместо отдельных файлов.
3. `zipalign` из build-tools собран под x86-64 и не запускается на aarch64 — выравнивание делает
   `tools/zipalign.py` (STORED-записи по 4 байта; проверено: 0 несмещённых).
4. `d8` запускается как `java -cp build-tools/lib/d8.jar com.android.tools.r8.D8` — обёртки-скрипта в
   build-tools 36.0.0 нет. `apksigner` — так же, через `lib/apksigner.jar` (JVM под PRoot иногда падает
   на wrapper-скрипте).
5. Шрифт Nunito из SysLine не переносился: используется системный sans-serif, шрифт виджета выбирается
   из системных семейств (sans / medium / condensed / serif / mono).
6. `M3Switch`, `M3Slider`, `SegmentedControl` написаны заново по мотивам SysLine (поведение и вид те же),
   геометрия виджета и layout `widget_weather.xml` — 1:1 с SysLine (minHeight 56dp, padding 8/2/2/2,
   15sp, maxLines 2).
7. Тема: `theme_mode` принимает и `auto|preset|custom`, и устаревшие имена пресетов (`minis`, `oled`, …).
8. AQHI берётся из `aqhi-observations-realtime` (последнее наблюдение для точки); прогнозный слой
   используется как резерв, если наблюдений нет.
9. Блок «Официально от ECCC» — по `citypageweather-realtime` в bbox ±0.25°; если станции рядом нет,
   блок не показывается.
10. minSdk 26 (adaptive icon, AlarmManager без legacy-веток); monochrome-слой работает на Android 13+.


### 12.5. Правки по приёмке (B1–B5, N1–N13)

| Пункт | Что сделано |
|---|---|
| B1 | `MainActivity.load()`/`render()`: `store.lastLocation()` может быть null → подстановка `city.lat/city.lon` (и в фоновом потоке, и в рендере) |
| B2 | `Store.activeCity() == null` (локация выключена и городов нет) → `renderEmpty()` с «Добавьте город» вместо рендера; `load()` выходит сразу |
| B3 | `WeatherWidget.onUpdate()`: сначала отрисовка из кэша (`Fetchers.forecastCached/alertsCached/aqhiCached`), сеть — в фоновом потоке через `goAsync()` + Executor; `updateAll(ctx)` теперь cache-only (вызывается из `App` ContentObserver в главном потоке) |
| B4 | Убран `rv.setInt(R.id.line, "setTypeface", …)`; шрифт задаётся разметкой: `widget_weather{,_serif,_mono,_bold}.xml` (fontFamily/textStyle) |
| B5 | `assets/map/map.js`: `frames[idx].path` вместо `frames[idx]` (было `[object Object]`) |
| N1 | Убраны `ACCESS_FINE_LOCATION` (запрос только COARSE) и `SCHEDULE_EXACT_ALARM` (расписание на `setAndAllowWhileIdle`) |
| N2 | WebView: `setAllowFileAccessFromFileURLs(false)`, `setAllowUniversalAccessFromFileURLs(false)`, `MIXED_CONTENT_NEVER_ALLOW`, `WebViewClient.shouldOverrideUrlLoading` → внешние ссылки в системный браузер, остальное блокируется |
| N3 | `MapActivity.onDestroy()` → `web.destroy()` |
| N4 | `reloadRadar()`: `fallback` снимается до обнуления; в `loadRadar()` старый радар и фолбэк снимаются перед новым |
| N5 | `ThemeManager.launcher(ctx, store)`: кэш `launcher_theme`/`launcher_theme_at` на 12 ч; запрос к провайдеру — в отдельном потоке, `Future.get(1500 мс)`; текст провайдера берётся только при контрасте ≥ 3.0, иначе `Contrast.pickInk` |
| N6 | Виджет: одиночный тап — прямой `PendingIntent.getActivity` на `root` и `line` (без `postDelayed`); правая кромка `gear` → настройки виджета |
| N7 | `RainAlert.MIN_GAP_MS = 3 ч`, `gapOk()`, `dryNow()` (`precip[0] <= порог`); `RainNotifier` помнит `rain_last_notify` |
| N8 | `MainActivity.onResume()`: если данные старше 10 минут (`STALE_MS`) — фоновый перезапрос |
| N11 | `Parse.parseRadarIndex`: не больше 13 последних кадров (`MAX_RADAR_FRAMES`) |
| N13 | `android:allowBackup="false"` |

## Изменения 1.0.1 (versionCode 2) — по замечаниям с устройства

- **Настройки не падают.** `previewBox` в `activity_settings.xml` — `FrameLayout`-контейнер; в `SettingsActivity` поле `previewBox` тоже `FrameLayout`, а превью строится как настоящая строка виджета (`conditionIcon` → `alertIcon` → текст, шрифт/размер/сдвиг/выравнивание из prefs). Опасных приведений `findViewById` больше нет; типы «поле ↔ XML» проверяются статически (`SelfTest`, секция A1).
- **Системные панели (edge-to-edge, targetSdk 35).** `Ui.applyWindow` навешивает `OnApplyWindowInsetsListener` на контейнер контента (`android.R.id.content`): сверху `statusBars + displayCutout`, снизу `navigationBars` (жестовая полоса), по бокам — вырез. API 30+ через `WindowInsets.Type`, API 26–29 через `getSystemWindowInset*` (код API 30 вынесен в отдельные вложенные классы, чтобы не верифицировался на старых API). IME не учитывается. Иконки статус-бара и навигационной полосы — по яркости `p.bg` (`APPEARANCE_LIGHT_*` / `SYSTEM_UI_FLAG_LIGHT_*`), `setNavigationBarContrastEnforced(false)`.
- **Кликабельные элементы.** Вкладки — кнопки (`clickable/focusable`, `minHeight 48dp`, `weight=1`, `gravity=center`, `bg_tab` / `bg_tab_active`), слушатель на самой вкладке. Введён `Ui.touch()` (48dp + рябь) и `Ui.rippleBg()`; чип города, баннер, кнопки возврата/закрытия/карты, строки выбора города и ссылки-источники — не ниже 48dp. Клик никогда не вешается на контейнер-обёртку.
- **10-дневный список.** Колонки в dp с масштабированием под узкий экран: день 62 | иконка 24 | осадки 32 (справа) | min 34 (справа) | полоса | max 34 (справа), зазоры 4–6dp; подпись дня обрезается `TextUtils.ellipsize` (шрифт 12.5dp). Наложения «Tomorrow»/«−4°»/«81%» исключены (проверяется численно в тестах на ширинах 280–412dp).
- **Карта.** Тайлы: OSM — `detectRetina: true` (запрос z+1, показ вдвое меньше по CSS-пикселю), радар RainViewer — `/512/{z}/{x}/{y}` с `tileSize: 512, zoomOffset: -1, detectRetina: true`; WebView — `useWideViewPort`, `loadWithOverviewMode`, `textZoom 100`, `initialScale 0`. Никакого апскейла.
- **Виджет.** Символ «⚠» из текста убран (предупреждение — только PNG `alertIcon`); добавлен `conditionIcon` (18dp, `marginTop 1dp`) — 10 цветных PNG `cond_*` в 5 плотностях, по группам `Wmo.icon(code)`; виден при включённом поле «cond» (индекс 2). Порядок в разметке: `conditionIcon` → `alertIcon` → `line`. Превью в настройках показывает то же самое. Подпись поля — «Значок предупреждения» / «Warning icon».
