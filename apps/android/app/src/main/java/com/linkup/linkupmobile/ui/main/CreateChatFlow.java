package com.linkup.linkupmobile.ui.main;

import android.animation.LayoutTransition;
import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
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
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.CloudinaryUploader;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.model.User;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.ui.custom.LuSwitch;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LocalCache;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Perf;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Кнопка ✎ на головній: меню "Новий чат / Нова група / Новий канал", що виростає з самої кнопки,
 * і шторка створення групи чи каналу у два кроки (оформлення → учасники/підписники).
 * Візуально — мобільна версія десктопного вікна створення (create_chat.css): скляна картка,
 * градієнтні плитки-іконки, аватар з ініціалами, капсули полів зі станами, акцентні чипи.
 */
final class CreateChatFlow {

    interface UriCallback { void on(Uri uri); }

    interface Host {
        void newChat();
        void pickImage(UriCallback cb);
        List<Chat> contacts();
        String myEmail();
        void onCreated(Chat chat);
    }

    private static final Interpolator SPRING = com.linkup.linkupmobile.utils.Motion.POP;
    private static final Interpolator SOFT = new PathInterpolator(0.25f, 1.1f, 0.35f, 1f);
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final String HANDLE_RE = "^[a-z][a-z0-9_]{3,31}$";
    private static final int C_VALID = 0xFF2ECC71, C_INVALID = 0xFFFF6B6B, C_CHECKING = 0xFFF39C12;

    private final Activity a;
    private final ChatRepository repo;
    private final Host host;
    private final float d;
    private final int accent, accentEnd;
    private final Handler ui = new Handler(Looper.getMainLooper());

    CreateChatFlow(Activity a, ChatRepository repo, Host host) {
        this.a = a;
        this.repo = repo;
        this.host = host;
        this.d = a.getResources().getDisplayMetrics().density;
        this.accent = LuTheme.accent(a);
        this.accentEnd = LuTheme.accentEnd(a);
    }

    private int dp(float v) { return Math.round(v * d); }

    private int col(int res) { return a.getColor(res); }

    private ViewGroup decor() { return (ViewGroup) a.getWindow().getDecorView(); }

    // ═════════════════════════ Меню з кнопки ═════════════════════════

    private FrameLayout menuRoot;
    private View menuCard, menuDim;
    private OnBackPressedCallback menuBack;

    void showMenu(View anchor) {
        if (menuRoot != null || sheetRoot != null) return;
        ViewGroup decor = decor();
        FrameLayout root = new FrameLayout(a);
        root.setClickable(true);
        View dim = new View(a);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        com.linkup.linkupmobile.utils.Glass.backdrop(dim, 0.28f); // під шторкою — розмитий екран

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(glass(dp(26)));
        card.setElevation(dp(18));
        card.setPadding(dp(8), dp(4), dp(8), dp(8));
        card.setClickable(true);
        TextView cap = caption(L.t("Створити"));
        cap.setPadding(dp(12), dp(10), dp(12), dp(6));
        card.addView(cap);
        card.addView(menuRow(R.drawable.lu_ic_chat_bubble, L.t("Новий чат"), L.t("Написати людині"), host::newChat));
        card.addView(menuRow(R.drawable.lu_ic_group, L.t("Нова група"), L.t("Спілкування до 500 учасників"), () -> openSheet(false)));
        card.addView(menuRow(R.drawable.lu_ic_channel, L.t("Новий канал"), L.t("Публікації для ваших підписників"), () -> openSheet(true)));

        int w = Math.min(dp(292), decor.getWidth() - dp(32));
        card.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        int h = card.getMeasuredHeight();
        root.addView(card, new FrameLayout.LayoutParams(w, h));

        int[] l = new int[2];
        anchor.getLocationInWindow(l);
        float ax = l[0] + anchor.getWidth() / 2f, ay = l[1] + anchor.getHeight() / 2f;
        float x = Math.max(dp(16), Math.min(l[0] + anchor.getWidth(), decor.getWidth() - dp(16)) - w);
        float y = l[1] + anchor.getHeight() + dp(10);
        WindowInsetsCompat wi = ViewCompat.getRootWindowInsets(decor);
        int navB = com.linkup.linkupmobile.utils.SafeArea.of(wi).bottom;
        if (y + h > decor.getHeight() - navB - dp(16)) y = l[1] - h - dp(10);
        card.setX(x);
        card.setY(y);
        card.setPivotX(ax - x);
        card.setPivotY(ay - y);
        decor.addView(root, new FrameLayout.LayoutParams(-1, -1));
        root.setOnClickListener(v -> closeMenu(null));
        menuRoot = root;
        menuCard = card;
        menuDim = dim;
        menuBack = back(() -> closeMenu(null));

        anchor.animate().cancel();
        anchor.animate().scaleX(0.84f).scaleY(0.84f).rotation(-12f).setDuration(100).withEndAction(() ->
                anchor.animate().scaleX(1f).scaleY(1f).rotation(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start()).start();
        dim.animate().alpha(0.28f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        card.setScaleX(anchor.getWidth() / (float) w);
        card.setScaleY(anchor.getHeight() / (float) h);
        card.setAlpha(0f);
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(Perf.isLowEnd(a) ? 260 : 380).setInterpolator(SOFT).start();
        for (int i = 0; i < card.getChildCount(); i++) {
            View c = card.getChildAt(i);
            c.setAlpha(0f);
            c.setTranslationY(-dp(10));
            c.animate().alpha(1f).translationY(0f).setStartDelay(60 + i * 45L).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE).start();
            View ic = c.findViewWithTag("ic");
            if (ic != null) {
                ic.setScaleX(0.3f);
                ic.setScaleY(0.3f);
                ic.setRotation(-25f);
                ic.animate().scaleX(1f).scaleY(1f).rotation(0f).setStartDelay(100 + i * 45L).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start();
            }
        }
    }

    private View menuRow(int icon, String title, String sub, Runnable action) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(9), dp(12), dp(9));
        row.setBackground(ripple(dp(18), 0));
        row.setMinimumHeight(dp(64));

