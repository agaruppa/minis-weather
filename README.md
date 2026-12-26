# Minis Weather

Погода для Android: текущая погода, почасовой график, прогноз на 10 дней, радар осадков на карте, официальные канадские предупреждения и виджет на рабочий стол.

Package: `com.minis.weather` · Версия 1.0.2 (versionCode 3) · minSdk 26 (Android 8.0), targetSdk 35 · Лицензия GPL-3.0-only.

---

## Что умеет

- **Погода сейчас** — крупная температура, состояние, «ощущается как», максимум/минимум дня.
- **Почасовой график** на 24 часа (Canvas): кривая температуры, значки состояния, столбики осадков.
- **10 дней** — дневные максимумы и минимумы, вероятность осадков, состояние.
- **Детали**: ветер и порывы, осадки, давление, УФ-индекс, видимость, влажность, облачность, восход/закат, AQHI.
- **Официальные предупреждения ECCC** — баннер на главном экране, по нажатию полный текст: тип, важность, публикация, окончание, регион; если предупреждений несколько — список.
- **Официальный прогноз Environment Canada** — блок «Официально от ECCC» (текущие условия и текст прогноза ближайшей станции).
- **Карта** — OpenStreetMap + радар осадков ECCC GeoMet WMS (`RADAR_1KM_RRAI` дождь + `RADAR_1KM_RSNO` снег): одна картинка GetMap на кадр на видимый экстент (`imageOverlay`, размер = css × devicePixelRatio, `INTERPOLATION=TRUE`), 12 последних кадров с шагом 6 минут, предзагрузка, ровная анимация (play/pause, перемотка). Предупреждения ECCC полигонами. Тёмная и светлая подложка под тему.
- **Города** — до 5 сохранённых городов плюс текущее местоположение, поиск по названию.
- **Виджет** — плоская строка в стиле SysLine: температура, «ощущается», состояние, макс/мин, ветер, осадки, влажность, AQHI, предупреждения (галочками в настройках), выбор шрифта, размера, сдвига, выравнивания и интервала обновления. Тап — открыть приложение, тап по правой кромке (шестерёнка) — настройки виджета. Значок текущей погоды — цветной PNG по WMO-коду, значок предупреждения (PNG) окрашен по важности; в тексте символ «⚠» не дублируется.
- **Уведомление «скоро дождь»** — по 15-минутному прогнозу осадков; одно уведомление на событие, переключатель и порог в настройках.
- **Тема** — 8 пресетов (Minis, Graphite, Midnight, OLED, Warm, Cool, Dynamic, Custom), автоматический режим по теме лончера Minis Launcher (`io.github.agaruppa.minislauncher.theme`), откат на системную полярность. Цвет текста подбирается по контрасту автоматически.
- **Единицы измерения** — «Канадская (метрическая)» по умолчанию (°C, км/ч, мм, кПа, км, см) и «Имперская (США)» (°F, миль/ч, дюймы, inHg, мили). Переключение действует на все экраны и на текст виджета.

---

## Источники данных и благодарности

Приложение бесплатное, без рекламы и без аккаунтов. Все данные берутся из открытых источников.

