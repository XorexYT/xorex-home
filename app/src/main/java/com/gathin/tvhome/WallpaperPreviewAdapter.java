package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.util.List;

/**
 * Local change: rows for the Wallpaper picker, a 16:9 preview beside each picture's name, the chosen one ticked.
 * Previews decode at 1/16 size in RGB_565 (about 16 KB each for a 1080p picture), so a full collection of 100
 * stays under 2 MB, and the cache keeps the rows already seen while the list scrolls. The last row (None) has
 * no picture.
 */
final class WallpaperPreviewAdapter extends BaseAdapter {
    private final Context context;
    private final List<File> images;
    private final String[] labels;
    private final int checked;
    private final float density;
    private final LruCache<String, Bitmap> previews = new LruCache<>(2 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };

    WallpaperPreviewAdapter(Context context, List<File> images, String[] labels, int checked) {
        this.context = context;
        this.images = images;
        this.labels = labels;
        this.checked = checked;
        this.density = context.getResources().getDisplayMetrics().density;
    }

    @Override
    public int getCount() {
        return labels.length;
    }

    @Override
    public Object getItem(int position) {
        return labels[position];
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        LinearLayout row = convertView instanceof LinearLayout ? (LinearLayout) convertView : newRow();
        ImageView preview = (ImageView) row.getChildAt(0);
        TextView name = (TextView) row.getChildAt(1);
        String text = labels[position];
        name.setText(position == checked ? "✓  " + text : text);
        if (position < images.size()) {
            preview.setVisibility(View.VISIBLE);
            preview.setImageBitmap(preview(images.get(position)));
        } else {
            preview.setVisibility(View.INVISIBLE);
            preview.setImageDrawable(null);
        }
        return row;
    }

    private LinearLayout newRow() {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(10);
        row.setPadding(dp(18), pad, dp(18), pad);
        ImageView preview = new ImageView(context);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        preview.setBackgroundColor(Color.BLACK);
        row.addView(preview, new LinearLayout.LayoutParams(dp(128), dp(72)));
        TextView name = new TextView(context);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginStart(dp(16));
        row.addView(name, lp);
        return row;
    }

    private Bitmap preview(File file) {
        String key = file.getAbsolutePath();
        Bitmap cached = previews.get(key);
        if (cached != null) return cached;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 16;
        options.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap bitmap = BitmapFactory.decodeFile(key, options);
        if (bitmap != null) previews.put(key, bitmap);
        return bitmap;
    }

    private int dp(int value) {
        return Math.round(value * density);
    }
}
