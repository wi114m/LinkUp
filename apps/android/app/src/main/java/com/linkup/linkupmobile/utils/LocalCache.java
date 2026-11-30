package com.linkup.linkupmobile.utils;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Невеликий дисковий кеш відповідей сервера (список чатів, останні повідомлення чату, оформлення).
 * Екран показує збережене миттєво, а свіжі дані з мережі підміняють його, щойно прийдуть.
 * Усе читання/запис — у фоновому потоці IO.
 */
public final class LocalCache {

    /** Один фоновий потік для розбору JSON і роботи з файлами (не займає головний потік). */
    public static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "lu-io");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    private static volatile File dir;

    private LocalCache() { }

    public static void init(Context ctx) {
        dir = new File(ctx.getApplicationContext().getCacheDir(), "lu_cache");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
    }

    private static File file(String key) {
        if (dir == null || key == null) return null;
        return new File(dir, key.replaceAll("[^A-Za-z0-9_-]", "_") + ".json");
    }

    /** Синхронне читання — викликати лише з фонового потоку. */
    public static String read(String key) {
        File f = file(key);
        if (f == null || !f.exists()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int off = 0, n;
            while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
            return new String(b, 0, off, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    /** Синхронний запис (атомарно через тимчасовий файл) — з фонового потоку. */
    public static void write(String key, String value) {
        File f = file(key);
        if (f == null || value == null) return;
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(value.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(f);
    }

    /** Асинхронний запис. */
    public static void put(String key, String value) {
        IO.execute(() -> write(key, value));
    }

    /** Вихід з акаунта — стираємо все. */
    public static void clear() {
        IO.execute(() -> {
            File d = dir;
            File[] fs = d != null ? d.listFiles() : null;
            if (fs != null) for (File f : fs) //noinspection ResultOfMethodCallIgnored
                f.delete();
        });
    }
}
