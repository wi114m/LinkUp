package com.linkup.linkupmobile.utils;

/**
 * Шифрування тепер повністю на сервері (Edge Functions): клієнт отримує вже розшифровані
 * імена й повідомлення і не тримає жодних ключів.
 *
 * Клас лишився, щоб старі виклики в UI компілювались: decrypt() завжди повертає null,
 * а код-викликач у такому разі показує текст як є.
 */
@Deprecated
public final class SecurityUtils {

    private SecurityUtils() { }

    /** Завжди null — дані з сервера вже розшифровані. */
    public static String decrypt(String text) {
        return null;
    }
}
