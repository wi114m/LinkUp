package com.linkup.linkupmobile.ui.main;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.graphics.ColorUtils;

import com.bumptech.glide.Glide;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.shape.RelativeCornerSize;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.linkup.linkupmobile.utils.LetterAvatar;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.Perf;

import java.util.ArrayList;
import java.util.List;

/**
 * Меню налаштувань під шестернею — як на десктопі: скляна картка "виростає" з кнопки
 * (з її кута, з легким зсувом), позаду головний екран мʼяко темнішає й розмивається.
 * Пункт меню відкриває потрібну сторінку налаштувань, яка розкривається колом із цього пункту.
 */
public final class SettingsMenu {

    public interface Host {
        /** Відкрити сторінку налаштувань (edit / notifications / security / devices / qr / appearance / language / storage / totems). */
        void open(String page, View from, int[] cardRect);
        void logout();
        String myName();
        String myTag();
        String myAvatar();
    }

    private static SettingsMenu current;

    public static boolean isOpen() { return current != null; }

    public static void dismissNow() { if (current != null) current.dismiss(null); }

    public static void show(Activity a, View anchor, Host host) {
        // меню від старого вікна (головний перестворився, напр. після зміни теми) — просто забуваємо його
        if (current != null && (current.a != a || current.root == null || !current.root.isAttachedToWindow())) current = null;
        if (current != null) { current.dismiss(null); return; }
        current = new SettingsMenu(a, anchor, host);
        current.open();
    }

    private final Activity a;
    private final View anchor;
    private final Host host;
    private final float d;
    private FrameLayout root;
    private View dim, card;
    private final List<View> rows = new ArrayList<>();
    private OnBackPressedCallback back;
    private boolean closing;

    private SettingsMenu(Activity a, View anchor, Host host) {
        this.a = a;
        this.anchor = anchor;
        this.host = host;
        this.d = a.getResources().getDisplayMetrics().density;
    }

    private int dp(float v) { return Math.round(v * d); }

