package com.gathin.tvhome;

import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * A Material 3 dialog for the remote, in place of the system AlertDialog (which is the old grey box on many TVs).
 * It takes the same calls as AlertDialog.Builder, for the parts this launcher uses: title, message, one view,
 * a list (plain or single choice, from labels or an adapter) and up to three buttons. As with AlertDialog, a plain
 * list item and every button close the dialog before their listener runs; a single-choice item leaves that to
 * the listener.
 */
final class M3Dialog {
    private final Activity activity;
    private final float density;

    private CharSequence title;
    private CharSequence message;
    private View view;
    private CharSequence[] items;
    private ListAdapter adapter;
    private boolean singleChoice;
    private int checked = -1;
    private DialogInterface.OnClickListener itemListener;
    private final CharSequence[] buttonText = new CharSequence[3];
    private final DialogInterface.OnClickListener[] buttonListener = new DialogInterface.OnClickListener[3];

    private static final int POSITIVE = 0, NEGATIVE = 1, NEUTRAL = 2;

    M3Dialog(Activity activity) {
        this.activity = activity;
        this.density = activity.getResources().getDisplayMetrics().density;
    }

    M3Dialog setTitle(int res) {
        return setTitle(activity.getText(res));
    }

    M3Dialog setTitle(CharSequence text) {
        title = text;
        return this;
    }

    M3Dialog setMessage(int res) {
        return setMessage(activity.getText(res));
    }

    M3Dialog setMessage(CharSequence text) {
        message = text;
        return this;
    }

    M3Dialog setView(View content) {
        view = content;
        return this;
    }

    M3Dialog setItems(CharSequence[] labels, DialogInterface.OnClickListener listener) {
        items = labels;
        singleChoice = false;
        itemListener = listener;
        return this;
    }

    M3Dialog setSingleChoiceItems(CharSequence[] labels, int checkedItem, DialogInterface.OnClickListener listener) {
        items = labels;
        singleChoice = true;
        checked = checkedItem;
        itemListener = listener;
        return this;
    }

    M3Dialog setSingleChoiceItems(ListAdapter rows, int checkedItem, DialogInterface.OnClickListener listener) {
        adapter = rows;
        singleChoice = true;
        checked = checkedItem;
        itemListener = listener;
        return this;
    }

    M3Dialog setPositiveButton(int res, DialogInterface.OnClickListener listener) {
        return button(POSITIVE, res, listener);
    }

    M3Dialog setNegativeButton(int res, DialogInterface.OnClickListener listener) {
        return button(NEGATIVE, res, listener);
    }

    M3Dialog setNeutralButton(int res, DialogInterface.OnClickListener listener) {
        return button(NEUTRAL, res, listener);
    }

    private M3Dialog button(int which, int res, DialogInterface.OnClickListener listener) {
        buttonText[which] = activity.getText(res);
        buttonListener[which] = listener;
        return this;
    }

    Dialog show() {
        Config cfg = Config.load(activity);
        boolean animate = cfg.animations && !cfg.reducedMotion;
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.m3_dialog_bg);
        box.setPadding(0, dp(24), 0, dp(18));
        View first = null;

        if (title != null) {
            TextView headline = text(title, R.style.M3Headline);
            box.addView(headline, margins(24, 0, 24, 0));
        }
        if (message != null) {
            TextView supporting = text(message, R.style.M3Supporting);
            box.addView(supporting, margins(24, title != null ? 14 : 0, 24, 0));
        }
        if (view != null) {
            if (view instanceof EditText) styleField((EditText) view);
            box.addView(view, margins(24, 20, 24, 0));
            first = view;
        }

        DisplayMetrics screen = activity.getResources().getDisplayMetrics();
        int listMax = (int) (screen.heightPixels * 0.55f);
        if (adapter != null) {
            ListView list = new ListView(activity);
            list.setAdapter(adapter);
            list.setSelector(R.drawable.m3_list_selector);
            list.setDivider(null);
            list.setDrawSelectorOnTop(false);
            list.setVerticalScrollBarEnabled(false);
            list.setOnItemClickListener((parent, row, position, id) -> pick(dialog, position));
            if (checked >= 0) list.setSelection(checked);
            LinearLayout.LayoutParams lp = margins(12, 16, 12, 0);
            if (adapter.getCount() > 4) lp.height = listMax;
            box.addView(list, lp);
            if (first == null) first = list;
        } else if (items != null) {
            LinearLayout rows = new LinearLayout(activity);
            rows.setOrientation(LinearLayout.VERTICAL);
            rows.setPadding(dp(8), 0, dp(8), 0);   // room for the focused row's lift
            View checkedRow = null;
            for (int i = 0; i < items.length; i++) {
                View row = itemRow(dialog, i, animate);
                rows.addView(row);
                if (i == 0 && first == null) first = row;
                if (i == checked) checkedRow = row;
            }
            if (checkedRow != null) first = checkedRow;
            ScrollView scroll = new ScrollView(activity);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setClipToPadding(false);
            scroll.setPadding(0, dp(4), 0, dp(4));
            scroll.addView(rows);
            LinearLayout.LayoutParams lp = margins(8, 12, 8, 0);
            if (items.length > 6) lp.height = listMax;
            box.addView(scroll, lp);
        }

