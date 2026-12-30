package com.linkup.linkupmobile.ui.main;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.pm.PackageInfoCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.play.core.appupdate.AppUpdateInfo;
import com.google.android.play.core.appupdate.AppUpdateManager;
import com.google.android.play.core.appupdate.AppUpdateManagerFactory;
import com.google.android.play.core.appupdate.AppUpdateOptions;
import com.google.android.play.core.install.InstallStateUpdatedListener;
import com.google.android.play.core.install.model.AppUpdateType;
import com.google.android.play.core.install.model.InstallStatus;
import com.google.android.play.core.install.model.UpdateAvailability;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.RemoteConfig;
import com.linkup.linkupmobile.utils.RemoteRules;

/**
 * Одна картка вгорі списку чатів: оголошення від LinkUp або оновлення з Google Play.
 *
 * <p>Оновлення завантажує сам Google Play, поки людина користується застосунком; ставиться після «Перезапустити».
 * Обов'язкове (версія старіша за min_version) блокує застосунок, лише якщо Play підтвердив, що нова версія є:
 * помилка в числі на сервері нікого не замкне.
 */
final class HomeNotice {

    private static final String PREFS = "lu_update";
    private static final long SNOOZE_MS = 3 * 86_400_000L;

    private final Activity a;
    private final FrameLayout slot;
    private final ActivityResultLauncher<IntentSenderRequest> flow;
    private final DesignConcept.Pal p;
    private final AppUpdateManager play;
    private AppUpdateInfo info;
    private int status = InstallStatus.UNKNOWN;
    private int percent;
    private String shown;
    private TextView sub;
    private AlertDialog must;
    private final InstallStateUpdatedListener progress = s -> {
        status = s.installStatus();
        percent = s.totalBytesToDownload() > 0 ? (int) (s.bytesDownloaded() * 100 / s.totalBytesToDownload()) : 0;
        if (status == InstallStatus.FAILED || status == InstallStatus.CANCELED) info = null; // запитаємо Play знову
        render();
    };
    private final Runnable changed = () -> { render(); requireUpdate(); };

    HomeNotice(Activity a, FrameLayout slot, ActivityResultLauncher<IntentSenderRequest> flow) {
        this.a = a;
        this.slot = slot;
        this.flow = flow;
        this.p = DesignConcept.pal(a);
        this.play = AppUpdateManagerFactory.create(a.getApplicationContext());
        play.registerListener(progress);
        RemoteConfig.listen(changed);
    }

    void destroy() {
        play.unregisterListener(progress);
        RemoteConfig.unlisten(changed);
        if (must != null) must.dismiss();
    }

    /** Екран відкрився: чи є нова версія, чи не довантажилась вона, поки нас не було. */
    void check() {
        render();
        play.getAppUpdateInfo().addOnSuccessListener(i -> {
            if (a.isFinishing() || a.isDestroyed()) return;
            info = i;
            status = i.installStatus();
            render();
            requireUpdate();
        }).addOnFailureListener(e -> { }); // встановлено не з Google Play — оновлювати нічим
    }

    // Оновлення

    private boolean available() {
        return info != null && (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
                || info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS);
    }

    private void start(int type) {
        AppUpdateInfo i = info;
        info = null; // відповідь Play одноразова
        try {
            if (i != null && i.isUpdateTypeAllowed(type)) {
                play.startUpdateFlowForResult(i, flow, AppUpdateOptions.newBuilder(type).build());
                return;
            }
        } catch (Exception e) { Log.w("HomeNotice", "update flow: " + e); }
        openStore();
    }

