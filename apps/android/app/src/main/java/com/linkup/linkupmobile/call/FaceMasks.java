package com.linkup.linkupmobile.call;

import com.linkup.linkupmobile.utils.L;

import java.util.ArrayList;
import java.util.List;

/**
 * Каталог AR-масок для відеодзвінка (як лінзи в Snapchat). Маска — набір намальованих частин ({@link MaskArt}),
 * прив'язаних до точок обличчя, з анімаціями (вушка гойдаються, німб пливе, язик висувається, коли відкриваєш рот)
 * і частинками (вогонь із рота, сніг, сердечка від усмішки, іскри).
 *
 * Одиниця розмірів і зсувів — ширина обличчя: маска росте разом з обличчям і нахиляється разом із головою.
 * dx — уздовж лінії очей (праворуч на картинці), dy — уздовж обличчя донизу.
 */
public final class FaceMasks {

    public enum Anchor { EYE_L, EYE_R, EYE_MID, NOSE, MOUTH_TOP, MOUTH_BOTTOM, MOUTH, FOREHEAD, CHEEK_L, CHEEK_R, SCREEN_TOP }

    public enum Anim { NONE, SWAY, BOB, PULSE, TONGUE, SCAN, GLOW_BROWS, POP_SMILE, BLUSH_SMILE }

    public enum Trigger { ALWAYS, MOUTH_OPEN, SMILE, BROWS }

    /** Намальована частина маски. Pivot — точка картинки (0…1), що ставиться в anchor + зсув. */
    public static final class Part {
        final int sprite;
        final Anchor anchor;
        float dx, dy, w = 0.3f, h = 0.3f, px = 0.5f, py = 0.5f, rot, alpha = 1f;
        boolean flip;
        Anim anim = Anim.NONE;

        Part(int sprite, Anchor anchor) { this.sprite = sprite; this.anchor = anchor; }

        Part at(float dx, float dy) { this.dx = dx; this.dy = dy; return this; }
        Part size(float w, float h) { this.w = w; this.h = h; return this; }
        Part pivot(float px, float py) { this.px = px; this.py = py; return this; }
        Part rot(float deg) { this.rot = deg; return this; }
        Part flip() { this.flip = true; return this; }
        Part anim(Anim a) { this.anim = a; return this; }
        Part alpha(float a) { this.alpha = a; return this; }
    }

    /** Джерело частинок. Напрямок: 0° — донизу вздовж обличчя, 180° — угору, 90° — праворуч. */
    public static final class Emitter {
        final int sprite;
        final Anchor anchor;
        Trigger trigger = Trigger.ALWAYS;
        float dx, dy, spreadX, rate = 6, size = 0.06f, sizeVar = 0.4f, speed = 0.3f, dir = 180, spread = 30,
                gravity, life = 1f, grow = 1f, spin = 60;

        Emitter(int sprite, Anchor anchor) { this.sprite = sprite; this.anchor = anchor; }

        Emitter at(float dx, float dy) { this.dx = dx; this.dy = dy; return this; }
        Emitter spreadX(float s) { this.spreadX = s; return this; }
        Emitter when(Trigger t) { this.trigger = t; return this; }
        Emitter rate(float r) { this.rate = r; return this; }
        Emitter size(float s, float var) { this.size = s; this.sizeVar = var; return this; }
        Emitter move(float speed, float dirDeg, float spreadDeg) { this.speed = speed; this.dir = dirDeg; this.spread = spreadDeg; return this; }
        Emitter gravity(float g) { this.gravity = g; return this; }
        Emitter life(float l) { this.life = l; return this; }
        Emitter grow(float g) { this.grow = g; return this; }
        Emitter spin(float s) { this.spin = s; return this; }
    }

    public static final class Mask {
        public final String id, icon, name, hint;
        final List<Part> parts = new ArrayList<>();
        final List<Emitter> emitters = new ArrayList<>();

        Mask(String id, String icon, String name, String hint) {
            this.id = id;
            this.icon = icon;
            this.name = name;
            this.hint = hint;
        }

        Mask part(Part p) { parts.add(p); return this; }
        Mask emit(Emitter e) { emitters.add(e); return this; }

        /** Усі спрайти маски (для завантаження текстур). */
        List<Integer> sprites() {
            List<Integer> out = new ArrayList<>();
            for (Part p : parts) if (!out.contains(p.sprite)) out.add(p.sprite);
            for (Emitter e : emitters) if (!out.contains(e.sprite)) out.add(e.sprite);
            return out;
        }
    }

    public static final String NONE = "none";

    private static Mask[] all;

    private FaceMasks() { }

    private static Part p(int sprite, Anchor a) { return new Part(sprite, a); }
    private static Emitter e(int sprite, Anchor a) { return new Emitter(sprite, a); }

