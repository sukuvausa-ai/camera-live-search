package com.textfinder.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class OverlayView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF visible = new RectF();
    private List<Recognition.Match> matches = Collections.emptyList();
    private final float density;
    private final Runnable expire = () -> { matches = Collections.emptyList(); invalidate(); };

    OverlayView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void show(List<Recognition.Match> found) {
        matches = new ArrayList<>(found);
        removeCallbacks(expire);
        if (!found.isEmpty()) postDelayed(expire, 750);
        invalidate();
    }
    void clear() { show(Collections.emptyList()); }
    int matchCount() { return matches.size(); }

    @Override protected void onDetachedFromWindow() { removeCallbacks(expire); super.onDetachedFromWindow(); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        visible.set(0, 0, getWidth(), getHeight());
        for (Recognition.Match match : matches) {
            rect.set(match.box);
            rect.inset(-5 * density, -5 * density);
            if (!RectF.intersects(rect, visible)) continue;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(match.similar ? 0x30FFD080 : 0x309AF2CD);
            canvas.drawRoundRect(rect, 5 * density, 5 * density, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f * density);
            paint.setColor(match.similar ? 0xFFFFD080 : 0xFF9AF2CD);
            canvas.drawRoundRect(rect, 5 * density, 5 * density, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
            paint.setTextSize(12 * density);
            String label = (match.similar ? "Similar: " : "") + (match.text.length() > 28 ? match.text.substring(0, 28) + "…" : match.text);
            float width = paint.measureText(label) + 16 * density;
            float left = Math.max(0, Math.min(rect.left, getWidth() - width));
            float top = Math.max(0, rect.top - 27 * density);
            canvas.drawRoundRect(left, top, left + width, top + 23 * density, 4 * density, 4 * density, paint);
            paint.setColor(Color.rgb(16, 25, 25));
            canvas.drawText(label, left + 8 * density, top + 16 * density, paint);
        }
    }
}
