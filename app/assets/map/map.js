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
  var startTimer = null;      // отложенный старт анимации (чистится в stop())
  var swapTimer = null;       // таймаут подмены экстента (чистится при новом жесте)
  var playing = true;
  var scrubbing = false;      // пользователь тянет ползунок SeekBar
  var activityPaused = false; // экран карты свёрнут (onPause)
  var RADAR_OPACITY = 0.7;
  var ADD_STEP_MS = 40;       // шаг постановки картинок в очередь: плавно и без пауз
  var IN_FLIGHT_MAX = 6;      // максимум одновременных загрузок кадров радара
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

  /**
   * Анимируемые кадры радара: нативное разрешение GeoMet = 1 км, поэтому 960 px по
   * длинной стороне (≤ 480 Кп) даёт в ~2× запас резкости, но в 3–4× меньше трафика,
   * быстрее рендер GeoMet и в 3–4× быстрее клиентский фильтр вирги.
   */
  var RADAR_MAX_SIDE = 960, RADAR_MAX_PIXELS = 480000;
  function radarCssSize(cssW, cssH) {
    var d = dpr();
    var w = cssW, h = cssH;
    var longPx = Math.max(w, h) * d;
    if (longPx > RADAR_MAX_SIDE) { var k = RADAR_MAX_SIDE / longPx; w *= k; h *= k; }
    var px = (w * d) * (h * d);
    if (px > RADAR_MAX_PIXELS) { var k2 = Math.sqrt(RADAR_MAX_PIXELS / px); w *= k2; h *= k2; }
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
    var sz = radarCssSize(size.x, size.y);
    var s = {
      bounds: b, bb: bounds3857(), cssW: sz.w, cssH: sz.h,
      items: [], ready: 0, failed: 0, inFlight: 0, cur: -1, want: defaultWant(),
      queue: [], dropped: false, addedCount: 0, pumpTimer: null,
      born: Date.now()
    };
    for (var i = 0; i < frames.length; i++) {
      s.items.push({ rain: null, snow: null, rainOk: false, snowOk: false, loaded: false, failed: false, added: false });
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

  // ------------------------------------------- 1.0.24: порог интенсивности (фильтр)
  // Слабые отражения возле радара часто вирга (снег на высоте испаряется до земли).
  // Картинку GetMap со штатным стилем рисуем в canvas и обнуляем альфу у пикселей ниже
  // порога. Значение пикселя — по ближайшему цвету палитры легенды GeoMet (у Radar-Rain
  // и Radar-Snow палитра одна, индекс 0 = низ шкалы 0.1, 364 = верх). Порог (индекс)
  // приходит из Java: RadarFilter.minIndex(). Если canvas недоступен (CORS/ошибка) —
  // показываем кадр без фильтра, как раньше.
  var PAL_HEX =
    '98cbfe92cafd8cc8fd85c6fc7fc4fb79c3fb72c1fa6cbff96cbff966bef95fbcf859baf753b8f74cb7f646b5f540b3f5' +
    '39b2f439b2f433b0f32caef326adf220abf119a9f113a7f00da6ef06a4ef06a4ef00a2ee00a2ee00a6e800a9e100addb' +
    '00b0d400b4ce00b7c700b7c700bac100bebb00c1b400c5ae00c8a700cca100cf9a00d39400d39400d68e00d98700dd81' +
    '00e07a00e47400e76d00eb6700ee6100ee6100f25a00f55400f55400f35000f14d00ef4900ed4600eb4200eb4200e93f' +
    '00e73b00e43800e23400e03100de2d00dc2a00da2600da2600d82300d61f00d41c00d21800d01500ce1100cc0e00c90a' +
    '00c90a00c70700c50300c30000c30000c10000bf0000bc0000ba0000ba0000b80000b50000b30000b10000ae0000ac00' +
    '00aa0000a70000a70000a50000a30000a000009e00009c00009900009700009500009500009200009000008e00008b00' +
    '008b00048c01078d010b8d020b8d020f8e03128f04168f041a90051e90062191062592072992082992082c9308309409' +
    '34940a37950b3b950b3f960c42970d46970d46970d4a980e4e990f519910559a10599a11599a11609e1166a11266a112' +
    '6da41274a7137baa1382ae1489b11490b41597b7159eba159eba15a4be16abc116b2c417b9c717c0ca18c7ce18ced119' +
    'd5d419d5d419dcd71ae2da1ae9de1bf0e11bf7e41bfee71cfee71cfee51bfee51bfee21afee018fede17fedb16fed915' +
    'fed714fed413fed211fed211fecf10fecd0ffecb0efec80dfec60cfec40afec109febf08febf08febd07feba06feb805' +
    'feb503feb302feb101feae00feae00feae00feac00feaa00fea700fea500fea300fea000fe9e00fe9c00fe9c00fe9900' +
    'fe9700fe9500fe9200fe9000fe8e00fe8b00fe8900fe8900fe8700fe8400fe8200fe8000fe7e00fe7b00fe7900fe7700' +
    'fe7700fe7700fe7300fe6f00fe6b00fe6700fe6300fe5f00fe5b00fe5b00fe5700fe5300fe5000fe4c00fe4800fe4400' +
    'fe4000fe3c00fe3c00fe3800fe3400fe3000fe2c00fe2900fe2500fe2100fe1d00fe1d00fe1900fe1900fe1805fe170b' +
    'fe1610fe1515fe141bfe1320fe1320fe1225fe112bfe1030fe0f36fe0e3bfe0d40fe0c46fe0b4bfe0b4bfe0a50fe0956' +
    'fe085bfe0760fe0666fe056bfe0470fe0376fe0376fe027bfe0180fe0180fa0383f70486f30689f0088bec0a8eec0a8e' +
    'e90b91e50d94e20f96de1099db129cd7149fd415a1d017a4d017a4cd19a7c91baac61cacc21eafbf20b2bb21b5b723b7' +
    'b425bab425bab026bdad28bfa92ac2a92ac2a728c1a427bfa125be9f24bc9f24bc9c22bb9a21b9971fb7941eb6921cb4' +
    '8f1ab38d19b18a17b08a17b08716ae8514ad8213ab8011aa7d10a87a0ea7780da5750ba4750ba4720aa27008a06d079f' +
    '6b059d6b059d6a059d6a059d6a049d6a049d6a049d6a049c69049c69049c69039c69039c69039b68039b68039b68029b' +
    '68029b68029a67029a67029a67019a67019a670199670199660199660199660099660099660098';
  var PAL = null;              // Int16 r,g,b по индексу палитры
  var LUT = null;              // 6 бит на канал → индекс+1 (0 — ещё не считали)
  var MIN_IDX = 0;             // текущий порог (0 — выключен)
  var fCanvas = null, fCtx = null;
  var fQueue = [], fBusy = false;

  function readMinIdx() {
    try {
      if (window.MW && window.MW.radarMinIdx) return parseInt(window.MW.radarMinIdx(), 10) || 0;
    } catch (e) {}
    return parseInt(cfg.minIdx, 10) || 0;
  }

  function palIdx(r, g, b) {
    if (!PAL) {
      var n = PAL_HEX.length / 6;
      PAL = new Int16Array(n * 3);
      for (var i = 0; i < n; i++) {
        PAL[i * 3] = parseInt(PAL_HEX.substr(i * 6, 2), 16);
        PAL[i * 3 + 1] = parseInt(PAL_HEX.substr(i * 6 + 2, 2), 16);
        PAL[i * 3 + 2] = parseInt(PAL_HEX.substr(i * 6 + 4, 2), 16);
      }
      LUT = new Uint16Array(1 << 18);
    }
    var key = ((r >> 2) << 12) | ((g >> 2) << 6) | (b >> 2);
    var v = LUT[key];
    if (v) return v - 1;
    var qr = (r & 0xFC) + 2, qg = (g & 0xFC) + 2, qb = (b & 0xFC) + 2;
    var best = 0, bd = 1e9;
    for (var k = 0, m = PAL.length / 3; k < m; k++) {
      var dr = PAL[k * 3] - qr, dg = PAL[k * 3 + 1] - qg, db = PAL[k * 3 + 2] - qb;
      var d = dr * dr + dg * dg + db * db;
      if (d < bd) { bd = d; best = k; }
    }
    LUT[key] = best + 1;
    return best;
  }

  /** Отфильтровать картинку; cb(blobUrl, netErr): netErr=true — ошибка сети, без повторного запроса. */
  function filterImage(url, minIdx, s, cb) {
    var img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = function () {
      if (s && s.dropped) return;
      fQueue.push({ img: img, min: minIdx, s: s, cb: cb });
      fPump();
    };
    img.onerror = function () {
      if (s && s.dropped) return;
      try { cb(null, true); } catch (e) {}
    };
    img.src = url;
  }

  function fPump() {
    if (fBusy) return;
    while (fQueue.length) {
      var job = fQueue.shift();
      if (job.s && job.s.dropped) continue;
      fBusy = true;
      var finished = false;
      function done(u) {
        if (finished) return;
        finished = true;
        fBusy = false;
        if (job.s && job.s.dropped) {
          if (u) { try { URL.revokeObjectURL(u); } catch (e) {} }
        } else {
          try { job.cb(u, false); } catch (e) {}
        }
        if (fQueue.length) setTimeout(fPump, 0);
      }
      try {
        var img = job.img;
        var w = img.naturalWidth, h = img.naturalHeight;
        if (!(w > 0 && h > 0)) { done(null); return; }
        if (!fCanvas) {
          fCanvas = document.createElement('canvas');
          fCtx = fCanvas.getContext('2d', { willReadFrequently: true }) || fCanvas.getContext('2d');
        }
        if (fCanvas.width !== w) fCanvas.width = w;
        if (fCanvas.height !== h) fCanvas.height = h;
        fCtx.clearRect(0, 0, w, h);
        fCtx.drawImage(img, 0, 0);
        var data = fCtx.getImageData(0, 0, w, h);
        var p = data.data, min = job.min;
        var u32 = typeof Uint32Array !== 'undefined' ? new Uint32Array(p.buffer) : null;
        var changed = false;
        if (u32) {
          for (var j = 0, m = u32.length; j < m; j++) {
            if (u32[j] === 0) continue;
            var off = j << 2;
            if (p[off + 3] !== 0 && palIdx(p[off], p[off + 1], p[off + 2]) < min) {
              u32[j] = 0;
              changed = true;
            }
          }
        } else {
          for (var i = 0, n = p.length; i < n; i += 4) {
            if (p[i + 3] !== 0 && palIdx(p[i], p[i + 1], p[i + 2]) < min) {
              p[i + 3] = 0;
              changed = true;
            }
          }
        }
        // Если ничего не отфильтровано — не тратим CPU на перекодирование, берём кэш браузера
        if (!changed) { done(null); return; }
        fCtx.putImageData(data, 0, 0);
        if (fCanvas.toBlob) {
          // WebP с альфа-каналом в Chromium WebView кодируется в 4–6× быстрее PNG
          fCanvas.toBlob(function (blob) {
            if (blob && blob.size > 0) {
              done(URL.createObjectURL(blob));
            } else {
              fCanvas.toBlob(function (png) {
                done(png ? URL.createObjectURL(png) : null);
              }, 'image/png');
            }
          }, 'image/webp', 0.92);
        } else {
          done(null);
        }
      } catch (e) {
        done(null);   // canvas «испачкан» (нет CORS) и т.п. — без фильтра
      }
      return;
    }
  }

  function revokeOverlay(ov) {
    try { if (ov && ov._mwBlob) URL.revokeObjectURL(ov._mwBlob); } catch (e) {}
  }

  function addFrame(s, i) {
    var it = s.items[i];
    if (!it || it.added || s.dropped) return;
    it.added = true;
    s.inFlight++;
    var t = frames[i];
    // ECCC GeoMet RRAI и RSNO содержат одно и то же отражение (дождь мм/ч vs снег см/ч):
    // рисуем ТОЛЬКО актуальный слой (cfg.snow ? snow : rain), без двойного наложения
    // и лишних сетевых запросов.
    if (cfg.snow) {
      it.rainOk = true;
      addOverlay(s, i, 'snow', frameUrl(kindFor('snow', i), t, s.bb, s.cssW, s.cssH), 4);
    } else {
      it.snowOk = true;
      addOverlay(s, i, 'rain', frameUrl(kindFor('rain', i), t, s.bb, s.cssW, s.cssH), 3);
    }
  }

  /** 1.0.24: картинка кадра — через фильтр порога (если включён), иначе как есть. */
  function addOverlay(s, i, which, url, z) {
    var it = s.items[i];
    function put(u, blob) {
      if (s.dropped) { if (blob) { try { URL.revokeObjectURL(u); } catch (e) {} } return; }
      var ov = L.imageOverlay(u, s.bounds, { opacity: 0, interactive: false, zIndex: z }).addTo(map);
      if (blob) ov._mwBlob = u;
      it[which] = ov;
      ov.on('load', function () { it[which + 'Ok'] = true; settled(s, i); });
      ov.on('error', function () { frameError(s, i); });
    }
    if (MIN_IDX > 0 && url) {
      filterImage(url, MIN_IDX, s, function (b, netErr) {
        if (netErr) { frameError(s, i); return; }
        if (b) put(b, true); else put(url, false);
      });
    } else if (url) {
      put(url, false);
    } else {
      frameError(s, i);
    }
  }

  function pump(s) {
    if (s.dropped || !s.queue.length) return;
    if (s.cur < 0 && s.addedCount >= PREFETCH_MAX) return;   // 1.0.20: не больше 8 до первого кадра
    if (s.inFlight >= IN_FLIGHT_MAX) return;
    if (s.pumpTimer) return;
    s.addedCount++;
    addFrame(s, s.queue.shift());
    if (s.queue.length && s.inFlight < IN_FLIGHT_MAX) {
      s.pumpTimer = setTimeout(function () { s.pumpTimer = null; pump(s); }, ADD_STEP_MS);
    }
  }

  function settled(s, i) {
    var it = s.items[i];
    if (!it || it.loaded || !it.rainOk || !it.snowOk) return;
    it.loaded = true;
    s.ready++;
    if (s.inFlight > 0) s.inFlight--;
    if (!s.dropped && s.queue.length) pump(s);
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
    } else if (s.cur === i) {
      // Пользователь перемотал ползунок на кадр i до его загрузки — показываем сразу по готовности
      flipTo(s, i);
    }
    setStatusFrames();
    // 1.0.15: анимация стартует, как только готов второй кадр, даже если первый
    // кадр показали раньше (иначе при медленной сети таймер не запускался вовсе).
    if (playing && !scrubbing && !activityPaused && !timer && !startTimer && s.ready >= 2) start();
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
    if (startTimer) { clearTimeout(startTimer); startTimer = null; }
  }

  function start() {
    stop();
    if (!playing || scrubbing || activityPaused || !set || set.ready < 2) return;
    // 1.0.15: предзагрузка. Крутим цикл только когда готовы ВСЕ кадры — иначе
    // на старте анимация прыгала бы через ещё не загруженные. Если какой-то кадр
    // не пришёл (set.failed > 0) — не ждём лишние 10 с.
    if (set.failed === 0 && set.ready < set.items.length && Date.now() - set.born < 10000) {
      startTimer = setTimeout(function () { startTimer = null; start(); }, 250);
      return;
    }
    var waitTicks = 0;
    timer = setInterval(function () {
      if (!set || !set.items.length) return;
      var n = set.items.length;
      var p = set.cur < 0 ? defaultWant() : set.cur;
      // Кадр меняем только на ЗАГРУЖЕННЫЙ: если следующий ещё не пришёл — держим
      // текущий и ждём (никаких прыжков). Если кадр сломан (failed) или не пришёл
      // за 12 тиков подряд — переходим к следующему загруженному.
      var j = (p + 1) % n;
      if (set.items[j].loaded) { waitTicks = 0; flipTo(set, j); return; }
      if (!set.items[j].failed) {
        if (++waitTicks < 12) return;
      }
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
    var flt = '';
    try { if (MIN_IDX > 0 && window.MW && window.MW.radarFilterLabel) flt = window.MW.radarFilterLabel() || ''; } catch (e) {}
    status(attr + ' \u00b7 ' + fmt.replace('%d', String(set ? set.ready : 0)) + (flt ? ' \u00b7 ' + flt : ''));
  }

  /** Ошибка загрузки кадра → отметить failed, продолжить очередь и при необходимости обновить caps. */
  function frameError(s, i) {
    if (s && !s.dropped) {
      var it = s.items[i];
      if (it && !it.failed && !it.loaded) {
        it.failed = true;
        s.failed++;
        if (s.inFlight > 0) s.inFlight--;
        if (s.queue.length) pump(s);
        if (s === set && playing && !scrubbing && !activityPaused && !timer && s.ready >= 2) start();
      }
    }
    var now = Date.now();
    if (now - lastRefresh < 60000) return;
    lastRefresh = now;
    try { if (window.MW && window.MW.geometRefresh) window.MW.geometRefresh(); } catch (e) {}
  }

  function dropSet(s) {
    if (!s || s.dropped) return;
    s.dropped = true;
    s.queue = [];
    if (s.pumpTimer) { clearTimeout(s.pumpTimer); s.pumpTimer = null; }
    for (var i = 0; i < s.items.length; i++) {
      var it = s.items[i];
      try {
        if (it.rain) { map.removeLayer(it.rain); revokeOverlay(it.rain); }
        if (it.snow) { map.removeLayer(it.snow); revokeOverlay(it.snow); }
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
    if (swapTimer) { clearTimeout(swapTimer); swapTimer = null; }
    swapTimer = setTimeout(function () { swapTimer = null; maybeSwap(); }, 3000);   // не ждём бесконечно, даже если кадр не пришёл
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
    // Берём времена активного продукта (снег → snow, дождь → rain), с фолбэком на соседний
    var pick = cfg.snow ? (s.length ? s : r) : (r.length ? r : s);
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
    // 1.0.24: порог сменили в настройках — картинки пересобираем, даже если времена те же
    var minIdx = readMinIdx();
    var filterChanged = minIdx !== MIN_IDX;
    MIN_IDX = minIdx;
    var prevLastObs = LAST_OBS;
    LAST_OBS = -1;
    for (var q = 0; q < fcFlags.length; q++) if (!fcFlags[q]) LAST_OBS = q;
    var same = !filterChanged && LAST_OBS === prevLastObs
      && frames.length === next.length && frames[0] === next[0]
      && frames[frames.length - 1] === next[next.length - 1];
    GEOMET = g;
    frames = next;
    frameFc = fcFlags;
    covOn = !!cfg.coverage;
    try { if (window.MW && window.MW.radarCoverage) covOn = !!window.MW.radarCoverage(); } catch (e) {}
    // 1.0.20: разделитель «now» на таймлайне (граница наблюдение → прогноз)
    try {
      if (window.MW && window.MW.frameNow) window.MW.frameNow(LAST_OBS, frames.length);
    } catch (e) {}
    if (same && ((set && !set.dropped) || (pending && !pending.dropped))) {
      // времена те же — текущую или идущую загрузку не сбрасываем (контур могли переключить в настройках)
      if (set && !set.dropped) setStatusFrames();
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
    setScrubbing: function (b) {
      scrubbing = !!b;
      if (scrubbing) stop(); else if (playing) start();
    },
    setPaused: function (b) {
      activityPaused = !!b;
      if (activityPaused) stop(); else if (playing) start();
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
      set.want = i;
      var it = set.items[i];
      if (it && !it.added) {
        var qi = set.queue.indexOf(i);
        if (qi >= 0) set.queue.splice(qi, 1);
        addFrame(set, i);
      }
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
