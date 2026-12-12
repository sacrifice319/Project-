package com.ekolayzir.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.media.audiofx.AudioEffect;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.service.quicksettings.TileService;
import android.content.ComponentName;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Ekolayzırı arka planda açık tutan ön plan servisi. Tüm sistem modunda oturum 0'a,
 * uygulama modunda müzik çalarların bildirdiği oturumlara DynamicsProcessing bağlar.
 */
public class EqService extends Service {
    private static final String CHANNEL = "eq";
    private static final int NOTIF_ID = 1;
    static final String ACTION_STOP = "com.ekolayzir.app.STOP";

    /** Aynı süreçteki etkinlik ve kutucuk, ayarları anında uygulatmak için kullanır. */
    private static EqService instance;
    /** Son hata (arayüzde gösterilir); yoksa null. */
    static volatile String lastError;

    private final Map<Integer, DspEngine> engines = new HashMap<>();
    private final Set<Integer> appSessions = new LinkedHashSet<>();
    private final Handler main = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver sessionReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            int s = i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR_BAD_VALUE);
            if (s <= 0) return;
            if (AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(i.getAction())) {
                appSessions.add(s);
            } else {
                appSessions.remove(s);
            }
            applyConfig();
        }
    };

    /** Ayarlar değişti: servis açıksa hemen uygula, kapalıysa ve ekolayzır açıksa başlat. */
    static void refresh(Context c) {
        EqModel m = EqModel.load(c);
        if (instance != null) {
            instance.applyConfig();
        } else if (m.enabled) {
            c.startForegroundService(new Intent(c, EqService.class));
        }
        TileService.requestListeningState(c, new ComponentName(c, ToggleTile.class));
    }

    static boolean isRunning() {
        return instance != null;
    }

    /** Arayüz için durum özeti. */
    static String status() {
        EqService s = instance;
        if (s == null) return null;
        int controlled = 0;
        for (DspEngine e : s.engines.values()) if (e.hasControl()) controlled++;
        EqModel m = EqModel.load(s);
        if (m.perSession) {
            return "Uygulama modu: " + s.appSessions.size() + " ses oturumu, " + controlled + " tanesi kontrolde";
        }
        if (s.engines.isEmpty()) return "Tüm sistem: başlatılamadı";
        return controlled > 0 ? "Tüm sistem: etkin" : "Tüm sistem: başka bir ses uygulaması kontrolü aldı";
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL, getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_MIN);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, buildNotification());
        }
        IntentFilter f = new IntentFilter();
        f.addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
        f.addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(sessionReceiver, f, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(sessionReceiver, f);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            EqModel m = EqModel.load(this);
            m.enabled = false;
            m.save(this);
            stopSelf();
            TileService.requestListeningState(this, new ComponentName(this, ToggleTile.class));
            return START_NOT_STICKY;
        }
        applyConfig();
        return START_STICKY;
    }

    void applyConfig() {
        EqModel m = EqModel.load(this);
        if (!m.enabled) {
            stopSelf();
            return;
        }
        Set<Integer> wanted = new LinkedHashSet<>();
        if (m.perSession) wanted.addAll(appSessions); else wanted.add(0);

        Iterator<Map.Entry<Integer, DspEngine>> it = engines.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, DspEngine> e = it.next();
            if (!wanted.contains(e.getKey())) {
                e.getValue().release();
                it.remove();
            }
        }
        String error = null;
        for (int s : wanted) {
            DspEngine e = engines.get(s);
            try {
                if (e == null) {
                    e = new DspEngine(s, () -> main.post(this::applyConfig));
                    engines.put(s, e);
                }
                e.apply(m);
            } catch (RuntimeException ex) {
                if (e != null) {
                    engines.remove(s);
                    try { e.release(); } catch (RuntimeException ignored) { }
                }
                error = (s == 0)
                        ? "Bu cihaz tüm sistem ekolayzırına izin vermedi (" + ex.getClass().getSimpleName()
                          + "). Ayarlardan \"Uygulama modu\"nu deneyin."
                        : "Ses oturumu " + s + " açılamadı: " + ex.getMessage();
            }
        }
        lastError = error;
    }

    private Notification buildNotification() {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, EqService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_eq)
                .setContentTitle(getString(R.string.notif_title))
                .setContentText(getString(R.string.notif_text))
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, getString(R.string.turn_off), stop).build())
                .build();
    }

    @Override
    public void onDestroy() {
        try {
            unregisterReceiver(sessionReceiver);
        } catch (IllegalArgumentException ignored) {
        }
        for (DspEngine e : engines.values()) {
            try { e.release(); } catch (RuntimeException ignored) { }
        }
        engines.clear();
        instance = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