        View tile = iconTile(icon, 44, 14, 22);
        tile.setTag("ic");
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(44), dp(44));
        row.addView(tile, il);

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 15.5f, R.color.lu_text_primary, true));
        TextView s = text(sub, 12.5f, R.color.lu_text_secondary, false);
        s.setPadding(0, dp(2), 0, 0);
        texts.addView(s);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(14));
        row.addView(texts, tl);

        ImageView chev = new ImageView(a);
        chev.setImageResource(R.drawable.lu_ic_chevron);
        chev.setColorFilter(col(R.color.lu_text_muted));
        row.addView(chev, new LinearLayout.LayoutParams(dp(16), dp(16)));
        press(row);
        row.setOnClickListener(v -> closeMenu(action));
        return row;
    }

    private void closeMenu(Runnable after) {
        FrameLayout root = menuRoot;
        if (root == null) return;
        menuRoot = null;
        if (menuBack != null) { menuBack.remove(); menuBack = null; }
        menuDim.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
        menuCard.animate().cancel();
        menuCard.animate().scaleX(0.7f).scaleY(0.7f).alpha(0f).setStartDelay(0).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).setInterpolator(EASE)
                .withEndAction(() -> {
                    ViewGroup p = (ViewGroup) root.getParent();
                    if (p != null) p.removeView(root);
                }).start();
        if (after != null) ui.postDelayed(after, 90);
    }

    // ═════════════════════════ Шторка створення ═════════════════════════

    private static final class Cand {
        final String id, name, avatar, sub;
        Cand(String id, String name, String avatar, String sub) {
            this.id = id;
            this.name = name;
            this.avatar = avatar;
            this.sub = sub;
        }
    }

    private FrameLayout sheetRoot;
    private FrameLayout sheet;
    private LinearLayout sheetBody;
    private View sheetDim, page1, page2;
    private TextView stepLabel, ctaText, countPill, handleStatus, emptyText, nameCounter, avatarInitials, photoAction,
            sectionCaption, errorPill;
    private FrameLayout cta;
    private LinearLayout ctaInner;
    private ImageView ctaArrow, ctaCheck, avatarPhoto, avatarCamera;
    private ProgressBar ctaProgress, searchProgress;
    private EditText inName, inDesc, inHandle, inSearch;
    private LuSwitch swPublic;
    private View handleBlock, chipsScroll, seg1, seg2;
    private LinearLayout handleCapsule, chipRow, listBox;
    private OnBackPressedCallback sheetBack;
    private ViewTreeObserver.OnGlobalLayoutListener imeWatcher;

    private boolean channel, busy, closingSheet, handleFocused;
    private int step = 1, handleState; // 0 нейтр., 1 перевірка, 2 вільна, 3 помилка
    private Uri avatarUri;
    private String handleOk;
    private Runnable handleCheck, searchRun;
    private final Map<String, Cand> selected = new LinkedHashMap<>();
    private final Map<String, View> chipViews = new LinkedHashMap<>();
    private List<Cand> shown = new ArrayList<>();
    private int searchToken;

    private void openSheet(boolean isChannel) {
        if (sheetRoot != null) return;
        channel = isChannel;
        step = 1;
        busy = false;
        closingSheet = false;
        avatarUri = null;
        handleOk = null;
        handleState = 0;
        selected.clear();
        chipViews.clear();
        shown = new ArrayList<>();

        ViewGroup decor = decor();
        sheetRoot = new FrameLayout(a);
        sheetRoot.setClickable(true);
        sheetDim = new View(a);
        sheetDim.setBackgroundColor(Color.BLACK);
        sheetDim.setAlpha(0f);
        sheetDim.setOnClickListener(v -> onBack());
        sheetRoot.addView(sheetDim, new FrameLayout.LayoutParams(-1, -1));
        com.linkup.linkupmobile.utils.Glass.backdrop(sheetDim, 0.45f);

        WindowInsetsCompat wi = ViewCompat.getRootWindowInsets(decor);
        int topIns = com.linkup.linkupmobile.utils.SafeArea.of(wi).top;

        // Картка шторки: основа + м'яке акцентне світіння вгорі (як скло на десктопі)
        sheet = new FrameLayout(a);
        GradientDrawable sbg = new GradientDrawable();
        float r = dp(32);
        sbg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sbg.setColor(col(R.color.lu_bg_solid));
        sheet.setBackground(com.linkup.linkupmobile.utils.Glass.frost(a, sbg));
        sheet.setElevation(dp(24));
        sheet.setClickable(true);
        sheet.setClipToOutline(true);
        FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(-1, -1, Gravity.BOTTOM);
        sl.topMargin = topIns + dp(12);
        sheetRoot.addView(sheet, sl);

        View glow = new View(a);
        GradientDrawable gg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{ColorUtils.setAlphaComponent(accent, 0x2E), ColorUtils.setAlphaComponent(accentEnd, 0x10), Color.TRANSPARENT});
        glow.setBackground(gg);
        sheet.addView(glow, new FrameLayout.LayoutParams(-1, dp(300)));
        View orb = new View(a);
        GradientDrawable og = new GradientDrawable();
        og.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        og.setGradientRadius(dp(160));
        og.setColors(new int[]{ColorUtils.setAlphaComponent(accentEnd, 0x40), Color.TRANSPARENT});
        orb.setBackground(og);
        FrameLayout.LayoutParams ol = new FrameLayout.LayoutParams(dp(320), dp(320), Gravity.END | Gravity.TOP);
        ol.topMargin = -dp(150);
        ol.rightMargin = -dp(120);
        sheet.addView(orb, ol);

        sheetBody = new LinearLayout(a);
        sheetBody.setOrientation(LinearLayout.VERTICAL);
        sheet.addView(sheetBody, new FrameLayout.LayoutParams(-1, -1));

        View grab = new View(a);
        grab.setBackground(round(col(R.color.lu_k_1f), dp(3)));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(40), dp(5));
        gl.gravity = Gravity.CENTER_HORIZONTAL;
        gl.topMargin = dp(10);
        sheetBody.addView(grab, gl);

        sheetBody.addView(buildHeader());
        sheetBody.addView(buildSteps());

        FrameLayout pages = new FrameLayout(a);
        page1 = buildDetailsPage();
        page2 = buildMembersPage();
        pages.addView(page1, new FrameLayout.LayoutParams(-1, -1));
        pages.addView(page2, new FrameLayout.LayoutParams(-1, -1));
        page2.setVisibility(View.INVISIBLE);
        sheetBody.addView(pages, new LinearLayout.LayoutParams(-1, 0, 1f));
        sheetBody.addView(buildFooter());

        decor.addView(sheetRoot, new FrameLayout.LayoutParams(-1, -1));
        sheetBack = back(this::onBack);
        watchIme();
        updateCta();
        updateInitials();

        sheetDim.animate().alpha(0.45f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        sheet.setTranslationY(decor.getHeight());
        sheet.animate().translationY(0f).setDuration(Perf.isLowEnd(a) ? 340 : 500).setInterpolator(SOFT).start();
        ViewGroup content = (ViewGroup) ((ViewGroup) page1).getChildAt(0);
        for (int i = 0; i < content.getChildCount(); i++) {
            View c = content.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;
            c.setAlpha(0f);
            c.setTranslationY(dp(22));
            c.animate().alpha(1f).translationY(0f).setStartDelay(150 + i * 50L).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE).start();
        }
        View hero = content.getChildAt(0);
        hero.setScaleX(0.5f);
        hero.setScaleY(0.5f);
        hero.animate().scaleX(1f).scaleY(1f).setStartDelay(170).setDuration(520).setInterpolator(SPRING).start();
    }

    private View buildHeader() {
        LinearLayout h = new LinearLayout(a);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(20), dp(12), dp(14), dp(4));
        View tile = iconTile(channel ? R.drawable.lu_ic_channel : R.drawable.lu_ic_group, 46, 15, 23);
        h.addView(tile, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(channel ? L.t("Новий канал") : L.t("Нова група"), 20, R.color.lu_text_primary, false);
        title.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
        t.addView(title);
        TextView sub = text(channel ? L.t("Публікації для ваших підписників") : L.t("Чат для кількох людей"), 12.5f, R.color.lu_text_secondary, false);
        t.addView(sub);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(14));
        h.addView(t, tl);

        ImageView close = new ImageView(a);
        close.setImageResource(R.drawable.lu_ic_close_dark);
        close.setColorFilter(col(R.color.lu_text_secondary));
        close.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable cb = new GradientDrawable();
        cb.setShape(GradientDrawable.OVAL);
        cb.setColor(col(R.color.lu_k_0a));
        close.setBackground(new RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, 0x30)), cb, null));
        close.setOnClickListener(v -> { if (!busy) closeSheet(null); });
        h.addView(close, new LinearLayout.LayoutParams(dp(38), dp(38)));
        return h;
    }

    /** Двосегментний прогрес кроків + підпис "Крок 1 з 2 · …". */
    private View buildSteps() {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(14), dp(20), dp(2));
        LinearLayout bars = new LinearLayout(a);
        seg1 = segment(true);
        seg2 = segment(false);
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, dp(4), 1f);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, dp(4), 1f);
        p2.setMarginStart(dp(6));
        bars.addView(seg1, p1);
        bars.addView(seg2, p2);
        box.addView(bars);
        stepLabel = text("", 11.5f, R.color.lu_text_muted, true);
        stepLabel.setPadding(dp(2), dp(7), 0, 0);
        box.addView(stepLabel);
        updateStepLabel();
        return box;
    }

    private View segment(boolean filled) {
        FrameLayout seg = new FrameLayout(a);
        seg.setBackground(round(col(R.color.lu_k_14), dp(2)));
        View fill = new View(a);
        fill.setBackground(gradient(dp(2)));
        fill.setPivotX(0f);
        fill.setScaleX(filled ? 1f : 0f);
        seg.addView(fill, new FrameLayout.LayoutParams(-1, -1));
        return seg;
    }

    private void fillSegment(View seg, boolean on) {
        View fill = ((ViewGroup) seg).getChildAt(0);
        fill.setPivotX(0f);
        fill.animate().scaleX(on ? 1f : 0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(on ? SOFT : EASE).start();
    }

    private void updateStepLabel() {
        String what = step == 1 ? L.t("Оформлення") : (channel ? L.t("Підписники") : L.t("Учасники"));
        stepLabel.setText(L.t(step == 1 ? "Крок 1 з 2" : "Крок 2 з 2") + "  ·  " + what);
    }

    // ── крок 1: оформлення ──

    private View buildDetailsPage() {
        ScrollView sv = new ScrollView(a);
        sv.setFillViewport(true);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(20), dp(10), dp(20), dp(24));
        LayoutTransition lt = new LayoutTransition();
        lt.enableTransitionType(LayoutTransition.CHANGING);
        lt.setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL);
        c.setLayoutTransition(lt);
        sv.addView(c, new ScrollView.LayoutParams(-1, -2));

        // ── аватар з ініціалами ──
        LinearLayout hero = new LinearLayout(a);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout av = new FrameLayout(a);
        FrameLayout circle = new FrameLayout(a);
        GradientDrawable cg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{accentEnd, accent});
        cg.setShape(GradientDrawable.OVAL);
        circle.setBackground(cg);
        circle.setElevation(dp(8));
        circle.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        circle.setClipToOutline(true);
        avatarInitials = text("", 36, R.color.lu_g_ff, false);
        avatarInitials.setTextColor(Color.WHITE);
        avatarInitials.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
        avatarInitials.setGravity(Gravity.CENTER);
        circle.addView(avatarInitials, new FrameLayout.LayoutParams(-1, -1));
        avatarCamera = new ImageView(a);
        avatarCamera.setImageResource(channel ? R.drawable.lu_ic_channel : R.drawable.lu_ic_group);
        avatarCamera.setColorFilter(Color.WHITE);
        circle.addView(avatarCamera, new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER));
        avatarPhoto = new ImageView(a);
        avatarPhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatarPhoto.setVisibility(View.GONE);
        circle.addView(avatarPhoto, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(dp(108), dp(108), Gravity.CENTER);
        av.addView(circle, cl);
        FrameLayout badge = new FrameLayout(a);
        GradientDrawable bb = new GradientDrawable();
        bb.setShape(GradientDrawable.OVAL);
        bb.setColor(accent);
        bb.setStroke(dp(3), col(R.color.lu_bg_solid));
        badge.setBackground(bb);
        badge.setElevation(dp(10));
        ImageView bi = new ImageView(a);
        bi.setImageResource(R.drawable.lu_ic_camera_w);
        bi.setColorFilter(Color.WHITE);
        badge.addView(bi, new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.END | Gravity.BOTTOM);
        av.addView(badge, bl);
        hero.addView(av, new LinearLayout.LayoutParams(dp(116), dp(116)));
        photoAction = text(L.t("Додати фото"), 13.5f, R.color.lu_text_primary, true);
        photoAction.setTextColor(accent);
        photoAction.setPadding(dp(14), dp(6), dp(14), dp(6));
        photoAction.setBackground(ripple(dp(14), ColorUtils.setAlphaComponent(accent, 0x14)));
        LinearLayout.LayoutParams pal = new LinearLayout.LayoutParams(-2, -2);
        pal.topMargin = dp(10);
        hero.addView(photoAction, pal);
        View.OnClickListener pick = v -> {
            av.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).withEndAction(() ->
                    av.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start()).start();
            host.pickImage(this::onAvatarPicked);
        };
        av.setOnClickListener(pick);
        photoAction.setOnClickListener(pick);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.bottomMargin = dp(18);
        c.addView(hero, hl);

        // ── назва ──
        LinearLayout nameCap = new LinearLayout(a);
        nameCap.setGravity(Gravity.CENTER_VERTICAL);
        nameCap.addView(caption(channel ? L.t("Назва каналу") : L.t("Назва групи")), new LinearLayout.LayoutParams(0, -2, 1f));
        nameCounter = text("0/100", 11, R.color.lu_text_muted, true);
        nameCap.addView(nameCounter);
        nameCap.setPadding(dp(4), 0, dp(6), dp(8));
        c.addView(nameCap);
        inName = field(channel ? L.t("Наприклад, Новини LinkUp") : L.t("Наприклад, Друзі з універу"), false);
        inName.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        inName.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        inName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        c.addView(inName, new LinearLayout.LayoutParams(-1, dp(56)));
        inName.addTextChangedListener(watcher(() -> {
            nameCounter.setText(inName.getText().length() + "/100");
            updateInitials();
            hideError();
            updateCta();
        }));

        // ── опис ──
        TextView dc = caption(L.t("Опис"));
        dc.setPadding(dp(4), dp(18), dp(4), dp(8));
        c.addView(dc);
        inDesc = field(L.t("Про що тут спілкуються (необов'язково)"), true);
        inDesc.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});
        c.addView(inDesc, new LinearLayout.LayoutParams(-1, -2));

        if (channel) {
            LinearLayout pub = new LinearLayout(a);
            pub.setGravity(Gravity.CENTER_VERTICAL);
            pub.setPadding(dp(12), dp(12), dp(14), dp(12));
            pub.setBackground(ripple(dp(18), col(R.color.lu_k_0a)));
            FrameLayout chip = new FrameLayout(a);
            chip.setBackground(round(ColorUtils.setAlphaComponent(accent, 0x24), dp(12)));
            ImageView gi = new ImageView(a);
            gi.setImageResource(R.drawable.lu_ic_globe);
            gi.setColorFilter(accent);
            chip.addView(gi, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
            pub.addView(chip, new LinearLayout.LayoutParams(dp(38), dp(38)));
            LinearLayout pt = new LinearLayout(a);
            pt.setOrientation(LinearLayout.VERTICAL);
            pt.addView(text(L.t("Публічний канал"), 14.5f, R.color.lu_text_primary, true));
            TextView pd = text(L.t("Його знайдуть у пошуку за @адресою"), 12, R.color.lu_text_secondary, false);
            pd.setPadding(0, dp(1), 0, 0);
            pt.addView(pd);
            LinearLayout.LayoutParams ptl = new LinearLayout.LayoutParams(0, -2, 1f);
            ptl.setMarginStart(dp(12));
            ptl.setMarginEnd(dp(8));
            pub.addView(pt, ptl);
            swPublic = new LuSwitch(a);
            pub.addView(swPublic);
            pub.setOnClickListener(v -> swPublic.setChecked(!swPublic.isChecked(), true));
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, -2);
            pl.topMargin = dp(18);
            c.addView(pub, pl);

            LinearLayout hb = new LinearLayout(a);
            hb.setOrientation(LinearLayout.VERTICAL);
            TextView hc = caption(L.t("Адреса каналу"));
            hc.setPadding(dp(4), dp(16), dp(4), dp(8));
            hb.addView(hc);
            handleCapsule = new LinearLayout(a);
            handleCapsule.setGravity(Gravity.CENTER_VERTICAL);
            handleCapsule.setPadding(dp(16), 0, dp(12), 0);
            TextView at = text("@", 17, R.color.lu_text_primary, true);
            at.setTextColor(accent);
            handleCapsule.addView(at);
            inHandle = new EditText(a, null, 0, R.style.LuEditField_Code);
            inHandle.setBackground(null);
            inHandle.setPadding(dp(3), 0, 0, 0);
            inHandle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            inHandle.setHint(L.t("адреса_каналу"));
            inHandle.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            inHandle.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
            inHandle.setOnFocusChangeListener((v, f) -> { handleFocused = f; paintHandle(); });
            handleCapsule.addView(inHandle, new LinearLayout.LayoutParams(0, dp(54), 1f));
            hb.addView(handleCapsule, new LinearLayout.LayoutParams(-1, dp(54)));
            handleStatus = text(L.t("Від 4 до 32 символів: латиниця, цифри, _; першою — літера"), 11.5f, R.color.lu_text_muted, true);
            handleStatus.setPadding(dp(6), dp(8), dp(6), 0);
            hb.addView(handleStatus);
            hb.setVisibility(View.GONE);
            handleBlock = hb;
            c.addView(hb, new LinearLayout.LayoutParams(-1, -2));
            paintHandle();
            inHandle.addTextChangedListener(watcher(this::onHandleChanged));
            swPublic.setOnChange(on -> {
                if (on) {
                    handleBlock.setVisibility(View.VISIBLE);
                    handleBlock.setAlpha(0f);
                    handleBlock.setTranslationY(-dp(10));
                    handleBlock.animate().alpha(1f).translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE).start();
                    if (inHandle.getText().length() == 0) {
                        String sug = suggestHandle(inName.getText().toString());
                        if (sug != null) inHandle.setText(sug);
                    }
                } else {
                    handleBlock.setVisibility(View.GONE);
                }
                updateCta();
            });
        }

        // підказка
        LinearLayout tip = new LinearLayout(a);
        tip.setGravity(Gravity.CENTER_VERTICAL);
        tip.setPadding(dp(14), dp(12), dp(14), dp(12));
        tip.setBackground(round(ColorUtils.setAlphaComponent(accent, 0x12), dp(16)));
        ImageView ti = new ImageView(a);
        ti.setImageResource(R.drawable.lu_ic_info);
        ti.setColorFilter(accent);
        tip.addView(ti, new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView tt = text(channel ? L.t("Підписників можна запросити на наступному кроці або пізніше")
                : L.t("Учасників додасте на наступному кроці"), 12.5f, R.color.lu_text_secondary, false);
        LinearLayout.LayoutParams ttl = new LinearLayout.LayoutParams(0, -2, 1f);
        ttl.setMarginStart(dp(10));
        tip.addView(tt, ttl);
        LinearLayout.LayoutParams tpl = new LinearLayout.LayoutParams(-1, -2);
        tpl.topMargin = dp(20);
        c.addView(tip, tpl);
        return sv;
    }

    private void updateInitials() {
        if (avatarInitials == null) return;
        String in = initials(inName != null ? inName.getText().toString() : "");
        boolean has = !in.isEmpty() && avatarUri == null;
        if (has != (avatarInitials.getVisibility() == View.VISIBLE) || !in.contentEquals(avatarInitials.getText())) {
            boolean appear = has && avatarInitials.getVisibility() != View.VISIBLE;
            avatarInitials.setText(in);
            avatarInitials.setVisibility(has ? View.VISIBLE : View.GONE);
            avatarCamera.setVisibility(!has && avatarUri == null ? View.VISIBLE : View.GONE);
            if (appear) {
                avatarInitials.setScaleX(0.5f);
                avatarInitials.setScaleY(0.5f);
                avatarInitials.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start();
            }
        }
    }

    private static String initials(String name) {
        String[] p = name.trim().split("\\s+");
        StringBuilder b = new StringBuilder();
        for (String s : p) {
            if (s.isEmpty()) continue;
            b.append(s.substring(0, s.offsetByCodePoints(0, 1)).toUpperCase());
            if (b.length() >= 2) break;
        }
        return b.toString();
    }

    private void onAvatarPicked(Uri uri) {
        if (uri == null || avatarPhoto == null) return;
        avatarUri = uri;
        avatarInitials.setVisibility(View.GONE);
        avatarCamera.setVisibility(View.GONE);
        avatarPhoto.setVisibility(View.VISIBLE);
        Glide.with(avatarPhoto).load(uri).centerCrop().into(avatarPhoto);
        photoAction.setText(L.t("Змінити фото"));
        View av = (View) avatarPhoto.getParent().getParent();
        av.setScaleX(0.8f);
        av.setScaleY(0.8f);
        av.animate().scaleX(1f).scaleY(1f).setDuration(460).setInterpolator(SPRING).start();
    }

    private static String suggestHandle(String name) {
        String s = name == null ? "" : name.toLowerCase().replaceAll("[^a-z0-9_]+", "_").replaceAll("_+", "_");
        s = s.replaceAll("^[^a-z]+", "").replaceAll("_$", "");
        if (s.length() < 4) return null;
        return s.length() > 32 ? s.substring(0, 32) : s;
    }

    private void onHandleChanged() {
        handleOk = null;
        ui.removeCallbacks(handleCheck);
        String h = inHandle.getText().toString().trim().toLowerCase();
        if (!h.equals(inHandle.getText().toString())) {
            inHandle.setText(h);
            inHandle.setSelection(h.length());
            return;
        }
        hideError();
        updateCta();
        if (h.isEmpty()) {
            status(L.t("Від 4 до 32 символів: латиниця, цифри, _; першою — літера"), 0);
            return;
        }
        if (!h.matches(HANDLE_RE)) {
            status(L.t("Від 4 до 32 символів: латиниця, цифри, _; першою — літера"), 3);
            return;
        }
        status(L.t("Перевіряємо…"), 1);
        handleCheck = () -> EdgeClient.action(EdgeClient.FN_CHAT, "check-handle", new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                if (inHandle == null || !h.equals(inHandle.getText().toString())) return;
                boolean ok = EdgeClient.bool(r, "valid") && EdgeClient.bool(r, "available");
                handleOk = ok ? h : null;
                status(ok ? "✓  " + L.t("Адреса вільна") : L.t("Ця адреса вже зайнята"), ok ? 2 : 3);
                updateCta();
            }

            @Override
            public void onError(int s, @NonNull String error) {
                if (inHandle != null && h.equals(inHandle.getText().toString())) status(L.t("Не вдалося перевірити адресу"), 3);
            }
        }, "handle", h);
        ui.postDelayed(handleCheck, 450);
    }

    private void status(String t, int state) {
        handleState = state;
        handleStatus.setText(t);
        handleStatus.setTextColor(state == 2 ? C_VALID : state == 3 ? C_INVALID : state == 1 ? C_CHECKING : col(R.color.lu_text_muted));
        paintHandle();
        if (state == 2) {
            handleStatus.setScaleX(0.9f);
            handleStatus.setScaleY(0.9f);
            handleStatus.setPivotX(0f);
            handleStatus.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start();
        }
    }

    /** Капсула адреси: колір рамки — стан перевірки (як .cc-capsule.cc-valid/invalid/checking на десктопі). */
    private void paintHandle() {
        if (handleCapsule == null) return;
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(18));
        int stroke = handleState == 2 ? C_VALID : handleState == 3 ? C_INVALID : handleState == 1 ? C_CHECKING
                : handleFocused ? accent : col(R.color.lu_k_0f);
        g.setColor(handleFocused || handleState != 0 ? col(R.color.lu_g_ff) : col(R.color.lu_k_0a));
        g.setStroke(dp(handleState != 0 || handleFocused ? 1.5f : 1f), stroke);
        handleCapsule.setBackground(g);
    }

    // ── крок 2: учасники / підписники ──

    private View buildMembersPage() {
        LinearLayout p = new LinearLayout(a);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(0, dp(8), 0, 0);

        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(24), 0, dp(22), 0);
        top.addView(caption(channel ? L.t("Запросити підписників") : L.t("Учасники")));
        countPill = text("0", 11.5f, R.color.lu_g_ff, true);
        countPill.setTextColor(Color.WHITE);
        countPill.setPadding(dp(8), dp(1), dp(8), dp(2));
        countPill.setBackground(gradient(dp(10)));
        countPill.setVisibility(View.GONE);
        LinearLayout.LayoutParams cpl = new LinearLayout.LayoutParams(-2, -2);
        cpl.setMarginStart(dp(8));
        top.addView(countPill, cpl);
        p.addView(top);

        TextView hint = text(channel ? L.t("Необов'язково — підписники зможуть приєднатися й пізніше")
                : L.t("Оберіть людей, яких хочете додати"), 12.5f, R.color.lu_text_secondary, false);
        hint.setPadding(dp(24), dp(5), dp(22), dp(12));
        p.addView(hint);

        LinearLayout sr = new LinearLayout(a);
        sr.setGravity(Gravity.CENTER_VERTICAL);
        sr.setBackgroundResource(R.drawable.lu_input_field);
        sr.setPadding(dp(16), 0, dp(12), 0);
        ImageView si = new ImageView(a);
        si.setImageResource(R.drawable.lu_ic_search);
        si.setColorFilter(col(R.color.lu_text_muted));
        sr.addView(si, new LinearLayout.LayoutParams(dp(19), dp(19)));
        inSearch = new EditText(a, null, 0, R.style.LuEditField_Code);
        inSearch.setBackground(null);
        inSearch.setPadding(dp(10), 0, 0, 0);
        inSearch.setHint(L.t("Ім'я, пошта або ~тег"));
        inSearch.setOnFocusChangeListener((v, f) -> sr.setActivated(f));
        sr.addView(inSearch, new LinearLayout.LayoutParams(0, dp(52), 1f));
        searchProgress = new ProgressBar(a);
        searchProgress.setIndeterminateTintList(ColorStateList.valueOf(accent));
        searchProgress.setVisibility(View.GONE);
        sr.addView(searchProgress, new LinearLayout.LayoutParams(dp(18), dp(18)));
        LinearLayout.LayoutParams srl = new LinearLayout.LayoutParams(-1, dp(52));
        srl.setMargins(dp(20), 0, dp(20), 0);
        p.addView(sr, srl);
        inSearch.addTextChangedListener(watcher(this::onSearch));

        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hs.setClipToPadding(false);
        hs.setPadding(dp(20), dp(12), dp(20), dp(2));
        chipRow = new LinearLayout(a);
        chipRow.setGravity(Gravity.CENTER_VERTICAL);
        hs.addView(chipRow);
        hs.setVisibility(View.GONE);
        chipsScroll = hs;
        p.addView(hs, new LinearLayout.LayoutParams(-1, -2));

        sectionCaption = caption(L.t("З ваших чатів"));
        sectionCaption.setPadding(dp(24), dp(16), dp(24), dp(4));
        p.addView(sectionCaption);

        ScrollView sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        sv.setPadding(0, dp(2), 0, dp(12));
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), 0, dp(10), 0);
        sv.addView(box, new ScrollView.LayoutParams(-1, -2));
        listBox = box;
        emptyText = text("", 13.5f, R.color.lu_text_muted, false);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(dp(32), dp(36), dp(32), dp(8));
        p.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        return p;
    }

    private List<Cand> contacts() {
        List<Cand> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Chat c : host.contacts()) {
            if (c.getPartnerId() == null || !"private".equals(c.getType()) || !seen.add(c.getPartnerId())) continue;
            out.add(new Cand(c.getPartnerId(), c.getName(), c.getAvatarUrl(), L.t("з ваших чатів")));
        }
        return out;
    }

    private void onSearch() {
        ui.removeCallbacks(searchRun);
        String q = inSearch.getText().toString().trim();
        final int token = ++searchToken;
        if (q.length() < 2) {
            searchProgress.setVisibility(View.GONE);
            sectionCaption.setText(L.t("З ваших чатів"));
            showCandidates(contacts());
            return;
        }
        searchProgress.setVisibility(View.VISIBLE);
        searchRun = () -> repo.searchUsersLocally(host.myEmail(), q, new ChatRepository.UsersCallback() {
            @Override
            public void onSuccess(List<User> users) {
                if (token != searchToken || listBox == null) return;
                searchProgress.setVisibility(View.GONE);
                List<Cand> out = new ArrayList<>();
                String me = EdgeClient.getMyUserId();
                for (User u : users) {
                    if (u.getId() == null || u.getId().equals(me)) continue;
                    String tag = u.getLinkTag();
                    out.add(new Cand(u.getId(), u.getName(), u.getAvatarUrl(),
                            tag != null && !tag.isEmpty() ? "~" + tag : L.t("Користувач LinkUp")));
                }
                sectionCaption.setText(L.t("Результати пошуку"));
                showCandidates(out);
            }

            @Override
            public void onError(String message) {
                if (token != searchToken || listBox == null) return;
                searchProgress.setVisibility(View.GONE);
                showCandidates(new ArrayList<>());
            }
        });
        ui.postDelayed(searchRun, 320);
    }

    private void showCandidates(List<Cand> list) {
        shown = list;
        listBox.removeAllViews();
        if (list.isEmpty()) {
            boolean searching = inSearch != null && inSearch.getText().toString().trim().length() >= 2;
            emptyText.setText(searching ? L.t("Нікого не знайдено") : L.t("Знайдіть людей через пошук вище"));
            listBox.addView(emptyText);
            sectionCaption.setVisibility(View.GONE);
            return;
        }
        sectionCaption.setVisibility(View.VISIBLE);
        for (int i = 0; i < list.size(); i++) {
            View row = candRow(list.get(i));
            listBox.addView(row);
            if (i < 10 && step == 2) {
                row.setAlpha(0f);
                row.setTranslationY(dp(14));
                row.animate().alpha(1f).translationY(0f).setStartDelay(i * 30L).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE).start();
            }
        }
    }

    private View candRow(Cand c) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(8), dp(14), dp(8));
        row.setMinimumHeight(dp(64));
        row.addView(avatar(c, 46), new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        TextView n = text(c.name, 15, R.color.lu_text_primary, true);
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(n);
        TextView s = text(c.sub, 12.5f, R.color.lu_text_secondary, false);
        s.setSingleLine(true);
        s.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(s);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(13));
        tl.setMarginEnd(dp(10));
        row.addView(t, tl);

        FrameLayout check = new FrameLayout(a);
        ImageView mark = new ImageView(a);
        mark.setImageResource(R.drawable.lu_ic_check);
        mark.setColorFilter(Color.WHITE);
        check.addView(mark, new FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER));
        boolean on0 = selected.containsKey(c.id);
        paintRow(row, check, on0);
        row.addView(check, new LinearLayout.LayoutParams(dp(26), dp(26)));
        press(row);
        row.setOnClickListener(v -> {
            boolean on = !selected.containsKey(c.id);
            if (on) selected.put(c.id, c);
            else selected.remove(c.id);
            paintRow(row, check, on);
            check.setScaleX(0.5f);
            check.setScaleY(0.5f);
            check.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start();
            View tick = check.getChildAt(0);
            if (on) {
                tick.setRotation(-40f);
                tick.animate().rotation(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start();
                addChip(c);
            } else {
                removeChip(c.id);
            }
            updateCta();
        });
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
        rl.bottomMargin = dp(2);
        row.setLayoutParams(rl);
        return row;
    }

    private void paintRow(LinearLayout row, FrameLayout check, boolean on) {
        row.setBackground(ripple(dp(18), on ? ColorUtils.setAlphaComponent(accent, 0x1C) : Color.TRANSPARENT));
        GradientDrawable g;
        if (on) {
            g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{accentEnd, accent});
            g.setShape(GradientDrawable.OVAL);
        } else {
            g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setStroke(dp(1.8f), col(R.color.lu_k_1f));
        }
        check.setBackground(g);
        check.getChildAt(0).setVisibility(on ? View.VISIBLE : View.INVISIBLE);
    }

    private void addChip(Cand c) {
        if (chipViews.containsKey(c.id)) return;
        LinearLayout chip = new LinearLayout(a);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(dp(3), dp(3), dp(10), dp(3));
        chip.setBackground(round(ColorUtils.setAlphaComponent(accent, 0x22), dp(20)));
        chip.addView(avatar(c, 30), new LinearLayout.LayoutParams(dp(30), dp(30)));
        String first = c.name != null ? c.name.trim().split(" ")[0] : "";
        TextView n = text(first, 13.5f, R.color.lu_text_primary, true);
        n.setPadding(dp(8), 0, dp(7), 0);
        chip.addView(n);
        ImageView x = new ImageView(a);
        x.setImageResource(R.drawable.lu_ic_close_dark);
        x.setColorFilter(col(R.color.lu_text_secondary));
        chip.addView(x, new LinearLayout.LayoutParams(dp(13), dp(13)));
        chip.setOnClickListener(v -> {
            selected.remove(c.id);
            removeChip(c.id);
            showCandidates(shown);
            updateCta();
        });
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.setMarginEnd(dp(8));
        chipRow.addView(chip, cl);
        chipViews.put(c.id, chip);
        if (chipsScroll.getVisibility() != View.VISIBLE) {
            chipsScroll.setVisibility(View.VISIBLE);
            chipsScroll.setAlpha(0f);
            chipsScroll.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        }
        chip.setScaleX(0.3f);
        chip.setScaleY(0.3f);
        chip.setAlpha(0f);
        chip.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start();
        chipsScroll.post(() -> ((HorizontalScrollView) chipsScroll).smoothScrollTo(chipRow.getWidth(), 0));
    }

    private void removeChip(String id) {
        View chip = chipViews.remove(id);
        if (chip == null) return;
        chip.animate().scaleX(0.3f).scaleY(0.3f).alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).withEndAction(() -> {
            chipRow.removeView(chip);
            if (chipViews.isEmpty()) chipsScroll.setVisibility(View.GONE);
        }).start();
    }

    /** Аватар людини: фото або градієнтне коло з ініціалами (як avatarNode на десктопі). */
    private View avatar(Cand c, int size) {
        FrameLayout f = new FrameLayout(a);
        if (c.avatar != null && !c.avatar.isEmpty()) {
            ImageView iv = new ImageView(a);
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            Glide.with(iv).load(Img.avatar(c.avatar)).placeholder(R.drawable.lu_avatar_placeholder).circleCrop().into(iv);
        } else {
            int h = c.name != null ? Math.abs(c.name.hashCode()) : 0;
            float[] hsv = new float[3];
            Color.colorToHSV(accent, hsv);
            hsv[0] = (hsv[0] + (h % 5) * 36f) % 360f; // трохи різні відтінки для різних людей
            int base = Color.HSVToColor(hsv);
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{ColorUtils.blendARGB(base, Color.WHITE, 0.25f), base});
            g.setShape(GradientDrawable.OVAL);
            f.setBackground(g);
            TextView l = text(initials(c.name != null ? c.name : "?"), size * 0.36f, R.color.lu_g_ff, true);
            l.setTextColor(Color.WHITE);
            l.setGravity(Gravity.CENTER);
            f.addView(l, new FrameLayout.LayoutParams(-1, -1));
        }
        return f;
    }

    // ── низ: помилка + кнопка ──

    private View buildFooter() {
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(6), dp(20), dp(16));
        errorPill = text("", 12.5f, R.color.lu_text_primary, true);
        errorPill.setTextColor(C_INVALID);
        errorPill.setBackground(round(ColorUtils.setAlphaComponent(C_INVALID, 0x1F), dp(12)));
        errorPill.setPadding(dp(12), dp(8), dp(12), dp(8));
        errorPill.setVisibility(View.GONE);
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, -2);
        el.bottomMargin = dp(10);
        wrap.addView(errorPill, el);

        cta = new FrameLayout(a);
        cta.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), gradient(dp(28)), null));
        cta.setElevation(dp(8));
        ctaInner = new LinearLayout(a);
        ctaInner.setGravity(Gravity.CENTER);
        ctaText = text("", 16, R.color.lu_g_ff, true);
        ctaText.setTextColor(Color.WHITE);
        ctaInner.addView(ctaText);
        ctaArrow = new ImageView(a);
        ctaArrow.setImageResource(R.drawable.lu_ic_arrow_forward);
        ctaArrow.setColorFilter(Color.WHITE);
        LinearLayout.LayoutParams arl = new LinearLayout.LayoutParams(dp(18), dp(18));
        arl.setMarginStart(dp(8));
        ctaInner.addView(ctaArrow, arl);
        cta.addView(ctaInner, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        ctaProgress = new ProgressBar(a);
        ctaProgress.setIndeterminateTintList(ColorStateList.valueOf(Color.WHITE));
        ctaProgress.setVisibility(View.GONE);
        cta.addView(ctaProgress, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        ctaCheck = new ImageView(a);
        ctaCheck.setImageResource(R.drawable.lu_ic_check);
        ctaCheck.setColorFilter(Color.WHITE);
        ctaCheck.setVisibility(View.GONE);
        cta.addView(ctaCheck, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        cta.setOnClickListener(v -> onCta());
        press(cta);
        FrameLayout holder = new FrameLayout(a);
        holder.addView(cta, new FrameLayout.LayoutParams(-1, dp(56), Gravity.CENTER_HORIZONTAL));
        wrap.addView(holder, new LinearLayout.LayoutParams(-1, dp(56)));
        return wrap;
    }

    private void showError(String msg) {
        errorPill.setText(msg);
        if (errorPill.getVisibility() != View.VISIBLE) {
            errorPill.setVisibility(View.VISIBLE);
            errorPill.setAlpha(0f);
            errorPill.setTranslationY(dp(8));
            errorPill.animate().alpha(1f).translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE).start();
        }
    }

    private void hideError() {
        if (errorPill != null && errorPill.getVisibility() == View.VISIBLE) errorPill.setVisibility(View.GONE);
    }

    private boolean ctaEnabled() {
        if (step == 1) {
            if (inName == null || inName.getText().toString().trim().isEmpty()) return false;
            if (channel && swPublic != null && swPublic.isChecked()) return inHandle.getText().toString().trim().equals(handleOk);
            return true;
        }
        return channel || !selected.isEmpty();
    }

    private void updateCta() {
        if (cta == null || busy) return;
        String t;
        if (step == 1) t = L.t("Далі");
        else if (channel) t = L.t("Створити канал");
        else t = selected.isEmpty() ? L.t("Оберіть учасників") : L.t("Створити групу");
        ctaText.setText(t);
        ctaArrow.setVisibility(step == 1 ? View.VISIBLE : View.GONE);
        boolean en = ctaEnabled();
        cta.animate().alpha(en ? 1f : 0.45f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
        cta.setElevation(en ? dp(8) : 0);
        if (countPill != null) {
            int n = selected.size();
            boolean was = countPill.getVisibility() == View.VISIBLE;
            countPill.setText(String.valueOf(n));
            countPill.setVisibility(n > 0 ? View.VISIBLE : View.GONE);
            if (n > 0) {
                countPill.setScaleX(was ? 0.8f : 0.3f);
                countPill.setScaleY(was ? 0.8f : 0.3f);
                countPill.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start();
            }
        }
    }

    private void onCta() {
        if (busy) return;
        if (!ctaEnabled()) {
            shake(cta);
            if (step == 1 && inName.getText().toString().trim().isEmpty()) {
                showError(channel ? L.t("Введіть назву каналу") : L.t("Введіть назву групи"));
                inName.requestFocus();
            } else if (step == 1) {
                showError(L.t("Перевірте адресу каналу"));
            } else {
                showError(L.t("Оберіть хоча б одного учасника"));
            }
            return;
        }
        hideError();
        if (step == 1) goStep(2);
        else create();
    }

    private void goStep(int s) {
        if (s == step) return;
        hideKeyboard();
        hideError();
        boolean fwd = s > step;
        View out = fwd ? page1 : page2, in = fwd ? page2 : page1;
        float w = sheet.getWidth();
        out.animate().translationX((fwd ? -1 : 1) * w * 0.25f).alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE)
                .withEndAction(() -> out.setVisibility(View.INVISIBLE)).start();
        in.setVisibility(View.VISIBLE);
        in.setTranslationX((fwd ? 1 : -1) * w * 0.3f);
        in.setAlpha(0f);
        in.animate().translationX(0f).alpha(1f).setStartDelay(60).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SOFT).start();
        step = s;
        fillSegment(seg2, s == 2);
        updateStepLabel();
        if (s == 2) showCandidates(inSearch.getText().toString().trim().length() >= 2 ? shown : contacts());
        updateCta();
    }

    // ── створення ──

    private void create() {
        busy = true;
        setLoading(true);
        if (avatarUri == null) {
            send(null);
            return;
        }
        final Uri uri = avatarUri;
        LocalCache.IO.execute(() -> {
            byte[] bytes = null;
            try {
                android.graphics.Bitmap bmp = Perf.decode(a, uri, 640);
                if (bmp != null) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 86, bo);
                    bytes = bo.toByteArray();
                }
            } catch (Exception ignored) { }
            final byte[] data = bytes;
            ui.post(() -> {
                if (data == null) { send(null); return; }
                CloudinaryUploader.upload(data, "chat_" + System.currentTimeMillis() + ".jpg", "image/jpeg",
                        CloudinaryUploader.FOLDER_AVATARS, new CloudinaryUploader.UploadCallback() {
                            @Override public void onSuccess(@NonNull String url) { send(url); }
                            @Override public void onError(@NonNull String message) { send(null); }
                        });
            });
        });
    }

    private void send(String avatarUrl) {
        if (inName == null) return;
        final String name = inName.getText().toString().trim();
        String desc = inDesc.getText().toString().trim();
        List<String> ids = new ArrayList<>(selected.keySet());
        EdgeClient.ResultCallback cb = new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                String chatId = EdgeClient.str(r, "chatId");
                if (chatId == null) { onError(500, "no chatId"); return; }
                Chat chat = new Chat(chatId, name, null, java.time.OffsetDateTime.now().toString(), avatarUrl, true);
                chat.setType(channel ? "channel" : "group");
                success(chat);
            }

            @Override
            public void onError(int status, @NonNull String error) {
                busy = false;
                setLoading(false);
                shake(cta);
                showError(error.contains("PROFANITY") ? L.t("Без нецензурних слів, будь ласка")
                        : error.toLowerCase().contains("handle") ? L.t("Ця адреса вже зайнята")
                        : status == EdgeClient.STATUS_NETWORK ? L.t("Немає з'єднання з сервером")
                        : (channel ? L.t("Не вдалося створити канал") : L.t("Не вдалося створити групу")));
            }
        };
        if (channel) {
            boolean pub = swPublic != null && swPublic.isChecked();
            EdgeClient.action(EdgeClient.FN_CHAT, "create-channel", cb,
                    "name", name,
                    "description", desc.isEmpty() ? null : desc,
                    "avatarUrl", avatarUrl,
                    "isPublic", pub,
                    "handle", pub ? inHandle.getText().toString().trim() : null,
                    "subscriberIds", ids);
        } else {
            EdgeClient.action(EdgeClient.FN_CHAT, "create-group", cb,
                    "name", name,
                    "participantIds", ids,
                    "description", desc.isEmpty() ? null : desc,
                    "avatarUrl", avatarUrl);
        }
    }

    private void setLoading(boolean on) {
        int full = ((View) cta.getParent()).getWidth();
        int from = cta.getWidth(), to = on ? cta.getHeight() : full;
        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofInt(from, to);
        va.setDuration(on ? 320 : 380);
        va.setInterpolator(on ? EASE : SOFT);
        va.addUpdateListener(an -> {
            cta.getLayoutParams().width = (int) an.getAnimatedValue();
            cta.requestLayout();
        });
        va.start();
        ctaInner.animate().alpha(on ? 0f : 1f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
        ctaProgress.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on) {
            ctaProgress.setAlpha(0f);
            ctaProgress.animate().alpha(1f).setStartDelay(160).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        }
    }

    private void success(Chat chat) {
        ctaProgress.setVisibility(View.GONE);
        ctaCheck.setVisibility(View.VISIBLE);
        ctaCheck.setScaleX(0.2f);
        ctaCheck.setScaleY(0.2f);
        ctaCheck.setRotation(-45f);
        ctaCheck.animate().scaleX(1f).scaleY(1f).rotation(0f).setDuration(460).setInterpolator(SPRING).start();
        cta.animate().scaleX(1.12f).scaleY(1.12f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).withEndAction(() ->
                cta.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start()).start();
        ui.postDelayed(() -> closeSheet(() -> host.onCreated(chat)), 620);
    }

    // ── закриття / назад ──

    private void onBack() {
        if (busy) return;
        if (sheetRoot != null && step == 2) { goStep(1); return; }
        closeSheet(null);
    }

    private void closeSheet(Runnable after) {
        if (sheetRoot == null || closingSheet) return;
        closingSheet = true;
        hideKeyboard();
        if (sheetBack != null) { sheetBack.remove(); sheetBack = null; }
        if (imeWatcher != null) {
            sheetRoot.getViewTreeObserver().removeOnGlobalLayoutListener(imeWatcher);
            imeWatcher = null;
        }
        ui.removeCallbacks(handleCheck);
        ui.removeCallbacks(searchRun);
        FrameLayout root = sheetRoot;
        sheetDim.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        sheet.animate().translationY(sheet.getHeight() + dp(40)).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE)
                .withEndAction(() -> {
                    ViewGroup p = (ViewGroup) root.getParent();
                    if (p != null) p.removeView(root);
                    sheetRoot = null;
                    inName = inDesc = inHandle = inSearch = null;
                    listBox = null;
                    handleCapsule = null;
                    if (after != null) after.run();
                }).start();
    }

    /** Клавіатура: піднімаємо низ шторки на її висоту (вікно без меж, тож adjustResize тут не працює). */
    private void watchIme() {
        imeWatcher = () -> {
            WindowInsetsCompat wi = ViewCompat.getRootWindowInsets(decor());
            int ime = 0, nav = 0;
            if (wi != null) {
                ime = wi.getInsets(WindowInsetsCompat.Type.ime()).bottom;
                nav = com.linkup.linkupmobile.utils.SafeArea.of(wi).bottom;
            }
            int pad = Math.max(ime, nav);
            if (sheetBody != null && sheetBody.getPaddingBottom() != pad) sheetBody.setPadding(0, 0, 0, pad);
        };
        sheetRoot.getViewTreeObserver().addOnGlobalLayoutListener(imeWatcher);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && sheetRoot != null) imm.hideSoftInputFromWindow(sheetRoot.getWindowToken(), 0);
        View f = a.getCurrentFocus();
        if (f != null) f.clearFocus();
    }

    // ═════════════════════════ Дрібниці ═════════════════════════

    private OnBackPressedCallback back(Runnable r) {
        OnBackPressedCallback cb = new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { r.run(); }
        };
        if (a instanceof ComponentActivity) ((ComponentActivity) a).getOnBackPressedDispatcher().addCallback(cb);
        return cb;
    }

    /** Градієнтна плитка з білою іконкою (як .cc-header-chip). */
    private View iconTile(int icon, int size, int radius, int iconSize) {
        FrameLayout tile = new FrameLayout(a);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{accentEnd, accent});
        g.setCornerRadius(dp(radius));
        tile.setBackground(g);
        tile.setElevation(dp(5));
        ImageView ic = new ImageView(a);
        ic.setImageResource(icon);
        ic.setColorFilter(Color.WHITE);
        tile.addView(ic, new FrameLayout.LayoutParams(dp(iconSize), dp(iconSize), Gravity.CENTER));
        return tile;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(col(color));
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(2), 1f);
        if (bold) t.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        return t;
    }

    /** Підпис секції великими літерами (як .cc-caption). */
    private TextView caption(String s) {
        TextView t = text(s.toUpperCase(L.locale()), 11, R.color.lu_text_muted, true);
        t.setLetterSpacing(0.08f);
        return t;
    }

    private EditText field(String hint, boolean multi) {
        EditText e = new EditText(a, null, 0, R.style.LuEditField_Code);
        e.setHint(hint);
        e.setBackgroundResource(R.drawable.lu_input_field);
        e.setPadding(dp(18), 0, dp(18), 0);
        if (multi) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setGravity(Gravity.TOP | Gravity.START);
            e.setMinHeight(dp(96));
            e.setMaxLines(5);
            e.setPadding(dp(18), dp(15), dp(18), dp(15));
        }
        return e;
    }

    private static TextWatcher watcher(Runnable r) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { r.run(); }
        };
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
        return com.linkup.linkupmobile.utils.Glass.frost(a, g);
    }

    private Drawable ripple(int radius, int fill) {
        GradientDrawable content = round(fill, radius);
        GradientDrawable mask = round(Color.WHITE, radius);
        return new RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, 0x22)), content, mask);
    }

    /** Легке "натискання": елемент трохи стискається під пальцем. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void press(View v) {
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start();
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(SPRING).start();
                    break;
            }
            return false;
        });
    }

    private void shake(View v) {
        v.setTranslationX(0f);
        ObjectAnimator.ofFloat(v, View.TRANSLATION_X, 0, -dp(9), dp(9), -dp(6), dp(6), -dp(3), 0).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).start();
    }
}
