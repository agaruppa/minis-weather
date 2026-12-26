# Погодные API для Android-приложения (без ключей) — фактическая справка

Проверено живыми запросами из песочницы **2026-12-25 ~11:19–11:26 UTC** (Toronto 43.65, −79.38).
Все приведённые ниже URL, имена полей и значения — реальные, из ответов сервера. Ключи нигде не нужны, кроме явно отмеченного.

Сводка по доступности:

| Источник | Ключ | CORS | Статус |
|---|---|---|---|
| api.weather.gc.ca (OGC API Features) | нет | `Access-Control-Allow-Origin: *` | работает |
| api.open-meteo.com / geocoding / air-quality | нет | да | работает |
| api.rainviewer.com + tilecache.rainviewer.com | нет | `access-control-allow-origin: *` | работает, **nowcast = 0 кадров** |
| geo.weather.gc.ca (GeoMet WMS) | нет | `access-control-allow-origin: *` | работает, **WMTS отдаёт 500** |
| tile.openstreetmap.org | нет | `access-control-allow-origin: *` | работает, но строгая политика (UA + кэш + атрибуция) |
| tiles.stadiamaps.com | **да (401)** | — | без ключа не работает |

---

## 1. Environment Canada — предупреждения (weather-alerts)

### Endpoint
```
https://api.weather.gc.ca/collections/weather-alerts/items
```
OGC API Features (GeoJSON). Полезные параметры: `f=json`, `bbox=minLon,minLat,maxLon,maxLat`, `limit`, `offset`, `properties=...` (выборка полей), `sortby`.

### Запрос по точке (bbox вокруг неё)
```
https://api.weather.gc.ca/collections/weather-alerts/items?f=json&bbox=-79.6,43.5,-79.2,43.8&limit=5
```
Торонто, 2026-12-25 11:19 UTC → `numberMatched: 3`, все три:
- `City of Toronto`, `Mississauga - Brampton`, `Vaughan - Richmond Hill - Markham`
- `alert_code: "SPS"`, `alert_type: "statement"`, `alert_name_en: "special weather statement"`, `status_en: "continued"`, `province: "ON"`

`bbox` — обычный прямоугольник `minLon,minLat,maxLon,maxLat` (EPSG:4326). Фильтр идёт по геометрии полигона предупреждения, поэтому точка внутри полигона = предупреждение найдено. Для «точки» достаточно квадрата ±0.2° вокруг координат.

### Полный список полей `properties` (из `queryables`)
```
alert_code, alert_name_en, alert_name_fr, alert_short_name_en, alert_short_name_fr,
alert_text_en, alert_text_fr, alert_type, confidence_en, confidence_fr,
event_end_datetime, expiration_datetime, feature_id, feature_name_en, feature_name_fr,
geometry, impact_en, impact_fr, province, publication_datetime,
risk_colour_en, risk_colour_fr, status_en, status_fr, validity_datetime
```
(плюс `id` на уровне Feature — составной: `161334264349016712202612240503_fea1-1185`)

| Поле | Пример | Комментарий |
|---|---|---|
| `alert_code` | `SPS`, `SSW`, `SFW`, `WDW`, `RFW`, `CFW`, `SSV` | короткий код |
| `alert_type` | `statement` / `warning` / `watch` | тип |
| `alert_name_en` / `_fr` | `special weather statement` / `bulletin météorologique spécial` | полное имя |
| `alert_short_name_en/fr` | `Special weather` / `Météorologique spécial` | для UI |
| `alert_text_en` / `_fr` | `Damaging winds are expected.\n\nLocations: southeastern Newfoundland...` | полный текст, `\n` внутри |
| `publication_datetime` | `2026-12-25T08:38:34.607Z` | UTC ISO-8601 |
| `expiration_datetime` | `2026-12-26T00:38:34.607Z` | UTC |
| `validity_datetime` | `2026-12-25T15:00:00.000Z` | начало действия |
| `event_end_datetime` | `2026-12-26T09:00:00.000Z` | конец события |
| `status_en` / `status_fr` | `issued`/`émis`, `continued`/`maintenu`, `ended`/`terminé`, `changed_from` | см. ниже |
| `province` | `ON`, `QC`, `BC`, `NL`, `NS`, `NB`, `MB`, `PE`, `NU` | 2 буквы |
| `feature_name_en/fr` | `City of Toronto`, `Mississauga - Brampton` | имя зоны |
| `feature_id` | `fea1-1185` | id зоны |
| `risk_colour_en/fr` | `yellow` (у `warning`), `null` у `statement` | часто null |
| `confidence_en/fr` | `null` во всех просмотренных записях | не заполняется |
| `impact_en/fr` | `null` во всех просмотренных записях | не заполняется |

