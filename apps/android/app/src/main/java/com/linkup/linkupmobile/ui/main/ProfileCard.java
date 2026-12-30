package com.linkup.linkupmobile.ui.main;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.core.view.OneShotPreDrawListener;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.ProfileStyle;
import com.linkup.linkupmobile.data.repository.SettingsRepository;
import com.linkup.linkupmobile.ui.custom.BannerEffectView;
import com.linkup.linkupmobile.ui.custom.ProfileDecor;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.Perf;

import java.util.ArrayList;
import java.util.List;

/**
 * Мій профіль із шапки головного — «бенто»: з аватарки по черзі вилітають пастельні плитки
 * (фото, ім'я, тег, "про себе", дії) і складаються в профіль у стилі головного екрана.
 * Закривається тапом поза плитками, "Назад" або змахом вниз — плитки повертаються в аватарку.
 */
public final class ProfileCard {

    public interface Host {
        /** Налаштування (зі спільною анімацією аватарки). */
        void openSettings(View sharedAvatar);
        /** Налаштування одразу на сторінці: "edit" — профіль, "style" — оформлення. */
        void openSettingsPage(String page);
    }

    private static final Interpolator SPRING = Motion.POP;
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    private final Activity a;
    private final View from;
    private final Host host;
    private final float d;
    private FrameLayout root;
    private LinearLayout grid;
    private View dim;
    private final List<View> tiles = new ArrayList<>();
    private boolean closing;
    private OnBackPressedCallback back;

    private ImageView photo, bannerImg;
    private BannerEffectView bannerFx;
    private View photoFrame;
    private View bannerEmpty;
    private TextView photoLetter, nameView, statusView, tagView, tagSub, aboutView;

    public static ProfileCard show(Activity a, View fromAvatar, Host host) {
        ProfileCard p = new ProfileCard(a, fromAvatar, host);
        p.open();
        return p;
    }

    private ProfileCard(Activity a, View from, Host host) {
        this.a = a;
        this.from = from;
        this.host = host;
        this.d = a.getResources().getDisplayMetrics().density;
    }

    private int dp(float v) { return Math.round(v * d); }

    private int col(int res) { return a.getColor(res); }

    // Побудова

