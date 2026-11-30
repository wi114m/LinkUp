package com.linkup.linkupmobile.ui.settings;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.model.User;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.data.repository.SettingsRepository;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Perf;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * LinkUp Premium: статус, тарифи (рік / місяць / студентський / сімейний / «Засновник» / подарунок),
 * оплата через Google Play (сервер перевіряє кожну покупку), сімейний план, історія оплат і повне порівняння Free / Premium.
 * Право на Premium перевіряє лише сервер (billing) — екран тільки показує й надсилає вибір.
 */
public class PremiumActivity extends AppCompatActivity {

    private static final Interpolator SPRING = com.linkup.linkupmobile.utils.Motion.POP;
    private static final Interpolator SOFT = new PathInterpolator(0.25f, 1.1f, 0.35f, 1f);
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final int GOLD_A = 0xFFF6D365, GOLD_B = 0xFFE58E26, GREEN = 0xFF2ECC71, RED = 0xFFFF6B6B;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", L.locale());

    private final Handler ui = new Handler(Looper.getMainLooper());
    private float d;
    private int accent, accentEnd;
    private FrameLayout root;
    private LinearLayout content;
    private ScrollView scroll;
    private View ctaBar, loading, topBar;
    private FrameLayout cta;
    private TextView ctaText, ctaSub;
    private ProgressBar ctaProgress;
    private Insets bars = Insets.NONE;

    private JsonObject st = new JsonObject(), plans = new JsonObject();
    private JsonArray payments = new JsonArray();
    private boolean giftMode;
    private String selPlan = "yearly", giftPlan = "gift_12";
    private Person giftTo;
    private boolean busy;

    private int dp(float v) { return Math.round(v * d); }

