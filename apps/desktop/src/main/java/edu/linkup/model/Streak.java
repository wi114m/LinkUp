package edu.linkup.model;

import java.io.Serializable;

/**
 * Вогник особистого чату і спільний тотем пари.
 * streak — днів поспіль, коли написали обидва (вогник видно від 3); best — рекорд; xp — усього спільних днів.
 * species == null — тотем ще не вилупився.
 */
public record Streak(int streak, int best, int xp, boolean todayMe, boolean todayOther,
                     Integer species, String totemName) implements Serializable {

    public static final int VISIBLE_FROM = 3;
    /** Пороги етапів росту тотема за спільними днями. */
    public static final int[] STAGE_XP = {0, 3, 7, 14, 30, 60, 100};

    public boolean visible() { return streak >= VISIBLE_FROM; }
    public boolean todayDone() { return todayMe && todayOther; }
    /** Вогник під загрозою: стрік є, але сьогодні ще не написали обоє. */
    public boolean atRisk() { return visible() && !todayDone(); }
    public boolean hatched() { return species != null; }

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
}