    private void open() {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        root = new DragRoot(a);
        root.setClipChildren(false); // плитки летять з аватарки вище сітки — без рівного зрізу
        root.setClickable(true);
        dim = new View(a);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        dim.setOnClickListener(v -> close(null));
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        Glass.backdrop(dim, 0.32f); // під шторкою — розмитий екран

        int W = decor.getWidth() > 0 ? decor.getWidth() : a.getResources().getDisplayMetrics().widthPixels;
        int gw = Math.min(W - dp(24), dp(440));
        int gap = dp(8);
        int half = (gw - gap) / 2;

        grid = new LinearLayout(a);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setClipChildren(false);
        int[] fl = new int[2];
        from.getLocationInWindow(fl);
        int H = decor.getHeight() > 0 ? decor.getHeight() : a.getResources().getDisplayMetrics().heightPixels;
        boolean below = fl[1] + from.getHeight() / 2 < H / 2; // кнопка вгорі — картка під нею; внизу (вкладка «Профіль») — над нею
        FrameLayout.LayoutParams gl = new FrameLayout.LayoutParams(gw, -2,
                (below ? Gravity.TOP : Gravity.BOTTOM) | Gravity.CENTER_HORIZONTAL);
        if (below) gl.topMargin = fl[1] + from.getHeight() + dp(12);
        else gl.bottomMargin = H - fl[1] + dp(12);
        root.addView(grid, gl);

        // ── Ряд 0: банер на всю ширину (порожній — пастельний з підказкою) ──
        FrameLayout bt = tile(R.color.lu_tile_sky);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{col(R.color.lu_tile_sky), col(R.color.lu_tile_lilac)});
        bg.setCornerRadius(dp(22));
        bt.setBackground(bg);
        bannerImg = new ImageView(a);
        bannerImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bt.addView(bannerImg, new FrameLayout.LayoutParams(-1, -1));
        bannerFx = new BannerEffectView(a); // ефект з оформлення (зірки, сніг…)
        bannerFx.setVisibility(View.GONE);
        bt.addView(bannerFx, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout be = new LinearLayout(a);
        be.setGravity(Gravity.CENTER);
        ImageView bi = new ImageView(a);
        bi.setImageResource(R.drawable.lu_ic_gallery);
        bi.setColorFilter(col(R.color.lu_tile_sky_ink));
        be.addView(bi, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView bl = text(L.t("Додати банер"), 13.5f, R.color.lu_tile_sky_ink, LuFont.bold());
        bl.setPadding(dp(8), 0, 0, 0);
        be.addView(bl);
        be.setVisibility(View.GONE);
        bt.addView(be, new FrameLayout.LayoutParams(-1, -1));
        bannerEmpty = be;
        bt.setOnClickListener(v -> close(() -> host.openSettingsPage("edit")));
        LinearLayout.LayoutParams btl = new LinearLayout.LayoutParams(-1, Math.round(gw * 0.34f));
        btl.bottomMargin = gap;
        grid.addView(bt, btl);

        // ── Ряд 1: фото (квадрат) | ім'я + тег ──
        LinearLayout r1 = new LinearLayout(a);
        r1.setClipChildren(false);
        grid.addView(r1, new LinearLayout.LayoutParams(-1, half));

        FrameLayout ph = tile(R.color.lu_tile_lilac);
        photo = new ImageView(a);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ph.addView(photo, new FrameLayout.LayoutParams(-1, -1));
        photoLetter = text("", 44, R.color.lu_tile_lilac_ink, LuFont.extrabold());
        photoLetter.setGravity(Gravity.CENTER);
        photoLetter.setVisibility(View.GONE);
        ph.addView(photoLetter, new FrameLayout.LayoutParams(-1, -1));
        photoFrame = new View(a); // рамка з оформлення профілю
        ph.addView(photoFrame, new FrameLayout.LayoutParams(-1, -1));
        r1.addView(ph, new LinearLayout.LayoutParams(half, half));
        ph.setOnClickListener(v -> close(() -> host.openSettingsPage("edit")));

        LinearLayout right = new LinearLayout(a);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setClipChildren(false);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, -1, 1f);
        rl.setMarginStart(gap);
        r1.addView(right, rl);

        FrameLayout nameTile = tile(R.color.lu_tile_lilac);
        LinearLayout nt = column(nameTile, Gravity.BOTTOM);
        nameView = text("", 19, R.color.lu_tile_lilac_ink, LuFont.extrabold());
        nameView.setMaxLines(2);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        nt.addView(nameView);
        statusView = text(L.t("у мережі"), 12.5f, R.color.lu_tile_lilac_sub, LuFont.semibold());
        nt.addView(statusView);
        right.addView(nameTile, new LinearLayout.LayoutParams(-1, 0, 1.25f));

        FrameLayout tagTile = tile(R.color.lu_tile_peach);
        LinearLayout tt = column(tagTile, Gravity.CENTER_VERTICAL);
        tagView = text("", 15.5f, R.color.lu_tile_peach_ink, LuFont.extrabold());
        tagView.setSingleLine(true);
        tagView.setEllipsize(TextUtils.TruncateAt.END);
        tt.addView(tagView);
        tagSub = text(L.t("Тег"), 11.5f, R.color.lu_tile_peach_sub, LuFont.semibold());
        tt.addView(tagSub);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, 0, 1f);
        tl.topMargin = gap;
        right.addView(tagTile, tl);

