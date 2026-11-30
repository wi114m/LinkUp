package com.linkup.linkupmobile.ui.chat;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import com.bumptech.glide.Glide;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.MediaInfo;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.Perf;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Спільні вкладення чату в профілі людини чи групи — вкладки "Медіа", "Аудіо", "Файли" (пастельний бенто).
 * Активну вкладку позначає кольорова "шайба", що перетікає між вкладками й змінює колір;
 * вміст відʼїжджає вбік у напрямку перемикання, а картка плавно змінює висоту. Вкладки гортаються й змахом.
 * Спершу показує вже завантажене в чаті, потім підтягує всю історію.
 * onlySender != null — лише те, що надіслала ця людина (профіль учасника групи).
 */
public final class SharedMedia {

    public interface Opener {
        void photo(String url, View from);
        void video(String url);
        void file(String url, String name);
    }

    private static final int TAB_MEDIA = 0, TAB_AUDIO = 1, TAB_FILES = 2;
    private static final int PAGE = 45;
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final Interpolator GLIDE = com.linkup.linkupmobile.utils.Motion.POP;

    private static final class Item {
        final Message m;
        final MediaInfo mi;
        Item(Message m, MediaInfo mi) { this.m = m; this.mi = mi; }
    }

    private final Activity a;
    private final String chatId, onlySender;
    private final int width;
    private final Opener op;
    private final float d;
    private final boolean low;
    private final List<Item> media = new ArrayList<>(), audio = new ArrayList<>(), files = new ArrayList<>();
    private final LinearLayout root;
    private final FrameLayout bar;
    private final View puck;
    private final LinearLayout tabRow;
    private final SwipeStage stage;
    private View current;
    private int tab = TAB_MEDIA, shown = PAGE;
    private boolean full, tabChosen;
    private ValueAnimator puckAnim, heightAnim;
    private VoicePlayer.Listener listener;
    private final List<Object[]> playButtons = new ArrayList<>(); // {id, ImageView}

    /** width — ширина картки (для сітки 3×). */
    public static View build(Activity a, String chatId, String onlySender, List<Message> initial, int width, Opener op) {
        return new SharedMedia(a, chatId, onlySender, initial, width, op).root;
    }

    private SharedMedia(Activity a, String chatId, String onlySender, List<Message> initial, int width, Opener op) {
        this.a = a;
        this.chatId = chatId;
        this.onlySender = onlySender;
        this.width = width;
        this.op = op;
        this.d = a.getResources().getDisplayMetrics().density;
        this.low = false; // перемикання легке (кілька view) — анімуємо завжди, навіть на слабких телефонах

        root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(10), dp(10), dp(10), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(26));
        g.setColor(a.getColor(R.color.lu_card));
        g.setStroke(Math.max(1, dp(1)), a.getColor(R.color.lu_card_edge));
        root.setBackground(g);

