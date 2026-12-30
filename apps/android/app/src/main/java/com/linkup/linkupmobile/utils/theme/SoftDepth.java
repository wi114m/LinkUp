package com.linkup.linkupmobile.utils.theme;

import android.app.Activity;
import android.app.Application;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableContainer;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.AdapterView;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ScrollingView;
import androidx.recyclerview.widget.RecyclerView;

import com.linkup.linkupmobile.R;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * «М'який 3D» (нейроморфізм) з теми. Картки й кнопки піднімаються над фоном двома розмитими тінями:
 * темною вниз-праворуч і світлою вгору-ліворуч (світло падає згори зліва), плюс відблиск по краю.
 * Поля вводу «втиснуті»: внутрішня тінь від верхнього лівого краю й світла — від нижнього правого.
 *
 * Без змін в екранах: після кожної розкладки (не частіше ніж раз на 350 мс) проходимо дерево view
 * й оформлюємо нові елементи, чиє тло — форма кольору поверхні / поля / акценту.
 */
public final class SoftDepth {

    private SoftDepth() { }

    private static boolean installed;

    public static void install(Application app) {
        if (installed) return;
        installed = true;
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(@NonNull Activity a) { attach(a); }
            @Override public void onActivityCreated(@NonNull Activity a, Bundle b) { }
            @Override public void onActivityStarted(@NonNull Activity a) { }
            @Override public void onActivityPaused(@NonNull Activity a) { }
            @Override public void onActivityStopped(@NonNull Activity a) { }
            @Override public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle b) { }
            @Override public void onActivityDestroyed(@NonNull Activity a) { }
        });
    }

    private static void attach(Activity a) {
        ThemePack t = ThemeRuntime.active();
        if (t == null || t.depth == null) return;
        View root = a.getWindow().getDecorView();
        if (root.getTag(R.id.lu_depth_listener) != null) { pass(root, t); return; }
        root.setTag(R.id.lu_depth_listener, Boolean.TRUE);
        List<WeakReference<ViewGroup>> lists = new ArrayList<>();
        root.setTag(R.id.lu_depth_pending, lists);
        ViewTreeObserver vto = root.getViewTreeObserver();
        // після розкладки, але ДО малювання того самого кадру — тож екран ніколи не видно «пласким»
        // тему беремо щоразу свіжу: recreate() лишає вікну той самий decor разом із цими слухачами
        vto.addOnGlobalLayoutListener(() -> {
            ThemePack now = ThemeRuntime.active();
            if (now != null && now.depth != null) pass(root, now);
        });
        // рядки списків з'являються під час прокрутки без загальної розкладки — дооформлюємо їх перед кадром
        vto.addOnPreDrawListener(() -> {
            ThemePack now = ThemeRuntime.active();
            if (now != null && now.depth != null) try { passLists(root, now, lists); } catch (Throwable ignored) { }
            return true;
        });
        pass(root, t);
    }

    private static void pass(View root, ThemePack t) {
        try { walk(root, t, root.getResources().getDisplayMetrics().density,
                root.getWidth(), root.getHeight(), 0, false); } catch (Throwable ignored) { }
    }

    /** Нові діти списків (RecyclerView тощо): лише ті, що ще не оформлені, — дешево на кожен кадр. */
    private static void passLists(View root, ThemePack t, List<WeakReference<ViewGroup>> lists) {
        if (lists.isEmpty()) return;
        float d = root.getResources().getDisplayMetrics().density;
        for (int k = lists.size() - 1; k >= 0; k--) {
            ViewGroup g = lists.get(k).get();
            if (g == null || !g.isAttachedToWindow()) { if (g == null) lists.remove(k); continue; }
            boolean in = insideRaised(g);
            for (int i = 0; i < g.getChildCount(); i++) {
                View ch = g.getChildAt(i);
                if (ch.getTag(R.id.lu_depth_done) == null || ch.getWidth() > 0)
                    walk(ch, t, d, root.getWidth(), root.getHeight(), 1, in);
            }
        }
    }

    private static boolean insideRaised(View v) {
        for (ViewParent p = v.getParent(); p instanceof View; p = p.getParent())
            if (((View) p).getForeground() instanceof Highlight) return true;
        return v.getForeground() instanceof Highlight;
    }

    @SuppressWarnings("unchecked")
    private static void registerList(View v) {
        if (!(v instanceof RecyclerView)) return;
        if (v.getTag(R.id.lu_depth_listener) != null) return;
        v.setTag(R.id.lu_depth_listener, Boolean.TRUE);
        Object o = v.getRootView().getTag(R.id.lu_depth_pending);
        if (o instanceof List) ((List<WeakReference<ViewGroup>>) o).add(new WeakReference<>((ViewGroup) v));
    }

    /** inRaised — предок уже піднятий: такі самі поверхні всередині лишаються пласкими (частина картки). */
    private static void walk(View v, ThemePack t, float d, int screenW, int screenH, int depth, boolean inRaised) {
        if (v.getVisibility() != View.VISIBLE || depth > 40) return;
        style(v, t, d, screenW, screenH, inRaised);
        registerList(v);
        boolean childIn = inRaised || v.getForeground() instanceof Highlight;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i), t, d, screenW, screenH, depth + 1, childIn);
        }
    }

    private static final String[] TILE_KEYS = {"lu_tile_sky", "lu_tile_mint", "lu_tile_peach", "lu_tile_lilac"};

    /** Плитки головного екрана (кольори lu_tile_*, якщо тема їх задає). */
    private static boolean isTile(int rgb) {
        for (String k : TILE_KEYS) if (same(rgb, ThemeRuntime.value(k))) return true;
        return false;
    }

    /** Поле пошуку за id (…search…) — втиснуте, навіть якщо має колір плитки. */
    private static boolean isSearch(View v) {
        if (v.getId() == View.NO_ID) return false;
        try {
            return v.getResources().getResourceEntryName(v.getId()).toLowerCase(Locale.ROOT).contains("search");
        } catch (Throwable e) { return false; }
    }

    /** Форма з тла view (у т. ч. перший шар ripple / layer-list). */
    @Nullable
    private static GradientDrawable shapeOf(@Nullable Drawable bg) {
        for (int i = 0; i < 4 && bg instanceof DrawableContainer; i++) bg = bg.getCurrent();
        if (bg instanceof GradientDrawable) return (GradientDrawable) bg;
        if (bg instanceof LayerDrawable && ((LayerDrawable) bg).getNumberOfLayers() > 0) {
            // маска ripple (android:id/mask) на екрані не видна — це не заливка, а лише межі хвилі натискання
            if (((LayerDrawable) bg).getId(0) == android.R.id.mask) return null;
            Drawable first = ((LayerDrawable) bg).getDrawable(0);
            if (first instanceof GradientDrawable) return (GradientDrawable) first;
        }
        return null;
    }

    private static void style(View v, ThemePack t, float d, int screenW, int screenH, boolean inRaised) {
        Drawable bg = v.getBackground();
        if (screenW <= 0 || screenH <= 0) return; // екран ще не розкладено — нічого не знаємо про розміри
        // рядок опинився всередині піднятої картки (картку підняло пізніше за нього) — власна тінь зайва
        Drawable fg = v.getForeground();
        if (inRaised && fg instanceof Highlight && !((Highlight) fg).solid) v.setForeground(null);
        Object done = v.getTag(R.id.lu_depth_done);
        if (done == bg) return; // уже оформлено саме це тло
        GradientDrawable g = shapeOf(bg);
        if (g == null) return;
        int w = v.getWidth(), h = v.getHeight();
        if (w < 28 * d || h < 24 * d) return;
        if (w >= screenW * 0.98f && h >= screenH * 0.5f) return; // підкладки на весь екран — не «картки»
        ColorStateList csl = g.getColor();
        if (csl == null) return;
        int fill = csl.getDefaultColor();
        Integer surface = ThemeRuntime.value("surface"), field = ThemeRuntime.value("field"),
                bubbleIn = ThemeRuntime.value("bubbleIn"), accent = ThemeRuntime.accent();
        boolean oval = g.getShape() == GradientDrawable.OVAL;
        float radius = oval ? Math.min(w, h) / 2f : radiusOf(g);
        if (!oval && radius < 6 * d) return;
        int rgb = fill & 0x00FFFFFF;
        v.setTag(R.id.lu_depth_done, bg);
        boolean opaque = Color.alpha(fill) >= 200; // напівпрозоре скло не піднімаємо — лише поля втискаємо
        // втиснуте: колір поля теми або легке затемнення (чорний 2–24 %) — «лунка» в поверхні
        boolean well = (same(rgb, field) && Color.alpha(fill) >= 60) || (rgb == 0 && Color.alpha(fill) >= 5 && Color.alpha(fill) <= 60)
                || (isTile(rgb) && isSearch(v));
        if (well) {
            if (v.getForeground() == null) v.setForeground(new InsetShade(t.depth, radius, oval, d));
        } else if (!opaque) {
            return;
        } else if (same(rgb, surface) || same(rgb, bubbleIn) || isTile(rgb)) {
            if (!inRaised) raise(v, t.depth, d, radius, oval ? null : uneven(g), oval, h, false);
        } else if (same(rgb, accent)) {
            raise(v, t.depth, d, radius, oval ? null : uneven(g), oval, h, true);
        }
    }

    private static boolean same(int rgb, @Nullable Integer c) {
        return c != null && rgb == (c & 0x00FFFFFF);
    }

    private static float radiusOf(GradientDrawable g) {
        float[] radii = null;
        try { radii = g.getCornerRadii(); } catch (Throwable ignored) { }
        if (radii != null && radii.length > 0) { // найбільший: у бульбашок «стосу» перший кут — малий
            float m = 0;
            for (float x : radii) m = Math.max(m, x);
            return m;
        }
        return g.getCornerRadius();
    }

    /**
     * Передній план малюється в координатах прокрученого вмісту, а однорядковий текст по центру View тримає
     * зсунутим на пів мільйона пікселів — без цього рельєф такої кнопки опинявся б далеко за екраном.
     */
    private static void unscroll(Drawable d, Canvas c) {
        if (d.getCallback() instanceof View) c.translate(((View) d.getCallback()).getScrollX(), ((View) d.getCallback()).getScrollY());
    }

    /** Кути різного радіуса (бульбашки в групі) — інакше тінь і обвідка не збігаються з формою; null — однакові. */
    @Nullable
    private static float[] uneven(GradientDrawable g) {
        float[] r = null;
        try { r = g.getCornerRadii(); } catch (Throwable ignored) { }
        if (r == null || r.length < 8) return null;
        for (float x : r) if (x != r[0]) return r;
        return null;
    }

    private static void round(Path p, RectF f, float rr, @Nullable float[] radii) {
        if (radii != null) p.addRoundRect(f, radii, Path.Direction.CW);
        else p.addRoundRect(f, rr, rr, Path.Direction.CW);
    }

    private static void raise(View v, ThemePack.Depth dp, float d, float radius, @Nullable float[] radii, boolean oval, int h, boolean solid) {
        if (v.getForeground() != null || v.getClipToOutline()) return; // своє оформлення / обрізка — не чіпаємо
        // розмір тіні — за розміром елемента: маленькі кнопки нижче, великі картки вище
        float elev = dp.hard() ? dp.elevationDp * d // різка тінь — однаковий зсув для всіх, як намальована
                : Math.min(dp.elevationDp * d, Math.max(3 * d, h / 6f));
        if (Build.VERSION.SDK_INT >= 28) {
            // системну тінь (лише знизу) гасимо — малюємо свою, з двох боків
            v.setOutlineSpotShadowColor(Color.TRANSPARENT);
            v.setOutlineAmbientShadowColor(Color.TRANSPARENT);
        }
        letDrawOutside(v, 6);
        // під час появи (alpha < 1) view малюється в окремий шар рівно по своїх межах — тінь обрізалась би
        // до квадратних кутів і «вистрибувала» в кінці анімації; без шару прозорість іде на кожен елемент
        v.forceHasOverlappingRendering(false);
        v.setForeground(new Highlight(dp, radius, radii, oval, d, elev, solid));
    }

    /** Тіні виходять за межі view: батьки (крім списків і прокрутки) не обрізають дітей. */
    private static void letDrawOutside(View v, int levels) {
        ViewParent p = v.getParent();
        for (int i = 0; i < levels && p instanceof ViewGroup; i++, p = p.getParent()) {
            ViewGroup g = (ViewGroup) p;
            if (g instanceof AdapterView || g instanceof ScrollView
                    || g instanceof HorizontalScrollView
                    || g instanceof ScrollingView) return;
            g.setClipChildren(false);
            g.setClipToPadding(false);
        }
    }

    // Розмита маска

    /** Розмита маска форми (ALPHA_8, зменшена — тінь однаково м'яка, а пам'яті мало). */
    static final class Mask {
        final Bitmap bmp;
        final float scale, pad;

        /** ring = false: сама форма; true: усе навколо форми (для внутрішньої тіні). */
        Mask(RectF shape, float rr, @Nullable float[] radii, float blur, float pad, boolean ring) {
            this.pad = pad;
            float area = (shape.width() + 2 * pad) * (shape.height() + 2 * pad);
            scale = area > 600_000 ? 0.25f : area > 120_000 ? 0.4f : 0.6f;
            int bw = Math.max(1, Math.round((shape.width() + 2 * pad) * scale));
            int bh = Math.max(1, Math.round((shape.height() + 2 * pad) * scale));
            bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ALPHA_8);
            Canvas c = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Color.BLACK);
            float b = blur * scale;
            if (b >= 0.5f) p.setMaskFilter(new BlurMaskFilter(b, BlurMaskFilter.Blur.NORMAL));
            c.scale(scale, scale);
            c.translate(pad - shape.left, pad - shape.top);
            Path path = new Path();
            if (ring) {
                path.setFillType(Path.FillType.EVEN_ODD);
                path.addRect(shape.left - pad, shape.top - pad, shape.right + pad, shape.bottom + pad, Path.Direction.CW);
            }
            round(path, shape, rr, radii);
            c.drawPath(path, p);
        }

        /** Намалювати маску кольором paint зі зсувом (dx, dy); (x, y) — лівий верхній кут форми. */
        void draw(Canvas c, float x, float y, float dx, float dy, Paint paint) {
            c.save();
            c.translate(x - pad + dx, y - pad + dy);
            c.scale(1f / scale, 1f / scale);
            c.drawBitmap(bmp, 0, 0, paint);
            c.restore();
        }
    }

    // Піднята поверхня

    /** Дві тіні поза формою + світлий край угорі ліворуч і ледь темніший унизу праворуч. */
    static final class Highlight extends Drawable {
        private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG), sheen = new Paint(Paint.ANTI_ALIAS_FLAG),
                dark = new Paint(Paint.FILTER_BITMAP_FLAG), light = new Paint(Paint.FILTER_BITMAP_FLAG),
                hardShadow = new Paint(Paint.ANTI_ALIAS_FLAG), outline = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ThemePack.Depth dp;
        private final float radius, stroke, elev, outlineW, sheenMax;
        @Nullable private final float[] radii;
        private final boolean oval, solid;
        private final RectF r = new RectF();
        private final Path shape = new Path(), line = new Path();
        @Nullable private Mask mask;

        Highlight(ThemePack.Depth dp, float radius, @Nullable float[] radii, boolean oval, float d, float elev, boolean solid) {
            this.dp = dp;
            this.radius = radius;
            this.radii = radii;
            this.oval = oval;
            this.elev = elev;
            this.solid = solid;
            this.stroke = Math.max(1f, 1.4f * d);
            this.sheenMax = 120 * d;
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(stroke);
            dark.setColor(dp.shadow);
            // світла «тінь» з боку джерела світла; у кнопок акценту — слабша
            light.setColor(ThemeRuntime.withAlpha(dp.highlight, Math.round(255 * dp.highlightAlpha * (solid ? 0.7f : 1f))));
            hardShadow.setColor(dp.shadow);
            outlineW = dp.outlineDp * d;
            outline.setStyle(Paint.Style.STROKE);
            outline.setStrokeWidth(Math.max(1f, outlineW));
            outline.setColor(dp.outlineColor);
        }

        @Override
        protected void onBoundsChange(@NonNull Rect b) {
            mask = null;
            if (b.width() <= 0 || b.height() <= 0) return;
            RectF f = new RectF(b);
            float rr = oval ? Math.min(f.width(), f.height()) / 2f : radius;
            shape.reset();
            round(shape, f, rr, radii);
            if (dp.hard()) return; // різкій тіні ні маска, ні відблиски не потрібні
            try { mask = new Mask(f, rr, radii, elev * 1.5f, elev * 2.6f, false); } catch (Throwable ignored) { }

            int hl = ThemeRuntime.withAlpha(dp.highlight, Math.round(255 * dp.highlightAlpha * (solid ? 0.45f : 1f)));
            int dk = ThemeRuntime.withAlpha(dp.shadow, Math.round(Color.alpha(dp.shadow) * 0.35f));
            edge.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                    new int[]{hl, ThemeRuntime.withAlpha(hl, 0), ThemeRuntime.withAlpha(dk, 0), dk},
                    new float[]{0f, 0.45f, 0.6f, 1f}, Shader.TileMode.CLAMP));
            sheen.setShader(new LinearGradient(0, b.top, 0, b.top + b.height() * 0.5f,
                    ThemeRuntime.withAlpha(dp.highlight, Math.round((solid ? 40 : 70) * dp.highlightAlpha)),
                    ThemeRuntime.withAlpha(dp.highlight, 0), Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(@NonNull Canvas c) {
            int save = c.save();
            unscroll(this, c);
            paint(c, getBounds());
            c.restoreToCount(save);
        }

        private void paint(Canvas c, Rect b) {
            if (dp.hard()) {
                // та сама форма, зсунута вправо-вниз, суцільним кольором — поза самою карткою
                c.save();
                c.clipOutPath(shape);
                c.translate(elev, elev);
                c.drawPath(shape, hardShadow);
                c.restore();
                drawOutline(c, b);
                return;
            }
            if (mask != null) {
                float o = elev * 0.75f;
                c.save();
                c.clipOutPath(shape);
                mask.draw(c, b.left, b.top, o, o, dark);
                mask.draw(c, b.left, b.top, -o, -o, light);
                c.restore();
            }
            r.set(b.left + stroke / 2, b.top + stroke / 2, b.right - stroke / 2, b.bottom - stroke / 2);
            float rr = oval ? Math.min(r.width(), r.height()) / 2f : Math.max(0, radius - stroke / 2);
            if (b.height() <= sheenMax) rounded(c, rr, sheen); // на високих картках відблиск вибілював би текст угорі
            rounded(c, rr, edge);
            drawOutline(c, b);
        }

        private void drawOutline(Canvas c, Rect b) {
            if (outlineW <= 0) return;
            float h = outline.getStrokeWidth() / 2f;
            r.set(b.left + h, b.top + h, b.right - h, b.bottom - h);
            float rr = oval ? Math.min(r.width(), r.height()) / 2f : Math.max(0, radius - h);
            rounded(c, rr, outline);
        }

        private void rounded(Canvas c, float rr, Paint p) {
            if (radii == null) { c.drawRoundRect(r, rr, rr, p); return; }
            line.reset();
            line.addRoundRect(r, radii, Path.Direction.CW);
            c.drawPath(line, p);
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(@Nullable ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // Втиснуте поле

    /** Внутрішня тінь від верхнього лівого краю й світла — від нижнього правого. */
    static final class InsetShade extends Drawable {
        private final Paint dark = new Paint(Paint.FILTER_BITMAP_FLAG), light = new Paint(Paint.FILTER_BITMAP_FLAG),
                outline = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float radius, d;
        private final boolean oval, hard;
        private final RectF r = new RectF();
        private final Path clip = new Path();
        @Nullable private Mask mask;

        InsetShade(ThemePack.Depth dp, float radius, boolean oval, float d) {
            this.radius = radius;
            this.oval = oval;
            this.d = d;
            dark.setColor(ThemeRuntime.withAlpha(dp.shadow, Math.min(255, Math.round(255 * dp.inset * 4.5f))));
            light.setColor(ThemeRuntime.withAlpha(dp.highlight, Math.round(255 * dp.highlightAlpha * 0.9f)));
            hard = dp.hard();
            outline.setStyle(Paint.Style.STROKE);
            outline.setStrokeWidth(Math.max(1f, dp.outlineDp * d));
            outline.setColor(dp.outlineColor);
            if (dp.outlineDp <= 0) outline.setAlpha(0);
        }

        @Override
        protected void onBoundsChange(@NonNull Rect b) {
            mask = null;
            if (b.width() <= 0 || b.height() <= 0) return;
            RectF f = new RectF(b);
            float rr = oval ? Math.min(f.width(), f.height()) / 2f : radius;
            clip.reset();
            clip.addRoundRect(f, rr, rr, Path.Direction.CW);
            if (hard) return; // у стилі «hard» поле — просто обвідка
            float blur = Math.min(b.height() * 0.18f, 6 * d);
            try { mask = new Mask(f, rr, null, blur, blur * 2.5f + 4 * d, true); } catch (Throwable ignored) { }
        }

        @Override
        public void draw(@NonNull Canvas c) {
            int save = c.save();
            unscroll(this, c);
            paint(c, getBounds());
            c.restoreToCount(save);
        }

        private void paint(Canvas c, Rect b) {
            if (mask != null) {
                float o = Math.min(b.height() * 0.08f, 3 * d);
                c.save();
                c.clipPath(clip);
                mask.draw(c, b.left, b.top, o, o, dark);
                mask.draw(c, b.left, b.top, -o, -o, light);
                c.restore();
            }
            if (outline.getAlpha() > 0) { // обвідка — поверх внутрішньої тіні
                float h = outline.getStrokeWidth() / 2f;
                r.set(b.left + h, b.top + h, b.right - h, b.bottom - h);
                float rr = oval ? Math.min(r.width(), r.height()) / 2f : Math.max(0, radius - h);
                c.drawRoundRect(r, rr, rr, outline);
            }
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(@Nullable ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
