package com.ekolayzir.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Telefon açılınca ya da uygulama güncellenince, ekolayzır açıksa yeniden başlat. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) return;
        if (!EqModel.load(c).enabled) return;
        try {
            c.startForegroundService(new Intent(c, EqService.class));
        } catch (RuntimeException ignored) {
            // Android arka plandan başlatmayı reddederse uygulama açılınca başlar.
        }
    }
}
