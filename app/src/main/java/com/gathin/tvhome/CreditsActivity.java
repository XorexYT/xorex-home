package com.gathin.tvhome;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;

/** Credits and licences for the bundled photos, the code and the typeface. */
public final class CreditsActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView text = new TextView(this);
        text.setTextColor(0xFFD5D9E0);
        text.setTextSize(15);
        int pad = Math.round(48 * getResources().getDisplayMetrics().density);
        text.setPadding(pad, pad, pad, pad);
        try {
            text.setText(AppSetup.asset(this, "credits.txt"));
        } catch (IOException e) {
            text.setText(R.string.not_available);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF101419);
        scroll.addView(text);
        setContentView(scroll);
        scroll.setFocusable(true);
        scroll.requestFocus();
    }
}
