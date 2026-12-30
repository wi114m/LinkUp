package com.linkup.linkupmobile.ui.chat;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.animation.Interpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import androidx.core.view.OneShotPreDrawListener;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.Perf;

import java.util.ArrayList;
import java.util.List;

/**
 * Перехід «Виліт бульбашок» між головним екраном і чатом.
 * Головний: знімок вікна (PixelCopy), аватара й положення рядка → запуск чату без системної анімації.
 * Чат: знімок рядка відривається від списку й злітає, розростаючись і плавно перетікаючи у вікно чату
 * (головний екран стоїть на місці, лише темнішає); повідомлення каскадом вилітають з прев'ю.
 * Вихід — бульбашки повертаються, вікно стискається в рядок і сідає назад у своє гніздо в списку. Усе — апаратні трансформації view, без знімків у кадрі.
 */
public final class DepthTransition {

    public static final String EXTRA = "lu_depth";
    public static final String EXTRA_AV_RECT = "lu_depth_av";
    public static final String EXTRA_ROW_RECT = "lu_depth_row";

    private static Bitmap backdrop, avatar, rowShot;

    /** Головний екран підказує, де зараз рядок чату (щоб закриття сіло точно на своє місце). */
    public interface RowLocator { int[] locate(String chatId); }

    public static RowLocator locator;

    private static final Interpolator SPRING = new PathInterpolator(0.25f, 1.18f, 0.4f, 1f);
    private static final Interpolator DECEL = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final Interpolator ACCEL = new PathInterpolator(0.4f, 0f, 0.8f, 0.4f);

    private DepthTransition() { }

    // Головний екран

