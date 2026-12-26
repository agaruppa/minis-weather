package com.minis.weather.data;

/** Классы модели данных (DESIGN.md 4.1). Чистая Java — без Android. */
public final class Models {

    private Models() {
    }

    public static final class WeatherNow {
        public double tempC, feelsC;
        public int weatherCode, humidity, cloudCover, windDirDeg, pressureHpa;
        public double windKmh, gustKmh, precipMm, snowfallCm;
        public double dewPointC = Double.NaN;
        public boolean isDay;
        public String timeIso = "";
    }

    public static final class HourPoint {
        public String timeIso = "";
        public double tempC, precipMm;
        public int probPrecip, weatherCode;
        public double uvIndex, visibilityM, windKmh;
        /** 1.0.16: порыв ветра в этот час (wind_gusts_10m, км/ч). 0 — в ответе не было (старый кэш). */
        public double gustKmh;
        /** Почасовые поля для интерактивных графиков (apparent_temperature, wind_direction_10m, humidity, dew_point, pressure, cloud). */
        public double feelsC = Double.NaN;
        public int windDirDeg = 0;
        public int humidity = -1;
        public double dewPointC = Double.NaN;
        public double pressureHpa = Double.NaN;
        public int cloudCover = -1;
    }

    public static final class DayPoint {
        public String dateIso = "", sunriseIso = "", sunsetIso = "";
        public int weatherCode, probPrecip;
        public double tMax, tMin, precipSum, uvMax, windMaxKmh;
    }

    public static final class Forecast {
        public long fetchedAt;
        public String tz = "";
        public int utcOffsetSec;
        public double lat, lon;
        public WeatherNow now = new WeatherNow();
        public HourPoint[] hourly = new HourPoint[0];
        public DayPoint[] daily = new DayPoint[0];
    }

    public static final class MinutelyRain {
        public long fetchedAt;
        public int utcOffsetSec;
        public String[] timeIso = new String[0];
        public double[] precipMm = new double[0];
        public int[] prob = new int[0];
        public int[] code = new int[0];
    }

    public static final class AlertItem {
        public String id = "", code = "", type = "", nameEn = "", shortNameEn = "", textEn = "",
                featureName = "", province = "", status = "";
        public long publishedAt, expiresAt;
        public double[][] ring;          // внешний контур [lat, lon]
        public boolean inside;
    }

    public static final class Alerts {
        public long fetchedAt;
        public String bbox = "";
        public AlertItem[] items = new AlertItem[0];
        public boolean official;
    }

    public static final class CityPage {
        public long fetchedAt;
        public String identifier = "", cityName = "", station = "", conditionEn = "", forecastText = "";
        public double tempC, dewpointC, windChillC, pressureKpa;
        public int humidity, windKmh, gustKmh, bearing;
        public long updatedAt;
        public String[] warnTitles = new String[0];
    }

    public static final class Aqhi {
        public long fetchedAt;
        public String locationName = "", locationId = "", kind = "obs";
        public long observedAt;
        public double value;
    }

    public static final class City {
        public long id;
        public String name = "", admin1 = "", country = "", tz = "";
        public double lat, lon;
        public boolean current;

        public String key() {
            return current ? "cur" : "c" + id;
        }

        public String displayName() {
            if (admin1 == null || admin1.length() == 0) return name;
            return name + ", " + admin1;
        }

        /** Формат хранения в prefs: id;name;admin1;cc;lat;lon;tz */
        public String encode() {
            return id + ";" + nz(name) + ";" + nz(admin1) + ";" + nz(country) + ";" + lat + ";" + lon + ";" + nz(tz);
        }

        public static City decode(String line) {
            if (line == null) return null;
            String[] p = line.split(";", -1);
            if (p.length < 7) return null;
            City c = new City();
            try {
                c.id = Long.parseLong(p[0]);
                c.lat = Double.parseDouble(p[4]);
                c.lon = Double.parseDouble(p[5]);
            } catch (NumberFormatException e) {
                return null;
            }
            c.name = p[1];
            c.admin1 = p[2];
            c.country = p[3];
            c.tz = p[6];
            return c;
        }

        private static String nz(String s) {
            if (s == null) return "";
            return s.replace(';', ',').replace('\n', ' ');
        }
    }
}