### Распределение значений (срез `limit=1000`, 302 записи, 2026-12-25 11:19 UTC)
- `status_en`: `continued` 243, `issued` 46, `ended` 12, `changed_from` 1
- `alert_type`: `warning` 198, `statement` 100, `watch` 4
- `alert_code`: `WDW` 61, `SPS` 60, `RFW` 59, `CFS` 40, `SSW` 36, `CFW` 18, `BZW` 13, `WSW` 7, `SSV` 3, `FRW`/`LWW`/`SFW`/`WSV`/`WWW` по 1

### Как отличить действующее от отменённого
Действующие = `status_en` в (`issued`, `continued`). Отменённые/завершённые = `ended`, `changed_from`.
Дополнительно можно проверять `expiration_datetime > now` (по UTC).
**Важно:** серверный фильтр `filter=status_en='issued'` (CQL2) вернул `numberMatched: 0` — не работает. Фильтровать на клиенте.
Альтернатива: запросить с `limit=1000` (вся активная база ~300 объектов) и отфильтровать локально.

### EN / FR
Текст: `alert_text_en` и `alert_text_fr`. Названия: `alert_name_en/fr`, `alert_short_name_en/fr`, зона: `feature_name_en/fr`, статус: `status_en/fr`, цвет: `risk_colour_en/fr`. Язык выбирается на клиенте — отдельного параметра `lang` нет.

### Пагинация
- `limit=10000` принимается (HTTP 200, ~1.5 МБ) — вся база за один запрос.
- `offset` работает: `...&limit=2&offset=2` → `numberMatched: 302`, `numberReturned: 2`, следующие `feature_id`.
- В ответе всегда `numberMatched` (всего) и `numberReturned` (в этой странице), в `links` — `self` / `collection`.
- `properties=alert_code,alert_type,alert_name_en,status_en,feature_name_en,province` реально сокращает ответ.

### Пример (обрезан)
```json
{"type":"FeatureCollection","numberMatched":3,"numberReturned":3,
 "features":[{"id":"161334264349016712202612240503_fea1-1185",
  "geometry":{"type":"Polygon","coordinates":[[[-79.6,43.6],...]]},
  "properties":{"alert_code":"SPS","alert_type":"statement",
   "alert_name_en":"special weather statement",
   "alert_name_fr":"bulletin météorologique spécial",
   "alert_short_name_en":"Special weather",
   "publication_datetime":"2026-12-25T08:38:34.607Z",
   "expiration_datetime":"2026-12-26T00:38:34.607Z",
   "validity_datetime":"2026-12-25T15:00:00.000Z",
   "event_end_datetime":"2026-12-26T09:00:00.000Z",
   "alert_text_en":"Please continue to monitor alerts and forecasts issued by Environment Canada...",
   "alert_text_fr":"Veuillez continuer à surveiller les alertes...",
   "risk_colour_en":null,"confidence_en":null,"impact_en":null,
   "feature_name_en":"City of Toronto","feature_name_fr":"ville de Toronto",
   "province":"ON","status_en":"continued","status_fr":"maintenu",
   "feature_id":"fea1-1185"}}]}
```
Пример `warning` (активный, NL): `alert_name_en: "wind warning"`, `risk_colour_en: "yellow"`,
`alert_text_en: "Damaging winds are expected.\n\nLocations: southeastern Newfoundland.\n\nMaximum wind gusts: southwesterly 80 km/h except 100 along parts of the coast..."`

---

## 2. Environment Canada — citypageweather-realtime

### Endpoint
```
https://api.weather.gc.ca/collections/citypageweather-realtime/items?f=json&bbox=-79.6,43.5,-79.2,43.8&limit=3
```
Всего в коллекции: `numberMatched: 844`.
Toronto bbox → `numberMatched: 2`: `on-143` (Toronto, точка `[-79.38, 43.65]`) и `on-128` (Toronto Island).
**Ловушка:** слишком узкий bbox (например `-79.4,43.64,-79.39,43.66`) вернул 0 — bbox фильтрует по точке geometry, берите запас ±0.2–0.3°. При `limit=1` сервер отдаёт один из попавших, не обязательно ближайший — лучше взять `limit=5` и выбрать минимальное расстояние по `geometry.coordinates`.

Один объект Торонто в JSON ≈ **76 КБ** (2 объекта = 76 042 байта); поля двуязычные (`{en, fr}`) — это раздувает ответ.

### Верхний уровень `properties`
```
identifier, lastUpdated, name{en,fr}, region{en,fr}, url{en,fr},
currentConditions, forecastGroup, hourlyForecastGroup, riseSet, warnings, yesterdayConditions
```
```json
{"id":"on-143","geometry":{"type":"Point","coordinates":[-79.38,43.65]},
 "properties":{"identifier":"on-143","lastUpdated":"2026-12-25T11:01:12Z",
  "name":{"en":"Toronto","fr":"Toronto"},
  "region":{"en":"City of Toronto","fr":"ville de Toronto"},
  "url":{"en":"https://weather.gc.ca/en/location/index.html?coords=43.65,-79.38"}}}
```

