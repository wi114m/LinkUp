package edu.linkup.utils;

import edu.linkup.model.StickerPack;
import edu.linkup.model.StickerPack.Sticker;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Набори стікерів (Edge Function `stickers`). Мережеві методи блокуючі — викликати не з потоку JavaFX.
 *
 * Повідомлення-стікер: {@code STICKER:URL:<url>#pack=<shortName>}. Старі клієнти просто показують картинку
 * (частину після # браузери й завантажувачі ігнорують), нові — ще й відкривають набір за кліком.
 */
public final class StickerService {

    private static final String FN = "stickers";
    private static final String CACHE = "stickers";
    public static final int MAX_SIDE = 512;
    public static final long MAX_GIF_BYTES = 2L * 1024 * 1024;

    private static volatile StickerPack.Library memory;

    private StickerService() {}

    // ───────────── бібліотека (мої набори + нещодавні) ─────────────

    /** Миттєво: з пам'яті або з локального кешу. null — ще ні разу не завантажували. */
    public static StickerPack.Library cached() {
        StickerPack.Library m = memory;
        if (m != null) return m;
        try { m = LocalCache.read(CACHE); } catch (Exception ignored) { }
        memory = m;
        return m;
    }

    /** Свіжа бібліотека з сервера (і в кеш). При помилці мережі — те, що є в кеші. */
    public static StickerPack.Library refresh() {
        try {
            Map<String, Object> r = EdgeFunctionClient.action(FN, "my");
            List<StickerPack> packs = new ArrayList<>();
            for (Map<String, Object> p : list(r, "packs")) packs.add(pack(p));
            List<Sticker> recent = new ArrayList<>();
            for (Map<String, Object> s : list(r, "recent")) recent.add(sticker(s, s(s, "packShortName")));
            StickerPack.Library lib = new StickerPack.Library(packs, recent);
            memory = lib;
            LocalCache.write(CACHE, lib);
            return lib;
        } catch (Exception e) {
            System.err.println("[stickers:my] " + e.getMessage());
            return cached();
        }
    }

    /** Стікер щойно надіслано — одразу першим у «Нещодавніх» (локально), сервер — у фоні. */
    public static void markUsed(Sticker s) {
        if (s == null || s.id() == null) return;
        StickerPack.Library lib = cached();
        if (lib != null) {
            ArrayList<Sticker> rec = new ArrayList<>(lib.recent);
            rec.removeIf(x -> s.id().equals(x.id()));
            rec.add(0, s);
            while (rec.size() > 30) rec.remove(rec.size() - 1);
            StickerPack.Library upd = new StickerPack.Library(lib.packs, rec);
            memory = upd;
            LocalCache.write(CACHE, upd);
        }
        Thread t = new Thread(() -> EdgeFunctionClient.actionOk(FN, "used", "stickerId", s.id()), "sticker-used");
        t.setDaemon(true);
        t.start();
    }

    // ───────────── набори ─────────────

    public static StickerPack pack(String shortName) throws Exception {
        return pack(map(EdgeFunctionClient.action(FN, "pack", "shortName", shortName).get("pack")));
    }

    public static List<StickerPack> browse(String query) throws Exception {
        List<StickerPack> out = new ArrayList<>();
        for (Map<String, Object> p : list(EdgeFunctionClient.action(FN, "browse", "query", query), "packs")) out.add(pack(p));
        return out;
    }

    public static void install(String packId) throws Exception { EdgeFunctionClient.action(FN, "install", "packId", packId); }

    public static void uninstall(String packId) throws Exception { EdgeFunctionClient.action(FN, "uninstall", "packId", packId); }

    public static void reorder(List<String> packIds) { EdgeFunctionClient.actionOk(FN, "reorder", "packIds", packIds); }

    public static StickerPack create(String title) throws Exception {
        return pack(map(EdgeFunctionClient.action(FN, "create", "title", title).get("pack")));
    }

    public static void rename(String packId, String title) throws Exception {
        EdgeFunctionClient.action(FN, "rename", "packId", packId, "title", title);
    }

    public static void deletePack(String packId) throws Exception { EdgeFunctionClient.action(FN, "delete-pack", "packId", packId); }

    public static Sticker addSticker(String packId, String url, String emoji) throws Exception {
        Map<String, Object> s = map(EdgeFunctionClient.action(FN, "add-sticker", "packId", packId, "url", url, "emoji", emoji).get("sticker"));
        return sticker(s, null);
    }

    public static void removeSticker(String stickerId) throws Exception {
        EdgeFunctionClient.action(FN, "remove-sticker", "stickerId", stickerId);
    }

    /**
     * Файл → готовий до завантаження стікер: PNG/JPG зменшуємо до 512 px зі збереженням прозорості,
     * GIF лишаємо як є (до 2 МБ, щоб анімація не губилася). null — формат не підтримується.
     */
    public static File prepare(File f) {
        if (f == null || !f.isFile()) return null;
        String n = f.getName().toLowerCase();
        try {
            if (n.endsWith(".gif")) return f.length() <= MAX_GIF_BYTES ? f : null;
            BufferedImage src = ImageIO.read(f);
            if (src == null) return null;
            int w = src.getWidth(), h = src.getHeight();
            double k = Math.min(1.0, (double) MAX_SIDE / Math.max(w, h));
            int tw = Math.max(1, (int) Math.round(w * k)), th = Math.max(1, (int) Math.round(h * k));
            BufferedImage out = new BufferedImage(tw, th, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(src, 0, 0, tw, th, null);
            g.dispose();
            File tmp = File.createTempFile("linkup_sticker_", ".png");
            tmp.deleteOnExit();
            ImageIO.write(out, "png", tmp);
            return tmp;
        } catch (Exception e) {
            System.err.println("[stickers:prepare] " + e.getMessage());
            return null;
        }
    }

    // ───────────── формат повідомлення ─────────────

    /** Вміст повідомлення без префікса STICKER: (саме його приймає sendSticker). */
    public static String messagePayload(Sticker s, String packShortName) {
        String pack = packShortName != null ? packShortName : s.packShortName();
        return "URL:" + s.url() + (pack != null && !pack.isBlank() ? "#pack=" + pack : "");
    }

    /** Адреса картинки зі «STICKER:URL:…» (без #pack=…). */
    public static String imageUrl(String urlWithFragment) {
        if (urlWithFragment == null) return null;
        int i = urlWithFragment.indexOf('#');
        return i >= 0 ? urlWithFragment.substring(0, i) : urlWithFragment;
    }

    /** Коротке ім'я набору з адреси стікера або null. */
    public static String packOf(String urlWithFragment) {
        if (urlWithFragment == null) return null;
        int i = urlWithFragment.indexOf("#pack=");
        if (i < 0) return null;
        String p = urlWithFragment.substring(i + 6).trim().toLowerCase();
        return p.matches("[a-z0-9_]{3,40}") ? p : null;
    }

    /** Менша копія з Cloudinary для сітки й вкладок (анімація GIF зберігається). */
    public static String thumb(String url, int px) {
        if (url == null) return null;
        String u = imageUrl(url);
        int i = u.indexOf("/upload/");
        if (!u.contains("res.cloudinary.com") || i < 0) return u;
        return u.substring(0, i + 8) + "w_" + px + ",h_" + px + ",c_limit/" + u.substring(i + 8);
    }

    // ───────────── JSON → модель ─────────────

    private static StickerPack pack(Map<String, Object> m) {
        StickerPack p = new StickerPack();
        if (m == null) return p;
        p.setId(s(m, "id"));
        p.setShortName(s(m, "shortName"));
        p.setTitle(s(m, "title"));
        p.setThumbUrl(s(m, "thumbUrl"));
        p.setOfficial(b(m, "official"));
        p.setMine(b(m, "mine"));
        p.setInstalled(b(m, "installed"));
        p.setInstalls(i(m, "installs"));
        p.setCount(i(m, "count"));
        List<Sticker> st = new ArrayList<>();
        for (Map<String, Object> s : list(m, "stickers")) st.add(sticker(s, p.getShortName()));
        p.setStickers(st);
        return p;
    }

    private static Sticker sticker(Map<String, Object> m, String pack) {
        return new Sticker(s(m, "id"), s(m, "url"), s(m, "emoji"), pack);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : null;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> list(Map<String, Object> m, String key) {
        List<Map<String, Object>> out = new ArrayList<>();
        Object v = m == null ? null : m.get(key);
        if (v instanceof List<?> l) for (Object o : l) if (o instanceof Map<?, ?> mm) out.add((Map<String, Object>) mm);
        return out;
    }

    private static String s(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v == null ? null : String.valueOf(v);
    }

    private static boolean b(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v instanceof Boolean x ? x : "true".equals(String.valueOf(v));
    }

    private static int i(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (v instanceof Number n) return n.intValue();
        try { return Integer.parseInt(String.valueOf(v)); } catch (Exception e) { return 0; }
    }
}
