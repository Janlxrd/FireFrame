package com.fireframe.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

// The weather line under the clock: one small request to Open-Meteo (free, no key) every 30 minutes.
// The location comes from the TV's public IP, looked up once a day, unless it was set with
// "./fireframe.sh location <tv-ip> <lat>,<lon>[,<name>]".
public class Weather {
    static final long REFRESH = 30 * 60 * 1000L, RETRY = 5 * 60 * 1000L, DAY = 24 * 60 * 60 * 1000L;
    static boolean busy;
    static long lastTry;

    static SharedPreferences prefs(Context c) {
        return Updater.prefs(c);
    }

    // The text to show, or "" when there's nothing yet.
    static String line(Context c) {
        return prefs(c).getString("weather_line", "");
    }

    static String more(Context c) {
        return prefs(c).getString("weather_more", "");
    }

    // Fetches in the background when the weather is stale. Runs done on the main thread after a change.
    static synchronized void refresh(final Context c, final Runnable done) {
        final SharedPreferences p = prefs(c);
        long now = System.currentTimeMillis();
        if (busy || now - p.getLong("weather_at", 0) < REFRESH || now - lastTry < RETRY) return;
        busy = true;
        lastTry = now;
        new Thread(() -> {
            try {
                String lat = p.getString("loc_lat", null), lon = p.getString("loc_lon", null);
                boolean manual = p.getBoolean("loc_manual", false);
                if (lat == null || (!manual && System.currentTimeMillis() - p.getLong("loc_at", 0) > DAY)) {
                    JSONObject ip = new JSONObject(Updater.read("https://ipwho.is/?fields=success,city,latitude,longitude"));
                    if (!ip.optBoolean("success")) throw new Exception("no location");
                    lat = String.valueOf(ip.getDouble("latitude"));
                    lon = String.valueOf(ip.getDouble("longitude"));
                    p.edit().putString("loc_lat", lat).putString("loc_lon", lon)
                            .putString("loc_name", ip.optString("city", "")).putLong("loc_at", System.currentTimeMillis()).apply();
                }
                JSONObject w = new JSONObject(Updater.read("https://api.open-meteo.com/v1/forecast?latitude=" + lat
                        + "&longitude=" + lon + "&current=temperature_2m,weather_code"
                        + "&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset&timezone=auto&forecast_days=1"));
                JSONObject cur = w.getJSONObject("current"), day = w.getJSONObject("daily");
                String place = p.getString("loc_name", "");
                String desc = describe(cur.getInt("weather_code"));
                String text = deg(cur.getDouble("temperature_2m")) + (desc.isEmpty() ? "" : "  " + desc)
                        + (place.isEmpty() ? "" : "  \u00B7  " + place);
                String more = "H " + deg(day.getJSONArray("temperature_2m_max").getDouble(0))
                        + "   L " + deg(day.getJSONArray("temperature_2m_min").getDouble(0))
                        + "   \u00B7   Sunrise " + time(c, day.getJSONArray("sunrise").getString(0))
                        + "   \u00B7   Sunset " + time(c, day.getJSONArray("sunset").getString(0));
                p.edit().putString("weather_line", text).putString("weather_more", more)
                        .putLong("weather_at", System.currentTimeMillis()).apply();
                new Handler(Looper.getMainLooper()).post(done);
            } catch (Exception e) {
                // Offline: keep the last line, try again in a few minutes.
            } finally {
                busy = false;
            }
        }).start();
    }

    // "Lat,lon[,name]" from fireframe.sh, or "auto" to go back to the IP lookup.
    static void setLocation(Context c, String v) {
        SharedPreferences.Editor e = prefs(c).edit().putLong("weather_at", 0).putString("weather_line", "").putString("weather_more", "");
        String[] a = v.split(",", 3);
        if (a.length >= 2) {
            e.putString("loc_lat", a[0].trim()).putString("loc_lon", a[1].trim())
                    .putString("loc_name", a.length > 2 ? a[2].trim() : "").putBoolean("loc_manual", true);
        } else {
            e.remove("loc_lat").remove("loc_lon").remove("loc_name").putBoolean("loc_manual", false);
        }
        e.apply();
        lastTry = 0;
    }

    static String deg(double t) {
        long r = Math.round(t);
        return (r < 0 ? "\u2212" + (-r) : String.valueOf(r)) + "\u00B0";
    }

    // "2026-11-30T07:19" in the TV's 12 or 24 hour style.
    static String time(Context c, String iso) {
        String[] hm = iso.substring(iso.indexOf('T') + 1).split(":");
        int h = Integer.parseInt(hm[0]);
        if (android.text.format.DateFormat.is24HourFormat(c)) return h + ":" + hm[1];
        return (h % 12 == 0 ? 12 : h % 12) + ":" + hm[1] + (h < 12 ? " AM" : " PM");
    }

    // WMO weather codes.
    static String describe(int code) {
        if (code == 0) return "Clear";
        if (code == 1) return "Mostly clear";
        if (code == 2) return "Partly cloudy";
        if (code == 3) return "Cloudy";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 57) return "Drizzle";
        if (code == 66 || code == 67) return "Freezing rain";
        if (code >= 61 && code <= 65) return "Rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 82) return "Showers";
        if (code == 85 || code == 86) return "Snow showers";
        if (code >= 95) return "Thunderstorm";
        return "";
    }
}
