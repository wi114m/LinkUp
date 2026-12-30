package com.linkup.linkupmobile.service;

import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.ui.auth.WelcomeActivity;
import com.linkup.linkupmobile.utils.L;

/** Плитка у швидких налаштуваннях: «Нотатки LinkUp» — одразу в «Мої нотатки». */
public class NotesTile extends TileService {

    @Override
    public void onStartListening() {
        Tile t = getQsTile();
        if (t == null) return;
        t.setLabel(L.t("Нотатки LinkUp"));
        if (Build.VERSION.SDK_INT >= 29) t.setSubtitle(L.t("Швидко записати"));
        t.setIcon(Icon.createWithResource(this, R.drawable.lu_ic_pencil));
        t.setState(Tile.STATE_INACTIVE);
        t.updateTile();
    }

    @Override
    public void onClick() {
        if (isLocked()) unlockAndRun(this::launch);
        else launch();
    }

    @SuppressWarnings("deprecation")
    private void launch() {
        Intent i = new Intent(this, WelcomeActivity.class)
                .putExtra("lu_action", "notes")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0x4E07, i,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            startActivityAndCollapse(i);
        }
    }
}
