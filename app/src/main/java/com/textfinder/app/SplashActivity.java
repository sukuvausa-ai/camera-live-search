package com.textfinder.app;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

public final class SplashActivity extends ComponentActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long deadline;
    private final Runnable open = () -> {
        if (isFinishing() || isDestroyed()) return;
        startActivity(new Intent(this, MainActivity.class));
        finish();
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        deadline = state == null ? SystemClock.uptimeMillis() + 1300 : state.getLong("deadline");
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF101919);
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.setGravity(Gravity.CENTER);
        brand.setPadding(dp(24), dp(24), dp(24), dp(24));
        root.addView(brand, new FrameLayout.LayoutParams(-1, -1));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_finder);
        logo.setContentDescription("Camera Live Search logo");
        brand.addView(logo, new LinearLayout.LayoutParams(dp(144), dp(144)));
        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(0xFFF0F6F3);
        title.setTextSize(25);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(0, dp(16), 0, dp(28));
        brand.addView(title);
        TextView name = new TextView(this);
        name.setText(R.string.splash_author);
        name.setTextColor(0xFF9AF2CD);
        name.setTextSize(15);
        name.setGravity(Gravity.CENTER);
        brand.addView(name);
        setContentView(root);
        WindowCompat.getInsetsController(getWindow(), root).hide(WindowInsetsCompat.Type.systemBars());
    }

    @Override protected void onStart() {
        super.onStart();
        handler.postDelayed(open, Math.max(0, deadline - SystemClock.uptimeMillis()));
    }
    @Override protected void onStop() { handler.removeCallbacks(open); super.onStop(); }
    @Override protected void onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy(); }
    @Override protected void onSaveInstanceState(Bundle out) { out.putLong("deadline", deadline); super.onSaveInstanceState(out); }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