### `currentConditions` (пример, Торонто 2026-12-25 11:00 UTC)
```json
{"iconCode":{"format":"gif","value":38,"url":"https://weather.gc.ca/weathericons/38.gif"},
 "timestamp":{"en":"2026-12-25T11:00:00Z","fr":"2026-12-25T11:00:00Z"},
 "relativeHumidity":{"units":{"en":"%"},"value":{"en":58,"fr":58},"qaValue":{"en":100}},
 "temperature":{"units":{"en":"C"},"value":{"en":-2.5,"fr":-2.5}},
 "dewpoint":{"units":{"en":"C"},"value":{"en":-9.7,"fr":-9.7}},
 "windChill":{"unitType":{"en":"metric"},"value":{"en":-11,"fr":-11}},
 "wind":{"speed":{"units":{"en":"km/h"},"value":{"en":39}},
         "gust":{"units":{"en":"km/h"},"value":{"en":49}},
         "direction":{"value":{"en":"WSW","fr":"OSO"}},
         "bearing":{"units":{"en":"degrees"},"value":{"en":257.0}}},
 "pressure":{"units":{"en":"kPa"},"value":{"en":100.5},"change":{"en":0.03},
             "tendency":{"en":"falling","fr":"à la baisse"}},
 "station":{"code":{"en":"yyz"},"lat":{"en":"43.68N"},"lon":{"en":"79.63W"},
            "value":{"en":"Toronto Pearson Int'l Airport"}},
 "condition":{"en":"Light Snowshower","fr":"Faible averse de neige"}}
```
Единицы: температура/точка росы/ветр. ощущение — °C; ветер — km/h; давление — **kPa** (100.5 kPa ≈ 1005 hPa); влажность — %; видимость в `currentConditions` **отсутствует** (видимость есть только текстом в прогнозе: `forecastGroup.forecasts[].visibility.textSummary`). `humidex` в currentConditions отсутствует, `windChill` — есть.
`iconCode.url` — прямой URL GIF-иконки EC (`https://weather.gc.ca/weathericons/38.gif`; в hourly формат `png`, но URL всё равно `.gif`).
`qaValue` — процент качества (100 = норма).

### `forecastGroup`
- `timestamp{en,fr}`, `regionalNormals{temperature[], textSummary{en,fr}}`
- `forecasts[]` — 13 периодов в проверенном ответе. Поля одного периода:
  `period{textForecastName{en,fr}, value{en,fr}}`, `textSummary{en,fr}` (полный текст),
  `cloudPrecip{en,fr}`, `abbreviatedForecast{textSummary{en,fr}, icon{format,value,url}}`,
  `temperatures{temperature:[{class:{en:"high"/"low"}, value, units}], textSummary}`,
  `relativeHumidity{units,value}`, `winds{textSummary, periods:[{index,rank,speed,gust,direction,bearing}]}`,
  `precipitation{precipPeriods:[{start:{en:11},end:{en:23},value:{en:"snow"}}], textSummary, accumulation{...}}`,
  `uv{index, category, textSummary}`, `windChill{calculated, textSummary}`,
  `humidex{calculated, textSummary}`, `snowLevel.textSummary`, `visibility.textSummary`, `frost.textSummary`
- `precipPeriods[].start/end` — **часы суток целым числом** (11 → 23), а не ISO-время.

### `hourlyForecastGroup`
`timestamp{en,fr}`, `hourlyForecasts[]` — **24 элемента** (в проверенном ответе).
Поля элемента: `timestamp` (строка, не объект), `condition{en,fr}`, `iconCode{format,value,url}`,
`temperature{units,value}`, `lop{category{en:"Low"}, units:"%", value}` (вероятность осадков),
`wind{speed, gust, direction{value, windDirFull{en}}, }`, `windChill{value}`, `humidex{value}`, `uv.index.value`.

### `riseSet`
```json
{"disclaimer":{"en":"The information provided here, for the times of the rise and set of the sun, is an estimate..."},
 "sunrise":{"en":"2026-12-25T12:50:00Z","fr":"2026-12-25T12:50:00Z"},
 "sunset":{"en":"2026-12-25T21:46:00Z","fr":"2026-12-25T21:46:00Z"}}
```

