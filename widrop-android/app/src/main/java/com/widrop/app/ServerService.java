package com.widrop.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;

import java.security.SecureRandom;

/** HTTP sunucusunu arka planda (ön plan servisi olarak) çalıştırır. */
public class ServerService extends Service {

    static final String ACTION_STOP = "com.widrop.app.STOP";
    private static final String CHANNEL = "widrop";
    private static final int NOTIF_ID = 1;

    private HttpServer server;
    private WifiManager.WifiLock wifiLock;

    static String token(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences("widrop", MODE_PRIVATE);
        String t = p.getString("token", null);
        if (t == null) {
            String chars = "abcdefghjkmnpqrstuvwxyz23456789";
            SecureRandom r = new SecureRandom();
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 10; i++) b.append(chars.charAt(r.nextInt(chars.length())));
            t = b.toString();
            p.edit().putString("token", t).apply();
        }
        return t;
    }

    static String deviceName(Context ctx) {
        String n = null;
        try { n = Settings.Global.getString(ctx.getContentResolver(), "device_name"); } catch (Exception ignored) {}
        if (n == null || n.isEmpty()) n = Build.MANUFACTURER + " " + Build.MODEL;
        return n;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        startInForeground("Başlatılıyor…");
        if (server == null) {
            try {
                server = new HttpServer(this, token(this), deviceName(this));
                int port = server.start();
                String ip = NetUtil.localIp();
                if (ip == null) {
                    Store.get().setUrl(null);
                    Store.get().setActivity("Wi-Fi bağlantısı yok. Wi-Fi'ye bağlanın veya hotspot açın.");
                    startInForeground("Wi-Fi bağlantısı bekleniyor");
                } else {
                    String url = "http://" + ip + ":" + port + "/?k=" + token(this);
                    Store.get().setUrl(url);
                    Store.get().setActivity("Hazır. iPhone ile QR kodu okutun.");
                    startInForeground(ip + ":" + port + " adresinde paylaşım açık");
                }
                WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
                if (wm != null) {
                    wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "widrop");
                    wifiLock.acquire();
                }
            } catch (Exception e) {
                Store.get().setActivity("Sunucu başlatılamadı: " + e.getMessage());
                stopSelf();
            }
        }
        return START_STICKY;
    }

    private void startInForeground(String text) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "WiDrop paylaşım",
                    NotificationManager.IMPORTANCE_LOW));
        }
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), piFlags);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, ServerService.class).setAction(ACTION_STOP), piFlags);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        Notification n = b.setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("WiDrop çalışıyor")
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Durdur", stop).build())
                .build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    @Override
    public void onDestroy() {
        if (server != null) server.stop();
        server = null;
        if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
        Store.get().setUrl(null);
        Store.get().setActivity("Paylaşım durduruldu.");
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
