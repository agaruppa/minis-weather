#!/bin/sh
# Minis Weather 1.0.16 — живая проверка слоёв карты GeoMet (ECCC).
# НЕ входит в тестовый гейт tools/test.sh: нужна сеть до geo.weather.gc.ca.
# Запуск (на debian-home):  sh tools/live_layers_check.sh
# Что проверяет по каждому не-радарному слою карты:
#   1) GetCapabilities&LAYERS=<слой> — документ одного слоя (5..200 КБ), Cache-Control;
#      у HRDPS и молний есть Dimension time (шаг 1 ч / 10 мин), у Current-Alerts его нет;
#   2) GetMap нашими параметрами (WIDTH/HEIGHT = css × dpr, CRS=EPSG:3857, VERSION=1.3.0)
#      — HTTP 200, PNG ровно WIDTH×HEIGHT, без INTERPOLATION;
#      TIME — только слоям с Dimension (Current-Alerts — без TIME);
#   3) INTERPOLATION=TRUE для этих слоёв сервер не принимает (ServiceException) —
#      поэтому мост MW.layerUrl его и не передаёт (см. MapLayers.allowsInterpolation).
# Политика GeoMet: без no-cache параметров, осмысленный User-Agent, 1 запрос на слой.
set -u
UA='MinisWeather/1.0.16 (Android; com.minis.weather; map-layers)'
WMS='https://geo.weather.gc.ca/geomet'
TMP="${TMPDIR:-/tmp}/layers_live_$$"
mkdir -p "$TMP" || exit 1
RC=0

python3 - "$TMP" "$WMS" "$UA" <<'PY' || RC=1
import sys, re, time, datetime, io, math, urllib.request, urllib.error
from PIL import Image

tmp, wms, ua = sys.argv[1], sys.argv[2], sys.argv[3]

# id, слой GeoMet, стиль, шаг сетки (сек, 0 — времени нет), ждём ли Dimension time
LAYERS = [
    ("wind",      "HRDPS.CONTINENTAL_WSPD",         "WINDSPEEDKMH-LINEAR", 3600, True),
    ("gust",      "HRDPS.CONTINENTAL_WGE",          "GUST_MS2KMH-LINEAR",  3600, True),
    ("precip",    "HRDPS.CONTINENTAL.DIAG_PR_PT1H", "PRECIPMM-LINEAR",     3600, True),
    ("lightning", "Lightning_2.5km_Density",        "Lightning",            600, True),
    ("alerts",    "Current-Alerts",                 "Current-Alerts",         0, False),
]

# телефон 360×780 CSS, dpr 3 → 1080×2340 (как в live_radar_check.sh)
CSSW, CSSH, DPR = 360, 780, 3
W, H = int(round(CSSW * DPR)), int(round(CSSH * DPR))
R = 6378137.0
def mx(lon): return R * math.radians(lon)
def my(lat): return R * math.log(math.tan(math.pi / 4 + math.radians(lat) / 2))
# Торонто и окрестности
bbox = "%.6f,%.6f,%.6f,%.6f" % (mx(-79.90), my(43.30), mx(-78.90), my(44.10))

def fetch(q):
    req = urllib.request.Request(q, headers={"User-Agent": ua})
    try:
        r = urllib.request.urlopen(req, timeout=120)
        return r.getcode(), r.headers, r.read()
    except urllib.error.HTTPError as e:
        return e.code, e.headers, e.read()

def iso2ms(s):
    return int(datetime.datetime.strptime(s, "%Y-%m-%dT%H:%M:%SZ")
               .replace(tzinfo=datetime.timezone.utc).timestamp() * 1000)

