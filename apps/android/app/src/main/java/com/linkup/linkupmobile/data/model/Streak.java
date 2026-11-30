package com.linkup.linkupmobile.data.model;

/**
 * Ланцюжок особистого чату і спільний тотем пари (як на десктопі).
 * streak — днів поспіль, коли написали обидва (видно від 3); best — рекорд; xp — усього спільних днів.
 * species == null — тотем ще не вилупився (яйце).
 */
public final class Streak {

    public static final int VISIBLE_FROM = 3;
    /** Пороги етапів росту тотема за спільними днями. */
    public static final int[] STAGE_XP = {0, 3, 7, 14, 30, 60, 100};

    public final int streak, best, xp;
    public final boolean todayMe, todayOther;
    public final Integer species;
    public final String totemName;

    public Streak(int streak, int best, int xp, boolean todayMe, boolean todayOther, Integer species, String totemName) {
        this.streak = streak;
        this.best = best;
        this.xp = xp;
        this.todayMe = todayMe;
        this.todayOther = todayOther;
        this.species = species;
        this.totemName = totemName;
    }

    public boolean visible() { return streak >= VISIBLE_FROM; }

    public boolean todayDone() { return todayMe && todayOther; }

    /** Ланцюжок під загрозою: він є, але сьогодні ще не написали обоє. */
    public boolean atRisk() { return visible() && !todayDone(); }

    public boolean hatched() { return species != null; }

    /** Є що показати (яйце з прогресом або тотем). */
    public boolean any() { return hatched() || streak > 0; }

    /** 0 — яйце, 1..6 — етапи росту. */
    public int stage() {
        if (!hatched()) return 0;
        int s = 1;
        for (int i = 1; i < STAGE_XP.length; i++) if (xp >= STAGE_XP[i]) s = i;
        return Math.max(1, s);
    }

    /** XP наступного етапу (або -1, якщо вже максимальний). */
    public int nextStageXp() {
        int st = stage();
        return st + 1 < STAGE_XP.length ? STAGE_XP[st + 1] : -1;
    }

    public Streak withName(String name) {
        return new Streak(streak, best, xp, todayMe, todayOther, species, name);
    }

    /** З відповіді sidebar / totem (поля streak, streak_best, …). */
    public static Streak from(com.google.gson.JsonObject o) {
        if (o == null || !o.has("streak")) return null;
        com.google.gson.JsonElement sp = o.get("totem_species");
        Integer species = sp != null && !sp.isJsonNull() ? sp.getAsInt() : null;
        com.google.gson.JsonElement nm = o.get("totem_name");
        String name = nm != null && !nm.isJsonNull() ? nm.getAsString() : null;
        return new Streak(i(o, "streak"), i(o, "streak_best"), i(o, "streak_xp"),
                b(o, "streak_today_me"), b(o, "streak_today_other"), species, name);
    }

    private static int i(com.google.gson.JsonObject o, String k) {
        com.google.gson.JsonElement e = o.get(k);
        try { return e != null && !e.isJsonNull() ? e.getAsInt() : 0; } catch (Exception ex) { return 0; }
    }

    private static boolean b(com.google.gson.JsonObject o, String k) {
        com.google.gson.JsonElement e = o.get(k);
        try { return e != null && !e.isJsonNull() && e.getAsBoolean(); } catch (Exception ex) { return false; }
    }

    /** Підпис для порівняння (змінилось — перемалювати). */
    public String sig() { return streak + "/" + best + "/" + xp + "/" + todayMe + todayOther + "/" + species + "/" + totemName; }
}
