package com.textfinder.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import androidx.core.content.ContextCompat;

/** Uses preview coordinates directly, preserving the visible zoom and OCR boxes. */
final class CaptureComposer {
    static Bitmap compose(Context context, Bitmap preview, OverlayView overlay) {
        float density = context.getResources().getDisplayMetrics().density;
        int footer = Math.round(74 * density);
        Bitmap result = Bitmap.createBitmap(preview.getWidth(), preview.getHeight() + footer, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        canvas.drawBitmap(preview, 0, 0, null);
        overlay.draw(canvas);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xFF101919);
        canvas.drawRect(0, preview.getHeight(), result.getWidth(), result.getHeight(), paint);
        Drawable logo = ContextCompat.getDrawable(context, R.drawable.ic_finder);
        int icon = Math.round(50 * density);
        int left = Math.round(12 * density), top = preview.getHeight() + (footer - icon) / 2;
        if (logo != null) { logo.setBounds(left, top, left + icon, top + icon); logo.draw(canvas); }
        float x = left + icon + 8 * density;
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextSize(15 * density);
        paint.setColor(0xFFF0F6F3);
        canvas.drawText(context.getString(R.string.app_name), x, preview.getHeight() + 31 * density, paint);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        paint.setTextSize(11 * density);
        paint.setColor(0xFF9AF2CD);
        canvas.drawText(context.getString(R.string.splash_author), x, preview.getHeight() + 51 * density, paint);
        return result;
    }
}