now = int(time.time() * 1000)
fails = 0
for lid, layer, style, step, has_time in LAYERS:
    print("== %s — %s (стиль %s)" % (lid, layer, style))
    code, hdr, caps = fetch("%s?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetCapabilities&LAYERS=%s"
                            % (wms, layer))
    caps = caps.decode("utf-8", "replace")
    cc = hdr.get("Cache-Control", "-") if hdr else "-"
    if code != 200 or not (5000 < len(caps) < 200000):
        print("   FAIL GetCapabilities http=%s размер=%d" % (code, len(caps))); fails += 1; continue
    print("   ok   GetCapabilities http=%s, %d байт, Cache-Control: %s" % (code, len(caps), cc))

    m = re.search(r'<Name>%s</Name>' % re.escape(layer), caps)
    if not m:
        print("   FAIL слой не найден в документе"); fails += 1; continue

    dim = None
    mm = re.search(r'<Dimension name="time"[^>]*default="([^"]+)"[^>]*>([^<]+)</Dimension>', caps)
    if mm:
        dim = mm.group(2).strip()
        print("   Dimension time: %s  default=%s" % (dim, mm.group(1)))
    if has_time and not dim:
        print("   FAIL ожидался Dimension time"); fails += 1; continue
    if not has_time and dim:
        print("   FAIL у слоя не должно быть Dimension time"); fails += 1; continue

    time_param = ""
    if has_time:
        p = dim.split("/")
        # период ISO 8601: PT1H (HRDPS) или PT10M (молнии) — приводим к минутам
        per = p[2].upper() if len(p) == 3 else ""
        if per.endswith("H") and per.startswith("PT"):
            per_min = int(per[2:-1]) * 60
        elif per.endswith("M") and per.startswith("PT"):
            per_min = int(per[2:-1])
        else:
            per_min = -1
        if len(p) == 3 and per_min == step // 60:
            n = int((iso2ms(p[1]) - iso2ms(p[0])) / (step * 1000)) + 1
            print("   ok   окно %s..%s, шаг %d мин (%s), кадров %d" % (p[0], p[1], step // 60, per, n))
        else:
            print("   FAIL неожиданный период Dimension: %r" % dim); fails += 1; continue
        # берём последний кадр не позже now — как это делает RadarFrames.currentFrame
        end = iso2ms(p[1])
        start = iso2ms(p[0])
        t = min(end, now - ((now - start) % (step * 1000)))
        ts = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(t / 1000))
        time_param = "&TIME=" + ts
        print("   кадр для запроса: %s (последний не позже now)" % ts)
    else:
        print("   ok   слою TIME не передаём (живой слой без Dimension)")

    q = ("%s?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap&LAYERS=%s&STYLES=%s"
         "&FORMAT=image/png&TRANSPARENT=true&CRS=EPSG:3857&WIDTH=%d&HEIGHT=%d&BBOX=%s%s"
         % (wms, layer, style, W, H, bbox, time_param))
    code, hdr, data = fetch(q)
    if code != 200:
        print("   FAIL GetMap http=%s: %s" % (code, data[:200].decode("utf-8", "replace"))); fails += 1; continue
    if data[:4] != b"\x89PNG":
        print("   FAIL GetMap не PNG: %s" % data[:200].decode("utf-8", "replace")); fails += 1; continue
    im = Image.open(io.BytesIO(data))
    if im.size != (W, H):
        print("   FAIL PNG %s, ожидалось %dx%d" % (im.size, W, H)); fails += 1; continue
    rgba = im.convert("RGBA")
    opaque = sum(1 for px in rgba.getdata() if px[3] > 0)
    print("   ok   GetMap http=200, PNG %dx%d (css %dx%d × dpr %d), %.1f КБ, непрозрачных пикселей %d (%.0f%%)"
          % (im.size[0], im.size[1], CSSW, CSSH, DPR, len(data) / 1024.0,
             opaque, 100.0 * opaque / (W * H)))

    bad = [k for k in ("no-cache", "nocache", "Pragma", "cachebust", "_=") if k in q]
    if bad:
        print("   FAIL в URL запрещённые параметры: %s" % bad); fails += 1

    # INTERPOLATION=TRUE этому слою передавать нельзя — проверяем, что сервер его не берёт
    code2, hdr2, data2 = fetch(q + "&INTERPOLATION=TRUE")
    txt = data2[:400].decode("utf-8", "replace")
    if code2 != 200 or "ServiceException" in txt:
        print("   ok   INTERPOLATION=TRUE → http=%s ServiceException (поэтому не передаём)" % code2)
    else:
        print("   замечание: INTERPOLATION=TRUE принят сервером (http=%s, %d байт) — не используем всё равно"
              % (code2, len(data2)))

print("== ИТОГ слоёв: %s" % ("ok — все слои ответили" if fails == 0 else "FAIL — ошибок: %d" % fails))
sys.exit(1 if fails else 0)
PY

echo "== ИТОГ: $([ "$RC" = 0 ] && echo 'ok — живая проверка слоёв пройдена' || echo 'FAIL — см. выше')"
rm -rf "$TMP"
exit $RC