    /** Усі маски; перша — «без маски». Назви й підказки — мовою інтерфейсу. */
    public static synchronized Mask[] all() {
        if (all != null) return all;
        all = new Mask[]{
                new Mask(NONE, "🚫", L.t("Без маски"), null),

                new Mask("dog", "🐶", L.t("Песик"), L.t("Відкрий рот — і покажи язик"))
                        .part(p(MaskArt.DOG_EAR, Anchor.FOREHEAD).at(-0.47f, 0.10f).size(0.40f, 0.62f).pivot(0.5f, 0.06f).rot(16).anim(Anim.SWAY))
                        .part(p(MaskArt.DOG_EAR, Anchor.FOREHEAD).at(0.47f, 0.10f).size(0.40f, 0.62f).pivot(0.5f, 0.06f).rot(-16).flip().anim(Anim.SWAY))
                        .part(p(MaskArt.DOG_TONGUE, Anchor.MOUTH_BOTTOM).at(0f, -0.04f).size(0.21f, 0.33f).pivot(0.5f, 0f).anim(Anim.TONGUE))
                        .part(p(MaskArt.DOG_NOSE, Anchor.NOSE).at(0f, -0.01f).size(0.34f, 0.24f)),

                new Mask("cat", "🐱", L.t("Котик"), L.t("Посміхнись — і зашарієшся"))
                        .part(p(MaskArt.CAT_EAR, Anchor.FOREHEAD).at(-0.34f, 0.09f).size(0.46f, 0.50f).pivot(0.5f, 0.94f).rot(-16).anim(Anim.SWAY))
                        .part(p(MaskArt.CAT_EAR, Anchor.FOREHEAD).at(0.34f, 0.09f).size(0.46f, 0.50f).pivot(0.5f, 0.94f).rot(16).flip().anim(Anim.SWAY))
                        .part(p(MaskArt.BLUSH, Anchor.CHEEK_L).at(-0.03f, 0.04f).size(0.24f, 0.18f).anim(Anim.BLUSH_SMILE))
                        .part(p(MaskArt.BLUSH, Anchor.CHEEK_R).at(0.03f, 0.04f).size(0.24f, 0.18f).anim(Anim.BLUSH_SMILE))
                        .part(p(MaskArt.WHISKERS, Anchor.NOSE).at(-0.08f, 0.06f).size(0.50f, 0.25f).pivot(1f, 0.5f))
                        .part(p(MaskArt.WHISKERS, Anchor.NOSE).at(0.08f, 0.06f).size(0.50f, 0.25f).pivot(0f, 0.5f).flip())
                        .part(p(MaskArt.CAT_NOSE, Anchor.NOSE).at(0f, 0f).size(0.18f, 0.14f)),

                new Mask("bunny", "🐰", L.t("Зайчик"), L.t("Похитай головою — вушка гойдаються"))
                        .part(p(MaskArt.BUNNY_EAR, Anchor.FOREHEAD).at(-0.17f, 0.08f).size(0.24f, 0.76f).pivot(0.5f, 0.97f).rot(-9).anim(Anim.SWAY))
                        .part(p(MaskArt.BUNNY_EAR, Anchor.FOREHEAD).at(0.17f, 0.08f).size(0.24f, 0.76f).pivot(0.5f, 0.97f).rot(9).flip().anim(Anim.SWAY))
                        .part(p(MaskArt.BLUSH, Anchor.CHEEK_L).size(0.22f, 0.17f).alpha(0.8f))
                        .part(p(MaskArt.BLUSH, Anchor.CHEEK_R).size(0.22f, 0.17f).alpha(0.8f))
                        .part(p(MaskArt.BUNNY_TEETH, Anchor.MOUTH_TOP).at(0f, -0.01f).size(0.15f, 0.115f).pivot(0.5f, 0f))
                        .part(p(MaskArt.CAT_NOSE, Anchor.NOSE).size(0.12f, 0.095f)),

                new Mask("devil", "😈", L.t("Демон"), L.t("Підніми брови — очі запалають"))
                        .part(p(MaskArt.HORN, Anchor.FOREHEAD).at(-0.27f, 0.12f).size(0.26f, 0.40f).pivot(0.5f, 0.96f).rot(-14))
                        .part(p(MaskArt.HORN, Anchor.FOREHEAD).at(0.27f, 0.12f).size(0.26f, 0.40f).pivot(0.5f, 0.96f).rot(14).flip())
                        .part(p(MaskArt.EYE_GLOW, Anchor.EYE_L).size(0.30f, 0.30f).anim(Anim.GLOW_BROWS))
                        .part(p(MaskArt.EYE_GLOW, Anchor.EYE_R).size(0.30f, 0.30f).anim(Anim.GLOW_BROWS))
                        .emit(e(MaskArt.EMBER, Anchor.FOREHEAD).at(0f, -0.12f).spreadX(0.6f).rate(7).size(0.045f, 0.5f)
                                .move(0.32f, 180, 35).life(1.3f).grow(0.4f))
                        .emit(e(MaskArt.EMBER, Anchor.EYE_MID).when(Trigger.BROWS).spreadX(0.5f).rate(22).size(0.05f, 0.5f)
                                .move(0.5f, 180, 50).life(0.9f).grow(0.3f)),

                new Mask("angel", "😇", L.t("Ангел"), null)
                        .part(p(MaskArt.HALO, Anchor.FOREHEAD).at(0f, -0.15f).size(0.88f, 0.35f).anim(Anim.BOB))
                        .part(p(MaskArt.BLUSH, Anchor.CHEEK_L).size(0.22f, 0.17f).alpha(0.55f))
                        .part(p(MaskArt.BLUSH, Anchor.CHEEK_R).size(0.22f, 0.17f).alpha(0.55f))
                        .emit(e(MaskArt.SPARKLE, Anchor.FOREHEAD).at(0f, -0.22f).spreadX(0.85f).rate(6).size(0.075f, 0.6f)
                                .move(0.12f, 180, 60).life(1.1f).grow(0.2f).spin(120)),

                new Mask("deer", "🦌", L.t("Олень"), null)
                        .part(p(MaskArt.ANTLER, Anchor.FOREHEAD).at(-0.24f, 0.08f).size(0.50f, 0.62f).pivot(0.77f, 0.97f).rot(-6))
                        .part(p(MaskArt.ANTLER, Anchor.FOREHEAD).at(0.24f, 0.08f).size(0.50f, 0.62f).pivot(0.23f, 0.97f).rot(6).flip())
                        .part(p(MaskArt.RED_NOSE, Anchor.NOSE).at(0f, -0.01f).size(0.24f, 0.24f).anim(Anim.PULSE))
                        .emit(e(MaskArt.SNOWFLAKE, Anchor.SCREEN_TOP).rate(14).size(0.05f, 0.6f).move(0.45f, 0, 25)
                                .gravity(0.05f).life(4.5f).spin(70)),

                new Mask("cyber", "🤖", L.t("Кібервізор"), null)
                        .part(p(MaskArt.VISOR, Anchor.EYE_MID).at(0f, 0.01f).size(1.10f, 0.42f))
                        .part(p(MaskArt.SCANLINE, Anchor.EYE_MID).size(0.98f, 0.07f).anim(Anim.SCAN)),

                new Mask("love", "🥰", L.t("Закоханість"), L.t("Посміхнись — полетять сердечка"))
                        .part(p(MaskArt.FRECKLES, Anchor.CHEEK_L).size(0.26f, 0.16f).alpha(0.9f))
                        .part(p(MaskArt.FRECKLES, Anchor.CHEEK_R).size(0.26f, 0.16f).alpha(0.9f).flip())
                        .part(p(MaskArt.BLUSH, Anchor.CHEEK_L).size(0.3f, 0.22f).anim(Anim.BLUSH_SMILE))
                        .part(p(MaskArt.BLUSH, Anchor.CHEEK_R).size(0.3f, 0.22f).anim(Anim.BLUSH_SMILE))
                        .part(p(MaskArt.HEART, Anchor.EYE_L).size(0.22f, 0.22f).anim(Anim.POP_SMILE))
                        .part(p(MaskArt.HEART, Anchor.EYE_R).size(0.22f, 0.22f).anim(Anim.POP_SMILE))
                        .emit(e(MaskArt.HEART, Anchor.FOREHEAD).when(Trigger.SMILE).at(0f, 0.1f).spreadX(1.1f).rate(5)
                                .size(0.1f, 0.5f).move(0.4f, 180, 30).life(1.8f).grow(1.2f).spin(40)),

                new Mask("dragon", "🐲", L.t("Дракон"), L.t("Відкрий рот — дихни вогнем"))
                        .part(p(MaskArt.HORN, Anchor.FOREHEAD).at(-0.22f, 0.12f).size(0.13f, 0.2f).pivot(0.5f, 0.96f).rot(-18))
                        .part(p(MaskArt.HORN, Anchor.FOREHEAD).at(0.22f, 0.12f).size(0.13f, 0.2f).pivot(0.5f, 0.96f).rot(18).flip())
                        .emit(e(MaskArt.FLAME, Anchor.MOUTH).when(Trigger.MOUTH_OPEN).rate(55).size(0.12f, 0.4f)
                                .move(1.2f, 0, 26).life(0.6f).grow(2.4f).spin(90))
                        .emit(e(MaskArt.SMOKE, Anchor.MOUTH).when(Trigger.MOUTH_OPEN).rate(9).size(0.12f, 0.4f)
                                .move(0.55f, 0, 40).gravity(-0.25f).life(1.2f).grow(3f)),

                new Mask("hero", "🦸", L.t("Супергерой"), null)
                        .part(p(MaskArt.DOMINO, Anchor.EYE_MID).at(0f, 0.015f).size(1.06f, 0.40f))
                        .emit(e(MaskArt.SPARKLE, Anchor.EYE_MID).when(Trigger.BROWS).spreadX(1.2f).rate(10).size(0.07f, 0.5f)
                                .move(0.3f, 180, 80).life(0.8f).spin(160)),
        };
        return all;
    }

    public static Mask byId(String id) {
        if (id == null || NONE.equals(id)) return null;
        for (Mask m : all()) if (m.id.equals(id)) return m;
        return null;
    }
}
