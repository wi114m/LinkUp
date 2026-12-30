package com.linkup.linkupmobile.ui.chat;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;

import java.util.HashMap;

/**
 * Відправка тексту: слова просто в полі вводу «скипають» у бульбашку, вона пружно відривається, летить на своє
 * місце, трохи витягуючись від швидкості, а сусідні повідомлення розступаються пружною хвилею.
 * Час і галочка проявляються ще в польоті, тож у кінці нічого не перескакує.
 * Усе веде один годинник: важкий кадр (вставка рядка) лише затримує рух, а не «з'їдає» його початок.
 */
public final class SendMorph {

    /** Скільки триває весь рух, мс (пружина на цей час уже стоїть). */
    private static final float TOTAL = 640f;
    /** Перші мілісекунди бульбашка набирає колір у полі, і лише тоді відривається. */
    private static final float LIFT_OFF = 60f;

    private SendMorph() { }

    /** Що було в полі вводу на мить відправки (знімати до очищення поля). */
    public static final class Start {
        final RectF rect = new RectF();
        float textX, textY, textSize;
        int textColor, fill;
        Bitmap ghost;

        public static Start of(EditText input, View capsule) {
            Start s = new Start();
            float d = input.getResources().getDisplayMetrics().density;
            int[] l = new int[2];
            input.getLocationInWindow(l);
            s.textX = l[0] + input.getTotalPaddingLeft();
            s.textY = l[1] + input.getTotalPaddingTop();
            s.textSize = input.getTextSize();
            s.textColor = input.getCurrentTextColor();
            s.fill = sample(capsule != null ? capsule.getBackground() : null, input.getContext().getColor(R.color.lu_g_fa));
            float w = 0, h = input.getHeight();
            Layout lay = input.getLayout();
            if (lay != null) {
                for (int i = 0; i < lay.getLineCount(); i++) w = Math.max(w, lay.getLineWidth(i));
                h = Math.min(lay.getHeight(), input.getHeight() - input.getTotalPaddingTop());
            }
            // обіймає самі слова, а не все поле
            s.rect.set(s.textX - 12 * d, s.textY - 8 * d,
                    Math.min(l[0] + input.getWidth(), s.textX + w + 12 * d), Math.min(l[1] + input.getHeight(), s.textY + h + 8 * d));
            return s;
        }

        /** Не слова, а готова форма: панель запису голосового, кнопка-скріпка… ghost — що на ній було (тане на старті). */
        public static Start of(View shape, float inset, int fill, Bitmap ghost) {
            Start s = new Start();
            int[] l = new int[2];
            shape.getLocationInWindow(l);
            s.rect.set(l[0] + inset, l[1] + inset, l[0] + shape.getWidth() - inset, l[1] + shape.getHeight() - inset);
            s.fill = fill;
            s.ghost = ghost;
            return s;
        }
    }

