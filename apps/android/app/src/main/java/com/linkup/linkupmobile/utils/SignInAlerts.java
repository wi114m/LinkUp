package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateUtils;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.ui.settings.SettingsActivity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Сповіщення «Новий вхід в акаунт» — як у Apple ID і на десктопі (SignInAlerts): коли акаунт відкривають
 * на іншому пристрої, тут показується, де й коли це сталося, і можна одразу завершити той сеанс.
 *
 * Сервер пише подію на кожну нову сесію (auth → security-events; свою сесію він не повертає).
 * Перевіряємо, поки головний екран відкритий: одразу (не частіше ніж раз на хвилину) і далі раз на 90 с.
 * Показане запам'ятовується часом сервера окремо для кожного акаунта, тож одна подія не з'являється двічі.
 *
 * Щоб не набридати: після входу на цьому телефоні відлік починається з нуля (входи, що були до нього, видно
 * в «Активних сеансах»); кілька входів з одного пристрою — одна шторка; пристрій, про який уже сказали «Це я»,
 * далі згадується лише коротким повідомленням унизу.
 */
public final class SignInAlerts {

    private static final long PERIOD_MS = 90_000;
    private static final long MIN_GAP_MS = 60_000;
    private static final String PREFS = "lu_signin";

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final ArrayDeque<SignInEvents.Device> QUEUE = new ArrayDeque<>();
    private static final Set<String> SHOWN = new HashSet<>();

    private static Activity host;
    private static String userId;
    private static boolean busy, sheetOpen;
    private static long lastCheck;

    private SignInAlerts() { }

    private static final Runnable LOOP = new Runnable() {
        @Override public void run() {
            check(false);
            H.postDelayed(this, PERIOD_MS);
        }
    };

    /** Головний екран на передньому плані — почати перевірки (з onResume). */
    public static void start(Activity a) {
        String uid = EdgeClient.getMyUserId();
        if (uid == null || !EdgeClient.hasSession()) return;
        if (!uid.equals(userId)) { // інший акаунт — інша черга
            QUEUE.clear();
            SHOWN.clear();
            lastCheck = 0;
        }
        host = a;
        userId = uid;
        PendingLogout.flush(a);
        H.removeCallbacks(LOOP);
        H.postDelayed(LOOP, 1500); // не одразу на старті — спершу список чатів
    }

    /** Головний екран пішов з переднього плану (з onPause). */
    public static void stop(Activity a) {
        if (host == a) host = null;
        H.removeCallbacks(LOOP);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String sinceKey(String uid) { return "since_" + uid; }
    /** Відбиток сеансу, для якого діє since: змінився — на цьому телефоні щойно увійшли знову. */
    private static String sessionKey(String uid) { return "session_" + uid; }
    private static String knownKey(String uid) { return "known_" + uid; }

    private static String fingerprint(String token) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.encodeToString(h, 0, 9, Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    private static Set<String> known(Context c, String uid) {
        return new HashSet<>(prefs(c).getStringSet(knownKey(uid), new HashSet<>()));
    }

    private static void setKnown(Context c, String uid, String device, boolean on) {
        if (device == null || uid == null) return;
        Set<String> s = known(c, uid);
        if (on ? s.add(device) : s.remove(device)) prefs(c).edit().putStringSet(knownKey(uid), s).apply();
    }

    private static void check(boolean force) {
        Activity a = host;
        String uid = userId;
        if (a == null || uid == null || busy || !EdgeClient.hasSession()) return;
        long now = System.currentTimeMillis();
        if (!force && now - lastCheck < MIN_GAP_MS) { showNext(); return; }
        lastCheck = now;
        final String session = fingerprint(EdgeClient.getSessionToken());
        String since = prefs(a).getString(sinceKey(uid), null), was = prefs(a).getString(sessionKey(uid), null);
        // щойно увійшли: усе, що було раніше (зокрема власні попередні входи звідси ж), — не новина
        final boolean fresh = since == null || was != null && !was.equals(session);
        if (fresh) since = Instant.ofEpochMilli(now).toString();
        busy = true;
        Context app = a.getApplicationContext();
        EdgeClient.action(EdgeClient.FN_AUTH, "security-events", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                busy = false;
                if (!uid.equals(userId)) return; // за цей час перемкнули акаунт
                if (!fresh) enqueue(app, uid, EdgeClient.arr(r, "events"));
                String serverNow = EdgeClient.str(r, "now");
                if (serverNow != null) prefs(app).edit().putString(sinceKey(uid), serverNow).putString(sessionKey(uid), session).apply();
                showNext();
            }

            @Override public void onError(int status, @NonNull String error) {
                busy = false; // немає мережі або старий сервер — спробуємо наступного разу
            }
        }, "since", since);
    }

