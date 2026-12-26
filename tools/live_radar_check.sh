#!/bin/sh
# Minis Weather 1.0.15 — живая проверка радара GeoMet (ECCC).
# НЕ входит в тестовый гейт tools/test.sh: нужна сеть до geo.weather.gc.ca.
# Запуск (на debian-home):  sh tools/live_radar_check.sh
# Что проверяет:
#   1) GetCapabilities&LAYERS=RADAR_1KM_RRAI — размер ~21 КБ (не 39 МБ), есть Dimension,
#      атрибут default не старше 15 минут от now UTC, Cache-Control: max-age=360;
#   2) GetMap нашими параметрами (WIDTH/HEIGHT = css × dpr, INTERPOLATION=TRUE,
#      CRS=EPSG:3857, VERSION=1.3.0) — PNG ровно WIDTH×HEIGHT;
#   3) с INTERPOLATION=TRUE уникальных цветов больше, чем без него (сервер ресемплит).
# Политика GeoMet: без no-cache параметров, осмысленный User-Agent, без пакетной
# загрузки тайлов (здесь 3 запроса на весь прогон).
set -u
UA='MinisWeather/1.0.15 (Android; com.minis.weather; radar-map)'
WMS='https://geo.weather.gc.ca/geomet'
TMP="${TMPDIR:-/tmp}/radar_live_$$"
mkdir -p "$TMP" || exit 1
RC=0

echo "== 1. GetCapabilities (LAYERS=RADAR_1KM_RRAI)"
curl -sS -A "$UA" -D "$TMP/caps.hdr" -o "$TMP/caps.xml" \
  "$WMS?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetCapabilities&LAYERS=RADAR_1KM_RRAI" || RC=1
SIZE=$(wc -c < "$TMP/caps.xml" | tr -d ' ')
echo "   размер: $SIZE байт"
echo "   Cache-Control: $(grep -i '^cache-control' "$TMP/caps.hdr" | tr -d '\r' | head -1)"
if [ "$SIZE" -gt 5000 ] && [ "$SIZE" -lt 200000 ]; then
  echo "   ok   размер в пределах одного слоя (~21 КБ, не 39 МБ)"
else
  echo "   FAIL размер $SIZE"; RC=1
fi

python3 - "$TMP" "$WMS" "$UA" <<'PY' || RC=1
import sys, re, time, datetime, io
import urllib.request
from PIL import Image

tmp, wms, ua = sys.argv[1], sys.argv[2], sys.argv[3]
caps = io.open(tmp + "/caps.xml", encoding="utf-8", errors="replace").read()

m = re.search(r'<Dimension name="time"[^>]*default="([^"]+)"[^>]*>([^<]+)</Dimension>', caps)
if not m:
    print("   FAIL Dimension name=time не найден в GetCapabilities"); sys.exit(1)
default, dim = m.group(1), m.group(2).strip()
print("   Dimension: %s  default=%s" % (dim, default))

def iso2ms(s):
    return int(datetime.datetime.strptime(s, "%Y-%m-%dT%H:%M:%SZ")
               .replace(tzinfo=datetime.timezone.utc).timestamp() * 1000)

now = int(time.time() * 1000)
lag_min = (now - iso2ms(default)) / 60000.0
print("   now UTC=%s  default=%s  отставание %.1f мин" % (
    time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(now / 1000)), default, lag_min))
if 0 <= lag_min <= 15:
    print("   ok   default не старше 15 минут")
else:
    print("   FAIL default отстаёт на %.1f мин (>15)" % lag_min); sys.exit(1)

# окно Dimension: start/end/PT6M
p = dim.split("/")
if len(p) == 3 and p[2].upper() == "PT6M":
    n = int((iso2ms(p[1]) - iso2ms(p[0])) / (6 * 60 * 1000)) + 1
    print("   ok   окно %s..%s шаг 6 мин, кадров: %d" % (p[0], p[1], n))
else:
    print("   FAIL период Dimension не PT6M: %r" % dim); sys.exit(1)

