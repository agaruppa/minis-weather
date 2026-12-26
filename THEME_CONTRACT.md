# Контракт темы и шрифта Minis Launcher ↔ приложения

Единый документ для всех приложений владельца (Minis Weather, My News, My CRM и др.).
Поставщик данных — Minis Launcher (`io.github.agaruppa.minislauncher`), потребители — приложения.

## 1. Authority

```
content://io.github.agaruppa.minislauncher.theme
```

## 2. Цвета темы

`content://io.github.agaruppa.minislauncher.theme/v1/theme` — одна строка.

| колонка | тип | смысл |
|---|---|---|
| `theme_id` | TEXT | идентификатор темы (например `dark-teal`) |
| `theme_name` | TEXT | человекочитаемое имя |
| `bg` | INTEGER | фон (ARGB, `0xAARRGGBB`) |
| `surface` | INTEGER | поверхность карточки |
| `text` | INTEGER | основной текст |
| `muted` | INTEGER | вторичный текст |
| `accent` | INTEGER | акцент |
| `updated_at` | INTEGER | время изменения, мс эпохи |

`theme_id = "system"` (или пустая строка) — приложение использует свою палитру по умолчанию.

## 3. Шрифт

`content://io.github.agaruppa.minislauncher.theme/v1/font` — одна строка.

| колонка | тип | смысл |
|---|---|---|
| `font_id` | TEXT | идентификатор шрифта; `system` — системный шрифт |
| `font_name` | TEXT | имя шрифта для показа |
| `font_hash` | TEXT | sha256 файла TTF (нижний регистр, hex); пусто для `system` |
| `updated_at` | INTEGER | время изменения, мс эпохи |

`content://io.github.agaruppa.minislauncher.theme/v1/font/file` — поток TTF текущего шрифта:

```
ParcelFileDescriptor pfd = resolver.openFileDescriptor(uri, "r");   // "r", не "w"
InputStream in = new FileInputStream(pfd.getFileDescriptor());
```

Для `font_id = "system"`, отсутствующего файла и любых ошибок — `FileNotFoundException`.
Приложение обязано трактовать исключение как «шрифта нет» и молча откатиться.

## 4. Уведомления об изменениях

`notifyChange` приходит на:

- `content://io.github.agaruppa.minislauncher.theme` (общий URI — цвета и шрифт),
- `content://io.github.agaruppa.minislauncher.theme/v1/theme`,
- `content://io.github.agaruppa.minislauncher.theme/v1/font`.

Подписка: `ContentResolver.registerContentObserver(URI, true, observer)` на общий URI.

## 5. Правило кэша (одинаковое во всех приложениях)

1. Кэш живёт 12 часов (`launcher_theme_at`, мс). По истечении TTL провайдер перечитывается.
2. При `notifyChange` TTL сбрасывается немедленно (`launcher_theme_at = 0`), провайдер
   перечитывается в фоне, и только затем обновляются виджеты/экраны.
3. Шрифт кэшируется ФАЙЛОМ в `filesDir`: `files/launcher-font.ttf` + сохранённый `font_hash`.
   Сверка идёт по хэшу: `font_hash` из провайдера ≠ сохранённого → файл перекачивается.
4. Если лончер недоступен (нет провайдера, исключение, пустой курсор) — используется
   последний сохранённый TTF; если его нет — системный шрифт.
5. Приложение НИКОГДА не падает из-за отсутствия лончера: любая работа с провайдером
   обёрнута в try/catch, ошибки тихие.
6. Ключи настроек приложения: `launcher_theme` (JSON/строки палитры), `launcher_theme_at` (long).

## 6. Что применяет потребитель

- **Цвета**: палитра интерфейса, виджеты, иконки-глифы, баннеры предупреждений.
- **Шрифт**: гарнитура ВСЕХ текстов приложения (экраны, списки, графики, настройки, диалоги,
  баннеры) и текста виджета. Размеры шрифтов НЕ меняются — только гарнитура.
- **Виджет**: `RemoteViews` не умеет `Typeface`, поэтому текст виджета рисуется в `Bitmap`
  нужным `Typeface` с учётом плотности экрана (см. `WeatherWidget.renderText` в Minis Weather),
  либо (для простых строк) используется системный шрифт, если кастомного нет.

## 7. Важность предупреждений (для значков и баннеров)

Единая шкала в приложениях: `3` — warning, `2` — watch, `1` — statement/прочее, `0` — нет.
Палитра значков (совпадает с `ic_alert_*`):

| важность | цвет |
|---|---|
| 3 warning | `#FFE53935` (красный) |
| 2 watch | `#FFFB8C00` (оранжевый) |
| 1 statement | `#FFFDD835` (жёлтый) |

В Minis Weather это `com.minis.weather.theme.AlertColors` + `Parse.severity`.

## 8. Откат

Лончер может в любой момент вернуть `theme_id = "system"` / `font_id = "system"` —
приложения обязаны без переустановки вернуться к своим значениям по умолчанию
(достаточно одного `notifyChange`).
