package edu.linkup.model;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** Набір стікерів (як у Telegram): коротке ім'я, назва і стікери. */
public class StickerPack implements Serializable {
    @Serial private static final long serialVersionUID = 1L;

    /** Один стікер набору. packShortName заповнено для «Нещодавніх» (щоб знати, з якого він набору). */
    public record Sticker(String id, String url, String emoji, String packShortName) implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
    }

    private String id;
    private String shortName;
    private String title;
    private String thumbUrl;
    private boolean official;
    private boolean mine;
    private boolean installed;
    private int installs;
    private int count;
    private List<Sticker> stickers = new ArrayList<>();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getShortName() { return shortName; }
    public void setShortName(String shortName) { this.shortName = shortName; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getThumbUrl() { return thumbUrl != null ? thumbUrl : stickers.isEmpty() ? null : stickers.get(0).url(); }
    public void setThumbUrl(String thumbUrl) { this.thumbUrl = thumbUrl; }
    public boolean isOfficial() { return official; }
    public void setOfficial(boolean official) { this.official = official; }
    public boolean isMine() { return mine; }
    public void setMine(boolean mine) { this.mine = mine; }
    public boolean isInstalled() { return installed; }
    public void setInstalled(boolean installed) { this.installed = installed; }
    public int getInstalls() { return installs; }
    public void setInstalls(int installs) { this.installs = installs; }
    public int getCount() { return Math.max(count, stickers.size()); }
    public void setCount(int count) { this.count = count; }
    public List<Sticker> getStickers() { return stickers; }
    public void setStickers(List<Sticker> stickers) { this.stickers = stickers != null ? new ArrayList<>(stickers) : new ArrayList<>(); }

    /** Мої набори й нещодавні стікери — те, що показує панель (кешується локально). */
    public static class Library implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        public final ArrayList<StickerPack> packs;
        public final ArrayList<Sticker> recent;

        public Library(List<StickerPack> packs, List<Sticker> recent) {
            this.packs = new ArrayList<>(packs);
            this.recent = new ArrayList<>(recent);
        }
    }
}