### `warnings` — массив объектов
```json
[{"type":{"en":"statement","fr":"statement"},
  "description":{"en":"SPECIAL WEATHER STATEMENT","fr":"BULLETIN MÉTÉOROLOGIQUE SPÉCIAL"},
  "eventIssue":{"en":"2026-12-25T08:38:34Z"},
  "expiryTime":{"en":"2026-12-26T00:38:34Z"},
  "url":{"en":"https://weather.gc.ca/warnings/report_e.html?on61#161334264349016712202612240503",
         "fr":"https://meteo.gc.ca/warnings/report_f.html?on61#161334264349016712202612240503"}}]
```
Пустой массив `[]` = предупреждений нет. В `queryables` также перечислены поля `warnings.alertColourLevel`, `warnings.priority` (в этом примере отсутствовали).
Для полного текста предупреждения — либо `url`, либо коллекция `weather-alerts` (раздел 1).

---

## 3. Open-Meteo

### Прогноз
Базовый URL: `https://api.open-meteo.com/v1/forecast`

Проверенный полный запрос (Торонто):
```
https://api.open-meteo.com/v1/forecast?latitude=43.65&longitude=-79.38
 &current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,wind_direction_10m,wind_gusts_10m,surface_pressure,pressure_msl,cloud_cover,precipitation,is_day,uv_index,visibility
 &hourly=temperature_2m,weather_code,precipitation_probability,precipitation,wind_speed_10m,is_day,apparent_temperature
 &daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,sunrise,sunset,uv_index_max,wind_speed_10m_max
 &minutely_15=precipitation
 &timezone=auto&timeformat=unixtime&forecast_days=7
```
(одной строкой; в реальном приложении URL-кодировать не нужно, запятые допустимы)

**Размер ответа: 19 140 байт** (~19 КБ) — с `forecast_days=7`, `minutely_15` (672 точки), `hourly` (168 точек). Заголовки: `Content-Type: application/json; charset=utf-8`. Ответ сжат, если послать `Accept-Encoding: gzip`.

Фактический ответ (обрезан):
```json
{"latitude":43.646603,"longitude":-79.38272,"timezone":"America/Toronto","utc_offset_seconds":-18000,"elevation":87.0,
 "current_units":{"time":"unixtime","interval":"seconds","temperature_2m":"°C","apparent_temperature":"°C",
  "relative_humidity_2m":"%","weather_code":"wmo code","wind_speed_10m":"km/h","wind_direction_10m":"°",
  "wind_gusts_10m":"km/h","surface_pressure":"hPa","pressure_msl":"hPa","cloud_cover":"%","precipitation":"mm",
  "is_day":"","uv_index":"","visibility":"m"},
 "current":{"time":1798197300,"interval":900,"temperature_2m":-1.5,"apparent_temperature":-8.5,
  "relative_humidity_2m":63,"weather_code":1,"wind_speed_10m":27.5,"wind_direction_10m":256,
  "wind_gusts_10m":57.2,"surface_pressure":995.8,"pressure_msl":1006.7,"cloud_cover":25,
  "precipitation":0.00,"is_day":0,"uv_index":0.00,"visibility":29300.00},
 "minutely_15_units":{"time":"unixtime","precipitation":"mm"},
 "minutely_15":{"time":[1798174800,1798175700,1798176600,...],"precipitation":[0.00,0.00,0.00,...]},
 "hourly_units":{...},
 "hourly":{"time":[1798174800,1798178400,...],"temperature_2m":[-0.9,-0.9,...],
  "precipitation_probability":[0,1,...],"precipitation":[...],"weather_code":[...],
  "wind_speed_10m":[...],"is_day":[...],"apparent_temperature":[...]},
 "daily_units":{...},
 "daily":{"time":[1798174800,1798261200,...],"weather_code":[73,3,...],
  "temperature_2m_max":[-0.7,5.7,...],"temperature_2m_min":[...],
  "precipitation_probability_max":[...],"precipitation_sum":[...],
  "sunrise":[1798202975],"sunset":[1798235156],"uv_index_max":[...],"wind_speed_10m_max":[...]}}
```
Ключевые наблюдения:
- `current.interval: 900` — текущие данные обновляются каждые 15 минут.
- Единицы: `wind_speed_10m` и `wind_gusts_10m` — **km/h** (по умолчанию), `visibility` — **метры**, `surface_pressure`/`pressure_msl` — hPa, `precipitation` — mm, `uv_index`/`is_day` — без единиц (в `*_units` пустая строка).
- `timeformat=unixtime` → все `time` (включая `sunrise`/`sunset`) — целые Unix-секунды UTC; `timezone=auto` влияет на суточную группировку и на `utc_offset_seconds`, но не на сами метки (они всё равно UTC-эпоха). `timeformat=iso8601` (по умолчанию) → локальные строки `"2026-12-25T11:00"`.
- `hourly` длина 168 = 7 суток × 24; `minutely_15` длина 672 = 7 × 96.
- `weather_code` — WMO (см. раздел 7); `is_day` — 0/1.
- Порядок запрошенных параметров сохраняется в JSON-объектах не гарантированно — читать по имени.
- Другие полезные параметры: `forecast_days` (1–16), `past_days`, `models=`, `wind_speed_unit=ms|kmh|mph|kn`, `temperature_unit=fahrenheit`, `precipitation_unit=inch`, `timezone=Europe%2FMoscow`.

