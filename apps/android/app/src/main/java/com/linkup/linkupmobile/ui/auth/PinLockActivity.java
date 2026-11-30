package com.linkup.linkupmobile.ui.auth;

import com.linkup.linkupmobile.utils.L;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.repository.AuthRepository;
import com.linkup.linkupmobile.data.repository.SettingsRepository;
import com.linkup.linkupmobile.ui.custom.LinkUpEmblemView;
import com.linkup.linkupmobile.utils.AppLock;
import com.linkup.linkupmobile.utils.AppPrefs;
import com.linkup.linkupmobile.utils.SessionManager;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Екран код-пароля: емблема, крапки PIN і цифрова клавіатура. Перевірка — user-profile/verify-pin. */
public class PinLockActivity extends AppCompatActivity {

    private static final int MAX = 8;
    private final StringBuilder pin = new StringBuilder();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout dots;
    private TextView title, hint;
    private ProgressBar progress;
    private LinkUpEmblemView emblem;
    private boolean busy;
    private View okKey;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        com.linkup.linkupmobile.utils.EdgeToEdge.apply(this); // справжні відступи системних панелей
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setFilterTouchesWhenObscured(true); // скріншоти дозволені, натискання крізь чуже вікно — ні
        float d = getResources().getDisplayMetrics().density;

        FrameLayout root = new FrameLayout(this);
        getLayoutInflater().inflate(R.layout.view_lu_background, root, true);
        AppPrefs.applyDoodles(root);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        emblem = new LinkUpEmblemView(this);
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(dp(120), dp(120));
        el.topMargin = dp(70);
        col.addView(emblem, el);

        title = new TextView(this, null, 0, R.style.LuText_Title);
        title.setText(L.t("Введіть код-пароль"));
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = dp(10);
        col.addView(title, tl);

