package edu.linkup.utils;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public class VideoCacheManager {

    // Створюємо ізольовану папку для медіа-кешу в системному Temp ПК
    private static final String CACHE_DIR = System.getProperty("java.io.tmpdir") + File.separator + "linkup_video_cache";

    static {
        File dir = new File(CACHE_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
    }

    /**
     * Повертає об'єкт файлу в локальному кеші для конкретного URL
     */
    public static File getCachedFile(String videoUrl) {
        String fileName = getCacheFileName(videoUrl);
        return new File(CACHE_DIR + File.separator + fileName);
    }

    /**
     * Перевіряє, чи файл уже завантажений або збережений автороми
     */
    public static boolean isCached(String videoUrl) {
        File file = getCachedFile(videoUrl);
        return file.exists() && file.length() > 0;
    }

    /**
     * 🔥 ДЛЯ ВІДПРАВНИКА: Миттєво копіює надіслане відео в Temp
     */
    public static void cacheFile(File localFile, String videoUrl) {
        if (localFile == null || !localFile.exists()) return;
        try {
            File targetFile = getCachedFile(videoUrl);
            Files.copy(localFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            System.out.println("[VIDEO CACHE] Відео автора успішно закешовано локально: " + targetFile.getAbsolutePath());
        } catch (IOException e) {
            System.err.println("[VIDEO CACHE] Помилка збереження локального файлу в кеш: " + e.getMessage());
        }
    }

    /**
     * 🔥 ДЛЯ ОТРИМУВАЧА: Швидкий HEAD запит до сховища, щоб дізнатися розмір відео без його скачування
     */
    public static long getRemoteFileSize(String videoUrl) {
        try {
            URL url = new URL(videoUrl);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("HEAD");
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(15_000);
            if (conn.getResponseCode() / 100 != 2) { conn.disconnect(); return -1; }
            long length = conn.getContentLengthLong();
            conn.disconnect();
            return length;
        } catch (Exception e) {
            System.err.println("[VIDEO CACHE] Не вдалося отримати розмір відео з сервера: " + e.getMessage());
            return -1;
        }
    }

    /**
     * Ім'я файлу в кеші: хеш повної адреси + ім'я файлу з неї (у сховищі імена унікальні лише в межах
     * папки користувача, тож саме ім'я могло б збігтися в різних людей).
     */
    private static String getCacheFileName(String url) {
        String hash = Integer.toHexString(url.hashCode());
        if (url.contains("/")) {
            String name = url.substring(url.lastIndexOf("/") + 1);
            if (name.contains("?")) name = name.substring(0, name.indexOf("?"));
            if (name.contains("#")) name = name.substring(0, name.indexOf("#"));
            name = name.replaceAll("[^A-Za-z0-9._-]", "_");
            if (!name.isEmpty()) return hash + "_" + name;
        }
        return "video_" + hash + ".mp4";
    }
}