### Geocoding API
```
https://geocoding-api.open-meteo.com/v1/search?name=Toronto&language=ru&count=5
https://geocoding-api.open-meteo.com/v1/search?name=%D0%9C%D0%BE%D1%81%D0%BA%D0%B2%D0%B0&language=ru&count=5&format=json
```
`language=ru` реально переводит `name`, `country`, `admin1`:
```json
{"results":[{"id":6167865,"name":"Торонто","latitude":43.65333,"longitude":-79.38389,"elevation":92.0,
 "feature_code":"PPLA","country_code":"CA","admin1_id":6093943,"timezone":"America/Toronto",
 "population":2794356,"country_id":6251999,"country":"Канада","admin1":"Онтарио"}]}
```
Поля результата: `id`, `name`, `latitude`, `longitude`, `elevation`, `feature_code`, `country_code`, `country`, `country_id`, `admin1`, `admin1_id`, `timezone`, `population`.
`count` работает (вернулось 3 из 5 для «Москва»: Россия/Москва, США/Айдахо, США/Пенсильвания). Поиск понимает кириллицу. Ключ не нужен.

### Air quality (в т.ч. AQHI-альтернатива)
```
https://air-quality-api.open-meteo.com/v1/air-quality?latitude=43.65&longitude=-79.38
 &current=us_aqi,pm2_5,pm10,ozone,nitrogen_dioxide,sulphur_dioxide,carbon_monoxide,uv_index
 &hourly=pm2_5,us_aqi&timezone=auto&forecast_days=2
```
Размер 1 964 байта. Ответ:
```json
{"timezone":"America/Toronto",
 "current_units":{"time":"iso8601","interval":"seconds","us_aqi":"USAQI","pm2_5":"μg/m³","pm10":"μg/m³",
  "ozone":"μg/m³","nitrogen_dioxide":"μg/m³","sulphur_dioxide":"μg/m³","carbon_monoxide":"μg/m³","uv_index":""},
 "current":{"time":"2026-12-25T06:00","interval":3600,"us_aqi":26,"pm2_5":4.3,"pm10":5.4,
  "ozone":59.0,"nitrogen_dioxide":7.3,"sulphur_dioxide":2.9,"carbon_monoxide":148.0,"uv_index":0.00},
 "hourly":{"time":[...],"pm2_5":[...],"us_aqi":[...]}}
```
**AQHI (канадская шкала) в Open-Meteo отсутствует:** параметр `canadian_aqi_plus` → ошибка
`{"error":true,"reason":"Invalid value: Cannot initialize SurfacePressureAndHeightVariable... from invalid String value canadian_aqi_plus"}`.
Доступны `us_aqi` (и европейский AQI-набор). Для канадского AQHI 1–10+ используйте ECCC (раздел 4).
`timeformat` здесь по умолчанию iso8601 (в примере `"2026-12-25T06:00"`).

---

## 4. ECCC AQHI (наблюдения в реальном времени)

```
https://api.weather.gc.ca/collections/aqhi-observations-realtime/items?f=json&bbox=-79.6,43.5,-79.2,43.8&limit=5&sortby=-observation_datetime
```
`numberMatched: 295` по bbox Торонто. Ответ:
```json
{"geometry":{"type":"Point","coordinates":[-79.3733333333333,43.7416666666667]},
 "properties":{"location_name_en":"Toronto","location_name_fr":"Toronto",
  "location_id":"FEUZB","aqhi":1.87,"aqhi_type":"AQHI-Observation",
  "observation_datetime":"2026-12-25T10:00:00Z",
  "observation_datetime_text_en":"5:00 AM EST Friday 25 December 2026",
  "observation_type":"original","latest":true,"special_notes_en":"","special_notes_fr":"",
  "id":"AQ_OBS-FEUZB-20261225100000"}}
```
Полный список полей (`queryables`): `aqhi, aqhi_type, geometry, id, latest, location_id, location_name_en, location_name_fr, observation_datetime, observation_datetime_text_en, observation_datetime_text_fr, observation_type, special_notes_en, special_notes_fr`.

- `latest=true` работает как фильтр: `...&bbox=...&limit=3&latest=true` → только свежие (`observation_datetime: 2026-12-25T11:00:00Z`, `latest: true`).
- `aqhi` — число с плавающей точкой (1.87, 1.99, 1.9) по шкале AQHI 1–10+.
- Всего в коллекции `numberMatched: 6735` (включая историю), `observation_type: "original"`.
- Станции Торонто в выдаче: Toronto, Toronto West, Toronto Downtown, Toronto East, Toronto North — удобно для «ближайшей станции».