    /** Знімає екран і аватар-джерело, потім запускає чат. avatarView може бути null. */
    public static void launch(Activity a, Intent intent, View avatarView, View rowView) {
        Window w = a.getWindow();
        View decor = w.getDecorView();
        int W = decor.getWidth(), H = decor.getHeight();
        if (W <= 0 || H <= 0) { plain(a, intent); return; }
        boolean low = Perf.isLowEnd(a);
        float k = low ? 0.5f : 0.75f;
        Bitmap bmp;
        try {
            bmp = Bitmap.createBitmap(Math.max(1, Math.round(W * k)), Math.max(1, Math.round(H * k)),
                    Bitmap.Config.ARGB_8888); // PixelCopy надійно працює саме з ARGB_8888
        } catch (Throwable oom) {
            plain(a, intent);
            return;
        }
        avatar = null;
        if (avatarView != null && avatarView.getWidth() > 0 && avatarView.getHeight() > 0) {
            try {
                Bitmap av = Bitmap.createBitmap(avatarView.getWidth(), avatarView.getHeight(), Bitmap.Config.ARGB_8888);
                avatarView.draw(new Canvas(av));
                int[] loc = new int[2];
                avatarView.getLocationInWindow(loc);
                avatar = av;
                intent.putExtra(EXTRA_AV_RECT, new int[]{loc[0], loc[1], avatarView.getWidth(), avatarView.getHeight()});
            } catch (Throwable ignored) { avatar = null; }
        }
        rowShot = null;
        if (rowView != null && rowView.isAttachedToWindow() && rowView.getWidth() > 0 && rowView.getHeight() > 0) {
            try {
                Bitmap rb = Bitmap.createBitmap(rowView.getWidth(), rowView.getHeight(), Bitmap.Config.ARGB_8888);
                rowView.draw(new Canvas(rb));
                rowShot = rb;
            } catch (Throwable ignored) { rowShot = null; }
            int[] loc = new int[2];
            rowView.getLocationInWindow(loc);
            intent.putExtra(EXTRA_ROW_RECT, new int[]{loc[0], loc[1], rowView.getWidth(), rowView.getHeight()});
        }
        intent.putExtra(EXTRA, true);
        try {
            PixelCopy.request(w, bmp, result -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                backdrop = result == PixelCopy.SUCCESS ? bmp : drawFallback(decor, bmp, k);
                start(a, intent);
            }, new Handler(Looper.getMainLooper()));
        } catch (Throwable t) {
            backdrop = drawFallback(decor, bmp, k);
            start(a, intent);
        }
    }

    private static Bitmap drawFallback(View decor, Bitmap bmp, float k) {
        try {
            Canvas c = new Canvas(bmp);
            c.scale(k, k);
            decor.draw(c);
            return bmp;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void start(Activity a, Intent intent) {
        if (backdrop == null) intent.removeExtra(EXTRA);
        a.startActivity(intent);
        //noinspection deprecation
        a.overridePendingTransition(0, 0);
    }

    private static void plain(Activity a, Intent intent) {
        intent.removeExtra(EXTRA);
        a.startActivity(intent);
    }

    // Чат: вхід «Виліт бульбашок»

    private static final Interpolator POP = Motion.POP;

    private static float clamp(float v) { return v < 0f ? 0f : (v > 1f ? 1f : v); }

    /** Прямокутник рядка-джерела {l, t, r, b, радіус} у вікні; без рядка (пошук) — картка по центру. */
    /** Рядок-джерело: актуальне положення від головного (якщо видно), інакше — збережене при відкритті. */
    private static int[] currentRow(Activity a, float H) {
        int[] saved = a.getIntent().getIntArrayExtra(EXTRA_ROW_RECT);
        RowLocator l = locator;
        if (l != null) {
            try {
                int[] now = l.locate(a.getIntent().getStringExtra("CHAT_ID"));
                // Чат могли відкрити не з рядка (плитка «Нотатки», закріплені): тоді рядок списку — чуже місце
                // і знімок джерела в нього не влізе. Беремо живе положення, лише якщо це той самий елемент.
                boolean same = saved == null || (Math.abs(now == null ? 0 : now[2] - saved[2]) <= 4 && Math.abs(now == null ? 0 : now[3] - saved[3]) <= 4);
                if (now != null && same && now[3] > 0 && now[1] + now[3] > 0 && now[1] < H) return now;
            } catch (Throwable ignored) { }
        }
        return saved;
    }

    private static float[] rowRect(Activity a, float W, float H) {
        float d = a.getResources().getDisplayMetrics().density;
        int[] row = currentRow(a, H);
        if (row != null) return new float[]{row[0], row[1], row[0] + row[2], row[1] + row[3], Math.min(18 * d, row[3] / 2f)};
        return new float[]{W * 0.12f, H * 0.5f - 34 * d, W * 0.88f, H * 0.5f + 34 * d, 18 * d};
    }

    /** Точка прев'ю в рядку: звідси вилітають і сюди повертаються бульбашки. */
    private static float[] origin(Activity a, float W, float H) {
        float d = a.getResources().getDisplayMetrics().density;
        int[] row = currentRow(a, H);
        if (row != null) return new float[]{row[0] + row[3] + 14 * d, row[1] + row[3] * 0.64f};
        return new float[]{W * 0.5f, H * 0.5f};
    }

    private static void clipTo(View card, float[] clip) {
        card.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline o) {
                o.setRoundRect(Math.round(clip[0]), Math.round(clip[1]), Math.round(clip[2]), Math.round(clip[3]), clip[4]);
            }
        });
        card.setClipToOutline(true);
    }

    /** out = a + (b - a) * f для прямокутника {l, t, r, b, радіус}. */
    private static void lerpRect(float[] out, float[] ra, float[] rb, float f) {
        for (int i = 0; i < 5; i++) out[i] = ra[i] + (rb[i] - ra[i]) * f;
    }

    /** Рядок, що "відірвався" від списку: трохи більший і піднятий. */
    private static float[] lifted(float[] r, float d) {
        float gx = (r[2] - r[0]) * 0.025f;
        return new float[]{r[0] - gx, r[1] - 9 * d, r[2] + gx, r[3] - 3 * d, r[4] + 2 * d};
    }

    /** Колір фону списку поруч із рядком (зі знімка головного) або null. */
    private static Integer listColor(Activity a, Bitmap bd, float W) {
        int[] row = a.getIntent().getIntArrayExtra(EXTRA_ROW_RECT);
        if (row == null || bd == null || bd.isRecycled()) return null;
        float k = bd.getWidth() / Math.max(1f, W);
        int x = Math.round((row[0] + row[2] / 2f) * k);
        int y = Math.round((row[1] - 3) * k);
        if (y < 0) y = Math.round((row[1] + row[3] + 3) * k);
        x = Math.max(0, Math.min(bd.getWidth() - 1, x));
        y = Math.max(0, Math.min(bd.getHeight() - 1, y));
        try { return bd.getPixel(x, y) | 0xFF000000; } catch (Throwable t) { return null; }
    }

    /** Порожнє гніздо на місці рядка в знімку головного, поки рядок "у польоті". */
    private static void addHole(Activity a, FrameLayout wrap, Integer color, float[] r) {
        if (color == null || a.getIntent().getIntArrayExtra(EXTRA_ROW_RECT) == null) return;
        View hole = new View(a);
        hole.setBackgroundColor(color);
        hole.setTag("lu_depth_hole");
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.round(r[2] - r[0]), Math.round(r[3] - r[1]));
        lp.leftMargin = Math.round(r[0]);
        lp.topMargin = Math.round(r[1]);
        wrap.addView(hole, lp);
    }

    /** Знімок рядка, що летить разом із вікном (на фоні кольору списку). */
    private static ImageView makeRowFly(Activity a, ViewGroup decor, Integer color, float[] clip) {
        if (rowShot == null || rowShot.isRecycled() || a.getIntent().getIntArrayExtra(EXTRA_ROW_RECT) == null) return null;
        ImageView v = new ImageView(a);
        v.setImageBitmap(rowShot);
        v.setScaleType(ImageView.ScaleType.MATRIX); // рядок угорі без масштабу, нижче — суцільний фон
        v.setImageMatrix(new Matrix());
        v.setBackgroundColor(color != null ? color : 0xFFFFFFFF);
        int h = Math.max(rowShot.getHeight(), decor.getHeight());
        decor.addView(v, new FrameLayout.LayoutParams(rowShot.getWidth(), h));
        clipTo(v, clip);
        return v;
    }

    /**
     * Поставити view шириною baseW у прямокутник r {l, t, r, b, радіус}: рівномірний масштаб за шириною
     * (без розтягування), а зайве по висоті обрізається заокругленим контуром.
     */
    private static void place(View v, float[] clip, float[] r, float baseW) {
        float s = Math.max(0.01f, (r[2] - r[0]) / baseW);
        v.setPivotX(0f);
        v.setPivotY(0f);
        v.setScaleX(s);
        v.setScaleY(s);
        v.setTranslationX(r[0] - v.getLeft());
        v.setTranslationY(r[1] - v.getTop());
        clip[0] = 0f;
        clip[1] = 0f;
        clip[2] = baseW;
        clip[3] = (r[3] - r[1]) / s;
        clip[4] = r[4] / s;
        v.invalidateOutline();
    }

    /** Дитина decor'а, що містить вміст екрана (а не плеєр чи інший оверлей). */
    private static View contentBranch(ViewGroup decor) {
        View c = decor.findViewById(android.R.id.content);
        while (c != null && c.getParent() != decor) {
            if (!(c.getParent() instanceof View)) return null;
            c = (View) c.getParent();
        }
        return c != null ? c : (decor.getChildCount() > 0 ? decor.getChildAt(0) : null);
    }

    private static void unplace(View v) {
        v.setScaleX(1f);
        v.setScaleY(1f);
        v.setTranslationX(0f);
        v.setTranslationY(0f);
        v.setElevation(0f);
        v.setClipToOutline(false);
    }

    /**
     * Вхід: рядок відривається від списку (трохи більшає, піднімається, з'являється тінь; на його місці —
     * порожнє гніздо) і злітає, розростаючись у вікно чату: знімок рядка плавно перетікає в чат.
     * Головний екран стоїть на місці й лише темнішає. Потім повідомлення вилітають з прев'ю рядка.
     * false — знімка немає (наприклад, після перестворення), тоді чат відкривається звичайно.
     */
    public static boolean enter(Activity a, View headerAvatar, Runnable done) {
        Bitmap bd = backdrop;
        if (bd == null || bd.isRecycled()) return false;
        Window w = a.getWindow();
        ViewGroup decor = (ViewGroup) w.getDecorView();
        if (decor.getChildCount() == 0) return false;
        View card = contentBranch(decor); // увесь вміст вікна чату
        if (card == null) return false;
        card.setLayerType(View.LAYER_TYPE_NONE, null);
        w.setBackgroundDrawable(new ColorDrawable(Color.BLACK));

        FrameLayout back = new FrameLayout(a); // знімок головного + гніздо рядка
        ImageView shot = new ImageView(a);
        shot.setImageBitmap(bd);
        shot.setScaleType(ImageView.ScaleType.FIT_XY);
        back.addView(shot, new FrameLayout.LayoutParams(-1, -1));
        back.setTag("lu_depth_back");
        decor.addView(back, 0, new FrameLayout.LayoutParams(-1, -1));
        View dim = new View(a);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        dim.setTag("lu_depth_dim");
        decor.addView(dim, 1, new FrameLayout.LayoutParams(-1, -1));

        float d = a.getResources().getDisplayMetrics().density;
        ViewGroup list = a.findViewById(R.id.messagesRecyclerView);
        float[] clip = new float[5];
        clipTo(card, clip);
        card.setAlpha(0f); // до першого кадру — щоб не блимнув повний екран
        float[] rowClip = new float[5];
        final ImageView[] rowF = {null};

        OneShotPreDrawListener.add(decor, () -> {
            float W = decor.getWidth(), H = decor.getHeight();
            float[] r0 = rowRect(a, W, H);
            float[] up = lifted(r0, d);
            float[] full = {0, 0, W, H, 0};
            float[] tmp = new float[5], cur = new float[5];
            Integer color = listColor(a, bd, W);
            addHole(a, back, color, r0);
            rowF[0] = makeRowFly(a, decor, color, rowClip);
            final ImageView rv = rowF[0];
            final float rowW = rv != null ? rowShot.getWidth() : 1f;
            place(card, clip, r0, W);
            if (rv != null) place(rv, rowClip, r0, rowW);
            // бульбашки стартують, коли вікно вже майже розгорнулось
            if (list != null) list.post(() -> burst(a, list, true));

            boolean low = Perf.isLowEnd(a);
            final float total = low ? 320 : 360, lift = low ? 50 : 60;
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(Math.round(total));
            va.setInterpolator(new LinearInterpolator());
            va.addUpdateListener(an -> {
                float ms = an.getAnimatedFraction() * total;
                float lf = DECEL.getInterpolation(clamp(ms / lift));                                    // відрив
                float ex = DECEL.getInterpolation(clamp((ms - lift * 0.5f) / (total - lift * 0.5f))); // зліт
                lerpRect(tmp, r0, up, lf);
                lerpRect(cur, tmp, full, ex);
                cur[4] = (tmp[4] + (24 * d - tmp[4]) * Math.min(1f, ex * 1.4f)) * (1f - clamp((ex - 0.85f) / 0.15f));
                // тінь — лише на "відриві": тінь великого вікна, що міняє форму, перераховується щокадру
                float elev = (Perf.isVeryLow(a) ? 0f : 12 * d) * lf * (1f - clamp(ex / 0.3f));
                place(card, clip, cur, W);
                card.setElevation(elev);
                card.setAlpha(rv == null ? clamp(ms / 150f) : 1f);
                if (rv != null) {
                    place(rv, rowClip, cur, rowW);
                    rv.setElevation(elev);
                    rv.setAlpha(1f - clamp((ex - 0.28f) / 0.3f));
                }
                dim.setAlpha(0.35f * ex);
            });
            va.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator an) {
                    unplace(card);
                    card.setAlpha(1f);
                    if (rv != null) decor.removeView(rv);
                    if (done != null) done.run();
                }
            });
            va.start();
        });
        return true;
    }

    /**
     * Бульбашки: in — вилітають з прев'ю рядка на свої місця з пружинкою (найсвіжіші першими),
     * out — повертаються в рядок. Повертає тривалість у мс або -1, якщо анімувати нічого.
     */
    public static long burst(Activity a, ViewGroup list, boolean in) {
        if (list == null || list.getChildCount() == 0 || !a.getIntent().getBooleanExtra(EXTRA, false)) return -1;
        View decor = a.getWindow().getDecorView();
        float W = decor.getWidth(), H = decor.getHeight();
        float[] o = origin(a, W, H);
        boolean low = Perf.isLowEnd(a);
        int max = Perf.isVeryLow(a) ? 4 : (low ? 6 : 8);
        int[] l = new int[2];
        List<View> vs = new ArrayList<>();
        for (int i = list.getChildCount() - 1; i >= 0 && vs.size() < max; i--) {
            View c = list.getChildAt(i);
            c.getLocationInWindow(l);
            if (l[1] > H || l[1] + c.getHeight() < 0) continue;
            vs.add(c); // знизу вгору
        }
        if (vs.isEmpty()) return -1;
        long last = 0;
        int n = vs.size();
        for (int i = 0; i < n; i++) {
            final View c = vs.get(i);
            c.animate().cancel();
            c.getLocationInWindow(l);
            boolean mine = c.findViewById(R.id.cardAvatar) == null; // своє — праворуч
            float px = mine ? c.getWidth() : 0f, py = c.getHeight() / 2f;
            final float dx = o[0] - (l[0] - c.getTranslationX() + px);
            final float dy = o[1] - (l[1] - c.getTranslationY() + py);
            c.setPivotX(px);
            c.setPivotY(py);
            long delay = in ? (low ? 130 : 150) + i * (low ? 22L : 18L) : (n - 1 - i) * (low ? 12L : 10L);
            long dur = in ? (low ? 260 : 300) : (low ? 180 : 200);
            if (in) {
                c.setTranslationX(dx);
                c.setTranslationY(dy);
                c.setScaleX(0.3f);
                c.setScaleY(0.3f);
                c.setAlpha(0f);
            }
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setStartDelay(delay);
            va.setDuration(dur);
            va.setInterpolator(new LinearInterpolator());
            va.addUpdateListener(an -> {
                float t = an.getAnimatedFraction();
                // p = 1 — у точці прев'ю, 0 — на своєму місці (на вході трохи "перелітає" і повертається)
                float p = in ? 1f - POP.getInterpolation(t) : ACCEL.getInterpolation(t);
                c.setTranslationX(dx * p);
                c.setTranslationY(dy * p);
                float sc = 1f - 0.7f * p;
                c.setScaleX(sc);
                c.setScaleY(sc);
                c.setAlpha(in ? Math.min(1f, t / 0.3f) : 1f - clamp((t - 0.55f) / 0.45f));
            });
            if (in) va.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator an) {
                    c.setTranslationX(0f);
                    c.setTranslationY(0f);
                    c.setScaleX(1f);
                    c.setScaleY(1f);
                    c.setAlpha(1f);
                }
            });
            va.start();
            last = Math.max(last, delay + dur);
        }
        // решта (старші, вище) — просто проявляються/тануть
        for (int i = 0; i < list.getChildCount(); i++) {
            View c = list.getChildAt(i);
            if (vs.contains(c)) continue;
            c.animate().cancel();
            if (in) {
                c.setAlpha(0f);
                c.animate().alpha(1f).setStartDelay(last / 3).setDuration(180).start();
            } else {
                c.animate().alpha(0f).setStartDelay(0).setDuration(120).start();
            }
        }
        return last;
    }

    // Чат: вихід

    /**
     * Закриття: бульбашки повертаються в прев'ю, вікно чату стискається назад у піднятий рядок (чат плавно
     * перетікає в знімок рядка) і сідає у своє гніздо — тінь зникає, рядок знову частина списку.
     * false — сцени немає, закривайте звичайно.
     */
    public static boolean exit(Activity a, View headerAvatar) {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        View back = decor.findViewWithTag("lu_depth_back");
        View dim = decor.findViewWithTag("lu_depth_dim");
        if (back == null || dim == null) return false;
        View card = contentBranch(decor);
        if (card == null || card == back || card == dim) return false;
        final View cardV = card;
        float d = a.getResources().getDisplayMetrics().density;
        float W = decor.getWidth(), H = decor.getHeight();
        boolean low = Perf.isLowEnd(a);
        float[] r0 = rowRect(a, W, H);
        float[] up = lifted(r0, d);
        float[] full = {0, 0, W, H, 0};
        float[] tmp = new float[5], cur = new float[5];
        int[] saved = a.getIntent().getIntArrayExtra(EXTRA_ROW_RECT);
        View hole = decor.findViewWithTag("lu_depth_hole");
        if (hole != null && (saved == null || Math.abs(saved[1] - r0[1]) > 2 * d)) hole.setVisibility(View.INVISIBLE);

        ViewGroup list = a.findViewById(R.id.messagesRecyclerView);
        burst(a, list, false);

        float[] clip = new float[5];
        clipTo(cardV, clip);
        place(cardV, clip, full, W);
        float[] rowClip = new float[5];
        final ImageView rv = makeRowFly(a, decor, listColor(a, backdrop, W), rowClip);
        final float rowW = rv != null ? rowShot.getWidth() : 1f;
        if (rv != null) { place(rv, rowClip, full, rowW); rv.setAlpha(0f); }

        final float total = low ? 320 : 360, land = low ? 70 : 80;
        final float shrinkEnd = total - land;
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(Math.round(total));
        va.setInterpolator(new LinearInterpolator());
        va.addUpdateListener(an -> {
            float ms = an.getAnimatedFraction() * total;
            float sh = DECEL.getInterpolation(clamp((ms - 30) / (shrinkEnd - 30)));  // назад до рядка
            float ld = DECEL.getInterpolation(clamp((ms - shrinkEnd) / land));        // посадка в гніздо
            lerpRect(tmp, up, r0, ld);
            lerpRect(cur, full, tmp, sh);
            cur[4] = tmp[4] * Math.min(1f, sh * 1.5f);
            float elev = (Perf.isVeryLow(a) ? 0f : 12 * d) * clamp((sh - 0.7f) / 0.3f) * (1f - ld);
            place(cardV, clip, cur, W);
            cardV.setElevation(elev);
            if (rv != null) {
                place(rv, rowClip, cur, rowW);
                rv.setElevation(elev);
                rv.setAlpha(clamp((sh - 0.42f) / 0.3f));
            } else {
                cardV.setAlpha(1f - clamp((ms - (total - 150)) / 150f));
            }
            dim.setAlpha(0.35f * (1f - sh));
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator an) {
                a.finish();
                //noinspection deprecation
                a.overridePendingTransition(0, 0);
                backdrop = null;
                avatar = null;
                rowShot = null;
            }
        });
        va.start();
        return true;
    }

    // Свайп назад

    /** Сцена переходу для жесту "назад": {знімок головного, затемнення, вікно чату} або null. */
    public static View[] scene(Activity a) {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        View back = decor.findViewWithTag("lu_depth_back");
        View dim = decor.findViewWithTag("lu_depth_dim");
        if (back == null || dim == null) return null;
        View c = contentBranch(decor);
        return c == null || c == back || c == dim ? null : new View[]{back, dim, c};
    }

    /**
     * Редизайн v3: чат відкривається звичайним push, але для свайпу назад під ним потрібен головний екран —
     * знімаємо його перед відкриттям (асинхронно, кадр, який зараз на екрані).
     */
    public static void snapshotForSwipe(Activity a) { snapshotForSwipe(a, null); }

    /**
     * Те саме, але чат відкриваємо (then), коли знімок готовий: PixelCopy займає кадр і йде не з головного потоку —
     * без важкого програмного малювання всього екрана, через яке анімація відкриття смикалась.
     */
    public static void snapshotForSwipe(Activity a, Runnable then) {
        if (then == null) { snapshotNow(a); return; }
        avatar = null;
        rowShot = null;
        backdrop = null;
        Window w = a.getWindow();
        View decor = w.getDecorView();
        int W = decor.getWidth(), H = decor.getHeight();
        if (W <= 0 || H <= 0) { then.run(); return; }
        float k = Perf.isVeryLow(a) ? 0.4f : Perf.isLowEnd(a) ? 0.5f : 0.75f;
        final boolean[] done = {false};
        Runnable go = () -> { if (!done[0]) { done[0] = true; then.run(); } };
        try {
            Bitmap bmp = Bitmap.createBitmap(Math.max(1, Math.round(W * k)), Math.max(1, Math.round(H * k)), Bitmap.Config.ARGB_8888);
            PixelCopy.request(w, bmp, result -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                backdrop = result == PixelCopy.SUCCESS ? bmp : drawFallback(decor, bmp, k);
                go.run();
            }, new Handler(Looper.getMainLooper()));
            decor.postDelayed(go, 250); // PixelCopy завис — не тримаємо дотик
        } catch (Throwable t) {
            go.run();
        }
    }

    private static void snapshotNow(Activity a) {
        avatar = null;
        rowShot = null;
        backdrop = null;
        Window w = a.getWindow();
        View decor = w.getDecorView();
        int W = decor.getWidth(), H = decor.getHeight();
        if (W <= 0 || H <= 0) return;
        float k = Perf.isVeryLow(a) ? 0.4f : Perf.isLowEnd(a) ? 0.5f : 0.75f; // слабкий телефон — дрібніший знімок, але свайп є
        try {
            int bw = Math.max(1, Math.round(W * k)), bh = Math.max(1, Math.round(H * k));
            // одразу — простий знімок (щоб чат точно мав що показати під собою), потім точніший від PixelCopy
            backdrop = drawFallback(decor, Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888), k);
            Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            PixelCopy.request(w, bmp, result -> { if (result == PixelCopy.SUCCESS && backdrop != null) backdrop = bmp; },
                    new Handler(Looper.getMainLooper()));
        } catch (Throwable ignored) { }
    }

    /**
     * Сцена для свайпу назад у v3: під вмістом чату — знімок головного й затемнення (ставимо при першому жесті,
     * між жестами ховаємо, щоб не малювати зайве). null — знімка немає.
     */
    public static View[] swipeScene(Activity a) {
        View[] s = scene(a);
        if (s != null) { s[0].setVisibility(View.VISIBLE); s[1].setVisibility(View.VISIBLE); return s; }
        Bitmap bd = backdrop;
        if (bd == null || bd.isRecycled()) return null;
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        ImageView back = new ImageView(a);
        back.setImageBitmap(bd);
        back.setScaleType(ImageView.ScaleType.FIT_XY);
        back.setTag("lu_depth_back");
        decor.addView(back, 0, new FrameLayout.LayoutParams(-1, -1));
        View dim = new View(a);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        dim.setTag("lu_depth_dim");
        decor.addView(dim, 1, new FrameLayout.LayoutParams(-1, -1));
        return scene(a);
    }

    /**
     * «Живе» відкриття: з першого ж кадру вікна під чатом знімок головного (фоном вікна), а сам чат — за правим краєм.
     * Повертає попередній фон вікна, щоб потім повернути.
     */
    public static Drawable prepareLiveOpen(Activity a) {
        Window w = a.getWindow();
        ViewGroup decor = (ViewGroup) w.getDecorView();
        Drawable old = decor.getBackground();
        Bitmap bd = backdrop;
        if (bd == null || bd.isRecycled()) return old;
        w.setBackgroundDrawable(new BitmapDrawable(a.getResources(), bd));
        View card = contentBranch(decor);
        if (card != null) card.setTranslationX(a.getResources().getDisplayMetrics().widthPixels);
        return old;
    }

    public static boolean hasBackdrop() { return backdrop != null && !backdrop.isRecycled(); }

    /** Свайп скасовано — знімок під чатом більше не малюємо. */
    public static void swipeIdle(View[] s) {
        if (s == null) return;
        s[0].setVisibility(View.INVISIBLE);
        s[1].setVisibility(View.INVISIBLE);
    }

    /** Чат закрито жестом — знімки більше не потрібні. */
    public static void clear() {
        backdrop = null;
        avatar = null;
        rowShot = null;
    }

    // Спільне

    /** Головний екран під чатом: e=0 — як був, e=1 — відступив углиб, заокруглився й потемнів. */
    private static void backdropAt(View back, View dim, float e, float d) {
        float sc = 1f - 0.1f * e;
        back.setScaleX(sc);
        back.setScaleY(sc);
        back.setTranslationY(-10 * d * e);
        Object r = back.getTag(R.id.lu_depth_radius);
        if (r instanceof float[]) {
            ((float[]) r)[0] = 26 * d * Math.max(0f, e);
            back.invalidateOutline();
        }
        dim.setAlpha(0.42f * Math.max(0f, e));
    }

    private static void round(View v, float[] radius) {
        v.setTag(R.id.lu_depth_radius, radius);
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius[0]);
            }
        });
        v.setClipToOutline(true);
    }

    private static ImageView makeFly(Activity a, ViewGroup decor, int[] src) {
        if (avatar == null || src == null) return null;
        ImageView fly = new ImageView(a);
        fly.setImageBitmap(avatar);
        fly.setScaleType(ImageView.ScaleType.FIT_XY);
        fly.setPivotX(0);
        fly.setPivotY(0);
        decor.addView(fly, new FrameLayout.LayoutParams(src[2], src[3]));
        fly.setX(src[0]);
        fly.setY(src[1]);
        return fly;
    }

    /** Аватар летить до шапки, що сама ще їде разом із карткою — ціль беремо в кожному кадрі. */
    private static void flyTo(ImageView fly, View target, float[] start, int[] src, float f, int[] loc) {
        target.getLocationInWindow(loc);
        float sc0 = 1f, sc1 = target.getWidth() / (float) src[2];
        float x = start[0] + (loc[0] - start[0]) * f;
        // невелика дуга: спершу трохи вгору, потім до цілі
        float y = start[1] + (loc[1] - start[1]) * f - (float) Math.sin(f * Math.PI) * 24 * fly.getResources().getDisplayMetrics().density;
        fly.setX(x);
        fly.setY(y);
        float sc = sc0 + (sc1 - sc0) * f;
        fly.setScaleX(sc);
        fly.setScaleY(sc);
    }
}
