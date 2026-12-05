package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/**
 * The weather now under the date ("24° Partly cloudy"), from Open-Meteo (no account or key; only the
 * configured latitude and longitude are sent). It is read only while Home is on screen: at start when the last
 * reading is over 30 minutes old, then every 30 minutes, or 5 minutes after a failure. The last reading is kept,
 * so Home shows it at once and a failed read leaves it in place. No background service.
 */
final class HeaderWeather {
    private static final long EVERY_MS = 30 * 60 * 1000L, RETRY_MS = 5 * 60 * 1000L;
    private static final String PREFS = "header_weather", TEXT = "text", AT = "at";
    private static final String CITY = "city", LATITUDE = "latitude", LONGITUDE = "longitude", FAHRENHEIT = "fahrenheit";

    private final TextView view;
    private final SharedPreferences prefs;
    private final String url;
    private final Handler main = new Handler(Looper.getMainLooper());
    /** One thread for every Home instance: recreate() makes a new HeaderWeather, and the old one is never shut down. */
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private boolean running;
    private final Runnable tick = this::fetch;

    /** Null until a city is chosen. */
    static HeaderWeather create(Context context, TextView view) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String lat = prefs.getString(LATITUDE, ""), lon = prefs.getString(LONGITUDE, "");
        if (lat.isEmpty() || lon.isEmpty()) return null;
        return new HeaderWeather(context, view, lat, lon);
    }

    /** Empty values turn the weather off. The old reading goes, and Home rebuilds when it next comes to the front. */
    static void setCity(Context context, String name, String lat, String lon) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(CITY, name).putString(LATITUDE, lat).putString(LONGITUDE, lon)
                .remove(TEXT).remove(AT).apply();
        SharedPreferences choices = context.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
        choices.edit().putLong(Config.SETTINGS_REVISION_KEY, choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
    }

    /** The owner's choice; until there is one, the unit people use where the TV is set to. */
    static boolean fahrenheit(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(FAHRENHEIT, "US".equals(java.util.Locale.getDefault().getCountry()));
    }

    /** The old reading goes, since it is in the other unit, and Home rebuilds when it next comes to the front. */
    static void setFahrenheit(Context context, boolean fahrenheit) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(FAHRENHEIT, fahrenheit).remove(TEXT).remove(AT).apply();
        SharedPreferences choices = context.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
        choices.edit().putLong(Config.SETTINGS_REVISION_KEY, choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
    }

    static String describeUnit(Context context) {
        return context.getString(fahrenheit(context) ? R.string.temperature_state_f : R.string.temperature_state_c);
    }

    static String describe(Context context) {
        String city = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CITY, "");
        return city.isEmpty() ? context.getString(R.string.weather_state_off) : context.getString(R.string.weather_state, city);
    }

    private HeaderWeather(Context context, TextView view, String lat, String lon) {
        this.view = view;
        this.prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.url = "https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon
                + "&current=temperature_2m,weather_code&timezone=auto"
                + (fahrenheit(context) ? "&temperature_unit=fahrenheit" : "");
        show(prefs.getString(TEXT, null));
    }

    void start() {
        running = true;
        long age = System.currentTimeMillis() - prefs.getLong(AT, 0);
        main.removeCallbacks(tick);
        main.postDelayed(tick, Math.max(0, EVERY_MS - age));
    }

    void stop() {
        running = false;
        main.removeCallbacks(tick);
    }

    private void fetch() {
        if (!running) return;
        worker.execute(() -> {
            String text = read();
            main.post(() -> {
                if (text != null) {
                    prefs.edit().putString(TEXT, text).putLong(AT, System.currentTimeMillis()).apply();
                    show(text);
                }
                if (running) main.postDelayed(tick, text != null ? EVERY_MS : RETRY_MS);
            });
        });
    }

    private String read() {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            int status = connection.getResponseCode();
            if (status != 200) {
                android.util.Log.w("HeaderWeather", "Open-Meteo answered HTTP " + status);
                return null;
            }
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[4096];
                for (int n; (n = in.read(buffer)) > 0 && body.size() < 64 * 1024; ) body.write(buffer, 0, n);
            }
            JSONObject current = new JSONObject(body.toString(StandardCharsets.UTF_8.name())).getJSONObject("current");
            long degrees = Math.round(current.getDouble("temperature_2m"));
            return degrees + "°  " + describe(current.getInt("weather_code"));
        } catch (Exception e) {
            android.util.Log.w("HeaderWeather", "weather read failed: " + e);
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private void show(String text) {
        if (text == null || text.isEmpty()) return;
        view.setText(text);
        view.setVisibility(View.VISIBLE);
    }

    /** WMO weather interpretation codes, as Open-Meteo reports them. */
    static String describe(int code) {
        if (code == 0) return "Clear";
        if (code == 1) return "Mostly clear";
        if (code == 2) return "Partly cloudy";
        if (code == 3) return "Overcast";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 57) return "Drizzle";
        if (code >= 61 && code <= 67) return "Rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 82) return "Showers";
        if (code == 85 || code == 86) return "Snow showers";
        if (code >= 95) return "Thunderstorm";
        return "";
    }
}
