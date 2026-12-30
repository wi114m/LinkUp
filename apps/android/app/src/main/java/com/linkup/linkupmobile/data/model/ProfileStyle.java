package com.linkup.linkupmobile.data.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Premium-оформлення профілю (users.profile_style) — той самий формат, що й на десктопі:
 * { nameGradient:[from,to], nameFont, frame, bannerEffect, emojiStatus, accent, links:[{title,url}] }.
 * Сервер віддає його лише для активного Premium, тож наявність = можна малювати.
 */
public final class ProfileStyle {

    public static final class Link {
        public final String title, url;
        public Link(String title, String url) { this.title = title; this.url = url; }
    }

    public static final List<String> FONTS = Arrays.asList("default", "rounded", "serif", "mono", "display");
    /** Порядок = від звичайних до легендарних; рідкість і чи доступна одразу — у RARITY / FREE. */
    public static final List<String> FRAMES = Arrays.asList("none", "glow", "neon", "orbit", "pulse", "rainbow", "ember", "frost",
            "aurora", "comet", "sakura", "glitch", "holo", "storm", "cosmos", "halo");
    public static final List<String> EFFECTS = Arrays.asList("none", "stars", "snow", "bubbles", "rain",
            "sparkles", "fireflies", "petals", "aurora", "meteors");
    /** Доступні всім без боксів (так само в public.decor_items на сервері). */
    public static final List<String> FREE = Arrays.asList("frame:none", "frame:glow", "frame:neon", "frame:orbit",
            "effect:none", "effect:stars", "effect:snow");

    /** 0 звичайна · 1 рідкісна · 2 епічна · 3 легендарна (як public.decor_items.rarity). */
    public static int rarity(String key) {
        switch (key) {
            case "frame:aurora": case "frame:comet": case "frame:sakura": case "frame:glitch":
            case "effect:sparkles": case "effect:fireflies": case "effect:petals": return 1;
            case "frame:holo": case "frame:storm": case "effect:aurora": case "effect:meteors": return 2;
            case "frame:cosmos": case "frame:halo": return 3;
            default: return 0;
        }
    }
    public static final int MAX_LINKS = 4;

    public String gradientFrom, gradientTo;
    public String nameFont, frame, bannerEffect, emojiStatus, accent;
    public final List<Link> links = new ArrayList<>();

    public static ProfileStyle from(JsonElement raw) {
        if (raw == null || !raw.isJsonObject()) return null;
        JsonObject m = raw.getAsJsonObject();
        if (m.size() == 0) return null;
        ProfileStyle s = new ProfileStyle();
        if (m.has("nameGradient") && m.get("nameGradient").isJsonArray()) {
            JsonArray g = m.getAsJsonArray("nameGradient");
            if (g.size() == 2) {
                s.gradientFrom = g.get(0).getAsString();
                s.gradientTo = g.get(1).getAsString();
            }
        }
        s.nameFont = clean(m, "nameFont");
        s.frame = clean(m, "frame");
        s.bannerEffect = clean(m, "bannerEffect");
        s.emojiStatus = clean(m, "emojiStatus");
        s.accent = clean(m, "accent");
        if (m.has("links") && m.get("links").isJsonArray()) {
            for (JsonElement e : m.getAsJsonArray("links")) {
                if (!e.isJsonObject()) continue;
                String t = clean(e.getAsJsonObject(), "title"), u = clean(e.getAsJsonObject(), "url");
                if (t != null && u != null) s.links.add(new Link(t, u));
            }
        }
        return s;
    }

    public ProfileStyle copy() {
        ProfileStyle c = new ProfileStyle();
        c.gradientFrom = gradientFrom;
        c.gradientTo = gradientTo;
        c.nameFont = nameFont;
        c.frame = frame;
        c.bannerEffect = bannerEffect;
        c.emojiStatus = emojiStatus;
        c.accent = accent;
        c.links.addAll(links);
        return c;
    }

    public JsonObject toJson() {
        JsonObject m = new JsonObject();
        if (hasGradient()) {
            JsonArray g = new JsonArray();
            g.add(gradientFrom.toLowerCase(Locale.ROOT));
            g.add(gradientTo.toLowerCase(Locale.ROOT));
            m.add("nameGradient", g);
        }
        if (nameFont != null) m.addProperty("nameFont", nameFont);
        if (frame != null) m.addProperty("frame", frame);
        if (bannerEffect != null) m.addProperty("bannerEffect", bannerEffect);
        if (emojiStatus != null) m.addProperty("emojiStatus", emojiStatus);
        if (accent != null) m.addProperty("accent", accent.toLowerCase(Locale.ROOT));
        if (!links.isEmpty()) {
            JsonArray ls = new JsonArray();
            for (Link l : links) {
                JsonObject o = new JsonObject();
                o.addProperty("title", l.title);
                o.addProperty("url", l.url);
                ls.add(o);
            }
            m.add("links", ls);
        }
        return m;
    }

    public boolean isEmpty() { return toJson().size() == 0; }

    public boolean hasGradient() { return gradientFrom != null && gradientTo != null; }

    public String font() { return nameFont == null ? "default" : nameFont; }
    public String frame() { return frame == null ? "none" : frame; }
    public String effect() { return bannerEffect == null ? "none" : bannerEffect; }

    public void setFont(String v) { nameFont = norm(v, "default"); }
    public void setFrame(String v) { frame = norm(v, "none"); }
    public void setEffect(String v) { bannerEffect = norm(v, "none"); }

    private static String norm(String v, String none) { return v == null || v.equals(none) ? null : v; }

    private static String clean(JsonObject o, String k) {
        if (!o.has(k) || o.get(k).isJsonNull()) return null;
        String s = o.get(k).getAsString().trim();
        return s.isEmpty() || s.equals("none") || s.equals("default") ? null : s;
    }
}
