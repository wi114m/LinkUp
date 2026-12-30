package com.linkup.linkupmobile.ui.chat;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.Patterns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.bumptech.glide.Glide;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.utils.AppPrefs;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Прев'ю посилання під текстом повідомлення: сайт, заголовок, опис і картинка (Open Graph).
 * Сторінку читає сам телефон (сервер LinkUp не задіяний): лише початок HTML, до 256 КБ, без cookies й авторизації.
 * Результат кешується в пам'яті й у кеш-теці на 3 дні; невдалі спроби — теж (щоб не стукати щоразу).
 * Вимикається в Оформленні → Чат; у секретних чатах не працює.
 */
public final class LinkPreview {

    public static final String PREF = "link_previews";
    private static final long TTL = TimeUnit.DAYS.toMillis(3);
    private static final int MAX_BYTES = 256 * 1024;
    private static final Pattern META = Pattern.compile("<meta\\s[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ATTR = Pattern.compile("([a-zA-Z:_-]+)\\s*=\\s*(\"([^\"]*)\"|'([^']*)')");
    private static final Pattern TITLE = Pattern.compile("<title[^>]*>([^<]{1,300})</title>", Pattern.CASE_INSENSITIVE);
    private static final Pattern CHARSET = Pattern.compile("charset=[\"']?([A-Za-z0-9_-]+)", Pattern.CASE_INSENSITIVE);

    static final class Data {
        String site, title, desc, image;
        boolean empty() { return TextUtils.isEmpty(title) && TextUtils.isEmpty(desc); }
    }

    private static final LruCache<String, Data> MEM = new LruCache<>(120);
    private static final Map<String, List<Runnable>> LOADING = new HashMap<>();
    private static final Set<String> FAILED = new HashSet<>();
    private static final ExecutorService IO = Executors.newFixedThreadPool(2);
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static OkHttpClient http;

    private LinkPreview() { }

    public static boolean enabled(Context c) { return AppPrefs.bool(c, PREF, true); }

    /** Перше посилання в тексті (http/https) або null. */
    static String firstUrl(String text) {
        if (text == null || text.length() < 8) return null;
        Matcher m = Patterns.WEB_URL.matcher(text);
        while (m.find()) {
            String u = m.group();
            String low = u.toLowerCase(Locale.ROOT);
            if (low.startsWith("http://") || low.startsWith("https://")) return u;
            if (low.startsWith("www.")) return "https://" + u;
        }
        return null;
    }

    /**
     * Прев'ю в бульбашці (або прибрати його). Викликати після того, як текст уже поставлено.
     * @param allowed чи можна в цьому чаті (не секретний) і чи увімкнено в налаштуваннях
     */
    public static void bind(ViewGroup bubble, String text, boolean mine, boolean allowed) {
        View old = findLink(bubble);
        String url = allowed ? firstUrl(text) : null;
        if (url == null) {
            if (old != null) old.setVisibility(View.GONE);
            return;
        }
        LinearLayout card = old instanceof LinearLayout ? (LinearLayout) old : create(bubble);
        card.setTag(R.id.lu_link_url, url);
        Data d = MEM.get(url);
        if (d == null && !FAILED.contains(url)) d = readDisk(bubble.getContext(), url);
        if (d != null) {
            fill(card, d, url, mine);
            return;
        }
        card.setVisibility(View.GONE);
        if (FAILED.contains(url)) return;
        load(bubble.getContext().getApplicationContext(), url, () -> {
            if (!url.equals(card.getTag(R.id.lu_link_url))) return; // рядок уже показує інше повідомлення
            Data got = MEM.get(url);
            if (got != null) fill(card, got, url, mine);
        });
    }

    private static View findLink(ViewGroup bubble) {
        for (int i = 0; i < bubble.getChildCount(); i++) if ("link".equals(bubble.getChildAt(i).getTag())) return bubble.getChildAt(i);
        return null;
    }

    private static LinearLayout create(ViewGroup bubble) {
        Context c = bubble.getContext();
        float d = c.getResources().getDisplayMetrics().density;
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setTag("link");
        card.setPadding(Math.round(11 * d), Math.round(7 * d), Math.round(10 * d), Math.round(9 * d));
        TextView site = new TextView(c), title = new TextView(c), desc = new TextView(c);
        site.setTextSize(12.5f);
        site.setTypeface(LuFont.bold());
        site.setSingleLine(true);
        site.setEllipsize(TextUtils.TruncateAt.END);
        title.setTextSize(14f);
        title.setTypeface(LuFont.bold());
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        desc.setTextSize(13f);
        desc.setMaxLines(3);
        desc.setEllipsize(TextUtils.TruncateAt.END);
        desc.setLineSpacing(0, 1.05f);
        ImageView img = new ImageView(c);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        final float r = 10 * d;
        img.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); }
        });
        img.setClipToOutline(true);
        card.addView(site, new LinearLayout.LayoutParams(-1, -2));
        card.addView(title, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
        dl.topMargin = Math.round(1 * d);
        card.addView(desc, dl);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-1, Math.round(140 * d));
        il.topMargin = Math.round(7 * d);
        card.addView(img, il);
        // перед кнопками бота (вони мають лишатись останньою дитиною бульбашки)
        int at = bubble.getChildCount();
        if (at > 0 && "kb".equals(bubble.getChildAt(at - 1).getTag())) at--;
        bubble.addView(card, at);
        card.setOnLongClickListener(v -> bubble.performLongClick());
        return card;
    }

    private static void fill(LinearLayout card, Data d, String url, boolean mine) {
        Context c = card.getContext();
        if (!alive(c)) return; // прев'ю довантажилось, коли екран чату вже закрили — Glide на знищеному вікні падає
        if (d.empty()) { card.setVisibility(View.GONE); return; }
        card.setVisibility(View.VISIBLE);
        float dp = c.getResources().getDisplayMetrics().density;
        int accent = LuTheme.accent(c);
        // смужка ліворуч + легкий фон — як у Telegram
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(9 * dp);
        bg.setColor(mine ? 0x24FFFFFF : (accent & 0x00FFFFFF) | 0x16000000);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{bg, stripe(mine ? 0xE6FFFFFF : accent, dp)});
        ld.setLayerWidth(1, Math.round(3 * dp));
        ld.setLayerGravity(1, Gravity.START | Gravity.FILL_VERTICAL);
        card.setBackground(ld);
        TextView site = (TextView) card.getChildAt(0), title = (TextView) card.getChildAt(1), desc = (TextView) card.getChildAt(2);
        ImageView img = (ImageView) card.getChildAt(3);
        String host = d.site != null && !d.site.isEmpty() ? d.site : Uri.parse(url).getHost();
        if (host != null && host.startsWith("www.")) host = host.substring(4);
        site.setText(host);
        site.setTextColor(mine ? 0xFFFFFFFF : accent);
        title.setText(d.title);
        title.setVisibility(TextUtils.isEmpty(d.title) ? View.GONE : View.VISIBLE);
        title.setTextColor(mine ? 0xFFFFFFFF : c.getColor(R.color.lu_text_primary));
        desc.setText(d.desc);
        desc.setVisibility(TextUtils.isEmpty(d.desc) ? View.GONE : View.VISIBLE);
        desc.setTextColor(mine ? 0xD9FFFFFF : c.getColor(R.color.lu_text_secondary));
        if (TextUtils.isEmpty(d.image)) {
            Glide.with(c).clear(img);
            img.setVisibility(View.GONE);
        } else {
            img.setVisibility(View.VISIBLE);
            Glide.with(c).load(d.image).centerCrop().into(img);
        }
        card.setOnClickListener(v -> {
            try {
                v.getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) { }
        });
    }

    /** Вікно, якому належить картка, ще живе (не закривається й не знищене). */
    private static boolean alive(Context c) {
        while (c instanceof ContextWrapper && !(c instanceof Activity))
            c = ((ContextWrapper) c).getBaseContext();
        if (!(c instanceof Activity)) return true;
        Activity a = (Activity) c;
        return !a.isFinishing() && !a.isDestroyed();
    }

    private static GradientDrawable stripe(int color, float dp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(2 * dp);
        return g;
    }

    // Завантаження

    private static void load(Context app, String url, Runnable done) {
        List<Runnable> waiting = LOADING.get(url);
        if (waiting != null) { waiting.add(done); return; }
        waiting = new ArrayList<>();
        waiting.add(done);
        LOADING.put(url, waiting);
        IO.execute(() -> {
            Data d = fetch(url);
            UI.post(() -> {
                List<Runnable> ws = LOADING.remove(url);
                if (d == null || d.empty()) FAILED.add(url);
                Data keep = d != null ? d : new Data();
                MEM.put(url, keep);
                IO.execute(() -> writeDisk(app, url, keep));
                if (ws != null) for (Runnable r : ws) r.run();
            });
        });
    }

    private static synchronized OkHttpClient client() {
        if (http == null) {
            // окремий клієнт: без токенів LinkUp, короткі тайм-аути
            http = EdgeClient.files().newBuilder()
                    .connectTimeout(6, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS)
                    .followRedirects(true).followSslRedirects(true).build();
        }
        return http;
    }

    private static Data fetch(String url) {
        Request req = new Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android) LinkUpPreview/1.0")
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", Locale.getDefault().toLanguageTag() + ",en;q=0.7")
                .build();
        try (Response r = client().newCall(req).execute()) {
            ResponseBody b = r.body();
            if (!r.isSuccessful() || b == null) return null;
            String type = r.header("Content-Type", "");
            String finalUrl = r.request().url().toString();
            if (type != null && type.startsWith("image/")) { // посилання прямо на картинку
                Data d = new Data();
                d.title = Uri.parse(finalUrl).getLastPathSegment();
                d.image = finalUrl;
                return d;
            }
            if (type != null && !type.isEmpty() && !type.contains("html")) return null;
            byte[] buf = new byte[MAX_BYTES];
            int n = 0, k;
            InputStream in = b.byteStream();
            while (n < buf.length && (k = in.read(buf, n, buf.length - n)) > 0) {
                n += k;
                if (new String(buf, Math.max(0, n - k - 8), Math.min(n, k + 8), StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT).contains("</head>")) break;
            }
            Charset cs = StandardCharsets.UTF_8;
            Matcher cm = CHARSET.matcher(type != null ? type : "");
            if (!cm.find()) cm = CHARSET.matcher(new String(buf, 0, Math.min(n, 4096), StandardCharsets.ISO_8859_1));
            else cm.reset();
            if (cm.find()) try { cs = Charset.forName(cm.group(1)); } catch (Exception ignored) { }
            return parse(new String(buf, 0, n, cs), finalUrl);
        } catch (Exception e) {
            return null;
        }
    }

    static Data parse(String html, String base) {
        Map<String, String> meta = new HashMap<>();
        Matcher m = META.matcher(html);
        while (m.find()) {
            String key = null, content = null;
            Matcher a = ATTR.matcher(m.group());
            while (a.find()) {
                String n = a.group(1).toLowerCase(Locale.ROOT);
                String v = a.group(3) != null ? a.group(3) : a.group(4);
                if (n.equals("property") || n.equals("name")) key = v.toLowerCase(Locale.ROOT);
                else if (n.equals("content")) content = v;
            }
            if (key != null && content != null && !meta.containsKey(key)) meta.put(key, unescape(content).trim());
        }
        Data d = new Data();
        d.site = first(meta, "og:site_name", "application-name");
        d.title = first(meta, "og:title", "twitter:title");
        if (d.title == null) {
            Matcher t = TITLE.matcher(html);
            if (t.find()) d.title = unescape(t.group(1)).trim();
        }
        d.desc = first(meta, "og:description", "twitter:description", "description");
        String img = first(meta, "og:image", "og:image:url", "twitter:image", "twitter:image:src");
        if (img != null) {
            try { img = URI.create(base).resolve(img.replace(" ", "%20")).toString(); } catch (Exception ignored) { img = null; }
            if (img != null && !img.startsWith("http")) img = null;
        }
        d.image = img;
        if (d.title != null && d.title.length() > 200) d.title = d.title.substring(0, 200);
        if (d.desc != null && d.desc.length() > 300) d.desc = d.desc.substring(0, 300) + "…";
        return d;
    }

    private static String first(Map<String, String> m, String... keys) {
        for (String k : keys) {
            String v = m.get(k);
            if (v != null && !v.isEmpty()) return v;
        }
        return null;
    }

    private static String unescape(String s) {
        if (s.indexOf('&') < 0) return s;
        return Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString();
    }

    // Кеш на диску

    private static File file(Context c, String url) {
        try {
            byte[] h = MessageDigest.getInstance("MD5").digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (byte x : h) b.append(String.format(Locale.ROOT, "%02x", x));
            File dir = new File(c.getCacheDir(), "link_previews");
            if (!dir.exists()) dir.mkdirs();
            return new File(dir, b + ".json");
        } catch (Exception e) {
            return null;
        }
    }

    private static Data readDisk(Context c, String url) {
        File f = file(c, url);
        if (f == null || !f.exists() || System.currentTimeMillis() - f.lastModified() > TTL || f.length() > 16_000) return null;
        try {
            byte[] bytes = new byte[(int) f.length()];
            try (FileInputStream in = new FileInputStream(f)) {
                int n = 0, k;
                while (n < bytes.length && (k = in.read(bytes, n, bytes.length - n)) > 0) n += k;
            }
            JSONObject o = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
            Data d = new Data();
            d.site = o.optString("s", null);
            d.title = o.optString("t", null);
            d.desc = o.optString("d", null);
            d.image = o.optString("i", null);
            MEM.put(url, d);
            if (d.empty()) FAILED.add(url);
            return d;
        } catch (Exception e) {
            return null;
        }
    }

    private static void writeDisk(Context c, String url, Data d) {
        File f = file(c, url);
        if (f == null) return;
        try (FileOutputStream out = new FileOutputStream(f)) {
            JSONObject o = new JSONObject();
            if (d.site != null) o.put("s", d.site);
            if (d.title != null) o.put("t", d.title);
            if (d.desc != null) o.put("d", d.desc);
            if (d.image != null) o.put("i", d.image);
            out.write(o.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
    }
}