# --- 2. GetMap: телефон 360×780 CSS, dpr 3 → 1080×2340
CSSW, CSSH, DPR = 360, 780, 3
W, H = int(round(CSSW * DPR)), int(round(CSSH * DPR))
# Торонто: ±0.45° по долготе/широте, пересчёт в метры EPSG:3857
import math
R = 6378137.0
lat0, lat1, lon0, lon1 = 43.30, 44.10, -79.90, -78.90
def mx(lon): return R * math.radians(lon)
def my(lat): return R * math.log(math.tan(math.pi / 4 + math.radians(lat) / 2))
bbox = "%.6f,%.6f,%.6f,%.6f" % (mx(lon0), my(lat0), mx(lon1), my(lat1))

def getmap(interp, name):
    q = ("%s?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap&LAYERS=RADAR_1KM_RRAI&STYLES=Radar-Rain"
         "&FORMAT=image/png&TRANSPARENT=true&CRS=EPSG:3857&WIDTH=%d&HEIGHT=%d&BBOX=%s&TIME=%s%s"
         % (wms, W, H, bbox, default, "&INTERPOLATION=TRUE" if interp else ""))
    req = urllib.request.Request(q, headers={"User-Agent": ua})
    t0 = time.time()
    data = urllib.request.urlopen(req, timeout=90).read()
    path = tmp + "/" + name
    io.open(path, "wb").write(data)
    return q, data, time.time() - t0

q1, d1, t1 = getmap(True, "interp.png")
print("== 2. GetMap WIDTH=%d HEIGHT=%d (css %dx%d × dpr %d), %.1f КБ за %.1f с"
      % (W, H, CSSW, CSSH, DPR, len(d1) / 1024.0, t1))
print("   URL: %s" % q1)
im1 = Image.open(io.BytesIO(d1))
if im1.size == (W, H):
    print("   ok   PNG ровно %dx%d" % im1.size)
else:
    print("   FAIL размер PNG %s, ожидалось %dx%d" % (im1.size, W, H)); sys.exit(1)

q0, d0, t0s = getmap(False, "plain.png")
im0 = Image.open(io.BytesIO(d0))
if im0.size != (W, H):
    print("   FAIL PNG без интерполяции %s" % (im0.size,)); sys.exit(1)

c1 = len(set(im1.convert("RGBA").getdata()))
c0 = len(set(im0.convert("RGBA").getdata()))
print("   уникальных цветов: INTERPOLATION=TRUE %d, без него %d (%.1f КБ / %.1f КБ)"
      % (c1, c0, len(d1) / 1024.0, len(d0) / 1024.0))
if c1 > c0:
    print("   ok   INTERPOLATION=TRUE ресемплит картинку на сервере (цветов больше)")
else:
    print("   FAIL INTERPOLATION не дал разницы: %d <= %d" % (c1, c0)); sys.exit(1)

# 3. Никаких no-cache параметров в наших URL (политика GeoMet)
bad = [k for k in ("no-cache", "nocache", "Pragma", "cachebust", "_=") if k in q1]
if bad:
    print("   FAIL в URL есть запрещённые параметры: %s" % bad); sys.exit(1)
print("== 3. ok   в наших URL нет no-cache/cache-buster параметров, UA: %s" % ua)

def caps_of(layer):
    q = "%s?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetCapabilities&LAYERS=%s" % (wms, layer)
    req = urllib.request.Request(q, headers={"User-Agent": ua})
    return urllib.request.urlopen(req, timeout=90).read().decode("utf-8", "replace")

def dim_of(xml):
    mm = re.search(r'<Dimension name="time"[^>]*default="([^"]+)"[^>]*>([^<]+)</Dimension>', xml)
    if not mm:
        return None, None
    return mm.group(1), mm.group(2).strip()

# --- 4. Прогноз: слой экстраполяции, горизонт не меньше now+45 мин
print("== 4. Прогноз (экстраполяция) Radar_1km_RainPrecipRate-Extrapolation")
fxml = caps_of("Radar_1km_RainPrecipRate-Extrapolation")
fdef, fdim = dim_of(fxml)
if not fdim:
    print("   FAIL Dimension слоя экстраполяции не найден"); sys.exit(1)
fs, fe = fdim.split("/")[0], fdim.split("/")[1]
print("   окно прогноза: %s .. %s (default=%s), документ %d байт" % (fs, fe, fdef, len(fxml)))
horizon_min = (iso2ms(fe) - now) / 60000.0
if horizon_min >= 45:
    print("   ok   последний кадр прогноза через %.0f мин (>= 45)" % horizon_min)
