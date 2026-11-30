package com.linkup.linkupmobile.ui.auth;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.linkup.linkupmobile.ui.main.MainActivity;
import com.linkup.linkupmobile.utils.SessionManager;

/**
 * Точка входу (LAUNCHER). Окремого вітального екрана більше немає:
 * з активною сесією — одразу в чати, інакше — на новий екран входу.
 */
public class WelcomeActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        com.linkup.linkupmobile.utils.Invites.checkReferrer(this); // прийшли за посиланням-запрошенням?

        // тап по системному сповіщенню іншого акаунта цього телефона — спершу перемикаємось
        String toUser = getIntent() != null ? getIntent().getStringExtra("to_user") : null;
        if (toUser != null && new SessionManager(this).isLoggedIn()
                && !toUser.equals(com.linkup.linkupmobile.utils.Accounts.activeId(this))
                && com.linkup.linkupmobile.utils.Accounts.find(this, toUser) != null) {
            com.linkup.linkupmobile.utils.Accounts.switchTo(this, toUser, getIntent().getStringExtra("chat_id"));
            finish();
            return;
        }

        boolean in = new SessionManager(this).isLoggedIn();
        Intent next = new Intent(this, in ? MainActivity.class : LoginActivity.class);
        String chat = getIntent() != null ? getIntent().getStringExtra("chat_id") : null; // з пуша
        if (in && chat != null && !chat.isEmpty()) next.putExtra(MainActivity.EXTRA_OPEN_CHAT, chat);
        String act = getIntent() != null ? getIntent().getStringExtra(MainActivity.EXTRA_ACTION) : null; // ярлик / плитка
        if (in && act != null) next.putExtra(MainActivity.EXTRA_ACTION, act);
        startActivity(next);
        //noinspection deprecation
        overridePendingTransition(0, 0);
        finish();
    }
}
