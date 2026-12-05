package com.gathin.tvhome;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.IBinder;

/**
 * Keeps the phone upload page running while the TV is on, whatever is on screen. It only waits on a socket until a
 * phone calls. Home starts it once setup is done, unless the owner turned the page off.
 */
public final class UploadService extends Service {
    static final String PIN = "pin", OPEN = "open", OFF = "off";
    private static final String CHANNEL = "phone_upload";
    private static final String PREFS = "phone_upload";
    private static final String KEY_MODE = "mode", KEY_PIN = "pin";
    private UploadServer server;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    /** The PIN the page asks for; empty when it asks for none. */
    static String pin(Context context) {
        return PIN.equals(prefs(context).getString(KEY_MODE, OFF)) ? prefs(context).getString(KEY_PIN, "") : "";
    }

    private static boolean shouldRun(Context context) {
        return AppSetup.done(context) && !OFF.equals(prefs(context).getString(KEY_MODE, OFF));
    }

    static void setChoice(Context context, String mode, String pin) {
        prefs(context).edit().putString(KEY_MODE, mode).putString(KEY_PIN, pin).apply();
        apply(context);
    }

    /** Restarts the page under the current choice, which also signs out phones after a PIN change. */
    static void apply(Context context) {
        context.stopService(new Intent(context, UploadService.class));
        ensureRunning(context);
    }

    static void ensureRunning(Context context) {
        if (shouldRun(context)) context.startForegroundService(new Intent(context, UploadService.class));
    }

    /** The line setup and Customisation show: this TV's address and how the page is protected. */
    static String describe(Context context) {
        String mode = prefs(context).getString(KEY_MODE, OFF);
        if (OFF.equals(mode)) return context.getString(R.string.phone_upload_off);
        String address = UploadServer.address();
        if (address == null) return context.getString(R.string.phone_upload_offline);
        return PIN.equals(mode)
                ? context.getString(R.string.phone_upload_info, address, UploadServer.PORT, pin(context))
                : context.getString(R.string.phone_upload_info_open, address, UploadServer.PORT);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(
                CHANNEL, getString(R.string.phone_upload_label), NotificationManager.IMPORTANCE_MIN));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1, new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_home_settings_pill)
                .setContentTitle(getString(R.string.phone_upload_label))
                .build());
        if (server == null) {
            server = new UploadServer(this, pin(this));
            server.start();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (server != null) server.stop();
        server = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
