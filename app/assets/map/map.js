/* Minis Weather — карта и радар (DESIGN.md 6.4).
 * Радар: ECCC GeoMet WMS (RADAR_1KM_RRAI + RADAR_1KM_RSNO). 1.0.15: одна картинка
 * GetMap на кадр на видимый экстент (imageOverlay, размер = css × dpr,
 * INTERPOLATION=TRUE), кадры предзагружаются, шаг 6 минут.
 * 1.0.16: переключаемые слои карты (ветер, порывы, осадки, молнии, предупреждения) —
 * один кадр WMS на видимый экстент, без анимации; «Радар» остаётся по умолчанию и
 * сохраняет весь функционал 1.0.15. При открытии карты показывается последний
 * НАБЛЮДЁННЫЙ кадр (прогнозные — только при проигрывании вперёд). */
(function () {
  'use strict';

  var cfg = { lat: 43.6532, lon: -79.3832, name: '', dark: true, alerts: [], lang: 'en', speed: 100,
    layer: 'radar', snow: false };
  /** Шаг анимации радара: 1x = 1200 мс, скорость в процентах (50|100|150|200). */
  var BASE_MS = 1200;
  function speedInterval() {
    var p = parseInt(cfg.speed, 10);
    if (!(p > 0)) p = 100;
    return Math.round(BASE_MS * 100 / p);
  }
  try {
    if (window.MW && window.MW.init) cfg = JSON.parse(window.MW.init());
  } catch (e) { /* работаем со значениями по умолчанию */ }

  var root = document.documentElement;
  root.style.setProperty('--bg', cfg.bg || '#12131A');
  root.style.setProperty('--surface', cfg.surface || '#1C1E28');
  root.style.setProperty('--accent', cfg.accent || '#B388FF');
  root.style.setProperty('--text', cfg.text || '#F3F1F6');
  document.body.className = cfg.dark ? 'dark' : 'light';

  function status(msg) {
    try { if (window.MW && window.MW.status) window.MW.status(msg); } catch (e) {}
  }

  // 1.0.13: зум — нативные кнопки поверх WebView, поэтому zoomControl выключен;
  // атрибуция Leaflet/ECCC остаётся (правый низ) и не перекрывается.
  var map = L.map('map', { zoomControl: false, attributionControl: true })
    .setView([cfg.lat, cfg.lon], 8);

  // Резкость: на плотных экранах (devicePixelRatio > 1) Leaflet с detectRetina
  // запрашивает тайлы на зум выше и показывает их вдвое меньше по CSS-пикселю —
  // картинка не растягивается и не мылится.
  var base = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    maxNativeZoom: 19,
    detectRetina: true,
    className: 'base-tiles',
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
  }).addTo(map);

  L.marker([cfg.lat, cfg.lon], { keyboard: false })
    .addTo(map)
    .bindTooltip(cfg.name || '', { permanent: false, className: 'city-label', direction: 'top', offset: [0, -34] });

  var alertLayer = L.layerGroup().addTo(map);
  var alertColor = { warning: '#E53935', watch: '#FB8C00', statement: '#FDD835', advisory: '#FDD835' };

  function drawAlerts(list) {
    alertLayer.clearLayers();
    if (!list || !list.length) return;
    for (var i = 0; i < list.length; i++) {
      var a = list[i];
      var color = alertColor[(a.type || '').toLowerCase()] || '#FDD835';
      if (a.ring && a.ring.length >= 3) {
        var poly = L.polygon(a.ring, {
          color: color, weight: 2, fillColor: color, fillOpacity: 0.12,
          zIndex: 10   // 1.0.15: предупреждения выше контура покрытия (zIndex 5) и радара
        }).addTo(alertLayer);
        poly.bindTooltip(a.name || a.type, { sticky: true, className: 'city-label' });
      }
    }
  }
  drawAlerts(cfg.alerts);


  // ---------------------------------------------------------------- радар (ECCC GeoMet WMS)
  // 1.0.15 — по официальной документации GeoMet/ECCC:
  //  * одна картинка GetMap на КАДР на весь видимый экстент (L.imageOverlay), а не
  //    сетка тайлов 256×256 — так устроен официальный пример ECCC;
  //  * размер картинки = физические пиксели экрана (css × devicePixelRatio),
  //    сервер сам ресемплит её (INTERPOLATION=TRUE) — пикселей больше нет;
  //  * detectRetina и сетка тайлов WMS на радаре убраны: detectRetina = 4 запроса
  //    на тайл, это пакетная загрузка, запрещённая политикой GeoMet;
  //  * кадр меняется только когда он уже загружен, все кадры предзагружаются,
  //    интервал ровный (setInterval), без «додержать/пропустить»;
  //  * ошибка загрузки кадра → перезапрос экстента времени (GetCapabilities),
  //    как в официальном примере.
  var GEOMET = null;          // { base, rain:{layer,style}, snow:{layer,style}, fc:{rain,snow}, attribution, nodata, framesFmt, times[] }
  var frames = [];            // epoch мс UTC, по возрастанию (наблюдение + прогноз)
  var frameFc = [];           // 1.0.15: true — кадр прогноза (экстраполяция GeoMet)
  var FC = null;              // 1.0.15: { rain:{layer,style}, snow:{layer,style} } — слои прогноза
  var LAST_OBS = -1;          // 1.0.16: индекс последнего НАБЛЮДЁННОГО кадра (кадр на открытии)
  var cov = null;             // 1.0.15: L.imageOverlay контура покрытия радаров
  var covKey = '';            // ключ кэша контура: экстент + зум + тема
  var covOn = false;          // тумблер «Контур покрытия радаров» (настройки)
  var curFrame = -1;          // индекс показанного кадра в frames
  var timer = null;
  var playing = true;
  var RADAR_OPACITY = 0.7;
  var ADD_STEP_MS = 120;      // шаг постановки картинок в очередь: без залпа запросов
  var set = null;             // набор картинок текущего экстента
  var pending = null;         // набор для нового экстента, пока грузится
  var extentKey = '';         // экстент, под который собран set/pending
  var moveTimer = null;
  var lastRefresh = 0;        // троттлинг перезапроса экстента времени

  function fmtTime(ms) {
    var d = new Date(ms);
    var hh = ('0' + d.getHours()).slice(-2);
    var mm = ('0' + d.getMinutes()).slice(-2);
    return hh + ':' + mm;
  }

  /**
   * 1.0.20: плотность экрана с потолком 2 (ТЗ 4: Math.min(devicePixelRatio, 2)).
   * На xxxhdpi (dpr 3.5) картинка раньше просилась в 3.5× — это ×1.75 пикселей
   * и вчетверо больше трафика GeoMet при том же визуальном результате.
   */
  var DPR_MAX = 2;
  function dpr() {
    var d = window.devicePixelRatio || 1;
    if (!(d > 0)) d = 1;
    return d > DPR_MAX ? DPR_MAX : d;
  }

  /**
   * 1.0.20: потолок размера картинки GetMap — по длинной стороне (2048 px) и по
   * числу пикселей (4.2 Мп). Экстент на большом экране/планшете иначе просит
   * у GeoMet картинку 3000+ px, сервер отвечает 500/таймаутом.
   */
  var MAX_SIDE_PX = 2048, MAX_PIXELS = 4200000;
  function cssSize(cssW, cssH) {
    var d = dpr();
    var w = cssW, h = cssH;
    var longPx = Math.max(w, h) * d;
    if (longPx > MAX_SIDE_PX) { var k = MAX_SIDE_PX / longPx; w *= k; h *= k; }
    var px = (w * d) * (h * d);
    if (px > MAX_PIXELS) { var k2 = Math.sqrt(MAX_PIXELS / px); w *= k2; h *= k2; }
    return { w: Math.max(1, Math.round(w)), h: Math.max(1, Math.round(h)) };
  }

  /** Видимый экстент в метрах EPSG:3857 (Leaflet считает карту в той же проекции). */
  function bounds3857() {
    var b = map.getBounds();
    var sw = L.Projection.SphericalMercator.project(b.getSouthWest());
    var ne = L.Projection.SphericalMercator.project(b.getNorthEast());
    return { minx: sw.x, miny: sw.y, maxx: ne.x, maxy: ne.y };
  }

  /**
   * 1.0.15: слой для кадра i. Для кадров прогноза — слой экстраполяции того же типа
   * осадков (rain→rain, snow→snow), для наблюдённых — обычный слой радара.
   */
  function kindFor(key, i) {
    if (frameFc[i] && FC && FC[key] && FC[key].layer) return FC[key];
    return GEOMET[key];
  }

  /**
   * 1.0.20: ключ кадра/кэша — <provider>:<layer>:<style>:<time>:<w>x<h>:<bbox_hash>
   * (та же формула, что RadarCache.frameKey в Java; bbox_hash — FNV-1a 32 от
   * "minx,miny,maxx,maxy" с 4 знаками). Ключом кадра служит ВРЕМЯ кадра (time),
   * reference_time остаётся служебным (свежесть), поэтому два прогона с разным
   * reference_time, но тем же time, не плодят дубли картинок.
   */
  function bboxHash(bb) {
    var t = bb.minx.toFixed(4) + ',' + bb.miny.toFixed(4) + ','
      + bb.maxx.toFixed(4) + ',' + bb.maxy.toFixed(4);
    var h = 0x811c9dc5;
    for (var i = 0; i < t.length; i++) {
      h ^= t.charCodeAt(i);
      h = (h + ((h << 1) + (h << 4) + (h << 7) + (h << 8) + (h << 24))) >>> 0;
    }
    var hex = h.toString(16);
    while (hex.length < 8) hex = '0' + hex;
    return hex;
  }

  function frameKey(kind, timeMs, bb, cssW, cssH) {
    var sz = cssSize(cssW, cssH);
    return 'geomet:' + kind.layer + ':' + kind.style + ':' + Math.round(timeMs / 1000)
      + ':' + sz.w + 'x' + sz.h + ':' + bboxHash(bb);
  }

  /** URL GetMap собирает модуль com.minis.weather.radar.RadarUrls (Java, под тестами). */
  function frameUrl(kind, timeMs, bb, cssW, cssH) {
    try {
      if (window.MW && window.MW.geometUrl) {
        return window.MW.geometUrl(kind.layer, kind.style,
          bb.minx, bb.miny, bb.maxx, bb.maxy, cssW, cssH, dpr(), timeMs / 1000);
      }
    } catch (e) {}
    return '';
  }

  /**
   * 1.0.16: кадр, который показывается по умолчанию (открытие карты, смена экстента,
   * старт анимации) — последний НАБЛЮДЁННЫЙ. Прогнозные кадры (экстраполяция) видны
   * только при проигрывании вперёд: в 1.0.15 карта открывалась сразу на +72 мин.
   */
  function defaultWant() {
    if (LAST_OBS >= 0 && LAST_OBS < frames.length) return LAST_OBS;
    return frames.length ? frames.length - 1 : 0;
  }

  /** 1.0.20: пока на экране нет ни одного кадра, в полёте не больше PREFETCH_MAX картинок
   *  (было — все 13+ кадров разом, залп запросов прямо во время жеста). */
  var PREFETCH_MAX = 8;

  function newSet() {
    var b = map.getBounds();
    var size = map.getSize();
    var sz = cssSize(size.x, size.y);
    var s = {
      bounds: b, bb: bounds3857(), cssW: sz.w, cssH: sz.h,
      items: [], ready: 0, cur: -1, want: defaultWant(), queue: [], dropped: false,
      addedCount: 0, pumpTimer: null,
      born: Date.now()
    };
    for (var i = 0; i < frames.length; i++) {
      s.items.push({ rain: null, snow: null, rainOk: false, snowOk: false, loaded: false, added: false });
    }
    // 1.0.22+ fix: сначала ставим в очередь НАБЛЮДЁННЫЕ кадры от последнего к первому
    // (чтобы в первые PREFETCH_MAX=8 попали свежие наблюдения, а не 8 прогнозных кадров),
    // и только потом — прогнозные кадры по порядку вперёд.
    var obsEnd = (LAST_OBS >= 0 && LAST_OBS < frames.length) ? LAST_OBS : (frames.length - 1);
    for (var i = obsEnd; i >= 0; i--) s.queue.push(i);
    for (var f = obsEnd + 1; f < frames.length; f++) s.queue.push(f);
    pump(s);
    return s;
  }

  function addFrame(s, i) {
    var it = s.items[i];
    if (!it || it.added || s.dropped) return;
    it.added = true;
    var t = frames[i];
    // ECCC GeoMet RRAI и RSNO содержат одно и то же отражение (дождь мм/ч vs снег см/ч):
    // рисуем ТОЛЬКО актуальный слой (cfg.snow ? snow : rain), без двойного наложения
    // и лишних сетевых запросов.
    if (cfg.snow) {
      it.rainOk = true;
      it.snow = L.imageOverlay(frameUrl(kindFor('snow', i), t, s.bb, s.cssW, s.cssH), s.bounds,
        { opacity: 0, interactive: false, zIndex: 4 }).addTo(map);
      it.snow.on('load', function () { it.snowOk = true; settled(s, i); });
      it.snow.on('error', function () { frameError(s, i); });
    } else {
      it.snowOk = true;
      it.rain = L.imageOverlay(frameUrl(kindFor('rain', i), t, s.bb, s.cssW, s.cssH), s.bounds,
        { opacity: 0, interactive: false, zIndex: 3 }).addTo(map);
      it.rain.on('load', function () { it.rainOk = true; settled(s, i); });
      it.rain.on('error', function () { frameError(s, i); });
    }
  }

  function pump(s) {
    if (s.dropped || !s.queue.length) return;
    if (s.cur < 0 && s.addedCount >= PREFETCH_MAX) return;   // 1.0.20: не больше 8 до первого кадра
    if (s.pumpTimer) return;
    s.addedCount++;
    addFrame(s, s.queue.shift());
    if (s.queue.length) {
      s.pumpTimer = setTimeout(function () { s.pumpTimer = null; pump(s); }, ADD_STEP_MS);
    }
  }

  function settled(s, i) {
    var it = s.items[i];
    if (!it || it.loaded || !it.rainOk || !it.snowOk) return;
    it.loaded = true;
    s.ready++;
    if (s !== set) { maybeSwap(); return; }
    if (s.cur < 0) {
      // 1.0.16: первым показываем последний загруженный НАБЛЮДЁННЫЙ кадр. Кадры
      // прогноза грузятся первыми (очередь с конца), но на экран первыми не попадают:
      // ждём наблюдённый. Если наблюдённых нет вовсе или за 6 с они не пришли —
      // показываем хоть что-то загруженное, чтобы карта не осталась пустой.
      var best = -1;
      for (var k = 0; k < s.items.length; k++) {
        if (!s.items[k].loaded) continue;
        if (LAST_OBS < 0 || k <= LAST_OBS) { if (k > best) best = k; }
      }
      if (best < 0 && (s.ready >= s.items.length || Date.now() - s.born > 6000)) {
        for (var k2 = 0; k2 < s.items.length; k2++) if (s.items[k2].loaded && k2 > best) best = k2;
      }
      if (best >= 0) { flipTo(s, best); start(); }
    }
    setStatusFrames();
    // 1.0.15: анимация стартует, как только готов второй кадр, даже если первый
    // кадр показали раньше (иначе при медленной сети таймер не запускался вовсе).
    if (playing && !timer && s.ready >= 2) start();
  }

  function flipTo(s, i) {
    if (!s || i < 0 || i >= s.items.length) return;
    // 1.0.17: трогаем только два слоя (уходящий и новый), а не все 25×2 — иначе
    // на каждом тике анимации 50 записей в DOM/compositor и просадка кадров.
    var prev = s.cur;
    if (prev !== i && prev >= 0 && prev < s.items.length) {
      var po = s.items[prev];
      try {
        if (po.rain) po.rain.setOpacity(0);
        if (po.snow) po.snow.setOpacity(0);
      } catch (e) {}
    }
    var it = s.items[i];
    // 1.0.20: кадр прогноза (экстраполяция) показываем чуть менее плотным — на
    // скраббере и в подписи он помечен «Forecast +Nm», чтобы не путать с наблюдением
    var op = frameFc[i] ? RADAR_OPACITY * 0.82 : RADAR_OPACITY;
    var useSnow = !!cfg.snow;
    try {
      if (it.rain) it.rain.setOpacity(useSnow ? 0 : op);
      if (it.snow) it.snow.setOpacity(useSnow ? op : 0);
    } catch (e) {}
    s.cur = i;
    curFrame = i;
    // 1.0.20: первый кадр на экране — можно догрузить остальную очередь
    if (s === set && s.queue.length) pump(s);
    // подпись времени = ровно тот кадр, который виден; кадры прогноза помечены
    try {
      if (window.MW && window.MW.frame) {
        var off = forecastOffsetMin(i);
        if (window.MW.frameOffset) window.MW.frameOffset(off);
        window.MW.frame(i, s.items.length, fmtTime(frames[i]), !!frameFc[i]);
      }
    } catch (e) {}
  }

  /** 1.0.20: на сколько минут кадр i впереди последнего наблюдённого (0 — не прогноз). */
  function forecastOffsetMin(i) {
    if (!frameFc[i] || LAST_OBS < 0 || LAST_OBS >= frames.length) return 0;
    var m = Math.round((frames[i] - frames[LAST_OBS]) / 60000);
    return m > 0 ? m : 0;
  }

  function stop() {
    if (timer) { clearInterval(timer); timer = null; }
  }

  function start() {
    stop();
    if (!playing || !set || set.ready < 2) return;
    // 1.0.15: предзагрузка. Крутим цикл только когда готовы ВСЕ кадры — иначе
    // на старте анимация прыгала бы через ещё не загруженные. Ждём не дольше 6 с.
    if (set.ready < set.items.length && Date.now() - set.born < 10000) {
      setTimeout(start, 250);
      return;
    }
    var waitTicks = 0;
    timer = setInterval(function () {
      if (!set || !set.items.length) return;
      var n = set.items.length;
      var p = set.cur < 0 ? defaultWant() : set.cur;
      // Кадр меняем только на ЗАГРУЖЕННЫЙ: если следующий ещё не пришёл — держим
      // текущий и ждём (никаких прыжков). Пропускаем кадр, только если он не пришёл
      // за 12 тиков подряд (сеть/сервер не отдали кадр).
      var j = (p + 1) % n;
      if (set.items[j].loaded) { waitTicks = 0; flipTo(set, j); return; }
      if (++waitTicks < 12) return;
      waitTicks = 0;
      for (var k = 1; k <= n; k++) {
        var q = (p + k) % n;
        if (set.items[q].loaded) { flipTo(set, q); return; }
      }
    }, speedInterval());
  }

  // ------------------------------------------------- контур покрытия радаров (1.0.15)
  // Слой RADAR_COVERAGE_*.INV: серым полупрозрачным залито то, что ВНЕ покрытия
  // радаров. Лежит ПОВЕРХ радарной картинки и ПОД предупреждениями/маркером.
  // Запрашивается только при смене экстента/зума/темы (кэш по ключу), а не на
  // каждый кадр анимации; время — default-кадр слоя покрытия (будущих у него нет).
  function coverageUrl(bb, cssW, cssH) {
    try {
      if (window.MW && window.MW.geometCovUrl) {
        // 1.0.16: признак снежного радара — снежный продукт → RADAR_COVERAGE_RSNO.INV
        // (со своим временем кадра), дождевой → RADAR_COVERAGE_RRAI.INV
        var snow = !!cfg.snow;
        return window.MW.geometCovUrl(snow, !!cfg.dark,
          bb.minx, bb.miny, bb.maxx, bb.maxy, cssW, cssH, dpr(),
          snow ? (GEOMET.covTimeSnow || GEOMET.covTime) : GEOMET.covTime);
      }
    } catch (e) {}
    return '';
  }

  function dropCoverage() {
    if (cov) { try { map.removeLayer(cov); } catch (e) {} }
    cov = null;
    covKey = '';
  }

  function ensureCoverage() {
    if (!covOn || !GEOMET || !GEOMET.covTime) { dropCoverage(); return; }
    if (cfg.snow && !GEOMET.covTimeSnow && !GEOMET.covTime) { dropCoverage(); return; }
    var key = extentKeyNow() + '|' + (cfg.dark ? 'dark' : 'light') + '|' + (cfg.snow ? 'snow' : 'rain');
    if (key === covKey && cov) return;
    covKey = key;
    var b = map.getBounds();
    var sz = cssSize(map.getSize().x, map.getSize().y);
    var url = coverageUrl(bounds3857(), sz.w, sz.h);
    if (!url) return;
    // 1.0.18: старый контур снимаем СРАЗУ (раньше он оставался под новым до его
    // загрузки — на экране выглядело как наложение двух контуров).
    if (cov) { try { map.removeLayer(cov); } catch (e) {} cov = null; }
    var nl = L.imageOverlay(url, b, { opacity: 1, interactive: false, zIndex: 5 }).addTo(map);
    cov = nl;
    nl.on('error', function () {
      try { map.removeLayer(nl); } catch (e) {}
      if (cov === nl) { cov = null; covKey = ''; }
    });
  }

  function setStatusFrames() {
    var attr = GEOMET.attribution || 'ECCC / GeoMet';
    var fmt = GEOMET.framesFmt || '%d';
    status(attr + ' \u00b7 ' + fmt.replace('%d', String(set ? set.ready : 0)));
  }

  /** Ошибка загрузки кадра → перезапросить экстент времени (официальный пример ECCC). */
  function frameError(s, i) {
    var now = Date.now();
    if (now - lastRefresh < 60000) return;
    lastRefresh = now;
    try { if (window.MW && window.MW.geometRefresh) window.MW.geometRefresh(); } catch (e) {}
  }

  function dropSet(s) {
    if (!s || s.dropped) return;
    s.dropped = true;
    s.queue = [];
    for (var i = 0; i < s.items.length; i++) {
      var it = s.items[i];
      try {
        if (it.rain) map.removeLayer(it.rain);
        if (it.snow) map.removeLayer(it.snow);
      } catch (e) {}
      it.rain = null;
      it.snow = null;
    }
  }

  function maybeSwap() {
    if (!pending || pending.dropped) return;
    var ns = pending;
    var want = ns.want;
    if (want < 0 || want >= ns.items.length) want = defaultWant();
    if (!ns.items[want] || !ns.items[want].loaded) {
      // нужного кадра ещё нет — берём самый свежий готовый НАБЛЮДЁННЫЙ (1.0.16:
      // прогноз первым не показываем; ждём, пока новый экстент догрузит наблюдённый)
      var best = -1;
      for (var k = 0; k < ns.items.length; k++) {
        if (!ns.items[k].loaded) continue;
        if (LAST_OBS < 0 || k <= LAST_OBS) { if (k > best) best = k; }
      }
      if (best < 0 && (ns.ready >= ns.items.length || Date.now() - ns.born > 6000)) {
        for (var k2 = 0; k2 < ns.items.length; k2++) if (ns.items[k2].loaded && k2 > best) best = k2;
      }
      if (best < 0) return;
      want = best;
    }
    pending = null;
    var old = set;
    set = ns;
    flipTo(ns, want);
    if (old) dropSet(old);
    start();
    setStatusFrames();
  }

  function extentKeyNow() {
    var b = map.getBounds();
    var size = map.getSize();
    return map.getZoom() + '|' + b.getSouth().toFixed(5) + ',' + b.getWest().toFixed(5) + ','
      + b.getNorth().toFixed(5) + ',' + b.getEast().toFixed(5) + '|' + size.x + 'x' + size.y;
  }

  /** Пересобрать картинки под видимый экстент (moveend/zoomend с дебаунсом). */
  function requestExtent() {
    if (!GEOMET || !frames.length) return;
    if (gesturing) return;   // 1.0.20: жест ещё идёт — соберём набор по его окончании
    var key = extentKeyNow();
    if (key === extentKey && (set || pending)) { ensureCoverage(); return; }
    extentKey = key;
    ensureCoverage();
    var ns = newSet();
    ns.want = (set && set.cur >= 0) ? Math.min(set.cur, frames.length - 1) : defaultWant();
    if (pending) dropSet(pending);
    pending = ns;
    setTimeout(maybeSwap, 3000);   // не ждём бесконечно, даже если кадр не пришёл
  }

  function noData() {
    stop();
    dropCoverage();
    try { if (window.MW && window.MW.frame) window.MW.frame(0, 0, '--:--'); } catch (e) {}
    status((GEOMET && GEOMET.nodata) || 'No radar data');
  }

  /**
   * 1.0.15: времена кадров прогноза (мс), строго после последнего наблюдённого кадра.
   * Берутся из Dimension слоёв экстраполяции (rain→rain, snow→snow); если у двух
   * типов осадков окна не совпали — берётся пересечение (чтобы кадр существовал
   * и для дождя, и для снега). Максимум 13 кадров (горизонт +72 минуты).
   */
  function forecastTimes(g, lastObs) {
    var r = (g.fc && g.fc.rain && g.fc.rain.times) || [];
    var s = (g.fc && g.fc.snow && g.fc.snow.times) || [];
    var pick;
    if (r.length && s.length) {
      var set = {};
      for (var i = 0; i < s.length; i++) set[s[i]] = true;
      pick = [];
      for (var j = 0; j < r.length; j++) if (set[r[j]]) pick.push(r[j]);
      if (!pick.length) pick = r;
    } else {
      pick = r.length ? r : s;
    }
    var out = [];
    for (var k = 0; k < pick.length; k++) {
      var ms = pick[k] * 1000;
      if (ms > lastObs && out.indexOf(ms) < 0) out.push(ms);
    }
    out.sort(function (a, b) { return a - b; });
    return out.slice(0, 13);
  }

  function loadRadar() {
    stop();
    var raw = '';
    try { raw = window.MW && window.MW.geomet ? window.MW.geomet() : ''; } catch (e) { raw = ''; }
    var g = null;
    try { g = raw ? JSON.parse(raw) : null; } catch (e) { g = null; }
    if (!g || !g.base || !g.rain || !g.snow) { noData(); return; }
    var ts = g.times || [];
    var next = [];
    var fcFlags = [];
    for (var i = 0; i < ts.length; i++) {
      var ms = ts[i] * 1000;
      if (ms > 0) { next.push(ms); fcFlags.push(false); }
    }
    next.sort(function (a, b) { return a - b; });
    if (!next.length) { noData(); return; }
    // 1.0.15: кадры прогноза (экстраполяция) — строго после последнего наблюдённого
    var lastObs = next[next.length - 1];
    var fc = forecastTimes(g, lastObs);
    for (var k = 0; k < fc.length; k++) { next.push(fc[k]); fcFlags.push(true); }
    FC = (g.fc && g.fc.rain && g.fc.rain.layer) ? g.fc : null;
    var same = frames.length === next.length && frames[0] === next[0]
      && frames[frames.length - 1] === next[next.length - 1];
    GEOMET = g;
    frames = next;
    frameFc = fcFlags;
    LAST_OBS = -1;
    for (var q = 0; q < fcFlags.length; q++) if (!fcFlags[q]) LAST_OBS = q;
    covOn = !!cfg.coverage;
    // 1.0.20: разделитель «now» на таймлайне (граница наблюдение → прогноз)
    try {
      if (window.MW && window.MW.frameNow) window.MW.frameNow(LAST_OBS, frames.length);
    } catch (e) {}
    if (same && set && !set.dropped) {
      // времена те же — картинки не трогаем (контур могли включить/выключить в настройках)
      setStatusFrames();
      ensureCoverage();
      start();
      return;
    }
    if (pending) { dropSet(pending); pending = null; }
    var old = set;
    set = null;
    curFrame = -1;
    extentKey = '';
    if (old) dropSet(old);
    requestExtent();
  }

  /**
   * 1.0.20: один запрос на ФИНАЛЬНЫЙ экстент. Пока идёт жест (pan/pinch/зум), новый
   * набор кадров не собираем вовсе — иначе каждый промежуточный moveend запускал
   * 13+ GetMap. Дебаунс 300 мс (ТЗ 4: 250–400 мс).
   */
  var gesturing = false, MOVE_DEBOUNCE_MS = 300;
  map.on('movestart zoomstart', function () { gesturing = true; });
  map.on('moveend zoomend', function () {
    gesturing = false;
    if (moveTimer) clearTimeout(moveTimer);
    moveTimer = setTimeout(function () {
      moveTimer = null;
      if (gesturing) return;
      if (isRadar()) { if (GEOMET && frames.length) requestExtent(); }
      else ensureSingle();
    }, MOVE_DEBOUNCE_MS);
  });

  // ---------------------------------------------------------------- слои карты (1.0.16)
  // Не-радарные слои GeoMet (ветер, порывы, осадки, молнии, предупреждения) — один
  // кадр WMS на видимый экстент (L.imageOverlay, как радар), перезапрос на
  // moveend/zoomend с дебаунсом. Анимации и покрытия у них нет.
  var SPECS = null;      // { id: { layer, style, time, useTime, interp, opacity } } из MW.layerSpecs()
  var single = null;     // L.imageOverlay одиночного слоя
  var singleKey = '';    // ключ (слой + экстент + время): без изменений — картинку не трогаем

  function layerId() { return cfg.layer || 'radar'; }
  function isRadar() { return layerId() === 'radar'; }

  function loadSpecs() {
    SPECS = null;
    try {
      if (window.MW && window.MW.layerSpecs) SPECS = JSON.parse(window.MW.layerSpecs());
    } catch (e) { SPECS = null; }
  }

  function dropSingle() {
    if (single) { try { map.removeLayer(single); } catch (e) {} }
    single = null;
    singleKey = '';
  }

  /** URL GetMap одиночного слоя — собирает RadarUrls.layerMapUrl (Java, под тестами). */
  function singleUrl(sp, bb, cssW, cssH) {
    try {
      if (window.MW && window.MW.layerUrl) {
        return window.MW.layerUrl(sp.layer, sp.style,
          bb.minx, bb.miny, bb.maxx, bb.maxy, cssW, cssH, dpr(),
          sp.time || 0, !!sp.interp, !!sp.useTime);
      }
    } catch (e) {}
    return '';
  }

  /** Один кадр выбранного слоя на видимый экстент. */
  function ensureSingle() {
    var id = layerId();
    if (id === 'radar') { dropSingle(); return; }
    if (!SPECS) loadSpecs();
    var sp = SPECS && SPECS[id];
    if (!sp) { dropSingle(); return; }
    var b = map.getBounds();
    var sz = cssSize(map.getSize().x, map.getSize().y);
    // 1.0.20: ключ кэша = <provider>:<layer>:<style>:<time>:<w>x<h>:<bbox_hash>
    // sp.time приходит из Java в секундах, а frameKey ждёт миллисекунды
    var key = frameKey(sp, (sp.time || 0) * 1000, bounds3857(), sz.w, sz.h);
    if (key === singleKey && single) return;
    singleKey = key;
    var url = singleUrl(sp, bounds3857(), sz.w, sz.h);
    if (!url) { singleKey = ''; return; }
    // 1.0.18: предыдущий слой снимаем СРАЗУ, до загрузки нового. Раньше старый
    // висел под новым, пока тот не придёт, и переключение слоёв выглядело как
    // наложение двух картинок (замечание владельца).
    if (single) { try { map.removeLayer(single); } catch (e) {} single = null; }
    var nl = L.imageOverlay(url, b,
      { opacity: (sp.opacity > 0 ? sp.opacity : 0.7), interactive: false, zIndex: 6 }).addTo(map);
    single = nl;
    nl.on('error', function () {
      try { map.removeLayer(nl); } catch (e) {}
      if (single === nl) { single = null; singleKey = ''; }
    });
    // подпись внизу: имя слоя + время кадра (время в местном поясе, как у радара)
    try {
      if (window.MW && window.MW.frame) {
        window.MW.frame(0, 0, sp.time ? fmtTime(sp.time * 1000) : '--:--', false);
      }
    } catch (e) {}
  }

  /** Переход на не-радарный слой: радарные кадры и покрытие убираем. */
  function loadSingle() {
    stop();
    if (moveTimer) { clearTimeout(moveTimer); moveTimer = null; }
    if (pending) { dropSet(pending); pending = null; }
    if (set) { dropSet(set); set = null; }
    curFrame = -1;
    extentKey = '';
    dropCoverage();
    loadSpecs();
    ensureSingle();
    status((GEOMET && GEOMET.attribution) || 'ECCC / GeoMet');
  }

  /** Переключение слоя карты (вызывает нативная кнопка «Слои»). */
  function setLayer(id) {
    var nid = id || 'radar';
    var wasRadar = isRadar();
    cfg.layer = nid;
    if (nid === 'radar') {
      dropSingle();
      if (!wasRadar) {
        if (set) { dropSet(set); set = null; }
        if (pending) { dropSet(pending); pending = null; }
        frames = [];
        frameFc = [];
        LAST_OBS = -1;
        curFrame = -1;
        extentKey = '';
      }
      loadRadar();
    } else {
      loadSingle();
    }
  }

  // --------------------------------------------- 1.0.18: значение в точке (тап по карте)
  // Один тап — одна заявка в Java-мост (window.MW.pointQuery): сеть и разбор ответа
  // идут в фоне, здесь только доли точки внутри видимого экстента (0..1) и время кадра.
  function frameTimeSec() {
    if (isRadar()) {
      if (set && set.cur >= 0 && frames[set.cur]) return Math.round(frames[set.cur] / 1000);
      return 0;
    }
    var sp = SPECS && SPECS[layerId()];
    return (sp && sp.time) ? sp.time : 0;
  }

  function pointQuery(ev) {
    if (!ev || !ev.latlng) return;
    var bb = bounds3857();
    var size = map.getSize();
    if (!(bb.maxx > bb.minx) || !(bb.maxy > bb.miny) || !(size.x > 0) || !(size.y > 0)) return;
    var pt = L.Projection.SphericalMercator.project(ev.latlng);
    var fx = (pt.x - bb.minx) / (bb.maxx - bb.minx);
    var fy = (bb.maxy - pt.y) / (bb.maxy - bb.miny);
    if (!(fx >= 0 && fx <= 1) || !(fy >= 0 && fy <= 1)) return;
    try {
      if (window.MW && window.MW.pointQuery) {
        window.MW.pointQuery(layerId(), bb.minx, bb.miny, bb.maxx, bb.maxy,
          size.x, size.y, dpr(), fx, fy, frameTimeSec());
      }
    } catch (e) {}
  }

  map.on('click', pointQuery);

  // 1.0.13: play/pause и перемотка — из нативной панели (MW_JS.setPlaying / MW_JS.seek)

  window.MW_JS = {
    setAlerts: function (list) { drawAlerts(list); },
    reloadRadar: function () {
      if (isRadar()) loadRadar(); else { loadSpecs(); singleKey = ''; ensureSingle(); }
    },
    /** Синхронизация признака снежного радара из Java после фонового чтения кэша. */
    setSnow: function (sn) {
      var b = !!sn;
      if (cfg.snow === b) return;
      cfg.snow = b;
      covKey = '';
      if (isRadar()) {
        if (pending) { dropSet(pending); pending = null; }
        if (set) { dropSet(set); set = null; }
        extentKey = '';
        ensureCoverage();
        loadRadar();
      }
    },
    /** 1.0.16: переключение слоя карты (radar|wind|gust|precip|lightning|alerts). */
    setLayer: function (id) {
      setLayer(id);
    },
    setPlaying: function (p) {
      playing = !!p;
      if (playing) start(); else stop();
    },
    /** Нативные кнопки зума (48dp поверх WebView). */
    zoomIn: function () {
      map.zoomIn();
    },
    zoomOut: function () {
      map.zoomOut();
    },
    /** Нативный SeekBar: позиция кадра в списке кадров (0..N-1). */
    seek: function (p) {
      var i = parseInt(p, 10);
      if (isNaN(i) || !set || !set.items.length) return;
      if (i < 0) i = 0;
      if (i >= set.items.length) i = set.items.length - 1;
      flipTo(set, i);
    },
    /** Скорость анимации в процентах (50|100|150|200) — без перезагрузки страницы. */
    setSpeed: function (percent) {
      var p = parseInt(percent, 10);
      cfg.speed = (p > 0) ? p : 100;
      if (playing) start();
    }
  };

  if (isRadar()) loadRadar(); else loadSingle();
})();