    private void openStore() {
        String id = a.getPackageName();
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + id))); }
        catch (Exception e) {
            try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + id))); }
            catch (Exception ignored) { }
        }
    }

    private void requireUpdate() {
        if (a.isFinishing() || a.isDestroyed() || !available() || version() >= RemoteConfig.minVersion()) return;
        if (must != null && must.isShowing()) return;
        must = Glass.dialog(new MaterialAlertDialogBuilder(a)
                .setTitle(L.t("Потрібне оновлення"))
                .setMessage(L.t("Ця версія LinkUp більше не підтримується. Оновіть її, щоб користуватися далі."))
                .setPositiveButton(L.t("Оновити"), (d, w) -> start(AppUpdateType.IMMEDIATE))
                .setCancelable(false)
                .show());
    }

    private long version() {
        try {
            return PackageInfoCompat.getLongVersionCode(a.getPackageManager().getPackageInfo(a.getPackageName(), 0));
        } catch (Exception e) { return Long.MAX_VALUE; }
    }

    private SharedPreferences prefs() { return a.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    private boolean snoozed() {
        return prefs().getInt("code", 0) == info.availableVersionCode()
                && Math.abs(System.currentTimeMillis() - prefs().getLong("at", 0)) < SNOOZE_MS;
    }

    // Картка

    private void render() {
        if (a.isFinishing() || a.isDestroyed()) return;
        RemoteRules.Banner b = RemoteConfig.banner();
        if (status == InstallStatus.DOWNLOADED) {
            show("ready", R.drawable.lu_ic_check, p.online, L.t("Оновлення готове"),
                    L.t("Перезапустіть LinkUp, щоб завершити"), L.t("Перезапустити"), play::completeUpdate, null);
        } else if (status == InstallStatus.DOWNLOADING || status == InstallStatus.PENDING) {
            String s = percent > 0 ? percent + "%" : L.t("Можна користуватися далі");
            show("loading", R.drawable.lu_ic_download, p.accent, L.t("Завантажуємо оновлення…"), s, null, null, null);
            if (sub != null) sub.setText(s);
        } else if (b != null) {
            show("banner:" + b.id, b.warn ? R.drawable.lu_ic_error : R.drawable.lu_ic_info, b.warn ? p.red : p.accent,
                    b.text(L.lang()), null, null, null, () -> { RemoteConfig.closeBanner(b.id); render(); });
        } else if (available() && !snoozed()) {
            int code = info.availableVersionCode();
            show("update:" + code, R.drawable.lu_ic_download, p.accent, L.t("Є оновлення LinkUp"),
                    L.t("Нова версія вже в Google Play"), L.t("Оновити"), () -> start(AppUpdateType.FLEXIBLE), () -> {
                        prefs().edit().putInt("code", code).putLong("at", System.currentTimeMillis()).apply();
                        render();
                    });
        } else {
            hide();
        }
    }

    private int dp(float v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    private GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(r));
        return g;
    }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private void show(String key, int icon, int tint, String title, String subtitle, String action, Runnable onAction, Runnable onClose) {
        if (key.equals(shown)) return;
        boolean first = shown == null;
        shown = key;
        slot.removeAllViews();
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(11), dp(onClose != null ? 4 : 12), dp(11));
        row.setBackground(round(p.card, DesignConcept.R_CARD));
        ImageView ic = new ImageView(a);
        ic.setImageResource(icon);
        ic.setImageTintList(ColorStateList.valueOf(tint));
        row.addView(ic, new LinearLayout.LayoutParams(dp(22), dp(22)));

        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(dp(12), 0, dp(10), 0);
        TextView head = text(title, 14.5f, p.ink);
        if (subtitle != null) head.setTypeface(LuFont.semibold());
        head.setMaxLines(6);
        head.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(head);
        sub = subtitle != null ? text(subtitle, 13f, p.ink2) : null;
        if (sub != null) tx.addView(sub);
        row.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));

        if (action != null) {
            TextView b = text(action, 14f, 0xFFFFFFFF);
            b.setTypeface(LuFont.semibold());
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(14), 0, dp(14), 0);
            b.setBackground(round(p.accent, DesignConcept.R_ICON));
            b.setOnClickListener(v -> onAction.run());
            row.addView(b, new LinearLayout.LayoutParams(-2, dp(36)));
        }
        if (onClose != null) {
            ImageView x = new ImageView(a);
            x.setImageResource(R.drawable.lu_ic_close_dark);
            x.setImageTintList(ColorStateList.valueOf(p.hint));
            x.setPadding(dp(13), dp(13), dp(13), dp(13));
            x.setContentDescription(L.t("Закрити"));
            x.setOnClickListener(v -> onClose.run());
            row.addView(x, new LinearLayout.LayoutParams(dp(44), dp(44)));
        }
        slot.addView(row, new FrameLayout.LayoutParams(-1, -2));
        slot.animate().cancel();
        slot.setVisibility(View.VISIBLE);
        if (first) {
            slot.setAlpha(0f);
            slot.animate().alpha(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.EASE).start();
        } else slot.setAlpha(1f);
    }

    private void hide() {
        if (shown == null) return;
        shown = null;
        sub = null;
        slot.animate().cancel();
        slot.animate().alpha(0f).setDuration(Motion.NORMAL).withEndAction(() -> {
            if (shown != null) return;
            slot.setVisibility(View.GONE);
            slot.removeAllViews();
        }).start();
    }
}
