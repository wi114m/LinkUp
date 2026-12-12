package edu.linkup.utils;

import java.util.Locale;

/**
 * Адреси медіа LinkUp.
 *
 * <ul>
 *   <li>Наші файли лежать у Supabase Storage, публічний бакет «media»:
 *       {@code {SUPABASE_URL}/storage/v1/object/public/media/linkup/<папка>/<userId>/<ім'я>.<розш>}.
 *       Трансформацій (ресайз, кадр відео) Storage не вміє: файл беремо як є і масштабуємо на клієнті.</li>
 *   <li>Обкладинка відео — той самий шлях з розширенням {@code .jpg} (сервер кладе її поруч).</li>
 *   <li>Старі адреси Cloudinary ({@code res.cloudinary.com}) мертві: файли видалено разом з акаунтом.</li>
 * </ul>
 */
public final class MediaUrls {

    private MediaUrls() {}

    /** Початок адреси будь-якого нашого файлу. */
    public static final String STORAGE_PREFIX =
            EdgeFunctionClient.supabaseUrl() + "/storage/v1/object/public/media/linkup/";

    /** Наш файл у Supabase Storage (для нього має сенс просити повернення з архіву). */
    public static boolean isOurs(String url) {
        return url != null && url.startsWith(STORAGE_PREFIX);
    }

    /** Стара адреса Cloudinary: файлу там більше немає — одразу заглушка, без запитів і повторів. */
    public static boolean isLegacyCloudinary(String url) {
        if (url == null) return false;
        String u = url.toLowerCase(Locale.ROOT);
        return u.startsWith("https://res.cloudinary.com/") || u.startsWith("http://res.cloudinary.com/");
    }

    /** Адреса без фрагмента (#…) і параметрів (?…). */
    static String stripQuery(String url) {
        int cut = url.length();
        int q = url.indexOf('?'), h = url.indexOf('#');
        if (q >= 0) cut = Math.min(cut, q);
        if (h >= 0) cut = Math.min(cut, h);
        return url.substring(0, cut);
    }

    /**
     * Кадр-прев'ю відео: для наших — та сама адреса з {@code .jpg} замість розширення;
     * для решти (локальні файли, мертвий Cloudinary) — null, показуємо заглушку відео.
     */
    public static String videoPoster(String videoUrl) {
        if (!isOurs(videoUrl)) return null;
        String base = stripQuery(videoUrl);
        int slash = base.lastIndexOf('/');
        int dot = base.lastIndexOf('.');
        return dot > slash ? base.substring(0, dot) + ".jpg" : base + ".jpg";
    }
}
