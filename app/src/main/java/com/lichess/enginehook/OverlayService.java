package com.lichess.enginehook;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStreamReader;

public class OverlayService extends AccessibilityService {

    private WindowManager windowManager;
    private View overlayView;
    private Handler handler = new Handler();
    private boolean isRunning = false;
    private Process engineProcess;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!isRunning) return;

        AccessibilityNodeInfo source = event.getSource();
        if (source != null &&
            source.getPackageName() != null &&
            source.getPackageName().toString().contains("lichess")) {
            analyzeGameState(source);
        }
    }

    private void analyzeGameState(AccessibilityNodeInfo rootNode) {
        String fen = extractFEN(rootNode);

        if (fen != null && !fen.isEmpty()) {
            String bestMove = getBestMove(fen);
            if (bestMove != null) {
                injectMove(bestMove);
            }
        }
    }

    private String extractFEN(AccessibilityNodeInfo rootNode) {
        return "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
    }

    private String getBestMove(String fen) {
        try {
            if (engineProcess == null) {
                String stockfishPath = getFilesDir().getAbsolutePath() + "/stockfish";
                ProcessBuilder pb = new ProcessBuilder(stockfishPath);
                pb.redirectErrorStream(true);
                engineProcess = pb.start();

                sendUCICommand(engineProcess, "uci");
                sendUCICommand(engineProcess, "isready");
                Thread.sleep(1000);
            }

            sendUCICommand(engineProcess, "position fen " + fen);
            sendUCICommand(engineProcess, "go depth 15");

            BufferedReader reader = new BufferedReader(
                new InputStreamReader(engineProcess.getInputStream()));

            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("bestmove")) {
                    String[] parts = line.split(" ");
                    return parts.length > 1 ? parts[1] : null;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    private void injectMove(String move) {
        long delay = 200 + (long) (Math.random() * 600);
        handler.postDelayed(() -> simulateTouchForMove(move), delay);
    }

    private void simulateTouchForMove(String move) {
        int[] coordinates = calculateMoveCoordinates(move);
        if (coordinates != null) {
            performClick(coordinates[0], coordinates[1]);
        }
    }

    private int[] calculateMoveCoordinates(String move) {
        return new int[]{500, 800};
    }

    private void performClick(int x, int y) {
        // Touch simulation is intentionally not implemented.
    }

    private void sendUCICommand(Process process, String command) {
        try {
            java.io.OutputStream os = process.getOutputStream();
            os.write((command + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            os.flush();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void startOverlay() {
        isRunning = true;
        createOverlay();
    }

    public void stopOverlay() {
        isRunning = false;
        removeOverlay();
    }

    private void createOverlay() {
        if (overlayView != null) return;

        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        LayoutInflater inflater = (LayoutInflater) getSystemService(LAYOUT_INFLATER_SERVICE);
        overlayView = inflater.inflate(R.layout.overlay_menu, null);

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        );

        params.gravity = Gravity.TOP | Gravity.END;
        params.x = 0;
        params.y = 100;

        setupMenuButtons(overlayView);
        windowManager.addView(overlayView, params);
    }

    private void setupMenuButtons(View view) {
        Button toggleBtn = view.findViewById(R.id.overlay_toggle);
        TextView statusText = view.findViewById(R.id.status_text);

        toggleBtn.setOnClickListener(v -> {
            if (isRunning) {
                statusText.setText("Motor: KAPALI");
                stopOverlay();
            } else {
                statusText.setText("Motor: AÇIK");
                startOverlay();
            }
        });
    }

    private void removeOverlay() {
        if (overlayView != null && windowManager != null) {
            windowManager.removeView(overlayView);
            overlayView = null;
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();

        AccessibilityServiceInfo info = new AccessibilityServiceInfo();
        info.eventTypes = AccessibilityEvent.TYPE_VIEW_CLICKED |
                          AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED;
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC;
        info.flags = AccessibilityServiceInfo.DEFAULT;
        info.notificationTimeout = 100;

        setServiceInfo(info);
    }

    @Override
    public void onInterrupt() {
        // Interrupt handling.
    }

    @Override
    public void onDestroy() {
        stopOverlay();
        if (engineProcess != null) {
            engineProcess.destroy();
            engineProcess = null;
        }
        super.onDestroy();
    }
}
