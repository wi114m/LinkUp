package com.linkup.linkupmobile.ui.chat;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.text.TextUtils;
import android.util.Rational;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.OneShotPreDrawListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.bumptech.glide.Glide;
import com.github.chrisbanes.photoview.PhotoView;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.MediaRestore;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Перегляд фото й відео чату.
 *  • Відкриття/закриття — справжній «морф»: мініатюра з закругленими кутами (обрізана по центру) плавно стає
 *    повним фото (вписаним в екран) і назад — без стрибків і підміни картинки.
 *  • Тло — розмита версія поточного фото (Android 12+), над ним — скляні панелі в стилі LinkUp:
 *    шапка (аватар, автор, час, «3 / 12»), стрічка мініатюр і плаваюча панель дій.
 *  • Гортання між усіма фото/відео чату з глибиною, тап — сховати панелі, двічі тапнути — збільшити,
 *    потягнути вгору/вниз — закрити (фото «повертається» у свою бульбашку).
 */
public final class MediaViewer {

    public static final class Item {
        public final String url, thumb, author, avatar;
        public final boolean video;
        public final Message message;

        public Item(String url, String thumb, boolean video, Message message, String author) {
            this(url, thumb, video, message, author, message != null ? message.getSenderAvatarUrl() : null);
        }

        public Item(String url, String thumb, boolean video, Message message, String author, String avatar) {
            this.url = url;
            this.thumb = thumb;
            this.video = video;
            this.message = message;
            this.author = author;
            this.avatar = avatar;
        }
    }

    public interface Host {
        default void reply(Message m) { }
        default void forward(Message m) { }
        default void showInChat(Message m) { }
        /** Мініатюра повідомлення в чаті (щоб закриття «прилетіло» в неї) або null. */
        default View thumbOf(Message m) { return null; }
        default void onClosed() { }
    }

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMMM, HH:mm", L.locale());
    private static final PathInterpolator OPEN = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final PathInterpolator SHUT = new PathInterpolator(0.3f, 0f, 0.1f, 1f);

    private final Activity a;
    private final List<Item> items;
    private final Host host;
    private final float d;
    private final int accent;
    private FrameLayout root;
    private View backdrop, top, bottom;
    private ImageView ambient;
    private ViewPager2 pager;
    private RecyclerView strip;
    private TextView title, sub, counter;
    private ImageView avatar;
    private TextView avatarLetter;
    private boolean chrome = true, closing, opened;
    private View from;
    private Drawable fromDrawable;
    private int startIndex;
    private OnBackPressedCallback back;
    private Boolean lightBars;
    private VideoView playing;
    private MediaController controller;
    /** Відкритий переглядач (для «картинки в картинці»). */
    private static MediaViewer current;
    private Insets bars = Insets.NONE;

    private MediaViewer(Activity a, List<Item> items, Host host) {
        this.a = a;
        this.items = items;
        this.host = host != null ? host : new Host() { };
        this.d = a.getResources().getDisplayMetrics().density;
        this.accent = LuTheme.accent(a);
    }

    public static MediaViewer open(Activity a, List<Item> items, int index, View from, Host host) {
        if (a == null || items == null || items.isEmpty()) return null;
        MediaViewer v = new MediaViewer(a, items, host);
        v.show(Math.max(0, Math.min(index, items.size() - 1)), from);
        return v;
    }

    private int dp(float v) { return Math.round(v * d); }

    /** Чи грає зараз відео — тоді вихід з LinkUp переводить його в «картинку в картинці». */
    public static boolean pipReady() {
        MediaViewer v = current;
        return v != null && !v.closing && v.playing != null && v.playing.isPlaying();
    }

    /** Пропорції відео для маленького вікна (Android дозволяє від 1:2,39 до 2,39:1). */
    public static Rational pipAspect() {
        MediaViewer v = current;
        int w = v != null && v.playing != null ? v.playing.getWidth() : 16;
        int h = v != null && v.playing != null ? v.playing.getHeight() : 9;
        if (w <= 0 || h <= 0) { w = 16; h = 9; }
        float r = Math.max(1f / 2.3f, Math.min(2.3f, (float) w / h));
        return new Rational(Math.round(r * 1000), 1000);
    }

    /** У маленькому вікні — лише відео, без панелей. */
    public static void pip(boolean on) {
        MediaViewer v = current;
        if (v == null) return;
        if (v.controller != null) v.controller.hide();
        int bars = on ? View.GONE : (v.chrome ? View.VISIBLE : View.INVISIBLE);
        if (v.top != null) v.top.setVisibility(bars);
        if (v.bottom != null) v.bottom.setVisibility(bars);
        if (v.ambient != null) v.ambient.setVisibility(on ? View.GONE : View.VISIBLE);
    }

    // Морф: мініатюра ⇄ повне фото

    /** Малює картинку в прямокутнику img, обрізану заокругленим clip; обидва плавно змінюються. */
    private static final class Morph extends View {
        Drawable dr;
        final RectF img0 = new RectF(), img1 = new RectF(), clip0 = new RectF(), clip1 = new RectF();
        float r0, r1, t;
        private final RectF img = new RectF(), clip = new RectF();
        private final Path path = new Path();