    private void open() {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        int W = decor.getWidth(), H = decor.getHeight();
        int[] al = new int[2];
        anchor.getLocationInWindow(al);

        root = new FrameLayout(a);
        root.setClickable(true);
        root.setOnClickListener(v -> dismiss(null)); // тап повз картку — закрити
        dim = new View(a);
        dim.setBackgroundColor(0xFF000000);
        dim.setAlpha(0f);
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));

        // ── Картка ──
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(8), dp(8), dp(8), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(24));
        // зі склом картка напівпрозора — під нею вже розмитий головний екран
        bg.setColor(ColorUtils.setAlphaComponent(a.getColor(R.color.lu_card), frosted() ? 0xC8 : 0xF5));
        bg.setStroke(Math.max(1, dp(1)), a.getColor(R.color.lu_card_edge));
        box.setBackground(bg);
        box.setElevation(dp(14));
        box.setClickable(true); // тапи всередині не закривають

        profileRow(box);
        section(box, L.t("Акаунт"));
        item(box, R.drawable.lu_ic_bell, L.t("Сповіщення"), null, "notifications");
        item(box, R.drawable.lu_ic_shield, L.t("Конфіденційність і безпека"), null, "security");
        item(box, R.drawable.lu_ic_devices, L.t("Пристрої"), null, "devices");
        item(box, R.drawable.lu_ic_laptop, L.t("Підключити комп'ютер"), L.t("за QR-кодом"), "qr");
        section(box, L.t("Застосунок"));
        item(box, R.drawable.lu_ic_palette, L.t("Оформлення"), null, "appearance");
        item(box, R.drawable.lu_ic_globe, L.t("Мова"), L.name(), "language");
        item(box, R.drawable.lu_ic_download, L.t("Пам'ять і дані"), null, "storage");
        item(box, R.drawable.lu_ic_trophy, L.t("Мої тотеми"), null, "totems");
        logoutButton(box);

        ScrollView sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        sv.addView(box);
        card = sv;
        int w = Math.min(W - dp(32), dp(304));
        int top = al[1] + anchor.getHeight() + dp(6);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(w, -2, Gravity.TOP | Gravity.END);
        cl.topMargin = top;
        cl.rightMargin = Math.max(dp(12), W - (al[0] + anchor.getWidth()) - dp(2));
        root.addView(sv, cl);
        sv.post(() -> {
            int max = H - top - dp(20);
            if (sv.getHeight() > max) { sv.getLayoutParams().height = max; sv.requestLayout(); }
        });

        decor.addView(root, new FrameLayout.LayoutParams(-1, -1));
        if (a instanceof ComponentActivity) {
            back = new OnBackPressedCallback(true) {
                @Override public void handleOnBackPressed() { dismiss(null); }
            };
            ((ComponentActivity) a).getOnBackPressedDispatcher().addCallback(back);
        }
        animateIn(al, w);
    }

    // ── Вміст ──

    private void profileRow(LinearLayout box) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(8), dp(6), dp(8), dp(8));
        r.setBackground(press());
        ImageView av = new ShapeableImageView(a);
        ((ShapeableImageView) av).setShapeAppearanceModel(
                ShapeAppearanceModel.builder()
                        .setAllCornerSizes(new RelativeCornerSize(0.5f)).build());
        av.setScaleType(ImageView.ScaleType.CENTER_CROP);
        String url = host.myAvatar();
        if (url != null && !url.isEmpty()) Glide.with(a).load(Img.avatar(url))
                .placeholder(LetterAvatar.of(host.myName())).error(LetterAvatar.of(host.myName())).centerCrop().into(av);
        else av.setImageDrawable(LetterAvatar.of(host.myName()));
        r.addView(av, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(dp(12), 0, 0, 0);
        TextView n = text(host.myName() != null ? host.myName() : "LinkUp", 16f, R.color.lu_text_primary);
        n.setTypeface(LuFont.extrabold());
        tx.addView(n);
        String tag = host.myTag();
        TextView s = text(tag != null && !tag.isEmpty() ? "~" + tag + " · " + L.t("змінити профіль") : L.t("змінити профіль"), 12.5f, R.color.lu_text_secondary);
        tx.addView(s);
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        r.setOnClickListener(v -> go("edit", v));
        box.addView(r);
        rows.add(r);
    }

    private void section(LinearLayout box, String title) {
        TextView t = text(title, 12f, R.color.lu_text_secondary);
        t.setTypeface(LuFont.bold());
        t.setPadding(dp(14), dp(10), dp(14), dp(4));
        box.addView(t);
        rows.add(t);
    }

    private void item(LinearLayout box, int icon, String title, String value, String page) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(14), 0, dp(12), 0);
        r.setBackground(press());
        ImageView ic = new ImageView(a);
        ic.setImageResource(icon);
        ic.setColorFilter(a.getColor(R.color.lu_text_secondary));
        r.addView(ic, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView t = text(title, 15f, R.color.lu_text_primary);
        t.setTypeface(LuFont.semibold());
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(14));
        r.addView(t, tl);
        if (value != null) {
            TextView v = text(value, 12.5f, R.color.lu_text_secondary);
            v.setSingleLine(true);
            r.addView(v);
        }
        r.setOnClickListener(v -> go(page, v));
        box.addView(r, new LinearLayout.LayoutParams(-1, dp(46)));
        rows.add(r);
    }

    private void logoutButton(LinearLayout box) {
        int red = 0xFFE5484D;
        LinearLayout b = new LinearLayout(a);
        b.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(16));
        g.setColor(ColorUtils.setAlphaComponent(red, 0x1F));
        b.setBackground(g);
        ImageView ic = new ImageView(a);
        ic.setImageResource(R.drawable.lu_ic_logout);
        ic.setColorFilter(red);
        b.addView(ic, new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView t = new TextView(a);
        t.setText(L.t("Вийти з акаунта"));
        t.setTextColor(red);
        t.setTextSize(14.5f);
        t.setTypeface(LuFont.bold());
        t.setPadding(dp(8), 0, 0, 0);
        b.addView(t);
        b.setOnClickListener(v -> dismiss(host::logout));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(44));
        lp.setMargins(dp(6), dp(10), dp(6), 0);
        box.addView(b, lp);
        rows.add(b);
    }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(a.getColor(color));
        return t;
    }

    private Drawable press() {
        GradientDrawable p = new GradientDrawable();
        p.setCornerRadius(dp(14));
        p.setColor(a.getColor(R.color.lu_k_0a));
        StateListDrawable sl = new StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_pressed}, p);
        return sl;
    }

    private void go(String page, View from) {
        if (closing) return;
        int[] l = new int[2];
        from.getLocationInWindow(l);
        final int cx = l[0] + from.getWidth() / 2, cy = l[1] + from.getHeight() / 2;
        // Сторінка "виростає" з самої картки меню (як контейнер), а меню лишається під нею —
        // закриваючись, сторінка стискається назад у картку, і людина знову бачить меню
        int[] cl = new int[2];
        card.getLocationInWindow(cl);
        host.open(page, from, new int[]{cl[0], cl[1], cl[0] + card.getWidth(), cl[1] + card.getHeight(), dp(24)});
    }

    // ── Анімації ──

    private View blurTarget() {
        View c = a.findViewById(R.id.mainRootLayout);
        return c != null ? c : a.findViewById(android.R.id.content);
    }

    private boolean frosted() {
        return Glass.enabled(a) && !Perf.isLowEnd(a);
    }

    private void blur(float k) {
        if (Build.VERSION.SDK_INT < 31 || !frosted()) return;
        View t = blurTarget();
        if (t == null) return;
        float r = 14f * d * k;
        t.setRenderEffect(r < 0.5f ? null : RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP));
    }

    private void animateIn(int[] al, int w) {
        anchor.animate().rotationBy(60f).setDuration(Motion.SLOW).setInterpolator(Motion.DECEL).start();
        card.setAlpha(0f);
        card.post(() -> {
            // картка росте з-під шестерні: опорна точка — правий верхній кут
            card.setPivotX(card.getWidth() - dp(18));
            card.setPivotY(0f);
            card.setScaleX(0.86f);
            card.setScaleY(0.7f);
            card.setTranslationY(-dp(10));
            card.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                    .setDuration(Motion.NORMAL).setInterpolator(Motion.DECEL).start();
            for (int i = 0; i < rows.size(); i++) {
                View r = rows.get(i);
                r.setAlpha(0f);
                r.setTranslationY(-dp(6));
                r.animate().alpha(1f).translationY(0f).setStartDelay(40 + i * 14L)
                        .setDuration(Motion.NORMAL).setInterpolator(Motion.DECEL).start();
            }
        });
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(Motion.NORMAL);
        va.setInterpolator(Motion.DECEL);
        va.addUpdateListener(an -> {
            float k = (float) an.getAnimatedValue();
            dim.setAlpha(0.14f * k);
            blur(k);
        });
        va.start();
    }

    private void dismiss(Runnable after) {
        if (closing || root == null) return;
        closing = true;
        if (back != null) back.remove();
        anchor.animate().rotationBy(-60f).setDuration(Motion.NORMAL).setInterpolator(Motion.DECEL).start();
        card.animate().alpha(0f).scaleX(0.92f).scaleY(0.85f).translationY(-dp(6))
                .setDuration(Motion.FAST).setInterpolator(Motion.ACCEL).start();
        ValueAnimator va = ValueAnimator.ofFloat(1f, 0f);
        va.setDuration(Motion.FAST);
        va.addUpdateListener(an -> {
            float k = (float) an.getAnimatedValue();
            dim.setAlpha(0.14f * k);
            blur(k);
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator an) {
                blur(0f);
                ViewGroup p = (ViewGroup) root.getParent();
                if (p != null) p.removeView(root);
                root = null;
                current = null;
                if (after != null) after.run();
            }
        });
        va.start();
    }
}
