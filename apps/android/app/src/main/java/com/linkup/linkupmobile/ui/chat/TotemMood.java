package com.linkup.linkupmobile.ui.chat;

import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.model.Streak;
import com.linkup.linkupmobile.ui.custom.TotemView;
import com.linkup.linkupmobile.utils.L;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Настрій тотема з самої розмови — рахується лише на телефоні з подій чату, текст нікуди не передається.
 * Давно не писали — дрімає; багато різких слів і сердитих емодзі — супиться;
 * обмінялись голосовими або засипали одне одного сердечками — підстрибує від радості.
 */
public final class TotemMood {

    public static final class Result {
        public final TotemView.Mood mood; // null — звичайний (радіє, коли сьогодні написали обоє)
        public final String note;
        Result(TotemView.Mood mood, String note) { this.mood = mood; this.note = note; }
    }

    private static final String[] ANGRY = {"😡", "🤬", "😠", "💢", "👿", "🖕", "😤"};
    private static final String[] LOVE = {"❤", "🥰", "😍", "😘", "💕", "💖", "💗", "🫶", "🤗"};
    private static final Pattern CAPS = Pattern.compile("\\b[\\p{Lu}]{4,}\\b");

    private TotemMood() { }

    public static Result of(List<Message> msgs, String myId, Streak s, boolean group) {
        if (s == null || !s.any() || msgs == null || msgs.isEmpty()) return new Result(null, null);
        long now = System.currentTimeMillis();
        long last = 0;
        int angry = 0, love = 0;
        Set<String> voiceFrom = new HashSet<>();
        int seen = 0;
        for (int i = msgs.size() - 1; i >= 0 && seen < 60; i--) {
            Message m = msgs.get(i);
            if (m == null || m.getId() == null || m.getId().startsWith("temp_")) continue;
            long t = time(m);
            if (t <= 0) continue;
            seen++;
            last = Math.max(last, t);
            long age = now - t;
            if (age > 6 * 3600_000L) break;
            String raw = m.getRaw() != null ? m.getRaw() : m.getContent();
            if (raw == null) raw = "";
            if (raw.startsWith("VOICE:") && age < 3 * 3600_000L && m.getSenderId() != null) voiceFrom.add(m.getSenderId());
            if (!raw.startsWith("VOICE:") && !raw.startsWith("IMAGE:") && !raw.startsWith("E2E:")) {
                for (String e : ANGRY) if (raw.contains(e)) { angry++; break; }
                if (raw.contains("!!!")) angry++;
                Matcher cm = CAPS.matcher(raw);
                int caps = 0;
                while (cm.find()) caps++;
                if (caps >= 2) angry++;
                for (String e : LOVE) if (raw.contains(e)) { love++; break; }
            }
            if (m.getReactions() != null) for (Message.Reaction r : m.getReactions()) {
                if (r == null || r.emoji == null) continue;
                if (r.emoji.contains("😡") || r.emoji.contains("👎") || r.emoji.contains("🤬")) angry += r.count;
                if (r.emoji.contains("❤") || r.emoji.contains("🥰") || r.emoji.contains("🔥")) love += r.count;
            }
        }
        if (last > 0 && now - last > 20 * 3600_000L) return new Result(TotemView.Mood.SLEEP, L.t("Задрімав — ви давно не писали одне одному"));
        if (angry >= 3) return new Result(TotemView.Mood.GRUMPY,
                group ? L.t("Супиться — у групі гаряче. Може, час видихнути?") : L.t("Супиться — схоже, ви посварились. Помиріться 🙂"));
        boolean voices = group ? voiceFrom.size() >= 2 : voiceFrom.size() >= 2 || (voiceFrom.contains(myId) && voiceFrom.size() == 2);
        if (voices) return new Result(TotemView.Mood.EXCITED, L.t("Підстрибує від радості — ви обмінялись голосовими"));
        if (love >= 3) return new Result(TotemView.Mood.EXCITED, L.t("Підстрибує від радості — стільки сердечок!"));
        return new Result(null, null);
    }

    private static long time(Message m) {
        String iso = m.getCreatedAt() != null ? m.getCreatedAt() : m.getTimestamp();
        if (iso == null || iso.length() < 10) return 0;
        try { return OffsetDateTime.parse(iso).toInstant().toEpochMilli(); } catch (Exception e) { }
        try { return Instant.parse(iso).toEpochMilli(); } catch (Exception e) { return 0; }
    }
}