        Morph(Context c) { super(c); }

        private static float lerp(float x, float y, float t) { return x + (y - x) * t; }

        @Override
        protected void onDraw(@NonNull Canvas c) {
            if (dr == null) return;
            img.set(lerp(img0.left, img1.left, t), lerp(img0.top, img1.top, t), lerp(img0.right, img1.right, t), lerp(img0.bottom, img1.bottom, t));
            clip.set(lerp(clip0.left, clip1.left, t), lerp(clip0.top, clip1.top, t), lerp(clip0.right, clip1.right, t), lerp(clip0.bottom, clip1.bottom, t));
            float r = lerp(r0, r1, t);
            path.reset();
            path.addRoundRect(clip, r, r, Path.Direction.CW);
            int s = c.save();
            c.clipPath(path);
            dr.setBounds(Math.round(img.left), Math.round(img.top), Math.round(img.right), Math.round(img.bottom));
            dr.draw(c);
            c.restoreToCount(s);
        }
    }

    /** Копія картинки мініатюри (щоб не чіпати межі оригіналу в чаті). */
    private static Drawable copyOf(View v) {
        if (!(v instanceof ImageView)) return null;
        Drawable dr = ((ImageView) v).getDrawable();
        if (dr == null || dr.getIntrinsicWidth() <= 0 || dr.getIntrinsicHeight() <= 0) return null;
        Drawable.ConstantState cs = dr.getConstantState();
        return cs != null ? cs.newDrawable().mutate() : null;
    }

    /** Прямокутник view у координатах вікна переглядача. */
    private RectF rectOf(View v) {
        if (v == null || !v.isAttachedToWindow() || v.getWidth() == 0) return null;
        int[] l = new int[2], r = new int[2];
        v.getLocationInWindow(l);
        root.getLocationInWindow(r);
        RectF out = new RectF(l[0] - r[0], l[1] - r[1], l[0] - r[0] + v.getWidth(), l[1] - r[1] + v.getHeight());
        // за краєм екрана (прокрутили) — летіти нікуди
        if (out.bottom < 0 || out.top > root.getHeight()) return null;
        return out;
    }

    private static RectF crop(RectF box, float iw, float ih) {
        float s = Math.max(box.width() / iw, box.height() / ih);
        float w = iw * s, h = ih * s;
        return new RectF(box.centerX() - w / 2f, box.centerY() - h / 2f, box.centerX() + w / 2f, box.centerY() + h / 2f);
    }

    private RectF fit(float iw, float ih) {
        float W = root.getWidth(), H = root.getHeight();
        float s = Math.min(W / iw, H / ih);
        float w = iw * s, h = ih * s;
        return new RectF((W - w) / 2f, (H - h) / 2f, (W + w) / 2f, (H + h) / 2f);
    }

    private Morph morph;

    private Morph newMorph(Drawable dr) {
        Morph m = new Morph(a);
        m.dr = dr;
        root.addView(m, root.indexOfChild(pager) + 1, new FrameLayout.LayoutParams(-1, -1)); // над сторінками, під панелями
        return m;
    }

    // Побудова

