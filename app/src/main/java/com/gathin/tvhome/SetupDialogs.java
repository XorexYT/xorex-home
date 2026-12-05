package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

/** The phone upload PIN and weather city choices, shared by setup and Customisation. */
final class SetupDialogs {
    private SetupDialogs() {}

    static void choosePhoneUpload(Activity activity, Runnable changed) {
        String[] choices = {
                activity.getString(R.string.phone_upload_set_pin),
                activity.getString(R.string.phone_upload_no_pin),
                activity.getString(R.string.phone_upload_turn_off)};
        new AlertDialog.Builder(activity)
                .setTitle(R.string.phone_upload_label)
                .setItems(choices, (dialog, which) -> {
                    if (which == 0) {
                        askForPin(activity, changed);
                    } else if (which == 1) {
                        new AlertDialog.Builder(activity)
                                .setTitle(R.string.phone_upload_no_pin)
                                .setMessage(R.string.phone_upload_no_pin_warning)
                                .setPositiveButton(R.string.phone_upload_no_pin_confirm, (d, w) -> {
                                    UploadService.setChoice(activity, UploadService.OPEN, "");
                                    changed.run();
                                })
                                .setNegativeButton(android.R.string.cancel, null)
                                .show();
                    } else {
                        UploadService.setChoice(activity, UploadService.OFF, "");
                        changed.run();
                    }
                })
                .show();
    }

    private static void askForPin(Activity activity, Runnable changed) {
        EditText field = new EditText(activity);
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        field.setHint(R.string.phone_upload_pin_hint);
        new AlertDialog.Builder(activity)
                .setTitle(R.string.phone_upload_set_pin)
                .setView(field)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String pin = field.getText().toString().trim();
                    if (HomeRules.validPin(pin)) {
                        UploadService.setChoice(activity, UploadService.PIN, pin);
                        changed.run();
                    } else {
                        Toast.makeText(activity, R.string.phone_upload_pin_invalid, Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    static void chooseUnit(Activity activity, Runnable changed) {
        String[] units = {activity.getString(R.string.temperature_celsius), activity.getString(R.string.temperature_fahrenheit)};
        new AlertDialog.Builder(activity)
                .setTitle(R.string.temperature_title)
                .setSingleChoiceItems(units, HeaderWeather.fahrenheit(activity) ? 1 : 0, (dialog, which) -> {
                    dialog.dismiss();
                    HeaderWeather.setFahrenheit(activity, which == 1);
                    changed.run();
                })
                .show();
    }

    static void chooseCity(Activity activity, Runnable changed) {
        EditText field = new EditText(activity);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        field.setHint(R.string.weather_city_hint);
        new AlertDialog.Builder(activity)
                .setTitle(R.string.weather_title)
                .setMessage(R.string.weather_privacy)
                .setView(field)
                .setPositiveButton(R.string.weather_search, (dialog, which) ->
                        search(activity, field.getText().toString().trim(), changed))
                .setNeutralButton(R.string.weather_off, (dialog, which) -> {
                    HeaderWeather.setCity(activity, "", "", "");
                    changed.run();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void search(Activity activity, String city, Runnable changed) {
        if (city.isEmpty()) return;
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            JSONArray found = null;
            try {
                found = lookUp(city);
            } catch (Exception e) {
                android.util.Log.w("SetupDialogs", "city search failed: " + e);
            }
            JSONArray results = found;
            main.post(() -> {
                if (activity.isFinishing()) return;
                if (results == null || results.length() == 0) {
                    Toast.makeText(activity, R.string.weather_not_found, Toast.LENGTH_LONG).show();
                } else {
                    pickResult(activity, results, changed);
                }
            });
        }, "city-search").start();
    }

    private static void pickResult(Activity activity, JSONArray results, Runnable changed) {
        String[] labels = new String[results.length()];
        for (int i = 0; i < labels.length; i++) {
            JSONObject place = results.optJSONObject(i);
            String region = place.optString("admin1"), country = place.optString("country");
            labels[i] = place.optString("name") + (region.isEmpty() ? "" : ", " + region)
                    + (country.isEmpty() ? "" : ", " + country);
        }
        new AlertDialog.Builder(activity)
                .setTitle(R.string.weather_title)
                .setItems(labels, (dialog, which) -> {
                    JSONObject place = results.optJSONObject(which);
                    HeaderWeather.setCity(activity, place.optString("name"),
                            String.valueOf(place.optDouble("latitude")), String.valueOf(place.optDouble("longitude")));
                    changed.run();
                    chooseUnit(activity, changed);
                })
                .show();
    }

    private static JSONArray lookUp(String city) throws Exception {
        URL url = new URL("https://geocoding-api.open-meteo.com/v1/search?count=6&language=en&format=json&name="
                + URLEncoder.encode(city, "UTF-8"));
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        try {
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            if (connection.getResponseCode() != 200) return null;
            StringBuilder body = new StringBuilder();
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[4096];
                for (int n; (n = in.read(buffer)) > 0 && body.length() < 64 * 1024; ) {
                    body.append(new String(buffer, 0, n, StandardCharsets.UTF_8));
                }
            }
            return new JSONObject(body.toString()).optJSONArray("results");
        } finally {
            connection.disconnect();
        }
    }
}
