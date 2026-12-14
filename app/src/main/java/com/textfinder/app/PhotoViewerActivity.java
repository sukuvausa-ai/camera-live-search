package com.textfinder.app;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.ComponentActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PhotoViewerActivity extends ComponentActivity {
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private Bitmap loaded;
    private Uri imageUri;
    ZoomImageView image;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        imageUri = getIntent().getData();
        if (imageUri == null) { finish(); return; }
        setRequestedOrientation(getIntent().getIntExtra("orientation", ActivityInfo.SCREEN_ORIENTATION_SENSOR));
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF101919);
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(8), dp(4), dp(8), dp(4));
        ImageButton back = icon(R.drawable.ic_back, getIntent().getBooleanExtra("fromCamera", false) ? "Back to camera" : "Back to main menu");
        back.setOnClickListener(view -> finish());
        toolbar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView title = new TextView(this);
        title.setText(getIntent().getBooleanExtra("captured", false) ? "Captured image" : "Image viewer");
        title.setTextColor(0xFFF0F6F3); title.setTextSize(17);
        title.setGravity(Gravity.CENTER);
        toolbar.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));
        ImageButton share = icon(R.drawable.ic_share, "Share image");
        share.setEnabled(false);
        share.setOnClickListener(view -> startActivity(Intent.createChooser(shareIntent(this, imageUri), "Share image")));
        toolbar.addView(share, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(toolbar);
        image = new ZoomImageView(this);
        root.addView(image, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView hint = new TextView(this);
        hint.setText("Pinch to zoom · drag to move · double tap to zoom/reset");
        hint.setTextSize(11); hint.setTextColor(0xFF9AAFA8); hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(12), dp(8), dp(12), dp(12));
        root.addView(hint);
        setContentView(root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            androidx.core.graphics.Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom); return insets;
        });
        loader.execute(() -> {
            try {
                Bitmap decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), imageUri),
                        (decoder, info, source) -> {
                            int longest = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                            if (longest > 4096) {
                                float scale = 4096f / longest;
                                decoder.setTargetSize(Math.round(info.getSize().getWidth() * scale), Math.round(info.getSize().getHeight() * scale));
                            }
                            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        });
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) { decoded.recycle(); return; }
                    loaded = decoded;
                    image.setImageBitmap(decoded);
                    share.setEnabled(true);
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (!isDestroyed() && !isFinishing()) {
                        Toast.makeText(this, "Couldn’t open this captured image.", Toast.LENGTH_LONG).show(); finish();
                    }
                });
            }
        });
    }

    static Intent shareIntent(Context context, Uri uri) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("image/jpeg");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.putExtra(Intent.EXTRA_TEXT, context.getString(R.string.share_caption));
        send.putExtra(Intent.EXTRA_TITLE, context.getString(R.string.app_name));
        send.setClipData(ClipData.newUri(context.getContentResolver(), "Camera Live Search image", uri));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return send;
    }

    @Override protected void onDestroy() {
        loader.shutdown();
        if (image != null) image.setImageBitmap(null);
        if (loaded != null) loaded.recycle();
        super.onDestroy();
    }
    private ImageButton icon(int resource, String description) {
        ImageButton button = new ImageButton(this); button.setImageResource(resource);
        button.setContentDescription(description); button.setTooltipText(description);
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        button.setBackgroundColor(android.graphics.Color.TRANSPARENT); return button;
    }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
