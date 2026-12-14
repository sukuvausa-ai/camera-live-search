package com.textfinder.app;

import android.content.Context;
import android.graphics.Matrix;
import android.os.SystemClock;
import android.util.Size;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.CameraState;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.mlkit.vision.MlKitAnalyzer;
import androidx.camera.view.CameraController;
import androidx.camera.view.LifecycleCameraController;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** CameraX supplies the exact preview coordinate transform to ML Kit. */
final class CameraEngine {
    interface Listener {
        void onReady();
        void onResult(Text text);
        void onError(String message);
    }
    final LifecycleCameraController controller;
    volatile int analyzedFrames;
    private final TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Executor main;
    private final Listener listener;
    private volatile boolean active = true;
    private volatile String query = "";
    private volatile long latestFrame, queryCutoff;
    private long lastScan;

    CameraEngine(Context context, LifecycleOwner owner, PreviewView preview, Listener listener) {
        this.listener = listener;
        main = ContextCompat.getMainExecutor(context);
        controller = new LifecycleCameraController(context);
        controller.setCameraSelector(CameraSelector.DEFAULT_BACK_CAMERA);
        controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS);
        controller.setTapToFocusEnabled(true);
        controller.setPinchToZoomEnabled(true);
        controller.setImageAnalysisBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST);
        MlKitAnalyzer delegate = new MlKitAnalyzer(Collections.singletonList(recognizer),
                ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED, main, result -> {
            if (!active || query.isEmpty() || result.getTimestamp() <= queryCutoff) return;
            Text text = result.getValue(recognizer);
            if (result.getThrowable(recognizer) != null) {
                listener.onError("Couldn’t read the camera. Hold it steady and tap Search again.");
            } else if (text != null) {
                analyzedFrames++;
                listener.onResult(text);
            }
        });
        controller.setImageAnalysisAnalyzer(executor, new ImageAnalysis.Analyzer() {
            @Override public void analyze(@NonNull ImageProxy image) {
                latestFrame = image.getImageInfo().getTimestamp();
                long now = SystemClock.uptimeMillis();
                if (!active || query.isEmpty() || now - lastScan < 220) { image.close(); return; }
                lastScan = now;
                delegate.analyze(image);
            }
            @Override public int getTargetCoordinateSystem() { return delegate.getTargetCoordinateSystem(); }
            @Override public void updateTransform(@Nullable Matrix matrix) { delegate.updateTransform(matrix); }
            @Override @NonNull public Size getDefaultTargetResolution() { return new Size(1920, 1080); }
        });
        preview.setController(controller);
        try {
            controller.bindToLifecycle(owner);
            controller.getInitializationFuture().addListener(() -> {
                if (!active) return;
                try {
                    controller.getInitializationFuture().get();
                    if (controller.getCameraInfo() == null) throw new IllegalStateException("No rear camera");
                    controller.getCameraInfo().getCameraState().observe(owner, state -> {
                        if (active && state.getError() != null) listener.onError(
                                "Camera unavailable. Close other camera apps, then tap Search again.");
                        else if (active && state.getType() == CameraState.Type.OPEN)
                            listener.onReady();
                    });
                } catch (Exception error) {
                    listener.onError("Couldn’t start the rear camera. Tap Search to try again.");
                }
            }, main);
        } catch (RuntimeException error) {
            listener.onError("Rear camera unavailable. Tap Search to try again.");
        }
    }

    void setQuery(String text) {
        queryCutoff = latestFrame;
        query = TextMatcher.normalize(text).isEmpty() ? "" : text;
    }

    void zoom(float ratio) {
        if (controller.getZoomState().getValue() == null) return;
        float max = controller.getZoomState().getValue().getMaxZoomRatio();
        float min = controller.getZoomState().getValue().getMinZoomRatio();
        controller.setZoomRatio(Math.max(min, Math.min(max, ratio)));
    }

    void linearZoom(float level) {
        controller.setLinearZoom(Math.max(0f, Math.min(1f, level)));
    }

    void stop() {
        active = false;
        controller.clearImageAnalysisAnalyzer();
        controller.unbind();
        recognizer.close();
        executor.shutdown();
    }
}
