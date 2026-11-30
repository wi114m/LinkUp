package com.linkup.linkupmobile.mesh;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.utils.SecureStore;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.HashMap;
import java.util.Map;

/**
 * Ключі «Поруч» для кожного акаунта: пара для підпису (ECDSA P-256) і пара для шифрування (ECDH P-256).
 * Приватні ключі — лише на телефоні (зашифровані Keystore-ключем через SecureStore), публічні — на сервері
 * (users.mesh_pub), щоб інші могли заздалегідь, поки є інтернет, завантажити ключі своїх контактів і без мережі
 * перевіряти, що повідомлення справді від них.
 */
public final class MeshKeys {

    private MeshKeys() { }

    private static final long REFRESH_MS = 12 * 3600_000L;

    /** Ключ контакту: ім'я, аватар і публічні ключі. */
    public static final class Peer {
        public final String id, name, avatar, sign, dh;
        Peer(String id, String name, String avatar, String sign, String dh) {
            this.id = id; this.name = name; this.avatar = avatar; this.sign = sign; this.dh = dh;
        }
    }

    private static SharedPreferences p(Context c, String uid) {
        return c.getApplicationContext().getSharedPreferences("lu_mesh_" + uid, Context.MODE_PRIVATE);
    }

    static String b64(byte[] b) { return Base64.encodeToString(b, Base64.NO_WRAP); }
    static byte[] unb64(String s) { return Base64.decode(s, Base64.NO_WRAP); }

    // ───────── свої ключі ─────────

    private static final Map<String, KeyPair[]> MINE = new HashMap<>();

    /** [0] — підпис, [1] — шифрування. Створюються при першому зверненні. */
    static synchronized KeyPair[] mine(Context c, String uid) {
        KeyPair[] k = MINE.get(uid);
        if (k != null) return k;
        SharedPreferences sp = p(c, uid);
        try {
            String s = sp.getString("sign", null), d = sp.getString("dh", null);
            if (s != null && d != null) {
                k = new KeyPair[]{load(s), load(d)};
            }
        } catch (Exception ignored) { k = null; }
        if (k == null) {
            try {
                KeyPair s = gen(), d = gen();
                sp.edit().putString("sign", store(s)).putString("dh", store(d)).putBoolean("registered", false).commit();
                k = new KeyPair[]{s, d};
            } catch (Exception e) {
                return null;
            }
        }
        MINE.put(uid, k);
        return k;
    }

    private static KeyPair gen() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        return g.generateKeyPair();
    }

    private static String store(KeyPair kp) {
        JsonObject o = new JsonObject();
        o.addProperty("pub", b64(kp.getPublic().getEncoded()));
        o.addProperty("priv", b64(kp.getPrivate().getEncoded()));
        return SecureStore.encrypt(o.toString());
    }

    private static KeyPair load(String stored) throws Exception {
        JsonObject o = JsonParser.parseString(SecureStore.decrypt(stored)).getAsJsonObject();
        KeyFactory f = KeyFactory.getInstance("EC");
        PublicKey pub = f.generatePublic(new X509EncodedKeySpec(unb64(o.get("pub").getAsString())));
        PrivateKey priv = f.generatePrivate(new PKCS8EncodedKeySpec(unb64(o.get("priv").getAsString())));
        return new KeyPair(pub, priv);
    }

    static PublicKey pub(String b64spki) throws Exception {
        return KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(unb64(b64spki)));
    }

    // ───────── ключі контактів (кеш для роботи без мережі) ─────────

    public static Map<String, Peer> peers(Context c, String uid) {
        Map<String, Peer> out = new HashMap<>();
        try {
            JsonElement e = JsonParser.parseString(p(c, uid).getString("peers", "{}"));
            for (Map.Entry<String, JsonElement> x : e.getAsJsonObject().entrySet()) {
                JsonObject o = x.getValue().getAsJsonObject();
                out.put(x.getKey(), new Peer(x.getKey(), EdgeClient.str(o, "name"), EdgeClient.str(o, "avatar"),
                        EdgeClient.str(o, "s"), EdgeClient.str(o, "d")));
            }
        } catch (Exception ignored) { }
        return out;
    }

    public static boolean hasPeers(Context c, String uid) {
        return !peers(c, uid).isEmpty();
    }

    public static long peersUpdatedAt(Context c, String uid) {
        return p(c, uid).getLong("peers_at", 0);
    }

    /**
     * Поки є інтернет: створити ключі (якщо ще немає), зареєструвати свій публічний ключ і
     * оновити ключі контактів. Викликати при відкритті застосунку.
     */
    public static void prepare(Context c) {
        Context app = c.getApplicationContext();
        String uid = EdgeClient.getMyUserId();
        if (uid == null || !EdgeClient.hasSession()) return;
        new Thread(() -> {
            KeyPair[] k = mine(app, uid);
            if (k == null) return;
            SharedPreferences sp = p(app, uid);
            if (!sp.getBoolean("registered", false)) {
                JsonObject pub = new JsonObject();
                pub.addProperty("s", b64(k[0].getPublic().getEncoded()));
                pub.addProperty("d", b64(k[1].getPublic().getEncoded()));
                EdgeClient.action(EdgeClient.FN_PROFILE, "mesh-key", new EdgeClient.ResultCallback() {
                    @Override public void onSuccess(@androidx.annotation.NonNull JsonObject r) {
                        sp.edit().putBoolean("registered", true).apply();
                        refreshPeers(app, uid, true);
                    }
                    @Override public void onError(int status, @androidx.annotation.NonNull String error) { }
                }, "pub", pub.toString());
            } else {
                refreshPeers(app, uid, false);
            }
        }, "mesh-prepare").start();
    }

    static void refreshPeers(Context app, String uid, boolean force) {
        SharedPreferences sp = p(app, uid);
        if (!force && System.currentTimeMillis() - sp.getLong("peers_at", 0) < REFRESH_MS) return;
        EdgeClient.action(EdgeClient.FN_PROFILE, "mesh-keys", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@androidx.annotation.NonNull JsonObject r) {
                JsonObject keys = EdgeClient.obj(r, "keys");
                if (keys == null) return;
                JsonObject out = new JsonObject();
                for (Map.Entry<String, JsonElement> e : keys.entrySet()) {
                    try {
                        JsonObject o = e.getValue().getAsJsonObject();
                        JsonObject pk = JsonParser.parseString(EdgeClient.str(o, "pub")).getAsJsonObject();
                        JsonObject x = new JsonObject();
                        x.addProperty("name", EdgeClient.str(o, "name"));
                        x.addProperty("avatar", EdgeClient.str(o, "avatar"));
                        x.addProperty("s", pk.get("s").getAsString());
                        x.addProperty("d", pk.get("d").getAsString());
                        out.add(e.getKey(), x);
                    } catch (Exception ignored) { }
                }
                sp.edit().putString("peers", out.toString()).putLong("peers_at", System.currentTimeMillis()).apply();
            }
            @Override public void onError(int status, @androidx.annotation.NonNull String error) { }
        });
    }
}
