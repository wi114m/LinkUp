package edu.linkup.utils;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.prefs.Preferences;

/**
 * Режим фокусу: тиша для всіх чатів, крім винятків.
 * Вмикається вручну (на час або «поки не вимкну») чи за щотижневим розкладом.
 * Стан зберігається локально на пристрої (Preferences), окремо для кожного акаунта.
 *
 * Під час фокусу NotificationManager не показує сповіщень і не грає звуків для заблокованих чатів,
 * а вхідні дзвінки від них «дзвонять» беззвучно. Пропущене рахується для підсумку після фокусу.
 */
public final class FocusMode {

    /** «Поки не вимкну». */
    public static final long FOREVER = Long.MAX_VALUE;

    private static final Preferences ROOT = Preferences.userRoot().node("edu/linkup/focus");
    private static Preferences prefs = ROOT.node("default");

    /** chatId → кількість пропущених сповіщень за поточну сесію фокусу (порядок — як надходили). */
    private static final Map<String, Integer> MISSED = new LinkedHashMap<>();

    private FocusMode() {}

    /** Окремі налаштування для кожного акаунта. */
    public static synchronized void bindUser(String userId) {
        prefs = ROOT.node(userId == null || userId.isBlank() ? "default" : userId.replaceAll("[^A-Za-z0-9-]", ""));
        MISSED.clear();
    }

    // ───────────── ручний фокус ─────────────

    /** Увімкнути на хвилини (FOREVER — без обмеження). */
    public static synchronized void startFor(long minutes) {
        long until = minutes == FOREVER ? FOREVER : System.currentTimeMillis() + minutes * 60_000L;
        prefs.putLong("until", until);
        prefs.putBoolean("skipSchedule", false);
    }

    /** До кінця дня (до 23:59:59). */
    public static synchronized void startUntil(LocalDateTime when) {
        long until = when.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        prefs.putLong("until", until);
        prefs.putBoolean("skipSchedule", false);
    }

    /** Завершити зараз. Якщо діє розклад — пропускаємо поточне вікно розкладу. */
    public static synchronized void stop() {
        prefs.putLong("until", 0);
        if (inSchedule(LocalDateTime.now())) {
            prefs.putBoolean("skipSchedule", true);
            prefs.put("skipDate", scheduleWindowKey(LocalDateTime.now()));
        }
    }

    public static long manualUntil() {
        long u = prefs.getLong("until", 0);
        return u > System.currentTimeMillis() ? u : 0;
    }

    // ───────────── розклад ─────────────

    public static boolean scheduleEnabled() { return prefs.getBoolean("schedOn", false); }
    /** Біт 0 — понеділок … біт 6 — неділя. За замовчуванням будні. */
    public static int scheduleDays() { return prefs.getInt("schedDays", 0b0011111); }
    public static LocalTime scheduleStart() { return LocalTime.of(prefs.getInt("schedStart", 9 * 60) / 60, prefs.getInt("schedStart", 9 * 60) % 60); }
    public static LocalTime scheduleEnd() { return LocalTime.of(prefs.getInt("schedEnd", 13 * 60) / 60, prefs.getInt("schedEnd", 13 * 60) % 60); }

    public static synchronized void setSchedule(boolean on, int days, LocalTime start, LocalTime end) {
        prefs.putBoolean("schedOn", on);
        prefs.putInt("schedDays", days & 0b1111111);
        prefs.putInt("schedStart", start.getHour() * 60 + start.getMinute());
        prefs.putInt("schedEnd", end.getHour() * 60 + end.getMinute());
        prefs.putBoolean("skipSchedule", false);
    }

    private static boolean dayOn(DayOfWeek d) { return (scheduleDays() & (1 << (d.getValue() - 1))) != 0; }

