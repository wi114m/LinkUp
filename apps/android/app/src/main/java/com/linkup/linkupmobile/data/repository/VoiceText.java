package com.linkup.linkupmobile.data.repository;

import androidx.annotation.NonNull;

import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LocalCache;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Голосове → текст: сервер (функція "voice") розпізнає кожне голосове один раз і пам'ятає; телефон теж
 * зберігає готове, тож удруге текст з'являється миттєво й без мережі. Усе — на головному потоці.
 */
public final class VoiceText {

    public interface Done { /** error — готовий текст для людини або null. */ void done(String error); }

    private static final Map<String, String> texts = new HashMap<>();
    private static final Set<String> open = new HashSet<>(), loading = new HashSet<>();

    private VoiceText() { }

    /** Розпізнаний текст або null; "" — слів не почули. */
    public static String text(String id) { return texts.get(id); }
    public static boolean isOpen(String id) { return open.contains(id) && texts.containsKey(id); }
    public static boolean isLoading(String id) { return loading.contains(id); }

    /** Показати / сховати текст. changed — рядок треба перемалювати. */
    public static void toggle(String id, Runnable changed, Done cb) {
        if (id == null || loading.contains(id)) return;
        if (texts.containsKey(id)) {
            if (!open.remove(id)) open.add(id);
            changed.run();
            return;
        }
        loading.add(id);
        changed.run();
        final String me = EdgeClient.getMyUserId();
        LocalCache.IO.execute(() -> {
            String saved = LocalCache.read(key(me, id));
            EdgeClient.main(() -> {
                if (saved != null) { ready(id, saved, changed, cb); return; }
                EdgeClient.action("voice", "transcribe", new EdgeClient.ResultCallback() {
                    @Override public void onSuccess(@NonNull JsonObject r) {
                        String t = EdgeClient.str(r, "text");
                        t = t != null ? t.trim() : "";
                        if (!t.isEmpty()) LocalCache.put(key(me, id), t);
                        ready(id, t, changed, cb);
                    }
                    @Override public void onError(int status, @NonNull String error) {
                        loading.remove(id);
                        changed.run();
                        cb.done(message(status, error));
                    }
                }, "messageId", id);
            });
        });
    }

    private static String key(String me, String id) { return "voicetext_" + me + "_" + id; }

    private static void ready(String id, String t, Runnable changed, Done cb) {
        loading.remove(id);
        texts.put(id, t);
        open.add(id);
        changed.run();
        cb.done(null);
    }

    private static String message(int status, String error) {
        if (status == EdgeClient.STATUS_NETWORK) return L.t("Немає з'єднання з сервером");
        if (error.contains("STT_NOT_CONFIGURED") || (status == 404 && !error.contains("Message")))
            return L.t("Розшифровка ще не ввімкнена на сервері");
        if (status == 429) return L.t("Забагато розшифровок поспіль, спробуйте за хвилину");
        if (status == 413) return L.t("Голосове задовге для розшифровки");
        return L.t("Не вдалося розшифрувати голосове");
    }
}
