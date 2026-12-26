package com.minis.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import com.minis.weather.theme.AppFont;
import com.minis.weather.theme.Palette;

/**
 * Свободные векторные мини-графики на чистом Android Canvas (GPL-3.0, без сторонних библиотек)
 * для карточек главного экрана по аналогии с Apple Weather:
 *  - WindCompassView: круговой компас с рисками, стрелкой ветра и значением по центру;
 *  - PressureGaugeView: шкала барометра с рисками, стрелкой тренда (↑/↓/→) и давлением;
 *  - SunArcView: синусоида пути солнца относительно линии горизонта + текущая точка;
 *  - MoonPhaseView: фаза Луны по астрономическому расчёту;
 *  - SpectrumBarView: плавная цветная шкала (УФ / AQHI / разница «Ощущается») с маркером.
 */
public final class MetricVisuals {

    private MetricVisuals() {
    }

    /** Круговой компас ветра с 60 рисками, N/E/S/W, стрелкой направления и скоростью по центру. */
    public static final class WindCompassView extends View {
        private final Palette palette;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int windDirDeg;
        private final String speedNum;
        private final String speedUnit;

        public WindCompassView(Context c, Palette p, int windDirDeg, String speedNum, String speedUnit) {
            super(c);
            this.palette = p;
            this.windDirDeg = windDirDeg;
            this.speedNum = speedNum;
            this.speedUnit = speedUnit;
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            int sz = Ui.dp(getContext(), 112);
            setMeasuredDimension(resolveSize(sz, wSpec), resolveSize(sz, hSpec));
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float outerR = Math.min(w, h) * 0.46f;
            float tickIn = outerR - Ui.dp(getContext(), 6);
            float majorIn = outerR - Ui.dp(getContext(), 9);

            int tickDim = (palette.muted & 0x00FFFFFF) | 0x55000000;
            int tickBright = (palette.muted & 0x00FFFFFF) | 0xBB000000;
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStyle(Paint.Style.STROKE);
            for (int i = 0; i < 60; i++) {
                double rad = Math.toRadians(i * 6.0 - 90.0);
                boolean major = (i % 15 == 0);
                paint.setColor(major ? tickBright : tickDim);
                paint.setStrokeWidth(Ui.dp(getContext(), major ? 1.8f : 1f));
                float r0 = major ? majorIn : tickIn;
                c.drawLine(
                        cx + (float) Math.cos(rad) * r0,
                        cy + (float) Math.sin(rad) * r0,
                        cx + (float) Math.cos(rad) * outerR,
                        cy + (float) Math.sin(rad) * outerR,
                        paint);
            }

            // Стрелка направления ветра (метеорологический угол: откуда дует → хвост на windDirDeg, остриё на +180°)
            double fromRad = Math.toRadians(windDirDeg - 90.0);
            double toRad = Math.toRadians(windDirDeg + 90.0);
            float innerGap = outerR * 0.56f;
            float arrowOuter = outerR * 0.90f;

            paint.setColor(palette.accent);
            paint.setStrokeWidth(Ui.dp(getContext(), 2.2f));
            // Хвост (откуда дует) — кружок
            float tx = cx + (float) Math.cos(fromRad) * arrowOuter;
            float ty = cy + (float) Math.sin(fromRad) * arrowOuter;
            float tx0 = cx + (float) Math.cos(fromRad) * innerGap;
            float ty0 = cy + (float) Math.sin(fromRad) * innerGap;
            c.drawLine(tx0, ty0, tx, ty, paint);
            paint.setStyle(Paint.Style.FILL);
            c.drawCircle(tx, ty, Ui.dp(getContext(), 3.2f), paint);

            // Остриё (куда дует) — треугольник
            float hx = cx + (float) Math.cos(toRad) * arrowOuter;
            float hy = cy + (float) Math.sin(toRad) * arrowOuter;
            float hx0 = cx + (float) Math.cos(toRad) * innerGap;
            float hy0 = cy + (float) Math.sin(toRad) * innerGap;
            paint.setStyle(Paint.Style.STROKE);
            c.drawLine(hx0, hy0, hx, hy, paint);

            float headLen = Ui.dp(getContext(), 6.5f);
            double a1 = toRad + Math.toRadians(150);
            double a2 = toRad - Math.toRadians(150);
            Path tri = new Path();
            tri.moveTo(hx, hy);
            tri.lineTo(hx + (float) Math.cos(a1) * headLen, hy + (float) Math.sin(a1) * headLen);
            tri.lineTo(hx + (float) Math.cos(a2) * headLen, hy + (float) Math.sin(a2) * headLen);
            tri.close();
            paint.setStyle(Paint.Style.FILL);
            c.drawPath(tri, paint);

            // Стороны света N/E/S/W
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(AppFont.typeface(getContext()));
            float lblSp = Ui.dp(getContext(), 9.5f);
            paint.setTextSize(lblSp);
            paint.setColor(palette.muted);
            float lblR = majorIn - Ui.dp(getContext(), 7.5f);
            c.drawText("N", cx, cy - lblR + lblSp * 0.35f, paint);
            c.drawText("S", cx, cy + lblR + lblSp * 0.35f, paint);
            c.drawText("E", cx + lblR, cy + lblSp * 0.35f, paint);
            c.drawText("W", cx - lblR, cy + lblSp * 0.35f, paint);

            // Значение и единица по центру
            paint.setColor(palette.text);
            paint.setTypeface(Typeface.create(AppFont.typeface(getContext()), Typeface.BOLD));
            float numSz = Ui.dp(getContext(), 19f);
            paint.setTextSize(numSz);
            c.drawText(speedNum, cx, cy + numSz * 0.10f, paint);

            paint.setTypeface(AppFont.typeface(getContext()));
            paint.setColor(palette.muted);
            float unitSz = Ui.dp(getContext(), 10.5f);
            paint.setTextSize(unitSz);
            c.drawText(speedUnit, cx, cy + numSz * 0.10f + unitSz + Ui.dp(getContext(), 2), paint);
        }
    }

