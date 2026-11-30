package edu.linkup.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Оформлення профілю (users.profile_style) — доступне всім.
 * Значення "none"/"default" не зберігаються (null).
 */
public final class ProfileStyle implements java.io.Serializable {
    private static final long serialVersionUID = 1L;


    public record Link(String title, String url) implements java.io.Serializable {}

    public static final List<String> FONTS = List.of("default", "rounded", "serif", "mono", "display");
    public static final List<String> FRAMES = List.of("none", "glow", "neon", "rainbow", "aurora", "orbit", "pulse");
    public static final List<String> EFFECTS = List.of("none", "stars", "snow", "bubbles", "sparkles", "aurora");
    public static final int MAX_LINKS = 4;

    private String gradientFrom;     // градієнт імені
    private String gradientTo;
    private String nameFont;         // null = default
    private String frame;            // null = none
    private String bannerEffect;     // null = none
    private String emojiStatus;
    private String accent;           // колір акценту картки профілю
    private final List<Link> links = new ArrayList<>();

    public ProfileStyle() {}

    public ProfileStyle copy() {
        ProfileStyle c = new ProfileStyle();
        c.gradientFrom = gradientFrom; c.gradientTo = gradientTo;
        c.nameFont = nameFont; c.frame = frame; c.bannerEffect = bannerEffect;
        c.emojiStatus = emojiStatus; c.accent = accent;
        c.links.addAll(links);
        return c;
    }

    @SuppressWarnings("unchecked")
    public static ProfileStyle fromMap(Object raw) {
        if (!(raw instanceof Map<?, ?> m) || m.isEmpty()) return null;
        ProfileStyle s = new ProfileStyle();
        if (m.get("nameGradient") instanceof List<?> g && g.size() == 2) {
            s.gradientFrom = String.valueOf(g.get(0));
            s.gradientTo = String.valueOf(g.get(1));
        }
        s.nameFont = str(m.get("nameFont"));
        s.frame = str(m.get("frame"));
        s.bannerEffect = str(m.get("bannerEffect"));
        s.emojiStatus = str(m.get("emojiStatus"));
        s.accent = str(m.get("accent"));
        if (m.get("links") instanceof List<?> ls) {
            for (Object o : ls) {
                if (o instanceof Map<?, ?> lm) {
                    String t = str(lm.get("title")), u = str(lm.get("url"));
                    if (t != null && u != null) s.links.add(new Link(t, u));
                }
            }
        }
        return s;
    }

    /** Для відправки на сервер (update-style). */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        if (gradientFrom != null && gradientTo != null) m.put("nameGradient", List.of(gradientFrom, gradientTo));
        if (nameFont != null) m.put("nameFont", nameFont);
        if (frame != null) m.put("frame", frame);
        if (bannerEffect != null) m.put("bannerEffect", bannerEffect);
        if (emojiStatus != null) m.put("emojiStatus", emojiStatus);
        if (accent != null) m.put("accent", accent);
        if (!links.isEmpty()) {
            List<Map<String, String>> ls = new ArrayList<>();
            for (Link l : links) ls.add(Map.of("title", l.title(), "url", l.url()));
            m.put("links", ls);
        }
        return m;
    }

    public boolean isEmpty() { return toMap().isEmpty(); }

    private static String str(Object o) {
        if (o == null) return null;
        String s = o.toString().trim();
        return s.isEmpty() || s.equals("none") || s.equals("default") ? null : s;
    }

    private static String norm(String v, String none) { return v == null || v.equals(none) ? null : v; }

    public boolean hasGradient() { return gradientFrom != null && gradientTo != null; }
    public String getGradientFrom() { return gradientFrom; }
    public String getGradientTo() { return gradientTo; }
    public void setGradient(String from, String to) {
        if (from == null || to == null) { gradientFrom = null; gradientTo = null; }
        else { gradientFrom = from.toLowerCase(); gradientTo = to.toLowerCase(); }
    }

    public String getNameFont() { return nameFont == null ? "default" : nameFont; }
    public void setNameFont(String v) { nameFont = norm(v, "default"); }

    public String getFrame() { return frame == null ? "none" : frame; }
    public void setFrame(String v) { frame = norm(v, "none"); }

    public String getBannerEffect() { return bannerEffect == null ? "none" : bannerEffect; }
    public void setBannerEffect(String v) { bannerEffect = norm(v, "none"); }

    public String getEmojiStatus() { return emojiStatus; }
    public void setEmojiStatus(String v) { emojiStatus = v == null || v.isBlank() ? null : v; }

    public String getAccent() { return accent; }
    public void setAccent(String v) { accent = v == null || v.isBlank() ? null : v.toLowerCase(); }

    public List<Link> getLinks() { return links; }
}