    /** Нові входи — у чергу по пристроях; знайомі пристрої — лише коротке повідомлення. */
    private static void enqueue(Context app, String uid, JsonArray events) {
        Set<String> known = known(app, uid);
        StringBuilder quiet = new StringBuilder();
        for (SignInEvents.Device d : SignInEvents.byDevice(events, SHOWN)) {
            if (d.name != null && known.contains(d.name)) {
                quiet.append(quiet.length() == 0 ? "\n" : ", ").append(d.name.substring(d.name.indexOf(" · ") < 0 ? 0 : d.name.indexOf(" · ") + 3)); // без «LinkUp Android»
                continue;
            }
            SignInEvents.Device same = null;
            for (SignInEvents.Device q : QUEUE) if (Objects.equals(q.name, d.name)) same = q;
            if (same != null) same.merge(d); else QUEUE.add(d);
        }
        if (quiet.length() > 0) Toast.makeText(app, L.t("Новий вхід в акаунт") + quiet, Toast.LENGTH_LONG).show();
    }

    // Шторка

    /** По одній шторці за раз: наступна — після закриття попередньої. */
    private static void showNext() {
        Activity a = host;
        if (a == null || sheetOpen || QUEUE.isEmpty() || a.isFinishing() || a.isDestroyed() || !a.hasWindowFocus()) return;
        SignInEvents.Device ev = QUEUE.poll();
        if (ev == null) return;
        sheetOpen = true;
        try {
            show(a, ev);
        } catch (Throwable t) {
            sheetOpen = false;
        }
    }

