package com.ekolayzir.app;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Hızlı ayarlar kutucuğu: ekolayzırı aç/kapat. */
public class ToggleTile extends TileService {
    @Override
    public void onStartListening() {
        update();
    }

    @Override
    public void onClick() {
        EqModel m = EqModel.load(this);
        m.enabled = !m.enabled;
        m.save(this);
        try {
            EqService.refresh(this);
        } catch (RuntimeException e) {
            // Bazı sürümler kutucuktan ön plan servisi başlatmaya izin vermez: uygulamayı aç.
            openApp();
        }
        update();
    }

    @SuppressWarnings("deprecation")
    private void openApp() {
        Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE));
        } else {
            startActivityAndCollapse(i);
        }
    }

    private void update() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean on = EqModel.load(this).enabled;
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel(getString(R.string.app_name));
        t.updateTile();
    }
}
