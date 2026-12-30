package com.linkup.linkupmobile.utils;

import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RecordingCanvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;

import com.linkup.linkupmobile.R;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Матове скло (як панелі в iOS): шапки, поле вводу й меню показують розмитий і трохи насичений
 * вміст, що проїжджає під ними, під напівпрозорим тоном теми.
 *
 * Як працює (Android 12+): перед кожним кадром ділянку екрана під панеллю (з полями на радіус розмиття)
 * записуємо в окремий RenderNode зі зменшенням у {@link #ds} разів — готові списки відображення
 * дочірніх view просто перевикористовуються, нічого не малюється в бітмапи. На вузол навішено
 * RenderEffect (насиченість + розмиття), а фон панелі малює цей вузол, розтягнутий назад, і тон зверху.
 * Самі скляні панелі (і їхні предки) при записі пропускаються, тож циклів «скло в склі» немає.
 *
 * Нижче Android 12 або коли ефект вимкнено в Оформленні — панелі мають звичайне непрозоре тло.
 */
public final class Glass {

    public static final String PREF = "glass_fx";
    private static int version;
    private static final Map<View, Handle> ALL = new WeakHashMap<>();

    private Glass() { }

    public static boolean supported() { return Build.VERSION.SDK_INT >= 31; }

    /** Увімкнено в налаштуваннях (за замовчуванням — так, окрім зовсім слабких телефонів). */
    public static boolean wanted(Context c) { return AppPrefs.bool(c, PREF, !Perf.isVeryLow(c)); }

    public static boolean enabled(Context c) {
        // тестовий редизайн — без скла: суцільні панелі й шторки
        return supported() && wanted(c) && !DesignConcept.enabled(c);
    }

    /** Перемикач з Оформлення: усі панелі перемикаються на наступному кадрі свого вікна. */
    public static void setEnabled(Context c, boolean on) {
        AppPrefs.put(c, PREF, on);
        version++;
        for (Handle h : ALL.values()) {
            if (h != null && h.target.isAttachedToWindow()) h.target.invalidate();
        }
    }

    // Діалоги й шторки

    /**
     * Скло для діалогу/шторки: усе під вікном розмивається (системне розмиття за вікном, Android 12+),
     * затемнення легше. Розмиття наростає разом із появою вікна. Повертає той самий діалог.
     */
    public static <T extends Dialog> T dialog(T d) {
        if (dialogBlur(d)) d.getWindow().getDecorView().post(() -> animateBlur(d.getWindow(), 0f, 1f));
        return d;
    }

    /** Чи вийде розмиття за вікном діалогу (ефект увімкнено, а система не вимкнула розмиття, напр., в енергозбереженні). */
    public static boolean canBlurDialogs(Context c) {
        if (!enabled(c)) return false;
        try {
            WindowManager wm = c.getSystemService(WindowManager.class);
            return wm != null && wm.isCrossWindowBlurEnabled();
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean dialogBlur(Dialog d) {
        if (d == null || d.getWindow() == null || !canBlurDialogs(d.getContext())) return false;
        try {
            Window w = d.getWindow();
            w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND | WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.setBlurBehindRadius(0);
            lp.dimAmount = LuTheme.isDark(d.getContext()) ? 0.34f : 0.16f;
            w.setAttributes(lp);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void animateBlur(Window w, float from, float to) {
        float full = 26f * w.getContext().getResources().getDisplayMetrics().density;
        ValueAnimator va = ValueAnimator.ofFloat(from, to);
        va.setDuration(Motion.NORMAL);
        va.setInterpolator(Motion.DECEL);
        va.addUpdateListener(an -> {
            try {
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.setBlurBehindRadius(Math.round(full * (float) an.getAnimatedValue()));
                w.setAttributes(lp);
            } catch (Throwable ignored) { }
        });
        va.start();
    }

    /** Тло шторки: напівпрозоре, бо під нею вже розмитий екран; без скла — звичайне непрозоре. */
    public static Drawable sheetBackground(Context c, boolean frosted, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        int base = c.getColor(R.color.lu_card);
        g.setColor(frosted ? ((base & 0x00FFFFFF) | (LuTheme.isDark(c) ? 0xC7000000 : 0xBF000000)) : base);
        g.setCornerRadii(new float[]{radiusPx, radiusPx, radiusPx, radiusPx, 0, 0, 0, 0});
        g.setStroke(Math.max(1, Math.round(c.getResources().getDisplayMetrics().density)),
                c.getColor(R.color.lu_card_edge));
        return g;
    }

    // Шторки й меню всередині вікна

    /** Розмиття під шторками/меню: потрібен Android 12+, увімкнене скло й не слабкий телефон (розмиття всього екрана). */
    public static boolean canBackdrop(Context c) { return enabled(c) && !Perf.isLowEnd(c); }

    private static final List<Backdrop> BACKDROPS = new ArrayList<>();
    private static final Map<View, Float> BLURRED = new WeakHashMap<>();

    /**
     * Затемнення шторки чи меню (чорний view у корені вікна): поки воно видиме, усе під шторкою
     * розмивається — сильніше чи слабше разом із прозорістю затемнення (відкриття, закриття, свайп).
     * maxAlpha — до якої прозорості затемнення анімується, коли шторка відкрита повністю.
     */
    public static void backdrop(View dim, float maxAlpha) {
        if (dim == null || !canBackdrop(dim.getContext())) return;
        // під затемненням тепер ще й розмиття — саме затемнення легше
        dim.setBackgroundColor(LuTheme.isDark(dim.getContext()) ? 0xB3000000 : 0x8C000000);
        new Backdrop(dim, null, maxAlpha);
    }

    /**
     * Те саме для панелі всередині розмітки (напр., пошук поверх головного): розмиваються сестринські
     * view у host, що лежать під панеллю; прозорість панелі — це сила розмиття.
     */
    public static boolean backdropIn(View panel, ViewGroup host, float maxAlpha) {
        if (panel == null || host == null || !canBackdrop(panel.getContext())) return false;
        new Backdrop(panel, host, maxAlpha);
        return true;
    }

    /** Тло шторки/меню напівпрозоре, коли під ним розмитий екран. Повертає той самий drawable. */
    public static <D extends Drawable> D frost(Context c, D d) {
        if (d == null || !canBackdrop(c)) return d;
        int fa = LuTheme.isDark(c) ? 0xCC : 0xC2;
        if (d instanceof GradientDrawable) {
            GradientDrawable g = (GradientDrawable) d;
            ColorStateList cs = g.getColor();
            if (cs != null) {
                int col = cs.getDefaultColor();
                if ((col >>> 24) > fa) g.setColor((col & 0x00FFFFFF) | (fa << 24));
            }
        }
        return d;
    }

    static final class Backdrop implements ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
        final View dim;
        final float max;
        final ViewGroup host;
        float k;
        ViewTreeObserver vto;
        ViewGroup decor;

        Backdrop(View dim, ViewGroup host, float max) {
            this.dim = dim;
            this.host = host;
            this.max = Math.max(0.05f, max);
            dim.addOnAttachStateChangeListener(this);
            if (dim.isAttachedToWindow()) onViewAttachedToWindow(dim);
        }

        @Override public void onViewAttachedToWindow(View v) {
            View r = host != null ? host : v.getRootView();
            decor = r instanceof ViewGroup ? (ViewGroup) r : null;
            vto = v.getViewTreeObserver();
            vto.addOnPreDrawListener(this);
            if (!BACKDROPS.contains(this)) BACKDROPS.add(this);
        }

        @Override public void onViewDetachedFromWindow(View v) {
            if (vto != null && vto.isAlive()) vto.removeOnPreDrawListener(this);
            vto = null;
            BACKDROPS.remove(this);
            k = 0;
            refresh(decor);
        }

        @Override public boolean onPreDraw() {
            float nk = dim.getVisibility() == View.VISIBLE ? Math.max(0f, Math.min(1f, dim.getAlpha() / max)) : 0f;
            if (Math.abs(nk - k) > 0.008f || (nk == 0f) != (k == 0f)) {
                k = nk;
                refresh(decor);
            }
            return true;
        }

        /** Номер шару вікна (дитини decor), у якому лежить ця шторка. */
        int layer() {
            View v = dim;
            while (v.getParent() instanceof View && v.getParent() != decor) v = (View) v.getParent();
            return decor != null ? decor.indexOfChild(v) : -1;
        }
    }

    /** Кожен шар вікна розмивається найсильнішою з шторок, що лежать над ним. */
    private static void refresh(ViewGroup decor) {
        if (decor == null || Build.VERSION.SDK_INT < 31) return;
        float full = 22f * decor.getResources().getDisplayMetrics().density;
        for (int i = 0; i < decor.getChildCount(); i++) {
            View ch = decor.getChildAt(i);
            float k = 0f;
            for (Backdrop b : BACKDROPS) {
                if (b.decor == decor && b.layer() > i) k = Math.max(k, b.k);
            }
            float r = Math.round(full * k * 2f) / 2f;
            Float was = BLURRED.get(ch);
            if (r < 0.5f) {
                if (was != null) { ch.setRenderEffect(null); BLURRED.remove(ch); }
            } else if (was == null || was != r) {
                ch.setRenderEffect(RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP));
                BLURRED.put(ch, r);
            }
        }
    }

    // Стиль панелі

    public static final class Style {
        int tint, fallback, edge, activeEdge;
        float radiusDp = 24f;
        float[] corners = new float[8]; // px, як у Path.addRoundRect
        boolean edgeBottomOnly;
        float saturation = 1.6f;

        /** tint — напівпрозорий тон поверх розмиття; fallback — колір, коли скла немає (знімки, програмне малювання). */
        public Style(int tint, int fallback) {
            this.tint = tint;
            this.fallback = fallback;
        }

        public Style blur(float dp) { radiusDp = dp; return this; }

        public Style corners(float tl, float tr, float br, float bl) {
            corners = new float[]{tl, tl, tr, tr, br, br, bl, bl};
            return this;
        }

        public Style corners(float all) { return corners(all, all, all, all); }

        /** Тонкий контур (edge) і, за бажанням, акцентний контур у стані activated (поле вводу у фокусі). */
        public Style edge(int edge, int activeEdge) { this.edge = edge; this.activeEdge = activeEdge; return this; }

        /** Лише волосяна лінія знизу (для панелей на всю ширину). */
        public Style hairline(int color) { this.edge = color; this.edgeBottomOnly = true; return this; }

        public Style saturation(float s) { saturation = s; return this; }
    }

    /** Що зробити, коли ефект вмикають/вимикають: за замовчуванням — поміняти тло панелі. */
    public interface OnToggle { void onToggle(boolean on); }

    /**
     * Підключити скло до панелі. source — що вважається «під панеллю» (зазвичай увесь вміст вікна);
     * toggle == null — тло панелі саме міняється між склом і тим, що було в розмітці.
     */
    public static Handle attach(View target, View source, Style style, OnToggle toggle) {
        Handle old = ALL.get(target);
        if (old != null) old.release();
        Handle h = new Handle(target, source, style, toggle);
        ALL.put(target, h);
        h.sync();
        return h;
    }

    public static Handle of(View target) { return ALL.get(target); }

    // Панель

    public static final class Handle implements ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
        final View target;
        View source;
        View solo;
        final Style style;
        final OnToggle toggle;
        final Drawable original;
        final GlassDrawable drawable;
        Object node; // RenderNode (API 29+), тримаємо як Object, щоб клас вантажився і на старих версіях
        int seen = -1;
        boolean on, recorded, applied;
        float ds;
        int marginPx;
        ViewTreeObserver vto;
        AlphaFn alphaFn;

        Handle(View target, View source, Style style, OnToggle toggle) {
            this.target = target;
            this.source = source;
            this.style = style;
            this.toggle = toggle;
            this.original = target.getBackground();
            this.drawable = new GlassDrawable(this);
            float d = target.getResources().getDisplayMetrics().density;
            ds = Perf.isLowEnd(target.getContext()) ? 4f : 3f;
            marginPx = Math.round(style.radiusDp * d);
            target.addOnAttachStateChangeListener(this);
            if (target.isAttachedToWindow()) onViewAttachedToWindow(target);
        }

        /** Скло на цьому екрані зараз працює (а не непрозоре тло). */
        public boolean on() { return on; }

        public Drawable drawable() { return drawable; }

        public Drawable original() { return original; }

        /** Серед дітей solo малюємо лише ту гілку, де лежить панель (напр., лише свою сторінку налаштувань). */
        public Handle solo(View parent) { solo = parent; return this; }

        /** Прозорість скла за станом екрана (напр., з'являється, коли вміст поїхав під шапку). */
        public interface AlphaFn { int alpha(); }

        public Handle alpha(AlphaFn fn) { alphaFn = fn; return this; }

        public void release() {
            target.removeOnAttachStateChangeListener(this);
            onViewDetachedFromWindow(target);
        }

        @Override public void onViewAttachedToWindow(View v) {
            if (vto != null && vto.isAlive()) vto.removeOnPreDrawListener(this);
            vto = v.getViewTreeObserver();
            vto.addOnPreDrawListener(this);
            ALL.put(target, this);
        }

        @Override public void onViewDetachedFromWindow(View v) {
            if (vto != null && vto.isAlive()) vto.removeOnPreDrawListener(this);
            vto = null;
            if (ALL.get(target) == this) ALL.remove(target); // значення тримає ключ — без цього вікно не звільниться
        }

        /** Увімкнули/вимкнули в налаштуваннях — міняємо тло. */
        void sync() {
            if (seen == version && applied) return;
            seen = version;
            boolean want = enabled(target.getContext());
            if (applied && want == on) return;
            applied = true;
            on = want;
            if (toggle != null) toggle.onToggle(on);
            else {
                int pl = target.getPaddingLeft(), pt = target.getPaddingTop(), pr = target.getPaddingRight(), pb = target.getPaddingBottom();
                target.setBackground(on ? drawable : original);
                target.setPadding(pl, pt, pr, pb);
            }
            target.invalidate();
        }

        @Override public boolean onPreDraw() {
            sync();
            if (alphaFn != null) drawable.setAlpha(Math.max(0, Math.min(255, alphaFn.alpha())));
            if (on) {
                try { record(); } catch (Throwable ignored) { }
            }
            return true;
        }

        private void record() {
            if (Build.VERSION.SDK_INT < 31) return;
            View t = target;
            if (!t.isAttachedToWindow() || !t.isShown() || t.getWidth() == 0 || drawable.alpha == 0) return;
            View src = source != null ? source : t.getRootView().findViewById(android.R.id.content);
            if (src == null || !src.isAttachedToWindow()) return;
            Rect b = drawable.getBounds();
            if (b.isEmpty()) b = new Rect(0, 0, t.getWidth(), t.getHeight());
            int[] tl = new int[2], sl = new int[2];
            t.getLocationInWindow(tl);
            src.getLocationInWindow(sl);
            float x = tl[0] - sl[0] + b.left - marginPx, y = tl[1] - sl[1] + b.top - marginPx;
            int w = b.width() + 2 * marginPx, h = b.height() + 2 * marginPx;
            int nw = Math.max(1, (int) Math.ceil(w / ds)), nh = Math.max(1, (int) Math.ceil(h / ds));

            // що пропускаємо: усі скляні панелі цього вікна; через їхніх предків ідемо вручну
            View root = t.getRootView();
            Set<View> skip = new HashSet<>(), anc = new HashSet<>(), path = new HashSet<>();
            for (Handle o : ALL.values()) {
                if (o == null || o.target.getRootView() != root) continue;
                skip.add(o.target);
                for (ViewParent p = o.target.getParent(); p instanceof View; p = p.getParent()) {
                    anc.add((View) p);
                    if (o == this) path.add((View) p);
                    if (p == src) break;
                }
            }
            anc.add(src);

            RenderNode n = (RenderNode) node;
            boolean first = n == null;
            if (first) {
                n = new RenderNode("lu_glass");
                node = n;
                float r = Math.max(1f, marginPx / ds);
                ColorMatrix cm = new ColorMatrix();
                cm.setSaturation(style.saturation);
                n.setRenderEffect(RenderEffect.createChainEffect(
                        RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(cm)),
                        RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)));
            }
            n.setPosition(0, 0, nw, nh);
            RecordingCanvas rc = n.beginRecording(nw, nh);
            try {
                rc.drawColor(style.fallback | 0xFF000000);
                rc.scale(1f / ds, 1f / ds);
                rc.translate(-x, -y);
                drawTree(rc, src, skip, anc, path, solo);
            } finally {
                n.endRecording();
            }
            n.setAlpha(drawable.alpha / 255f);
            if (!recorded) { recorded = true; t.invalidate(); }
        }
    }

    /** Малюємо дерево view, оминаючи скляні панелі: предків панелей розбираємо вручну, решту — готовими списками. */
    private static void drawTree(Canvas c, View v, Set<View> skip, Set<View> anc, Set<View> path, View solo) {
        if (skip.contains(v)) return;
        if (!anc.contains(v) || !(v instanceof ViewGroup)) {
            try { v.draw(c); } catch (Throwable ignored) { }
            return;
        }
        ViewGroup g = (ViewGroup) v;
        Drawable bg = v.getBackground();
        if (bg != null) {
            if (bg.getBounds().isEmpty()) bg.setBounds(0, 0, v.getWidth(), v.getHeight());
            bg.draw(c);
        }
        int save = c.save();
        c.translate(-v.getScrollX(), -v.getScrollY());
        for (int i = 0, n = g.getChildCount(); i < n; i++) {
            View ch = g.getChildAt(i);
            if (ch.getVisibility() != View.VISIBLE) continue;
            if (v == solo && !path.contains(ch)) continue;
            float a = ch.getAlpha();
            if (a <= 0.004f) continue;
            int s = c.save();
            c.translate(ch.getLeft(), ch.getTop());
            Matrix m = ch.getMatrix();
            if (!m.isIdentity()) c.concat(m);
            Rect cb = ch.getClipBounds();
            if (cb != null) c.clipRect(cb);
            if (a < 0.996f) c.saveLayerAlpha(0, 0, ch.getWidth(), ch.getHeight(), Math.round(a * 255));
            drawTree(c, ch, skip, anc, path, solo);
            c.restoreToCount(s);
        }
        c.restoreToCount(save);
    }

    // Тло панелі

    static final class GlassDrawable extends Drawable {
        final Handle h;
        final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path = new Path();
        final RectF rf = new RectF();
        int alpha = 255;
        boolean active;

        GlassDrawable(Handle h) {
            this.h = h;
            stroke.setStyle(Paint.Style.STROKE);
        }

        @Override protected void onBoundsChange(Rect b) {
            path.reset();
            rf.set(b);
            path.addRoundRect(rf, h.style.corners, Path.Direction.CW);
        }

        @Override public void draw(Canvas c) {
            if (alpha == 0) return;
            Rect b = getBounds();
            Style st = h.style;
            float d = h.target.getResources().getDisplayMetrics().density;
            boolean glass = c.isHardwareAccelerated() && h.node != null && Build.VERSION.SDK_INT >= 31;
            int s = c.save();
            c.clipPath(path);
            if (glass) {
                int s2 = c.save();
                c.translate(b.left - h.marginPx, b.top - h.marginPx);
                c.scale(h.ds, h.ds);
                c.drawRenderNode((RenderNode) h.node);
                c.restoreToCount(s2);
                tint.setColor(st.tint);
            } else {
                tint.setColor(st.fallback);
            }
            tint.setAlpha(Math.round(tint.getAlpha() * alpha / 255f));
            c.drawRect(b, tint);
            c.restoreToCount(s);
            int ec = active && st.activeEdge != 0 ? st.activeEdge : st.edge;
            if (ec != 0) {
                stroke.setColor(ec);
                stroke.setAlpha(Math.round(stroke.getAlpha() * alpha / 255f));
                float sw = Math.max(1f, (active ? 1.5f : 1f) * d);
                stroke.setStrokeWidth(sw);
                if (st.edgeBottomOnly) {
                    c.drawLine(b.left, b.bottom - sw / 2f, b.right, b.bottom - sw / 2f, stroke);
                } else {
                    int s3 = c.save();
                    c.clipPath(path);
                    stroke.setStrokeWidth(sw * 2f); // половина лінії — всередині фігури
                    c.drawPath(path, stroke);
                    c.restoreToCount(s3);
                }
            }
        }

        @Override public boolean isStateful() { return h.style.activeEdge != 0; }

        @Override protected boolean onStateChange(int[] state) {
            boolean a = false;
            for (int x : state) if (x == android.R.attr.state_activated) a = true;
            if (a == active) return false;
            active = a;
            invalidateSelf();
            return true;
        }

        @Override public void getOutline(Outline o) {
            Rect b = getBounds();
            float[] r = h.style.corners;
            boolean same = r[0] == r[2] && r[2] == r[4] && r[4] == r[6];
            if (same) o.setRoundRect(b, r[0]);
            else if (Build.VERSION.SDK_INT >= 30) o.setPath(path);
            else o.setRect(b);
            o.setAlpha(0f); // скло без тіні: крізь напівпрозору панель тінь виглядала б брудною плямою
        }

        @Override public void setAlpha(int a) {
            if (a == alpha) return;
            alpha = a;
            if (h.node != null && Build.VERSION.SDK_INT >= 31) ((RenderNode) h.node).setAlpha(a / 255f);
            invalidateSelf();
        }

        @Override public int getAlpha() { return alpha; }

        @Override public void setColorFilter(ColorFilter cf) { }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