        View firstButton = addButtons(dialog, box, animate);
        if (first == null) first = firstButton;

        dialog.setContentView(box);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(dp(adapter != null ? 520 : 460), (int) (screen.widthPixels * 0.9f));
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setDimAmount(0.6f);
            w.setWindowAnimations(0);
        }
        if (animate) {
            box.setAlpha(0f);
            box.setScaleX(0.9f);
            box.setScaleY(0.9f);
            box.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(M3.ENTER_MS)
                    .setInterpolator(M3.EMPHASIZED_DECELERATE).start();
        }
        dialog.show();
        if (first != null) first.requestFocus();
        return dialog;
    }

    /** One list item: the label, and for a single choice a radio button at the end. */
    private View itemRow(Dialog dialog, int index, boolean animate) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.input_row_bg);
        row.setPadding(dp(16), 0, dp(16), 0);
        row.setFocusable(true);
        row.setClickable(true);
        row.setMinimumHeight(dp(48));
        TextView label = text(items[index], R.style.M3Item);
        label.setDuplicateParentStateEnabled(true);
        label.setPadding(0, dp(12), 0, dp(12));
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (singleChoice) {
            ImageView radio = new ImageView(activity);
            radio.setImageResource(index == checked ? R.drawable.m3_radio_on : R.drawable.m3_radio_off);
            radio.setImageTintList(activity.getColorStateList(R.color.m3_on_item));
            radio.setDuplicateParentStateEnabled(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(20), dp(20));
            lp.setMarginStart(dp(16));
            row.addView(radio, lp);
        }
        row.setOnClickListener(v -> pick(dialog, index));
        M3.liftOnFocus(row, 1.02f, animate);
        return row;
    }

    private void pick(Dialog dialog, int index) {
        if (!singleChoice) dialog.dismiss();
        if (itemListener != null) itemListener.onClick(dialog, index);
    }

    /** Neutral on the start side, then Cancel and the main action on the end side, as Material lays them out. */
    private View addButtons(Dialog dialog, LinearLayout box, boolean animate) {
        if (buttonText[POSITIVE] == null && buttonText[NEGATIVE] == null && buttonText[NEUTRAL] == null) return null;
        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        View firstButton = null;
        if (buttonText[NEUTRAL] != null) bar.addView(buttonView(dialog, NEUTRAL, animate));
        View spacer = new View(activity);
        bar.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        View negative = buttonText[NEGATIVE] != null ? buttonView(dialog, NEGATIVE, animate) : null;
        if (negative != null) bar.addView(negative);
        View positive = buttonText[POSITIVE] != null ? buttonView(dialog, POSITIVE, animate) : null;
        if (positive != null) bar.addView(positive);
        // The safe choice gets focus first: a warning should never be one OK away from going ahead.
        firstButton = negative != null ? negative : positive;
        box.addView(bar, margins(20, 24, 20, 0));
        return firstButton;
    }

    private View buttonView(Dialog dialog, int which, boolean animate) {
        TextView button = text(buttonText[which], R.style.M3Button);
        button.setBackgroundResource(which == POSITIVE ? R.drawable.m3_button_tonal_bg : R.drawable.m3_button_bg);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(40));
        button.setPadding(dp(20), 0, dp(20), 0);
        button.setFocusable(true);
        button.setClickable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        lp.setMarginStart(dp(8));
        button.setLayoutParams(lp);
        int code = which == POSITIVE ? DialogInterface.BUTTON_POSITIVE
                : which == NEGATIVE ? DialogInterface.BUTTON_NEGATIVE : DialogInterface.BUTTON_NEUTRAL;
        button.setOnClickListener(v -> {
            dialog.dismiss();
            if (buttonListener[which] != null) buttonListener[which].onClick(dialog, code);
        });
        M3.liftOnFocus(button, 1.03f, animate);
        return button;
    }

    private void styleField(EditText field) {
        field.setTextAppearance(R.style.M3Field);
        field.setBackgroundResource(R.drawable.m3_field_bg);
        field.setPadding(dp(16), dp(12), dp(16), dp(12));
        field.setSingleLine(true);
    }

    private TextView text(CharSequence value, int style) {
        TextView view = new TextView(activity);
        view.setTextAppearance(style);
        view.setText(value);
        return view;
    }

    private LinearLayout.LayoutParams margins(int start, int top, int end, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(start), dp(top), dp(end), dp(bottom));
        lp.setMarginStart(dp(start));
        lp.setMarginEnd(dp(end));
        return lp;
    }

    private int dp(int value) {
        return (int) (value * density + 0.5f);
    }
}