    /** Знімок виду — для Start.ghost. */
    static Bitmap shot(View v) {
        if (v == null || v.getWidth() <= 0 || v.getHeight() <= 0) return null;
        try {
            Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
            v.draw(new Canvas(b));
            return b;
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    /**
     * Сусідні повідомлення пружно розступаються перед новим рядком. Якщо попередня хвиля ще не вляглась
     * (кілька відправок поспіль), нова підхоплює рядки там, де вони зараз, — без стрибка.
     */
    static final class Wave {
        private static Wave active;
        private final RecyclerView list;
        private final View row;
        private final float shift;
        private final HashMap<View, Float> from = new HashMap<>();

        Wave(RecyclerView list, View row) {
            this.list = list;
            this.row = row;
            shift = row.getHeight();
            for (int i = 0; i < list.getChildCount(); i++) {
                View ch = list.getChildAt(i);
                ch.animate().cancel();
                from.put(ch, active != null ? ch.getTranslationY() : 0f);
            }
            active = this;
        }

        void frame(float ms) {
            if (active != this) return;
            // дальші рушають першими, ближчі — трохи згодом; стос розтягується, а не налазить сам на себе
            int me = list.indexOfChild(row);
            for (int i = 0; i < list.getChildCount(); i++) {
                View ch = list.getChildAt(i);
                if (ch == row) continue;
                int far = Math.min(7, Math.max(0, (me >= 0 ? me : list.getChildCount()) - i - 1));
                float ct = Math.max(0f, ms - Math.max(0, 4 - far) * 13f) / 1000f;
                Float f = from.get(ch);
                if (f == null) { f = 0f; from.put(ch, f); }
                ch.setTranslationY((shift + f) * (1f - spring(ct, 15f, 0.74f)));
            }
        }

        void end() {
            if (active != this) return;
            active = null;
            for (View v : from.keySet()) v.setTranslationY(0f);
        }
    }

    /**
     * @param list   список повідомлень: видимі рядки, крім row, роз'їжджаються хвилею
     * @param row    рядок нового повідомлення
     * @param text   слова, що летять із поля; null — летить форма (голосове, файл), а вміст проявляється дорогою
     * @param bubble його бульбашка (прихована на час польоту; тут же й показується)
     */
    public static void run(Activity a, RecyclerView list, View row, ViewGroup bubble, TextView text, Start s, Runnable done) {
        if (!DesignConcept.motion()) {
            bubble.setVisibility(View.VISIBLE);
            if (done != null) done.run();
            return;
        }
        final ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        final float d = a.getResources().getDisplayMetrics().density;
        final Drawable own = bubble.getBackground();
        final Drawable bg = own != null && own.getConstantState() != null
                ? own.getConstantState().newDrawable().mutate() // без Resources: інакше заокруглення вдруге множаться на щільність
                : ContextCompat.getDrawable(a, R.drawable.lu_bubble_me);
        final boolean tinted = bg instanceof GradientDrawable;
        final int glow = sample(own, LuTheme.accent(a));
        final float sizeK = text != null && text.getTextSize() > 0 ? s.textSize / text.getTextSize() : 1f;
        final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (text != null && text.getLayout() != null) { // у бульбашці рядки переносяться інакше, ніж у полі, — слова мають уміститись від початку
            float w = 0;
            for (int i = 0; i < text.getLayout().getLineCount(); i++) w = Math.max(w, text.getLayout().getLineWidth(i));
            s.rect.right = Math.min(decor.getWidth() - 8 * d, Math.max(s.rect.right, s.textX + w * sizeK + 12 * d));
        }
        final RectF cur = new RectF(s.rect);
        final Path shape = new Path();
        final Paint old = new Paint(Paint.FILTER_BITMAP_FLAG);
        final float[] ms = {0f}, tp = {s.textX, s.textY}, stretch = {0f};
        final int[] loc = new int[2];

        final View layer = new View(a) {
            @Override protected void onDraw(Canvas c) {
                float t = ms[0];
                float color = clamp(t / 80f), ink = clamp((t - 12f) / 36f), air = clamp((t - LIFT_OFF) / 90f) * (1f - clamp((t - 300f) / 200f));
                // у полі бульбашка ледь надимається, у польоті — тягнеться за рухом
                float puff = 0.045f * (float) Math.sin(Math.PI * clamp(t / 190f));
                int save = c.save();
                c.scale(1f + puff - 0.05f * stretch[0], 1f + puff + 0.12f * stretch[0], cur.centerX(), cur.centerY());
                float r = Math.min(22 * d, cur.height() / 2f);
                base.setColor(blend(s.fill, glow, color));
                if (air > 0f) base.setShadowLayer(16 * d * air, 0, 7 * d * air, (glow & 0x00FFFFFF) | (Math.round(0x59 * air) << 24));
                else base.clearShadowLayer();
                if (air > 0f || !tinted) { // тінь у польоті; трохи менша за форму, щоб не визирала з-під її кутів
                    float in = tinted ? 5 * d : 0f;
                    c.drawRoundRect(cur.left + in, cur.top + in, cur.right - in, cur.bottom - in, r, r, base);
                }
                if (bg != null) {
                    // та сама форма, що й у готової бульбашки, від першого кадру — міняється лише колір
                    if (tinted) ((GradientDrawable) bg).setColor(blend(s.fill, glow, color));
                    else bg.setAlpha(Math.round(255 * color));
                    bg.setBounds(Math.round(cur.left), Math.round(cur.top), Math.round(cur.right), Math.round(cur.bottom));
                    bg.draw(c);
                }
                Layout lay = text != null ? text.getLayout() : null;
                int clip = -1;
                if (text == null) { // вміст не визирає за форму, поки вона росте чи стискається
                    clip = c.save();
                    shape.rewind();
                    shape.addRoundRect(cur, 12 * d, 12 * d, Path.Direction.CW);
                    c.clipPath(shape);
                    float gone = 1f - clamp(t / 110f);
                    if (s.ghost != null && gone > 0f) {
                        old.setAlpha(Math.round(255 * gone));
                        c.drawBitmap(s.ghost, cur.left, cur.centerY() - s.ghost.getHeight() / 2f, old);
                    }
                }
                if (lay != null) {
                    c.save();
                    c.translate(tp[0], tp[1]);
                    float k = lerp(sizeK, 1f, clamp(t / 260f));
                    c.scale(k, k);
                    lay.getPaint().setColor(blend(s.textColor, text.getCurrentTextColor(), ink));
                    lay.draw(c);
                    c.restore();
                }
                // час, годинник, прев'ю — тримаються правого нижнього кута й проявляються в дорозі
                float meta = text == null ? 1f : clamp((t - 130f) / 140f);
                float textEnd = tp[0];
                if (lay != null && lay.getLineCount() > 0) textEnd += lay.getLineWidth(lay.getLineCount() - 1);
                if (meta > 0f) {
                    for (int i = 0; i < bubble.getChildCount(); i++) {
                        View ch = bubble.getChildAt(i);
                        if (ch == text || ch.getVisibility() != VISIBLE || ch.getWidth() == 0) continue;
                        if (text == null) {
                            // картка: зміст тримається лівого краю, час — правого нижнього кута
                            boolean time = ch.getId() == R.id.msgMeta;
                            float cx = time ? cur.right - (bubble.getWidth() - ch.getLeft()) : cur.left + ch.getLeft();
                            float cy = time ? cur.bottom - (bubble.getHeight() - ch.getTop()) : cur.centerY() - bubble.getHeight() / 2f + ch.getTop();
                            float show = clamp((t - (time ? 200f : 90f)) / 140f), k = lerp(0.9f, 1f, show);
                            if (show <= 0f) continue;
                            int cl = c.saveLayerAlpha(cx, cy, cx + ch.getWidth(), cy + ch.getHeight(), Math.round(255 * show));
                            c.translate(cx, cy);
                            c.scale(k, k, 0, ch.getHeight() / 2f);
                            ch.draw(c);
                            c.restoreToCount(cl);
                            continue;
                        }
                        float x = cur.right - (bubble.getWidth() - ch.getLeft()), y = cur.bottom - (bubble.getHeight() - ch.getTop());
                        boolean beside = ch.getTop() < text.getBottom() && ch.getLeft() >= text.getLeft() + text.getTotalPaddingLeft();
                        // бульбашка ще вузька — чекаємо, поки час не налазитиме на слова
                        float room = beside && bubble.getWidth() > 0 ? clamp((x - textEnd) / (4 * d)) : 1f;
                        if (room <= 0f) continue;
                        int l = c.saveLayerAlpha(x, y, x + ch.getWidth(), y + ch.getHeight(), Math.round(255 * meta * room));
                        c.translate(x, y);
                        ch.draw(c);
                        c.restoreToCount(l);
                    }
                }
                if (clip >= 0) c.restoreToCount(clip);
                c.restoreToCount(save);
            }
        };
        decor.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        // ми вже перед малюванням кадру: без власної розмітки шар з'явився б лише в наступному, а текст блимнув би
        layer.layout(0, 0, decor.getWidth(), decor.getHeight());

        final Wave wave = new Wave(list, row);
        final Runnable frame = () -> {
            float t = Math.max(0f, ms[0] - LIFT_OFF) / 1000f;
            // угору — пружина з легким перельотом, убік — без нього: виходить дуга
            float y = spring(t, 15f, 0.62f), x = spring(t, 19f, 1f);
            stretch[0] = clamp((spring(t + 0.008f, 15f, 0.62f) - spring(Math.max(0f, t - 0.008f), 15f, 0.62f)) / 0.12f);
            // ціль — щокадру: список ще може доїжджати. Зсув самого рядка не враховуємо, його немає
            bubble.getLocationInWindow(loc);
            float l = loc[0], tt = loc[1];
            cur.set(lerp(s.rect.left, l, x), lerp(s.rect.top, tt, y),
                    lerp(s.rect.right, l + bubble.getWidth(), x), lerp(s.rect.bottom, tt + bubble.getHeight(), y));
            if (text != null) {
                text.getLocationInWindow(loc);
                tp[0] = lerp(s.textX, loc[0] + text.getTotalPaddingLeft(), x);
                tp[1] = lerp(s.textY, loc[1] + text.getTotalPaddingTop(), y);
            }
            wave.frame(ms[0]);
            layer.invalidate();
        };
        frame.run();

        final long born = SystemClock.uptimeMillis();
        final long[] last = {-1};
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(1000);
        va.setRepeatCount(ValueAnimator.INFINITE);
        va.addUpdateListener(an -> {
            long now = SystemClock.uptimeMillis();
            if (last[0] >= 0) ms[0] += Math.min(24, now - last[0]);
            last[0] = now;
            if (ms[0] >= TOTAL || now - born > 1300 || !row.isAttachedToWindow()) { an.cancel(); return; }
            frame.run();
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator an) {
                wave.end();
                bubble.setVisibility(View.VISIBLE);
                if (done != null) done.run();
                // шар зникає аж після того, як справжня бульбашка намалювалась під ним, — без порожнього кадру
                decor.postOnAnimation(() -> decor.postOnAnimation(() -> decor.removeView(layer)));
            }
        });
        va.start();
    }

    /** Капсула поля злегка "віддає" повідомлення: стискається й пружинить назад. */
    public static void squish(View capsule) {
        if (capsule == null) return;
        capsule.animate().cancel();
        capsule.animate().scaleX(0.985f).scaleY(0.94f).setDuration(80).withEndAction(() ->
                capsule.animate().scaleX(1f).scaleY(1f).setDuration(Motion.SLOW).setInterpolator(Motion.POP).start()).start();
    }

    /** Підказка в порожньому полі не вискакує під бульбашкою, а проявляється, коли та вже відлетіла. */
    public static void fadeHint(EditText input) {
        if (!DesignConcept.motion()) return;
        Object was = input.getTag(R.id.inputMessage);
        final int color = was instanceof Integer ? (Integer) was : input.getCurrentHintTextColor();
        input.setTag(R.id.inputMessage, color);
        input.setHintTextColor(color & 0x00FFFFFF);
        input.postDelayed(() -> {
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(Motion.NORMAL);
            va.addUpdateListener(an -> input.setHintTextColor((color & 0x00FFFFFF)
                    | (Math.round(Color.alpha(color) * (float) an.getAnimatedValue()) << 24)));
            va.start();
        }, 180);
    }

    /** Літачок не просто змінюється на мікрофон — він відлітає вгору-вправо. */
    public static void launchPlane(Activity a, ImageView button) {
        if (button == null || button.getDrawable() == null || !DesignConcept.motion()) return;
        Drawable.ConstantState cs = button.getDrawable().getConstantState();
        if (cs == null) return;
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        float d = a.getResources().getDisplayMetrics().density;
        ImageView ghost = new ImageView(a);
        ghost.setImageDrawable(cs.newDrawable(a.getResources()).mutate());
        ghost.setImageTintList(button.getImageTintList());
        ghost.setColorFilter(button.getColorFilter());
        ghost.setPadding(button.getPaddingLeft(), button.getPaddingTop(), button.getPaddingRight(), button.getPaddingBottom());
        int[] l = new int[2];
        button.getLocationInWindow(l);
        ghost.setX(l[0]);
        ghost.setY(l[1]);
        decor.addView(ghost, new FrameLayout.LayoutParams(button.getWidth(), button.getHeight()));
        ghost.animate().translationXBy(30 * d).translationYBy(-46 * d).rotation(-32f).scaleX(0.7f).scaleY(0.7f).alpha(0f)
                .setDuration(300).setInterpolator(new PathInterpolator(0.4f, 0f, 0.9f, 0.7f))
                .withEndAction(() -> decor.removeView(ghost)).start();
    }

    /** Загасна пружина 0 → 1: w — частота, z — загасання (1 — без перельоту). */
    static float spring(float t, float w, float z) {
        if (t <= 0f) return 0f;
        double e = Math.exp(-z * w * t);
        if (z >= 1f) return (float) (1 - e * (1 + w * t));
        double wd = w * Math.sqrt(1 - z * z);
        return (float) (1 - e * (Math.cos(wd * t) + z * w / wd * Math.sin(wd * t)));
    }

    /** Колір середини фону — щоб бульбашка починалась рівно з кольору поля в будь-якій темі. */
    private static int sample(Drawable dr, int def) {
        if (dr == null || dr.getConstantState() == null) return def;
        try {
            Drawable c = dr.getConstantState().newDrawable().mutate();
            Bitmap b = Bitmap.createBitmap(9, 9, Bitmap.Config.ARGB_8888);
            c.setBounds(-60, -60, 69, 69);
            c.draw(new Canvas(b));
            int col = b.getPixel(4, 4);
            return Color.alpha(col) < 200 ? def : col;
        } catch (RuntimeException e) {
            return def;
        }
    }

    private static float clamp(float v) { return v < 0f ? 0f : Math.min(1f, v); }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private static int blend(int a, int b, float t) {
        return ColorUtils.blendARGB(a, b, t);
    }
}
