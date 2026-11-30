package com.linkup.linkupmobile.ui.custom;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.PathParser;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Векторні емодзі та іконки LinkUp — ті самі дані, що й на десктопі (assets/lu/lu-emoji.json, lu-icons.json):
 * однаково виглядають на будь-якому телефоні, на відміну від системних емодзі.
 * {@link #emoji(Context, String)} — кольорова емодзі (поле 64×64), {@link #icon(Context, String, int)} — одноколірний гліф (сітка 24).
 */
public final class LuVector {

    private static final class Layer {
        Path path;
        int color, color2;
        boolean gradient, hasFill;
        Integer stroke;
        float strokeWidth = 3f, opacity = 1f, dx, dy;
        boolean noRotate, roundCap = true;
        Float mirror;
        RectF bounds = new RectF();
        Shader shader;
    }

    private static final class Art {
        final List<Layer> layers = new ArrayList<>();
        float rotate;
    }

    private static final Map<String, Art> EMOJI = new HashMap<>();
    private static final List<String> ORDER = new ArrayList<>();
    private static final Map<String, Path> ICONS = new LinkedHashMap<>();
    private static final Map<String, String> ICON_BY_EMOJI = new HashMap<>();
    private static boolean loaded;

    private LuVector() { }

    private static synchronized void load(Context c) {
        if (loaded) return;
        loaded = true;
        try {
            JSONObject root = new JSONObject(read(c, "lu/lu-emoji.json"));
            JSONArray order = root.getJSONArray("order");
            for (int i = 0; i < order.length(); i++) ORDER.add(order.getString(i));
            JSONObject all = root.getJSONObject("emoji");
            for (java.util.Iterator<String> it = all.keys(); it.hasNext(); ) {
                String k = it.next();
                JSONObject e = all.getJSONObject(k);
                Art art = new Art();
                art.rotate = (float) e.optDouble("rotate", 0);
                JSONArray layers = e.getJSONArray("layers");
                for (int i = 0; i < layers.length(); i++) {
                    Layer l = parse(layers.getJSONObject(i));
                    if (l != null) art.layers.add(l);
                }
                EMOJI.put(key(k), art);
            }
        } catch (Exception e) {
            android.util.Log.w("LuVector", "lu-emoji", e);
        }
        try {
            JSONObject root = new JSONObject(read(c, "lu/lu-icons.json"));
            JSONObject icons = root.getJSONObject("icons");
            for (java.util.Iterator<String> it = icons.keys(); it.hasNext(); ) {
                String name = it.next();
                JSONObject o = icons.getJSONObject(name);
                Path p = PathParser.createPathFromPathData(o.getString("d"));
                if (p == null) continue;
                ICONS.put(name, p);
                String em = o.optString("emoji", "");
                if (!em.isEmpty()) ICON_BY_EMOJI.put(key(em), name);
            }
        } catch (Exception e) {
            android.util.Log.w("LuVector", "lu-icons", e);
        }
    }

    private static Layer parse(JSONObject o) {
        Path p;
        try {
            p = PathParser.createPathFromPathData(o.getString("d"));
        } catch (Exception e) {
            return null;
        }
        if (p == null) return null;
        Layer l = new Layer();
        l.path = p;
        p.computeBounds(l.bounds, true);
        Object f = o.opt("fill");
        if (f instanceof JSONArray) {
            JSONArray a = (JSONArray) f;
            l.gradient = true;
            l.hasFill = true;
            l.color = Color.parseColor(a.optString(0, "#000000"));
            l.color2 = Color.parseColor(a.optString(1, a.optString(0, "#000000")));
            l.shader = new LinearGradient(0, l.bounds.top, 0, l.bounds.bottom, l.color, l.color2, Shader.TileMode.CLAMP);
        } else if (f instanceof String) {
            l.hasFill = true;
            l.color = Color.parseColor((String) f);
        }
        if (o.has("stroke")) l.stroke = Color.parseColor(o.optString("stroke"));
        l.strokeWidth = (float) o.optDouble("sw", 3);
        l.opacity = (float) o.optDouble("opacity", 1);
        l.noRotate = o.optBoolean("norot", false);
        if (o.has("mirror")) l.mirror = (float) o.optDouble("mirror");
        l.dx = (float) o.optDouble("dx", 0);
        l.dy = (float) o.optDouble("dy", 0);
        l.roundCap = !"butt".equals(o.optString("cap", "round"));
        return l;
    }

    private static String read(Context c, String asset) throws Exception {
        try (InputStream in = c.getAssets().open(asset)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return new String(bo.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static String key(String emoji) { return emoji == null ? "" : emoji.replace("️", ""); }

    // ═════════════ Публічне API ═════════════

    /** Реакції в порядку панелі (як на десктопі). */
    public static List<String> reactions(Context c) {
        load(c);
        return Collections.unmodifiableList(ORDER);
    }

    public static boolean hasEmoji(Context c, String emoji) {
        load(c);
        return EMOJI.containsKey(key(emoji));
    }

    /** Іконка LinkUp, що відповідає емодзі (🔒 → lock), або null. */
    @Nullable
    public static String iconForEmoji(Context c, String emoji) {
        load(c);
        return ICON_BY_EMOJI.get(key(emoji));
    }

    /** Варіанти емодзі-статусу — як ProfileDecor.statusChoices на десктопі. */
    public static List<String> statusChoices(Context c) {
        load(c);
        List<String> out = new ArrayList<>(ORDER);
        String[] extra = {"⭐", "🌙", "☀️", "🚀", "🎵", "☕", "🌿", "⚡", "💎", "🌸", "🐾", "❄️", "✈️", "📚", "🎁", "🎧"};
        for (String e : extra) if (iconForEmoji(c, e) != null && !out.contains(e)) out.add(e);
        return out;
    }

    /** Кольорова емодзі LinkUp (null — такої немає). Розмір задається setBounds. */
    @Nullable
    public static Drawable emoji(Context c, String emoji) {
        load(c);
        Art a = EMOJI.get(key(emoji));
        return a != null ? new EmojiDrawable(a) : null;
    }

    /** Одноколірна іконка LinkUp (null — такої немає). */
    @Nullable
    public static Drawable icon(Context c, String name, int color) {
        load(c);
        Path p = ICONS.get(name);
        return p != null ? new IconDrawable(p, color) : null;
    }

    /**
     * Емодзі-статус біля імені: власна емодзі, інакше іконка LinkUp у кольорі tint, інакше null
     * (тоді лишається системна емодзі текстом).
     */
    @Nullable
    public static Drawable status(Context c, String emoji, int tint) {
        Drawable d = emoji(c, emoji);
        if (d != null) return d;
        String icon = iconForEmoji(c, emoji);
        return icon != null ? icon(c, icon, tint) : null;
    }

    // ═════════════ Малювання ═════════════

    private static final class EmojiDrawable extends Drawable {
        private final Art art;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int alpha = 255;

        EmojiDrawable(Art a) {
            art = a;
            fill.setStyle(Paint.Style.FILL);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(@NonNull Canvas c) {
            android.graphics.Rect b = getBounds();
            if (b.isEmpty()) return;
            float k = Math.min(b.width(), b.height()) / 64f;
            c.save();
            c.translate(b.left + (b.width() - 64 * k) / 2f, b.top + (b.height() - 64 * k) / 2f);
            c.scale(k, k);
            for (Layer l : art.layers) {
                c.save();
                if (art.rotate != 0 && !l.noRotate) c.rotate(art.rotate, 32, 32);
                if (l.mirror != null) { c.translate(2 * l.mirror, 0); c.scale(-1, 1); }
                if (l.dx != 0 || l.dy != 0) c.translate(l.dx, l.dy);
                int a = Math.round(alpha * l.opacity);
                if (l.hasFill) {
                    if (l.gradient) {
                        // вертикальний градієнт по межах шару (як LinearGradient 0,0→0,1 proportional у JavaFX)
                        fill.setShader(l.shader);
                        fill.setColor(Color.BLACK);
                    } else {
                        fill.setShader(null);
                        fill.setColor(l.color);
                    }
                    fill.setAlpha(a);
                    c.drawPath(l.path, fill);
                }
                if (l.stroke != null) {
                    stroke.setColor(l.stroke);
                    stroke.setAlpha(a);
                    stroke.setStrokeWidth(l.strokeWidth);
                    stroke.setStrokeCap(l.roundCap ? Paint.Cap.ROUND : Paint.Cap.BUTT);
                    c.drawPath(l.path, stroke);
                }
                c.restore();
            }
            c.restore();
        }

        @Override public void setAlpha(int a) { alpha = a; invalidateSelf(); }
        @Override public void setColorFilter(@Nullable ColorFilter cf) { fill.setColorFilter(cf); stroke.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return 64; }
        @Override public int getIntrinsicHeight() { return 64; }
    }

    private static final class IconDrawable extends Drawable {
        private final Path path;
        private final Path scaled = new Path();
        private final Matrix m = new Matrix();
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        IconDrawable(Path path, int color) {
            this.path = path;
            p.setColor(color);
        }

        @Override
        protected void onBoundsChange(@NonNull android.graphics.Rect b) {
            float k = Math.min(b.width(), b.height()) / 24f;
            m.setScale(k, k);
            m.postTranslate(b.left + (b.width() - 24 * k) / 2f, b.top + (b.height() - 24 * k) / 2f);
            path.transform(m, scaled);
        }

        @Override public void draw(@NonNull Canvas c) { c.drawPath(scaled, p); }
        @Override public void setAlpha(int a) { p.setAlpha(a); invalidateSelf(); }
        @Override public void setColorFilter(@Nullable ColorFilter cf) { p.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return 24; }
        @Override public int getIntrinsicHeight() { return 24; }
    }
}
