package com.linkup.linkupmobile.ui.main;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.utils.LetterAvatar;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.ContentFormat;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.data.repository.SettingsRepository;
import com.linkup.linkupmobile.ui.custom.Skeleton;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.Perf;
import com.linkup.linkupmobile.utils.SafeArea;
import com.linkup.linkupmobile.utils.Waiting;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Панелі плиток головного екрана:
 *  • "Онлайн" — хто зараз у мережі + налаштування видимості мого онлайну (user-profile/set-privacy);
 *  • "Непрочитані" — історія повідомлень: непрочитані (з messages/sync) і стрічка останніх повідомлень усіх чатів.
 * Шторки в стилі вікна створення: світіння, градієнтні плитки, сегментні перемикачі, пружні анімації, свайп униз.
 */
final class TilePanels {

    interface Host {
        void openChat(Chat chat);
        List<Chat> chats();
        Map<String, Boolean> presence();
        String myName();
        String myAvatar();
        /** Щось змінилось (прочитали все) — оновити список чатів. */
        void refresh();
    }

    private static final Interpolator SPRING = Motion.POP;
    private static final Interpolator SOFT = new PathInterpolator(0.25f, 1.1f, 0.35f, 1f);
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final int GREEN = 0xFF2ECC71;
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final Activity a;
    private final ChatRepository repo;
    private final Host host;
    private final float d;
    private final int accent, accentEnd;
    private final Handler ui = new Handler(Looper.getMainLooper());

    TilePanels(Activity a, ChatRepository repo, Host host) {
        this.a = a;
        this.repo = repo;
        this.host = host;
        this.d = a.getResources().getDisplayMetrics().density;
        this.accent = LuTheme.accent(a);
        this.accentEnd = LuTheme.accentEnd(a);
    }

    private int dp(float v) { return Math.round(v * d); }

    private int col(int r) { return a.getColor(r); }

    // Каркас шторки

    private FrameLayout root;
    private FrameLayout sheet;
    private View dim;
    private OnBackPressedCallback backCb;
    private boolean closing;

