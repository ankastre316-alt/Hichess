package com.cart3r.chess;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.TextView;

public class ChessOverlayAccessibilityService extends AccessibilityService {
    private static final String CHESS_COM_PACKAGE = "com.chess";
    private WindowManager windowManager;
    private TextView bubble;

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null) return;
        String packageName = event.getPackageName().toString();
        if (CHESS_COM_PACKAGE.equals(packageName)) showBubble();
        else hideBubble();
    }

    private void showBubble() {
        if (bubble != null || !android.provider.Settings.canDrawOverlays(this) || windowManager == null) return;
        TextView button = new TextView(this);
        button.setText("REDLINE");
        button.setTextColor(0xFFFFFFFF);
        button.setTextSize(14);
        button.setTypeface(null, android.graphics.Typeface.BOLD);
        button.setPadding(18, 13, 18, 13);
        button.setBackgroundColor(0xFF9B1730);
        button.setElevation(12f);
        button.setOnClickListener(v -> {
            Intent launch = new Intent(this, MainActivity.class);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(launch);
        });
        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.END;
        params.x = 18;
        params.y = 180;
        try {
            windowManager.addView(button, params);
            bubble = button;
        } catch (Exception ignored) { bubble = null; }
    }

    private void hideBubble() {
        if (bubble == null || windowManager == null) return;
        try { windowManager.removeView(bubble); } catch (Exception ignored) { }
        bubble = null;
    }

    @Override public void onInterrupt() { hideBubble(); }
    @Override public void onDestroy() { hideBubble(); super.onDestroy(); }
}