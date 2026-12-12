package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.ui.custom.CelebrationView;

import java.time.LocalDate;
import java.time.MonthDay;

/**
 * Святкові ефекти: на свято (див. {@link Holidays}) — сніг або конфеті на кілька секунд і коротке
 * привітання зверху. Кожне свято показуємо раз на день, а день народження співрозмовника — раз
 * на день у кожному чаті. Вимикається в Налаштуваннях → Оформлення.
 *
 * <p>День народження береться лише з того, що людина вказала сама в профілі.
 */
public final class Celebrations {

    private Celebrations() { }

    /** Перемикач у налаштуваннях (файл lu_settings, як інші — див. AppPrefs). */
    public static final String PREF_ENABLED = "holiday_effects";
    private static final String STATE = "lu_holidays";
    private static final String MY_BIRTHDAY = "my_birthday";          // «MM-dd» або ""
    private static final String MY_BIRTHDAY_CHECKED = "my_birthday_checked";   // дата останньої перевірки

    public static boolean enabled(Context c) { return AppPrefs.bool(c, PREF_ENABLED, true); }

    private static SharedPreferences state(Context c) {
        return c.getApplicationContext().getSharedPreferences(STATE, Context.MODE_PRIVATE);
    }

    /** Головний екран відкрито: якщо сьогодні свято (чи мій день народження) і його ще не показували — показати. */
    public static void onMainResumed(Activity a) {
        refreshMyBirthday(a.getApplicationContext());
        MonthDay mine = Holidays.parseBirthday(state(a).getString(MY_BIRTHDAY, null));
        LocalDate today = LocalDate.now();
        Holidays.Event e = Holidays.on(today, mine);
        if (e == null) return;
        play(a, e, Holidays.shownKey(e, today, null), L.t(e.greeting));
    }

    /**
     * Відкрито особистий чат. birthRaw — дата народження співрозмовника з його профілю
     * («yyyy-MM-dd» чи «MM-dd»), null — сервер її не дав або людина не вказала.
     */
    public static void onPartnerProfile(Activity a, String chatId, String partnerName, String birthRaw) {
        MonthDay bd = Holidays.parseBirthday(birthRaw);
        LocalDate today = LocalDate.now();
        if (bd == null || !Holidays.isBirthday(today, bd)) return;
        String who = partnerName != null && !partnerName.trim().isEmpty() ? partnerName.trim() : L.t("співрозмовника");
        String text = "🎂 " + L.t("Сьогодні день народження в") + " " + who + " — " + L.t("привітай!");
        play(a, Holidays.Event.BIRTHDAY, Holidays.shownKey(Holidays.Event.BIRTHDAY, today, chatId), text);
    }

    /** Зберегти свою дату (після редагування профілю), щоб не чекати наступної перевірки. */
    public static void setMyBirthday(Context c, String raw) {
        MonthDay md = Holidays.parseBirthday(raw);
        state(c).edit()
                .putString(MY_BIRTHDAY, md != null ? String.format(java.util.Locale.US, "%02d-%02d", md.getMonthValue(), md.getDayOfMonth()) : "")
                .putString(MY_BIRTHDAY_CHECKED, LocalDate.now().toString())
                .apply();
    }

    /** Раз на день підтягнути свою дату народження з профілю (сервер віддає її лише власнику). */
    private static void refreshMyBirthday(Context c) {
        String today = LocalDate.now().toString();
        if (today.equals(state(c).getString(MY_BIRTHDAY_CHECKED, null)) || !EdgeClient.hasSession()) return;
        EdgeClient.action(EdgeClient.FN_PROFILE, "me", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                JsonObject me = EdgeClient.obj(r, "user");
                if (me != null) setMyBirthday(c, EdgeClient.str(me, "birthDate"));
            }
            @Override public void onError(int status, @NonNull String error) { }
        });
    }

    private static void play(Activity a, Holidays.Event e, String key, String greeting) {
        if (!enabled(a) || a.isFinishing() || a.isDestroyed()) return;
        SharedPreferences s = state(a);
        if (s.getBoolean(key, false)) return;
        View content = a.findViewById(android.R.id.content);
        if (!(content instanceof ViewGroup root)) return;
        s.edit().putBoolean(key, true).apply();
        // Після першого кадру: розміри відомі, анімація входу екрана вже не конкурує
        root.post(() -> {
            if (a.isFinishing() || a.isDestroyed()) return;
            if (CelebrationView.motionAllowed()) CelebrationView.attach(root, e);
            showGreeting(root, greeting);
        });
    }

    /** Коротке привітання-«пігулка» зверху: з'являється, тримається кілька секунд і зникає. */
    private static void showGreeting(ViewGroup root, String text) {
        Context c = root.getContext();
        float dp = c.getResources().getDisplayMetrics().density;
        TextView pill = new TextView(c);
        pill.setText(text);
        pill.setTextColor(Color.WHITE);
        pill.setTextSize(15);
        pill.setTypeface(LuFont.bold());
        pill.setGravity(Gravity.CENTER);
        pill.setMaxWidth((int) (340 * dp));
        pill.setPadding((int) (18 * dp), (int) (11 * dp), (int) (18 * dp), (int) (11 * dp));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(22 * dp);
        bg.setColor(0xE6202124);
        pill.setBackground(bg);
        pill.setElevation(8 * dp);
        pill.setClickable(true);
        pill.setOnClickListener(v -> hide(pill));

        int top = (int) (12 * dp);
        WindowInsets wi = root.getRootWindowInsets();
        if (wi != null) top += wi.getSystemWindowInsetTop();
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = top;
        root.addView(pill, lp);

        boolean motion = CelebrationView.motionAllowed();
        pill.setAlpha(0f);
        pill.setTranslationY(motion ? -24 * dp : 0);
        pill.animate().alpha(1f).translationY(0).setDuration(motion ? 360 : 0)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.4f)).start();
        pill.postDelayed(() -> hide(pill), 3800);
    }

    private static void hide(TextView pill) {
        if (!(pill.getParent() instanceof ViewGroup g)) return;
        pill.animate().cancel();
        pill.animate().alpha(0f).translationY(-12 * pill.getResources().getDisplayMetrics().density)
                .setDuration(240).withEndAction(() -> g.removeView(pill)).start();
    }
}
