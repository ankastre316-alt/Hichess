// MainActivity.java - Ana Uygulama Girişi
package com.lichess.enginehook;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {
    
    private boolean engineEnabled = BuildConfig.ENGINE_ENABLED;
    private OverlayService overlayService;
    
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
                toggleOverlay();
            } else {
                Toast.makeText(this, "Legit mod aktif - Motor kapalı", Toast.LENGTH_SHORT).show();
            }
        });
    }
    
    private void initializeEngine() {
        // Stockfish binary'yi assets'ten cihaza kopyala
        copyAssetToData("stockfish", "/data/local/tmp/stockfish");
        
        // Engine başlatma thread'i
        new Thread(() -> {
            try {
                ProcessBuilder pb = new ProcessBuilder("/data/local/tmp/stockfish");
                pb.redirectErrorStream(true);
                Process process = pb.start();
                
                // UCI protokolü başlat
                sendUCICommand(process, "uci");
                sendUCICommand(process, "isready");
                
                // Hazır olana kadar bekle
                waitForReady(process);
                
                runOnUiThread(() -> {
                    Toast.makeText(MainActivity.this, "Motor hazır - Otomatik enjeksiyon aktif", 
                        Toast.LENGTH_LONG).show();
                });
                
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
    }
    
    private void toggleOverlay() {
        if (overlayService == null) {
            overlayService = new OverlayService(this);
            overlayService.start();
            Toast.makeText(this, "Hile menüsü açıldı", Toast.LENGTH_SHORT).show();
        } else {
            overlayService.stop();
            overlayService = null;
            Toast.makeText(this, "Hile menüsü kapatıldı", Toast.LENGTH_SHORT).show();
        }
    }
    
    private void copyAssetToData(String assetName, String destPath) {
        try {
            InputStream is = getAssets().open(assetName);
            FileOutputStream fos = new FileOutputStream(destPath);
            byte[] buffer = new byte[1024];
            int length;
            while ((length = is.read(buffer)) > 0) {
                fos.write(buffer, 0, length);
            }
            fos.close();
            is.close();
            
            // Çalıştırma izni ver
            Runtime.getRuntime().exec("chmod +x " + destPath);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    
    private void sendUCICommand(Process process, String command) {
        try {
            OutputStream os = process.getOutputStream();
            os.write((command + "\n").getBytes());
            os.flush();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    
    private void waitForReady(Process process) {
        // Basit ready beklemesi - gerçek uygulamada daha robust olmalı
        try {
            Thread.sleep(2000);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }
}