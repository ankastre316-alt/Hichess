package com.lichess.enginehook;

import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private boolean engineEnabled = BuildConfig.ENGINE_ENABLED;
    private Process engineProcess;
    private Button toggleBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        if (engineEnabled) initializeEngine();

        toggleBtn = findViewById(R.id.toggle_button);
        updateAccessibilityButton();

        toggleBtn.setOnClickListener(v -> {
            if (!engineEnabled) {
                Toast.makeText(this, "Legit mod aktif - Motor kapalı", Toast.LENGTH_SHORT).show();
                return;
            }

            if (isAccessibilityServiceEnabled()) {
                Toast.makeText(this, "Erişilebilirlik hizmeti zaten etkin", Toast.LENGTH_LONG).show();
            } else {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                Toast.makeText(this, "Erişilebilirlik ayarlarından Lichess hizmetini açın", Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateAccessibilityButton();
    }

    private boolean isAccessibilityServiceEnabled() {
        String enabledServices = Settings.Secure.getString(
            getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        );
        if (enabledServices == null) return false;

        ComponentName expected = new ComponentName(this, OverlayService.class);
        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(enabledServices);
        for (String service : splitter) {
            ComponentName component = ComponentName.unflattenFromString(service);
            if (expected.equals(component)) return true;
        }
        return false;
    }

    private void updateAccessibilityButton() {
        if (toggleBtn == null || !engineEnabled) return;
        toggleBtn.setText(isAccessibilityServiceEnabled()
            ? "Erişilebilirlik etkin"
            : "Erişilebilirlik izni ver");
    }

    private void initializeEngine() {
        new Thread(() -> {
            try {
                String stockfishPath = getApplicationInfo().nativeLibraryDir + "/libstockfish.so";
                java.io.File engineFile = new java.io.File(stockfishPath);

                if (!engineFile.isFile() || !engineFile.canRead()) {
                    throw new java.io.IOException("Motor nativeLibraryDir içinde bulunamadı: " + stockfishPath);
                }

                ProcessBuilder pb = new ProcessBuilder(stockfishPath);
                pb.redirectErrorStream(true);
                Process process = pb.start();

                java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(process.getInputStream())
                );
                java.io.OutputStream output = process.getOutputStream();
                output.write("uci\\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                output.flush();

                boolean uciOk = false;
                long deadline = System.currentTimeMillis() + 7000;
                while (System.currentTimeMillis() < deadline) {
                    if (reader.ready()) {
                        String line = reader.readLine();
                        if (line == null) break;
                        if ("uciok".equals(line.trim())) {
                            uciOk = true;
                            break;
                        }
                    } else {
                        if (!process.isAlive()) {
                            throw new java.io.IOException("Motor kapandı (exit " + process.exitValue() + ")");
                        }
                        Thread.sleep(50);
                    }
                }

                if (!uciOk) {
                    if (process.isAlive()) process.destroy();
                    throw new java.io.IOException("Motor UCI yanıtı vermedi");
                }

                engineProcess = process;
                runOnUiThread(() -> Toast.makeText(
                    MainActivity.this, "Stockfish başlatıldı", Toast.LENGTH_LONG
                ).show());

            } catch (Exception e) {
                e.printStackTrace();
                String detail = e.getClass().getSimpleName() + ": " + e.getMessage();
                runOnUiThread(() -> Toast.makeText(
                    MainActivity.this, "Motor hatası: " + detail, Toast.LENGTH_LONG
                ).show());
            }
        }).start();
    }

    @Override
    protected void onDestroy() {
        if (engineProcess != null) {
            engineProcess.destroy();
            engineProcess = null;
        }
        super.onDestroy();
    }
}
