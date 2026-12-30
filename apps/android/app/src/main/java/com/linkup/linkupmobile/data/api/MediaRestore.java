package com.linkup.linkupmobile.data.api;

import android.content.Context;
import android.os.SystemClock;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonObject;
import com.linkup.linkupmobile.utils.L;

import java.util.HashMap;
import java.util.Map;

/**
 * Старі файли з чатів прибираються із Supabase (там лише 1 ГБ), коли вже є в архіві на сервері коледжу.
 * Файл не відкрився — просимо повернути (Edge Function upload, дія restore): агент архіву поверне його
 * за хвилину-дві, якщо сервер має світло. Стан пам'ятаємо, щоб не смикати сервер на кожен кадр списку.
 */
public final class MediaRestore {

    public static final String AVAILABLE = "available", QUEUED = "queued", OFFLINE = "offline", MISSING = "missing";

    public interface Result { void on(@NonNull String state); }

    private static final long ASK_AGAIN_MS = 20_000;
    private static final Map<String, String> STATE = new HashMap<>();
    private static final Map<String, Long> ASKED = new HashMap<>();

    private MediaRestore() { }

    /** Файл із нашого сховища (лише такі можна повернути з архіву). */
    public static boolean isOurs(@Nullable String url) {
        return url != null && url.startsWith(EdgeClient.SUPABASE_URL + "/storage/v1/object/public/media/linkup/");
    }

    /** Останній відомий стан (null — ще не питали або файл відкрився). */
    @Nullable
    public static synchronized String state(@Nullable String url) { return url == null ? null : STATE.get(url); }

    /** Файл відкрився — забути про нього. */
    public static synchronized void loaded(@Nullable String url) {
        if (url != null) { STATE.remove(url); ASKED.remove(url); }
    }

    /** Попросити повернути (не частіше ніж раз на 20 с для одного файлу). cb — у головному потоці. */
    public static void request(@Nullable String url, @Nullable Result cb) {
        if (!isOurs(url)) { if (cb != null) cb.on(MISSING); return; }
        synchronized (MediaRestore.class) {
            Long at = ASKED.get(url);
            String known = STATE.get(url);
            if (at != null && known != null && SystemClock.elapsedRealtime() - at < ASK_AGAIN_MS) {
                if (cb != null) cb.on(known);
                return;
            }
            ASKED.put(url, SystemClock.elapsedRealtime());
        }
        EdgeClient.action(EdgeClient.FN_UPLOAD, "restore", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                String s = EdgeClient.str(r, "state");
                if (s == null) s = MISSING;
                synchronized (MediaRestore.class) { STATE.put(url, s); }
                if (cb != null) cb.on(s);
            }

            @Override public void onError(int status, @NonNull String error) {
                // сервер ще без дії restore або без мережі — вважаємо файл недоступним, не смикаємо далі
                synchronized (MediaRestore.class) { STATE.put(url, MISSING); }
                if (cb != null) cb.on(MISSING);
            }
        }, "url", url);
    }

    /** Пояснення для людини: що з файлом зараз. */
    public static void explain(Context c, @Nullable String state) {
        String msg;
        if (QUEUED.equals(state)) msg = L.t("Файл повертається з архіву — за хвилину-дві відкриється");
        else if (OFFLINE.equals(state)) msg = L.t("Файл в архіві, а архів зараз недоступний (немає світла). Відкриється, щойно він повернеться");
        else msg = L.t("Файл більше недоступний");
        Toast.makeText(c, msg, Toast.LENGTH_LONG).show();
    }
}
