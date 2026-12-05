package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** First-run state for the packaged app: the bundled theme, the preview, and who answers the Home button. */
final class AppSetup {
    private static final String TAG = "AppSetup";
    private static final String PREFS = "app_setup";
    private static final String DONE = "done", PREVIEW = "preview";
    private static final String THEME_ASSETS = "default-theme";

    private AppSetup() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean done(Context context) {
        return prefs(context).getBoolean(DONE, false);
    }

    static void finish(Context context) {
        prefs(context).edit().putBoolean(DONE, true).putBoolean(PREVIEW, false).apply();
    }

    static boolean previewing(Context context) {
        return prefs(context).getBoolean(PREVIEW, false);
    }

    static void setPreviewing(Context context, boolean previewing) {
        prefs(context).edit().putBoolean(PREVIEW, previewing).apply();
    }

    /** Copies the bundled wallpapers and settings once; config.json goes last, so a failed copy tries again. */
    static synchronized void installDefaultTheme(Context context) {
        File dir = Config.dir(context);
        if (dir == null || new File(dir, "config.json").exists()) return;
        try {
            File wallpapers = new File(dir, "wallpapers");
            if (!wallpapers.isDirectory() && !wallpapers.mkdirs()) throw new IOException("no wallpaper folder");
            String[] names = context.getAssets().list(THEME_ASSETS + "/wallpapers");
            if (names != null) {
                for (String name : names) copy(context, THEME_ASSETS + "/wallpapers/" + name, new File(wallpapers, name));
            }
            JSONObject config = new JSONObject(asset(context, THEME_ASSETS + "/config.json"));
            String stock = stockHome(context);
            if (stock != null) config.put("stock_home_redirect", stock);
            try (OutputStream out = new FileOutputStream(new File(dir, "config.json"))) {
                out.write(config.toString(2).getBytes(StandardCharsets.UTF_8));
            }
            SharedPreferences choices = context.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
            choices.edit().putLong(Config.SETTINGS_REVISION_KEY,
                    choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
        } catch (Exception e) {
            Log.w(TAG, "could not install the default theme: " + e);
        }
    }

    static String asset(Context context, String path) throws IOException {
        try (InputStream in = context.getAssets().open(path)) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            for (int n; (n = in.read(buffer)) > 0; ) bytes.write(buffer, 0, n);
            return bytes.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static void copy(Context context, String asset, File target) throws IOException {
        try (InputStream in = context.getAssets().open(asset); OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[16 * 1024];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
        }
    }

    private static Intent homeIntent() {
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
    }

    /** The launcher this app has to take over from: the highest-priority real launcher that answers Home. */
    static String stockHome(Context context) {
        String best = null;
        int bestPriority = Integer.MIN_VALUE;
        for (ResolveInfo info : context.getPackageManager()
                .queryIntentActivities(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)) {
            String pkg = info.activityInfo.packageName;
            if (HomeRules.isRealLauncher(pkg, info.activityInfo.name, context.getPackageName())
                    && info.priority > bestPriority) {
                best = pkg;
                bestPriority = info.priority;
            }
        }
        return best;
    }

    /** False when the action is missing, or lands on a screen that does nothing on this TV. */
    static boolean opensRealScreen(Context context, String action) {
        PackageManager pm = context.getPackageManager();
        ResolveInfo info = pm.resolveActivity(new Intent(action), PackageManager.MATCH_DEFAULT_ONLY);
        return info != null && HomeRules.opensRealScreen(info.activityInfo.packageName, info.activityInfo.name,
                pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK));
    }

    static boolean isDefaultHome(Context context) {
        ResolveInfo home = context.getPackageManager().resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY);
        return home != null && context.getPackageName().equals(home.activityInfo.packageName);
    }

    static boolean homeHelperOn(Context context) {
        String enabled = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return enabled != null && enabled.contains(context.getPackageName() + "/")
                && enabled.contains("HomeKeyService");
    }
}
