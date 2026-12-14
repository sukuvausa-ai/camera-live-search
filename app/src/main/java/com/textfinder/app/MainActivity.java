package com.textfinder.app;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.Toast;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.google.mlkit.vision.text.Text;
import java.util.List;
import java.util.Locale;
import java.util.ArrayList;
import java.util.Collections;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends ComponentActivity {
    private static final int BG = 0xFF101919, PANEL = 0xFF1C2928, MINT = 0xFF9AF2CD;
    private static final int WHITE = 0xFFF0F6F3, MUTED = 0xFF9AAFA8;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MatchFeedback feedback = new MatchFeedback();
    private NumericRefiner numericRefiner;
    private List<Recognition.Match> primaryMatches = Collections.emptyList();
    private List<Recognition.Match> refinedMatches = Collections.emptyList();
    private long refinedAt;
    PreviewView preview;
    OverlayView overlay;
    EditText search;
    CameraEngine engine;
    String lastCameraError = "";
    private FrameLayout root, cameraScreen, cameraTools;
    private LinearLayout entryScreen;
    private ScrollView entryContainer;
    private LinearLayout branding;
    private SeekBar zoomSeekBar;
    private TextView zoomValue;
    private Button photoButton;
    private ImageButton rotateButton, flashButton, captureButton;
    private final ExecutorService captureIo = Executors.newSingleThreadExecutor();
    private boolean torchOn, previewStreaming, cameraReady, captureBusy;
    private float cameraZoom = .5f;
    private int readySession = -1;
    Uri lastCapturedUri;
    private AlertDialog exitDialog;
    private ReferenceReader referenceReader;
    private File pendingPhoto;
    private ArrayList<String> referenceChoices;
    private AlertDialog referenceDialog;
    private EditText referenceSelection;
    private boolean photoBusy, captureAfterPermission;
    private String restoredSelection;
    private OnBackPressedCallback cameraBack;
    private ToneGenerator tone;
    private boolean foreground, cameraFullscreen, draggingZoom, awaitingPermission;
    private String target = "";
    private int cameraOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
    private int cameraSession;

    private final ActivityResultLauncher<String> permission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                awaitingPermission = false;
                if (granted) {
                    if (captureAfterPermission) { captureAfterPermission = false; takeReferencePhoto(); }
                    else showCamera(true);
                }
                else {
                    captureAfterPermission = false;
                    showCamera(false);
                    search.setError("Camera access is required to search. Tap Search to try again.");
                }
            });

    private final ActivityResultLauncher<String> picker = registerForActivityResult(
            new ActivityResultContracts.GetContent(), uri -> { if (uri != null) readPhoto(uri, null); });
    private final ActivityResultLauncher<String> galleryPicker = registerForActivityResult(
            new ActivityResultContracts.GetContent(), uri -> { if (uri != null) openImageViewer(uri, false); });
    private final ActivityResultLauncher<Uri> takePhoto = registerForActivityResult(
            new ActivityResultContracts.TakePicture(), success -> {
                File captured = pendingPhoto;
                pendingPhoto = null;
                if (success && captured != null) readPhoto(Uri.fromFile(captured), captured);
                else if (captured != null) captured.delete();
            });

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            target = state.getString("target", "");
            cameraFullscreen = state.getBoolean("cameraFullscreen", false) && !target.isEmpty();
            cameraOrientation = state.getInt("cameraOrientation", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
            awaitingPermission = state.getBoolean("awaitingPermission", false);
            lastCameraError = state.getString("cameraError", "");
            captureAfterPermission = state.getBoolean("captureAfterPermission", false);
            String file = state.getString("pendingPhoto");
            if (file != null) pendingPhoto = new File(file);
            referenceChoices = state.getStringArrayList("referenceChoices");
            restoredSelection = state.getString("referenceSelection");
            cameraZoom = state.getFloat("cameraZoom", .5f);
        }
        String savedCapture = getPreferences(MODE_PRIVATE).getString("lastCapture", null);
        if (savedCapture != null) lastCapturedUri = Uri.parse(savedCapture);
        setRequestedOrientation(cameraFullscreen ? cameraOrientation : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        buildUi();
        if (state != null) search.setText(state.getString("input", target));
        if (!lastCameraError.isEmpty()) search.setError(lastCameraError);
        cameraBack = new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (cameraFullscreen || cameraScreen.getVisibility() == View.VISIBLE) showCamera(false);
                else confirmExit();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, cameraBack);
        applyScreen();
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        setContentView(root);

        cameraScreen = new FrameLayout(this);
        cameraScreen.setVisibility(View.GONE);
        root.addView(cameraScreen, new FrameLayout.LayoutParams(-1, -1));
        preview = new PreviewView(this);
        preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        preview.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        preview.setContentDescription("Live rear camera. Tap to focus and pinch to zoom.");
        cameraScreen.addView(preview, new FrameLayout.LayoutParams(-1, -1));
        overlay = new OverlayView(this);
        cameraScreen.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        preview.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                clearReadings();
                if (engine != null) engine.setQuery(target);
            }
        });

        cameraTools = new FrameLayout(this);
        cameraTools.setPadding(dp(12), 0, dp(12), dp(12));
        cameraScreen.addView(cameraTools, new FrameLayout.LayoutParams(-1, dp(116), Gravity.BOTTOM));
        LinearLayout zoomRow = new LinearLayout(this);
        zoomRow.setGravity(Gravity.CENTER_VERTICAL);
        zoomRow.setBackground(shape(0xCF101919, 12));
        zoomSeekBar = new SeekBar(this);
        zoomSeekBar.setMax(1000);
        zoomSeekBar.setEnabled(false);
        zoomSeekBar.setContentDescription("Camera zoom");
        zoomSeekBar.setThumbTintList(android.content.res.ColorStateList.valueOf(MINT));
        zoomSeekBar.setProgressTintList(android.content.res.ColorStateList.valueOf(MINT));
        zoomSeekBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(MUTED));
        zoomSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && engine != null) engine.linearZoom(progress / 1000f);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { draggingZoom = true; }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { draggingZoom = false; }
        });
        zoomRow.addView(zoomSeekBar, new LinearLayout.LayoutParams(0, dp(48), 1));
        zoomValue = new TextView(this);
        zoomValue.setText("0.5×");
        zoomValue.setTextColor(WHITE);
        zoomValue.setTextSize(13);
        zoomValue.setGravity(Gravity.CENTER);
        zoomRow.addView(zoomValue, new LinearLayout.LayoutParams(dp(64), dp(48)));
        rotateButton = iconButton(R.drawable.ic_rotate, "Switch to landscape", false);
        rotateButton.setOnClickListener(view -> rotateCamera(getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
        zoomRow.addView(rotateButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        cameraTools.addView(zoomRow, new FrameLayout.LayoutParams(-1, dp(48), Gravity.TOP));

        flashButton = iconButton(R.drawable.ic_flash_off, "Turn flashlight on", false);
        flashButton.setEnabled(false);
        flashButton.setOnClickListener(view -> toggleFlashlight());
        cameraTools.addView(flashButton, new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.START | Gravity.BOTTOM));
        ImageButton cameraGallery = iconButton(R.drawable.ic_gallery, "Open gallery", false);
        cameraGallery.setOnClickListener(view -> openGallery());
        FrameLayout.LayoutParams galleryParams = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.START | Gravity.BOTTOM);
        galleryParams.setMarginStart(dp(64));
        cameraTools.addView(cameraGallery, galleryParams);
        ImageButton back = iconButton(R.drawable.ic_back, "Back to search view", false);
        back.setOnClickListener(v -> showCamera(false));
        cameraTools.addView(back, new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM));
        captureButton = iconButton(R.drawable.ic_capture, "Capture with overlays", true);
        captureButton.setEnabled(false);
        captureButton.setOnClickListener(view -> captureWithOverlays());
        cameraTools.addView(captureButton, new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.END | Gravity.BOTTOM));
        preview.getPreviewStreamState().observe(this, stream -> {
            previewStreaming = stream == PreviewView.StreamState.STREAMING;
            refreshCameraButtons();
        });

        entryScreen = new LinearLayout(this);
        entryScreen.setOrientation(LinearLayout.VERTICAL);
        entryScreen.setGravity(Gravity.CENTER);
        entryScreen.setPadding(dp(24), dp(24), dp(24), dp(24));
        entryContainer = new ScrollView(this);
        entryContainer.setFillViewport(true);
        entryContainer.addView(entryScreen, new ScrollView.LayoutParams(-1, -2));
        root.addView(entryContainer, new FrameLayout.LayoutParams(-1, -1));
        branding = new LinearLayout(this);
        branding.setOrientation(LinearLayout.VERTICAL);
        branding.setGravity(Gravity.CENTER);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_finder);
        logo.setContentDescription("Camera Live Search logo");
        branding.addView(logo, new LinearLayout.LayoutParams(dp(96), dp(96)));
        TextView appName = new TextView(this);
        appName.setText(R.string.app_name);
        appName.setTextColor(WHITE);
        appName.setTextSize(24);
        appName.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        appName.setGravity(Gravity.CENTER);
        appName.setPadding(0, dp(8), 0, dp(28));
        branding.addView(appName);
        entryScreen.addView(branding, new LinearLayout.LayoutParams(-1, -2));
        search = new EditText(this);
        search.setId(View.generateViewId());
        search.setTextColor(WHITE);
        search.setHintTextColor(MUTED);
        search.setHint("Enter text to find");
        search.setTextSize(18);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setPadding(dp(16), 0, dp(16), 0);
        search.setBackground(shape(PANEL, 12));
        search.setContentDescription("Text to find in camera");
        search.setOnEditorActionListener((view, action, event) -> {
            if (action == EditorInfo.IME_ACTION_SEARCH) { submitSearch(); return true; }
            return false;
        });
        entryScreen.addView(search, new LinearLayout.LayoutParams(-1, dp(56)));
        Button find = button("Search", true);
        find.setOnClickListener(v -> submitSearch());
        LinearLayout.LayoutParams findParams = new LinearLayout.LayoutParams(-1, dp(52));
        findParams.topMargin = dp(12);
        entryScreen.addView(find, findParams);
        photoButton = button("Photo search", false);
        photoButton.setOnClickListener(v -> chooseReferencePhoto());
        LinearLayout.LayoutParams photoParams = new LinearLayout.LayoutParams(-1, dp(52));
        photoParams.topMargin = dp(12);
        entryScreen.addView(photoButton, photoParams);
        ImageButton entryGallery = iconButton(R.drawable.ic_gallery, "Open gallery", false);
        entryGallery.setOnClickListener(view -> openGallery());
        LinearLayout.LayoutParams entryGalleryParams = new LinearLayout.LayoutParams(dp(48), dp(48));
        entryGalleryParams.gravity = Gravity.CENTER_HORIZONTAL;
        entryGalleryParams.topMargin = dp(12);
        entryScreen.addView(entryGallery, entryGalleryParams);
        entryScreen.setFocusableInTouchMode(true);
        entryScreen.requestFocus();

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            boolean cameraVisible = cameraScreen.getVisibility() == View.VISIBLE;
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            androidx.core.graphics.Insets keyboard = insets.getInsets(WindowInsetsCompat.Type.ime());
            branding.setVisibility(keyboard.bottom > 0 ? View.GONE : View.VISIBLE);
            view.setPadding(cameraVisible ? 0 : bars.left, cameraVisible ? 0 : bars.top,
                    cameraVisible ? 0 : bars.right, cameraVisible ? 0 : Math.max(bars.bottom, keyboard.bottom));
            androidx.core.graphics.Insets safe = insets.getInsetsIgnoringVisibility(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            cameraTools.setPadding(dp(12) + safe.left, 0, dp(12) + safe.right, dp(12) + safe.bottom);
            cameraTools.getLayoutParams().height = dp(116) + safe.bottom;
            cameraTools.requestLayout();
            return insets;
        });
    }

    void submitSearch() {
        String value = search.getText().toString().trim();
        if (TextMatcher.normalize(value).isEmpty()) { search.setError("Enter text to find"); return; }
        if (value.length() > 120) { search.setError("Use up to 120 characters"); return; }
        target = value;
        cameraZoom = .5f;
        referenceChoices = null;
        if (photoBusy && referenceReader != null) { referenceReader.close(); referenceReader = null; finishPhotoRead(); }
        lastCameraError = "";
        search.setError(null);
        search.clearFocus();
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(), 0);
        if (hasPermission()) showCamera(true);
        else requestCamera();
    }

    private boolean hasPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestCamera() {
        awaitingPermission = true;
        boolean asked = getPreferences(MODE_PRIVATE).getBoolean("permissionAsked", false);
        if (asked && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            new AlertDialog.Builder(this).setMessage("Allow camera access in Settings to search.")
                    .setPositiveButton("Open settings", (dialog, which) -> startActivity(new Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))))
                    .setNegativeButton("Cancel", (dialog, which) -> { awaitingPermission = false; captureAfterPermission = false; }).show();
        } else {
            getPreferences(MODE_PRIVATE).edit().putBoolean("permissionAsked", true).apply();
            permission.launch(Manifest.permission.CAMERA);
        }
    }

    private void showCamera(boolean show) {
        cameraFullscreen = show;
        if (!show) releaseCamera();
        applyScreen();
        if (!show) maybeShowReferenceChoices();
    }

    private void applyScreen() {
        boolean portrait = getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        boolean returningToPortrait = !cameraFullscreen && !portrait;
        boolean cameraVisible = cameraFullscreen || returningToPortrait;
        entryContainer.setVisibility(cameraVisible ? View.GONE : View.VISIBLE);
        cameraScreen.setVisibility(cameraVisible ? View.VISIBLE : View.GONE);
        cameraTools.setVisibility(cameraFullscreen ? View.VISIBLE : View.GONE);
        cameraBack.setEnabled(true);
        rotateButton.setContentDescription(portrait ? "Switch to landscape" : "Switch to portrait");
        rotateButton.setTooltipText(portrait ? "Switch to landscape" : "Switch to portrait");
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), root);
        bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        if (cameraVisible) bars.hide(WindowInsetsCompat.Type.systemBars());
        else bars.show(WindowInsetsCompat.Type.systemBars());
        if (cameraFullscreen) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ViewCompat.requestApplyInsets(root);
        int requested = cameraFullscreen ? cameraOrientation : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        setRequestedOrientation(requested);
        boolean orientationReady = requested == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT ? portrait : !portrait;
        if (cameraFullscreen && orientationReady) startCamera();
        refreshCameraButtons();
    }

    private void rotateCamera(int orientation) {
        if (!cameraFullscreen || cameraOrientation == orientation) return;
        cameraOrientation = orientation;
        cameraZoom = .5f;
        releaseCamera();
        applyScreen();
    }

    private void startCamera() {
        if (!foreground || !cameraFullscreen || !hasPermission() || engine != null) return;
        int session = ++cameraSession;
        feedback.reset();
        if (NumericRefiner.numeric(target)) numericRefiner = new NumericRefiner(this, matches -> {
            if (session != cameraSession || !foreground || !cameraFullscreen) return;
            refinedMatches = matches;
            refinedAt = SystemClock.uptimeMillis();
            displayMatches();
        });
        try { tone = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70); }
        catch (RuntimeException ignored) { tone = null; }
        engine = new CameraEngine(this, this, preview, new CameraEngine.Listener() {
            @Override public void onReady() {
                if (session != cameraSession || engine == null || readySession == session) return;
                readySession = session;
                cameraReady = true;
                zoomSeekBar.setEnabled(true);
                // CameraX clamps this to the widest zoom supported by the selected camera.
                engine.zoom(cameraZoom);
                engine.controller.getZoomState().observe(MainActivity.this, state -> {
                    if (session != cameraSession || state == null) return;
                    if (Math.abs(cameraZoom - state.getZoomRatio()) > .015f) clearReadings();
                    cameraZoom = state.getZoomRatio();
                    String value = String.format(Locale.ROOT, state.getZoomRatio() < 1f ? "%.2f×" : "%.1f×", state.getZoomRatio());
                    zoomValue.setText(value);
                    ViewCompat.setStateDescription(zoomSeekBar, value);
                    if (!draggingZoom) zoomSeekBar.setProgress(Math.round(state.getLinearZoom() * zoomSeekBar.getMax()));
                });
                engine.controller.getTorchState().observe(MainActivity.this, state -> {
                    if (session != cameraSession) return;
                    torchOn = state != null && state == androidx.camera.core.TorchState.ON;
                    flashButton.setImageResource(torchOn ? R.drawable.ic_flash_on : R.drawable.ic_flash_off);
                    flashButton.setContentDescription(torchOn ? "Turn flashlight off" : "Turn flashlight on");
                    flashButton.setTooltipText(torchOn ? "Turn flashlight off" : "Turn flashlight on");
                    flashButton.setBackground(shape(torchOn ? MINT : PANEL, 12));
                    flashButton.setImageTintList(android.content.res.ColorStateList.valueOf(torchOn ? BG : WHITE));
                });
                refreshCameraButtons();
            }
            @Override public void onResult(Text text) {
                if (session != cameraSession || !foreground || !cameraFullscreen) return;
                primaryMatches = Recognition.find(text, target);
                displayMatches();
                if (numericRefiner != null && numericRefiner.canStart()) {
                    List<NumericRefiner.Candidate> candidates = NumericRefiner.candidates(text, target);
                    if (!candidates.isEmpty()) {
                        Bitmap frame = preview.getBitmap();
                        if (frame != null) numericRefiner.submit(frame, candidates, target);
                    }
                }
            }
            @Override public void onError(String message) {
                handler.post(() -> {
                    if (session != cameraSession || !foreground || !cameraFullscreen || isDestroyed()) return;
                    lastCameraError = message;
                    showCamera(false);
                    search.setError(message);
                });
            }
        });
        engine.setQuery(target);
    }

    private void releaseCamera() {
        cameraSession++;
        if (engine != null) { engine.stop(); engine = null; }
        if (numericRefiner != null) { numericRefiner.close(); numericRefiner = null; }
        if (tone != null) { tone.release(); tone = null; }
        feedback.reset();
        cameraReady = false;
        previewStreaming = false;
        torchOn = false;
        flashButton.setImageResource(R.drawable.ic_flash_off);
        flashButton.setContentDescription("Turn flashlight on");
        flashButton.setBackground(shape(PANEL, 12));
        flashButton.setImageTintList(android.content.res.ColorStateList.valueOf(WHITE));
        clearReadings();
        zoomSeekBar.setEnabled(false);
        zoomSeekBar.setProgress(0);
        zoomValue.setText("0.5×");
        draggingZoom = false;
        refreshCameraButtons();
    }

    private void clearReadings() {
        primaryMatches = Collections.emptyList();
        refinedMatches = Collections.emptyList();
        refinedAt = 0;
        if (numericRefiner != null) numericRefiner.invalidate();
        overlay.clear();
    }

    private void displayMatches() {
        long now = SystemClock.uptimeMillis();
        List<Recognition.Match> combined = new ArrayList<>(primaryMatches);
        if (now - refinedAt < 900) for (Recognition.Match refined : refinedMatches) {
            boolean duplicate = false;
            for (Recognition.Match primary : combined) {
                android.graphics.RectF overlap = new android.graphics.RectF(primary.box);
                if (overlap.intersect(refined.box) && overlap.width() * overlap.height()
                        > Math.min(primary.box.width() * primary.box.height(), refined.box.width() * refined.box.height()) * .5f) {
                    duplicate = true; break;
                }
            }
            if (!duplicate) combined.add(refined);
        }
        overlay.show(combined);
        if (feedback.observe(!combined.isEmpty(), now) && tone != null) tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150);
    }

    @Override protected void onStart() {
        super.onStart();
        foreground = true;
        if (awaitingPermission && hasPermission()) {
            awaitingPermission = false;
            if (captureAfterPermission) { captureAfterPermission = false; handler.post(this::takeReferencePhoto); }
            else showCamera(true);
        }
        else applyScreen();
    }
    @Override protected void onPostResume() { super.onPostResume(); maybeShowReferenceChoices(); }
    @Override protected void onStop() {
        foreground = false;
        releaseCamera();
        super.onStop();
    }
    @Override protected void onDestroy() {
        if (referenceReader != null) referenceReader.close();
        if (referenceDialog != null) referenceDialog.dismiss();
        if (exitDialog != null) exitDialog.dismiss();
        captureIo.shutdown();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString("target", target);
        out.putString("input", search.getText().toString());
        out.putString("cameraError", lastCameraError);
        out.putBoolean("cameraFullscreen", cameraFullscreen);
        out.putInt("cameraOrientation", cameraOrientation);
        out.putFloat("cameraZoom", cameraZoom);
        out.putBoolean("awaitingPermission", awaitingPermission);
        out.putBoolean("captureAfterPermission", captureAfterPermission);
        if (pendingPhoto != null) out.putString("pendingPhoto", pendingPhoto.getAbsolutePath());
        if (referenceChoices != null) out.putStringArrayList("referenceChoices", referenceChoices);
        if (referenceSelection != null) out.putString("referenceSelection", referenceSelection.getText().toString());
        super.onSaveInstanceState(out);
    }

    private void confirmExit() {
        if (exitDialog != null && exitDialog.isShowing()) return;
        exitDialog = new AlertDialog.Builder(this).setTitle("Exit Camera Live Search?")
                .setMessage("Close the app?").setPositiveButton("Exit", (dialog, which) -> finish())
                .setNegativeButton("Cancel", null).create();
        exitDialog.show();
    }

    private void refreshCameraButtons() {
        if (captureButton == null) return;
        boolean ready = foreground && cameraFullscreen && cameraReady && previewStreaming && engine != null && !captureBusy;
        captureButton.setEnabled(ready);
        captureButton.setAlpha(ready ? 1f : .45f);
        rotateButton.setEnabled(cameraFullscreen && !captureBusy);
        boolean hasFlash = engine != null && engine.controller.getCameraInfo() != null && engine.controller.getCameraInfo().hasFlashUnit();
        flashButton.setEnabled(ready && hasFlash);
        flashButton.setAlpha(ready && hasFlash ? 1f : .45f);
    }

    private void toggleFlashlight() {
        if (engine == null) return;
        com.google.common.util.concurrent.ListenableFuture<Void> change = engine.controller.enableTorch(!torchOn);
        change.addListener(() -> {
            try { change.get(); }
            catch (Exception error) { if (!isDestroyed()) Toast.makeText(this, "Flashlight unavailable.", Toast.LENGTH_SHORT).show(); }
        }, ContextCompat.getMainExecutor(this));
    }

    void captureWithOverlays() {
        if (engine == null || !previewStreaming || captureBusy) return;
        Bitmap frame = preview.getBitmap();
        if (frame == null) { Toast.makeText(this, "Camera is starting. Try again.", Toast.LENGTH_SHORT).show(); return; }
        final Bitmap captured;
        try { captured = CaptureComposer.compose(this, frame, overlay); }
        catch (RuntimeException error) {
            Toast.makeText(this, "Couldn’t capture this frame. Try again.", Toast.LENGTH_SHORT).show(); return;
        } finally { frame.recycle(); }
        captureBusy = true;
        refreshCameraButtons();
        int session = cameraSession;
        captureIo.execute(() -> {
            Uri saved = null;
            try { saved = CaptureStore.save(getApplicationContext(), captured); }
            catch (Exception ignored) { }
            finally { captured.recycle(); }
            Uri result = saved;
            handler.post(() -> {
                if (isDestroyed()) return;
                captureBusy = false;
                refreshCameraButtons();
                if (result == null) {
                    if (foreground) Toast.makeText(this, "Couldn’t save the image. Check available storage and try again.", Toast.LENGTH_LONG).show();
                    return;
                }
                lastCapturedUri = result;
                getPreferences(MODE_PRIVATE).edit().putString("lastCapture", result.toString()).apply();
                if (foreground && cameraFullscreen && session == cameraSession) {
                    openImageViewer(result, true);
                }
            });
        });
    }

    void openImageViewer(Uri image, boolean captured) {
        Intent viewer = new Intent(this, PhotoViewerActivity.class).setAction(Intent.ACTION_VIEW).setData(image)
                .putExtra("captured", captured).putExtra("fromCamera", cameraFullscreen)
                .putExtra("orientation", cameraFullscreen ? cameraOrientation : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        startActivity(viewer);
    }

    private void openGallery() {
        if (lastCapturedUri != null) {
            try (android.content.res.AssetFileDescriptor file = getContentResolver().openAssetFileDescriptor(lastCapturedUri, "r")) {
                if (file == null) throw new IOException("Missing image");
            } catch (Exception missing) {
                lastCapturedUri = null;
                getPreferences(MODE_PRIVATE).edit().remove("lastCapture").apply();
            }
        }
        if (lastCapturedUri == null) { galleryPicker.launch("image/*"); return; }
        new AlertDialog.Builder(this).setTitle("Gallery")
                .setItems(new String[]{"Last capture", "Choose picture"}, (dialog, which) -> {
                    if (which == 0) openImageViewer(lastCapturedUri, true);
                    else galleryPicker.launch("image/*");
                }).setNegativeButton("Cancel", null).show();
    }

    private void chooseReferencePhoto() {
        if (photoBusy) return;
        new AlertDialog.Builder(this).setTitle("Photo search")
                .setItems(new String[]{"Take photo", "Load photo"}, (dialog, which) -> {
                    if (which == 0) takeReferencePhoto(); else picker.launch("image/*");
                }).setNegativeButton("Cancel", null).show();
    }

    private void takeReferencePhoto() {
        if (!hasPermission()) { captureAfterPermission = true; requestCamera(); return; }
        try {
            File directory = new File(getCacheDir(), "reference");
            if (!directory.exists() && !directory.mkdirs()) throw new IOException("No cache directory");
            pendingPhoto = File.createTempFile("ticket-", ".jpg", directory);
            takePhoto.launch(FileProvider.getUriForFile(this, getPackageName() + ".files", pendingPhoto));
        } catch (Exception error) {
            if (pendingPhoto != null) pendingPhoto.delete();
            pendingPhoto = null;
            search.setError("Couldn’t open the photo camera. Use Photo search → Load photo instead.");
        }
    }

    void readPhoto(Uri uri, File temporary) {
        if (photoBusy) return;
        photoBusy = true;
        photoButton.setEnabled(false);
        photoButton.setText("Reading photo…");
        search.setError(null);
        if (referenceReader != null) referenceReader.close();
        referenceReader = new ReferenceReader(this, new ReferenceReader.Listener() {
            @Override public void onText(List<String> choices) {
                if (isDestroyed()) return;
                finishPhotoRead();
                if (choices.isEmpty()) search.setError("No readable text found. Try a clearer photo of the ticket or product.");
                else {
                    referenceChoices = new ArrayList<>(choices);
                    restoredSelection = null;
                    maybeShowReferenceChoices();
                }
            }
            @Override public void onError(String message) {
                if (isDestroyed()) return;
                finishPhotoRead();
                search.setError(message);
            }
        });
        referenceReader.read(uri, temporary);
    }

    private void finishPhotoRead() {
        photoBusy = false;
        photoButton.setEnabled(true);
        photoButton.setText("Photo search");
    }

    private void maybeShowReferenceChoices() {
        if (cameraFullscreen || referenceChoices == null || referenceChoices.isEmpty()
                || !getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
                || isFinishing() || (referenceDialog != null && referenceDialog.isShowing())) return;
        LinearLayout title = new LinearLayout(this);
        title.setOrientation(LinearLayout.VERTICAL);
        title.setPadding(dp(24), dp(16), dp(24), dp(8));
        TextView hint = new TextView(this);
        hint.setText("Choose the flight number or text to find. You can edit it.");
        hint.setTextColor(WHITE);
        hint.setTextSize(15);
        title.addView(hint);
        referenceSelection = new EditText(this);
        referenceSelection.setSingleLine(true);
        referenceSelection.setText(restoredSelection == null ? referenceChoices.get(0) : restoredSelection);
        referenceSelection.setContentDescription("Selected photo text to search");
        title.addView(referenceSelection, new LinearLayout.LayoutParams(-1, dp(54)));
        referenceDialog = new AlertDialog.Builder(this).setCustomTitle(title)
                .setSingleChoiceItems(referenceChoices.toArray(new String[0]), -1,
                        (dialog, which) -> referenceSelection.setText(referenceChoices.get(which)))
                .setPositiveButton("Find in camera", null)
                .setNegativeButton("Cancel", (dialog, which) -> referenceChoices = null).create();
        referenceDialog.setOnCancelListener(dialog -> referenceChoices = null);
        referenceDialog.setOnShowListener(dialog -> referenceDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String value = referenceSelection.getText().toString().trim();
            if (TextMatcher.normalize(value).isEmpty()) { referenceSelection.setError("Choose or enter some text"); return; }
            if (value.length() > 120) { referenceSelection.setError("Use up to 120 characters"); return; }
            search.setText(value);
            referenceChoices = null;
            referenceDialog.dismiss();
            referenceDialog = null;
            referenceSelection = null;
            submitSearch();
        }));
        referenceDialog.show();
        referenceDialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private ImageButton iconButton(int resource, String description, boolean primary) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(resource);
        button.setContentDescription(description); button.setTooltipText(description);
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        button.setImageTintList(android.content.res.ColorStateList.valueOf(primary ? BG : WHITE));
        button.setBackground(shape(primary ? MINT : PANEL, 12));
        return button;
    }
    private Button button(String value, boolean primary) {
        Button b = new Button(this);
        b.setText(value); b.setTextSize(13); b.setAllCaps(false);
        b.setTextColor(primary ? BG : WHITE);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setPadding(dp(10), 0, dp(10), 0);
        b.setMinHeight(dp(48)); b.setMinimumHeight(dp(48));
        b.setBackgroundTintList(null); b.setBackground(shape(primary ? MINT : PANEL, 12));
        b.setStateListAnimator(null);
        return b;
    }
    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
}