    private static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    private static void show(Activity a, SignInEvents.Device from) {
        JsonObject ev = from.last;
        final String uid = userId;
        String device = from.name != null ? from.name : L.t("Невідомий пристрій");
        String kind = EdgeClient.str(ev, "kind");
        boolean active = !from.live.isEmpty();

        BottomSheetDialog d = Glass.dialog(new BottomSheetDialog(a));
        boolean frosted = Glass.canBlurDialogs(a);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.sheetBackground(a, frosted, dp(a, 32)));
        int pad = dp(a, 20);
        root.setPadding(pad, dp(a, 10), pad, pad);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, ins) -> {
            Insets nav = ins.getInsets(WindowInsetsCompat.Type.navigationBars());
            v.setPadding(pad, dp(a, 10), pad, pad + nav.bottom);
            return ins;
        });
        // Кнопки «Це не я» не натиснути крізь чуже вікно поверх (tapjacking)
        root.setFilterTouchesWhenObscured(true);

        View handle = new View(a);
        handle.setBackgroundResource(R.drawable.lu_sheet_handle);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(dp(a, 38), dp(a, 4));
        hl.gravity = Gravity.CENTER_HORIZONTAL;
        hl.bottomMargin = dp(a, 18);
        root.addView(handle, hl);

        // значок пристрою в кружечку
        FrameLayout badge = new FrameLayout(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(a.getColor(active ? R.color.lu_tile_peach : R.color.lu_tile_sky));
        badge.setBackground(bg);
        ImageView icon = new ImageView(a);
        icon.setImageResource(isPhone(device) ? R.drawable.lu_ic_phone_device : R.drawable.lu_ic_laptop);
        icon.setColorFilter(a.getColor(active ? R.color.lu_tile_peach_ink : R.color.lu_tile_sky_ink));
        badge.addView(icon, new FrameLayout.LayoutParams(dp(a, 30), dp(a, 30), Gravity.CENTER));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(a, 64), dp(a, 64));
        bl.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(badge, bl);

        TextView title = new TextView(a, null, 0, R.style.LuText_Title);
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER);
        title.setText(L.t("Новий вхід в акаунт"));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = dp(a, 14);
        root.addView(title, tl);

        // картка: пристрій · як увійшли · коли
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(a, 16), dp(a, 14), dp(a, 16), dp(a, 14));
        GradientDrawable cg = new GradientDrawable();
        cg.setCornerRadius(dp(a, 18));
        cg.setColor(a.getColor(R.color.lu_glass_field));
        card.setBackground(cg);
        TextView where = new TextView(a);
        where.setText(from.count > 1 ? device + "  ×" + from.count : device);
        where.setTextSize(15.5f);
        where.setTypeface(LuFont.semibold());
        where.setTextColor(a.getColor(R.color.lu_text_primary));
        card.addView(where);
        TextView when = new TextView(a);
        when.setText(method(kind) + " · " + formatTime(a, EdgeClient.str(ev, "createdAt")));
        when.setTextSize(13.5f);
        when.setTextColor(a.getColor(R.color.lu_text_secondary));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2);
        wl.topMargin = dp(a, 3);
        card.addView(when, wl);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = dp(a, 14);
        root.addView(card, cl);

        TextView hint = new TextView(a, null, 0, R.style.LuText_Subtitle);
        hint.setGravity(Gravity.CENTER);
        hint.setText(active
                ? L.t("Якщо це були не ви — завершіть цей сеанс і увімкніть хмарний пароль у розділі «Безпека».")
                : L.t("Цей сеанс уже завершено."));
        LinearLayout.LayoutParams hl2 = new LinearLayout.LayoutParams(-1, -2);
        hl2.topMargin = dp(a, 12);
        root.addView(hint, hl2);

        Runnable[] closeRef = new Runnable[1];
        if (active) {
            FrameLayout notMe = button(a, L.t("Це не я — завершити сеанс"), true);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, dp(a, 54));
            nl.topMargin = dp(a, 18);
            root.addView(notMe, nl);
            notMe.getChildAt(0).setOnClickListener(v -> {
                setKnown(a, uid, from.name, false);
                revoke(a, d, notMe, hint, new ArrayDeque<>(from.live), root);
            });
        }
        FrameLayout me = button(a, active ? L.t("Це я") : L.t("Зрозуміло"), false);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, dp(a, 54));
        ml.topMargin = dp(a, active ? 10 : 18);
        root.addView(me, ml);
        me.getChildAt(0).setOnClickListener(v -> {
            if (active) setKnown(a, uid, from.name, true);
            d.dismiss();
        });

        d.setContentView(root);
        d.getBehavior().setSkipCollapsed(true);
        d.setOnShowListener(x -> {
            View bs = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bs != null) bs.setBackgroundColor(Color.TRANSPARENT);
            d.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        });
        d.setOnDismissListener(x -> {
            sheetOpen = false;
            H.postDelayed(SignInAlerts::showNext, 400);
        });
        d.show();
    }

    private static void revoke(Activity a, BottomSheetDialog d, FrameLayout btn, TextView hint, ArrayDeque<String> sessions, LinearLayout root) {
        TextView label = (TextView) btn.getChildAt(0);
        ProgressBar pb = (ProgressBar) btn.getChildAt(1);
        label.setEnabled(false);
        String text = L.t("Це не я — завершити сеанс");
        label.setText("");
        pb.setVisibility(View.VISIBLE);
        EdgeClient.action(EdgeClient.FN_AUTH, "revoke-session", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                sessions.poll();
                if (!sessions.isEmpty()) { revoke(a, d, btn, hint, sessions, root); return; } // решта сеансів цього пристрою
                if (a.isFinishing() || a.isDestroyed()) return;
                pb.setVisibility(View.GONE);
                btn.setVisibility(View.GONE);
                hint.setText(L.t("Сеанс завершено. Радимо увімкнути хмарний пароль."));
                // замість «Це я» — перехід до налаштувань безпеки
                View last = root.getChildAt(root.getChildCount() - 1);
                if (last instanceof FrameLayout) {
                    TextView t = (TextView) ((FrameLayout) last).getChildAt(0);
                    t.setText(L.t("Відкрити «Безпека»"));
                    t.setOnClickListener(v -> {
                        d.dismiss();
                        a.startActivity(new Intent(a, SettingsActivity.class)
                                .putExtra("lu_open_page", "security").putExtra("lu_only_page", true));
                    });
                }
            }

            @Override public void onError(int status, @NonNull String error) {
                if (status == 404) { onSuccess(new JsonObject()); return; } // той сеанс уже завершено
                if (a.isFinishing() || a.isDestroyed()) return;
                pb.setVisibility(View.GONE);
                label.setText(text);
                label.setEnabled(true);
                hint.setText(L.t("Не вдалося завершити сеанс — спробуйте в «Активні сеанси»."));
            }
        }, "sessionId", sessions.peek());
    }

    private static FrameLayout button(Activity a, String text, boolean danger) {
        FrameLayout f = new FrameLayout(a);
        TextView t = new TextView(a);
        t.setText(text);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(15.5f);
        t.setTypeface(LuFont.bold());
        t.setTextColor(danger ? 0xFFFF5F57 : Color.WHITE);
        t.setBackgroundResource(danger ? R.drawable.lu_btn_danger_glass : R.drawable.lu_btn_cta);
        f.addView(t, new FrameLayout.LayoutParams(-1, -1));
        ProgressBar pb = new ProgressBar(a);
        pb.setIndeterminateTintList(ColorStateList.valueOf(danger ? 0xFFFF5F57 : Color.WHITE));
        pb.setVisibility(View.GONE);
        f.addView(pb, new FrameLayout.LayoutParams(dp(a, 26), dp(a, 26), Gravity.CENTER));
        return f;
    }

    private static boolean isPhone(String device) {
        String d = device.toLowerCase(Locale.ROOT);
        return d.contains("android") || d.contains("iphone") || d.contains("ios");
    }

    private static String method(String kind) {
        if ("qr".equals(kind)) return L.t("Вхід за QR-кодом");
        if ("register".equals(kind)) return L.t("Реєстрація");
        return L.t("Вхід");
    }

    private static String formatTime(Context c, String iso) {
        try {
            // Postgres віддає «+00:00», JS — «Z»: OffsetDateTime розбирає обидва
            long t = OffsetDateTime.parse(iso).toInstant().toEpochMilli();
            return DateUtils.formatDateTime(c, t, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH);
        } catch (Throwable e) {
            return "";
        }
    }
}