Бонус: коллекция прогнозов `aqhi-forecasts-realtime` (`numberMatched: 24244`) — поля `aqhi`, `forecast_datetime`, `forecast_datetime_text_en/fr`, `publication_datetime`, `forecast_type`, `location_id`, `location_name_en/fr`, `aqhi_type: "AQHI-Forecast"`.

Итого: **ECCC AQHI работает по координатам без ключа** — Open-Meteo air quality нужен только как резерв.

---

## 5. Радар осадков

### (а) RainViewer — работает, но nowcast отключён
```
https://api.rainviewer.com/public/weather-maps.json
```
Ответ (818 байт, 2026-12-25 11:19 UTC):
```json
{"version":"2.0","generated":1798197326,"host":"https://tilecache.rainviewer.com",
 "radar":{"past":[{"time":1798189800,"path":"/v2/radar/3fc9d3afb80d"},
                  {"time":1798197000,"path":"/v2/radar/d468fbaddc05"}],
          "nowcast":[]},
 "satellite":{"infrared":[]}}
```
- `radar.past` — **13 кадров** (2 часа с шагом 10 минут, как и описано в документации).
- **`radar.nowcast` пустой (0 кадров)** и `satellite.infrared` тоже пуст — бесплатный nowcast больше не отдаётся (в документации осталось описание `nowcast`, фактически массив пуст). Планировать только `past`.
- `host` + `path` нужно склеивать из ответа (path меняется каждые 10 минут).
- Заголовки: `cache-control: no-cache`, `access-control-allow-origin: *`, `content-type: application/json`.

Шаблон тайла (по документации `{host}{path}/{size}/{z}/{x}/{y}/{color}/{options}.png`):
```
https://tilecache.rainviewer.com/v2/radar/d468fbaddc05/256/{z}/{x}/{y}/2/1_1.png
```
Проверено: `.../256/7/37/47/2/1_1.png` → **200, 26 611 байт, image/png**; `.../512/7/37/47/4/1_1.png` → 200, 79 291 байт; шаблон с `{z}/{x}/{y}` отдаёт 200 (валидный PNG 2780 байт — пустой тайл).
Заголовки тайла: `content-type: image/png`, `cache-control: max-age=172800` (48 ч), **`access-control-allow-origin: *`**, `x-cache: rv_edge`. Ключ не нужен.
Параметры: `{size}` = 256 или 512; `{color}` — ID схемы (в документации перечислена только **2 = Universal Blue**); `{options}` = `{smooth}_{snow}` (`1_1` = сглаживание + снег отдельным цветом); **максимальный zoom = 7** (по документации). Есть также вариант по координатам: `{path}/{size}/{z}/{lat}/{lon}/{color}/{options}.png`, и маска покрытия `/v2/coverage/0/{size}/{z}/{x}/{y}/0/0_0.png`.

### (б) ECCC GeoMet WMS — работает; WMTS — 500
```
https://geo.weather.gc.ca/geomet?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap
  &LAYERS=RADAR_1KM_RRAI&STYLES=&FORMAT=image/png&TRANSPARENT=true
  &CRS=EPSG:3857&WIDTH=256&HEIGHT=256&BBOX=-8453323.83,5009377.09,-8140237.76,5322463.15
  &TIME=2026-12-25T11:00:00Z
```
Проверено: 200, `image/png`, 256×256 RGBA, ~24 689 байт, время ответа **~2.2 с** (медленнее RainViewer).
Заголовки: `Access-Control-Allow-Origin: *`, `Access-Control-Allow-Methods: POST, GET, OPTIONS`, `Cache-Control: max-age=360`, `X-GeoMet-Status: 200 OK`.
Работает и в `CRS=EPSG:4326` (`BBOX=43.0,-80.0,44.0,-79.0` → 200, валидный PNG) — но для Leaflet нужен 3857 (иначе перепроецирование).