| Источник | Что даёт | Лицензия / атрибуция |
|---|---|---|
| **Environment and Climate Change Canada (ECCC)** — `api.weather.gc.ca`, GeoMet | Официальные предупреждения о погоде (weather alerts), официальный прогноз и текущие условия (citypageweather-realtime), канадский индекс качества воздуха AQHI, резервный слой радара | Open Government Licence – Canada; содержит информацию, предоставленную Environment and Climate Change Canada |
| **Open-Meteo** — `api.open-meteo.com`, `geocoding-api.open-meteo.com` | Прогноз, почасовой и 10-дневный, 15-минутные осадки, поиск городов, качество воздуха | CC BY 4.0, атрибуция: [Open-Meteo.com](https://open-meteo.com/) |
| **ECCC GeoMet WMS** — `geo.weather.gc.ca/geomet` | Кадры радара осадков, прогноз радара на час (слои `*PrecipRate-Extrapolation`) и контур покрытия радаров (`RADAR_COVERAGE_*.INV`) для карты (1.0.15: единственный источник, RainViewer убран) | Open Government Licence – Canada |
| **OpenStreetMap** | Базовая карта | © OpenStreetMap contributors, ODbL |
| **Leaflet 1.9.4** | Библиотека карт (локально в APK) | BSD-2-Clause |

**Важно про Канаду.** Предупреждения Environment Canada, официальный прогноз и индекс AQHI относятся к Канаде: предупреждения и AQHI приходят только для канадских точек, официальный прогноз — для ближайшей канадской станции. Прогноз от Open-Meteo работает по всему миру, поэтому приложение годится для любого города, но «официальный» блок и предупреждения будут пустыми за пределами Канады.

---

## Установка

### Изменения 1.0.23 (versionCode 24)
- Новая адаптивная и монохромная иконка из набора Minis App Suite (с кленовым листом) и обновлённая иконка заголовка.

### Изменения 1.0.22 (versionCode 23)

Виджет: иконка состояния снова просто увеличивается и накладывается поверх карточки.

- **Растущий слот убран.** В 1.0.20–1.0.21 на API 31+ слот иконки (`iconCol`) и сам
  `conditionIcon` растягивались через `setViewLayoutWidth/Height` до `44 dp × масштаб`,
  текст сдвигался вправо, а на 250 % иконка выходила за пределы ячейки лончера и
  обрезалась краем виджета. Теперь слот всегда фиксированный 44 dp, а размер иконки
  (ползунок 100–250 %, дефолт 115 %) задаётся только `setScaleX/setScaleY` вокруг
  центра картинки — она накладывается поверх содержимого виджета и может выходить за
  его границы. Текст, шестерёнка и размеры виджета не меняются.
- **Обрезка снята**: `clipChildren=false` / `clipToPadding=false` в `widget_weather.xml`
  и `widget_weather_img.xml` (корень и контейнер `iconCol`) сохранены; вычет `ICON_DP`
  из ширины текста в `textBitmap` не изменился.
- **Бейдж предупреждения** `▲` по-прежнему растёт вместе с иконкой (`10 sp × масштаб`)
  и едет с ней (translationX/Y), текст не сдвигает.
- **Превью в настройках** приведено к тому же: слот фиксированный 44 dp (`iconLp()`),
  иконка масштабируется `setScaleX/Y = iconScale`.
- **`widget_info.xml`** вернулся к компактному размеру: `minHeight 56dp`,
  `targetCellHeight 1`; `targetCellWidth 4`, `previewLayout`, `previewImage` и
  `description` на месте.
- **Тесты** (`tools/SelfTest.java`, секция W/Z): проверки растущего слота заменены на
  проверку его отсутствия — в `WeatherWidget` нет `setViewLayoutWidth`, слот 44 dp,
  `setScaleX/Y = iconScale`, `clipChildren=false` в обеих разметках, `minHeight 56dp`.

### Изменения 1.0.21 (versionCode 22)

Настройки из шести разделов и закрытие находок ревизии интерфейса (P1/P2/P3).

- **Настройки — 6 разделов** (`SettingsActivity`): «Главная», «Виджет», «Карта и радар»,
  «Кровля и инспекция», «Оформление», «Обновление и сеть»; у каждого заголовок с иконкой
  24 dp (`Ui.sectionTitle(ctx, palette, res, iconRes)`). Строка раздела: иконка 24 dp →
  заголовок 16 sp → подзаголовок 14 sp со значением (maxLines 2) → справа один контрол
  (Switch / значение / шеврон `›`). Шаг между разделами 20 dp, поля 16 dp.
  Живое превью виджета переехало первым элементом в раздел «Виджет».
  Все прежние ключи `Store` и обработчики сохранены.
- **«Диагностика и сброс»** — вложенный пункт внизу раздела «Обновление и сеть»
  (свёрнут, шеврон): очистка кэша (`Store.cachePurgeOld(0)`), диагностика GeoMet
  (`Fetchers.geometRadar` в фоне: кадры радара, прогноз, `fromCaps`), сброс раздела
  к значениям по умолчанию (города, единицы и геолокация не трогаются).
- **P1**: подпись температуры на `HourlyChart` больше не затирается иконкой (иконка —
  в верхней полосе, подпись прижимается ниже, `Paint.FontMetrics`); нижние панели
  Main/Settings/Day/City/Alert получают инсеты по панелям (образец `MapActivity`):
  `Ui.applyWindow` отдаёт контенту только `EDGE_SIDES`, шапки — `EDGE_TOP`, таб-бар и
  списки — `EDGE_BOTTOM`; таб-бар главной — плоская панель во всю ширину
  (`Ui.flatPanel`), не скруглённая карточка; `SeekBar` радара красится палитрой
  (`setProgressTintList` / `setThumbTintList` / `setProgressBackgroundTintList`).
- **P2**: один заголовок секции (`Ui.sectionTitle`, кегль `section_title_sp`), строки
  настроек с иконками и одним контролом, `M3Switch` — кликабельна вся строка и роль
  switch для TalkBack, `M3Slider` 48 dp + роль slider (`RangeInfo`), строки дней 48 dp
  (`day_row_min_height`), `HourlyChart` берёт цвет осадков из `Palette.precip` и пишет
  текст в sp, ссылки «О программе» с рябью и иконкой, шестерёнка виджета 48 dp +
  `contentDescription`, `widget_info`: `previewLayout`/`previewImage`/`description`,
  удалены неиспользуемый `item_slider.xml` и мёртвые цвета.
- **P3/мелочи**: `ButtonSpec.PAD_H_DP` 20 → 16 dp, убраны дубли `setGravity`, кегли
  карты — токенами (`caption_sp`, `label_sp`), `dayTitle` в две строки, javadoc
  `Store.widgetIconSize` 100..250, обновлён комментарий про бейдж в `WeatherWidget`.
- **Тесты**: добавлены проверки Z1–Z14 (разделы настроек, инсеты, таб-бар, SeekBar tint,
  HourlyChart, строки дней, M3Switch/M3Slider, widget_info); прежние проверки сохранены.

### Изменения 1.0.20 (versionCode 21)

Карта, радар GeoMet, иконка виджета до 250 %.

- **Шапка карты** перестроена: «Назад» — слева рядом с заголовком Radar, справа ровно три
  компактных действия в одну линию — скорость (чип `0.5×`), обновить, слои (`≡`).
  Одна высота 44 dp, зазор 8 dp, скругление 12 dp (у чипа — pill), плоская заливка чуть
  светлее панели, без рамки и без elevation; глифы 24 sp одного размера (зум ± тоже).
  Заголовок с ellipsize — на 360 dp ничего не сжимается и не обрезается.
- **Токены** (`res/values/dimens.xml`, `res/values/colors.xml`): `toolbar_btn_height` 44 dp,
  `toolbar_btn_gap` 8 dp, `toolbar_btn_radius` 12 dp, `toolbar_icon_glyph` 24 sp, поле 16 dp,
  цвета поверхностей/контейнеров. `ButtonSpec.toolbarFill/toolbarTextColor` +
  `Buttons.applyToolbar(view, palette, chip)` — расширение существующей системы
  Buttons/ButtonSpec/Radii (роли PRIMARY/TONAL/TEXT не менялись).
- **Легенда** по умолчанию свёрнута в компактную плашку, зона нажатия ≥ 48 dp, тап
  разворачивает; раскрытая на 360 dp не перекрывает атрибуцию Leaflet. Пара
  (layer, style, units) идёт из одного источника (`MapLayers` → `LegendUrls` → `map.js`),
  поэтому при переключении дождь/снег подпись и картинка легенды не залипают.
- **Радар GeoMet** (`map.js`): debounce 300 мс на `moveend`/`zoomend` — один запрос на
  финальный экстент, во время жеста кадры не предзагружаются; потолок `dpr = min(devicePixelRatio, 2)`
  и потолок длинной стороны картинки; ключ кэша
  `<provider>:<layer>:<style>:<time>:<w>x<h>:<bbox_hash>` (`RadarCache.frameKey`);
  `INTERPOLATION=TRUE` не передаётся для `Lightning_2.5km_Density` и `Current-Alerts`,
  `TIME` — для `Current-Alerts`; устаревший ответ GetFeatureInfo отбрасывается (другой тап
  или смена кадра не перезаписывают плашку); у прогнозных кадров бейдж режима
  `Forecast` / `+12m…+72m`, разделитель «now» на таймлайне и чуть меньшая непрозрачность;
  `reference_time` — только для свежести, ключи — по `time`.
- **Иконка виджета** — ползунок 100–250 % (дефолт 115 %), `WidgetIcon.SIZE_MAX = 250`,
  `WidgetIconDraw.MAX_PX = 768`. Слот иконки масштабируется по-настоящему: на API 31+
  через `RemoteViews.setViewLayoutWidth/Height` (44 dp × scale, вместе с колонкой),
  на 26–30 — `setScaleX/Y`; бейдж «▲» растёт вместе с иконкой, слот не наезжает на текст.
  `widget_info.xml` (`minHeight`, `targetCellHeight`) и превью в настройках соответствуют.
  Набор `cond_*.png` перегенерирован: xxhdpi 330 px, xxxhdpi 440 px (было 192/256) —
  при 250 % на xxxhdpi нужно ~440 px.
- **Главный экран** — крупная иконка текущей погоды рядом с температурой.
- **Выбор города** — тап по строке делает город активным (галочка у активного),
  «Удалить» стало иконкой корзины (48 dp) вместо текста.

### Изменения 1.0.19 (versionCode 20)

Новый набор значков погоды.

- Значки условий заменены на цветной растровый набор владельца (20 PNG 256×256 с прозрачностью,
  вырезаны из листа владельца). Исходники лежат в `tools/icons-manila2/`, сборка значков —
  `python3 tools/make_cond_icons.py`: он нормализует каждый значок (обрезка прозрачных полей,
  непрозрачный бокс = 68/72 канвы, по центру) и пишет 12 значков в 5 плотностей
  (mdpi 64, hdpi 96, xhdpi 128, xxhdpi 192, xxxhdpi 256 — база 64 dp, xxxhdpi = 256 px).
- Маппинг групп WMO → файлы набора:

  | слот | файл набора |
  |---|---|
  | cond_sun | sunny (ночью — clear_night) |
  | cond_sun_cloud | partly_cloudy (ночью — cloudy_night) |
  | cond_cloud | cloudy |
  | cond_fog | fog |
  | cond_drizzle | light_rain |
  | cond_drizzle_ice | sleet |
  | cond_rain | rain |
  | cond_rain_ice | hail |
  | cond_snow | snow |
  | cond_storm | thunderstorm |

  Не задействованы 8 файлов набора: mostly_sunny, mostly_cloudy, overcast, heavy_rain, showers,
  rain_thunder, light_snow, windy — в приложении 10 групп значков, отдельной градации по коду WMO нет.
- День и ночь: `Wmo.condIconName(code, isDay)` / `Wmo.condDrawable(code, isDay)` /
  `Wmo.condDrawableForGroup(group, isDay)`. Ночью ясная погода — `cond_clear_night`,
  малооблачная — `cond_cloudy_night`. Знание о ночи есть только у текущей погоды (`WeatherNow.isDay`),
  поэтому ночные значки используются в виджете и в превью настроек; в почасовом графике и списке
  дней — всегда дневные (у почасовых точек `is_day` не парсится).
- Виджет: `WidgetIconDraw` больше не рисует векторные глифы `wicon_*.xml` (удалены из
  `app/res/drawable/`), а кладёт в битмап нужный PNG набора через `Wmo.condDrawable(weatherCode, isDay)`
  с фильтрацией при масштабе. Размер, выступ, прозрачность и сдвиг текста из `WidgetIcon` не менялись;
  значки цветные и палитрой темы не тонируются, текст и фон виджета прежние.
- `ui/WeatherIcon` (иконки в почасовом графике, списке дней и на экране дня) тоже переведён на
  растровый набор: `Wmo.condDrawableForGroup(group, isDay)` + `Drawable.draw`, ресурсы получает
  через `WeatherIcon.init(this)` в `App.onCreate`.
- Тесты: `tools/SelfTest.java` — секция «43. 1.0.19» (X1–X12: день/ночь в Wmo, все 12 значков во всех
  5 плотностях, размеры 64/96/128/192/256 px, непустые и цветные PNG, виджет/превью/Canvas на растре,
  исходники в `tools/icons-manila2`, версия и UA), плюс правки A7, S13–S15, U22b–U22d, версии подняты
  до 1.0.19 / versionCode 20. `User-Agent` — `MinisWeather/1.0.19`.

### Изменения 1.0.18 (versionCode 19)

Экран карты по замечаниям владельца: кнопки, слои, легенда, значение в точке.

- **Кнопки убраны с карты.** `btnSpeed` и `btnLayers` переехали в шапку (`mapHeader`, справа, компактные
  48×48dp): раньше они лежали детьми `mapBox` поверх WebView и закрывали радар. Карта занимает всю
  область под шапкой без перекрытий.
- **Слои — один за раз, видно какой.** Меню слоёв — `RadioButton` на строку плюс подсказка «Один слой за раз»;
  имя активного слоя — на панели легенды и в `contentDescription` кнопки слоёв. При переключении старый слой
  снимается СРАЗУ (`map.js`: `ensureSingle`/`ensureCoverage` удаляют прежний оверлей до загрузки нового) —
  больше нет наложения «старый виден под новым».
- **Легенда активного слоя.** В левом нижнем углу карты — компактная полупрозрачная панель (имя слоя + PNG-шкала
  GeoMet `GetLegendGraphic`, `SLD_VERSION=1.1.0`, `STYLE=` всегда явно: ветер `WINDSPEEDKMH-LINEAR`, порывы
  `GUST_MS2KMH-LINEAR`, осадки `PRECIPMM-LINEAR`, молнии `Lightning`, радар `Radar-Rain`/`Radar-Snow`,
  предупреждения — легенда категорий `Current-Alerts`). Тап по панели — свернуть/развернуть; при смене слоя
  легенда меняется (старая картинка снимается сразу). Кэш: память (`legendMem`) + диск (`cacheDir`, 7 суток).
- **Значение в точке.** Тап по карте → `GetFeatureInfo` активного слоя (`CRS=EPSG:3857`, `WIDTH/HEIGHT` =
  css × devicePixelRatio, `I`/`J` — пиксель запроса по доле точки в видимом экстенте, `STYLE=` тот же, что у
  слоя, `TIME` для слоёв со временем) → маленькая плашка внизу карты: «Ветер: 13 км/ч», «Порывы: 62 км/ч»,
  «Осадки: 0.0 мм», «Радар: 0.1 мм/ч», «Молнии: нет гроз», для предупреждений — `alert_text_en` (до 160 знаков).
  Один тап — один запрос, сеть и разбор только в `App.pool()`, ошибки молча дают «нет данных».
- **Код.** Новые чистые Java-классы `radar/LegendUrls.java` (URL и выбор STYLE легенды, кодирование параметров)
  и `radar/PointValues.java` (URL GetFeatureInfo, пиксели запроса, разбор ответа и единицы) — без `android.*`,
  проверяются тестами без устройства. `MapActivity`: `setupLegend`/`updateLegend`/`showLegend`/`toggleLegend`,
  `Bridge.pointQuery` → `pointText` → `formatPoint`. Строк +13 в `values` и `values-ru` (282/282).
- Тесты: `tools/LayersTest.java` — секция «1.0.18» (L1–L27: URL легенды и GFI, выбор STYLE, экранирование,
  пиксели, разбор ответов GeoMet, отсутствие сети в UI-пути по исходнику, кнопки в шапке, мгновенное снятие
  слоя, RadioButton); `tools/SelfTest.java` — версии подняты до 1.0.18 / versionCode 19, паритет строк 282/282.
  `User-Agent` — `MinisWeather/1.0.18`.

### Изменения 1.0.17 (versionCode 18)

Падение настроек, тормоза, инсеты и настройка иконки виджета. Слиты две независимые ветки правок 1.0.17.

- **Падение на ползунке «Интервал обновления» (1.0.16)**: подпись-значение искали как `getChildAt(1)` и кастовали
  в `TextView` — на вложенном `LinearLayout` это давало `ClassCastException`/NPE на первом же движении.
  Теперь в `SettingsActivity` типизированный холдер `Row { view, title, subtitle }` (`rowHolder()`), подпись
  помечается тегом и правится через `setRowSubtitle(row, text)` — без индексов детей и кастов.
- **Тормоза экрана настроек**: обработчики ползунков/сегментов звали `WeatherWidget.updateAll()` и
  `refreshPreview()` синхронно на каждый шаг. Теперь одна точка входа `applyWidgetChange()`: виджет —
  `WidgetUpdater.schedule(this)` (debounce 400 мс + фоновый поток), превью — один раз на серию изменений
  (тот же debounce в UI-потоке), `onStop` снимает отложенные задачи.
- **Тормоза в остальном приложении**: `ThemeManager.refreshAsync` — TTL 20 с для фоновой сверки с провайдером
  лончера (`VERIFY_TTL_MS`); `AppFont` кэширует производные начертания и не дёргает `invalidate()` на каждом view;
  `MapActivity` кэширует готовый GeoMet-JSON (`geomet()`, 60 с), читает снежный радар в фоне, тик радара не
  трогает `setMax`/`setText` без изменений; `assets/map/map.js` `flipTo()` переключает только два слоя вместо обхода
  всех; в debug включён `StrictMode` (`detectAll().penaltyLog()`).
- **Edge-to-edge (Android 15+)**: `Ui.applyWindow` сначала включает `setDecorFitsSystemWindows(false)` (API 30+,
  класс `Edge30`; ниже — `SYSTEM_UI_FLAG_LAYOUT_*`), затем слушатель; новый `Ui.applyInsets(View, int edges)` с масками
  `EDGE_TOP / EDGE_BOTTOM / EDGE_SIDES` сохраняет базовый padding вьюхи и не потребляет инсеты (`requestApplyInsets()`).
  Карта: шапка — `EDGE_TOP`, нижняя панель — `EDGE_BOTTOM`, контейнер — `EDGE_SIDES`; иконочные кнопки (`Buttons`)
  больше не получают боковой padding 20 dp — глиф не обрезается.
- **Иконка виджета — пять настроек** (секция «Виджет»): «Размер иконки» 100–150 % (дефолт 115),
  **«Выступ влево»** 0–32 dp (дефолт 16), **«Иконка вверх/вниз»** −16…+32 dp (дефолт 0, плюс — вверх),
  «Прозрачность» 50–100 % (дефолт 85), **«Сдвиг текста»** −24…+24 dp (шаг 4, дефолт 0; вправо — отступом слева,
  влево — `translationX`). Прежний единый «Выступ» разделён на две оси; старый ключ prefs `w_icon_out` читается
  как значение по умолчанию для обеих (настройка 1.0.16 не теряется), новые ключи — `w_icon_out_x`, `w_icon_out_y`,
  `w_text_shift` (`data/Store.java`, границы и дефолты — `widget/WidgetIcon.java`: `clampOutX/clampOutY/clampText`).
- **Векторная иконка состояния** в виджете и в превью настроек: 7 векторов `res/drawable/wicon_*.xml`
  (clear/partly/cloudy/rain/snow/fog/storm) + `widget/WidgetIconDraw.java` (`render`, `pxFor`) — один и тот же
  глиф в виджете и в живом превью (превью больше не берёт PNG из `Wmo.condDrawable`).
- **Слои карты** (кнопка слоёв на карте, выбор в prefs `map_layer`): «Радар» (по умолчанию, как в 1.0.15),
  «Ветер» (`HRDPS.CONTINENTAL_WSPD`), «Порывы» (`HRDPS.CONTINENTAL_WGE`), «Осадки»
  (`HRDPS.CONTINENTAL.DIAG_PR_PT1H`), «Молнии» (`Lightning_2.5km_Density`), «Предупреждения» (`Current-Alerts`) —
  всё ECCC GeoMet WMS. `INTERPOLATION=TRUE` разрешён только радару; предупреждения — живой слой без `TIME`;
  у каждого слоя свой кэш GetCapabilities; нормализация мусора в prefs → «Радар» (`MapLayers`).
- Тесты: `tools/SelfTest.java` — секции «36. 1.0.17» (U30–U40) и «41. 1.0.17» (V1–V14) плюс U18a/U18b/U19a/U20a/U21a/U22a–d;
  `tools/LayersTest.java` (слои карты), `tools/RadarTest.java` (модуль радара). `User-Agent` — `MinisWeather/1.0.17`.

### Изменения 1.0.16 (versionCode 17)

Главная страница и иконка виджета.

- **Плашка «Окно для работы на кровле»** на главной: по почасовому прогнозу на ближайшие 24 часа ищется
  ближайший непрерывный отрезок, когда ветер не выше порога и вероятность осадков не выше порога.
  Текст: «Можно работать сейчас» / «Окно сегодня 14:00–17:00» / «Ближайшее окно завтра 09:00–12:00» /
  «Окна нет в ближайшие 24 часа». Логика — чистая Java без `android.*`: `app/src/com/minis/weather/roof/RoofWindow.java`
  (`find`, `good`, `format`, `hm`), поэтому проверяется юнит-тестом. Тап по плашке открывает подробности сегодняшнего дня.
  Пороги — в настройках, раздел «Кровля»: «Порывы до, км/ч» (5–80, дефолт 30) и «Осадки до, %» (0–100, дефолт 20).
  Считается именно по **порывам**: в hourly-запрос Open-Meteo добавлен `wind_gusts_10m`
  (`Fetchers.java`), поле `Models.HourPoint.gustKmh` заполняется в `Parse.java`. Если в кэше лежит старый ответ
  без порывов (`gustKmh == 0`), `RoofWindow.gustOf()` подставляет скорость ветра `wind_speed_10m` — порыв не может
  быть меньше средней скорости, так что оценка остаётся консервативной.
- **Порывы и осадки — наверх**: под температурой/состоянием две чип-плашки «Порывы 12 км/ч» и «Осадки 0 мм»
  (цвета из палитры лончера: `palette.surfaceVariant` + `palette.text`, без статических цветов); в блоке
  «Подробности» строки ветра (с порывами) и осадков остались.
- **Pull-to-refresh** без новых зависимостей (проект без Gradle/AndroidX): свой `app/src/com/minis/weather/ui/PullScrollView.java`
  (наследник `ScrollView`, порог — `ViewConfiguration.getScaledTouchSlop()`, дистанция срабатывания 72 dp) плюс
  индикатор `refreshHint` в `activity_main.xml`. Строка «обновлено N мин назад» (`updated_just/updated_min/updated_hour`)
  считается по `forecast.fetchedAt` через чистые `Fmt.ageBucket/ageValue` и обновляется при каждом показе/обновлении.
- **Крупная иконка виджета** (ориентир — HTC Manila, но не буквально): иконка состояния слева, полупрозрачная,
  выходит за верхний и левый край карточки. В `RemoteViews` это `setScaleX/setScaleY` (размер),
  `setAlpha` (прозрачность) и `setTranslationX/Y` с отрицательным смещением (выступ) — метод `setFloat` работает
  на API 26+, в отличие от `setViewLayoutWidth` (только API 31). Слот `iconCol` в разметке фиксированный — 44 dp
  (`ICON_DP = 44`), поэтому текст и шестерёнка не съезжают ни при выступе 0, ни при 32. Бейдж предупреждения едет
  вместе с иконкой, но не масштабируется. `clipChildren=false` в `widget_weather.xml` / `widget_weather_img.xml`;
  в чужих лончерах выступ обрезается по границе виджета — это ожидаемо.
  Настройки в секции «Виджет»: «Размер иконки» 100–150 % (дефолт 115), «Выступ» 0–32 dp (дефолт 16),
  «Прозрачность» 50–100 % (дефолт 85). Границы и дефолты — в чистом `app/src/com/minis/weather/widget/WidgetIcon.java`
  (`clampSize/clampOut/clampAlpha/scale/alpha/outPx`), ключи prefs — `w_icon_size`, `w_icon_out`, `w_icon_alpha`
  (пороги кровли — `roof_gust_kmh`, `roof_precip_pct`). Значения применяются сразу: `WeatherWidget.updateAll` +
  перерисовка превью настроек (живой масштаб/прозрачность/выступ на превью-карточке).
- Тесты: новые проверки U1–U29 в `tools/SelfTest.java` (окно кровли на синтетических почасовых рядах по порывам,
  границы порогов, фолбэк на скорость ветра при старом кэше, горизонт 24 часа, смещение пояса, `wind_gusts_10m`
  в запросе/модели/парсере, `WidgetIcon`, `Fmt.ageBucket`, проверки исходников и разметок).

### Изменения 1.0.15 (versionCode 16)

Радар переделан по официальной документации GeoMet/WMS/Leaflet и вынесен в отдельный модуль.

- **Модуль `app/src/com/minis/weather/radar/`** (чистый Java, без `android.*`): `RadarUrls` (сборка URL GetMap/GetCapabilities),
  `RadarFrames` (разбор `Dimension` — start/end/PT6M + `default`, отбрасывание будущих кадров, выборка последних N,
  fallback-сетка от now с шагом 6 мин), `RadarCache` (TTL GetCapabilities ≤ 6 минут по `Cache-Control: max-age=360`,
  протухший кэш не даёт времён кадров). Свои тесты — `tools/RadarTest.java` (113 проверок на реальных фикстурах
  `tools/fixtures/geomet_caps_rrai.xml`, `geomet_caps_fc_rain.xml`, `geomet_caps_fc_snow.xml`,
  `geomet_caps_coverage_rain.xml`), запускаются отдельным гейтом из `tools/test.sh` (упал RadarTest — test.sh
  возвращает ненулевой код).
- **Пиксельность исправлена**: было `WIDTH=256&HEIGHT=256` фиксированно (WebView растягивал тайл в ~3 CSS-пикселя);
  стало `WIDTH=round(cssW×dpr)`, `HEIGHT=round(cssH×dpr)` — физические пиксели экрана, плюс `INTERPOLATION=TRUE`
  (ресемплинг на сервере GeoMet).
- **Время кадра «08:24» при текущем 12:19 исправлено**: TTL кэша GetCapabilities был 6 часов, окно `Dimension` протухало;
  стало 6 минут (по `max-age=360`), при устаревшем кэше — перезапрос, при отсутствии сети — последний известный ответ
  не старше 45 минут; кадр старше часа считается протухшим и заменяется сеткой от текущего времени.
- **Рывки анимации**: сетка тайлов WMS и `detectRetina` на радаре убраны (политика GeoMet запрещает пакетную загрузку
  тайлов), вместо них — одна картинка на кадр на видимый экстент; кадры предзагружаются, переключение только на
  загруженный кадр, ровный `setInterval`; при смене экстента (`moveend`/`zoomend`, дебаунс 350 мс) старые картинки
  держатся до готовности новых; при ошибке загрузки кадра — перезапрос `Dimension` (`MW.geometRefresh`, не чаще раза в минуту).
- **Прогноз радара на час вперёд (экстраполяция GeoMet)**: слои `Radar_1km_RainPrecipRate-Extrapolation`
  и `Radar_1km_SnowPrecipRate-Extrapolation` (стили `Radar-Rain` / `Radar-Snow`), `Dimension name="time"` —
  `default` = первый (текущий) кадр, окно +72 мин, шаг 6 мин (13 кадров). Второй `Dimension name="reference_time"`
  не используется: `TIME` берётся только из первого. Кадры прогноза идут в анимации ПОСЛЕ последнего наблюдённого,
  совпадающий кадр на стыке отбрасывается (`RadarFrames.forecastFrames`), дождь → дождевой слой, снег → снежный.
  В подписи кадра прогноз помечается `· прогноз` (`R.string.radar_forecast_tag`).
- **Контур покрытия радаров**: слой `RADAR_COVERAGE_RRAI.INV`, стиль по теме — `Radar-Coverage_Inv-LightGray`
  (светлая) / `Radar-Coverage_Inv-DarkGray` (тёмная; серый 165,165,165,128 — на тёмной карте читается лучше).
  Отдельный слой поверх радарной картинки и ПОД предупреждениями/маркером (`zIndex` 5 против 6+ у предупреждений).
  Запрашивается один раз на экстент/зум/тему (`bbox+zoom+style`), не на каждый кадр; `TIME` = время покрытия
  (`default` слоя покрытия, у него нет будущих кадров). Тумблер — «Настройки → Радар → Контур покрытия радаров»
  (prefs `radar_coverage`, по умолчанию включён).
- Вендорский `INTERPOLATION=TRUE` к слою покрытия НЕ применяется: живой сервис отвечает на него
  `ServiceException` (проверено, см. `tools/live_radar_check.sh`) — у покрытия плоская заливка, ресемплинг не нужен.
- `User-Agent` — `MinisWeather/1.0.15 (Android; com.minis.weather; radar-map)` (политика GeoMet требует осмысленный UA).
- Живая проверка: `sh tools/live_radar_check.sh` (в тестовый гейт не входит; проверяет также прогноз — последний
  кадр не раньше now+45 мин — и контур покрытия: PNG нужного размера с непрозрачными пикселями).

### Изменения 1.0.2 (versionCode 3)

- Иконка приложения заменена на новый набор владельца **icons-v2** (`/var/minis/shared/icon-suite/icons-v2`):
  цветная иконка `minis-weather-512.png`, глиф `minis-weather-glyph-512.png`, фон adaptive `#DDBD91`.
- Adaptive icon (`mipmap-anydpi-v26/ic_launcher.xml` и `ic_launcher_round.xml`): background — сплошной цвет
  `@color/ic_launcher_background` (`drawable/ic_launcher_background.xml`), foreground — иконка в safe zone 66/108 dp
  (108dp по плотностям, 432 px при xxxhdpi), monochrome — глиф из набора. Прежние per-density
  `mipmap-*/ic_launcher_bg.png` удалены.
- Legacy `mipmap-*/ic_launcher.png` и `ic_launcher_round.png` (48/72/96/144/192 px), иконка шапки
  `drawable-*/ic_header.png` (32 dp) перегенерированы из того же источника.
- Генератор — `tools/gen_icons_suite.py` (обёртка над общим `icon-suite/tools/gen_app_icons.py`).
- Больше ничего не менялось: имя пакета, подпись, поведение и тексты те же.

Готовый APK: `build/MinisWeather-1.0.2.apk`.

### Изменения 1.0.1 (versionCode 2)

- Исправлено падение при открытии настроек (`ClassCastException`: `previewBox` — FrameLayout, а поле было TextView); превью виджета теперь рисуется в контейнер как настоящая строка виджета (значок погоды + значок предупреждения + текст).
- Экран согласован с системными панелями (edge-to-edge, Android 15/16): `Ui.applyWindow` вешает `OnApplyWindowInsetsListener` — сверху status bar + display cutout, снизу navigation bar; иконки системных полос по яркости фона.
- Вкладки Weather/Map/Settings — полноценные кнопки: clickable/focusable, minHeight 48dp, равные доли ширины, рябь и выделение активной вкладки; клик-слушатель на самой кнопке. Зоны нажатия верхних кнопок и строк доведены до 48dp.
- 10-дневный список: колонки день / иконка / осадки / min / полоса / max разнесены, «Tomorrow» и «−4°» больше не наезжают на иконку и полосу.
- Карта: подложка OSM с `detectRetina`, радар — одна картинка GetMap на кадр на видимый экстент в физических пикселях (`css × dpr`) с `INTERPOLATION=TRUE` (1.0.15; сетка тайлов WMS и `detectRetina` на радаре убраны — политика GeoMet запрещает пакетную загрузку тайлов), `textZoom 100` у WebView.
- Виджет: убран дубль предупреждения (символ «⚠» в тексте), добавлен значок текущей погоды `conditionIcon` (10 цветных PNG по WMO-кодам).

Готовый APK версии 1.0.1: `build/MinisWeather-1.0.1.apk` (подписан ключом проекта, см. `signing/README.md`).

## Сборка

Без Gradle и AndroidX: только `javac`, `aapt2`, `d8`, `apksigner` (JDK 17).

```sh
sh app/build.sh            # собирает и подписывает build/MinisWeather-<version>.apk
sh tools/test.sh           # собирает, прогоняет RadarTest и SelfTest
python3 tools/gen_icons_suite.py   # иконки приложения из набора владельца icons-v2 (актуальный путь)
python3 tools/gen_res.py           # перегенерировать XML-ресурсы (осторожно: перезапишет правки)

`tools/gen_icons_owner.py` и `tools/gen_icons_alternative.py` — старые генераторы (иконка из `tools/icon/icon-source.jpg`
и нарисованный мотив); они перезаписывают adaptive-слои и после перехода на icons-v2 не используются.
```

Нужные инструменты: `/opt/android-sdk/build-tools/36.0.0`, `/opt/android-sdk/platforms/android-35/android.jar`, `/usr/lib/jvm/java-17-openjdk`. `zipalign` из build-tools собран под x86-64, поэтому выравнивание делает `tools/zipalign.py`.

## Тесты

`tools/SelfTest.java` — консольный прогон без устройства: разбор реальных ответов API из `tools/fixtures/`, табличный тест правила «скоро дождь», контраст текста во всех 8 темах, таблица кодов WMO, конвертация единиц, сверка ключей строк ru/en. `tools/RadarTest.java` — тесты модуля радара (`com.minis.weather.radar`) на фикстуре GetCapabilities. Оба запускает `sh tools/test.sh` (RadarTest — отдельный гейт). Итог последнего прогона: **RadarTest 73 ok, 0 провалов; SelfTest 498 ok, 0 провалов** (в т.ч. проверки версии 1.0.15).

## Структура

```
app/            исходники (src/com/minis/weather/...), res/, assets/, AndroidManifest.xml, build.sh
build/          собранный APK, превью иконки
tools/          SelfTest.java, test.sh, zipalign.py, gen_icons_owner.py, gen_res.py, fixtures/, icon/
signing/        keystore проекта и пароль-файл
DESIGN.md       проект; research-api.md — проверенные ответы API
```

---

# English

Minis Weather is a small Android weather app: current conditions, hourly chart, 10-day outlook, a rain radar map, official Canadian weather alerts and a home-screen widget.

- **Environment and Climate Change Canada (ECCC)** data is supported explicitly: official weather alerts, the official forecast and current conditions (citypageweather), and the Canadian AQHI air quality index. Alerts, the official forecast block and AQHI cover Canada only.
- **Open-Meteo** provides the worldwide forecast, hourly and 10-day data, 15-minute precipitation, city search and air quality (CC BY 4.0, attribution Open-Meteo.com).
- **Environment and Climate Change Canada (GeoMet WMS)** provides precipitation radar frames (RADAR_1KM_RRAI / RADAR_1KM_RSNO, Open Government Licence – Canada); **OpenStreetMap** (© OpenStreetMap contributors, ODbL) is the base map; **Leaflet** (BSD-2-Clause) draws the map.
- Units: Canadian metric by default (°C, km/h, mm, kPa, km, cm), imperial (US) optional (°F, mph, inches, inHg, miles); applies to every screen and to the widget text.
- No ads, no accounts, no tracking. GPL-3.0-only.

## Data sources and thanks

| Source | What it provides | Licence / attribution |
|---|---|---|
| Environment and Climate Change Canada (api.weather.gc.ca, GeoMet) | Official weather alerts, official forecast and current conditions, AQHI, radar fallback | Open Government Licence – Canada |
| Open-Meteo | Forecast, hourly, 10-day, 15-minute precipitation, geocoding, air quality | CC BY 4.0 — Open-Meteo.com |
| Environment and Climate Change Canada (GeoMet WMS) | Precipitation radar frames (RADAR_1KM_RRAI, RADAR_1KM_RSNO) | Open Government Licence – Canada |
| OpenStreetMap | Base map | © OpenStreetMap contributors, ODbL |
| Leaflet 1.9.4 | Map library | BSD-2-Clause |

Build: `sh app/build.sh` (JDK 17, aapt2/d8/apksigner, no Gradle/AndroidX). Tests: `sh tools/test.sh`.
