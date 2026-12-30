package com.linkup.linkupmobile.mesh;

import android.content.Context;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Сховище «Поруч» на телефоні (окремо для кожного акаунта): усі конверти, які телефон бачив за останні 48 годин,
 * — свої, отримані й ті, що він лише передає далі. Для кожного: скільки ще «стрибків» дозволено, коли отримано
 * і чи вже доставлено на сервер.
 */
final class MeshStore {

    static final int MAX = 800;

    static final class Item {
        final Envelope env;
        int hops;
        long rx;
        boolean uploaded;
        Item(Envelope env, int hops, long rx, boolean uploaded) { this.env = env; this.hops = hops; this.rx = rx; this.uploaded = uploaded; }
    }

    private final File file;
    private final LinkedHashMap<String, Item> items = new LinkedHashMap<>();

    MeshStore(Context c, String uid) {
        file = new File(c.getApplicationContext().getFilesDir(), "mesh_" + uid + ".json");
        load();
    }

    private void load() {
        if (!file.exists()) return;
        try {
            byte[] b;
            try (FileInputStream in = new FileInputStream(file)) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                b = bo.toByteArray();
            }
            JsonArray a = JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonArray();
            long min = System.currentTimeMillis() - Envelope.MAX_AGE_MS;
            for (JsonElement e : a) {
                JsonObject o = e.getAsJsonObject();
                Envelope env = Envelope.parse(o.get("e").getAsString());
                if (env == null || env.id() == null || env.time() < min) continue;
                items.put(env.id(), new Item(env, o.get("h").getAsInt(), o.get("rx").getAsLong(), o.get("up").getAsBoolean()));
            }
        } catch (Exception ignored) { }
    }

    synchronized void save() {
        JsonArray a = new JsonArray();
        for (Item it : items.values()) {
            JsonObject o = new JsonObject();
            o.addProperty("e", it.env.raw());
            o.addProperty("h", it.hops);
            o.addProperty("rx", it.rx);
            o.addProperty("up", it.uploaded);
            a.add(o);
        }
        File tmp = new File(file.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(a.toString().getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        } catch (Exception e) {
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(file);
    }

    synchronized boolean has(String id) { return items.containsKey(id); }

    /** @return true — новий конверт (раніше не бачили). */
    synchronized boolean add(Envelope e, int hops, boolean uploaded) {
        if (items.containsKey(e.id())) return false;
        items.put(e.id(), new Item(e, hops, System.currentTimeMillis(), uploaded));
        trim();
        return true;
    }

    private void trim() {
        long min = System.currentTimeMillis() - Envelope.MAX_AGE_MS;
        items.values().removeIf(it -> it.env.time() < min);
        while (items.size() > MAX) {
            String first = items.keySet().iterator().next();
            items.remove(first);
        }
    }

    synchronized List<Item> all() {
        List<Item> out = new ArrayList<>(items.values());
        Collections.sort(out, (x, y) -> Long.compare(x.env.time(), y.env.time()));
        return out;
    }

    synchronized List<String> ids(int limit) {
        List<String> ids = new ArrayList<>(items.keySet());
        return ids.size() > limit ? ids.subList(ids.size() - limit, ids.size()) : ids;
    }

    synchronized Item get(String id) { return items.get(id); }

    /** Особисті конверти, яких ще немає на сервері (будь-чиї: телефон допомагає доставити й чужі). */
    synchronized List<Item> pendingUpload(int limit) {
        List<Item> out = new ArrayList<>();
        for (Item it : items.values()) if (!it.env.isRoom() && !it.uploaded) { out.add(it); if (out.size() >= limit) break; }
        return out;
    }

    synchronized void markUploaded(List<String> ids) {
        for (String id : ids) { Item it = items.get(id); if (it != null) it.uploaded = true; }
    }

    synchronized Map<String, Item> snapshot() { return new LinkedHashMap<>(items); }
}
