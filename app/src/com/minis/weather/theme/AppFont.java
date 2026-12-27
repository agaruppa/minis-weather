package com.minis.weather.theme;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.minis.weather.data.Store;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Шрифт из Minis Launcher (как цвета темы в ThemeManager), без ручного выбора.
 *
 * Контракт провайдера лончера:
 *   content://io.github.agaruppa.minislauncher.theme/v1/font
 *       одна строка: font_id (TEXT), font_name (TEXT), font_hash (TEXT, sha256 TTF; пусто для system),
 *       updated_at (INTEGER);
 *   content://io.github.agaruppa.minislauncher.theme/v1/font/file
 *       openFileDescriptor(uri, "r") → поток TTF текущего шрифта (FileNotFoundException для system);
 *   notifyChange приходит на content://io.github.agaruppa.minislauncher.theme и на .../v1/font.
 *
 * Поведение: сверяем font_hash с закэшированным; изменился — копируем TTF в files/launcher-font.ttf
 * и применяем Typeface.createFromFile ко всем текстам (см. {@link #applyAll(View)}).
 * font_id="system", пустой хэш или недоступный лончер → системный шрифт (кэш сохраняется,
 * чтобы офлайн-запуск не терял последний шрифт).
 */
public final class AppFont {

    private static final String TAG = "MinisWeatherFont";

    public static final String AUTHORITY = FontRules.AUTHORITY;
    public static final Uri BASE_URI = Uri.parse(FontRules.BASE);
    public static final Uri FONT_URI = Uri.parse(FontRules.URI_FONT);
    public static final Uri FONT_FILE_URI = Uri.parse(FontRules.URI_FONT_FILE);

    /** font_id, означающий «системный шрифт». */
    public static final String SYSTEM = FontRules.SYSTEM;
    /** Файл кэша шрифта в filesDir. */
    public static final String FILE_NAME = FontRules.FILE_NAME;

    public static final String PREF_HASH = "launcher_font_hash";
    public static final String PREF_ID = "launcher_font_id";
    public static final String PREF_NAME = "launcher_font_name";

    /** Что делать с шрифтом. */
    public static final int ACT_SYSTEM = FontRules.ACT_SYSTEM;
    public static final int ACT_CACHED = FontRules.ACT_CACHED;
    public static final int ACT_DOWNLOAD = FontRules.ACT_DOWNLOAD;

    private static final ExecutorService BG = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final CopyOnWriteArrayList<Runnable> LISTENERS = new CopyOnWriteArrayList<Runnable>();

    private static Typeface sTypeface;
    private static String sAppliedHash = "";
    private static int sGeneration = 0;

    private AppFont() {
    }

    // ------------------------------------------------------------------ чистая логика (тесты)

    public static String normHash(String h) {
        return h == null ? "" : h.trim().toLowerCase(Locale.US);
    }

    /** font_id="system", пустой/отсутствующий id или пустой хэш → системный шрифт. */
    public static boolean isSystem(String fontId, String fontHash) {
        String id = fontId == null ? "" : fontId.trim();
        if (id.length() == 0) return true;
        if (SYSTEM.equalsIgnoreCase(id)) return true;
        return normHash(fontHash).length() == 0;
    }

    /**
     * Решение по шрифту:
     *   system/пусто            → ACT_SYSTEM (системная гарнитура);
     *   хэш совпал с кэшем      → ACT_CACHED (файл уже на диске);
     *   хэш новый или файла нет → ACT_DOWNLOAD.
     */
    public static int decide(String fontId, String fontHash, String cachedHash, boolean cachedFileOk) {
        if (isSystem(fontId, fontHash)) return ACT_SYSTEM;
        String h = normHash(fontHash);
        if (cachedFileOk && h.equals(normHash(cachedHash))) return ACT_CACHED;
        return ACT_DOWNLOAD;
    }

    /** Откат, если скачать шрифт не удалось: последний сохранённый TTF, иначе системный. */
    public static int fallback(boolean cachedFileOk) {
        return cachedFileOk ? ACT_CACHED : ACT_SYSTEM;
    }

    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return hex(md.digest(data));
        } catch (Exception e) {
            return "";
        }
    }

    public static String sha256Hex(File f) {
        InputStream in = null;
        try {
            in = new FileInputStream(f);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            return hex(md.digest());
        } catch (Throwable t) {
            return "";
        } finally {
            close(in);
        }
    }

    static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte x : b) {
            sb.append(Character.forDigit((x >> 4) & 0xF, 16));
            sb.append(Character.forDigit(x & 0xF, 16));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ состояние/применение

    public static File cacheFile(Context ctx) {
        return new File(ctx.getApplicationContext().getFilesDir(), FILE_NAME);
    }

    /** Действующая гарнитура: кэшированный TTF из лончера, иначе системная. Никогда не null. */
    public static Typeface typeface(Context ctx) {
        synchronized (AppFont.class) {
            if (sTypeface != null) return sTypeface;
            return loadCached(ctx);
        }
    }

    /** true, если сейчас действует пользовательский шрифт из лончера. */
    public static boolean hasCustom(Context ctx) {
        return typeface(ctx) != Typeface.DEFAULT;
    }

    public static String appliedHash() {
        return sAppliedHash;
    }

    public static int generation() {
        return sGeneration;
    }

    /** Подхватить кэш с диска (после перезапуска процесса). */
    private static Typeface loadCached(Context ctx) {
        Context app = ctx.getApplicationContext();
        Store st = new Store(app);
        String hash = normHash(st.get(PREF_HASH, ""));
        File f = cacheFile(app);
        if (hash.length() > 0 && f.isFile() && f.length() > 64) {
            try {
                sTypeface = Typeface.createFromFile(f);
                sAppliedHash = hash;
                return sTypeface;
            } catch (Throwable t) {
                Log.w(TAG, "cached font unusable: " + t);
                f.delete();
            }
        }
        sTypeface = Typeface.DEFAULT;
        sAppliedHash = "";
        return sTypeface;
    }

    /** Сверка с лончером (блокирующая; вызывать из фонового потока). true — гарнитура сменилась. */
    public static boolean sync(Context ctx) {
        Context app = ctx.getApplicationContext();
        Store st = new Store(app);
        String id = null, name = null, hash = null;
        boolean providerOk = false;
        Cursor c = null;
        try {
            ContentResolver cr = app.getContentResolver();
            c = cr.query(FONT_URI, null, null, null, null);
            if (c != null && c.moveToFirst()) {
                providerOk = true;
                for (int i = 0; i < c.getColumnCount(); i++) {
                    String n = c.getColumnName(i);
                    n = n == null ? "" : n.toLowerCase(Locale.US);
                    String v = c.getString(i);
                    if (n.equals("font_id")) id = v;
                    else if (n.equals("font_hash")) hash = v;
                    else if (n.equals("font_name")) name = v;
                }
            }
        } catch (Throwable t) {
            providerOk = false;
        } finally {
            close(c);
        }

        File file = cacheFile(app);
        String cachedHash = normHash(st.get(PREF_HASH, ""));
        boolean fileOk = file.isFile() && file.length() > 64;

        if (!providerOk) {
            // лончер недоступен: последний сохранённый TTF, иначе системный
            return apply(app, fallback(fileOk) == ACT_CACHED ? cachedHash : "");
        }

        int action = decide(id, hash, cachedHash, fileOk);
        String want;
        if (action == ACT_SYSTEM) {
            want = "";
        } else if (action == ACT_CACHED) {
            want = normHash(hash);
        } else if (download(app, normHash(hash))) {
            want = normHash(hash);
        } else {
            want = fallback(fileOk) == ACT_CACHED ? cachedHash : "";
        }
        if (id != null) st.set(PREF_ID, id.trim());
        if (name != null) st.set(PREF_NAME, name);
        return apply(app, want);
    }

    /** Применить гарнитуру с указанным хэшем ("" — системная). */
    private static synchronized boolean apply(Context app, String wantHash) {
        Store st = new Store(app);
        if (sTypeface == null) loadCached(app);
        String want = normHash(wantHash);
        if (want.equals(sAppliedHash)) {
            st.set(PREF_HASH, want);
            return false;
        }
        Typeface tf = Typeface.DEFAULT;
        if (want.length() > 0) {
            File f = cacheFile(app);
            if (f.isFile() && f.length() > 64) {
                try {
                    tf = Typeface.createFromFile(f);
                } catch (Throwable t) {
                    Log.w(TAG, "font file unusable: " + t);
                    f.delete();
                    want = "";
                    tf = Typeface.DEFAULT;
                }
            } else {
                want = "";
            }
        } else {
            cacheFile(app).delete();
        }
        sTypeface = tf;
        sAppliedHash = want;
        st.set(PREF_HASH, want);
        sGeneration++;
        fire();
        return true;
    }

    /** Скопировать TTF из провайдера лончера во временный файл, сверить sha256, подменить кэш. */
    private static boolean download(Context app, String expectHash) {
        File tmp = new File(app.getFilesDir(), FILE_NAME + ".tmp");
        File dst = cacheFile(app);
        ParcelFileDescriptor pfd = null;
        InputStream in = null;
        FileOutputStream out = null;
        boolean ok = false;
        try {
            ContentResolver cr = app.getContentResolver();
            pfd = cr.openFileDescriptor(FONT_FILE_URI, "r");
            if (pfd == null) return false;
            in = new FileInputStream(pfd.getFileDescriptor());
            out = new FileOutputStream(tmp);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                md.update(buf, 0, n);
            }
            out.flush();
            close(out);
            out = null;
            if (tmp.length() <= 64) return false;
            String got = hex(md.digest());
            if (expectHash.length() > 0 && !expectHash.equals(got)) {
                Log.w(TAG, "font hash mismatch: want " + expectHash + ", got " + got);
                return false;
            }
            if (dst.exists()) dst.delete();
            ok = tmp.renameTo(dst);
            if (!ok) {
                // rename не сработал — копируем потоком
                InputStream src = new FileInputStream(tmp);
                FileOutputStream fo = new FileOutputStream(dst);
                try {
                    while ((n = src.read(buf)) > 0) fo.write(buf, 0, n);
                    fo.flush();
                } finally {
                    close(src);
                    close(fo);
                }
                ok = dst.isFile() && dst.length() > 64;
            }
            return ok;
        } catch (Throwable t) {
            Log.w(TAG, "font download failed: " + t);
            return false;
        } finally {
            close(in);
            close(out);
            close(pfd);
            if (tmp.exists()) tmp.delete();
        }
    }

    /** Сверка в фоне; результат (изменился ли шрифт) — в главном потоке. */
    public static void syncAsync(final Context ctx, final SyncDone done) {
        final Context app = ctx.getApplicationContext();
        BG.execute(new Runnable() {
            @Override
            public void run() {
                boolean changed = false;
                try {
                    changed = sync(app);
                } catch (Throwable t) {
                    Log.w(TAG, "sync failed: " + t);
                }
                final boolean ch = changed;
                if (done != null) {
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            done.onSynced(ch);
                        }
                    });
                }
            }
        });
    }

    /** Наблюдатель за шрифтом лончера: общий URI + v1/font (потомки общего URI). */
    public static void observe(Context ctx, final SyncDone done) {
        try {
            final Context app = ctx.getApplicationContext();
            ContentResolver cr = app.getContentResolver();
            ContentObserver obs = new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    syncAsync(app, done);
                }

                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    syncAsync(app, done);
                }
            };
            // notifyForDescendants=true покрывает и общий URI, и .../v1/font
            cr.registerContentObserver(BASE_URI, true, obs);
            cr.registerContentObserver(FONT_URI, true, obs);
        } catch (Throwable t) {
            Log.w(TAG, "observe failed: " + t);
        }
    }

    public interface SyncDone {
        void onSynced(boolean changed);
    }

    // ------------------------------------------------------------------ подписка UI

    public static void addListener(Runnable r) {
        if (r != null && !LISTENERS.contains(r)) LISTENERS.add(r);
    }

    public static void removeListener(Runnable r) {
        LISTENERS.remove(r);
    }

    private static void fire() {
        if (LISTENERS.isEmpty()) return;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                for (Runnable r : LISTENERS) {
                    try {
                        r.run();
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }

    // ------------------------------------------------------------------ применение к текстам

    /**
     * Обёртка контекста Activity для масштаба шрифта приложения (вызывается из attachBaseContext).
     * Умножает системный fontScale на выбранный пользователем коэффициент (0.80..1.50).
     * На виджет не влияет: виджет использует Application context и свой отдельный размер w_size.
     */
    public static Context wrapContext(Context base) {
        if (base == null) return null;
        try {
            SharedPreferences sp = base.getSharedPreferences(Store.PREF, Context.MODE_PRIVATE);
            int pct = FontRules.clampScale(sp.getInt(Store.K_APP_FONT_SCALE, FontRules.SCALE_DEFAULT));
            float mult = FontRules.scaleFactor(pct);
            if (Math.abs(mult - 1f) < 0.001f) return base;
            Configuration cfg = new Configuration(base.getResources().getConfiguration());
            float cur = cfg.fontScale > 0f ? cfg.fontScale : 1f;
            cfg.fontScale = cur * mult;
            return base.createConfigurationContext(cfg);
        } catch (Throwable t) {
            return base;
        }
    }

    /** Проставить гарнитуру всем TextView в дереве (стиль bold/italic сохраняется). */
    public static void applyAll(View root) {
        if (root == null) return;
        applyRecursive(root, typeface(root.getContext()));
    }

    private static void applyRecursive(View v, Typeface tf) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            Typeface cur = t.getTypeface();
            int style = cur == null ? Typeface.NORMAL : cur.getStyle();
            // 1.0.17: производная гарнитура кэшируется по стилю, а setTypeface зовётся
            // только при реальной смене — иначе Typeface.create каждый раз давал новый
            // объект, TextView делал relayout, а v.invalidate() на КАЖДОМ view (включая
            // контейнеры) перерисовывал всё дерево на каждый onActivityResumed.
            Typeface want = typeface(t.getContext(), style);
            if (cur != want) {
                try {
                    t.setTypeface(want, style);
                } catch (Throwable ignored) {
                }
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            int n = g.getChildCount();
            for (int i = 0; i < n; i++) applyRecursive(g.getChildAt(i), tf);
        }
    }

    private static Typeface sDerivedBase;
    private static final Typeface[] DERIVED = new Typeface[4];

    /** Гарнитура заданного начертания; производные (BOLD/ITALIC) кэшируются. */
    public static synchronized Typeface typeface(Context ctx, int style) {
        Typeface base = typeface(ctx);
        if (sDerivedBase != base) {
            sDerivedBase = base;
            for (int i = 0; i < DERIVED.length; i++) DERIVED[i] = null;
        }
        int idx = style & 3;
        if (idx == 0) return base;
        Typeface t = DERIVED[idx];
        if (t == null) {
            t = Typeface.create(base, style);
            DERIVED[idx] = t;
        }
        return t;
    }

    private static void close(Cursor c) {
        if (c != null) {
            try {
                c.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void close(InputStream in) {
        if (in != null) {
            try {
                in.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void close(java.io.Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (Throwable ignored) {
            }
        }
    }
}
