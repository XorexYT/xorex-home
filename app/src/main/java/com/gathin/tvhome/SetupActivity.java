package com.gathin.tvhome;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * First-run setup: the phone upload page, weather, every other setting, making this app the Home screen, and last a
 * preview of the result. Android
 * TV has no dependable default-home setting, so that step offers the TV's own screen when it has one, and otherwise the
 * Accessibility screen for the Home-button helper. The preview is Home itself: setup steps aside until Back.
 */
public final class SetupActivity extends Activity {
    static final String EXTRA_STEP = "step";
    private static final String STATE_STEP = "step";
    static final int WELCOME = 0, UPLOAD = 1, WEATHER = 2, CUSTOMISE = 3, PRIMARY = 4, DONE = 5;

    private LinearLayout page;
    private int step;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        new Thread(() -> AppSetup.installDefaultTheme(getApplicationContext()), "default-theme").start();
        step = state != null ? state.getInt(STATE_STEP) : getIntent().getIntExtra(EXTRA_STEP, WELCOME);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_VERTICAL);
        int side = dp(96), top = dp(40);
        page.setPadding(side, top, side, top);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFF101419);
        scroll.addView(page);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        show();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt(STATE_STEP, step);
    }

    @Override
    public void onBackPressed() {
        if (step > WELCOME) {
            step--;
            show();
        } else {
            moveTaskToBack(true);
        }
    }

    private void go(int next) {
        step = next;
        show();
    }

    private void show() {
        page.removeAllViews();
        View first;
        if (step == WELCOME) {
            title(R.string.setup_welcome_title);
            body(getString(R.string.setup_welcome_body));
            first = button(R.string.setup_continue, v -> go(UPLOAD));
        } else if (step == UPLOAD) {
            title(R.string.setup_upload_title);
            body(getString(R.string.setup_upload_body));
            body(UploadService.describe(this));
            first = button(R.string.setup_upload_choose, v -> SetupDialogs.choosePhoneUpload(this, this::show));
            button(R.string.setup_continue, v -> go(WEATHER));
        } else if (step == WEATHER) {
            title(R.string.weather_title);
            body(getString(R.string.weather_privacy));
            body(HeaderWeather.describe(this));
            first = button(R.string.setup_weather_choose, v -> SetupDialogs.chooseCity(this, this::show));
            button(HeaderWeather.describeUnit(this), v -> SetupDialogs.chooseUnit(this, this::show));
            button(R.string.setup_continue, v -> go(CUSTOMISE));
        } else if (step == CUSTOMISE) {
            title(R.string.setup_customise_title);
            body(getString(R.string.setup_customise_body));
            first = button(R.string.setup_customise_open, v -> {
                AppSetup.installDefaultTheme(this);
                startActivity(new Intent(this, LauncherSettingsActivity.class)
                        .putExtra(LauncherSettingsActivity.EXTRA_FROM_SETUP, true));
            });
            button(R.string.setup_continue, v -> go(PRIMARY));
        } else if (step == PRIMARY) {
            first = showPrimary();
        } else {
            title(R.string.setup_done_title);
            body(getString(R.string.setup_done_body));
            first = button(R.string.setup_preview, v -> {
                AppSetup.installDefaultTheme(this);
                AppSetup.setPreviewing(this, true);
                Toast.makeText(this, R.string.setup_preview_hint, Toast.LENGTH_LONG).show();
                finish();
            });
            button(R.string.setup_finish, v -> {
                AppSetup.finish(this);
                UploadService.apply(this);
                finish();
            });
        }
        first.requestFocus();
    }

    private View showPrimary() {
        title(R.string.setup_primary_title);
        boolean isHome = AppSetup.isDefaultHome(this);
        boolean helper = AppSetup.homeHelperOn(this);
        View first = null;
        if (isHome || helper) {
            body(getString(isHome ? R.string.setup_primary_done : R.string.setup_primary_helper_on));
        } else {
            boolean directPage = AppSetup.opensRealScreen(this, Settings.ACTION_ACCESSIBILITY_SETTINGS);
            body(getString(directPage ? R.string.setup_primary_body : R.string.setup_primary_body_path));
            if (AppSetup.opensRealScreen(this, Settings.ACTION_HOME_SETTINGS)) {
                first = button(R.string.setup_primary_home_settings, v -> open(Settings.ACTION_HOME_SETTINGS));
            }
            View accessibility = directPage
                    ? button(R.string.setup_primary_helper, v -> open(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    : button(R.string.setup_primary_tv_settings, v -> open(Settings.ACTION_SETTINGS));
            if (first == null) first = accessibility;
            body(getString(R.string.setup_primary_helper_note));
        }
        View done = button(isHome || helper ? R.string.setup_continue : R.string.setup_finish_later, v -> {
            if (AppSetup.done(this)) finish();
            else go(DONE);
        });
        return first == null ? done : first;
    }

    private void open(String action) {
        try {
            startActivity(SystemSettings.intent(this, action));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }

    private void title(int text) {
        TextView title = new TextView(this);
        title.setText(text);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(34);
        page.addView(title);
    }

    private void body(String text) {
        TextView body = new TextView(this);
        body.setText(text);
        body.setTextColor(0xFFD5D9E0);
        body.setTextSize(18);
        body.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(16);
        page.addView(body, params);
    }

    private View button(int text, View.OnClickListener action) {
        return button(getString(text), action);
    }

    private View button(String text, View.OnClickListener action) {
        TextView button = new TextView(this, null, 0, R.style.SettingsRow);
        button.setText(text);
        button.setOnClickListener(action);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        params.topMargin = dp(14);
        page.addView(button, params);
        return button;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