    private void show(int index, View fromView) {
        from = fromView;
        fromDrawable = copyOf(fromView);
        startIndex = index;
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        root = new DragLayout(a);
        root.setClickable(true);
        root.setFocusable(true);
        root.setClipChildren(false);

        backdrop = new View(a);
        backdrop.setBackgroundColor(0xFF05060C);
        backdrop.setAlpha(0f);
        root.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));

        ambient = new ImageView(a);
        ambient.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ambient.setAlpha(0f);
        if (Build.VERSION.SDK_INT >= 31) {
            ambient.setRenderEffect(RenderEffect.createBlurEffect(dp(70), dp(70), Shader.TileMode.CLAMP));
        }
        root.addView(ambient, new FrameLayout.LayoutParams(-1, -1));

        pager = new ViewPager2(a);
        pager.setOffscreenPageLimit(1);
        pager.setAdapter(new Pages());
        pager.setCurrentItem(index, false);
        pager.setPageTransformer((page, pos) -> {
            float k = Math.min(1f, Math.abs(pos));
            page.setScaleX(1f - 0.1f * k);
            page.setScaleY(1f - 0.1f * k);
            page.setAlpha(1f - 0.5f * k);
        });
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override public void onPageSelected(int position) {
                stopVideo();
                bindHeader(position);
                bindAmbient(position);
                if (strip != null) {
                    strip.getAdapter().notifyDataSetChanged();
                    strip.smoothScrollToPosition(position);
                }
            }
        });
        pager.setAlpha(0f);
        root.addView(pager, new FrameLayout.LayoutParams(-1, -1));

        WindowInsetsCompat wi = ViewCompat.getRootWindowInsets(decor);
        if (wi != null) bars = wi.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());

        top = buildTop();
        bottom = buildBottom();
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        decor.addView(root, new FrameLayout.LayoutParams(-1, -1));
        current = this;
        bindHeader(index);
        bindAmbient(index);

        WindowInsetsControllerCompat ic = ViewCompat.getWindowInsetsController(decor);
        if (ic != null) {
            lightBars = ic.isAppearanceLightStatusBars();
            ic.setAppearanceLightStatusBars(false);
            ic.setAppearanceLightNavigationBars(false);
        }
        if (a instanceof ComponentActivity) {
            back = new OnBackPressedCallback(true) {
                @Override public void handleOnBackPressed() { close(0); }
            };
            ((ComponentActivity) a).getOnBackPressedDispatcher().addCallback(back);
        }
        InputMethodManager imm = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(decor.getWindowToken(), 0);

        top.setAlpha(0f);
        top.setTranslationY(-dp(16));
        bottom.setAlpha(0f);
        bottom.setTranslationY(dp(24));
        OneShotPreDrawListener.add(root, this::enter);
    }

    private GradientDrawable glass(float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(radius);
        g.setColor(0xB3141624);
        g.setStroke(Math.max(1, dp(1)), 0x24FFFFFF);
        return g;
    }

    private View glassCircle(int icon, Runnable click, String desc) {
        ImageView b = new ImageView(a);
        b.setImageResource(icon);
        b.setColorFilter(Color.WHITE);
        b.setPadding(dp(11), dp(11), dp(11), dp(11));
        GradientDrawable g = glass(dp(22));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), g, null));
        b.setContentDescription(desc);
        b.setOnClickListener(v -> click.run());
        return b;
    }

    private View buildTop() {
        LinearLayout t = new LinearLayout(a);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(12), bars.top + dp(8), dp(12), dp(8));
        t.addView(glassCircle(R.drawable.lu_ic_back, () -> close(0), L.t("Назад")), new LinearLayout.LayoutParams(dp(44), dp(44)));

        // скляна «пігулка» з автором і часом
        LinearLayout who = new LinearLayout(a);
        who.setGravity(Gravity.CENTER_VERTICAL);
        who.setBackground(glass(dp(22)));
        who.setPadding(dp(5), dp(5), dp(16), dp(5));
        FrameLayout av = new FrameLayout(a);
        avatar = new ImageView(a);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        av.addView(avatar, new FrameLayout.LayoutParams(-1, -1));
        avatarLetter = new TextView(a);
        avatarLetter.setGravity(Gravity.CENTER);
        avatarLetter.setTextColor(Color.WHITE);
        avatarLetter.setTextSize(13f);
        avatarLetter.setTypeface(LuFont.extrabold());
        GradientDrawable lg = new GradientDrawable();
        lg.setShape(GradientDrawable.OVAL);
        lg.setColor(accent);
        avatarLetter.setBackground(lg);
        av.addView(avatarLetter, new FrameLayout.LayoutParams(-1, -1));
        who.addView(av, new LinearLayout.LayoutParams(dp(34), dp(34)));
        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        title = new TextView(a);
        title.setTextColor(Color.WHITE);
        title.setTextSize(14.5f);
        title.setTypeface(LuFont.extrabold());
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        sub = new TextView(a);
        sub.setTextColor(0xB3FFFFFF);
        sub.setTextSize(11.5f);
        sub.setTypeface(LuFont.semibold());
        sub.setSingleLine(true);
        texts.addView(title);
        texts.addView(sub);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.setMarginStart(dp(9));
        who.addView(texts, tl);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(dp(8));
        wl.setMarginEnd(dp(8));
        // пігулка — за шириною вмісту, але не ширша за доступне
        LinearLayout holder = new LinearLayout(a);
        holder.addView(who, new LinearLayout.LayoutParams(-2, dp(44)));
        t.addView(holder, wl);

        counter = new TextView(a);
        counter.setTextColor(Color.WHITE);
        counter.setTextSize(12.5f);
        counter.setTypeface(LuFont.bold());
        counter.setGravity(Gravity.CENTER);
        counter.setPadding(dp(12), 0, dp(12), 0);
        counter.setBackground(glass(dp(16)));
        t.addView(counter, new LinearLayout.LayoutParams(-2, dp(32)));
        return t;
    }

    private View buildBottom() {
        LinearLayout b = new LinearLayout(a);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER_HORIZONTAL);
        b.setPadding(dp(14), dp(8), dp(14), bars.bottom + dp(14));

        if (items.size() > 1) {
            strip = new RecyclerView(a);
            strip.setLayoutManager(new LinearLayoutManager(a, LinearLayoutManager.HORIZONTAL, false));
            strip.setItemAnimator(null);
            strip.setOverScrollMode(View.OVER_SCROLL_NEVER);
            strip.setClipToPadding(false);
            strip.setAdapter(new Strip());
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, dp(52));
            sl.bottomMargin = dp(10);
            b.addView(strip, sl);
            strip.post(() -> {
                int side = Math.max(0, (strip.getWidth() - dp(44)) / 2);
                strip.setPadding(side, 0, side, 0);
                ((LinearLayoutManager) strip.getLayoutManager()).scrollToPositionWithOffset(pager.getCurrentItem(), 0);
            });
        }

        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER);
        bar.setBackground(glass(dp(28)));
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));
        action(bar, R.drawable.lu_ic_reply, L.t("Відповісти"), () -> { Item it = current(); if (it != null && it.message != null) { close(0); host.reply(it.message); } });
        action(bar, R.drawable.lu_ic_forward, L.t("Переслати"), () -> { Item it = current(); if (it != null && it.message != null) host.forward(it.message); });
        action(bar, R.drawable.lu_ic_download, L.t("Зберегти"), this::save);
        action(bar, R.drawable.lu_ic_share, L.t("Поділитися"), this::share);
        action(bar, R.drawable.lu_ic_chat_bubble, L.t("У чаті"), () -> { Item it = current(); if (it != null && it.message != null) { close(0); host.showInChat(it.message); } });
        b.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        return b;
    }

    private void action(LinearLayout row, int icon, String label, Runnable run) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setPadding(0, dp(8), 0, dp(7));
        GradientDrawable press = new GradientDrawable();
        press.setCornerRadius(dp(22));
        press.setColor(Color.WHITE);
        c.setBackground(new RippleDrawable(ColorStateList.valueOf(0x29FFFFFF), null, press));
        ImageView ic = new ImageView(a);
        ic.setImageResource(icon);
        ic.setColorFilter(Color.WHITE);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(22), dp(22));
        il.gravity = Gravity.CENTER_HORIZONTAL;
        c.addView(ic, il);
        TextView t = new TextView(a);
        t.setText(label);
        t.setTextColor(0xD9FFFFFF);
        t.setTextSize(10.5f);
        t.setTypeface(LuFont.semibold());
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(2), dp(5), dp(2), 0);
        // підпис — рівно під значком (у вертикальному LinearLayout без параметрів він тягнувся на всю ширину й лип ліворуч)
        c.addView(t, new LinearLayout.LayoutParams(-1, -2));
        c.setOnClickListener(v -> {
            v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).withEndAction(() ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.POP).start()).start();
            run.run();
        });
        row.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
    }

    private Item current() {
        int i = pager != null ? pager.getCurrentItem() : -1;
        return i >= 0 && i < items.size() ? items.get(i) : null;
    }

    private void bindHeader(int i) {
        Item it = i >= 0 && i < items.size() ? items.get(i) : null;
        if (it == null) return;
        String name = it.author != null && !it.author.isEmpty() ? it.author : (it.video ? L.t("Відео") : L.t("Фото"));
        title.setText(name);
        String when = "";
        if (it.message != null && it.message.getCreatedAt() != null) {
            try {
                when = OffsetDateTime.parse(it.message.getCreatedAt()).atZoneSameInstant(ZoneId.systemDefault()).format(WHEN);
            } catch (Exception ignored) { }
        }
        sub.setText(when.isEmpty() ? (it.video ? L.t("Відео") : L.t("Фото")) : when);
        counter.setText((i + 1) + " / " + items.size());
        counter.setVisibility(items.size() > 1 ? View.VISIBLE : View.GONE);
        String n = name.trim();
        avatarLetter.setText(n.isEmpty() ? "•" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase());
        avatar.bringToFront(); // літера лишається під фото: якщо воно не завантажилось, місце не порожнє
        if (it.avatar != null && !it.avatar.isEmpty()) {
            Glide.with(a).load(Img.avatar(it.avatar)).transform(AvatarCrop.get()).into(avatar);
        } else {
            Glide.with(a).clear(avatar);
            avatar.setImageDrawable(null);
        }
        boolean hasMsg = it.message != null;
        ViewGroup bar = (ViewGroup) ((ViewGroup) bottom).getChildAt(((ViewGroup) bottom).getChildCount() - 1);
        bar.getChildAt(0).setVisibility(hasMsg ? View.VISIBLE : View.GONE);
        bar.getChildAt(1).setVisibility(hasMsg ? View.VISIBLE : View.GONE);
        bar.getChildAt(4).setVisibility(hasMsg ? View.VISIBLE : View.GONE);
    }

    /** Тло — те саме фото, сильно розмите (кольори «розливаються» навколо). */
    private void bindAmbient(int i) {
        if (Build.VERSION.SDK_INT < 31 || i < 0 || i >= items.size()) return;
        Item it = items.get(i);
        Glide.with(a).load(it.video ? (it.thumb != null ? it.thumb : it.url) : it.url).override(160).centerCrop().into(ambient);
        if (opened) {
            ambient.animate().cancel();
            ambient.setAlpha(0.2f);
            ambient.animate().alpha(0.5f).setDuration(Motion.SLOW).start();
        }
    }

    // Сторінки

    private final class Pages extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override public int getItemCount() { return items.size(); }
        @Override public int getItemViewType(int p) { return items.get(p).video ? 1 : 0; }

        @NonNull @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            FrameLayout f = new FrameLayout(a);
            f.setLayoutParams(new RecyclerView.LayoutParams(-1, -1));
            if (type == 0) {
                PhotoView pv = new PhotoView(a);
                pv.setMaximumScale(6f);
                pv.setMediumScale(2.5f);
                pv.setOnViewTapListener((v, x, y) -> toggleChrome());
                pv.setOnOutsidePhotoTapListener(v -> toggleChrome());
                f.addView(pv, new FrameLayout.LayoutParams(-1, -1));
            } else {
                ImageView cover = new ImageView(a);
                cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
                f.addView(cover, new FrameLayout.LayoutParams(-1, -1));
                VideoView vv = new VideoView(a);
                vv.setVisibility(View.GONE);
                f.addView(vv, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
                ProgressBar pb = new ProgressBar(a);
                pb.setIndeterminateTintList(ColorStateList.valueOf(Color.WHITE));
                pb.setVisibility(View.GONE);
                f.addView(pb, new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.CENTER));
                ImageView play = new ImageView(a);
                play.setImageResource(R.drawable.lu_ic_play);
                play.setColorFilter(Color.WHITE);
                play.setPadding(dp(20), dp(20), dp(16), dp(20));
                play.setBackground(glass(dp(36)));
                f.addView(play, new FrameLayout.LayoutParams(dp(72), dp(72), Gravity.CENTER));
            }
            return new RecyclerView.ViewHolder(f) { };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int p) {
            Item it = items.get(p);
            FrameLayout f = (FrameLayout) h.itemView;
            boolean first = p == startIndex && fromDrawable != null;
            if (!it.video) {
                PhotoView pv = (PhotoView) f.getChildAt(0);
                pv.setScale(1f, false);
                // поки вантажиться повне фото — мініатюра з чату (та сама, що летіла): без «миготіння»
                Drawable ph = first ? fromDrawable.getConstantState() != null ? fromDrawable.getConstantState().newDrawable() : null : null;
                if (ph != null) pv.setImageDrawable(ph);
                Glide.with(a).load(it.url).placeholder(ph).dontAnimate().fitCenter().into(pv);
                return;
            }
            ImageView cover = (ImageView) f.getChildAt(0);
            VideoView vv = (VideoView) f.getChildAt(1);
            ProgressBar pb = (ProgressBar) f.getChildAt(2);
            View play = f.getChildAt(3);
            vv.setVisibility(View.GONE);
            pb.setVisibility(View.GONE);
            cover.setVisibility(View.VISIBLE);
            play.setVisibility(View.VISIBLE);
            Drawable ph = first ? fromDrawable.getConstantState() != null ? fromDrawable.getConstantState().newDrawable() : null : null;
            Glide.with(a).load(it.thumb != null ? it.thumb : it.url).placeholder(ph).dontAnimate().fitCenter().into(cover);
            play.setOnClickListener(v -> startVideo(it, cover, vv, pb, play));
            cover.setOnClickListener(v -> toggleChrome());
        }
    }

    /** Стрічка мініатюр: поточна — у кільці акценту, решта приглушені; тап — перейти. */
    private final class Strip extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override public int getItemCount() { return items.size(); }

        @NonNull @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            FrameLayout f = new FrameLayout(a);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(dp(44), dp(52));
            lp.setMargins(dp(3), 0, dp(3), 0);
            f.setLayoutParams(lp);
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setClipToOutline(true);
            GradientDrawable sh = new GradientDrawable();
            sh.setCornerRadius(dp(10));
            sh.setColor(0x33FFFFFF);
            iv.setBackground(sh);
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            View ring = new View(a);
            f.addView(ring, new FrameLayout.LayoutParams(-1, -1));
            return new RecyclerView.ViewHolder(f) { };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int p) {
            Item it = items.get(p);
            FrameLayout f = (FrameLayout) h.itemView;
            ImageView iv = (ImageView) f.getChildAt(0);
            View ring = f.getChildAt(1);
            Glide.with(a).load(it.video ? (it.thumb != null ? it.thumb : it.url) : it.url).override(dp(88)).centerCrop().into(iv);
            boolean on = p == pager.getCurrentItem();
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(10));
            g.setColor(Color.TRANSPARENT);
            if (on) g.setStroke(dp(2), Color.WHITE);
            ring.setBackground(g);
            f.animate().alpha(on ? 1f : 0.5f).scaleX(on ? 1f : 0.86f).scaleY(on ? 1f : 0.86f).setDuration(Motion.FAST).start();
            f.setOnClickListener(v -> pager.setCurrentItem(h.getBindingAdapterPosition(), true));
        }
    }

    private void startVideo(Item it, ImageView cover, VideoView vv, ProgressBar pb, View play) {
        stopVideo();
        play.setVisibility(View.GONE);
        pb.setVisibility(View.VISIBLE);
        vv.setVisibility(View.VISIBLE);
        MediaController mc = new MediaController(a);
        mc.setAnchorView(vv);
        vv.setMediaController(mc);
        controller = mc;
        vv.setVideoURI(Uri.parse(it.url));
        vv.setOnPreparedListener(mp -> {
            pb.setVisibility(View.GONE);
            cover.setVisibility(View.GONE);
            vv.start();
            setChrome(false);
        });
        vv.setOnCompletionListener(mp -> { play.setVisibility(View.VISIBLE); setChrome(true); });
        vv.setOnErrorListener((mp, w, e) -> {
            pb.setVisibility(View.GONE);
            vv.setVisibility(View.GONE);
            cover.setVisibility(View.VISIBLE);
            play.setVisibility(View.VISIBLE);
            if (MediaRestore.isOurs(it.url)) {
                // відео вже лише в архіві на сервері коледжу — просимо повернути й пояснюємо
                MediaRestore.request(it.url,
                        st -> MediaRestore.explain(a, st));
            } else {
                Toast.makeText(a, L.t("Не вдалося відтворити відео"), Toast.LENGTH_SHORT).show();
            }
            return true;
        });
        playing = vv;
        VoicePlayer.get().stop();
    }

    private void stopVideo() {
        if (playing == null) return;
        try { playing.stopPlayback(); } catch (Exception ignored) { }
        playing.setMediaController(null);
        playing = null;
        RecyclerView rv = (RecyclerView) pager.getChildAt(0);
        if (rv == null || pager.getAdapter() == null) return;
        for (int i = 0; i < rv.getChildCount(); i++) {
            int p = rv.getChildViewHolder(rv.getChildAt(i)).getBindingAdapterPosition();
            if (p >= 0 && items.get(p).video) pager.getAdapter().notifyItemChanged(p);
        }
    }

    // Панелі

    private void toggleChrome() { setChrome(!chrome); }

    private void setChrome(boolean on) {
        if (chrome == on || closing) return;
        chrome = on;
        top.animate().cancel();
        bottom.animate().cancel();
        if (on) { top.setVisibility(View.VISIBLE); bottom.setVisibility(View.VISIBLE); }
        top.animate().alpha(on ? 1f : 0f).translationY(on ? 0f : -dp(16)).setDuration(Motion.NORMAL).setInterpolator(OPEN)
                .withEndAction(() -> { if (!chrome) top.setVisibility(View.INVISIBLE); }).start();
        bottom.animate().alpha(on ? 1f : 0f).translationY(on ? 0f : dp(24)).setDuration(Motion.NORMAL).setInterpolator(OPEN)
                .withEndAction(() -> { if (!chrome) bottom.setVisibility(View.INVISIBLE); }).start();
    }

    // Відкриття / закриття

    private void enter() {
        RectF s = rectOf(from);
        Drawable dr = fromDrawable;
        if (s != null && dr != null) {
            float iw = dr.getIntrinsicWidth(), ih = dr.getIntrinsicHeight();
            morph = newMorph(dr);
            morph.img0.set(crop(s, iw, ih));
            morph.clip0.set(s);
            morph.r0 = dp(20);
            RectF e = fit(iw, ih);
            morph.img1.set(e);
            morph.clip1.set(e);
            morph.r1 = 0;
            from.setAlpha(0f);
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(320);
            va.setInterpolator(OPEN);
            va.addUpdateListener(an -> {
                float t = (float) an.getAnimatedValue();
                morph.t = t;
                morph.invalidate();
                backdrop.setAlpha(Math.min(1f, t * 1.4f));
            });
            va.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator an) {
                    pager.setAlpha(1f);
                    // сторінка вже намалювала те саме фото — прибираємо «морф» наступного кадру
                    root.postOnAnimation(() -> { if (morph != null) { root.removeView(morph); morph = null; } });
                    afterOpen();
                }
            });
            va.start();
        } else {
            pager.setScaleX(0.94f);
            pager.setScaleY(0.94f);
            pager.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Motion.SLOW).setInterpolator(OPEN).start();
            backdrop.animate().alpha(1f).setDuration(Motion.SLOW).start();
            afterOpen();
        }
        top.animate().alpha(1f).translationY(0f).setStartDelay(120).setDuration(Motion.SLOW).setInterpolator(OPEN).start();
        bottom.animate().alpha(1f).translationY(0f).setStartDelay(160).setDuration(Motion.SLOW).setInterpolator(OPEN).start();
    }

    private void afterOpen() {
        opened = true;
        if (Build.VERSION.SDK_INT >= 31) ambient.animate().alpha(0.5f).setDuration(Motion.SLOW).start();
    }

    /** Де зараз фото на екрані (з урахуванням зуму й жесту «потягнути»). */
    private RectF currentRect(Item it) {
        RecyclerView rv = (RecyclerView) pager.getChildAt(0);
        RecyclerView.ViewHolder h = rv != null ? rv.findViewHolderForAdapterPosition(pager.getCurrentItem()) : null;
        if (h == null) return null;
        View v = ((ViewGroup) h.itemView).getChildAt(0);
        RectF r;
        if (v instanceof PhotoView) {
            r = ((PhotoView) v).getDisplayRect();
            if (r == null) return null;
            r = new RectF(r);
        } else if (v instanceof ImageView && ((ImageView) v).getDrawable() != null) {
            Drawable dr = ((ImageView) v).getDrawable();
            if (dr.getIntrinsicWidth() <= 0) return null;
            r = fit(dr.getIntrinsicWidth(), dr.getIntrinsicHeight());
        } else return null;
        // перетворення пейджера (жест «потягнути»: зсув і зменшення навколо центру)
        float px = pager.getWidth() / 2f, py = pager.getHeight() / 2f, sx = pager.getScaleX(), sy = pager.getScaleY();
        float tx = pager.getTranslationX(), ty = pager.getTranslationY();
        return new RectF(px + (r.left - px) * sx + tx, py + (r.top - py) * sy + ty, px + (r.right - px) * sx + tx, py + (r.bottom - py) * sy + ty);
    }

    private Drawable currentDrawable() {
        RecyclerView rv = (RecyclerView) pager.getChildAt(0);
        RecyclerView.ViewHolder h = rv != null ? rv.findViewHolderForAdapterPosition(pager.getCurrentItem()) : null;
        if (h == null) return null;
        View v = ((ViewGroup) h.itemView).getChildAt(0);
        Drawable dr = v instanceof ImageView ? ((ImageView) v).getDrawable() : null;
        if (dr == null || dr.getConstantState() == null) return null;
        return dr.getConstantState().newDrawable().mutate();
    }

    /** dir: 0 — назад у мініатюру (якщо видно) або м'яко згаснути; ±1 — відлетіти вгору/вниз після жесту. */
    private void close(int dir) {
        if (current == this) current = null;
        if (closing) return;
        closing = true;
        if (back != null) back.remove();
        Item it = current();
        View target = it != null && it.message != null ? host.thumbOf(it.message) : null;
        if (target == null && pager.getCurrentItem() == startIndex) target = from;
        RectF to = rectOf(target);
        RectF fromRect = to != null ? currentRect(it) : null;
        Drawable dr = to != null && fromRect != null ? currentDrawable() : null;
        stopVideo();

        top.animate().cancel();
        bottom.animate().cancel();
        top.animate().alpha(0f).translationY(-dp(16)).setStartDelay(0).setDuration(Motion.FAST).start();
        bottom.animate().alpha(0f).translationY(dp(24)).setStartDelay(0).setDuration(Motion.FAST).start();
        ambient.animate().cancel();
        ambient.animate().alpha(0f).setDuration(Motion.NORMAL).start();
        final View thumb = target;
        Runnable done = () -> {
            if (thumb != null) thumb.setAlpha(1f);
            if (from != null) from.setAlpha(1f);
            ViewGroup p = (ViewGroup) root.getParent();
            if (p != null) p.removeView(root);
            restoreBars();
            host.onClosed();
        };

        if (dr != null) {
            float iw = dr.getIntrinsicWidth(), ih = dr.getIntrinsicHeight();
            Morph m = newMorph(dr);
            m.img0.set(fromRect);
            RectF screen = new RectF(0, 0, root.getWidth(), root.getHeight());
            RectF c0 = new RectF(fromRect);
            if (!c0.intersect(screen)) c0.set(fromRect);
            m.clip0.set(c0);
            m.r0 = 0;
            m.img1.set(crop(to, iw, ih));
            m.clip1.set(to);
            m.r1 = dp(20);
            if (from != null && from != thumb) from.setAlpha(1f);
            thumb.setAlpha(0f);
            pager.setAlpha(0f);
            float bd = backdrop.getAlpha();
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(300);
            va.setInterpolator(SHUT);
            va.addUpdateListener(an -> {
                float t = (float) an.getAnimatedValue();
                m.t = t;
                m.invalidate();
                backdrop.setAlpha(bd * (1f - Math.min(1f, t * 1.3f)));
            });
            va.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator an) {
                    thumb.setAlpha(1f);
                    // мініатюра вже на місці — «морф» прибираємо наступного кадру, щоб не блимнуло
                    root.postOnAnimation(done);
                }
            });
            va.start();
            return;
        }
        backdrop.animate().alpha(0f).setDuration(Motion.NORMAL).start();
        float ty = dir == 0 ? pager.getTranslationY() + dp(48) : dir * root.getHeight();
        pager.animate().translationY(ty).alpha(dir == 0 ? 0f : 1f).scaleX(dir == 0 ? 0.92f : pager.getScaleX()).scaleY(dir == 0 ? 0.92f : pager.getScaleY())
                .setDuration(Motion.NORMAL).setInterpolator(SHUT).withEndAction(done).start();
    }

    private void restoreBars() {
        WindowInsetsControllerCompat ic = ViewCompat.getWindowInsetsController(a.getWindow().getDecorView());
        if (ic != null && lightBars != null) {
            ic.setAppearanceLightStatusBars(lightBars);
            ic.setAppearanceLightNavigationBars(lightBars);
        }
    }

    // Дії

    private void save() {
        Item it = current();
        if (it == null || it.url == null) return;
        try {
            DownloadManager dm = (DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE);
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(it.url));
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            String name = "LinkUp_" + System.currentTimeMillis() + (it.video ? ".mp4" : ".jpg");
            req.setDestinationInExternalPublicDir(it.video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES, name);
            dm.enqueue(req);
            Toast.makeText(a, it.video ? L.t("Зберігаємо відео в галерею…") : L.t("Зберігаємо фото в галерею…"), Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(a, L.t("Не вдалося зберегти"), Toast.LENGTH_SHORT).show();
        }
    }

    private void share() {
        Item it = current();
        if (it == null || it.url == null) return;
        if (it.video) {
            Intent s = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, it.url);
            a.startActivity(Intent.createChooser(s, L.t("Поділитися")));
            return;
        }
        Context app = a.getApplicationContext();
        new Thread(() -> {
            try {
                File src = Glide.with(app).asFile().load(it.url).submit().get();
                File dir = new File(app.getCacheDir(), "camera");
                if (!dir.exists()) dir.mkdirs();
                File out = new File(dir, "share_" + System.currentTimeMillis() + ".jpg");
                try (InputStream in = new FileInputStream(src); OutputStream os = new FileOutputStream(out)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                }
                Uri uri = FileProvider.getUriForFile(app, app.getPackageName() + ".fileprovider", out);
                a.runOnUiThread(() -> {
                    Intent s = new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    a.startActivity(Intent.createChooser(s, L.t("Поділитися")));
                });
            } catch (Exception e) {
                a.runOnUiThread(() -> Toast.makeText(a, L.t("Не вдалося поділитися"), Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    // Жест «потягнути — закрити»

    private final class DragLayout extends FrameLayout {
        private final int slop = ViewConfiguration.get(a).getScaledTouchSlop();
        private float downX, downY;
        private boolean dragging, decided, overChrome;
        private VelocityTracker vt;

        DragLayout(Context c) { super(c); }

        private boolean zoomed() {
            RecyclerView rv = (RecyclerView) pager.getChildAt(0);
            if (rv == null) return false;
            RecyclerView.ViewHolder h = rv.findViewHolderForAdapterPosition(pager.getCurrentItem());
            if (h == null) return false;
            View v = ((ViewGroup) h.itemView).getChildAt(0);
            return v instanceof PhotoView && ((PhotoView) v).getScale() > 1.02f;
        }

        private boolean inside(View v, float x, float y) {
            if (v == null || v.getVisibility() != View.VISIBLE || v.getAlpha() < 0.1f) return false;
            return y >= v.getTop() + v.getTranslationY() && y <= v.getBottom() + v.getTranslationY();
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent e) {
            if (closing || !opened) return true;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    dragging = false;
                    decided = false;
                    // жести на панелях (стрічка мініатюр гортається вбік) — не «потягнути, щоб закрити»
                    overChrome = inside(top, e.getX(), e.getY()) || inside(bottom, e.getX(), e.getY());
                    if (vt != null) vt.recycle();
                    vt = VelocityTracker.obtain();
                    vt.addMovement(e);
                    break;
                case MotionEvent.ACTION_MOVE: {
                    if (vt != null) vt.addMovement(e);
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (!decided && (Math.abs(dx) > slop || Math.abs(dy) > slop)) {
                        decided = true;
                        dragging = !overChrome && Math.abs(dy) > Math.abs(dx) * 1.3f && e.getPointerCount() == 1 && !zoomed();
                        if (dragging) {
                            MotionEvent c = MotionEvent.obtain(e);
                            c.setAction(MotionEvent.ACTION_CANCEL);
                            super.dispatchTouchEvent(c);
                            c.recycle();
                            downY = e.getRawY() - Math.signum(dy) * slop;
                        }
                    }
                    if (dragging) {
                        float y = e.getRawY() - downY;
                        float k = Math.min(1f, Math.abs(y) / (getHeight() * 0.5f));
                        pager.setTranslationY(y);
                        pager.setTranslationX(dx * 0.35f);
                        pager.setScaleX(1f - 0.12f * k);
                        pager.setScaleY(1f - 0.12f * k);
                        backdrop.setAlpha(1f - k * 0.9f);
                        ambient.setAlpha(0.5f * (1f - k));
                        if (chrome) {
                            top.setAlpha(1f - Math.min(1f, k * 3f));
                            bottom.setAlpha(1f - Math.min(1f, k * 3f));
                        }
                        return true;
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (dragging) {
                        dragging = false;
                        float dy = e.getRawY() - downY, v = 0;
                        if (vt != null) { vt.addMovement(e); vt.computeCurrentVelocity(1000); v = vt.getYVelocity(); }
                        if (Math.abs(dy) > getHeight() * 0.14f || Math.abs(v) > 900 * d) {
                            close(0); // фото «летить» назад у бульбашку (або плавно згасає)
                        } else {
                            pager.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(Motion.SLOW).setInterpolator(Motion.POP).start();
                            backdrop.animate().alpha(1f).setDuration(Motion.NORMAL).start();
                            if (Build.VERSION.SDK_INT >= 31) ambient.animate().alpha(0.5f).setDuration(Motion.NORMAL).start();
                            if (chrome) { top.animate().alpha(1f).start(); bottom.animate().alpha(1f).start(); }
                        }
                        return true;
                    }
                    break;
            }
            return super.dispatchTouchEvent(e);
        }
    }
}
