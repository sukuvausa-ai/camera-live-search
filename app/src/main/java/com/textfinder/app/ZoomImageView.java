package com.textfinder.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

/** Pinch, pan, and double-tap a captured image without changing its saved pixels. */
// This app uses the framework Material theme and native API 28+ image decoding.
@android.annotation.SuppressLint("AppCompatCustomView")
final class ZoomImageView extends ImageView {
    private final Matrix transform = new Matrix();
    private final RectF bounds = new RectF();
    private final ScaleGestureDetector pinch;
    private final GestureDetector gestures;
    private Bitmap bitmap;
    private float scale = 1, minimum = 1;

    ZoomImageView(Context context) {
        super(context);
        setScaleType(ScaleType.MATRIX);
        setContentDescription("Captured image. Pinch to zoom, drag to pan, or double tap to zoom.");
        pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                zoom(detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY()); return true;
            }
        });
        // Double-tap is handled below; the detector's own quick-scale gesture would compete with it.
        pinch.setQuickScaleEnabled(false);
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent event) { return true; }
            @Override public boolean onScroll(MotionEvent first, MotionEvent next, float dx, float dy) {
                if (!pinch.isInProgress() && bitmap != null && scale > minimum) {
                    transform.postTranslate(-dx, -dy); constrain();
                }
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent event) {
                if (scale > minimum * 1.5f) reset(); else zoom(3f, event.getX(), event.getY());
                return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent event) { performClick(); return true; }
        });
    }

    @Override public void setImageBitmap(Bitmap image) {
        if (image != null) image.setDensity(Bitmap.DENSITY_NONE);
        bitmap = image; super.setImageBitmap(image); reset();
    }
    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (bitmap == null || oldWidth == 0 || oldHeight == 0) { reset(); return; }
        float zoom = scale / minimum;
        Matrix inverse = new Matrix();
        transform.invert(inverse);
        float[] center = { oldWidth / 2f, oldHeight / 2f };
        inverse.mapPoints(center);
        minimum = Math.min(width / (float) bitmap.getWidth(), height / (float) bitmap.getHeight());
        scale = minimum * zoom;
        transform.setScale(scale, scale);
        transform.postTranslate(width / 2f - center[0] * scale, height / 2f - center[1] * scale);
        constrain();
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        pinch.onTouchEvent(event); gestures.onTouchEvent(event); return true;
    }
    @Override public boolean performClick() { super.performClick(); return true; }
    float zoomFactor() { return scale / minimum; }

    private void reset() {
        if (bitmap == null || getWidth() == 0 || getHeight() == 0) return;
        minimum = Math.min(getWidth() / (float) bitmap.getWidth(), getHeight() / (float) bitmap.getHeight());
        scale = minimum;
        transform.setScale(scale, scale);
        transform.postTranslate((getWidth() - bitmap.getWidth() * scale) / 2, (getHeight() - bitmap.getHeight() * scale) / 2);
        setImageMatrix(transform);
    }
    private void zoom(float factor, float x, float y) {
        if (bitmap == null) return;
        float next = Math.max(minimum, Math.min(minimum * 8, scale * factor));
        transform.postScale(next / scale, next / scale, x, y);
        scale = next;
        constrain();
    }
    private void constrain() {
        bounds.set(0, 0, bitmap.getWidth(), bitmap.getHeight());
        transform.mapRect(bounds);
        float x = bounds.width() <= getWidth() ? (getWidth() - bounds.width()) / 2 - bounds.left
                : bounds.left > 0 ? -bounds.left : bounds.right < getWidth() ? getWidth() - bounds.right : 0;
        float y = bounds.height() <= getHeight() ? (getHeight() - bounds.height()) / 2 - bounds.top
                : bounds.top > 0 ? -bounds.top : bounds.bottom < getHeight() ? getHeight() - bounds.bottom : 0;
        transform.postTranslate(x, y);
        setImageMatrix(transform);
    }
}