    /** Шкала барометра 270° с рисками, стрелкой тренда и давлением по центру. */
    public static final class PressureGaugeView extends View {
        private final Palette palette;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final double pressureHpa;
        private final int trend; // -1, 0, +1
        private final String valueNum;
        private final String valueUnit;
        private final String lowLabel;
        private final String highLabel;

        public PressureGaugeView(Context c, Palette p, double pressureHpa, int trend,
                                 String valueNum, String valueUnit, String lowLabel, String highLabel) {
            super(c);
            this.palette = p;
            this.pressureHpa = pressureHpa;
            this.trend = trend;
            this.valueNum = valueNum;
            this.valueUnit = valueUnit;
            this.lowLabel = lowLabel;
            this.highLabel = highLabel;
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            int sz = Ui.dp(getContext(), 112);
            setMeasuredDimension(resolveSize(sz, wSpec), resolveSize(sz, hSpec));
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h * 0.50f;
            float outerR = Math.min(w, h) * 0.45f;
            float innerR = outerR - Ui.dp(getContext(), 7.5f);

            // Нормализуем 970..1050 гПа в 0..1
            float norm = Double.isNaN(pressureHpa) ? 0.5f
                    : (float) ((pressureHpa - 970.0) / 80.0);
            if (norm < 0f) norm = 0f;
            if (norm > 1f) norm = 1f;

            int ticks = 36;
            int activeTick = Math.round(norm * (ticks - 1));
            int dimColor = (palette.muted & 0x00FFFFFF) | 0x48000000;
            int fillColor = (palette.accent & 0x00FFFFFF) | 0xAA000000;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);

            for (int i = 0; i < ticks; i++) {
                float deg = 135f + (270f * i / (ticks - 1));
                double rad = Math.toRadians(deg);
                boolean isNeedle = (i == activeTick);
                boolean isNear = Math.abs(i - activeTick) <= 2;
                paint.setColor(isNeedle ? palette.text : (isNear ? fillColor : dimColor));
                paint.setStrokeWidth(Ui.dp(getContext(), isNeedle ? 2.8f : 1.4f));
                float r0 = isNeedle ? innerR - Ui.dp(getContext(), 2) : innerR;
                float r1 = isNeedle ? outerR + Ui.dp(getContext(), 1.5f) : outerR;
                c.drawLine(
                        cx + (float) Math.cos(rad) * r0,
                        cy + (float) Math.sin(rad) * r0,
                        cx + (float) Math.cos(rad) * r1,
                        cy + (float) Math.sin(rad) * r1,
                        paint);
            }

            // Тренд (↑ / ↓ / →)
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create(AppFont.typeface(getContext()), Typeface.BOLD));
            String arrow = trend > 0 ? "\u2191" : (trend < 0 ? "\u2193" : "\u2192");
            paint.setColor(palette.accent);
            paint.setTextSize(Ui.dp(getContext(), 15f));
            c.drawText(arrow, cx, cy - Ui.dp(getContext(), 12), paint);