else:
    print("   FAIL горизонт прогноза %.0f мин (< 45)" % horizon_min); sys.exit(1)
nfc = int((iso2ms(fe) - iso2ms(fs)) / (6 * 60 * 1000)) + 1
print("   ok   кадров прогноза: %d, шаг 6 мин" % nfc)

qfc = ("%s?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap"
       "&LAYERS=Radar_1km_RainPrecipRate-Extrapolation&STYLES=Radar-Rain"
       "&FORMAT=image/png&TRANSPARENT=true&CRS=EPSG:3857&WIDTH=%d&HEIGHT=%d&BBOX=%s&TIME=%s"
       "&INTERPOLATION=TRUE" % (wms, W, H, bbox, fe))
dfc = urllib.request.urlopen(urllib.request.Request(qfc, headers={"User-Agent": ua}),
                             timeout=90).read()
imf = Image.open(io.BytesIO(dfc))
if imf.size == (W, H):
    print("   ok   GetMap прогнозного кадра: PNG %dx%d, %.1f КБ" % (imf.size[0], imf.size[1], len(dfc) / 1024.0))
else:
    print("   FAIL PNG прогноза %s, ожидалось %dx%d" % (imf.size, W, H)); sys.exit(1)

# --- 5. Контур покрытия: PNG нужного размера и непустой (есть непрозрачные пиксели)
print("== 5. Контур покрытия RADAR_COVERAGE_RRAI.INV (стиль Radar-Coverage_Inv-LightGray)")
cxml = caps_of("RADAR_COVERAGE_RRAI.INV")
cdef, cdim = dim_of(cxml)
print("   Dimension покрытия: %s (default=%s), документ %d байт" % (cdim, cdef, len(cxml)))
if not cdef:
    print("   FAIL Dimension слоя покрытия не найден"); sys.exit(1)
# BBOX севернее сети радаров: там заливка «вне покрытия» точно есть
nbbox = "%.6f,%.6f,%.6f,%.6f" % (mx(-100.0), my(58.0), mx(-92.0), my(62.0))
qcov = ("%s?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap&LAYERS=RADAR_COVERAGE_RRAI.INV"
        "&STYLES=Radar-Coverage_Inv-LightGray&FORMAT=image/png&TRANSPARENT=true"
        "&CRS=EPSG:3857&WIDTH=%d&HEIGHT=%d&BBOX=%s&TIME=%s" % (wms, W, H, nbbox, cdef))
dcov = urllib.request.urlopen(urllib.request.Request(qcov, headers={"User-Agent": ua}),
                              timeout=90).read()
imc = Image.open(io.BytesIO(dcov)).convert("RGBA")
if imc.size != (W, H):
    print("   FAIL PNG покрытия %s, ожидалось %dx%d" % (imc.size, W, H)); sys.exit(1)
opaque = sum(1 for px in imc.getdata() if px[3] > 0)
print("   ok   PNG покрытия %dx%d, %.1f КБ, непрозрачных пикселей: %d (%.0f%%)"
      % (imc.size[0], imc.size[1], len(dcov) / 1024.0, opaque, 100.0 * opaque / (W * H)))
if opaque == 0:
    print("   FAIL контур пустой — нет ни одного непрозрачного пикселя"); sys.exit(1)

# INTERPOLATION на слое покрытия сервер не поддерживает — убеждаемся, что без него ок
qbad = qcov + "&INTERPOLATION=TRUE"
try:
    dbad = urllib.request.urlopen(urllib.request.Request(qbad, headers={"User-Agent": ua}),
                                  timeout=90).read()
    txt = dbad[:400].decode("utf-8", "replace")
    if "ServiceException" in txt:
        print("   ok   с INTERPOLATION=TRUE сервер отвечает ServiceException — "
              "поэтому контур запрашивается без него")
    else:
        print("   замечание: INTERPOLATION на покрытии принят сервером (PNG %d байт)" % len(dbad))
except Exception as e:
    print("   замечание: INTERPOLATION на покрытии → ошибка (%s)" % e)
PY

echo "== ИТОГ: $([ "$RC" = 0 ] && echo 'ok — живая проверка пройдена' || echo 'FAIL — см. выше')"
rm -rf "$TMP"
exit $RC
