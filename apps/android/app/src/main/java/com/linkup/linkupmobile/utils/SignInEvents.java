package com.linkup.linkupmobile.utils;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Події входу з сервера → що показати людині: один запис на пристрій, а не на кожен вхід з нього. */
public final class SignInEvents {

    private SignInEvents() { }

    /** Усі нові входи з одного пристрою. */
    public static final class Device {
        /** Назва пристрою, як її прислав сервер; null — невідомий. */
        public final String name;
        /** Найсвіжіший вхід — його спосіб і час показуємо. */
        public JsonObject last;
        public int count;
        /** Сеанси, що ще діють, — усі їх закриває «Це не я». */
        public final Set<String> live = new LinkedHashSet<>();

        Device(String name) { this.name = name; }

        /** Ще входи з цього ж пристрою, поки шторка чекала черги. */
        public void merge(Device o) {
            last = o.last;
            count += o.count;
            live.addAll(o.live);
        }
    }

    /**
     * @param events від найдавнішої до найсвіжішої
     * @param seen   id уже врахованих подій (доповнюється)
     */
    public static List<Device> byDevice(Iterable<JsonElement> events, Set<String> seen) {
        Map<String, Device> out = new LinkedHashMap<>();
        for (JsonElement e : events) {
            if (!e.isJsonObject()) continue;
            JsonObject ev = e.getAsJsonObject();
            String id = str(ev, "id");
            if (id == null || !seen.add(id)) continue;
            String name = str(ev, "deviceInfo");
            if (name != null && name.trim().isEmpty()) name = null;
            Device d = out.get(name);
            if (d == null) out.put(name, d = new Device(name));
            d.last = ev;
            d.count++;
            String session = str(ev, "sessionId");
            if (session != null && ev.has("active") && !ev.get("active").isJsonNull() && ev.get("active").getAsBoolean()) d.live.add(session);
        }
        return new ArrayList<>(out.values());
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }
}
