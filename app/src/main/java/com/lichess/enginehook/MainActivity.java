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
        new Thread(() -> {
            try {
                String stockfishPath = getFilesDir().getAbsolutePath() + "/stockfish";
                copyAssetToData("stockfish", stockfishPath);

                java.io.File engineFile = new java.io.File(stockfishPath);
                if (!engineFile.exists() || engineFile.length() == 0) {
                    throw new java.io.IOException("Stockfish dosyası bulunamadı veya boş");
                }
                if (!engineFile.canExecute() && !engineFile.setExecutable(true, true)) {
                    throw new java.io.IOException("Stockfish çalıştırma izni verilemedi");
                }

                ProcessBuilder pb = new ProcessBuilder(stockfishPath);
                pb.redirectErrorStream(true);
                Process process = pb.start();

                java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(process.getInputStream())
                );
                java.io.OutputStream output = process.getOutputStream();

                output.write("uci\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                output.flush();

                boolean uciOk = false;
                long deadline = System.currentTimeMillis() + 5000;
                while (System.currentTimeMillis() < deadline) {
                    if (reader.ready()) {
                        String line = reader.readLine();
                        if (line == null) break;
                        if (line.trim().equals("uciok")) {
                            uciOk = true;
                            break;
                        }
                    } else {
                        Thread.sleep(50);
                    }
                    if (!process.isAlive()) {
                        throw new java.io.IOException("Stockfish işlemi kapandı (exit " + process.exitValue() + ")");
                    }
                }

                if (!uciOk) {
                    throw new java.io.IOException("Stockfish UCI yanıtı vermedi");
                }

                output.write("isready\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                output.flush();

                runOnUiThread(() -> Toast.makeText(
                    MainActivity.this,
                    "Stockfish başlatıldı",
                    Toast.LENGTH_LONG
                ).show());

                // Keep the engine process alive for this app session.
                engineProcess = process;

            } catch (Exception e) {
                e.printStackTrace();
                String detail = e.getClass().getSimpleName() + ": " + e.getMessage();
                runOnUiThread(() -> Toast.makeText(
                    MainActivity.this,
                    "Motor hatası: " + detail,
                    Toast.LENGTH_LONG
                ).show());
            }
        }).start();
    }

    private Process engineProcess;

    private void checkAccessibilityPermission() {
        Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        startActivity(intent);
        Toast.makeText(this, "Erişilebilirlik ayarlarından hizmeti açın", Toast.LENGTH_LONG).show();
    }

    private void copyAssetToData(String assetName, String destPath) throws java.io.IOException {
        try (java.io.InputStream is = getAssets().open(assetName);
             java.io.FileOutputStream fos = new java.io.FileOutputStream(destPath)) {
            byte[] buffer = new byte[8192];
            int length;
            while ((length = is.read(buffer)) > 0) {
                fos.write(buffer, 0, length);
            }
            fos.flush();
        }
    }
}
