package com.linkup.linkupmobile.ui;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.ui.chat.FloatingPlayer;
import com.linkup.linkupmobile.ui.main.AccountsSheet;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.Motion;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Нижня плаваюча панель редизайну (див. {@link DesignConcept}).
 *
 * <p>Вкладки — окремі екрани: «Чати» і «Контакти» живуть на головному, «Налаштування» — власне вікно.
 * Кожне вікно малює ту саму панель зі своєю вкладкою, тож вибраний пункт завжди відповідає тому, що видно.
 *
 * <p>Вибрана вкладка — на кольоровій «пігулці», яка з пружиною перебігає до натиснутого пункту
 * (і трохи розтягується в дорозі); іконка вибраного пункту підстрибує. На «Чатах» — лічильник
 * непрочитаних, на «Профілі» — моя аватарка замість значка. Натиск будь-якого пункту трохи його стискає.
 * Якщо анімації в системі вимкнені — усе міняється одразу.
 */
public final class ConceptTabBar {

    public static final int CHATS = 0, SEARCH = 1, SETTINGS = 2, PROFILE = 3;

    /** Місце вкладки на панелі зліва направо: Контакти · Профіль · Чати · Налаштування. */
    public static int pos(int tab) {
        switch (tab) { case SEARCH: return 0; case PROFILE: return 1; case CHATS: return 2; default: return 3; }
    }

    /** З якого боку заїжджає вміст вкладки {@code to}, коли прийшли з {@code from}: −1 — зліва, 1 — справа. */
    public static int side(int from, int to) { return pos(to) < pos(from) ? -1 : 1; }
    /** Висота панелі без системного відступу, dp — на стільки підняти вміст над нею. */
    public static final int HEIGHT_DP = 60;

    /** Вкладка або «+», натиснуті в іншому вікні: головний підхопить у onResume. */
    public static int pendingTab = -1;
    /** Що зробити, коли нове вікно вкладки повністю проявилось (попереднє чекає під ним, щоб тихо закритись). */
    public static Runnable afterEnter;
    public static boolean pendingCompose;
    /** «Профіль», натиснутий в іншому вікні: головний покаже картку в onResume. */
    public static boolean pendingProfile;
    /**
     * Остання вибрана вкладка в будь-якому вікні. Нове вікно (Налаштування) або повернення на головний
     * ставить пігулку туди, де вона була, і веде пружиною до своєї вкладки — панель виглядає однією.
     */
    public static int lastTab = -1;
    /** Вкладка, до якої пігулка поїде, щойно панель розкладеться (−1 — нікуди). */
    private int arriveTo = -1;

    /** Останні відомі дані — щоб панель у новому вікні (Налаштування) одразу була така сама. */
    private static String meName, meAvatar;
    private static int chatsUnread;

    public interface Host {
        /** Натиснули іншу вкладку (не вибрану). */
        void onTab(int tab);
        /** Натиснули вже вибрану — напр., прокрутити вгору. */
        default void onReselect(int tab) { }
        void onCompose();
        /** «+» з кнопкою-джерелом (щоб меню відкрилось над нею). */
        default void onCompose(View anchor) { onCompose(); }
        /** Застаріле: «Профіль» тепер звичайна вкладка (onTab(PROFILE)). */
        default void onProfile(View anchor) { }
    }

    private final Activity a;
    private final DesignConcept.Pal p;
    private final Host host;
    /** Уся панель: тло, пігулка, ряд пунктів. */
    private final FrameLayout shell;
    /** Ряд пунктів (у режимі «Змін.» — дії). */
    private final LinearLayout bar;
    private final View indicator;
    private final View[] items = new View[4];
    private final ImageView[] icons = new ImageView[4];
    private final TextView[] labels = new TextView[4];
    private GradientDrawable profileRing;
    /** Значок пункту: контурний і заповнений (для вибраної вкладки). */
    private final int[] iconOut = new int[4], iconFill = new int[4];
    private TextView badge;
    private ImageView profileAvatar, profileIcon;
    private TextView profileLetter;
    private int selected;
    private boolean placed;
    private SpringAnimation spring;
    private View composeBtn;

    public View composeButton() { return composeBtn; }