    /** Чи потрапляє момент у вікно розкладу (підтримує вікна через північ, напр. 22:00–07:00). */
    public static boolean inSchedule(LocalDateTime t) {
        if (!scheduleEnabled()) return false;
        LocalTime s = scheduleStart(), e = scheduleEnd(), now = t.toLocalTime();
        if (s.equals(e)) return false;
        if (s.isBefore(e)) return dayOn(t.getDayOfWeek()) && !now.isBefore(s) && now.isBefore(e);
        // через північ: вечір цього дня або ранок наступного (день — за початком вікна)
        if (!now.isBefore(s)) return dayOn(t.getDayOfWeek());
        if (now.isBefore(e)) return dayOn(t.getDayOfWeek().minus(1));
        return false;
    }

    /** Ключ поточного вікна розкладу — щоб «Завершити» пропускало лише його. */
    private static String scheduleWindowKey(LocalDateTime t) {
        LocalTime s = scheduleStart(), e = scheduleEnd();
        boolean overnightMorning = s.isAfter(e) && t.toLocalTime().isBefore(e);
        return (overnightMorning ? t.toLocalDate().minusDays(1) : t.toLocalDate()).toString();
    }

    /** Коли закінчиться поточне вікно розкладу. */
    private static LocalDateTime scheduleEndAt(LocalDateTime t) {
        LocalTime e = scheduleEnd();
        LocalDateTime end = t.toLocalDate().atTime(e);
        return end.isAfter(t) ? end : end.plusDays(1);
    }

    private static boolean scheduleActive(LocalDateTime t) {
        if (!inSchedule(t)) return false;
        if (prefs.getBoolean("skipSchedule", false)) {
            if (scheduleWindowKey(t).equals(prefs.get("skipDate", ""))) return false;
            prefs.putBoolean("skipSchedule", false);
        }
        return true;
    }

    // ───────────── стан ─────────────

    public static boolean isActive() {
        return manualUntil() > 0 || scheduleActive(LocalDateTime.now());
    }

    /** true — фокус діє за розкладом (а не ввімкнений вручну). */
    public static boolean bySchedule() {
        return manualUntil() == 0 && scheduleActive(LocalDateTime.now());
    }

    /** Мілісекунди до кінця фокусу; FOREVER — без обмеження; 0 — фокус вимкнено. */
    public static long remainingMs() {
        long now = System.currentTimeMillis();
        long m = manualUntil();
        long manual = m == 0 ? 0 : (m == FOREVER ? FOREVER : m - now);
        long sched = 0;
        LocalDateTime t = LocalDateTime.now();
        if (scheduleActive(t)) {
            sched = java.time.Duration.between(t, scheduleEndAt(t)).toMillis();
        }
        return Math.max(manual, sched);
    }

    // ───────────── винятки ─────────────

    public static Set<String> exceptions() {
        String raw = prefs.get("exceptions", "");
        if (raw.isBlank()) return Collections.emptySet();
        return new LinkedHashSet<>(java.util.Arrays.asList(raw.split(",")));
    }

    public static boolean isException(String chatId) {
        return chatId != null && exceptions().contains(chatId);
    }

    public static synchronized void setException(String chatId, boolean on) {
        if (chatId == null) return;
        Set<String> s = new LinkedHashSet<>(exceptions());
        if (on) s.add(chatId); else s.remove(chatId);
        prefs.put("exceptions", String.join(",", s));
    }

    /** Чи глушити сповіщення з цього чату. null — системні сповіщення: не глушимо. */
    public static boolean blocks(String chatId) {
        return chatId != null && isActive() && !isException(chatId);
    }

    // ───────────── пропущене ─────────────

    public static synchronized void recordMissed(String chatId) {
        if (chatId != null) MISSED.merge(chatId, 1, Integer::sum);
    }

    /** Забрати підсумок пропущеного (і очистити). */
    public static synchronized Map<String, Integer> takeMissed() {
        Map<String, Integer> copy = new LinkedHashMap<>(MISSED);
        MISSED.clear();
        return copy;
    }
}