        // Перемикач: доріжка + шайба + підписи
        bar = new FrameLayout(a);
        GradientDrawable tb = new GradientDrawable();
        tb.setCornerRadius(dp(20));
        tb.setColor(a.getColor(R.color.lu_bg_solid));
        bar.setBackground(tb);
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));
        puck = new View(a);
        GradientDrawable pb = new GradientDrawable();
        pb.setCornerRadius(dp(16));
        pb.setColor(tone(TAB_MEDIA)[0]);
        puck.setBackground(pb);
        bar.addView(puck, new FrameLayout.LayoutParams(0, -1));
        tabRow = new LinearLayout(a);
        bar.addView(tabRow, new FrameLayout.LayoutParams(-1, -1));
        root.addView(bar, new LinearLayout.LayoutParams(-1, dp(48)));

        stage = new SwipeStage(a);
        stage.setClipChildren(true);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = dp(12);
        root.addView(stage, sl);

        split(initial);
        pickDefaultTab();
        puckColor = tone(tab)[0];
        pb.setColor(puckColor);
        buildTabs();
        current = content(tab);
        stage.addView(current, new FrameLayout.LayoutParams(-1, -2));
        bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (r - l != or - ol) placePuck(tab, false); });

        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(@NonNull View v) { watchPlayer(); }
            @Override public void onViewDetachedFromWindow(@NonNull View v) {
                if (listener != null) VoicePlayer.get().removeListener(listener);
                listener = null;
            }
        });
        loadAll();
    }

    private int dp(float v) { return Math.round(v * d); }

    /** {фон шайби, чорнило} для вкладки. */
    private int[] tone(int t) {
        switch (t) {
            case TAB_AUDIO: return new int[]{a.getColor(R.color.lu_tile_mint), a.getColor(R.color.lu_tile_mint_ink)};
            case TAB_FILES: return new int[]{a.getColor(R.color.lu_tile_peach), a.getColor(R.color.lu_tile_peach_ink)};
            default: return new int[]{a.getColor(R.color.lu_tile_lilac), a.getColor(R.color.lu_tile_lilac_ink)};
        }
    }

    // ═════════════ Дані ═════════════

    private void split(List<Message> list) {
        media.clear();
        audio.clear();
        files.clear();
        if (list == null) return;
        for (int i = list.size() - 1; i >= 0; i--) { // найновіші першими
            Message m = list.get(i);
            if (m == null || m.getId() == null) continue;
            if (onlySender != null && !onlySender.equals(m.getSenderId())) continue;
            MediaInfo mi = MediaInfo.parse(m.getRaw() != null ? m.getRaw() : m.getContent());
            if (mi.url == null || !mi.url.startsWith("http")) {
                if (mi.type == MediaInfo.Type.TEXT && m.getImageUrl() != null && m.getImageUrl().startsWith("http")) {
                    media.add(new Item(m, MediaInfo.parse("IMAGE:" + m.getImageUrl())));
                }
                continue;
            }
            switch (mi.type) {
                case IMAGE: case VIDEO: media.add(new Item(m, mi)); break;
                case AUDIO: case VOICE: audio.add(new Item(m, mi)); break;
                case FILE: files.add(new Item(m, mi)); break;
                default: break;
            }
        }
    }

    private void pickDefaultTab() {
        if (tabChosen) return;
        if (media.isEmpty() && !audio.isEmpty()) tab = TAB_AUDIO;
        else if (media.isEmpty() && audio.isEmpty() && !files.isEmpty()) tab = TAB_FILES;
        else tab = TAB_MEDIA;
    }

    private List<Item> listOf(int t) { return t == TAB_MEDIA ? media : t == TAB_AUDIO ? audio : files; }

    private void loadAll() {
        if (chatId == null) return;
        new ChatRepository().getChatMessages(chatId, 0, new ChatRepository.LoadMessagesCallback() {
            @Override public void onSuccess(List<Message> messages) {
                full = true;
                int before = tab;
                split(messages);
                pickDefaultTab();
                buildTabs();
                placePuck(tab, before != tab);
                swap(content(tab), 0);
            }
            @Override public void onError(String error) {
                full = true;
                swap(content(tab), 0);
            }
        });
    }

    // ═════════════ Перемикач ═════════════

    private void buildTabs() {
        tabRow.removeAllViews();
        tabView(TAB_MEDIA, R.drawable.lu_ic_gallery, L.t("Медіа"), media.size());
        tabView(TAB_AUDIO, R.drawable.lu_ic_music, L.t("Аудіо"), audio.size());
        tabView(TAB_FILES, R.drawable.lu_ic_file, L.t("Файли"), files.size());
        paintTabs();
    }

    private void tabView(int id, int icon, String label, int count) {
        LinearLayout t = new LinearLayout(a);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), 0, dp(8), 0);
        ImageView ic = new ImageView(a);
        ic.setImageResource(icon);
        t.addView(ic, new LinearLayout.LayoutParams(dp(17), dp(17)));
        TextView tv = new TextView(a);
        tv.setText(label);
        tv.setTextSize(13.5f);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(6));
        t.addView(tv, tl);
        if (count > 0) {
            TextView c = new TextView(a);
            c.setText(count > 999 ? "999+" : String.valueOf(count));
            c.setTextSize(11f);
            c.setTypeface(LuFont.bold());
            c.setPadding(dp(5), 0, dp(5), 0);
            c.setMinWidth(dp(18));
            c.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, dp(18));
            cl.setMarginStart(dp(5));
            t.addView(c, cl);
        }
        t.setOnClickListener(v -> switchTo(id));
        tabRow.addView(t, new LinearLayout.LayoutParams(0, -1, 1f));
    }

    /** Кольори підписів: активна — чорнилом її тону, решта — приглушені. */
    private void paintTabs() {
        for (int i = 0; i < tabRow.getChildCount(); i++) {
            LinearLayout t = (LinearLayout) tabRow.getChildAt(i);
            boolean on = i == tab;
            int ink = on ? tone(i)[1] : a.getColor(R.color.lu_text_secondary);
            ((ImageView) t.getChildAt(0)).setColorFilter(ink);
            TextView tv = (TextView) t.getChildAt(1);
            tv.setTextColor(ink);
            tv.setTypeface(on ? LuFont.extrabold() : LuFont.semibold());
            if (t.getChildCount() > 2) {
                TextView c = (TextView) t.getChildAt(2);
                c.setTextColor(on ? tone(i)[1] : a.getColor(R.color.lu_text_secondary));
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(dp(9));
                g.setColor(on ? ColorUtils.setAlphaComponent(Color.WHITE, 0xB3) : a.getColor(R.color.lu_k_0a));
                c.setBackground(g);
            }
        }
    }

    /** Шайба під активною вкладкою: перетікає (з легким розтягуванням) і змінює колір. */
    private void placePuck(int t, boolean animate) {
        int w = bar.getWidth() - bar.getPaddingLeft() - bar.getPaddingRight();
        if (w <= 0) return;
        int seg = w / 3;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) puck.getLayoutParams();
        if (lp.width != seg) { lp.width = seg; puck.setLayoutParams(lp); }
        float toX = seg * t;
        GradientDrawable g = (GradientDrawable) puck.getBackground();
        if (puckAnim != null) puckAnim.cancel();
        if (!animate || low) {
            puck.setTranslationX(toX);
            puck.setScaleX(1f);
            g.setColor(tone(t)[0]);
            puckColor = tone(t)[0];
            return;
        }
        float fromX = puck.getTranslationX();
        int fromC = puckColor, toC = tone(t)[0];
        ArgbEvaluator ev = new ArgbEvaluator();
        puckAnim = ValueAnimator.ofFloat(0f, 1f);
        puckAnim.setDuration(com.linkup.linkupmobile.utils.Motion.SLOW);
        puckAnim.setInterpolator(GLIDE);
        puckAnim.addUpdateListener(an -> {
            float f = (float) an.getAnimatedValue();
            puck.setTranslationX(fromX + (toX - fromX) * f);
            // посередині шляху шайба трохи видовжується — як крапля, що перетікає
            float stretch = 1f + 0.22f * (float) Math.sin(Math.min(1f, Math.max(0f, f)) * Math.PI);
            puck.setScaleX(stretch);
            int c = (int) ev.evaluate(Math.min(1f, Math.max(0f, f)), fromC, toC);
            g.setColor(c);
            puckColor = c;
        });
        puckAnim.start();
        puckColor = toC;
    }

    private int puckColor;

    private void switchTo(int t) {
        if (t == tab) return;
        int dir = t > tab ? 1 : -1;
        tab = t;
        tabChosen = true;
        shown = PAGE;
        paintTabs();
        placePuck(t, true);
        swap(content(t), dir);
    }

    // ═════════════ Перехід вмісту ═════════════

    /** dir: 1 — новий вміст заходить справа, −1 — зліва, 0 — лише перехресне згасання. Висота картки тече плавно. */
    private void swap(View next, int dir) {
        View old = current;
        current = next;
        if (old == null || low) {
            stage.removeAllViews();
            stage.addView(next, new FrameLayout.LayoutParams(-1, -2));
            return;
        }
        int w = stage.getWidth() > 0 ? stage.getWidth() : width - dp(20);
        int fromH = stage.getHeight();
        next.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int toH = next.getMeasuredHeight();
        stage.addView(next, new FrameLayout.LayoutParams(-1, -2));

        float shift = w * 0.35f;
        old.animate().cancel();
        old.animate().translationX(-dir * shift).alpha(0f).setDuration(dir == 0 ? 160 : 220).setInterpolator(EASE)
                .withEndAction(() -> stage.removeView(old)).start();
        next.setAlpha(0f);
        next.setTranslationX(dir * shift);
        next.animate().translationX(0f).alpha(1f).setStartDelay(dir == 0 ? 60 : 40).setDuration(dir == 0 ? 220 : 340)
                .setInterpolator(EASE).start();

        if (heightAnim != null) heightAnim.cancel();
        if (fromH <= 0 || fromH == toH) return;
        ViewGroup.LayoutParams lp = stage.getLayoutParams();
        heightAnim = ValueAnimator.ofInt(fromH, toH);
        heightAnim.setDuration(com.linkup.linkupmobile.utils.Motion.SLOW);
        heightAnim.setInterpolator(EASE);
        // висота — кроками по 2px (на око не видно, а перерахунків розмітки вдвічі менше)
        heightAnim.addUpdateListener(an -> {
            int hh = (int) an.getAnimatedValue();
            if (Math.abs(hh - lp.height) < 2 && hh != toH) return;
            lp.height = hh;
            stage.setLayoutParams(lp);
        });
        heightAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator an) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                stage.setLayoutParams(lp);
            }
        });
        heightAnim.start();
    }

    /** Змах вліво / вправо по вмісту — сусідня вкладка (вертикальну прокрутку не чіпає). */
    private final class SwipeStage extends FrameLayout {
        private float x0, y0;
        private boolean swiping;
        private final int slop;
        SwipeStage(Context c) { super(c); slop = ViewConfiguration.get(c).getScaledTouchSlop(); }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: x0 = e.getX(); y0 = e.getY(); swiping = false; return false;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getX() - x0, dy = e.getY() - y0;
                    if (Math.abs(dx) > slop * 2 && Math.abs(dx) > Math.abs(dy) * 1.6f) {
                        swiping = true;
                        getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    }
                    return false;
                default: return false;
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (!swiping) return super.onTouchEvent(e);
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                float dx = e.getX() - x0;
                if (Math.abs(dx) > dp(48)) {
                    int t = tab + (dx < 0 ? 1 : -1);
                    if (t >= TAB_MEDIA && t <= TAB_FILES) switchTo(t);
                }
                swiping = false;
            } else if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) swiping = false;
            return true;
        }
    }

    // ═════════════ Вміст вкладки ═════════════

    private View content(int t) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        if (t != TAB_AUDIO) playButtons.clear();
        List<Item> list = listOf(t);
        if (list.isEmpty()) { box.addView(empty(t)); return box; }
        int n = Math.min(shown, list.size());
        if (t == TAB_MEDIA) box.addView(grid(list, n));
        else {
            if (t == TAB_AUDIO) playButtons.clear();
            for (int i = 0; i < n; i++) box.addView(t == TAB_AUDIO ? audioRow(list.get(i), list) : fileRow(list.get(i)));
        }
        if (list.size() > n) {
            TextView more = new TextView(a);
            more.setText(L.t("Показати ще") + " (" + (list.size() - n) + ")");
            more.setTextSize(13.5f);
            more.setTypeface(LuFont.bold());
            more.setTextColor(tone(t)[1]);
            more.setGravity(Gravity.CENTER);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(16));
            g.setColor(tone(t)[0]);
            more.setBackground(g);
            more.setOnClickListener(v -> { shown += PAGE; swap(content(tab), 0); });
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, dp(42));
            ml.topMargin = dp(10);
            box.addView(more, ml);
        }
        refreshButtons();
        return box;
    }

    private View empty(int t) {
        LinearLayout e = new LinearLayout(a);
        e.setOrientation(LinearLayout.VERTICAL);
        e.setGravity(Gravity.CENTER);
        e.setPadding(dp(16), dp(22), dp(16), dp(24));
        ImageView ic = new ImageView(a);
        ic.setImageResource(t == TAB_MEDIA ? R.drawable.lu_ic_gallery : t == TAB_AUDIO ? R.drawable.lu_ic_music : R.drawable.lu_ic_file);
        ic.setColorFilter(tone(t)[1]);
        ic.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(20));
        g.setColor(tone(t)[0]);
        ic.setBackground(g);
        e.addView(ic, new LinearLayout.LayoutParams(dp(56), dp(56)));
        TextView tv = new TextView(a);
        String s;
        if (!full) s = L.t("Завантаження…");
        else if (t == TAB_MEDIA) s = L.t("Тут з'являться фото й відео з чату");
        else if (t == TAB_AUDIO) s = L.t("Тут з'являться голосові й аудіо з чату");
        else s = L.t("Тут з'являться файли з чату");
        tv.setText(s);
        tv.setTextSize(13.5f);
        tv.setTextColor(a.getColor(R.color.lu_text_secondary));
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = dp(12);
        e.addView(tv, tl);
        return e;
    }

    private View grid(List<Item> list, int n) {
        GridLayout grid = new GridLayout(a);
        grid.setColumnCount(3);
        int gap = dp(4);
        int cell = (width - dp(20) - gap * 2) / 3;
        for (int i = 0; i < n; i++) {
            Item it = list.get(i);
            boolean video = it.mi.type == MediaInfo.Type.VIDEO;
            FrameLayout f = new FrameLayout(a);
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackgroundColor(a.getColor(R.color.lu_tile_lilac));
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            String thumb = video ? MediaInfo.videoThumb(it.mi.url) : it.mi.url;
            Glide.with(a).load(com.linkup.linkupmobile.utils.Img.photo(thumb)).centerCrop().into(iv);
            if (video) {
                ImageView play = new ImageView(a);
                play.setImageResource(R.drawable.lu_ic_play);
                play.setColorFilter(a.getColor(R.color.lu_tile_lilac_ink));
                play.setPadding(dp(5), dp(5), dp(5), dp(5));
                GradientDrawable pb = new GradientDrawable();
                pb.setShape(GradientDrawable.OVAL);
                pb.setColor(0xE6FFFFFF);
                play.setBackground(pb);
                FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.START | Gravity.BOTTOM);
                pl.leftMargin = pl.bottomMargin = dp(6);
                f.addView(play, pl);
            }
            f.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(12)); }
            });
            f.setClipToOutline(true);
            f.setOnClickListener(v -> {
                v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(70)
                        .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start()).start();
                if (video) op.video(it.mi.url); else op.photo(it.mi.url, iv);
            });
            GridLayout.LayoutParams gp = new GridLayout.LayoutParams();
            gp.width = cell;
            gp.height = cell;
            gp.setMargins(i % 3 == 0 ? 0 : gap, i < 3 ? 0 : gap, 0, 0);
            grid.addView(f, gp);
        }
        return grid;
    }

    private View audioRow(Item it, List<Item> all) {
        boolean voice = it.mi.type == MediaInfo.Type.VOICE;
        LinearLayout r = row();
        FrameLayout bf = new FrameLayout(a);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(15));
        g.setColor(a.getColor(R.color.lu_tile_mint));
        bf.setBackground(g);
        ImageView btn = new ImageView(a);
        btn.setImageResource(R.drawable.lu_ic_play);
        btn.setColorFilter(a.getColor(R.color.lu_tile_mint_ink));
        bf.addView(btn, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        r.addView(bf, new LinearLayout.LayoutParams(dp(46), dp(46)));
        String title = voice ? who(it.m) : nz(it.mi.name, L.t("Аудіо"));
        String sub = (voice ? L.t("Голосове") : who(it.m)) + ", " + when(it.m);
        texts(r, title, sub);
        if (voice && it.mi.durationMs > 0) r.addView(meta(dur(it.mi.durationMs)));
        playButtons.add(new Object[]{it.m.getId(), btn});
        r.setOnClickListener(v -> {
            List<VoicePlayer.Track> q = new ArrayList<>();
            for (int i = all.size() - 1; i >= 0; i--) q.add(track(all.get(i))); // від старших до новіших
            VoicePlayer.get().setQueue(VoicePlayer.listQueue(q));
            VoicePlayer.get().toggle(track(it), null);
        });
        return r;
    }

    private VoicePlayer.Track track(Item it) {
        boolean voice = it.mi.type == MediaInfo.Type.VOICE;
        String title = voice ? who(it.m) : nz(it.mi.name, L.t("Аудіо"));
        return new VoicePlayer.Track(it.m.getId(), MediaInfo.voicePlayUrl(it.mi.url), title,
                voice ? L.t("Голосове повідомлення") : who(it.m), chatId, voice);
    }

    private View fileRow(Item it) {
        LinearLayout r = row();
        TextView ext = new TextView(a);
        String name = nz(it.mi.name, android.webkit.URLUtil.guessFileName(it.mi.url, null, null));
        int dot = name.lastIndexOf('.');
        String e = dot > 0 && name.length() - dot <= 5 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "file";
        ext.setText(e);
        ext.setTextSize(e.length() > 3 ? 11f : 12.5f);
        ext.setTypeface(LuFont.extrabold());
        ext.setTextColor(a.getColor(R.color.lu_tile_peach_ink));
        ext.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(15));
        g.setColor(a.getColor(R.color.lu_tile_peach));
        ext.setBackground(g);
        r.addView(ext, new LinearLayout.LayoutParams(dp(46), dp(46)));
        texts(r, name, who(it.m) + ", " + when(it.m));
        ImageView dl = new ImageView(a);
        dl.setImageResource(R.drawable.lu_ic_download);
        dl.setColorFilter(a.getColor(R.color.lu_tile_peach_ink));
        dl.setPadding(dp(7), dp(7), dp(7), dp(7));
        GradientDrawable db = new GradientDrawable();
        db.setShape(GradientDrawable.OVAL);
        db.setColor(ColorUtils.setAlphaComponent(a.getColor(R.color.lu_tile_peach), 0x99));
        dl.setBackground(db);
        r.addView(dl, new LinearLayout.LayoutParams(dp(32), dp(32)));
        String fn = name;
        r.setOnClickListener(v -> op.file(it.mi.url, fn));
        return r;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(6), dp(7), dp(6), dp(7));
        GradientDrawable press = new GradientDrawable();
        press.setCornerRadius(dp(18));
        press.setColor(a.getColor(R.color.lu_bg_solid));
        android.graphics.drawable.StateListDrawable sl = new android.graphics.drawable.StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_pressed}, press);
        r.setBackground(sl);
        return r;
    }

    private TextView meta(String s) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(12f);
        t.setTypeface(LuFont.semibold());
        t.setTextColor(a.getColor(R.color.lu_text_secondary));
        return t;
    }

    private void texts(LinearLayout r, String title, String sub) {
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        TextView a1 = new TextView(a);
        a1.setText(title);
        a1.setTextSize(14.5f);
        a1.setTypeface(LuFont.bold());
        a1.setTextColor(a.getColor(R.color.lu_text_primary));
        a1.setSingleLine(true);
        a1.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        t.addView(a1);
        TextView a2 = new TextView(a);
        a2.setText(sub);
        a2.setTextSize(12.5f);
        a2.setTypeface(LuFont.regular());
        a2.setTextColor(a.getColor(R.color.lu_text_secondary));
        a2.setSingleLine(true);
        a2.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(-2, -2);
        l2.topMargin = dp(1);
        t.addView(a2, l2);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMarginStart(dp(12));
        lp.setMarginEnd(dp(8));
        r.addView(t, lp);
    }

    // ═════════════ Плеєр ═════════════

    private void watchPlayer() {
        if (listener != null) return;
        listener = new VoicePlayer.Listener() {
            @Override public void onTrack(VoicePlayer.Track t) { refreshButtons(); }
            @Override public void onState(boolean playing, boolean loading, float progress, int positionMs, int durationMs) { refreshButtons(); }
        };
        VoicePlayer.get().addListener(listener);
    }

    private void refreshButtons() {
        VoicePlayer p = VoicePlayer.get();
        String cur = p.track() != null ? p.track().id : null;
        boolean playing = p.isPlaying();
        for (Object[] b : playButtons) {
            ImageView iv = (ImageView) b[1];
            Boolean on = playing && b[0].equals(cur);
            if (on.equals(iv.getTag())) continue;
            iv.setImageResource(on ? R.drawable.lu_ic_pause : R.drawable.lu_ic_play);
            iv.setTag(on);
        }
    }

    // ═════════════ Текст ═════════════

    private static String nz(String s, String def) { return s != null && !s.trim().isEmpty() ? s.trim() : def; }

    private String who(Message m) {
        String me = com.linkup.linkupmobile.data.api.EdgeClient.getMyUserId();
        if (me != null && me.equals(m.getSenderId())) return L.t("Ви");
        return nz(m.getSenderName(), L.t("Користувач"));
    }

    private static String when(Message m) {
        String iso = m.getCreatedAt() != null ? m.getCreatedAt() : m.getTimestamp();
        if (iso == null) return "";
        try {
            java.time.ZonedDateTime t = java.time.OffsetDateTime.parse(iso).atZoneSameInstant(java.time.ZoneId.systemDefault());
            boolean thisYear = t.getYear() == java.time.LocalDate.now().getYear();
            return t.format(java.time.format.DateTimeFormatter.ofPattern(thisYear ? "d MMM" : "d MMM yyyy", L.locale()));
        } catch (Exception e) {
            return "";
        }
    }

    private static String dur(long ms) {
        long s = Math.max(1, Math.round(ms / 1000.0));
        return (s / 60) + ":" + String.format(Locale.ROOT, "%02d", s % 60);
    }
}