        // ── Ряд 2: про себе ──
        FrameLayout aboutTile = tile(R.color.lu_tile_mint);
        LinearLayout at = column(aboutTile, Gravity.CENTER_VERTICAL);
        aboutView = text("", 14.5f, R.color.lu_tile_mint_ink, LuFont.semibold());
        aboutView.setMaxLines(4);
        aboutView.setEllipsize(TextUtils.TruncateAt.END);
        at.addView(aboutView);
        at.addView(text(L.t("Про себе"), 11.5f, R.color.lu_tile_mint_sub, LuFont.semibold()));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2);
        al.topMargin = gap;
        aboutTile.setMinimumHeight(dp(64));
        grid.addView(aboutTile, al);
        aboutTile.setOnClickListener(v -> close(() -> host.openSettingsPage("edit")));

        // ── Ряд 3: дії ──
        LinearLayout r3 = new LinearLayout(a);
        r3.setClipChildren(false);
        LinearLayout.LayoutParams r3l = new LinearLayout.LayoutParams(-1, dp(54));
        r3l.topMargin = gap;
        grid.addView(r3, r3l);
        r3.addView(action(R.color.lu_card, R.drawable.lu_ic_edit, L.t("Редагувати"), 0,
                () -> close(() -> host.openSettingsPage("edit"))), new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, -1, 1f);
        sl.setMarginStart(gap);
        r3.addView(action(R.color.lu_tile_sky, R.drawable.lu_ic_palette, L.t("Оформлення"), R.color.lu_tile_sky_ink,
                () -> close(() -> host.openSettingsPage("style"))), sl);
        // Налаштування — одне місце: шестерня в шапці головного екрана (тут окремої кнопки більше немає)

        decor.addView(root, new FrameLayout.LayoutParams(-1, -1));
        if (a instanceof ComponentActivity) {
            back = new OnBackPressedCallback(true) {
                @Override public void handleOnBackPressed() { close(null); }
            };
            ((ComponentActivity) a).getOnBackPressedDispatcher().addCallback(back);
        }

        bind(null);
        SettingsRepository.cachedProfile("me", r -> {
            JsonObject u = EdgeClient.obj(r, "user");
            if (u != null && root != null && !closing) bind(u);
        }, err -> { });

        for (View t : tiles) t.setAlpha(0f);
        OneShotPreDrawListener.add(grid, this::animateIn);
        dim.animate().alpha(0.32f).setDuration(Motion.NORMAL).start();
    }

    /** Пастельна плитка з заокругленими кутами (вміст обрізається по формі). */
    private FrameLayout tile(int colorRes) {
        FrameLayout f = new FrameLayout(a);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(22));
        g.setColor(col(colorRes));
        f.setBackground(g);
        f.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(22)); }
        });
        f.setClipToOutline(true);
        f.setClickable(true);
        press(f);
        tiles.add(f);
        return f;
    }

    private LinearLayout column(FrameLayout tile, int gravity) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(gravity);
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        tile.addView(c, new FrameLayout.LayoutParams(-1, -1));
        return c;
    }

    private TextView text(String s, float size, int colorRes, Typeface tf) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(col(colorRes));
        t.setTypeface(tf);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(2), 1f);
        return t;
    }

    private View action(int bgRes, int icon, String label, int inkRes, Runnable click) {
        FrameLayout t = tile(bgRes);
        int ink = inkRes != 0 ? col(inkRes) : LuTheme.accent(a);
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER);
        ImageView ic = new ImageView(a);
        ic.setImageResource(icon);
        ic.setColorFilter(ink);
        row.addView(ic, new LinearLayout.LayoutParams(dp(19), dp(19)));
        if (label != null) {
            TextView tv = new TextView(a);
            tv.setText(label);
            tv.setTextSize(13.5f);
            tv.setTypeface(LuFont.bold());
            tv.setTextColor(ink);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
            ll.setMarginStart(dp(7));
            row.addView(tv, ll);
        }
        t.addView(row, new FrameLayout.LayoutParams(-1, -1));
        t.setOnClickListener(v -> click.run());
        return t;
    }

    /** Плитка трохи "провалюється" під пальцем. */
    private void press(View v) {
        v.setOnTouchListener((view, e) -> {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start();
            else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL)
                view.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(SPRING).start();
            return false;
        });
    }

    // Дані

    private void bind(JsonObject me) {
        String first = me != null ? EdgeClient.str(me, "firstName") : null;
        String last = me != null ? EdgeClient.str(me, "lastName") : null;
        String name = ((first != null ? first : "") + " " + (last != null ? last : "")).trim();
        if (name.isEmpty()) {
            TextView header = a.findViewById(R.id.textUserName);
            name = header != null ? header.getText().toString().trim() : "";
        }
        ProfileStyle st = me != null ? ProfileStyle.from(me.get("profile_style")) : null;
        ProfileDecor.decorateName(nameView, name.isEmpty() ? L.t("Завантаження…") : name, st, false,
                LuFont.extrabold(), col(R.color.lu_tile_lilac_ink));

        String tag = me != null ? EdgeClient.str(me, "link_tag") : null;
        View tagTile = (View) tagView.getParent().getParent();
        if (tag != null && !tag.isEmpty()) {
            tagView.setText("~" + tag);
            tagSub.setText(L.t("Тег · натисніть, щоб скопіювати"));
            tagTile.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("LinkUp", "~" + tag));
                Toast.makeText(a, L.t("Тег скопійовано"), Toast.LENGTH_SHORT).show();
            });
        } else {
            tagView.setText(me == null ? "…" : L.t("Додати тег"));
            tagSub.setText(L.t("Тег"));
            tagTile.setOnClickListener(v -> close(() -> host.openSettingsPage("edit")));
        }

        String about = me != null ? EdgeClient.str(me, "aboutMe") : null;
        aboutView.setText(about != null && !about.trim().isEmpty() ? about.trim()
                : (me == null ? "…" : L.t("Розкажіть про себе — натисніть, щоб додати")));

        // Оформлення профілю — як на картці в налаштуваннях: кольори, ефект банера, рамка фото
        int[] pal = ProfileDecor.palette(st, me != null ? EdgeClient.str(me, "aura_color") : null);
        boolean styled = st != null && !st.isEmpty();
        String banner = me != null ? EdgeClient.str(me, "banner_url") : null;
        if (banner != null && !banner.isEmpty()) {
            bannerEmpty.setVisibility(View.GONE);
            Glide.with(a).load(banner).centerCrop().into(bannerImg);
        } else if (styled) {
            Glide.with(a).clear(bannerImg);
            bannerImg.setImageDrawable(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{pal[0], pal[1]}));
            bannerEmpty.setVisibility(View.GONE);
        } else {
            Glide.with(a).clear(bannerImg);
            bannerImg.setImageDrawable(null);
            bannerEmpty.setVisibility(me != null ? View.VISIBLE : View.GONE);
        }
        bannerFx.setEffect(st != null ? st.effect() : "none", pal[0], pal[1]);
        photoFrame.setBackground(st != null ? ProfileDecor.frameBorder(st.frame(), pal[0], pal[1], dp(22), dp(4)) : null);

        String url = me != null ? EdgeClient.str(me, "avatar_url") : null;
        if (url != null && !url.isEmpty()) {
            // літера видна, поки фото вантажиться або якщо воно не завантажиться
            photoLetter.setText(name.isEmpty() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase());
            photoLetter.setVisibility(View.VISIBLE);
            Glide.with(a).load(Img.avatarLarge(url)).transform(AvatarCrop.square())
                    .listener(new RequestListener<Drawable>() {
                        @Override public boolean onLoadFailed(GlideException e, Object m,
                                @NonNull Target<Drawable> t, boolean f) { return false; }
                        @Override public boolean onResourceReady(@NonNull Drawable r, @NonNull Object m,
                                Target<Drawable> t,
                                @NonNull DataSource s, boolean f) {
                            photoLetter.setVisibility(View.GONE);
                            return false;
                        }
                    }).into(photo);
        } else if (me == null && from instanceof ImageView && ((ImageView) from).getDrawable() != null) {
            Drawable.ConstantState cs = ((ImageView) from).getDrawable().getConstantState();
            if (cs != null) photo.setImageDrawable(cs.newDrawable(a.getResources()).mutate());
        } else {
            Glide.with(a).clear(photo);
            photo.setImageDrawable(null);
            photoLetter.setText(name.isEmpty() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase());
            photoLetter.setVisibility(View.VISIBLE);
        }
    }

    // Анімації

    /** Зсув плитки так, щоб її центр опинився в центрі аватарки. */
    private float[] toAvatar(View t) {
        int[] tl = new int[2], fl = new int[2];
        t.getLocationInWindow(tl);
        from.getLocationInWindow(fl);
        float dx = fl[0] + from.getWidth() / 2f - (tl[0] - t.getTranslationX() + t.getWidth() / 2f);
        float dy = fl[1] + from.getHeight() / 2f - (tl[1] - t.getTranslationY() + t.getHeight() / 2f);
        return new float[]{dx, dy};
    }

    private void animateIn() {
        boolean low = Perf.isLowEnd(a);
        for (int i = 0; i < tiles.size(); i++) {
            View t = tiles.get(i);
            float[] o = toAvatar(t);
            t.setTranslationX(o[0]);
            t.setTranslationY(o[1]);
            t.setScaleX(0.25f);
            t.setScaleY(0.25f);
            t.setAlpha(0f);
            long delay = i * (low ? 35L : 55L);
            t.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setStartDelay(delay).setDuration(low ? 360 : 480).setInterpolator(SPRING).start();
            t.animate().alpha(1f).setStartDelay(delay).setDuration(Motion.FAST).start();
        }
    }

    private void close(Runnable after) {
        if (closing || root == null) return;
        closing = true;
        if (back != null) back.remove();
        dim.animate().alpha(0f).setDuration(Motion.NORMAL).start();
        int n = tiles.size();
        long last = 0;
        for (int i = 0; i < n; i++) {
            View t = tiles.get(n - 1 - i);
            float[] o = toAvatar(t);
            long delay = i * 30L;
            t.animate().cancel();
            t.animate().translationX(o[0]).translationY(o[1]).scaleX(0.25f).scaleY(0.25f).alpha(0f)
                    .setStartDelay(delay).setDuration(Motion.NORMAL).setInterpolator(EASE).start();
            last = delay + 260;
        }
        root.postDelayed(() -> {
            ViewGroup p = root != null ? (ViewGroup) root.getParent() : null;
            if (p != null) p.removeView(root);
            root = null;
            if (after != null) after.run();
        }, last + 20);
    }

    /** Змах вниз по плитках — закрити. */
    private final class DragRoot extends FrameLayout {
        private float downY, downX;
        private boolean dragging;
        private VelocityTracker vel;
        private final int slop;

        DragRoot(Context c) {
            super(c);
            slop = ViewConfiguration.get(c).getScaledTouchSlop();
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            if (closing) return true;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getX();
                    downY = e.getY();
                    dragging = false;
                    if (vel != null) vel.recycle();
                    vel = VelocityTracker.obtain();
                    vel.addMovement(e);
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (vel != null) vel.addMovement(e);
                    float dy = e.getY() - downY;
                    if (Math.abs(dy) > slop * 1.5f && Math.abs(dy) > Math.abs(e.getX() - downX) * 1.2f) {
                        dragging = true;
                        for (View t : tiles) t.animate().scaleX(1f).scaleY(1f).setDuration(80).start();
                        return true;
                    }
                    return false;
                default:
                    return false;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (!dragging) return super.onTouchEvent(e);
            if (vel != null) vel.addMovement(e);
            float dy = e.getY() - downY;
            float ty = dy > 0 ? dy : dy * 0.3f;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_MOVE:
                    grid.setTranslationY(ty);
                    dim.setAlpha(0.32f * (1f - Math.min(1f, Math.abs(ty) / dp(320))));
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    float vy = 0f;
                    if (vel != null) { vel.computeCurrentVelocity(1000); vy = vel.getYVelocity(); vel.recycle(); vel = null; }
                    if (ty > dp(90) || vy > 1100 * d) close(null);
                    else {
                        grid.animate().translationY(0f).setDuration(Motion.SLOW).setInterpolator(SPRING).start();
                        dim.animate().alpha(0.32f).setDuration(Motion.NORMAL).start();
                    }
                    return true;
            }
            return true;
        }
    }
}