    private ConceptTabBar(Activity a, int selected, Host host) {
        this.a = a;
        this.p = DesignConcept.pal(a);
        this.host = host;
        this.selected = selected;

        shell = new FrameLayout(a);
        shell.setClipChildren(false);
        shell.setClipToPadding(false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor((p.bar & 0x00FFFFFF) | 0xFB000000); // майже суцільна: список під нею не просвічує
        bg.setCornerRadius(dp(26));
        if (p.barLine != 0) bg.setStroke(dp(0.7f), p.barLine);
        shell.setBackground(bg);
        shell.setElevation(dp(p.dark ? 10 : 14));
        shell.setPadding(dp(5), dp(5), dp(5), dp(5));
        shell.setTag(TAG_SHOWN);
        shell.setClickable(true); // дотики не провалюються під панель

        indicator = new View(a);
        GradientDrawable ig = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{lighten(p.accent, 0.16f), p.accent});
        ig.setCornerRadius(dp(21));
        indicator.setBackground(ig);
        indicator.setElevation(dp(2));
        indicator.setAlpha(0f); // покажеться, коли пункти розкладуться
        shell.addView(indicator, new FrameLayout.LayoutParams(0, 0));

        bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setClipChildren(false);
        bar.setClipToPadding(false);
        bar.setElevation(dp(2)); // над пігулкою
        shell.addView(bar, new FrameLayout.LayoutParams(-1, -2));

        // як на макеті: Контакти · Профіль · Чати · Налаштування (пошук — полем угорі)
        bar.addView(item(SEARCH, R.drawable.lu_ic_group, L.t("Контакти")), weight());
        bar.addView(profileItem(), weight());
        bar.addView(item(CHATS, R.drawable.lu_ic_chat_bubble, L.t("Чати")), weight());
        bar.addView(item(SETTINGS, R.drawable.lu_ic_gear, L.t("Налаштування")), weight());
        paint(false, -1);
        bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> place(false));
        showMe();
        setUnread(chatsUnread);
    }

    /** Панель унизу вікна (поверх усього вмісту). */
    public static ConceptTabBar attach(Activity a, int selected, Host host) {
        boolean travel = lastTab >= 0 && lastTab != selected && DesignConcept.motion();
        ConceptTabBar t = new ConceptTabBar(a, travel ? lastTab : selected, host);
        if (travel) t.arriveTo = selected;
        else lastTab = selected;
        FrameLayout content = a.findViewById(android.R.id.content);
        // широкий екран (планшет, розкладний, альбомна) — панель не тягнеться на всю ширину, як на iPad
        boolean wide = a.getResources().getConfiguration().screenWidthDp > 520;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(wide ? t.dp(440) : -1, -2,
                wide ? Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL : Gravity.BOTTOM);
        lp.setMargins(t.dp(12), 0, t.dp(12), t.dp(8));
        content.addView(t.shell, lp);
        return t;
    }

    private static final String TAG_SHOWN = "lu_tabbar", TAG_HIDDEN = "lu_tabbar_off";

    /** Скільки місця знизу вікна займає панель вкладок (0 — її тут немає або вона схована). */
    public static int spaceIn(View window) {
        View bar = window.findViewWithTag(TAG_SHOWN);
        if (bar == null || bar.getHeight() == 0) return 0;
        ViewGroup.LayoutParams lp = bar.getLayoutParams();
        return bar.getHeight() + (lp instanceof ViewGroup.MarginLayoutParams ? ((ViewGroup.MarginLayoutParams) lp).bottomMargin : 0);
    }

    public View view() { return shell; }

    public View bar() { return shell; }

    public int selected() { return selected; }

    private boolean shown = true;

    /**
     * Сховати / показати панель (у Налаштуваннях на вкладених сторінках її немає — лише «назад»).
     * Ховається вниз за край екрана з легким згасанням; повертається пружно.
     */
    public void setShown(boolean show, boolean animate) {
        if (show == shown) return;
        shown = show;
        shell.setTag(show ? TAG_SHOWN : TAG_HIDDEN);
        FloatingPlayer.settle(a); // плеєр опускається чи піднімається разом із панеллю
        shell.animate().cancel();
        float off = shell.getHeight() > 0 ? shell.getHeight() + dp(24) : dp(120);
        if (show) shell.setVisibility(View.VISIBLE);
        if (!animate || !DesignConcept.motion() || shell.getHeight() == 0) { // ще не розкладена (старт вікна) — одразу
            shell.setTranslationY(show ? 0f : off);
            shell.setAlpha(show ? 1f : 0f);
            shell.setVisibility(show ? View.VISIBLE : View.INVISIBLE);
            return;
        }
        shell.animate().translationY(show ? 0f : off).alpha(show ? 1f : 0f)
                .setDuration(show ? Motion.SLOW : Motion.NORMAL).setInterpolator(show ? Motion.DECEL : Motion.ACCEL)
                .withEndAction(() -> { if (!shown) shell.setVisibility(View.INVISIBLE); }).start();
    }

    public boolean shown() { return shown; }

    /** Системна смужка жестів знизу: панель стоїть над нею. */
    public void setBottomInset(int px) {
        ViewGroup.LayoutParams lp = shell.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams && ((ViewGroup.MarginLayoutParams) lp).bottomMargin != dp(8) + px) {
            ((ViewGroup.MarginLayoutParams) lp).bottomMargin = dp(8) + px;
            shell.setLayoutParams(lp);
        }
    }

    /**
     * Повернулись у вікно, а вибрана в іншому вікні вкладка — інша: ставимо пігулку туди
     * і ведемо до {@code tab} (без цього вона б «стрибнула» під час переходу).
     */
    public void arrive(int tab) {
        int from = lastTab;
        if (from >= 0 && from != tab && from != selected && DesignConcept.motion()) {
            select(from, false);
            shell.postDelayed(() -> { if (selected == from) select(tab, true); }, 90);
        } else select(tab, false);
    }

    /** Показати вкладку вибраною (екран уже перемкнули). */
    public void select(int tab, boolean animate) {
        lastTab = tab;
        if (tab == selected) return;
        int prev = selected;
        selected = tab;
        boolean anim = animate && DesignConcept.motion();
        paint(anim, prev);
        place(anim);
    }

    // Мої дані: аватарка, лічильник

    /** Моє ім'я й фото — для пункту «Профіль» (запам'ятовується й для інших вікон). */
    public void setMe(String name, String avatarUrl) {
        boolean same = Objects.equals(name, meName) && Objects.equals(avatarUrl, meAvatar);
        meName = name;
        meAvatar = avatarUrl;
        if (!same || profileAvatar.getVisibility() != View.VISIBLE) showMe();
    }

    /** Скільки чатів з непрочитаним — число на «Чатах» (0 — без значка). */
    public void setUnread(int n) {
        chatsUnread = Math.max(0, n);
        if (badge == null) return;
        boolean was = badge.getVisibility() == View.VISIBLE;
        if (chatsUnread <= 0) { badge.setVisibility(View.GONE); return; }
        badge.setText(chatsUnread > 99 ? "99+" : String.valueOf(chatsUnread));
        badge.setVisibility(View.VISIBLE);
        if (!was && DesignConcept.motion() && shell.isAttachedToWindow()) {
            badge.setScaleX(0.4f);
            badge.setScaleY(0.4f);
            badge.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.POP).start();
        }
    }

    private void showMe() {
        String nm = meName != null ? meName.trim() : "";
        if (nm.isEmpty() && (meAvatar == null || meAvatar.isEmpty())) return; // ще не знаємо — лишається значок
        profileIcon.setVisibility(View.GONE);
        profileAvatar.setVisibility(View.VISIBLE);
        profileLetter.setText(nm.isEmpty() ? "" : nm.substring(0, nm.offsetByCodePoints(0, 1)).toUpperCase());
        profileLetter.setVisibility(View.VISIBLE);
        Drawable fill = DesignConcept.avatarFill(nm);
        if (meAvatar == null || meAvatar.isEmpty() || a.isFinishing() || a.isDestroyed()) {
            profileAvatar.setImageDrawable(fill);
            return;
        }
        Glide.with(a).load(Img.avatar(meAvatar)).transform(AvatarCrop.square()).placeholder(fill).error(fill)
                .listener(new RequestListener<Drawable>() {
                    @Override public boolean onLoadFailed(GlideException e, Object m,
                            @NonNull Target<Drawable> t, boolean f) { return false; }
                    @Override public boolean onResourceReady(@NonNull Drawable r, @NonNull Object m,
                            Target<Drawable> t,
                            @NonNull DataSource s, boolean f) {
                        profileLetter.setVisibility(View.GONE);
                        return false;
                    }
                }).into(profileAvatar);
    }

    // Вибір

    /** Пігулка — під вибраним пунктом; з анімацією — пружиною, з легким розтягом у дорозі. */
    private void place(boolean animate) {
        View it = items[selected];
        if (it == null || it.getWidth() == 0 || it.getVisibility() != View.VISIBLE) return;
        int inset = dp(3);
        int w = it.getWidth() - inset * 2, h = it.getHeight();
        ViewGroup.LayoutParams lp = indicator.getLayoutParams();
        if (lp.width != w || lp.height != h) {
            lp.width = w;
            lp.height = h;
            indicator.setLayoutParams(lp);
        }
        float x = bar.getLeft() + it.getLeft() + inset - shell.getPaddingLeft();
        float y = bar.getTop() + it.getTop() - shell.getPaddingTop();
        indicator.setTranslationY(y);
        if (!animate || !placed) {
            if (spring != null) spring.cancel();
            indicator.setTranslationX(x);
            if (!placed) {
                placed = true;
                indicator.setAlpha(1f); // одразу: підпис уже білий, без пігулки його на мить не видно
                if (arriveTo >= 0) { // прийшли з іншої вкладки: пігулка їде від неї до своєї
                    int to = arriveTo, at = selected;
                    arriveTo = -1;
                    // якщо за цей час вкладку вже перемкнули — не перебиваємо
                    shell.postDelayed(() -> { if (selected == at) select(to, true); }, 90);
                }
            }
            return;
        }
        float from = indicator.getTranslationX();
        if (spring == null) {
            spring = new SpringAnimation(indicator, DynamicAnimation.TRANSLATION_X);
            spring.setSpring(new SpringForce().setDampingRatio(0.68f).setStiffness(520f));
        }
        spring.animateToFinalPosition(x);
        // у дорозі пігулка трохи витягується — і повертається, коли доїхала
        float dist = Math.abs(x - from);
        float stretch = 1f + Math.min(0.22f, dist / Math.max(1f, w) * 0.11f);
        indicator.animate().cancel(); // скасовує й поява пігулки, тож прозорість доводимо тут же
        indicator.setPivotX(x > from ? 0f : w);
        indicator.animate().alpha(1f).scaleX(stretch).scaleY(0.94f).setDuration(Motion.FAST).setInterpolator(Motion.EASE)
                .withEndAction(() -> indicator.animate().scaleX(1f).scaleY(1f).setDuration(Motion.SLOW)
                        .setInterpolator(new OvershootInterpolator(2f)).start())
                .start();
    }

    private void paint(boolean animate, int prev) {
        if (profileRing != null) profileRing.setStroke(dp(1.5f), selected == PROFILE ? 0xFFFFFFFF : p.barIcon);
        for (int i = 0; i < 4; i++) {
            boolean on = i == selected;
            int to = on ? 0xFFFFFFFF : p.barIcon;
            ImageView icon = icons[i];
            if (iconOut[i] != 0) icon.setImageResource(on ? iconFill[i] : iconOut[i]); // вибрана — заповнений значок
            TextView label = labels[i];
            label.setTypeface(on ? LuFont.bold() : LuFont.semibold());
            if (animate && (i == selected || i == prev)) {
                ValueAnimator va = ValueAnimator.ofObject(new ArgbEvaluator(), on ? p.barIcon : 0xFFFFFFFF, to);
                va.setDuration(Motion.NORMAL);
                va.setInterpolator(Motion.EASE);
                va.addUpdateListener(x -> {
                    int c = (int) x.getAnimatedValue();
                    icon.setImageTintList(ColorStateList.valueOf(c));
                    label.setTextColor(c);
                });
                va.start();
                if (on) { // підстрибує
                    icon.animate().cancel();
                    icon.setScaleX(0.62f);
                    icon.setScaleY(0.62f);
                    icon.setTranslationY(dp(3));
                    icon.animate().scaleX(1f).scaleY(1f).translationY(0f).setStartDelay(60)
                            .setDuration(Motion.SLOW + 80).setInterpolator(new OvershootInterpolator(3.2f)).start();
                }
            } else {
                icon.setImageTintList(ColorStateList.valueOf(to));
                label.setTextColor(to);
            }
            items[i].setSelected(on);
        }
    }

    // Пункти

    private View item(int tab, int iconRes, String text) {
        LinearLayout item = column(text);
        FrameLayout box = new FrameLayout(a);
        box.setClipChildren(false);
        ImageView icon = new ImageView(a);
        icon.setImageResource(iconRes);
        box.addView(icon, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        if (tab == CHATS) box.addView(badge(), badgeLp());
        item.addView(box, new LinearLayout.LayoutParams(dp(56), dp(26)));
        TextView label = label(text);
        item.addView(label, labelLp());
        item.setOnClickListener(v -> {
            if (tab == selected) { nudge(icon); host.onReselect(tab); return; }
            host.onTab(tab);
        });
        items[tab] = item;
        icons[tab] = icon;
        labels[tab] = label;
        iconOut[tab] = iconRes;
        iconFill[tab] = iconRes == R.drawable.lu_ic_group ? R.drawable.lu_ic_group_fill
                : iconRes == R.drawable.lu_ic_chat_bubble ? R.drawable.lu_ic_chat_bubble_fill
                : iconRes == R.drawable.lu_ic_gear ? R.drawable.lu_ic_gear_fill : iconRes;
        return item;
    }

    /** «Профіль»: моя аватарка (заокруглений квадрат), доки не відома — значок людини. */
    private View profileItem() {
        String text = L.t("Профіль");
        LinearLayout item = column(text);
        FrameLayout box = new FrameLayout(a);
        profileIcon = new ImageView(a);
        profileIcon.setImageResource(R.drawable.lu_ic_person);
        profileIcon.setImageTintList(ColorStateList.valueOf(p.barIcon));
        box.addView(profileIcon, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));

        FrameLayout av = new FrameLayout(a);
        GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(dp(8));
        ring.setStroke(dp(1.5f), p.barIcon);
        av.setForeground(ring);
        profileRing = ring;
        profileAvatar = new ImageView(a);
        profileAvatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable clip = new GradientDrawable();
        clip.setCornerRadius(dp(8));
        clip.setColor(p.card);
        profileAvatar.setBackground(clip);
        profileAvatar.setClipToOutline(true);
        profileAvatar.setVisibility(View.GONE);
        av.addView(profileAvatar, new FrameLayout.LayoutParams(-1, -1));
        profileLetter = new TextView(a);
        profileLetter.setTextColor(0xFFFFFFFF);
        profileLetter.setTextSize(11f);
        profileLetter.setTypeface(LuFont.semibold());
        profileLetter.setGravity(Gravity.CENTER);
        profileLetter.setVisibility(View.GONE);
        av.addView(profileLetter, new FrameLayout.LayoutParams(-1, -1));
        box.addView(av, new FrameLayout.LayoutParams(dp(25), dp(25), Gravity.CENTER));

        item.addView(box, new LinearLayout.LayoutParams(dp(56), dp(26)));
        TextView label = label(text);
        label.setTypeface(LuFont.semibold());
        label.setTextColor(p.barIcon);
        item.addView(label, labelLp());
        item.setOnClickListener(v -> {
            if (selected == PROFILE) { nudge(box); host.onReselect(PROFILE); return; }
            host.onTab(PROFILE);
        });
        item.setOnLongClickListener(v -> { // як у Telegram: затиснути «Профіль» — перемкнути акаунт
            AccountsSheet.show(a);
            return true;
        });
        items[PROFILE] = item;
        icons[PROFILE] = profileIcon;
        labels[PROFILE] = label;
        return item;
    }

    @SuppressLint("ClickableViewAccessibility")
    private LinearLayout column(String text) {
        LinearLayout item = new LinearLayout(a);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        item.setPadding(0, dp(6), 0, dp(5));
        item.setClipChildren(false);
        item.setClipToPadding(false); // лічильник виступає над іконкою, інакше його верх зрізає
        item.setContentDescription(text);
        item.setOnTouchListener((v, e) -> { // натиск — легкий «тік», хвиля під пунктом і стискання
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN)
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if (!DesignConcept.motion()) return false;
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(Motion.FAST).setInterpolator(Motion.EASE).start();
                ripple(v);
            }
            else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL)
                v.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.POP).start();
            return false;
        });
        return item;
    }

    /** М'яка хвиля акценту з-під пункту: розходиться й гасне (між пігулкою і значками). */
    private void ripple(View item) {
        if (item.getWidth() == 0) return;
        View w = new View(a);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor((p.accent & 0x00FFFFFF) | (p.dark ? 0x40000000 : 0x2E000000));
        w.setBackground(g);
        int s = dp(52);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(s, s);
        w.setTranslationX(bar.getLeft() + item.getLeft() + item.getWidth() / 2f - s / 2f - shell.getPaddingLeft());
        w.setTranslationY(bar.getTop() + item.getTop() + item.getHeight() / 2f - s / 2f - shell.getPaddingTop());
        w.setElevation(dp(2.5f)); // над пігулкою, під значками
        w.setScaleX(0.3f);
        w.setScaleY(0.3f);
        shell.addView(w, 1, lp);
        w.animate().scaleX(1.5f).scaleY(1.5f).alpha(0f).setDuration(Motion.SLOW + 160).setInterpolator(Motion.DECEL)
                .withEndAction(() -> shell.removeView(w)).start();
    }

    /** Повторний натиск на вибрану вкладку — значок коротко хитається. */
    private void nudge(View icon) {
        if (icon == null || !DesignConcept.motion()) return;
        icon.animate().cancel();
        icon.setRotation(0f);
        icon.animate().rotation(-12f).setDuration(80).setInterpolator(Motion.EASE)
                .withEndAction(() -> icon.animate().rotation(9f).setDuration(110)
                        .withEndAction(() -> icon.animate().rotation(0f).setDuration(Motion.NORMAL).setInterpolator(new OvershootInterpolator(2.5f)).start())
                        .start()).start();
    }

    private TextView label(String text) {
        TextView label = new TextView(a);
        label.setText(text);
        label.setTextSize(10f);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setIncludeFontPadding(false);
        return label;
    }

    private LinearLayout.LayoutParams labelLp() {
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = dp(3);
        return tl;
    }

    private View badge() {
        badge = new TextView(a);
        badge.setTextColor(0xFFFFFFFF);
        badge.setTextSize(10f);
        badge.setTypeface(LuFont.bold());
        badge.setGravity(Gravity.CENTER);
        badge.setIncludeFontPadding(false);
        badge.setMinWidth(dp(17));
        badge.setPadding(dp(4), 0, dp(4), 0);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(9));
        g.setColor(p.red);
        g.setStroke(dp(2), p.themed ? p.card : p.dark ? 0xFF1C1C24 : 0xFFFFFFFF); // «виріз» навколо — читається і на пігулці
        badge.setBackground(g);
        badge.setElevation(dp(1));
        badge.setVisibility(View.GONE);
        return badge;
    }

    private FrameLayout.LayoutParams badgeLp() {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, dp(17), Gravity.CENTER);
        lp.leftMargin = dp(20); // правий верхній кут іконки
        lp.bottomMargin = dp(13);
        return lp;
    }

    // Режим «Змін.»

    /** Дія панелі в режимі «Змін.» (вкладки на цей час ховаються). */
    public static final class Act {
        final int icon; final String text; final Runnable run;
        public Act(int icon, String text, Runnable run) { this.icon = icon; this.text = text; this.run = run; }
    }

    private final List<View> actionViews = new ArrayList<>();

    /** Замість вкладок — дії над вибраними чатами. Повторний виклик оновлює підписи. */
    public void showActions(boolean enabled, Act... acts) {
        boolean first = actionViews.isEmpty();
        for (View v : actionViews) bar.removeView(v);
        actionViews.clear();
        for (int i = 0; i < bar.getChildCount(); i++) bar.getChildAt(i).setVisibility(View.GONE);
        indicator.animate().cancel();
        indicator.setVisibility(View.GONE);
        for (Act x : acts) {
            View v = action(x.icon, x.text, x.run);
            v.setEnabled(enabled);
            v.setAlpha(enabled ? 1f : 0.4f);
            tintAction(v, enabled ? p.ink : p.barIcon);
            actionViews.add(v);
            bar.addView(v, weight());
            if (first && DesignConcept.motion()) {
                v.setAlpha(0f);
                v.setTranslationY(dp(6));
                v.animate().alpha(enabled ? 1f : 0.4f).translationY(0f).setDuration(Motion.NORMAL).setInterpolator(Motion.EASE).start();
            }
        }
    }

    public void hideActions() {
        if (actionViews.isEmpty()) return;
        for (View v : actionViews) bar.removeView(v);
        actionViews.clear();
        for (int i = 0; i < bar.getChildCount(); i++) {
            View v = bar.getChildAt(i);
            v.setVisibility(View.VISIBLE);
            if (DesignConcept.motion()) {
                v.setAlpha(0f);
                v.animate().alpha(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.EASE).start();
            }
        }
        indicator.setVisibility(View.VISIBLE);
        indicator.setScaleX(1f);
        indicator.setScaleY(1f);
        if (DesignConcept.motion()) {
            indicator.setAlpha(0f);
            indicator.animate().alpha(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.EASE).start();
        }
        bar.post(() -> place(false));
    }

    /** Пункт-дія (режим «Змін.»): значок і підпис, без вибору. */
    private View action(int iconRes, String text, Runnable click) {
        LinearLayout item = column(text);
        ImageView icon = new ImageView(a);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(p.barIcon));
        FrameLayout box = new FrameLayout(a);
        box.addView(icon, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        item.addView(box, new LinearLayout.LayoutParams(dp(56), dp(26)));
        TextView label = label(text);
        label.setTypeface(LuFont.semibold());
        label.setTextColor(p.barIcon);
        item.addView(label, labelLp());
        item.setOnClickListener(v -> click.run());
        return item;
    }

    private static void tintAction(View item, int color) {
        if (!(item instanceof LinearLayout)) return;
        LinearLayout l = (LinearLayout) item;
        View box = l.getChildAt(0);
        if (box instanceof FrameLayout && ((FrameLayout) box).getChildAt(0) instanceof ImageView)
            ((ImageView) ((FrameLayout) box).getChildAt(0)).setImageTintList(ColorStateList.valueOf(color));
        if (l.getChildAt(1) instanceof TextView) ((TextView) l.getChildAt(1)).setTextColor(color);
    }

    private LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0, -2, 1f); }

    private int dp(float v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    private static int lighten(int c, float t) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        r += (int) ((255 - r) * t); g += (int) ((255 - g) * t); b += (int) ((255 - b) * t);
        return (c & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    // Переходи

    /** Сторінка вікна без панелі (панель стоїть на місці, їде лише вміст). */
    private static View page(Activity a) {
        ViewGroup content = a.findViewById(android.R.id.content);
        return content != null && content.getChildCount() > 0 ? content.getChildAt(0) : null;
    }

    /**
     * Вміст вкладки заїжджає з боку, де стоїть її пункт на панелі (dir: −1 — зліва, 1 — справа),
     * разом із перехресним згасанням вікна. Сама панель не рухається — їде лише пігулка.
     */
    public static void slideIn(Activity a, int dir) {
        View pg = page(a);
        if (pg == null || !DesignConcept.motion()) return;
        float d = a.getResources().getDisplayMetrics().density;
        pg.animate().cancel();
        pg.setTranslationX(dir * 28 * d);
        pg.animate().translationX(0f).setDuration(Motion.SLOW + 40).setInterpolator(Motion.DECEL).start();
    }

    /** Вміст іде в бік вкладки, з якої пішли (dir: −1 — вліво, 1 — вправо). */
    public static void slideOut(Activity a, int dir) {
        View pg = page(a);
        if (pg == null || !DesignConcept.motion()) return;
        float d = a.getResources().getDisplayMetrics().density;
        pg.animate().cancel();
        pg.animate().translationX(dir * 28 * d).setDuration(Motion.FAST).setInterpolator(Motion.ACCEL)
                .withEndAction(() -> pg.setTranslationX(0f)).start();
    }

    /**
     * Перемикання вкладок між вікнами (без анімації, якщо анімації вимкнені). Рухається лише верхнє вікно: нове проявляється
     * над старим (opening) або старе тане над тим, що під ним. Нижнє завжди непрозоре — інакше екран на мить темнів.
     */
    @SuppressWarnings("deprecation")
    public static void crossfade(Activity a, boolean opening) {
        if (DesignConcept.motion()) a.overridePendingTransition(opening ? R.anim.lu_v2_fade_in : R.anim.lu_v2_hold,
                opening ? R.anim.lu_v2_hold : R.anim.lu_v2_fade_out);
        else a.overridePendingTransition(0, 0);
    }

    /** Відкриття сторінки (чату) — заїжджає справа. */
    @SuppressWarnings("deprecation")
    public static void push(Activity a) {
        if (DesignConcept.motion()) a.overridePendingTransition(R.anim.lu_v2_push_in, R.anim.lu_v2_push_out);
        else a.overridePendingTransition(0, 0);
    }

    /** Закриття сторінки — виїжджає вправо. */
    @SuppressWarnings("deprecation")
    public static void pop(Activity a) {
        if (DesignConcept.motion()) a.overridePendingTransition(R.anim.lu_v2_pop_in, R.anim.lu_v2_pop_out);
        else a.overridePendingTransition(0, 0);
    }
}