Слои радара (из GetCapabilities, `lang=en`):
| Layer Name | Title | TIME |
|---|---|---|
| `RADAR_1KM_RRAI` | Radar precipitation rate for rain [mm/h] | default `2026-12-25T11:06:00Z`, диапазон `2026-12-25T08:06:00Z/2026-12-25T11:06:00Z/PT6M` |
| `RADAR_1KM_RSNO` | Radar precipitation rate for snow [cm/h] | то же |
| `Radar_1km_SfcPrecipType` | Radar surface precipitation type | `08:00Z/11:00Z/PT6M` |
| `RADAR_COVERAGE_RRAI` / `.INV` | динамическое покрытие | `PT6M` |
| `Radar_1km_RainPrecipRate-Extrapolation`, `Radar_1km_SnowPrecipRate-Extrapolation`, `Radar_1km_dBZ-Extrapolation` | экстраполяция (nowcast) | есть |
| `RADARURPPRECIPR`, `...R8`, `...R14`, `...S`, `...S8`, `...S14` (+`_Fr`) | слой радара URP | — |
Общий bbox радарных слоёв: `-170.32 … -50.0` по долготе, `16.93 … 67.19` по широте. Есть Dimension `time` (ISO8601, `PT6M` — обновление каждые 6 минут) и `reference_time`.
Формат PNG — `image/png`; в GetCapabilities также `text/xml`.
`GetCapabilities` весит **39.7 МБ** — в приложении не запрашивать, только в офлайн-исследовании.

**WMTS не работает:** `https://geo.weather.gc.ca/geomet/ows?service=WMTS&request=GetCapabilities&version=1.0.0` → HTTP 500 (Apache Internal Server Error). Пробовал также `https://geo.weather.gc.ca/geomet?SERVICE=WMTS&...` → 500. То есть **готового XYZ-шаблона с `{z}/{x}/{y}` у GeoMet нет** — только WMS GetMap, где bbox нужно вычислять.

### Что проще для Leaflet
- **RainViewer** — да, это готовый XYZ-шаблон, Leaflet подставляет `{z}/{x}/{y}` сам:
  ```
  https://tilecache.rainviewer.com{path}/256/{z}/{x}/{y}/2/1_1.png
  ```
  где `{path}` берётся из `weather-maps.json` (обновлять раз в 10 минут; `maxZoom: 7`). CORS `*`, без ключа, отдача быстрая, но **нет nowcast** и нет канадских данных по умолчанию отдельно (глобальный композит).
- **GeoMet** — как `L.tileLayer.wms(...)` c `{bbox-epsg-3857}`, `transparent: true`, `format: 'image/png'`, `layers: 'RADAR_1KM_RRAI'`, `time` (обновлять каждые 6 минут), `version: '1.3.0'`, `tileSize: 256`, `opacity`. Leaflet сам подставит bbox для каждой тайлы:
  ```
  https://geo.weather.gc.ca/geomet?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap&LAYERS=RADAR_1KM_RRAI&STYLES=&FORMAT=image/png&TRANSPARENT=true&CRS=EPSG:3857&WIDTH=256&HEIGHT=256&BBOX={bbox-epsg-3857}&TIME=2026-12-25T11:00:00Z
  ```
  CORS `*`, ключа нет, ~2.2 с на тайл — ощутимо; для прямого `L.tileLayer('...{z}/{x}/{y}...')` **не годится** (нужен bbox).
- Рекомендация: RainViewer как основной слой (простой XYZ), GeoMet WMS — как опция «канадский радар» / для экстраполяции.

---

## 6. Leaflet и тайлы OSM

- **Leaflet 1.9.4** — последняя версия (npm `leaflet@latest`: `1.9.4`; GitHub latest release `v1.9.4`, опубликован 2023-05-18).
- Лицензия: **BSD-2-Clause**.
- Размеры с unpkg (`https://unpkg.com/leaflet@1.9.4/...`):
  - `dist/leaflet.js` — 147 552 Б (~144 КБ), gzip ~42.6 КБ
  - `dist/leaflet.css` — 14 806 Б (~14.5 КБ), gzip ~3.5 КБ
  - `dist/leaflet-src.js` (неминифицированный) — 450 229 Б
  - Заголовки unpkg: `cache-control: public, max-age=31536000`, `access-control-allow-origin: *`, `content-encoding: gzip`.
  - SRI для 1.9.4 JS: `sha256-20nQCchB9co0qIjJZRGuk2/Z9VM+kNiyxNV1lvTlZBo=` (посчитано локально по скачанному файлу).
- **Лучше положить JS/CSS в assets APK**, а не тянуть с CDN (офлайн-первый запуск).

### Тайлы OSM
```
https://tile.openstreetmap.org/{z}/{x}/{y}.png
```
Проверено: `https://tile.openstreetmap.org/7/37/47.png` → 200, 6 725 Б, `image/png`, `access-control-allow-origin: *`.
**Нюанс:** в ответе присутствует заголовок `x-blocked: Access denied. See https://operations.osmfoundation.org/policies/tiles/` — он приходит **всегда** (и с корректным User-Agent, и с `curl/8`, и без UA), при этом отдаётся валидный PNG 200. Трактовка: это не фактическая блокировка, но сигнал, что OSMF отслеживает нарушителей и может заблокировать.

