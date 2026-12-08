package com.lichess.enginehook;

import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private boolean engineEnabled = BuildConfig.ENGINE_ENABLED;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        if (engineEnabled) {
            initializeEngine();
        }

        Button toggleBtn = findViewById(R.id.toggle_button);
        toggleBtn.setOnClickListener(v -> {
            if (engineEnabled) {
                checkAccessibilityPermission();
            } else {
                Toast.makeText(this, "Legit mod aktif - Motor kapalı", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void initializeEngine() {
        copyAssetToData("stockfish", getFilesDir().getAbsolutePath() + "/stockfish");

        new Thread(() -> {
            try {
                String stockfishPath = getFilesDir().getAbsolutePath() + "/stockfish";
                ProcessBuilder pb = new ProcessBuilder(stockfishPath);
                pb.redirectErrorStream(true);
                Process process = pb.start();

                sendUCICommand(process, "uci");
                sendUCICommand(process, "isready");
                waitForReady(process);

                runOnUiThread(() -> Toast.makeText(
                    MainActivity.this,
                    "Motor başlatıldı",
                    Toast.LENGTH_LONG
                ).show());

            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> Toast.makeText(
                    MainActivity.this,
                    "Motor başlatılamadı. Cihaz uyumluluğunu kontrol edin.",
                    Toast.LENGTH_LONG
                ).show());
            }
        }).start();
    }

    private void checkAccessibilityPermission() {
        Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        startActivity(intent);
        Toast.makeText(this, "Erişilebilirlik ayarlarından hizmeti açın", Toast.LENGTH_LONG).show();
    }

    private void copyAssetToData(String assetName, String destPath) {
        try (java.io.InputStream is = getAssets().open(assetName);
             java.io.FileOutputStream fos = new java.io.FileOutputStream(destPath)) {
            byte[] buffer = new byte[8192];
            int length;
            while ((length = is.read(buffer)) > 0) {
                fos.write(buffer, 0, length);
            }
            fos.flush();

            java.io.File engineFile = new java.io.File(destPath);
            if (!engineFile.setExecutable(true, true)) {
                throw new java.io.IOException("Stockfish çalıştırma izni verilemedi");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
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

    private void waitForReady(Process process) {
        try {
            Thread.sleep(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