            // Давление
            paint.setColor(palette.text);
            paint.setTextSize(Ui.dp(getContext(), 16.5f));
            c.drawText(valueNum, cx, cy + Ui.dp(getContext(), 6), paint);

            paint.setTypeface(AppFont.typeface(getContext()));
            paint.setColor(palette.muted);
            paint.setTextSize(Ui.dp(getContext(), 10.5f));
            c.drawText(valueUnit, cx, cy + Ui.dp(getContext(), 19), paint);

            // Подписи Низк. / Выс.
            paint.setTextSize(Ui.dp(getContext(), 10f));
            paint.setColor(palette.muted);
            float baseY = h - Ui.dp(getContext(), 2);
            c.drawText(lowLabel, cx - outerR * 0.56f, baseY, paint);
            c.drawText(highLabel, cx + outerR * 0.56f, baseY, paint);
        }
    }

    /** Синусоида пути солнца над/под горизонтом + светящаяся точка текущего времени. */
    public static final class SunArcView extends View {
        private final Palette palette;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        /** Текущая доля суток 0..1, а также восход и закат (доля суток 0..1). */
        private final float nowFrac;
        private final float riseFrac;
        private final float setFrac;

        public SunArcView(Context c, Palette p, float nowFrac, float riseFrac, float setFrac) {
            super(c);
            this.palette = p;
            this.nowFrac = clamp01(nowFrac);
            this.riseFrac = clamp01(riseFrac);
            this.setFrac = clamp01(setFrac);
        }

        private static float clamp01(float v) {
            return v < 0f ? 0f : (v > 1f ? 1f : v);
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            setMeasuredDimension(resolveSize(Ui.dp(getContext(), 140), wSpec),
                    resolveSize(Ui.dp(getContext(), 54), hSpec));
        }

        private float sunY(float xFrac, float horizonY, float amp) {
            // Синусоида, проходящая через горизонт в riseFrac и setFrac
            float mid = (riseFrac + setFrac) * 0.5f;
            float halfDay = Math.max(0.1f, (setFrac - riseFrac) * 0.5f);
            double theta = ((xFrac - mid) / halfDay) * (Math.PI * 0.5);
            return horizonY - (float) Math.cos(theta) * amp;
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float padX = Ui.dp(getContext(), 4);
            float usableW = Math.max(1f, w - padX * 2f);
            float horizonY = h * 0.56f;
            float amp = h * 0.36f;

            // Горизонт
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(getContext(), 1f));
            paint.setColor((palette.muted & 0x00FFFFFF) | 0x66000000);
            c.drawLine(padX, horizonY, w - padX, horizonY, paint);

            // Ночная часть (под горизонтом) и дневная (над горизонтом)
            Path dayPath = new Path();
            Path nightPath = new Path();
            boolean inDay = false, inNight = false;
            int steps = 48;
            for (int i = 0; i <= steps; i++) {
                float f = i / (float) steps;
                float x = padX + usableW * f;
                float y = sunY(f, horizonY, amp);
                boolean above = (y <= horizonY);
                if (above) {
                    if (!inDay) {
                        dayPath.moveTo(x, y);
                        inDay = true;
                    } else {
                        dayPath.lineTo(x, y);
                    }
                    inNight = false;
                } else {
                    if (!inNight) {
                        nightPath.moveTo(x, y);
                        inNight = true;
                    } else {
                        nightPath.lineTo(x, y);
                    }
                    inDay = false;
                }
            }

            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(Ui.dp(getContext(), 2.2f));
            paint.setColor((palette.muted & 0x00FFFFFF) | 0x66000000);
            c.drawPath(nightPath, paint);

            paint.setColor(palette.accent);
            c.drawPath(dayPath, paint);

            // Точка текущего положения солнца
            float sx = padX + usableW * nowFrac;
            float sy = sunY(nowFrac, horizonY, amp);
            boolean isDay = sy <= horizonY;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(((isDay ? palette.accent : palette.muted) & 0x00FFFFFF) | 0x44000000);
            c.drawCircle(sx, sy, Ui.dp(getContext(), 6.5f), paint);
            paint.setColor(isDay ? palette.text : palette.muted);
            c.drawCircle(sx, sy, Ui.dp(getContext(), 3.4f), paint);
        }
    }

    /** Векторный диск фазы Луны (освещённая и теневая части через эллиптический терминатор). */
    public static final class MoonPhaseView extends View {
        private final Palette palette;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final double phase; // 0..1

        public MoonPhaseView(Context c, Palette p, double phase) {
            super(c);
            this.palette = p;
            this.phase = phase;
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            int sz = Ui.dp(getContext(), 64);
            setMeasuredDimension(resolveSize(sz, wSpec), resolveSize(sz, hSpec));
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float r = Math.min(w, h) * 0.44f;

            // Тёмный диск (подложка)
            paint.setStyle(Paint.Style.FILL);
            paint.setColor((palette.muted & 0x00FFFFFF) | 0x38000000);
            c.drawCircle(cx, cy, r, paint);

            // Освещённая часть по фазе 0..1
            int litColor = (palette.text & 0x00FFFFFF) | 0xDD000000;
            paint.setColor(litColor);
            double angle = phase * 2.0 * Math.PI;
            float cos = (float) Math.cos(angle); // +1 new, 0 quarter, -1 full
            boolean waxing = phase < 0.5;

            Path lit = new Path();
            RectF circle = new RectF(cx - r, cy - r, cx + r, cy + r);
            if (waxing) {
                // Правая половина освещена
                lit.arcTo(circle, -90f, 180f, true);
                float rx = Math.abs(cos) * r;
                RectF term = new RectF(cx - rx, cy - r, cx + rx, cy + r);
                if (cos > 0f) {
                    // Серп: терминатор выпуклый вправо
                    lit.arcTo(term, 90f, -180f, false);
                } else {
                    // Прибывающая луна > половины: терминатор выпуклый влево
                    lit.arcTo(term, 90f, 180f, false);
                }
            } else {
                // Левая половина освещена (убывающая)
                lit.arcTo(circle, 90f, 180f, true);
                float rx = Math.abs(cos) * r;
                RectF term = new RectF(cx - rx, cy - r, cx + rx, cy + r);
                if (cos < 0f) {
                    // Убывающая > половины: терминатор выпуклый вправо
                    lit.arcTo(term, -90f, 180f, false);
                } else {
                    // Стареющий серп: терминатор выпуклый влево
                    lit.arcTo(term, -90f, -180f, false);
                }
            }
            lit.close();
            c.drawPath(lit, paint);

            // Тонкая обводка диска
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(getContext(), 1f));
            paint.setColor((palette.muted & 0x00FFFFFF) | 0x66000000);
            c.drawCircle(cx, cy, r, paint);
        }
    }

    /** Градиентная шкала (УФ / AQHI / Ощущается) с ярким маркером текущего значения. */
    public static final class SpectrumBarView extends View {
        private final Palette palette;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] colors;
        private final float fraction; // 0..1

        public SpectrumBarView(Context c, Palette p, int[] colors, float fraction) {
            super(c);
            this.palette = p;
            this.colors = colors;
            this.fraction = fraction < 0f ? 0f : (fraction > 1f ? 1f : fraction);
        }

        public static int[] uvColors() {
            return new int[]{0xFF4CAF50, 0xFFFFEB3B, 0xFFFF9800, 0xFFF44336, 0xFF9C27B0};
        }

        public static int[] aqhiColors() {
            return new int[]{0xFF29B6F6, 0xFF66BB6A, 0xFFFFCA28, 0xFFFF7043, 0xFFE53935, 0xFF8E24AA};
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            setMeasuredDimension(resolveSize(Ui.dp(getContext(), 140), wSpec),
                    resolveSize(Ui.dp(getContext(), 16), hSpec));
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float barH = Ui.dp(getContext(), 5f);
            float pad = Ui.dp(getContext(), 5f);
            float cy = h / 2f;
            float x0 = pad, x1 = Math.max(pad + 1f, w - pad);

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(x0, cy, x1, cy, colors, null, Shader.TileMode.CLAMP));
            c.drawRoundRect(x0, cy - barH / 2f, x1, cy + barH / 2f, barH / 2f, barH / 2f, paint);
            paint.setShader(null);

            float mx = x0 + (x1 - x0) * fraction;
            paint.setColor(palette.surface);
            c.drawCircle(mx, cy, Ui.dp(getContext(), 5.5f), paint);
            paint.setColor(palette.text);
            c.drawCircle(mx, cy, Ui.dp(getContext(), 3.6f), paint);
        }
    }
}
