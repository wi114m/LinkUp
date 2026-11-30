package com.linkup.linkupmobile.ui.auth;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Process;

/**
 * Чистий перезапуск застосунку (перемикання акаунтів): живе в окремому процесі «:restart»,
 * завершує основний процес і відкриває потрібний екран уже в новому — без жодного кешу в пам'яті
 * від попереднього акаунта. Сам одразу закривається.
 */
public class RestartActivity extends Activity {

    private static final String EXTRA_NEXT = "lu_next";
    private static final String EXTRA_PID = "lu_pid";

    public static void restart(Context c, Intent next) {
        Intent i = new Intent(c, RestartActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra(EXTRA_NEXT, next)
                .putExtra(EXTRA_PID, Process.myPid());
        c.startActivity(i);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pid = getIntent().getIntExtra(EXTRA_PID, -1);
        if (pid > 0 && pid != Process.myPid()) Process.killProcess(pid);
        Intent next = getIntent().getParcelableExtra(EXTRA_NEXT);
        if (next != null) {
            next.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(next);
        }
        finish();
        //noinspection deprecation
        overridePendingTransition(0, 0);
        Runtime.getRuntime().exit(0);
    }
}