    private int col(int r) { return getColor(r); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        com.linkup.linkupmobile.utils.EdgeToEdge.apply(this); // справжні відступи системних панелей
        super.onCreate(savedInstanceState);
        d = getResources().getDisplayMetrics().density;
        accent = LuTheme.accent(this);
        accentEnd = LuTheme.accentEnd(this);

        root = new FrameLayout(this);
        root.setBackgroundColor(col(R.color.lu_bg_solid));
        getLayoutInflater().inflate(R.layout.view_lu_background, root, true);
        com.linkup.linkupmobile.utils.AppPrefs.applyDoodles(root);

        scroll = new ScrollView(this);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), 0, dp(16), dp(24));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        topBar = buildTopBar();
        root.addView(topBar, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        ctaBar = buildCtaBar();
        root.addView(ctaBar, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        ctaBar.setVisibility(View.GONE);

        // скелет екрана — поки немає ні збережених, ні свіжих даних
        loading = com.linkup.linkupmobile.ui.custom.Skeleton.cards(this, 250, 340, 220);
        content.addView(loading);
        setContentView(root);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            bars = com.linkup.linkupmobile.utils.SafeArea.of(insets);
            topBar.setPadding(dp(8), bars.top + dp(4), dp(16), dp(8));
            content.setPadding(dp(16), bars.top + dp(64), dp(16), bars.bottom + dp(130));
            ctaBar.setPadding(dp(16), dp(18), dp(16), bars.bottom + dp(14));
            return insets;
        });
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { finish(); }
        });
        load();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }

    // ═════════════════════════ Дані ═════════════════════════

    private boolean rendered;

    /** Дані Premium: миттєво зі збереженого, потім свіжі з сервера (рендер — один раз на кадр). */
    private void load() {
        SettingsRepository.cached("billing", "status", r -> { st = r; scheduleRender(); }, e -> {
            if (st.size() == 0) {
                com.linkup.linkupmobile.ui.custom.Skeleton.dismiss(loading);
                content.removeAllViews();
                content.addView(note(e));
            }
        });
        SettingsRepository.cached("billing", "plans", r -> { plans = r; scheduleRender(); }, e -> { });
        SettingsRepository.cached("billing", "history", r -> { payments = EdgeClient.arr(r, "payments"); scheduleRender(); }, e -> { });
    }

    private final Runnable renderRun = () -> {
        if (isFinishing() || st.size() == 0) return;
        loading.setVisibility(View.GONE);
        render();
    };

    private void scheduleRender() {
        ui.removeCallbacks(renderRun);
        ui.post(renderRun);
    }

    private boolean premium() { return EdgeClient.bool(st, "premium"); }

    private String plan() { return EdgeClient.str(st, "plan"); }

    private boolean lifetime() { return EdgeClient.bool(st, "lifetime"); }

    private boolean canceled() { return EdgeClient.bool(st, "cancelAtPeriodEnd") || "canceled".equals(EdgeClient.str(st, "status")); }

    /** Чи може людина зараз купити план для себе. */
    private boolean canBuySelf() {
        if (lifetime()) return false;
        if (!premium()) return true;
        String p = plan();
        return canceled() || "trial".equals(p) || "gift".equals(p) || "admin".equals(p);
    }

    private JsonObject planById(String id) {
        for (JsonElement e : EdgeClient.arr(plans, "plans")) {
            JsonObject p = e.getAsJsonObject();
            if (id.equals(EdgeClient.str(p, "id"))) return p;
        }
        return null;
    }

    private int amount(String id) {
        switch (id) {
            case "yearly": return 32;
            case "family": return 6;
            case "founder": return 50;
            case "student": return 2;
            default: return 3; // monthly
        }
    }

    private String price(String plan) {
        return "$" + amount(plan);
    }

    // ═════════════════════════ Екран ═════════════════════════

    private void render() {
        content.removeAllViews();
        content.addView(hero());
        JsonObject fam = EdgeClient.obj(st, "family");
        if (fam != null) content.addView(familyCard(fam));
        content.addView(buyCard());
        content.addView(benefits());
        content.addView(profileCard());
        content.addView(freeCard());
        if (payments.size() > 0) content.addView(historyCard());
        TextView foot = text(L.t("Оплата через Google Play. Підписку можна скасувати будь-коли в Google Play — Premium діятиме до кінця оплаченого періоду. Після закінчення нічого не зникає: просто знову діють ліміти Free."),
                12, R.color.lu_text_muted, false);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(dp(12), dp(18), dp(12), 0);
        content.addView(foot);
        updateCta();
        if (rendered) return; // оновлення з сервера — без повторної появи
        rendered = true;
        for (int i = 0; i < content.getChildCount(); i++) {
            View c = content.getChildAt(i);
            c.setAlpha(0f);
            c.setTranslationY(dp(24));
            c.animate().alpha(1f).translationY(0f).setStartDelay(i * 60L).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE).start();
        }
    }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.lu_ic_back);
        back.setColorFilter(col(R.color.lu_text_primary));
        back.setPadding(dp(11), dp(11), dp(11), dp(11));
        GradientDrawable bb = new GradientDrawable();
        bb.setShape(GradientDrawable.OVAL);
        bb.setColor(col(R.color.lu_g_fa));
        back.setBackground(new RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, 0x30)), bb, null));
        back.setElevation(dp(2));
        back.setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        bar.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView t = text("LinkUp Premium", 19, R.color.lu_text_primary, false);
        t.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(12));
        bar.addView(t, tl);
        return bar;
    }

    // ── Шапка зі статусом ──

    private View hero() {
        boolean premium = premium();
        String plan = plan();
        boolean trial = premium && "trial".equals(plan);
        FrameLayout card = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                premium ? new int[]{GOLD_A, GOLD_B} : new int[]{accentEnd, accent});
        bg.setCornerRadius(dp(30));
        card.setBackground(bg);
        card.setElevation(dp(10));
        card.setClipToOutline(true);

        // блиск, що пробігає по картці
        View shine = new View(this);
        shine.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.TRANSPARENT, 0x40FFFFFF, Color.TRANSPARENT}));
        shine.setRotation(18f);
        card.addView(shine, new FrameLayout.LayoutParams(dp(90), dp(420), Gravity.CENTER_VERTICAL));
        if (!Perf.isLowEnd(this)) {
            shine.setTranslationX(-dp(200));
            ObjectAnimator sh = ObjectAnimator.ofFloat(shine, View.TRANSLATION_X, -dp(200), dp(560));
            sh.setDuration(2600);
            sh.setStartDelay(600);
            sh.setRepeatCount(ValueAnimator.INFINITE);
            sh.setInterpolator(EASE);
            sh.start();
            card.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(@NonNull View v) { }
                @Override public void onViewDetachedFromWindow(@NonNull View v) { sh.cancel(); }
            });
        } else shine.setVisibility(View.GONE);

        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);
        in.setGravity(Gravity.CENTER_HORIZONTAL);
        in.setPadding(dp(20), dp(24), dp(20), dp(20));
        card.addView(in, new FrameLayout.LayoutParams(-1, -2));

        FrameLayout crown = new FrameLayout(this);
        GradientDrawable cb = new GradientDrawable();
        cb.setShape(GradientDrawable.OVAL);
        cb.setColor(0x33FFFFFF);
        cb.setStroke(dp(1.5f), 0x66FFFFFF);
        crown.setBackground(cb);
        ImageView ci = new ImageView(this);
        ci.setImageResource(R.drawable.lu_ic_crown);
        ci.setColorFilter(Color.WHITE);
        crown.addView(ci, new FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER));
        in.addView(crown, new LinearLayout.LayoutParams(dp(72), dp(72)));
        crown.setScaleX(0.3f);
        crown.setScaleY(0.3f);
        crown.setRotation(-30f);
        crown.animate().scaleX(1f).scaleY(1f).rotation(0f).setStartDelay(150).setDuration(700).setInterpolator(SPRING).start();
        if (!Perf.isLowEnd(this)) {
            ObjectAnimator bob = ObjectAnimator.ofFloat(ci, View.TRANSLATION_Y, 0, -dp(3));
            bob.setDuration(1500);
            bob.setRepeatMode(ValueAnimator.REVERSE);
            bob.setRepeatCount(ValueAnimator.INFINITE);
            bob.start();
        }

        TextView head = text(premium ? (trial ? L.t("Пробний Premium") : lifetime() ? L.t("Засновник LinkUp") : L.t("Premium активний"))
                : L.t("Безкоштовний план"), 24, R.color.lu_g_ff, false);
        head.setTextColor(Color.WHITE);
        head.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
        head.setGravity(Gravity.CENTER);
        head.setPadding(0, dp(14), 0, dp(4));
        in.addView(head);

        String until = EdgeClient.str(st, "until");
        String line;
        if (lifetime()) line = L.t("Назавжди — дякуємо, що підтримали LinkUp на старті!");
        else if (premium && until != null) {
            String when = date(until);
            if (trial) line = L.t("Пробний період до") + " " + when;
            else if (canceled()) line = L.t("Діє до") + " " + when + " · " + L.t("без продовження");
            else if ("gift".equals(plan) || "admin".equals(plan)) line = L.t("Діє до") + " " + when;
            else line = L.t("Наступне списання") + " " + when;
        } else line = L.t("Оформлення профілю, великі файли й нагадування без ліміту");
        TextView l = text(line, 13.5f, R.color.lu_g_ff, false);
        l.setTextColor(0xEFFFFFFF);
        l.setGravity(Gravity.CENTER);
        in.addView(l);

        if (premium && plan != null && !trial) {
            TextView pill = text(planTitle(plan), 12, R.color.lu_g_ff, true);
            pill.setTextColor(Color.WHITE);
            pill.setPadding(dp(12), dp(5), dp(12), dp(6));
            pill.setBackground(round(0x33FFFFFF, dp(14)));
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-2, -2);
            pl.topMargin = dp(12);
            in.addView(pill, pl);
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2);
        al.topMargin = dp(18);
        in.addView(actions, al);

        boolean trialUsed = EdgeClient.bool(st, "trialUsed");
        int days = EdgeClient.integer(st, "trialDays") > 0 ? EdgeClient.integer(st, "trialDays") : 7;
        if (!premium && !trialUsed) {
            actions.addView(heroButton(String.format(L.locale(), L.t("Спробувати %d днів безкоштовно"), days), true, this::startTrial));
        } else if (premium) {
            actions.addView(heroButton(L.t("Оформлення профілю"), true, () -> {
                setResult(RESULT_FIRST_USER);
                finish();
            }));
            boolean manageable = !lifetime() && !trial && !"admin".equals(plan) && !"gift".equals(plan)
                    && EdgeClient.str(st, "familyOwner") == null;
            boolean google = "google".equals(EdgeClient.str(st, "provider"));
            if (manageable && google) actions.addView(heroButton(L.t("Керувати"), false, this::manageInPlay));
            else if (manageable && !canceled()) actions.addView(heroButton(L.t("Скасувати"), false, this::confirmCancel));
            else if (manageable && !"liqpay".equals(EdgeClient.str(st, "provider"))) actions.addView(heroButton(L.t("Відновити"), false, () ->
                    act("resume", L.t("Підписку відновлено"))));
        }
        if (!premium && trialUsed) {
            TextView used = text("✓ " + L.t("Пробний період уже використано"), 12.5f, R.color.lu_g_ff, true);
            used.setTextColor(0xE6FFFFFF);
            used.setPadding(dp(12), dp(6), dp(12), dp(7));
            used.setBackground(round(0x26FFFFFF, dp(14)));
            actions.addView(used);
        }
        return wrap(card, 4);
    }

    private TextView heroButton(String t, boolean primary, Runnable r) {
        TextView b = text(t, 14, R.color.lu_text_primary, true);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(primary ? (premium() ? GOLD_B : accent) : Color.WHITE);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), round(primary ? Color.WHITE : 0x33FFFFFF, dp(22)), null));
        b.setPadding(dp(18), 0, dp(18), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(42));
        lp.setMargins(dp(4), 0, dp(4), 0);
        b.setLayoutParams(lp);
        press(b);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    // ── Вибір тарифу ──

    private LinearLayout planBox;

    private View buyCard() {
        LinearLayout card = section(null);
        Segmented seg = new Segmented(new String[]{L.t("Для себе"), L.t("У подарунок")}, i -> {
            giftMode = i == 1;
            fillPlans(true);
            updateCta();
        });
        card.addView(seg.view, new LinearLayout.LayoutParams(-1, dp(44)));
        seg.select(giftMode ? 1 : 0, false);
        planBox = new LinearLayout(this);
        planBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, -2);
        pl.topMargin = dp(14);
        card.addView(planBox, pl);
        fillPlans(false);
        JsonObject play = EdgeClient.obj(plans, "play");
        return card;
    }

    private void fillPlans(boolean animate) {
        planBox.removeAllViews();
        if (giftMode) {
            planBox.addView(giftRecipientRow());
            TextView cap = caption(L.t("Термін подарунка"));
            cap.setPadding(dp(4), dp(16), dp(4), dp(8));
            planBox.addView(cap);
            LinearLayout row = new LinearLayout(this);
            String[] ids = {"gift_1", "gift_3", "gift_12"};
            String[] names = {L.t("1 місяць"), L.t("3 місяці"), L.t("12 місяців")};
            for (int i = 0; i < ids.length; i++) {
                final String id = ids[i];
                LinearLayout c = new LinearLayout(this);
                c.setOrientation(LinearLayout.VERTICAL);
                c.setGravity(Gravity.CENTER);
                c.setPadding(dp(8), dp(14), dp(8), dp(14));
                boolean on = id.equals(giftPlan);
                c.setBackground(choiceBg(on, dp(18)));
                c.addView(text(names[i], 13, R.color.lu_text_secondary, true));
                TextView pr = text(price(id), 17, R.color.lu_text_primary, true);
                pr.setPadding(0, dp(4), 0, 0);
                c.addView(pr);
                if ("gift_3".equals(id)) {
                    TextView s = text("−9%", 11, R.color.lu_text_primary, true);
                    s.setTextColor(GREEN);
                    c.addView(s);
                } else if ("gift_12".equals(id)) {
                    TextView s = text("−33%", 11, R.color.lu_text_primary, true);
                    s.setTextColor(GREEN);
                    c.addView(s);
                }
                press(c);
                c.setOnClickListener(v -> {
                    giftPlan = id;
                    fillPlans(false);
                    updateCta();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (i > 0) lp.setMarginStart(dp(8));
                row.addView(c, lp);
            }
            planBox.addView(row);
        } else if (!canBuySelf()) {
            planBox.addView(note(lifetime() ? L.t("У вас довічний Premium — купувати більше нічого не треба. Можна подарувати Premium другу!")
                    : L.t("Ваша підписка активна. Щоб змінити план, спершу скасуйте продовження — новий план почнеться після поточного періоду. А ще можна подарувати Premium другу.")));
        } else {
            boolean student = EdgeClient.bool(st, "studentEligible");
            int left = plans.has("founderLeft") ? EdgeClient.integer(plans, "founderLeft") : 1000;

            planBox.addView(planCard("yearly", L.t("Рік"), price("yearly") + "|" + L.t("на рік"), L.t("Економія 11% проти помісячної оплати"), L.t("Найвигідніше"), true, null));
            planBox.addView(planCard("monthly", L.t("Місяць"), price("monthly") + "|" + L.t("на місяць"), L.t("Без зобов'язань"), null, true, null));
            planBox.addView(planCard("student", L.t("Студентський"), price("student") + "|" + L.t("на місяць"),
                    student ? L.t("Університетську пошту підтверджено") : L.t("Потрібна пошта університету (.edu, .edu.ua…)"), null, student,
                    student ? null : L.t("Вкажіть університетську пошту в налаштуваннях акаунта")));
            planBox.addView(planCard("family", L.t("Сімейний"), price("family") + "|" + L.t("на місяць"), L.t("До 4 людей · по $1.50 за людину"), null, true, null));
            planBox.addView(planCard("founder", L.t("Засновник"), price("founder") + "|" + L.t("разово"),
                    left > 0 ? String.format(L.locale(), L.t("Назавжди · залишилось %1$d з %2$d"), left, 1000) : L.t("Усі місця розібрано"),
                    "✦ " + L.t("Особливий бейдж"), left > 0, left > 0 ? null : L.t("Місця «Засновника» закінчились")));

            if (!isEnabledPlan(selPlan)) selPlan = "yearly";
            highlightPlans();
        }
        if (animate) {
            for (int i = 0; i < planBox.getChildCount(); i++) {
                View c = planBox.getChildAt(i);
                c.setAlpha(0f);
                c.setTranslationX(dp(giftMode ? 30 : -30));
                c.animate().alpha(1f).translationX(0f).setStartDelay(i * 40L).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SOFT).start();
            }
        }
    }

    private boolean isEnabledPlan(String id) {
        for (int i = 0; i < planBox.getChildCount(); i++) {
            View v = planBox.getChildAt(i);
            if (id.equals(v.getTag())) return v.isEnabled();
        }
        return false;
    }

    private View planCard(String id, String title, String price, String sub, String badge, boolean enabled, String why) {
        FrameLayout outer = new FrameLayout(this);
        outer.setTag(id);
        outer.setEnabled(enabled);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(14), dp(14), dp(14));
        FrameLayout radio = new FrameLayout(this);
        ImageView tick = new ImageView(this);
        tick.setImageResource(R.drawable.lu_ic_check);
        tick.setColorFilter(Color.WHITE);
        radio.addView(tick, new FrameLayout.LayoutParams(dp(13), dp(13), Gravity.CENTER));
        row.addView(radio, new LinearLayout.LayoutParams(dp(24), dp(24)));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text(title, 16, R.color.lu_text_primary, true));
        if (badge != null) {
            TextView b = text(badge, 10.5f, R.color.lu_g_ff, true);
            b.setTextColor(Color.WHITE);
            b.setPadding(dp(8), dp(3), dp(8), dp(4));
            b.setBackground("founder".equals(id)
                    ? new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{GOLD_A, GOLD_B}) {{ setCornerRadius(dp(10)); }}
                    : gradient(dp(10)));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
            bl.setMarginStart(dp(8));
            top.addView(b, bl);
        }
        t.addView(top);
        TextView s = text(why != null ? why : sub, 12.5f, R.color.lu_text_secondary, false);
        s.setPadding(0, dp(3), 0, 0);
        if (why != null) s.setTextColor(col(R.color.lu_text_muted));
        t.addView(s);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(12));
        tl.setMarginEnd(dp(8));
        row.addView(t, tl);
        String[] pp = price.split("\\|", 2);
        LinearLayout pr = new LinearLayout(this);
        pr.setOrientation(LinearLayout.VERTICAL);
        pr.setGravity(Gravity.END);
        TextView big = text(pp[0], 17, R.color.lu_text_primary, true);
        pr.addView(big);
        TextView small = text(pp.length > 1 ? pp[1] : "", 11, R.color.lu_text_muted, false);
        small.setGravity(Gravity.END);
        pr.addView(small);
        row.addView(pr);
        outer.addView(row, new FrameLayout.LayoutParams(-1, -2));
        outer.setAlpha(enabled ? 1f : 0.55f);
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(-1, -2);
        ol.bottomMargin = dp(8);
        outer.setLayoutParams(ol);
        press(outer);
        outer.setOnClickListener(v -> {
            if (!enabled) { shake(v); toast(why != null ? why : ""); return; }
            if (id.equals(selPlan)) return;
            selPlan = id;
            highlightPlans();
            updateCta();
            radio.setScaleX(0.4f);
            radio.setScaleY(0.4f);
            radio.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start();
        });
        return outer;
    }

    private void highlightPlans() {
        for (int i = 0; i < planBox.getChildCount(); i++) {
            View v = planBox.getChildAt(i);
            if (!(v.getTag() instanceof String)) continue;
            boolean on = v.getTag().equals(selPlan);
            v.setBackground(choiceBg(on, dp(20)));
            FrameLayout radio = (FrameLayout) ((ViewGroup) ((ViewGroup) v).getChildAt(0)).getChildAt(0);
            GradientDrawable g;
            if (on) {
                g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, "founder".equals(selPlan) ? new int[]{GOLD_A, GOLD_B} : new int[]{accentEnd, accent});
                g.setShape(GradientDrawable.OVAL);
            } else {
                g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setStroke(dp(1.8f), col(R.color.lu_k_1f));
            }
            radio.setBackground(g);
            radio.getChildAt(0).setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private Drawable choiceBg(boolean on, int r) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(r);
        g.setColor(on ? ColorUtils.setAlphaComponent(accent, 0x14) : col(R.color.lu_k_0a));
        g.setStroke(dp(on ? 2 : 1), on ? accent : col(R.color.lu_k_0f));
        return new RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, 0x22)), g, null);
    }

    private View giftRecipientRow() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setBackground(choiceBg(giftTo != null, dp(20)));
        if (giftTo != null) {
            row.addView(avatar(giftTo.name, giftTo.avatar, 44), new LinearLayout.LayoutParams(dp(44), dp(44)));
        } else {
            FrameLayout ic = new FrameLayout(this);
            ic.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFFFF8FB1, 0xFFE84393}) {{ setShape(OVAL); }});
            ImageView i = new ImageView(this);
            i.setImageResource(R.drawable.lu_ic_person_w);
            i.setColorFilter(Color.WHITE);
            ic.addView(i, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
            row.addView(ic, new LinearLayout.LayoutParams(dp(44), dp(44)));
        }
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(text(giftTo != null ? giftTo.name : L.t("Кому подарувати?"), 15.5f, R.color.lu_text_primary, true));
        t.addView(text(giftTo != null ? L.t("Отримає Premium одразу після оплати") : L.t("Оберіть друга з чатів або знайдіть за ~тегом"),
                12.5f, R.color.lu_text_secondary, false));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(12));
        row.addView(t, tl);
        ImageView ch = new ImageView(this);
        ch.setImageResource(R.drawable.lu_ic_chevron);
        ch.setColorFilter(col(R.color.lu_text_muted));
        row.addView(ch, new LinearLayout.LayoutParams(dp(16), dp(16)));
        press(row);
        row.setOnClickListener(v -> new PeoplePicker(L.t("Подарувати Premium"), p -> {
            giftTo = p;
            fillPlans(false);
            updateCta();
        }).show());
        return row;
    }

    // ── Нижня кнопка оплати ──

    private View buildCtaBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{col(R.color.lu_bg_solid), col(R.color.lu_bg_solid), Color.TRANSPARENT}));
        cta = new FrameLayout(this);
        cta.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), gradient(dp(28)), null));
        cta.setElevation(dp(10));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setGravity(Gravity.CENTER);
        ctaText = text("", 16.5f, R.color.lu_g_ff, true);
        ctaText.setTextColor(Color.WHITE);
        ctaText.setGravity(Gravity.CENTER);
        tx.addView(ctaText);
        ctaSub = text("", 11.5f, R.color.lu_g_ff, false);
        ctaSub.setTextColor(0xD9FFFFFF);
        ctaSub.setGravity(Gravity.CENTER);
        ctaSub.setPadding(0, dp(2), 0, 0);
        tx.addView(ctaSub);
        cta.addView(tx, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        ctaProgress = new ProgressBar(this);
        ctaProgress.setIndeterminateTintList(ColorStateList.valueOf(Color.WHITE));
        ctaProgress.setVisibility(View.GONE);
        cta.addView(ctaProgress, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        press(cta);
        cta.setOnClickListener(v -> checkout());
        bar.addView(cta, new LinearLayout.LayoutParams(-1, dp(60)));
        return bar;
    }

    private void updateCta() {
        boolean show = giftMode || canBuySelf();
        if (show != (ctaBar.getVisibility() == View.VISIBLE)) {
            if (show) {
                ctaBar.setVisibility(View.VISIBLE);
                ctaBar.setTranslationY(dp(120));
                ctaBar.animate().translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SOFT).start();
            } else {
                ctaBar.animate().translationY(dp(140)).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE)
                        .withEndAction(() -> ctaBar.setVisibility(View.GONE)).start();
            }
        }
        if (!show) return;
        if (giftMode) {
            ctaText.setText(L.t("Подарувати за") + " " + price(giftPlan));
            ctaSub.setText(giftTo != null ? giftTo.name : L.t("Спершу оберіть, кому"));
            cta.setAlpha(giftTo != null ? 1f : 0.6f);
        } else {
            boolean recurring = !"founder".equals(selPlan);
            ctaText.setText(L.t("Оформити за") + " " + price(selPlan));
            ctaSub.setText(recurring ? planTitle(selPlan) + " · " + L.t("скасувати можна будь-коли") : L.t("Разовий платіж · Premium назавжди"));
            cta.setAlpha(1f);
        }
    }

    private void checkout() {
        if (busy) return;
        String plan = giftMode ? giftPlan : selPlan;
        if (giftMode && giftTo == null) {
            shake(cta);
            new PeoplePicker(L.t("Подарувати Premium"), p -> { giftTo = p; fillPlans(false); updateCta(); }).show();
            return;
        }

        setBusy(true);
        final String recipient = giftMode ? giftTo.id : null;
        Object[] kv = recipient != null ? new Object[]{"plan", plan, "recipientId", recipient} : new Object[]{"plan", plan};

        // Звертаємося до сервера за лінком на оплату (замість play-check)
        SettingsRepository.call("billing", "checkout-bmac", r -> {
            setBusy(false);
            String url = EdgeClient.str(r, "url");
            if (url != null) {
                Intent intent = new Intent(this, PaymentActivity.class);
                intent.putExtra(PaymentActivity.EXTRA_URL, url);
                // BMAC дозволяє Redirect URL (якщо налаштуєте, наприклад: linkup.app/success)
                intent.putExtra(PaymentActivity.EXTRA_RESULT_URL, "https://linkup.app/success");
                bmacPaymentLauncher.launch(intent);
            } else {
                shake(cta);
                toast(L.t("Не вдалося створити платіж"));
            }
        }, err -> {
            setBusy(false);
            shake(cta);
            toast(human(err));
        }, kv);
    }

    /** Підписку з Google Play скасовують і змінюють у самому Google Play. */
    private void manageInPlay() {
        // Google Play Billing поки прибрано — просто сторінка підписок у Google Play
        String url = "https://play.google.com/store/account/subscriptions?package=" + getPackageName();
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
        } catch (Exception e) {
            toast(L.t("Не вдалося відкрити Google Play"));
        }
    }

    private void setBusy(boolean on) {
        busy = on;
        ctaProgress.setVisibility(on ? View.VISIBLE : View.GONE);
        ((View) ctaText.getParent()).animate().alpha(on ? 0f : 1f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
    }

    private static int successCount(JsonArray ps) {
        int n = 0;
        for (JsonElement e : ps) if (e.isJsonObject() && "success".equals(EdgeClient.str(e.getAsJsonObject(), "status"))) n++;
        return n;
    }

    // ── Дії ──

    private void startTrial() {
        View ov = overlay(L.t("Вмикаємо Premium…"));
        SettingsRepository.call("billing", "start-trial", r -> {
            st = r;
            dismissOverlay(ov);
            celebrate(L.t("Premium на 7 днів увімкнено!"));
            render();
        }, err -> {
            dismissOverlay(ov);
            toast(human(err));
            load();
        });
    }

    private void confirmCancel() {
        com.linkup.linkupmobile.utils.Glass.dialog(new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(L.t("Скасувати продовження?"))
                .setMessage(L.t("Premium діятиме до кінця оплаченого періоду, а потім ви повернетесь на Free. Нічого не зникне."))
                .setNegativeButton(L.t("Залишити"), null)
                .setPositiveButton(L.t("Так, скасувати"), (dlg, w) -> act("cancel", L.t("Продовження скасовано")))
                .show());
    }

    private void act(String action, String ok, Object... kv) {
        View ov = overlay(null);
        SettingsRepository.call("billing", action, r -> {
            st = r;
            dismissOverlay(ov);
            toast(ok);
            render();
        }, err -> {
            dismissOverlay(ov);
            toast(human(err));
        }, kv);
    }

    private static String human(String e) {
        if (e == null) return L.t("Щось пішло не так");
        if (e.contains("TRIAL_USED")) return L.t("Пробний період можна активувати лише один раз");
        if (e.contains("ALREADY_PREMIUM")) return L.t("У вас уже є Premium");
        if (e.contains("BILLING_NOT_CONFIGURED")) return L.t("Оплата ще налаштовується — зовсім скоро!");
        if (e.contains("STUDENT_EMAIL_REQUIRED")) return L.t("Студентський план — лише для пошти університету");
        if (e.contains("FOUNDER_SOLD_OUT")) return L.t("Місця «Засновника» закінчились");
        if (e.contains("ALREADY_SUBSCRIBED")) return L.t("У вас уже є активна підписка");
        if (e.contains("ALREADY_LIFETIME")) return L.t("У вас уже довічний Premium");
        if (e.contains("GIFT_SELF")) return L.t("Подарунок не можна зробити собі");
        if (e.contains("FAMILY_FULL")) return L.t("У сімейному плані вже 4 людини");
        if (e.contains("NOT_FAMILY_OWNER")) return L.t("Керувати може лише власник сімейного плану");
        if (e.contains("CHECKOUT_REQUIRED")) return L.t("Оформіть підписку знову");
        if (e.contains("PLAY_NOT_CONFIGURED")) return L.t("Оплата через Google Play вмикається — зовсім скоро");
        if (e.contains("MANAGE_IN_PLAY")) return L.t("Цією підпискою керують у Google Play");
        if (e.contains("PURCHASE_OF_OTHER_ACCOUNT")) return L.t("Ця покупка належить іншому акаунту LinkUp");
        if (e.contains("GIFT_RECIPIENT_INVALID")) return L.t("Отримувача подарунка не знайдено — гроші повернуто");
        return SettingsRepository.human(0, e);
    }

    // ── Сімейний план ──

    private View familyCard(JsonObject fam) {
        boolean owner = "owner".equals(EdgeClient.str(fam, "role"));
        LinearLayout card = section(L.t("Сімейний план"));
        if (!owner) {
            JsonObject o = EdgeClient.obj(fam, "owner");
            LinearLayout row = personRow(o != null ? EdgeClient.str(o, "name") : "LinkUp", o != null ? EdgeClient.str(o, "avatarUrl") : null,
                    L.t("Ділиться з вами своїм Premium"), null);
            card.addView(row);
            TextView leave = text(L.t("Вийти із сімейного плану"), 14, R.color.lu_text_primary, true);
            leave.setTextColor(RED);
            leave.setGravity(Gravity.CENTER);
            leave.setPadding(0, dp(12), 0, dp(4));
            leave.setOnClickListener(v -> com.linkup.linkupmobile.utils.Glass.dialog(new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle(L.t("Вийти із сімейного плану?"))
                    .setMessage(L.t("Premium від сімейного плану для вас вимкнеться."))
                    .setNegativeButton(L.t("Залишитись"), null)
                    .setPositiveButton(L.t("Вийти"), (dlg, w) -> act("family-leave", L.t("Ви вийшли із сімейного плану")))
                    .show()));
            card.addView(leave);
            return card;
        }
        JsonArray members = EdgeClient.arr(fam, "members");
        int seats = EdgeClient.integer(fam, "seats") > 0 ? EdgeClient.integer(fam, "seats") : 3;
        TextView sub = text(L.t("Місць зайнято") + ": " + members.size() + " / " + seats + "  ·  " + L.t("ви — власник"), 12.5f, R.color.lu_text_secondary, false);
        sub.setPadding(dp(4), 0, dp(4), dp(10));
        card.addView(sub);
        for (JsonElement e : members) {
            JsonObject m = e.getAsJsonObject();
            String id = EdgeClient.str(m, "id");
            card.addView(personRow(EdgeClient.str(m, "name"), EdgeClient.str(m, "avatarUrl"), L.t("Premium через ваш план"),
                    () -> com.linkup.linkupmobile.utils.Glass.dialog(new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                            .setTitle(L.t("Прибрати із сімейного плану?"))
                            .setNegativeButton(L.t("Скасувати"), null)
                            .setPositiveButton(L.t("Прибрати"), (dlg, w) -> act("family-remove", L.t("Готово"), "userId", id))
                            .show())));
        }
        for (int i = members.size(); i < seats; i++) {
            LinearLayout add = new LinearLayout(this);
            add.setGravity(Gravity.CENTER_VERTICAL);
            add.setPadding(dp(12), dp(10), dp(12), dp(10));
            add.setBackground(ripple(dp(18), Color.TRANSPARENT));
            FrameLayout ic = new FrameLayout(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setStroke(dp(1.5f), ColorUtils.setAlphaComponent(accent, 0x66));
            g.setColor(ColorUtils.setAlphaComponent(accent, 0x10));
            ic.setBackground(g);
            ImageView pl = new ImageView(this);
            pl.setImageResource(R.drawable.lu_ic_plus);
            pl.setColorFilter(accent);
            ic.addView(pl, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
            add.addView(ic, new LinearLayout.LayoutParams(dp(44), dp(44)));
            TextView t = text(L.t("Додати людину"), 15, R.color.lu_text_primary, true);
            t.setTextColor(accent);
            t.setPadding(dp(12), 0, 0, 0);
            add.addView(t);
            press(add);
            add.setOnClickListener(v -> new PeoplePicker(L.t("До сімейного плану"),
                    p -> act("family-add", p.name + " — " + L.t("тепер у вашому плані"), "userId", p.id)).show());
            card.addView(add);
        }
        return card;
    }

    private LinearLayout personRow(String name, String av, String sub, Runnable remove) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(8), dp(10));
        row.addView(avatar(name, av, 44), new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        TextView n = text(name, 15, R.color.lu_text_primary, true);
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(n);
        t.addView(text(sub, 12.5f, R.color.lu_text_secondary, false));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(12));
        row.addView(t, tl);
        if (remove != null) {
            ImageView x = new ImageView(this);
            x.setImageResource(R.drawable.lu_ic_close_dark);
            x.setColorFilter(col(R.color.lu_text_muted));
            x.setPadding(dp(10), dp(10), dp(10), dp(10));
            x.setBackground(ripple(dp(18), Color.TRANSPARENT));
            x.setOnClickListener(v -> remove.run());
            row.addView(x, new LinearLayout.LayoutParams(dp(38), dp(38)));
        }
        return row;
    }

    // ── Бонуси ──

    private View benefits() {
        LinearLayout card = section(L.t("Free проти Premium"));
        String[][][] groups = {
                {{L.t("Тотем і ланцюжок")},
                        {L.t("Види тотема"), L.t("5 базових"), L.t("+ 5 рідкісних, на вибір")},
                        {L.t("Аксесуари тотема"), "—", L.t("усі + нові щосезону")},
                        {L.t("Заморозка ланцюжка"), L.t("1 на місяць"), L.t("4 на місяць")},
                        {L.t("Відновити розірваний"), "—", L.t("1 на тиждень")}},
                {{L.t("Вигляд")},
                        {L.t("Акцентний колір"), L.t("8 готових"), L.t("будь-який + градієнти")},
                        {L.t("Шпалери"), L.t("аврора + своя"), L.t("+ анімовані")},
                        {L.t("Реакції та емодзі"), "16", L.t("+ 30 анімованих")},
                        {L.t("Профіль"), L.t("фото і аура"), L.t("анімований аватар, банер, бейдж")},
                        {L.t("Іконка застосунку"), L.t("стандартна"), L.t("6 варіантів")}},
                {{L.t("Медіа")},
                        {L.t("Розмір файлу"), "7 ГБ", "15 ГБ"},
                        {L.t("Відеодзвінки"), "720p", L.t("1080p + розмиття фону")}},
                {{L.t("Продуктивність")},
                        {L.t("Активні нагадування"), "10", L.t("без обмежень")},
                        {L.t("Відкладені повідомлення"), L.t("5 у черзі"), L.t("без обмежень")},
                        {L.t("Розклад фокусу"), "1", L.t("кілька + автовідповідь")},
                        {L.t("Закріплені чати"), "5", L.t("15 + папки")}},
                {{L.t("Приватність")},
                        {L.t("Приховати «був онлайн»"), L.t("в обидва боки"), L.t("бачити чуже, не показуючи своє")}},
                {{L.t("Спільнота")},
                        {L.t("Ранній доступ і підтримка"), "—", L.t("бета-функції, швидка підтримка")}},
        };
        LinearLayout head = new LinearLayout(this);
        head.setPadding(dp(4), 0, dp(4), dp(6));
        head.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1.25f));
        TextView hf = caption("Free");
        hf.setGravity(Gravity.CENTER);
        head.addView(hf, new LinearLayout.LayoutParams(0, -2, 0.85f));
        TextView hp = caption("Premium");
        hp.setTextColor(GOLD_B);
        hp.setGravity(Gravity.CENTER);
        head.addView(hp, new LinearLayout.LayoutParams(0, -2, 1.1f));
        card.addView(head);
        for (String[][] g : groups) {
            TextView gt = text(g[0][0], 13.5f, R.color.lu_text_primary, true);
            gt.setTextColor(accent);
            gt.setPadding(dp(4), dp(12), dp(4), dp(6));
            card.addView(gt);
            for (int i = 1; i < g.length; i++) {
                LinearLayout r = new LinearLayout(this);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setPadding(dp(10), dp(9), dp(6), dp(9));
                if (i % 2 == 1) r.setBackground(round(col(R.color.lu_k_0a), dp(12)));
                TextView n = text(g[i][0], 13, R.color.lu_text_primary, false);
                r.addView(n, new LinearLayout.LayoutParams(0, -2, 1.25f));
                TextView f = text(g[i][1], 12, R.color.lu_text_secondary, false);
                f.setGravity(Gravity.CENTER);
                r.addView(f, new LinearLayout.LayoutParams(0, -2, 0.85f));
                TextView p = text(g[i][2], 12, R.color.lu_text_primary, true);
                p.setGravity(Gravity.CENTER);
                r.addView(p, new LinearLayout.LayoutParams(0, -2, 1.1f));
                card.addView(r);
            }
        }
        return card;
    }

    private View profileCard() {
        LinearLayout card = section(L.t("Кастомізація профілю"));
        String[][] items = {
                {"🎨", L.t("Колір імені"), L.t("будь-який колір або градієнт")},
                {"💫", L.t("Рамка аватара"), L.t("12 рамок, анімовані")},
                {"🎞", L.t("Анімований аватар"), L.t("GIF / WebP до 10 с")},
                {"🌄", L.t("Банер профілю"), L.t("картинка або градієнт")},
                {"🪟", L.t("Тема картки профілю"), L.t("10 тем + свій колір")},
                {"😎", L.t("Емодзі-статус"), L.t("будь-яке емодзі LinkUp біля імені")},
                {"✨", L.t("Ефект відкриття профілю"), L.t("частинки, сяйво, конфеті")},
                {"🏅", L.t("Бейджі"), L.t("Premium, «Засновник», ланцюжок 100+")},
                {"🔮", L.t("Аура"), L.t("будь-який колір + пульсація")},
        };
        TextView intro = text(L.t("Профіль бачать усі, з ким ви спілкуєтесь: у списку чатів, у шапці, у групах і в картці профілю."),
                12.5f, R.color.lu_text_secondary, false);
        intro.setPadding(dp(4), 0, dp(4), dp(8));
        card.addView(intro);
        for (String[] it : items) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(6), dp(8), dp(6), dp(8));
            TextView e = text(it[0], 20, R.color.lu_text_primary, false);
            e.setGravity(Gravity.CENTER);
            e.setBackground(round(ColorUtils.setAlphaComponent(accent, 0x14), dp(12)));
            r.addView(e, new LinearLayout.LayoutParams(dp(40), dp(40)));
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.addView(text(it[1], 14.5f, R.color.lu_text_primary, true));
            t.addView(text(it[2], 12.5f, R.color.lu_text_secondary, false));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.setMarginStart(dp(12));
            r.addView(t, tl);
            card.addView(r);
        }
        return card;
    }

    private View freeCard() {
        LinearLayout card = section(L.t("Безкоштовно назавжди"));
        String[] items = {
                L.t("Повідомлення, дзвінки 1:1 і голосові — без обмежень"),
                L.t("Код-пароль і секретні чати з наскрізним шифруванням (поки в LinkUp для комп'ютера)"),
                L.t("Ланцюжок і базовий тотем, фокус, нотатки"),
                L.t("Жодної реклами в особистих чатах"),
                L.t("Експорт і видалення своїх даних"),
        };
        for (String s : items) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(6), dp(7), dp(6), dp(7));
            FrameLayout c = new FrameLayout(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(ColorUtils.setAlphaComponent(GREEN, 0x26));
            c.setBackground(g);
            ImageView i = new ImageView(this);
            i.setImageResource(R.drawable.lu_ic_check);
            i.setColorFilter(GREEN);
            c.addView(i, new FrameLayout.LayoutParams(dp(12), dp(12), Gravity.CENTER));
            r.addView(c, new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView t = text(s, 13.5f, R.color.lu_text_primary, false);
            t.setPadding(dp(12), 0, 0, 0);
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            card.addView(r);
        }
        return card;
    }

    private View historyCard() {
        LinearLayout card = section(L.t("Історія оплат"));
        int n = 0;
        for (JsonElement e : payments) {
            if (++n > 10) break;
            JsonObject p = e.getAsJsonObject();
            String status = EdgeClient.str(p, "status");
            String plan = EdgeClient.str(p, "plan");
            JsonObject rec = EdgeClient.obj(p, "recipient");
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(6), dp(9), dp(6), dp(9));
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            String title = planTitle(plan != null ? plan : "monthly");
            if (rec != null) title += " → " + EdgeClient.str(rec, "name");
            t.addView(text(title, 14, R.color.lu_text_primary, true));
            t.addView(text(date(EdgeClient.str(p, "created_at")), 12, R.color.lu_text_muted, false));
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.VERTICAL);
            right.setGravity(Gravity.END);
            String amt = EdgeClient.str(p, "amount");
            try { amt = String.valueOf((int) Math.round(Double.parseDouble(amt))); } catch (Exception ignored) { }
            right.addView(text(amt + " ₴", 14.5f, R.color.lu_text_primary, true));
            TextView s = text(statusName(status), 11.5f, R.color.lu_text_secondary, true);
            s.setTextColor("success".equals(status) ? GREEN : "failure".equals(status) ? RED : col(R.color.lu_text_muted));
            right.addView(s);
            r.addView(right);
            card.addView(r);
        }
        return card;
    }

    private static String statusName(String s) {
        switch (s == null ? "" : s) {
            case "success": return L.t("Оплачено");
            case "failure": return L.t("Відхилено");
            case "refund": case "reversed": return L.t("Повернено");
            default: return L.t("Обробляється");
        }
    }

    private static String planTitle(String id) {
        switch (id == null ? "" : id) {
            case "yearly": return L.t("Premium · рік");
            case "monthly": return L.t("Premium · місяць");
            case "student": return L.t("Студентський");
            case "family": return L.t("Сімейний");
            case "founder": return L.t("Засновник");
            case "gift": return L.t("Подарунок");
            case "gift_1": return L.t("Подарунок · 1 міс.");
            case "gift_3": return L.t("Подарунок · 3 міс.");
            case "gift_12": return L.t("Подарунок · 12 міс.");
            case "trial": return L.t("Пробний період");
            case "admin": return L.t("Від команди LinkUp");
            default: return "Premium";
        }
    }

    // ═════════════════════════ Вибір людини ═════════════════════════

    private static final class Person {
        final String id, name, avatar;
        Person(String id, String name, String avatar) { this.id = id; this.name = name; this.avatar = avatar; }
    }

    private interface OnPerson { void on(Person p); }

    /** Шторка вибору людини: співрозмовники з чатів + пошук за ім'ям, поштою чи ~тегом. */
    private final class PeoplePicker {
        final String title;
        final OnPerson cb;
        FrameLayout layer;
        View sheet, dim;
        LinearLayout list;
        List<Person> contacts = new ArrayList<>();
        int token;
        Runnable search;
        OnBackPressedCallback back;

        PeoplePicker(String title, OnPerson cb) { this.title = title; this.cb = cb; }

        void show() {
            layer = new FrameLayout(PremiumActivity.this);
            layer.setClickable(true);
            dim = new View(PremiumActivity.this);
            dim.setBackgroundColor(Color.BLACK);
            dim.setAlpha(0f);
            dim.setOnClickListener(v -> close(null));
            layer.addView(dim, new FrameLayout.LayoutParams(-1, -1));
            LinearLayout s = new LinearLayout(PremiumActivity.this);
            s.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable g = new GradientDrawable();
            float r = dp(30);
            g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
            g.setColor(col(R.color.lu_bg_solid));
            s.setBackground(g);
            s.setElevation(dp(20));
            s.setClickable(true);
            s.setPadding(0, 0, 0, bars.bottom);
            sheet = s;
            int h = Math.round(root.getHeight() * 0.78f);
            layer.addView(s, new FrameLayout.LayoutParams(-1, h, Gravity.BOTTOM));

            View grab = new View(PremiumActivity.this);
            grab.setBackground(round(col(R.color.lu_k_1f), dp(3)));
            LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(40), dp(5));
            gl.gravity = Gravity.CENTER_HORIZONTAL;
            gl.topMargin = dp(10);
            s.addView(grab, gl);
            TextView t = text(title, 19, R.color.lu_text_primary, false);
            t.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
            t.setPadding(dp(22), dp(14), dp(22), dp(10));
            s.addView(t);

            LinearLayout sr = new LinearLayout(PremiumActivity.this);
            sr.setGravity(Gravity.CENTER_VERTICAL);
            sr.setBackgroundResource(R.drawable.lu_input_field);
            sr.setPadding(dp(16), 0, dp(12), 0);
            ImageView si = new ImageView(PremiumActivity.this);
            si.setImageResource(R.drawable.lu_ic_search);
            si.setColorFilter(col(R.color.lu_text_muted));
            sr.addView(si, new LinearLayout.LayoutParams(dp(19), dp(19)));
            EditText in = new EditText(PremiumActivity.this, null, 0, R.style.LuEditField_Code);
            in.setBackground(null);
            in.setPadding(dp(10), 0, 0, 0);
            in.setHint(L.t("Ім'я, пошта або ~тег"));
            in.setOnFocusChangeListener((v, f) -> sr.setActivated(f));
            sr.addView(in, new LinearLayout.LayoutParams(0, dp(52), 1f));
            LinearLayout.LayoutParams srl = new LinearLayout.LayoutParams(-1, dp(52));
            srl.setMargins(dp(18), 0, dp(18), dp(8));
            s.addView(sr, srl);

            ScrollView sv = new ScrollView(PremiumActivity.this);
            sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            list = new LinearLayout(PremiumActivity.this);
            list.setOrientation(LinearLayout.VERTICAL);
            list.setPadding(dp(10), 0, dp(10), dp(16));
            sv.addView(list, new ScrollView.LayoutParams(-1, -2));
            s.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

            ((ViewGroup) getWindow().getDecorView()).addView(layer, new FrameLayout.LayoutParams(-1, -1));
            back = new OnBackPressedCallback(true) { @Override public void handleOnBackPressed() { close(null); } };
            getOnBackPressedDispatcher().addCallback(back);
            dim.animate().alpha(0.42f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
            s.setTranslationY(h);
            s.animate().translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SOFT).start();

            in.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence c, int a, int b, int d2) { }
                @Override public void onTextChanged(CharSequence c, int a, int b, int d2) { }
                @Override public void afterTextChanged(Editable e) { onQuery(e.toString().trim()); }
            });
            new ChatRepository().cachedChats(new ChatRepository.ChatsCallback() {
                @Override public void onSuccess(List<Chat> chats) {
                    Set<String> seen = new HashSet<>();
                    contacts.clear();
                    for (Chat c : chats) {
                        if (!"private".equals(c.getType()) || c.getPartnerId() == null || !seen.add(c.getPartnerId())) continue;
                        contacts.add(new Person(c.getPartnerId(), c.getName(), c.getAvatarUrl()));
                    }
                    if (in.getText().length() < 2) fill(contacts, L.t("З ваших чатів"));
                }
                @Override public void onError(String m) { }
            });
            fill(contacts, L.t("З ваших чатів"));
        }

        void onQuery(String q) {
            ui.removeCallbacks(search);
            final int t = ++token;
            if (q.length() < 2) { fill(contacts, L.t("З ваших чатів")); return; }
            search = () -> new ChatRepository().searchUsersLocally(null, q, new ChatRepository.UsersCallback() {
                @Override public void onSuccess(List<User> users) {
                    if (t != token) return;
                    List<Person> out = new ArrayList<>();
                    String me = EdgeClient.getMyUserId();
                    for (User u : users) if (u.getId() != null && !u.getId().equals(me)) out.add(new Person(u.getId(), u.getName(), u.getAvatarUrl()));
                    fill(out, L.t("Результати пошуку"));
                }
                @Override public void onError(String m) { if (t == token) fill(new ArrayList<>(), null); }
            });
            ui.postDelayed(search, 320);
        }

        void fill(List<Person> people, String cap) {
            list.removeAllViews();
            if (people.isEmpty()) {
                TextView e = text(L.t("Знайдіть людину через пошук вище"), 13.5f, R.color.lu_text_muted, false);
                e.setGravity(Gravity.CENTER);
                e.setPadding(dp(24), dp(36), dp(24), 0);
                list.addView(e);
                return;
            }
            if (cap != null) {
                TextView c = caption(cap);
                c.setPadding(dp(14), dp(8), dp(14), dp(6));
                list.addView(c);
            }
            for (int i = 0; i < people.size(); i++) {
                Person p = people.get(i);
                LinearLayout row = personRow(p.name, p.avatar, L.t("Обрати"), null);
                row.setBackground(ripple(dp(18), Color.TRANSPARENT));
                press(row);
                row.setOnClickListener(v -> close(() -> cb.on(p)));
                list.addView(row);
                if (i < 10) {
                    row.setAlpha(0f);
                    row.setTranslationY(dp(12));
                    row.animate().alpha(1f).translationY(0f).setStartDelay(i * 28L).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE).start();
                }
            }
        }

        void close(Runnable after) {
            if (layer == null) return;
            FrameLayout l = layer;
            layer = null;
            if (back != null) back.remove();
            View f = getCurrentFocus();
            if (f != null) {
                ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
                f.clearFocus();
            }
            dim.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
            sheet.animate().translationY(sheet.getHeight()).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE).withEndAction(() -> {
                ((ViewGroup) getWindow().getDecorView()).removeView(l);
                if (after != null) after.run();
            }).start();
        }
    }

    // ═════════════════════════ Ефекти ═════════════════════════

    private View overlay(String msg) {
        FrameLayout ov = new FrameLayout(this);
        ov.setClickable(true);
        ov.setBackgroundColor(0x66000000);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(28), dp(24), dp(28), dp(22));
        box.setBackground(glass(dp(26)));
        box.setElevation(dp(16));
        ProgressBar pb = new ProgressBar(this);
        pb.setIndeterminateTintList(ColorStateList.valueOf(accent));
        box.addView(pb, new LinearLayout.LayoutParams(dp(36), dp(36)));
        if (msg != null) {
            TextView t = text(msg, 14.5f, R.color.lu_text_primary, true);
            t.setPadding(0, dp(14), 0, 0);
            box.addView(t);
        }
        ov.addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        root.addView(ov, new FrameLayout.LayoutParams(-1, -1));
        ov.setAlpha(0f);
        ov.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        box.setScaleX(0.8f);
        box.setScaleY(0.8f);
        box.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start();
        return ov;
    }

    private void dismissOverlay(View ov) {
        ov.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).withEndAction(() -> root.removeView(ov)).start();
    }

    /** Святковий "вибух" коронок і зірочок + повідомлення. */
    private void celebrate(String msg) {
        int w = root.getWidth(), h = root.getHeight();
        String[] bits = {"👑", "✨", "⭐", "💛", "🎉"};
        java.util.Random rnd = new java.util.Random();
        int count = Perf.isLowEnd(this) ? 14 : 28;
        for (int i = 0; i < count; i++) {
            TextView b = text(bits[rnd.nextInt(bits.length)], 18 + rnd.nextInt(14), R.color.lu_text_primary, false);
            root.addView(b, new FrameLayout.LayoutParams(-2, -2));
            b.setX(w / 2f - dp(12));
            b.setY(h * 0.35f);
            b.setScaleX(0.2f);
            b.setScaleY(0.2f);
            float tx = (rnd.nextFloat() - 0.5f) * w * 1.1f, ty = -dp(80) - rnd.nextFloat() * h * 0.3f;
            b.animate().translationXBy(tx).translationYBy(ty).scaleX(1f).scaleY(1f).rotation((rnd.nextFloat() - 0.5f) * 180)
                    .setDuration(700 + rnd.nextInt(300)).setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .withEndAction(() -> b.animate().translationYBy(h * 0.5f).alpha(0f).setDuration(900)
                            .setInterpolator(new android.view.animation.AccelerateInterpolator())
                            .withEndAction(() -> root.removeView(b)).start()).start();
        }
        TextView t = text(msg, 16, R.color.lu_g_ff, true);
        t.setTextColor(Color.WHITE);
        t.setPadding(dp(20), dp(12), dp(20), dp(13));
        t.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{GOLD_A, GOLD_B}) {{ setCornerRadius(dp(24)); }});
        t.setElevation(dp(12));
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        tl.topMargin = bars.top + dp(70);
        root.addView(t, tl);
        t.setScaleX(0.4f);
        t.setScaleY(0.4f);
        t.setAlpha(0f);
        t.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(500).setInterpolator(SPRING).start();
        ui.postDelayed(() -> t.animate().alpha(0f).translationY(-dp(20)).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).withEndAction(() -> root.removeView(t)).start(), 2600);
    }

    // ═════════════════════════ Дрібниці ═════════════════════════

    private interface OnPick { void on(int i); }

    private final class Segmented {
        final FrameLayout view;
        final View thumb;
        final TextView[] items;
        int sel = -1;

        Segmented(String[] labels, OnPick pick) {
            view = new FrameLayout(PremiumActivity.this);
            view.setBackground(round(col(R.color.lu_k_0a), dp(14)));
            view.setPadding(dp(4), dp(4), dp(4), dp(4));
            thumb = new View(PremiumActivity.this);
            GradientDrawable tg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{accent, accentEnd});
            tg.setCornerRadius(dp(11));
            thumb.setBackground(tg);
            thumb.setElevation(dp(3));
            view.addView(thumb, new FrameLayout.LayoutParams(0, -1));
            LinearLayout row = new LinearLayout(PremiumActivity.this);
            row.setElevation(dp(4));
            items = new TextView[labels.length];
            for (int i = 0; i < labels.length; i++) {
                TextView t = text(labels[i], 13.5f, R.color.lu_text_secondary, true);
                t.setGravity(Gravity.CENTER);
                final int idx = i;
                t.setOnClickListener(v -> {
                    if (idx == sel) return;
                    select(idx, true);
                    pick.on(idx);
                });
                items[i] = t;
                row.addView(t, new LinearLayout.LayoutParams(0, -1, 1f));
            }
            view.addView(row, new FrameLayout.LayoutParams(-1, -1));
            view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (r - l != or - ol) place(false); });
        }

        void select(int i, boolean animate) {
            sel = i;
            for (int k = 0; k < items.length; k++) items[k].setTextColor(k == i ? Color.WHITE : col(R.color.lu_text_secondary));
            place(animate);
        }

        void place(boolean animate) {
            int inner = view.getWidth() - view.getPaddingLeft() - view.getPaddingRight();
            if (inner <= 0 || sel < 0) return;
            int w = inner / items.length;
            if (thumb.getLayoutParams().width != w) {
                thumb.getLayoutParams().width = w;
                thumb.requestLayout();
            }
            if (animate) {
                thumb.setScaleY(0.86f);
                thumb.animate().translationX(sel * w).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SOFT).start();
            } else thumb.setTranslationX(sel * w);
        }
    }

    private LinearLayout section(String title) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(16), dp(14), dp(14));
        card.setBackground(glass(dp(26)));
        card.setElevation(dp(2));
        if (title != null) {
            TextView t = text(title, 17, R.color.lu_text_primary, false);
            t.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
            t.setPadding(dp(4), 0, dp(4), dp(10));
            card.addView(t);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(14);
        card.setLayoutParams(lp);
        return card;
    }

    private View wrap(View v, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(top);
        v.setLayoutParams(lp);
        return v;
    }

    private TextView note(String s) {
        TextView t = text(s, 13, R.color.lu_text_secondary, false);
        t.setPadding(dp(14), dp(12), dp(14), dp(12));
        t.setBackground(round(col(R.color.lu_k_0a), dp(16)));
        return t;
    }

    private View avatar(String name, String url, int size) {
        FrameLayout f = new FrameLayout(this);
        if (url != null && !url.isEmpty()) {
            ImageView iv = new ImageView(this);
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            Glide.with(iv).load(Img.avatar(url)).placeholder(R.drawable.lu_avatar_placeholder).circleCrop().into(iv);
        } else {
            String n = name != null ? name : "?";
            float[] hsv = new float[3];
            Color.colorToHSV(accent, hsv);
            hsv[0] = (hsv[0] + (Math.abs(n.hashCode()) % 5) * 36f) % 360f;
            int base = Color.HSVToColor(hsv);
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{ColorUtils.blendARGB(base, Color.WHITE, 0.25f), base});
            g.setShape(GradientDrawable.OVAL);
            f.setBackground(g);
            StringBuilder b = new StringBuilder();
            for (String s : n.trim().split("\\s+")) {
                if (s.isEmpty() || !Character.isLetterOrDigit(s.codePointAt(0))) continue;
                b.append(s.substring(0, s.offsetByCodePoints(0, 1)).toUpperCase());
                if (b.length() >= 2) break;
            }
            TextView l = text(b.length() == 0 ? "•" : b.toString(), size * 0.36f, R.color.lu_g_ff, true);
            l.setTextColor(Color.WHITE);
            l.setGravity(Gravity.CENTER);
            f.addView(l, new FrameLayout.LayoutParams(-1, -1));
        }
        return f;
    }

    private static String date(String iso) {
        if (iso == null) return "";
        try { return OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).format(DATE); }
        catch (Exception e) { return iso.length() >= 10 ? iso.substring(0, 10) : iso; }
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(col(color));
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(2), 1f);
        if (bold) t.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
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
        return new RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, 0x22)), round(fill, radius), round(Color.WHITE, radius));
    }

    @SuppressLint("ClickableViewAccessibility")
    private void press(View v) {
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start(); break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: view.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(SPRING).start(); break;
            }
            return false;
        });
    }

    private void shake(View v) {
        v.setTranslationX(0f);
        ObjectAnimator.ofFloat(v, View.TRANSLATION_X, 0, -dp(9), dp(9), -dp(6), dp(6), -dp(3), 0).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).start();
    }

    private void toast(String s) {
        if (s != null && !s.isEmpty()) Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private final ActivityResultLauncher<Intent> bmacPaymentLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    // Після закриття вікна оплати перевіряємо статус (вебхук уже міг оновити БД)
                    View ov = overlay(L.t("Перевіряємо платіж…"));
                    ui.postDelayed(() -> {
                        SettingsRepository.call("billing", "status", r -> {
                            st = r;
                            dismissOverlay(ov);
                            if (premium()) {
                                celebrate(giftMode ? L.t("Подарунок надіслано!") : L.t("Ласкаво просимо в Premium!"));
                                SettingsRepository.call("billing", "history", h -> { payments = EdgeClient.arr(h, "payments"); render(); }, e -> render());
                            } else {
                                toast(L.t("Платіж обробляється. Premium з'явиться найближчим часом."));
                            }
                        }, err -> dismissOverlay(ov));
                    }, 2000); // Даємо вебхуку 2 секунди на обробку
                }
            });
}