    /** Порожня шторка з шапкою; повертає контейнер для вмісту. */
    private LinearLayout open(int icon, int tileFrom, int tileTo, String title, String subtitle, TextView[] subOut) {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        closing = false;
        root = new FrameLayout(a);
        root.setClickable(true);
        dim = new View(a);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        dim.setOnClickListener(v -> close(null));
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        Glass.backdrop(dim, 0.42f); // під шторкою — розмитий екран

        WindowInsetsCompat wi = ViewCompat.getRootWindowInsets(decor);
        int nav = SafeArea.of(wi).bottom;

        sheet = new FrameLayout(a);
        GradientDrawable sbg = new GradientDrawable();
        float r = dp(32);
        sbg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sbg.setColor(col(R.color.lu_bg_solid));
        sheet.setBackground(Glass.frost(a, sbg));
        sheet.setElevation(dp(24));
        sheet.setClipToOutline(true);
        sheet.setClickable(true);
        int h = Math.round(decor.getHeight() * 0.84f);
        root.addView(sheet, new FrameLayout.LayoutParams(-1, h, Gravity.BOTTOM));

        View glow = new View(a);
        glow.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{ColorUtils.setAlphaComponent(tileTo, 0x30), ColorUtils.setAlphaComponent(tileFrom, 0x10), Color.TRANSPARENT}));
        sheet.addView(glow, new FrameLayout.LayoutParams(-1, dp(280)));
        View orb = new View(a);
        GradientDrawable og = new GradientDrawable();
        og.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        og.setGradientRadius(dp(160));
        og.setColors(new int[]{ColorUtils.setAlphaComponent(tileFrom, 0x40), Color.TRANSPARENT});
        orb.setBackground(og);
        FrameLayout.LayoutParams ol = new FrameLayout.LayoutParams(dp(320), dp(320), Gravity.END | Gravity.TOP);
        ol.topMargin = -dp(150);
        ol.rightMargin = -dp(120);
        sheet.addView(orb, ol);

        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, 0, 0, nav);
        sheet.addView(body, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout top = new LinearLayout(a);
        top.setOrientation(LinearLayout.VERTICAL);
        View grab = new View(a);
        grab.setBackground(round(col(R.color.lu_k_1f), dp(3)));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(40), dp(5));
        gl.gravity = Gravity.CENTER_HORIZONTAL;
        gl.topMargin = dp(10);
        top.addView(grab, gl);

        LinearLayout hdr = new LinearLayout(a);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(dp(20), dp(12), dp(14), dp(8));
        hdr.addView(tile(icon, tileFrom, tileTo, 46, 15, 23), new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout tt = new LinearLayout(a);
        tt.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(title, 20, R.color.lu_text_primary, false);
        t.setTypeface(LuFont.extrabold());
        tt.addView(t);
        TextView st = text(subtitle, 12.5f, R.color.lu_text_secondary, false);
        tt.addView(st);
        if (subOut != null) subOut[0] = st;
        LinearLayout.LayoutParams ttl = new LinearLayout.LayoutParams(0, -2, 1f);
        ttl.setMarginStart(dp(14));
        hdr.addView(tt, ttl);
        ImageView close = new ImageView(a);
        close.setImageResource(R.drawable.lu_ic_close_dark);
        close.setColorFilter(col(R.color.lu_text_secondary));
        close.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable cb = new GradientDrawable();
        cb.setShape(GradientDrawable.OVAL);
        cb.setColor(col(R.color.lu_k_0a));
        close.setBackground(new RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, 0x30)), cb, null));
        close.setOnClickListener(v -> close(null));
        hdr.addView(close, new LinearLayout.LayoutParams(dp(38), dp(38)));
        top.addView(hdr);
        body.addView(top);
        dragToClose(top);

        decor.addView(root, new FrameLayout.LayoutParams(-1, -1));
        backCb = new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { close(null); }
        };
        if (a instanceof ComponentActivity) ((ComponentActivity) a).getOnBackPressedDispatcher().addCallback(backCb);

        dim.animate().alpha(0.42f).setDuration(Motion.NORMAL).start();
        sheet.setTranslationY(h);
        sheet.animate().translationY(0f).setDuration(Perf.isLowEnd(a) ? 320 : 480).setInterpolator(SOFT).start();
        View tileV = hdr.getChildAt(0);
        tileV.setScaleX(0.3f);
        tileV.setScaleY(0.3f);
        tileV.setRotation(-30f);
        tileV.animate().scaleX(1f).scaleY(1f).rotation(0f).setStartDelay(140).setDuration(520).setInterpolator(SPRING).start();
        return body;
    }

    /** Свайп униз за шапку закриває шторку. */
    @SuppressLint("ClickableViewAccessibility")
    private void dragToClose(View handle) {
        final float[] start = new float[1];
        handle.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    start[0] = e.getRawY();
                    sheet.animate().cancel();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dy = Math.max(0, e.getRawY() - start[0]);
                    sheet.setTranslationY(dy);
                    dim.setAlpha(0.42f * (1f - Math.min(1f, dy / sheet.getHeight())));
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (sheet.getTranslationY() > sheet.getHeight() * 0.22f) close(null);
                    else {
                        sheet.animate().translationY(0f).setDuration(Motion.SLOW).setInterpolator(SOFT).start();
                        dim.animate().alpha(0.42f).setDuration(Motion.NORMAL).start();
                    }
                    return true;
            }
            return false;
        });
    }

    private void close(Runnable after) {
        if (root == null || closing) return;
        closing = true;
        if (backCb != null) { backCb.remove(); backCb = null; }
        FrameLayout r = root;
        dim.animate().alpha(0f).setDuration(Motion.NORMAL).start();
        sheet.animate().translationY(sheet.getHeight() + dp(40)).setDuration(Motion.SLOW).setInterpolator(EASE)
                .withEndAction(() -> {
                    ViewGroup p = (ViewGroup) r.getParent();
                    if (p != null) p.removeView(r);
                    if (root == r) root = null;
                    if (after != null) after.run();
                }).start();
    }

    boolean isOpen() { return root != null && !closing; }

    // ОНЛАЙН

    private static final String[] VIS_KEYS = {"everybody", "contacts", "nobody"};
    private String visibility = "everybody";
    private TextView visDesc, myStatus;
    private View myDot;
    private Segmented visSeg;

    void showOnline() {
        if (root != null) return;
        TextView[] sub = new TextView[1];
        LinearLayout body = open(R.drawable.lu_ic_eye, 0xFF5BE49B, GREEN, L.t("Онлайн"), L.t("Хто зараз у мережі"), sub);

        ScrollView sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(20), dp(6), dp(20), dp(24));
        sv.addView(c, new ScrollView.LayoutParams(-1, -2));
        body.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        // ── моя видимість ──
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(glass(dp(24)));
        card.setElevation(dp(2));

        LinearLayout me = new LinearLayout(a);
        me.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout av = new FrameLayout(a);
        av.addView(avatarView(host.myName(), host.myAvatar(), 48), new FrameLayout.LayoutParams(dp(48), dp(48)));
        myDot = new View(a);
        GradientDrawable dg = new GradientDrawable();
        dg.setShape(GradientDrawable.OVAL);
        dg.setColor(GREEN);
        dg.setStroke(dp(2.5f), col(R.color.lu_g_fa));
        myDot.setBackground(dg);
        av.addView(myDot, new FrameLayout.LayoutParams(dp(15), dp(15), Gravity.END | Gravity.BOTTOM));
        me.addView(av, new LinearLayout.LayoutParams(dp(50), dp(50)));
        LinearLayout mt = new LinearLayout(a);
        mt.setOrientation(LinearLayout.VERTICAL);
        mt.addView(text(L.t("Ваш онлайн"), 15.5f, R.color.lu_text_primary, true));
        myStatus = text(L.t("Завантаження…"), 12.5f, R.color.lu_text_secondary, false);
        myStatus.setPadding(0, dp(2), 0, 0);
        mt.addView(myStatus);
        LinearLayout.LayoutParams mtl = new LinearLayout.LayoutParams(0, -2, 1f);
        mtl.setMarginStart(dp(13));
        me.addView(mt, mtl);
        card.addView(me);

        TextView cap = caption(L.t("Хто бачить, що ви в мережі"));
        cap.setPadding(dp(4), dp(18), dp(4), dp(10));
        card.addView(cap);
        visSeg = new Segmented(new String[]{L.t("Усі"), L.t("Контакти"), L.t("Ніхто")}, this::onVisibilityPicked);
        card.addView(visSeg.view, new LinearLayout.LayoutParams(-1, dp(44)));
        visDesc = text("", 12.5f, R.color.lu_text_secondary, false);
        visDesc.setPadding(dp(4), dp(12), dp(4), 0);
        card.addView(visDesc);
        c.addView(card);
        applyVisibility("everybody", false);
        visSeg.setEnabled(false);

        SettingsRepository.cachedProfile("security-status", r -> {
            if (root == null) return;
            String v = EdgeClient.str(r, "lastSeenPrivacy");
            visSeg.setEnabled(true);
            applyVisibility(v != null ? v : "everybody", true);
        }, err -> {
            if (root == null) return;
            visSeg.setEnabled(true);
            myStatus.setText(err);
        });

        // ── хто онлайн ──
        Map<String, Boolean> pr = host.presence();
        List<Chat> on = new ArrayList<>(), off = new ArrayList<>();
        for (Chat ch : host.chats()) {
            if (!"private".equals(ch.getType()) || ch.getPartnerId() == null) continue;
            (Boolean.TRUE.equals(pr.get(ch.getPartnerId())) ? on : off).add(ch);
        }
        sub[0].setText(on.isEmpty() ? L.t("Зараз нікого немає в мережі") : L.t("У мережі") + ": " + on.size());

        LinearLayout onHead = new LinearLayout(a);
        onHead.setGravity(Gravity.CENTER_VERTICAL);
        onHead.setPadding(dp(4), dp(24), dp(4), dp(8));
        View pulse = new View(a);
        GradientDrawable pg = new GradientDrawable();
        pg.setShape(GradientDrawable.OVAL);
        pg.setColor(GREEN);
        pulse.setBackground(pg);
        onHead.addView(pulse, new LinearLayout.LayoutParams(dp(8), dp(8)));
        TextView oc = caption(L.t("Зараз у мережі") + " · " + on.size());
        oc.setPadding(dp(8), 0, 0, 0);
        onHead.addView(oc);
        c.addView(onHead);
        ObjectAnimator pa = ObjectAnimator.ofFloat(pulse, View.ALPHA, 1f, 0.35f);
        pa.setDuration(900);
        pa.setRepeatCount(ValueAnimator.INFINITE);
        pa.setRepeatMode(ValueAnimator.REVERSE);
        pa.start();

        if (on.isEmpty()) {
            TextView e = text(L.t("Тут з'являться ті, хто зараз у мережі"), 13, R.color.lu_text_muted, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(dp(16), dp(18), dp(16), dp(18));
            e.setBackground(round(col(R.color.lu_k_0a), dp(18)));
            c.addView(e, new LinearLayout.LayoutParams(-1, -2));
        } else {
            LinearLayout list = listCard();
            for (Chat ch : on) list.addView(personRow(ch, true));
            c.addView(list);
            cascade(list, 200);
        }

        if (!off.isEmpty()) {
            TextView fc = caption(L.t("Не в мережі"));
            fc.setPadding(dp(4), dp(22), dp(4), dp(8));
            c.addView(fc);
            LinearLayout list = listCard();
            for (int i = 0; i < Math.min(30, off.size()); i++) list.addView(personRow(off.get(i), false));
            c.addView(list);
        }
    }

    private void onVisibilityPicked(int i) {
        String prev = visibility;
        String want = VIS_KEYS[i];
        if (want.equals(prev)) return;
        applyVisibility(want, true);
        SettingsRepository.profile("set-privacy", r -> {
            if (root == null) return;
            myStatus.setText(statusText(want) + "  ·  " + L.t("Збережено") + " ✓");
            myStatus.setTextColor(GREEN);
            ui.postDelayed(() -> { if (root != null && visibility.equals(want)) applyVisibility(want, false); }, 1800);
        }, err -> {
            if (root == null) return;
            applyVisibility(prev, true);
            shake(visSeg.view);
            myStatus.setText(err);
            myStatus.setTextColor(0xFFFF6B6B);
        }, "lastSeen", want);
    }

    private void applyVisibility(String key, boolean animate) {
        visibility = key;
        int idx = 0;
        for (int i = 0; i < VIS_KEYS.length; i++) if (VIS_KEYS[i].equals(key)) idx = i;
        visSeg.select(idx, animate);
        String desc;
        switch (key) {
            case "contacts": desc = L.t("Ваш онлайн бачать лише люди, з якими у вас є особисті чати."); break;
            case "nobody": desc = L.t("Ніхто не бачить, що ви в мережі. Взаємно — ви теж не бачитимете чужий онлайн."); break;
            default: desc = L.t("Усі користувачі LinkUp бачать, коли ви в мережі.");
        }
        visDesc.setText(desc);
        myStatus.setText(statusText(key));
        myStatus.setTextColor(col(R.color.lu_text_secondary));
        boolean hidden = "nobody".equals(key);
        ((GradientDrawable) myDot.getBackground()).setColor(hidden ? col(R.color.lu_text_muted) : GREEN);
        if (animate) {
            myDot.setScaleX(0.4f);
            myDot.setScaleY(0.4f);
            myDot.animate().scaleX(1f).scaleY(1f).setDuration(Motion.SLOW).setInterpolator(SPRING).start();
            visDesc.setAlpha(0f);
            visDesc.setTranslationY(dp(6));
            visDesc.animate().alpha(1f).translationY(0f).setDuration(Motion.NORMAL).setInterpolator(EASE).start();
        }
    }

    private static String statusText(String key) {
        switch (key) {
            case "contacts": return L.t("Видно лише контактам");
            case "nobody": return L.t("Ви невидимка");
            default: return L.t("Видно всім");
        }
    }

    private View personRow(Chat ch, boolean online) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(9), dp(14), dp(9));
        row.setBackground(ripple(dp(18), Color.TRANSPARENT));
        FrameLayout av = new FrameLayout(a);
        av.addView(avatarView(ch.getName(), ch.getAvatarUrl(), 44), new FrameLayout.LayoutParams(dp(44), dp(44)));
        if (online) {
            View dot = new View(a);
            GradientDrawable dg = new GradientDrawable();
            dg.setShape(GradientDrawable.OVAL);
            dg.setColor(GREEN);
            dg.setStroke(dp(2.5f), col(R.color.lu_g_fa));
            dot.setBackground(dg);
            av.addView(dot, new FrameLayout.LayoutParams(dp(14), dp(14), Gravity.END | Gravity.BOTTOM));
        } else {
            av.setAlpha(0.75f);
        }
        row.addView(av, new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        TextView n = text(ch.getName(), 15, R.color.lu_text_primary, true);
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(n);
        TextView s = text(online ? L.t("у мережі") : L.t("не в мережі"), 12.5f, R.color.lu_text_secondary, false);
        if (online) s.setTextColor(GREEN);
        t.addView(s);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(12));
        row.addView(t, tl);
        ImageView go = new ImageView(a);
        go.setImageResource(R.drawable.lu_ic_chat_bubble);
        go.setColorFilter(online ? accent : col(R.color.lu_text_muted));
        go.setPadding(dp(8), dp(8), dp(8), dp(8));
        go.setBackground(round(online ? ColorUtils.setAlphaComponent(accent, 0x1A) : Color.TRANSPARENT, dp(14)));
        row.addView(go, new LinearLayout.LayoutParams(dp(36), dp(36)));
        press(row);
        row.setOnClickListener(v -> close(() -> host.openChat(ch)));
        return row;
    }

    // ІСТОРІЯ ПОВІДОМЛЕНЬ

    private LinearLayout histBox;
    private TextView histSub;
    private View readAllBtn;
    private Segmented histSeg;
    private JsonArray unread;
    private int histTab;

    void showHistory() {
        if (root != null) return;
        TextView[] sub = new TextView[1];
        LinearLayout body = open(R.drawable.lu_ic_inbox, accentEnd, accent, L.t("Історія повідомлень"), L.t("Завантаження…"), sub);
        histSub = sub[0];
        unread = null;

        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(20), dp(4), dp(20), dp(6));
        histSeg = new Segmented(new String[]{L.t("Непрочитані"), L.t("Усі чати")}, i -> { histTab = i; renderHistory(true); });
        bar.addView(histSeg.view, new LinearLayout.LayoutParams(0, dp(42), 1f));
        body.addView(bar);

        ScrollView sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        histBox = new LinearLayout(a);
        histBox.setOrientation(LinearLayout.VERTICAL);
        histBox.setPadding(dp(16), dp(8), dp(16), dp(24));
        sv.addView(histBox, new ScrollView.LayoutParams(-1, -2));
        body.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        int unreadChats = 0;
        for (Chat ch : host.chats()) if (ch.getUnreadCount() > 0) unreadChats++;
        histTab = unreadChats > 0 ? 0 : 1;
        histSeg.select(histTab, false);
        renderHistory(false);
        loadUnread();
    }

    private void loadUnread() {
        repo.cachedUnread(new ChatRepository.JsonArrayCallback() {
            @Override public void onResult(JsonArray messages) {
                if (root == null || histBox == null || unread != null) return;
                unread = messages;
                if (histTab == 0) renderHistory(false);
                updateHistSub();
            }
            @Override public void onError(String message) { }
        });
        repo.unreadMessages(new ChatRepository.JsonArrayCallback() {
            @Override
            public void onResult(JsonArray messages) {
                if (root == null || histBox == null) return;
                unread = messages;
                if (histTab == 0) renderHistory(true);
                updateHistSub();
            }

            @Override
            public void onError(String message) {
                if (root == null || histBox == null) return;
                unread = new JsonArray();
                if (histTab == 0) renderHistory(true);
                updateHistSub();
            }
        });
        updateHistSub();
    }

    private void updateHistSub() {
        int n = 0;
        for (Chat ch : host.chats()) n += ch.getUnreadCount();
        if (unread != null) n = Math.max(n, unread.size());
        histSub.setText(n == 0 ? L.t("Все прочитано") : L.t("Непрочитаних") + ": " + n);
    }

    private void renderHistory(boolean animate) {
        histBox.removeAllViews();
        if (histTab == 0) renderUnread();
        else renderTimeline();
        if (animate) cascade(histBox, 0);
    }

    /** Непрочитані: картки по чатах, у кожній — останні повідомлення. */
    private void renderUnread() {
        if (unread == null) {
            histBox.addView(Skeleton.cards(a, 150, 170, 130));
            return;
        }
        Map<String, Chat> byId = new HashMap<>();
        for (Chat ch : host.chats()) byId.put(ch.getId(), ch);
        LinkedHashMap<String, List<JsonObject>> groups = new LinkedHashMap<>();
        for (int i = unread.size() - 1; i >= 0; i--) { // новіші — першими
            JsonElement e = unread.get(i);
            if (!e.isJsonObject()) continue;
            JsonObject m = e.getAsJsonObject();
            String cid = EdgeClient.str(m, "chat_id");
            if (cid == null || !byId.containsKey(cid)) continue;
            List<JsonObject> g = groups.get(cid);
            if (g == null) groups.put(cid, g = new ArrayList<>());
            g.add(m);
        }
        if (groups.isEmpty()) {
            histBox.addView(emptyState(R.drawable.lu_ic_check, L.t("Все прочитано"), L.t("Нових повідомлень немає — можна видихнути")));
            return;
        }
        // "Прочитати все"
        LinearLayout ra = new LinearLayout(a);
        ra.setGravity(Gravity.CENTER);
        ra.setPadding(dp(14), dp(10), dp(14), dp(10));
        ra.setBackground(ripple(dp(16), ColorUtils.setAlphaComponent(accent, 0x16)));
        ImageView ri = new ImageView(a);
        ri.setImageResource(R.drawable.lu_ic_check);
        ri.setColorFilter(accent);
        ra.addView(ri, new LinearLayout.LayoutParams(dp(16), dp(16)));
        TextView rt = text(L.t("Позначити все прочитаним"), 13.5f, R.color.lu_text_primary, true);
        rt.setTextColor(accent);
        rt.setPadding(dp(8), 0, 0, 0);
        ra.addView(rt);
        press(ra);
        readAllBtn = ra;
        ra.setOnClickListener(v -> readAll(new ArrayList<>(groups.keySet())));
        LinearLayout.LayoutParams ral = new LinearLayout.LayoutParams(-1, -2);
        ral.bottomMargin = dp(12);
        histBox.addView(ra, ral);

        for (Map.Entry<String, List<JsonObject>> en : groups.entrySet()) {
            Chat ch = byId.get(en.getKey());
            List<JsonObject> msgs = en.getValue();
            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.setBackground(ripple(dp(22), col(R.color.lu_g_fa)));
            card.setElevation(dp(1.5f));

            LinearLayout head = new LinearLayout(a);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(avatarView(ch.getName(), ch.getAvatarUrl(), 40), new LinearLayout.LayoutParams(dp(40), dp(40)));
            LinearLayout ht = new LinearLayout(a);
            ht.setOrientation(LinearLayout.VERTICAL);
            TextView hn = text(ch.getName(), 15, R.color.lu_text_primary, true);
            hn.setSingleLine(true);
            hn.setEllipsize(TextUtils.TruncateAt.END);
            ht.addView(hn);
            ht.addView(text(typeLabel(ch), 12, R.color.lu_text_muted, false));
            LinearLayout.LayoutParams htl = new LinearLayout.LayoutParams(0, -2, 1f);
            htl.setMarginStart(dp(11));
            htl.setMarginEnd(dp(8));
            head.addView(ht, htl);
            TextView badge = text(String.valueOf(Math.max(msgs.size(), ch.getUnreadCount())), 12, R.color.lu_g_ff, true);
            badge.setTextColor(Color.WHITE);
            badge.setGravity(Gravity.CENTER);
            badge.setMinWidth(dp(24));
            badge.setPadding(dp(7), dp(3), dp(7), dp(4));
            badge.setBackground(gradient(dp(12)));
            head.addView(badge);
            card.addView(head);

            boolean multi = !"private".equals(ch.getType());
            int show = Math.min(3, msgs.size());
            for (int i = show - 1; i >= 0; i--) { // у картці — у хронологічному порядку
                JsonObject m = msgs.get(i);
                LinearLayout b = new LinearLayout(a);
                b.setOrientation(LinearLayout.VERTICAL);
                b.setPadding(dp(12), dp(8), dp(12), dp(8));
                b.setBackground(round(col(R.color.lu_k_0a), dp(14)));
                if (multi) {
                    String sn = EdgeClient.str(m, "sender_name");
                    TextView s = text(sn != null ? sn : L.t("Користувач"), 12, R.color.lu_text_primary, true);
                    s.setTextColor(accent);
                    b.addView(s);
                }
                String pv = ContentFormat.previewText(EdgeClient.str(m, "content"));
                TextView mt = text(pv != null ? pv : "", 14, R.color.lu_text_primary, false);
                mt.setMaxLines(3);
                mt.setEllipsize(TextUtils.TruncateAt.END);
                b.addView(mt);
                TextView tm = text(when(EdgeClient.str(m, "created_at")), 11, R.color.lu_text_muted, false);
                tm.setGravity(Gravity.END);
                b.addView(tm, new LinearLayout.LayoutParams(-1, -2));
                LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
                bl.topMargin = dp(8);
                card.addView(b, bl);
            }
            if (msgs.size() > show) {
                TextView more = text("+ " + (msgs.size() - show) + " " + L.t("ще"), 12.5f, R.color.lu_text_secondary, true);
                more.setPadding(dp(4), dp(8), 0, 0);
                card.addView(more);
            }
            press(card);
            card.setOnClickListener(v -> close(() -> host.openChat(ch)));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
            cl.bottomMargin = dp(12);
            histBox.addView(card, cl);
        }
    }

    // ЧЕКАЮТЬ НА ТЕБЕ

    /** Що панелі «Чекають на тебе» потрібно від головного екрана. */
    interface WaitingActions {
        Chat chat(String chatId);
        /** Людина прибрала рядок («Готово»), не відповідаючи. */
        void dismiss(Waiting.Item item);
    }

    private LinearLayout waitBox;
    private TextView waitSub;

    /** Шторка «Чекають на тебе»: питання, прохання, дедлайни й згадки, на які я ще не відповів. */
    void showWaiting(List<Waiting.Item> items, WaitingActions act) {
        if (root != null) return;
        TextView[] sub = new TextView[1];
        LinearLayout body = open(R.drawable.lu_ic_hourglass, col(R.color.lu_tile_mint_ink), accent,
                L.t("Чекають на тебе"), "", sub);
        waitSub = sub[0];
        ScrollView sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        waitBox = new LinearLayout(a);
        waitBox.setOrientation(LinearLayout.VERTICAL);
        waitBox.setPadding(dp(16), dp(8), dp(16), dp(24));
        sv.addView(waitBox, new ScrollView.LayoutParams(-1, -2));
        body.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        List<Waiting.Item> list = new ArrayList<>(items);
        renderWaiting(list, act);
        cascade(waitBox, 120);
    }

    private void renderWaiting(List<Waiting.Item> list, WaitingActions act) {
        waitBox.removeAllViews();
        updateWaitSub(list.size());
        if (list.isEmpty()) {
            waitBox.addView(emptyState(R.drawable.lu_ic_check, L.t("Ніхто не чекає"),
                    L.t("На всі питання й прохання ти вже відповів")));
            return;
        }
        TextView hint = text(L.t("Рядок зникне, щойно ти відпишеш у чаті"), 12.5f, R.color.lu_text_muted, false);
        hint.setPadding(dp(4), 0, dp(4), dp(10));
        waitBox.addView(hint);
        for (Waiting.Item it : list) {
            Chat ch = act.chat(it.chatId);
            if (ch == null) continue;
            View card = waitingCard(ch, it, () -> {
                act.dismiss(it);
                list.remove(it);
                updateWaitSub(list.size());
                if (list.isEmpty()) ui.postDelayed(() -> { if (root != null && waitBox != null) { renderWaiting(list, act); cascade(waitBox, 0); } }, 280);
            });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
            cl.bottomMargin = dp(12);
            waitBox.addView(card, cl);
        }
    }

    private void updateWaitSub(int n) {
        if (waitSub == null) return;
        waitSub.setText(n == 0 ? L.t("Усе з відповіддю") : L.t("Чатів, де чекають відповіді") + ": " + n);
    }

    private View waitingCard(Chat ch, Waiting.Item it, Runnable onDone) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(10));
        card.setBackground(ripple(dp(22), col(R.color.lu_g_fa)));
        card.setElevation(dp(1.5f));

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(avatarView(ch.getName(), ch.getAvatarUrl(), 40), new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout ht = new LinearLayout(a);
        ht.setOrientation(LinearLayout.VERTICAL);
        TextView hn = text(ch.getName(), 15, R.color.lu_text_primary, true);
        hn.setSingleLine(true);
        hn.setEllipsize(TextUtils.TruncateAt.END);
        ht.addView(hn);
        LinearLayout chips = new LinearLayout(a);
        chips.setPadding(0, dp(4), 0, 0);
        for (Waiting.Kind k : it.kinds) {
            TextView chip = text(kindLabel(k), 11, R.color.lu_text_primary, true);
            int c = k == Waiting.Kind.DEADLINE ? 0xFFE17055 : accent;
            chip.setTextColor(c);
            chip.setPadding(dp(7), dp(3), dp(7), dp(4));
            chip.setBackground(round(ColorUtils.setAlphaComponent(c, 0x22), dp(10)));
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-2, -2);
            kl.setMarginEnd(dp(5));
            chips.addView(chip, kl);
        }
        ht.addView(chips);
        LinearLayout.LayoutParams htl = new LinearLayout.LayoutParams(0, -2, 1f);
        htl.setMarginStart(dp(11));
        htl.setMarginEnd(dp(8));
        head.addView(ht, htl);
        TextView time = text(when(it.msg.at.toString()), 11.5f, R.color.lu_text_muted, false);
        head.addView(time);
        card.addView(head);

        LinearLayout b = new LinearLayout(a);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setBackground(round(col(R.color.lu_k_0a), dp(14)));
        if (it.group && it.msg.senderName != null) {
            TextView s = text(it.msg.senderName, 12, R.color.lu_text_primary, true);
            s.setTextColor(accent);
            b.addView(s);
        }
        TextView mt = text(it.msg.text, 14, R.color.lu_text_primary, false);
        mt.setMaxLines(3);
        mt.setEllipsize(TextUtils.TruncateAt.END);
        b.addView(mt);
        if (it.count > 1) {
            TextView more = text("+ " + (it.count - 1) + " " + L.t("ще чекають"), 11.5f, R.color.lu_text_secondary, false);
            more.setPadding(0, dp(5), 0, 0);
            b.addView(more);
        }
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = dp(9);
        card.addView(b, bl);

        // Дії: «Відповісти» (відкрити чат) і «Готово» (прибрати без відповіді)
        LinearLayout actions = new LinearLayout(a);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        actions.setPadding(0, dp(8), 0, 0);
        TextView doneBtn = text(L.t("Готово"), 13, R.color.lu_text_secondary, true);
        doneBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        doneBtn.setBackground(ripple(dp(16), col(R.color.lu_k_0a)));
        press(doneBtn);
        actions.addView(doneBtn);
        TextView replyBtn = text(L.t("Відповісти"), 13, R.color.lu_g_ff, true);
        replyBtn.setTextColor(Color.WHITE);
        replyBtn.setPadding(dp(16), dp(8), dp(16), dp(8));
        replyBtn.setBackground(gradient(dp(16)));
        press(replyBtn);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.setMarginStart(dp(8));
        actions.addView(replyBtn, rl);
        card.addView(actions);

        Runnable openIt = () -> close(() -> host.openChat(ch));
        replyBtn.setOnClickListener(v -> openIt.run());
        press(card);
        card.setOnClickListener(v -> openIt.run());
        doneBtn.setOnClickListener(v -> {
            doneBtn.setEnabled(false);
            card.animate().alpha(0f).translationX(dp(60)).setDuration(Motion.NORMAL).setInterpolator(EASE)
                    .withEndAction(() -> {
                        // Плавно стискаємо місце картки, щоб решта під'їхала, а не стрибнула
                        int h0 = card.getHeight();
                        ValueAnimator va = ValueAnimator.ofInt(h0, 0);
                        va.setDuration(Motion.NORMAL);
                        va.setInterpolator(EASE);
                        ViewGroup.LayoutParams lp = card.getLayoutParams();
                        va.addUpdateListener(an -> {
                            lp.height = (int) an.getAnimatedValue();
                            if (lp instanceof ViewGroup.MarginLayoutParams mlp) mlp.bottomMargin = Math.round(dp(12) * an.getAnimatedFraction() * -1 + dp(12));
                            card.setLayoutParams(lp);
                        });
                        va.addListener(new AnimatorListenerAdapter() {
                            @Override public void onAnimationEnd(Animator animation) {
                                if (card.getParent() instanceof ViewGroup g) g.removeView(card);
                            }
                        });
                        va.start();
                    }).start();
            onDone.run();
        });
        return card;
    }

    private static String kindLabel(Waiting.Kind k) {
        switch (k) {
            case DEADLINE: return L.t("⏰ Дедлайн");
            case MENTION: return L.t("@ Згадка");
            case REQUEST: return L.t("🙏 Прохання");
            default: return L.t("❓ Питання");
        }
    }

    private void readAll(List<String> chatIds) {
        for (String id : chatIds) repo.markMessagesAsRead(id, EdgeClient.getMyUserId());
        unread = new JsonArray();
        if (readAllBtn != null) {
            readAllBtn.animate().scaleX(0.9f).scaleY(0.9f).alpha(0f).setDuration(Motion.FAST).start();
        }
        for (int i = 0; i < histBox.getChildCount(); i++) {
            View v = histBox.getChildAt(i);
            v.animate().alpha(0f).translationX(dp(40)).setStartDelay(i * 40L).setDuration(Motion.NORMAL).setInterpolator(EASE).start();
        }
        ui.postDelayed(() -> {
            if (root == null || histBox == null) return;
            renderHistory(true);
            histSub.setText(L.t("Все прочитано"));
        }, 260 + histBox.getChildCount() * 40L);
        ui.postDelayed(host::refresh, 700);
    }

    /** Стрічка: останні повідомлення всіх чатів, згруповані за днями. */
    private void renderTimeline() {
        List<Chat> list = new ArrayList<>();
        for (Chat ch : host.chats()) if (ch.getTimestamp() != null && ch.getLastMessage() != null) list.add(ch);
        if (list.isEmpty()) {
            histBox.addView(emptyState(R.drawable.lu_ic_chat_bubble, L.t("Поки порожньо"), L.t("Тут з'являтимуться ваші розмови")));
            return;
        }
        Map<Chat, Long> t = new HashMap<>();
        for (Chat ch : list) t.put(ch, epoch(ch.getTimestamp()));
        Collections.sort(list, (x, y) -> Long.compare(t.get(y), t.get(x)));
        String lastDay = null;
        LinearLayout card = null;
        String me = EdgeClient.getMyUserId();
        for (Chat ch : list) {
            String day = dayLabel(ch.getTimestamp());
            if (!day.equals(lastDay)) {
                lastDay = day;
                TextView dc = caption(day);
                dc.setPadding(dp(8), histBox.getChildCount() == 0 ? dp(4) : dp(18), dp(8), dp(8));
                histBox.addView(dc);
                card = listCard();
                histBox.addView(card);
            }
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(14), dp(10));
            row.setBackground(ripple(dp(18), Color.TRANSPARENT));
            row.addView(avatarView(ch.getName(), "notes".equals(ch.getType()) ? null : ch.getAvatarUrl(), 44), new LinearLayout.LayoutParams(dp(44), dp(44)));
            LinearLayout tx = new LinearLayout(a);
            tx.setOrientation(LinearLayout.VERTICAL);
            LinearLayout top = new LinearLayout(a);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView n = text(ch.getName(), 14.5f, R.color.lu_text_primary, true);
            n.setSingleLine(true);
            n.setEllipsize(TextUtils.TruncateAt.END);
            top.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView tm = text(hm(ch.getTimestamp()), 11.5f, R.color.lu_text_muted, false);
            tm.setPadding(dp(8), 0, 0, 0);
            top.addView(tm);
            tx.addView(top);
            LinearLayout bot = new LinearLayout(a);
            bot.setGravity(Gravity.CENTER_VERTICAL);
            boolean mine = me != null && me.equals(ch.getLastSenderId());
            String pv = (mine ? L.t("Ви") + ": " : "") + ch.getLastMessage();
            TextView p = text(pv, 13, ch.getUnreadCount() > 0 ? R.color.lu_text_primary : R.color.lu_text_secondary, ch.getUnreadCount() > 0);
            p.setSingleLine(true);
            p.setEllipsize(TextUtils.TruncateAt.END);
            p.setPadding(0, dp(3), 0, 0);
            bot.addView(p, new LinearLayout.LayoutParams(0, -2, 1f));
            if (ch.getUnreadCount() > 0) {
                TextView b = text(String.valueOf(ch.getUnreadCount()), 11, R.color.lu_g_ff, true);
                b.setTextColor(Color.WHITE);
                b.setGravity(Gravity.CENTER);
                b.setMinWidth(dp(20));
                b.setPadding(dp(6), dp(2), dp(6), dp(3));
                b.setBackground(gradient(dp(10)));
                LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
                bl.setMarginStart(dp(8));
                bot.addView(b, bl);
            }
            tx.addView(bot);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.setMarginStart(dp(12));
            row.addView(tx, tl);
            press(row);
            row.setOnClickListener(v -> close(() -> host.openChat(ch)));
            card.addView(row);
        }
    }

    private static String typeLabel(Chat ch) {
        if ("group".equals(ch.getType())) return L.t("Група");
        if ("channel".equals(ch.getType())) return L.t("Канал");
        return L.t("Особистий чат");
    }

    // Сегментний перемикач

    private interface OnPick { void on(int i); }

    /** Сегменти з "повзунком", що перекочується під обраний пункт. */
    private final class Segmented {
        final FrameLayout view;
        final View thumb;
        final TextView[] items;
        final OnPick pick;
        int sel = -1;
        boolean enabled = true;

        Segmented(String[] labels, OnPick pick) {
            this.pick = pick;
            view = new FrameLayout(a);
            view.setBackground(round(col(R.color.lu_k_0a), dp(14)));
            view.setPadding(dp(4), dp(4), dp(4), dp(4));
            thumb = new View(a);
            GradientDrawable tg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{accent, accentEnd});
            tg.setCornerRadius(dp(11));
            thumb.setBackground(tg);
            thumb.setElevation(dp(3));
            view.addView(thumb, new FrameLayout.LayoutParams(0, -1));
            LinearLayout row = new LinearLayout(a);
            items = new TextView[labels.length];
            for (int i = 0; i < labels.length; i++) {
                TextView t = text(labels[i], 13.5f, R.color.lu_text_secondary, true);
                t.setGravity(Gravity.CENTER);
                final int idx = i;
                t.setOnClickListener(v -> {
                    if (!enabled || idx == sel) return;
                    select(idx, true);
                    pick.on(idx);
                });
                items[i] = t;
                row.addView(t, new LinearLayout.LayoutParams(0, -1, 1f));
            }
            row.setElevation(dp(4));
            view.addView(row, new FrameLayout.LayoutParams(-1, -1));
            view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (r - l != or - ol) place(false);
            });
        }

        void setEnabled(boolean on) {
            enabled = on;
            view.setAlpha(on ? 1f : 0.6f);
        }

        void select(int i, boolean animate) {
            sel = i;
            for (int k = 0; k < items.length; k++) items[k].setTextColor(k == i ? Color.WHITE : col(R.color.lu_text_secondary));
            place(animate);
        }

        private void place(boolean animate) {
            int inner = view.getWidth() - view.getPaddingLeft() - view.getPaddingRight();
            if (inner <= 0 || sel < 0) return;
            int w = inner / items.length;
            if (thumb.getLayoutParams().width != w) {
                thumb.getLayoutParams().width = w;
                thumb.requestLayout();
            }
            float x = sel * w;
            if (animate) {
                thumb.setScaleY(0.86f);
                thumb.animate().translationX(x).scaleY(1f).setDuration(Motion.SLOW).setInterpolator(SOFT).start();
            } else {
                thumb.setTranslationX(x);
            }
        }
    }

    // Дрібниці

    private LinearLayout listCard() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(4), dp(4), dp(4), dp(4));
        l.setBackground(glass(dp(22)));
        l.setElevation(dp(1.5f));
        return l;
    }

    private View emptyState(int icon, String title, String sub) {
        LinearLayout e = new LinearLayout(a);
        e.setOrientation(LinearLayout.VERTICAL);
        e.setGravity(Gravity.CENTER_HORIZONTAL);
        e.setPadding(dp(24), dp(48), dp(24), dp(24));
        View t = tile(icon, accentEnd, accent, 64, 22, 30);
        e.addView(t, new LinearLayout.LayoutParams(dp(64), dp(64)));
        TextView tt = text(title, 17, R.color.lu_text_primary, true);
        tt.setPadding(0, dp(16), 0, dp(4));
        e.addView(tt);
        TextView st = text(sub, 13, R.color.lu_text_secondary, false);
        st.setGravity(Gravity.CENTER);
        e.addView(st);
        t.setScaleX(0.4f);
        t.setScaleY(0.4f);
        t.animate().scaleX(1f).scaleY(1f).setStartDelay(120).setDuration(520).setInterpolator(SPRING).start();
        return e;
    }

    private void cascade(ViewGroup g, long base) {
        for (int i = 0; i < Math.min(12, g.getChildCount()); i++) {
            View c = g.getChildAt(i);
            c.setAlpha(0f);
            c.setTranslationY(dp(16));
            c.animate().alpha(1f).translationY(0f).translationX(0f).setStartDelay(base + i * 40L).setDuration(Motion.SLOW).setInterpolator(EASE).start();
        }
    }

    private View tile(int icon, int from, int to, int size, int radius, int iconSize) {
        FrameLayout tile = new FrameLayout(a);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{from, to});
        g.setCornerRadius(dp(radius));
        tile.setBackground(g);
        tile.setElevation(dp(5));
        ImageView ic = new ImageView(a);
        ic.setImageResource(icon);
        ic.setColorFilter(Color.WHITE);
        tile.addView(ic, new FrameLayout.LayoutParams(dp(iconSize), dp(iconSize), Gravity.CENTER));
        return tile;
    }

    private View avatarView(String name, String url, int size) {
        FrameLayout f = new FrameLayout(a);
        if (url != null && !url.isEmpty()) {
            ImageView iv = new ImageView(a);
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            Glide.with(iv).load(Img.avatar(url)).placeholder(LetterAvatar.of(name)).error(LetterAvatar.of(name)).transform(AvatarCrop.get()).into(iv);
        } else {
            String n = name != null ? name : "?";
            float[] hsv = new float[3];
            Color.colorToHSV(accent, hsv);
            hsv[0] = (hsv[0] + (Math.abs(n.hashCode()) % 5) * 36f) % 360f;
            int base = Color.HSVToColor(hsv);
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{ColorUtils.blendARGB(base, Color.WHITE, 0.25f), base});
            g.setShape(GradientDrawable.OVAL);
            f.setBackground(g);
            TextView l = text(initials(n), size * 0.36f, R.color.lu_g_ff, true);
            l.setTextColor(Color.WHITE);
            l.setGravity(Gravity.CENTER);
            f.addView(l, new FrameLayout.LayoutParams(-1, -1));
        }
        return f;
    }

    private static String initials(String name) {
        StringBuilder b = new StringBuilder();
        for (String s : name.trim().split("\\s+")) {
            if (s.isEmpty() || !Character.isLetterOrDigit(s.codePointAt(0))) continue;
            b.append(s.substring(0, s.offsetByCodePoints(0, 1)).toUpperCase());
            if (b.length() >= 2) break;
        }
        return b.length() == 0 ? "•" : b.toString();
    }

    private static long epoch(String iso) {
        try { return OffsetDateTime.parse(iso).toInstant().toEpochMilli(); } catch (Exception e) { return 0; }
    }

    private static ZonedDateTime local(String iso) {
        try { return OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()); } catch (Exception e) { return null; }
    }

    private static String hm(String iso) {
        ZonedDateTime z = local(iso);
        return z != null ? z.format(HM) : "";
    }

    private static String dayLabel(String iso) {
        ZonedDateTime z = local(iso);
        if (z == null) return L.t("Раніше");
        LocalDate day = z.toLocalDate(), today = LocalDate.now();
        if (day.equals(today)) return L.t("Сьогодні");
        if (day.equals(today.minusDays(1))) return L.t("Вчора");
        return z.format(DateTimeFormatter.ofPattern(day.getYear() == today.getYear() ? "d MMMM" : "d MMMM yyyy", L.locale()));
    }

    private static String when(String iso) {
        ZonedDateTime z = local(iso);
        if (z == null) return "";
        LocalDate day = z.toLocalDate(), today = LocalDate.now();
        if (day.equals(today)) return z.format(HM);
        if (day.equals(today.minusDays(1))) return L.t("Вчора") + ", " + z.format(HM);
        return z.format(DateTimeFormatter.ofPattern("d MMM, HH:mm", L.locale()));
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(col(color));
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(2), 1f);
        if (bold) t.setTypeface(LuFont.bold());
        return t;
    }

    private TextView caption(String s) {
        TextView t = text(s.toUpperCase(L.locale()), 11, R.color.lu_text_muted, true);
        t.setLetterSpacing(0.08f);
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(radius);
        g.setColor(color);
        return g;
    }

    private GradientDrawable gradient(int radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{accent, accentEnd});
        g.setCornerRadius(radius);
        return g;
    }

    private GradientDrawable glass(int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(radius);
        g.setColor(col(R.color.lu_g_fa));
        g.setStroke(Math.max(1, dp(1f)), col(R.color.lu_e_ff));
        return g;
    }

    private Drawable ripple(int radius, int fill) {
        return new RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, 0x22)),
                round(fill, radius), round(Color.WHITE, radius));
    }

    @SuppressLint("ClickableViewAccessibility")
    private void press(View v) {
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(SPRING).start();
                    break;
            }
            return false;
        });
    }

    private void shake(View v) {
        v.setTranslationX(0f);
        ObjectAnimator.ofFloat(v, View.TRANSLATION_X, 0, -dp(9), dp(9), -dp(6), dp(6), -dp(3), 0).setDuration(Motion.SLOW).start();
    }
}