        hint = new TextView(this, null, 0, R.style.LuText_Subtitle);
        hint.setText(L.t("LinkUp захищено PIN-кодом"));
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2);
        hl.topMargin = dp(4);
        col.addView(hint, hl);

        dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, dp(22));
        dl.topMargin = dp(26);
        col.addView(dots, dl);
        renderDots();

        progress = new ProgressBar(this);
        progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(com.linkup.linkupmobile.utils.LuTheme.accent(this)));
        progress.setVisibility(View.INVISIBLE);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(dp(26), dp(26));
        pl.topMargin = dp(10);
        col.addView(progress, pl);

        View spacer = new View(this);
        col.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));

        GridLayout pad = new GridLayout(this);
        pad.setColumnCount(3);
        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "ok", "0", "del"};
        for (String k : keys) pad.addView(key(k));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-2, -2);
        col.addView(pad, gl);

        TextView logout = new TextView(this);
        logout.setText(L.t("Забули код? Вийти з акаунта"));
        logout.setTextColor(com.linkup.linkupmobile.utils.LuTheme.accent(this));
        logout.setTextSize(14);
        logout.setPadding(dp(12), dp(12), dp(12), dp(12));
        logout.setOnClickListener(v -> logout());
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
        ll.topMargin = dp(10);
        ll.bottomMargin = dp(24);
        col.addView(logout, ll);

        setContentView(root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets b = com.linkup.linkupmobile.utils.SafeArea.of(insets);
            col.setPadding(0, b.top, 0, b.bottom);
            return insets;
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { moveTaskToBack(true); }
        });

        if (bioEnabled(this)) {
            // пігулка «відбиток» над «Забули код?» — тап знову показує системне вікно
            LinearLayout bio = new LinearLayout(this);
            bio.setGravity(Gravity.CENTER_VERTICAL);
            int acc = com.linkup.linkupmobile.utils.LuTheme.accent(this);
            android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
            pill.setCornerRadius(dp(24));
            pill.setColor((acc & 0x00FFFFFF) | 0x24000000);
            bio.setBackground(pill);
            bio.setPadding(dp(16), dp(10), dp(18), dp(10));
            ImageView fi = new ImageView(this);
            fi.setImageResource(R.drawable.lu_ic_fingerprint);
            fi.setColorFilter(acc);
            bio.addView(fi, new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView bt = new TextView(this);
            bt.setText(L.t("Розблокувати відбитком"));
            bt.setTextColor(acc);
            bt.setTextSize(15);
            bt.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            bt.setPadding(dp(8), 0, 0, 0);
            bio.addView(bt);
            bio.setOnClickListener(v -> askBio());
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
            bl.topMargin = dp(14);
            col.addView(bio, col.getChildCount() - 1, bl);
            root.post(this::askBio); // одразу — як у банківських застосунках
        }
    }

    /** Чи є на телефоні відбиток / обличчя, якими можна користуватись (Android 10+). */
    public static boolean bioAvailable(android.content.Context c) {
        if (android.os.Build.VERSION.SDK_INT < 29) return false;
        android.hardware.biometrics.BiometricManager bm = c.getSystemService(android.hardware.biometrics.BiometricManager.class);
        if (bm == null) return false;
        if (android.os.Build.VERSION.SDK_INT >= 30)
            return bm.canAuthenticate(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK)
                    == android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS;
        //noinspection deprecation
        return bm.canAuthenticate() == android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS;
    }

    public static boolean bioEnabled(android.content.Context c) {
        return AppPrefs.bool(c, "app_lock_bio", false) && bioAvailable(c);
    }

    private void askBio() {
        if (isFinishing() || busy) return;
        confirmBio(this, L.t("Розблокувати LinkUp"), L.t("Ввести код"), this::unlockedByBio, null);
    }

    /**
     * Системне вікно відбитка / обличчя (Android 10+).
     * @param ok     вдалося
     * @param cancel скасували чи не вийшло (може бути null)
     */
    public static void confirmBio(android.app.Activity a, String title, String negative, Runnable ok, Runnable cancel0) {
        final boolean[] fired = {false};
        final Runnable cancel = cancel0 == null ? null : () -> { if (!fired[0]) { fired[0] = true; cancel0.run(); } };
        if (android.os.Build.VERSION.SDK_INT < 29 || a.isFinishing()) { if (cancel != null) cancel.run(); return; }
        android.hardware.biometrics.BiometricPrompt.Builder b = new android.hardware.biometrics.BiometricPrompt.Builder(a)
                .setTitle(title)
                .setSubtitle(L.t("Відбиток пальця або обличчя"))
                .setNegativeButton(negative, a.getMainExecutor(), (d, w) -> { if (cancel != null) cancel.run(); });
        if (android.os.Build.VERSION.SDK_INT >= 30)
            b.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK);
        try {
            b.build().authenticate(new android.os.CancellationSignal(), a.getMainExecutor(),
                    new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                        @Override public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult r) {
                            ok.run();
                        }
                        @Override public void onAuthenticationError(int code, CharSequence msg) {
                            if (cancel != null) cancel.run(); // закрили вікно, забагато спроб тощо
                        }
                    });
        } catch (Exception e) {
            if (cancel != null) cancel.run();
        }
    }

    /** Відкрити системні налаштування, де додають відбиток. */
    public static void openBioSettings(android.app.Activity a) {
        android.content.Intent i;
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            i = new android.content.Intent(android.provider.Settings.ACTION_BIOMETRIC_ENROLL);
            i.putExtra(android.provider.Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                    android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK);
        } else i = new android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS);
        try { a.startActivity(i); }
        catch (Exception e) {
            try { a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)); } catch (Exception ignored) { }
        }
    }

    /** Відбиток узагалі є на телефоні (навіть якщо ще не доданий). */
    public static boolean bioHardware(android.content.Context c) {
        if (android.os.Build.VERSION.SDK_INT < 29) return false;
        android.hardware.biometrics.BiometricManager bm = c.getSystemService(android.hardware.biometrics.BiometricManager.class);
        if (bm == null) return false;
        int r = android.os.Build.VERSION.SDK_INT >= 30
                ? bm.canAuthenticate(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK)
                : bm.canAuthenticate();
        return r == android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS
                || r == android.hardware.biometrics.BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED;
    }

    private void unlockedByBio() {
        AppLock.onUnlocked();
        emblem.setExcited(true);
        dots.animate().scaleX(1.2f).scaleY(1.2f).alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        handler.postDelayed(() -> {
            finish();
            overridePendingTransition(0, android.R.anim.fade_out);
        }, 280);
    }

    private View key(String k) {
        FrameLayout f = new FrameLayout(this);
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = dp(76);
        lp.height = dp(76);
        lp.setMargins(dp(10), dp(8), dp(10), dp(8));
        f.setLayoutParams(lp);
        if ("ok".equals(k) || "del".equals(k)) {
            ImageView iv = new ImageView(this);
            iv.setImageResource("ok".equals(k) ? R.drawable.lu_ic_check : R.drawable.lu_ic_back);
            iv.setColorFilter("ok".equals(k) ? 0xFFFFFFFF : getColor(R.color.lu_text_primary));
            f.setBackgroundResource("ok".equals(k) ? R.drawable.lu_send_btn : R.drawable.lu_pin_key);
            int p = dp(24);
            iv.setPadding(p, p, p, p);
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            if ("ok".equals(k)) { f.setAlpha(0.45f); okKey = f; }
            f.setTag(k);
        } else {
            TextView t = new TextView(this);
            t.setText(k);
            t.setTextSize(28);
            t.setGravity(Gravity.CENTER);
            t.setTextColor(getColor(R.color.lu_text_primary));
            t.setTypeface(com.linkup.linkupmobile.utils.LuFont.regular());
            f.setBackgroundResource(R.drawable.lu_pin_key);
            f.addView(t, new FrameLayout.LayoutParams(-1, -1));
        }
        f.setOnClickListener(v -> {
            v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(70).withEndAction(() ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start()).start();
            press(k);
        });
        return f;
    }

    private void press(String k) {
        if (busy) return;
        if ("del".equals(k)) {
            if (pin.length() > 0) pin.deleteCharAt(pin.length() - 1);
        } else if ("ok".equals(k)) {
            if (pin.length() >= 4) verify();
            return;
        } else if (pin.length() < MAX) {
            pin.append(k);
        }
        renderDots();
    }

    private void renderDots() {
        dots.removeAllViews();
        int n = Math.max(4, Math.min(MAX, pin.length() + (pin.length() < 4 ? 0 : 0)));
        n = Math.max(4, pin.length());
        for (int i = 0; i < n; i++) {
            View dot = new View(this);
            dot.setBackgroundResource(R.drawable.lu_pin_dot);
            dot.setActivated(i < pin.length());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(14), dp(14));
            lp.setMargins(dp(7), 0, dp(7), 0);
            dots.addView(dot, lp);
        }
        View ok = okKey;
        if (ok != null) ok.animate().alpha(pin.length() >= 4 ? 1f : 0.45f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
    }

    private View findViewWithTagSafe(String tag) {
        View root = getWindow().getDecorView();
        return root.findViewWithTag(tag);
    }

    private void verify() {
        busy = true;
        progress.setVisibility(View.VISIBLE);
        SettingsRepository.profile("verify-pin", r -> {
            busy = false;
            progress.setVisibility(View.INVISIBLE);
            if (EdgeClient.bool(r, "valid")) {
                AppLock.onUnlocked();
                emblem.setExcited(true);
                dots.animate().scaleX(1.2f).scaleY(1.2f).alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
                handler.postDelayed(() -> {
                    finish();
                    overridePendingTransition(0, android.R.anim.fade_out);
                }, 280);
            } else {
                int left = EdgeClient.integer(r, "attemptsLeft");
                fail(left > 0 ? L.t("Невірний код. Залишилось спроб: ") + left : L.t("Невірний код"));
            }
        }, err -> {
            busy = false;
            progress.setVisibility(View.INVISIBLE);
            if (err.startsWith("PIN_LOCKED:")) {
                String until = err.substring("PIN_LOCKED:".length());
                try {
                    until = OffsetDateTime.parse(until).atZoneSameInstant(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("HH:mm"));
                } catch (Exception ignored) { }
                fail(L.t("Забагато спроб. Спробуйте після ") + until);
            } else {
                fail(err);
            }
        }, "pin", pin.toString());
    }

    private void fail(String msg) {
        hint.setText(msg);
        hint.setTextColor(getColor(R.color.lu_error));
        pin.setLength(0);
        renderDots();
        android.animation.ObjectAnimator.ofFloat(dots, View.TRANSLATION_X, 0, dp(14), -dp(12), dp(8), -dp(4), 0)
                .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).start();
    }

    private void logout() {
        new AuthRepository().logout();
        SessionManager sm = new SessionManager(this);
        sm.logoutUser();
        if (sm.switchedToOther) { com.linkup.linkupmobile.utils.Accounts.relaunch(this, null, 600); return; }
        AppLock.setEnabled(this, false);
        Intent i = new Intent(this, LoginActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