Политика (https://operations.osmfoundation.org/policies/tiles/, прочитано):
- Обязательно: точный URL `https://tile.openstreetmap.org/{z}/{x}/{y}.png`; видимая атрибуция «© OpenStreetMap contributors»; **валидный User-Agent, идентифицирующий приложение** (например `MyTownMaps/1.4 (+https://example.org; contact@example.org)`); из WebView — валидный Referer; кэшировать тайлы по HTTP-заголовкам (или ≥ 7 дней).
- Запрещено: массовая выкачка/предзагрузка тайлов, `Cache-Control: no-cache` по умолчанию, HTTP вместо HTTPS, маскировка под чужой User-Agent или использование дефолтного UA библиотеки.
- Рекомендуется: не хардкодить URL, добавить ссылку «Report a map issue», контактный email в описании приложения, HTTP/2.
- **Для личного приложения без ключа допустимо**, если: свой UA, атрибуция, локальный кэш, без предзагрузки. SLA нет, доступ «best effort», могут заблокировать без предупреждения.

Альтернативы без ключа (проверены 200 OK):
| URL | Статус |
|---|---|
| `https://tile.opentopomap.org/{z}/{x}/{y}.png` | 200, 51 993 Б (тоже требует атрибуции, CC-BY-SA) |
| `https://basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}.png` | 200, 2 049 Б (CARTO; для некоммерческого — ок, требует указания CARTO + OSM) |
| `https://a.basemaps.cartocdn.com/light_all/{z}/{x}/{y}.png` | 200 |
| `https://tiles.stadiamaps.com/tiles/alidade_smooth/{z}/{x}/{y}.png` | **401** — требует ключ/домен |

---

## 7. WMO weather codes (Open-Meteo)

API возвращает только числовой код, описание — на клиенте. Таблица (из https://open-meteo.com/en/docs):

| Код | EN | RU (предложение перевода) |
|---|---|---|
| 0 | Clear sky | Ясно |
| 1 | Mainly clear | Преимущественно ясно |
| 2 | Partly cloudy | Переменная облачность |
| 3 | Overcast | Пасмурно |
| 45 | Fog | Туман |
| 48 | Depositing rime fog | Туман с изморозью |
| 51 | Light drizzle | Слабая морось |
| 53 | Moderate drizzle | Умеренная морось |
| 55 | Dense drizzle | Сильная морось |
| 56 | Light freezing drizzle | Слабая ледяная морось |
| 57 | Dense freezing drizzle | Сильная ледяная морось |
| 61 | Slight rain | Небольшой дождь |
| 63 | Moderate rain | Умеренный дождь |
| 65 | Heavy rain | Сильный дождь |
| 66 | Light freezing rain | Слабый ледяной дождь |
| 67 | Heavy freezing rain | Сильный ледяной дождь |
| 71 | Slight snowfall | Небольшой снег |
| 73 | Moderate snowfall | Умеренный снег |
| 75 | Heavy snowfall | Сильный снег |
| 77 | Snow grains | Снежная крупа |
| 80 | Slight rain showers | Слабый ливень |
| 81 | Moderate rain showers | Умеренный ливень |
| 82 | Violent rain showers | Сильный ливень |
| 85 | Slight snow showers | Слабый снегопад |
| 86 | Heavy snow showers | Сильный снегопад |
| 95 | Thunderstorm | Гроза |
| 96 | Thunderstorm with slight hail | Гроза с небольшим градом |
| 99 | Thunderstorm with heavy hail | Гроза с сильным градом |

Примечание из документации: коды 96 и 99 отдают только модели с явным прогнозом града (DWD ICON, UKMO); остальные модели дают 95/97.
Для ночных иконок Open-Meteo даёт `is_day` (0/1) — переключать иконку по нему.

---

## Что НЕ работает / требует ключа
- `https://geo.weather.gc.ca/geomet` **WMTS** (`service=WMTS&request=GetCapabilities`) → HTTP 500. Только WMS.
- **RainViewer nowcast** — `radar.nowcast` пуст (0 кадров), `satellite.infrared` пуст. Только `radar.past` (13 кадров / 2 ч).
- **Open-Meteo AQHI** (`canadian_aqi_plus`) → ошибка `Invalid value`. Канадский AQHI брать из ECCC `aqhi-observations-realtime`.
- **ECCC weather-alerts CQL-фильтр** `filter=status_en='issued'` (и `filter-lang=cql-text`) → `numberMatched: 0`. Фильтровать на клиенте.
- **Stadia Maps** тайлы → 401 (нужен ключ).
- OSM-тайлы отдают заголовок `x-blocked: Access denied...` (не блокирует, но нарушать политику нельзя).
- Не проверялось: реальные лимиты запросов Open-Meteo (rate limit по IP), работа в WebView (Referer), содержимое `warnings.alertColourLevel`/`warnings.priority` в citypage.
