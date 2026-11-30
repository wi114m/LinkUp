package com.linkup.linkupmobile.mesh;

import android.content.Context;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.linkup.linkupmobile.data.api.EdgeClient;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.util.Map;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Одне повідомлення мережі «Поруч». Підписане відправником; особисте (dm) — ще й зашифроване для отримувача.
 *
 * Поля: v=1, id (uuid), k ("room" | "dm"), f (id відправника), n (ім'я), t (мс), to (отримувач, для dm),
 * sp (публічний ключ підпису відправника), sd / rd (ключі шифрування відправника й отримувача, для dm),
 * c (текст для room; base64(iv‖шифротекст) для dm), s (підпис ECDSA, DER, base64).
 * Підписується рядок: v\nid\nk\nf\nn\nt\nto\nsp\nsd\nrd\nc — його так само складає сервер (messages.mesh-deliver).
 */
public final class Envelope {

    public static final String ROOM = "room", DM = "dm";
    public static final int MAX_TEXT = 2000;
    public static final long MAX_AGE_MS = 48 * 3600_000L;

    public final JsonObject json;

    private Envelope(JsonObject json) { this.json = json; }

    public String id() { return EdgeClient.str(json, "id"); }
    public String kind() { return EdgeClient.str(json, "k"); }
    public String from() { return EdgeClient.str(json, "f"); }
    public String fromName() { return EdgeClient.str(json, "n"); }
    public String to() { return EdgeClient.str(json, "to"); }
    public long time() { return json.has("t") ? json.get("t").getAsLong() : 0; }
    public boolean isRoom() { return ROOM.equals(kind()); }

    private static String nz(String s) { return s == null ? "" : s; }

    private static String canonical(JsonObject o) {
        return "1\n" + nz(EdgeClient.str(o, "id")) + "\n" + nz(EdgeClient.str(o, "k")) + "\n" + nz(EdgeClient.str(o, "f"))
                + "\n" + nz(EdgeClient.str(o, "n")) + "\n" + (o.has("t") ? o.get("t").getAsLong() : 0)
                + "\n" + nz(EdgeClient.str(o, "to")) + "\n" + nz(EdgeClient.str(o, "sp")) + "\n" + nz(EdgeClient.str(o, "sd"))
                + "\n" + nz(EdgeClient.str(o, "rd")) + "\n" + nz(EdgeClient.str(o, "c"));
    }

    private static String cleanName(String n) {
        String s = n == null ? "" : n.replace('\n', ' ').replace('\r', ' ').trim();
        return s.length() > 64 ? s.substring(0, 64) : s;
    }

    // ───────── створення ─────────

    public static Envelope room(Context c, String me, String myName, String text) throws Exception {
        KeyPair[] k = MeshKeys.mine(c, me);
        if (k == null) throw new IllegalStateException("no keys");
        JsonObject o = base(ROOM, me, myName, k);
        o.addProperty("c", clip(text));
        return sign(o, k[0].getPrivate());
    }

    public static Envelope dm(Context c, String me, String myName, MeshKeys.Peer to, String text) throws Exception {
        KeyPair[] k = MeshKeys.mine(c, me);
        if (k == null || to == null || to.dh == null) throw new IllegalStateException("no keys");
        JsonObject o = base(DM, me, myName, k);
        o.addProperty("to", to.id);
        o.addProperty("sd", MeshKeys.b64(k[1].getPublic().getEncoded()));
        o.addProperty("rd", to.dh);
        String id = EdgeClient.str(o, "id");
        o.addProperty("c", seal(k[1].getPrivate(), MeshKeys.pub(to.dh), id, clip(text)));
        return sign(o, k[0].getPrivate());
    }

    private static String clip(String t) {
        String s = t == null ? "" : t.trim();
        return s.length() > MAX_TEXT ? s.substring(0, MAX_TEXT) : s;
    }

    private static JsonObject base(String kind, String me, String myName, KeyPair[] k) {
        JsonObject o = new JsonObject();
        o.addProperty("v", 1);
        o.addProperty("id", UUID.randomUUID().toString());
        o.addProperty("k", kind);
        o.addProperty("f", me);
        o.addProperty("n", cleanName(myName));
        o.addProperty("t", System.currentTimeMillis());
        o.addProperty("sp", MeshKeys.b64(k[0].getPublic().getEncoded()));
        return o;
    }

    private static Envelope sign(JsonObject o, PrivateKey key) throws Exception {
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initSign(key);
        s.update(canonical(o).getBytes(StandardCharsets.UTF_8));
        o.addProperty("s", MeshKeys.b64(s.sign()));
        return new Envelope(o);
    }

    // ───────── прийом ─────────

    /** Результат перевірки: null — підробка / зіпсоване (не показуємо й не передаємо далі). */
    public static final class Checked {
        public final Envelope env;
        /** Відправник — відомий контакт, і ключ збігся з тим, що на сервері. */
        public final boolean verified;
        /** Ім'я з кешу контактів (надійніше за те, що в конверті). */
        public final String name;
        Checked(Envelope env, boolean verified, String name) { this.env = env; this.verified = verified; this.name = name; }
    }

    public static Checked check(String raw, Map<String, MeshKeys.Peer> peers) {
        try {
            JsonObject o = JsonParser.parseString(raw).getAsJsonObject();
            return check(o, peers);
        } catch (Exception e) {
            return null;
        }
    }

    public static Checked check(JsonObject o, Map<String, MeshKeys.Peer> peers) {
        try {
            if (!o.has("v") || o.get("v").getAsInt() != 1) return null;
            String k = EdgeClient.str(o, "k");
            if (!ROOM.equals(k) && !DM.equals(k)) return null;
            String id = EdgeClient.str(o, "id"), f = EdgeClient.str(o, "f"), sp = EdgeClient.str(o, "sp"), sig = EdgeClient.str(o, "s");
            if (id == null || id.length() != 36 || f == null || sp == null || sig == null) return null;
            long t = o.has("t") ? o.get("t").getAsLong() : 0, now = System.currentTimeMillis();
            if (t < now - MAX_AGE_MS || t > now + 10 * 60_000L) return null;
            String c = EdgeClient.str(o, "c");
            if (c == null || c.length() > MAX_TEXT * 2 + 200) return null;
            if (DM.equals(k) && (EdgeClient.str(o, "to") == null || EdgeClient.str(o, "sd") == null || EdgeClient.str(o, "rd") == null)) return null;
            MeshKeys.Peer known = peers != null ? peers.get(f) : null;
            if (known != null && (!sp.equals(known.sign) || (DM.equals(k) && !EdgeClient.str(o, "sd").equals(known.dh)))) return null; // чужий ключ під відомим іменем
            Signature s = Signature.getInstance("SHA256withECDSA");
            s.initVerify(MeshKeys.pub(sp));
            s.update(canonical(o).getBytes(StandardCharsets.UTF_8));
            if (!s.verify(MeshKeys.unb64(sig))) return null;
            Envelope e = new Envelope(o);
            String name = known != null && known.name != null && !known.name.isEmpty() ? known.name : e.fromName();
            return new Checked(e, known != null, name);
        } catch (Exception e) {
            return null;
        }
    }

    /** Текст повідомлення: room — як є; dm — розшифрований (якщо я відправник або отримувач), інакше null. */
    public String text(Context c, String me) {
        if (isRoom()) return EdgeClient.str(json, "c");
        try {
            KeyPair[] k = MeshKeys.mine(c, me);
            if (k == null) return null;
            String other;
            if (me.equals(to())) other = EdgeClient.str(json, "sd");
            else if (me.equals(from())) other = EdgeClient.str(json, "rd");
            else return null;
            return open(k[1].getPrivate(), MeshKeys.pub(other), id(), EdgeClient.str(json, "c"));
        } catch (Exception e) {
            return null;
        }
    }

    public String raw() { return json.toString(); }

    public static Envelope parse(String raw) {
        try { return new Envelope(JsonParser.parseString(raw).getAsJsonObject()); } catch (Exception e) { return null; }
    }

    // ───────── шифрування dm: ECDH(P-256) → HKDF-SHA256(salt = id) → AES-256-GCM ─────────

    private static byte[] key(PrivateKey mine, PublicKey theirs, String id) throws Exception {
        KeyAgreement ka = KeyAgreement.getInstance("ECDH");
        ka.init(mine);
        ka.doPhase(theirs, true);
        byte[] shared = ka.generateSecret();
        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(id.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] prk = m.doFinal(shared);
        m.init(new SecretKeySpec(prk, "HmacSHA256"));
        m.update("linkup-mesh-dm-v1".getBytes(StandardCharsets.UTF_8));
        m.update((byte) 1);
        return m.doFinal();
    }

    private static String seal(PrivateKey mine, PublicKey theirs, String id, String text) throws Exception {
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);
        Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
        ci.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key(mine, theirs, id), "AES"), new GCMParameterSpec(128, iv));
        byte[] ct = ci.doFinal(text.getBytes(StandardCharsets.UTF_8));
        byte[] out = new byte[iv.length + ct.length];
        System.arraycopy(iv, 0, out, 0, iv.length);
        System.arraycopy(ct, 0, out, iv.length, ct.length);
        return MeshKeys.b64(out);
    }

    private static String open(PrivateKey mine, PublicKey theirs, String id, String b64) throws Exception {
        byte[] all = MeshKeys.unb64(b64);
        Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
        ci.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key(mine, theirs, id), "AES"), new GCMParameterSpec(128, all, 0, 12));
        return new String(ci.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
    }

    /** Повідомлення з «Поруч», яке хтось доставив на сервер: вміст «MESH:{конверт}» у звичайному чаті. */
    public static String openStored(Context c, String content) {
        String me = EdgeClient.getMyUserId();
        if (c == null || me == null || content == null || !content.startsWith("MESH:")) return null;
        Envelope e = parse(content.substring(5));
        return e != null ? e.text(c, me) : null;
    }
}
