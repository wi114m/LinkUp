package com.linkup.linkupmobile.utils;

/**
 * Зменшені копії картинок із Cloudinary: замість оригіналу (часто кілька МБ) просимо сервер
 * віддати картинку потрібного розміру. Аватар у списку — 52dp, тож 3–4 МБ фото йому ні до чого.
 * Анімовані GIF лишаються анімованими (Cloudinary масштабує їх покадрово).
 */
public final class Img {

    private static final String MARK = "/image/upload/";

    private Img() { }

    /** Аватар: квадрат ~200px. */
    public static String avatar(String url) {
        return transform(url, "c_fill,w_200,h_200,q_auto");
    }

    /** Великий аватар (профіль, шапка): ~480px. */
    public static String avatarLarge(String url) {
        return transform(url, "c_fill,w_480,h_480,q_auto");
    }

    /** Фото в повідомленні (прев'ю в бульбашці): до 720px по більшій стороні. */
    public static String photo(String url) {
        return transform(url, "c_limit,w_720,h_720,q_auto");
    }

    private static String transform(String url, String t) {
        if (url == null || !url.contains("res.cloudinary.com")) return url;
        int i = url.indexOf(MARK);
        if (i < 0) return url;
        int s = i + MARK.length();
        int e = url.indexOf('/', s);
        if (e < 0) return url;
        String seg = url.substring(s, e);
        // уже є трансформація (c_..., w_..., so_... тощо) — не чіпаємо
        if (seg.matches("^[a-z]{1,3}_.*") || seg.contains(",")) return url;
        return url.substring(0, s) + t + "/" + url.substring(s);
    }
}
