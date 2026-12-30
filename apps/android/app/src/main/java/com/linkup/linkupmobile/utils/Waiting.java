package com.linkup.linkupmobile.utils;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * «Чекають на тебе», етап 1 — без ШІ: прості правила, які знаходять у чатах те, на що від людини
 * чекають відповіді: питання, прохання, дедлайни, згадки. Рядок зникає, щойно людина
 * сама написала в чат (усе, що було до її повідомлення, вважаємо відповіданим).
 *
 * <p>Чиста логіка без Android — перевіряється юніт-тестами (WaitingTest).
 */
public final class Waiting {

    private Waiting() { }

    /** Що від людини чекають. Порядок — важливість (дедлайн найважливіший). */
    public enum Kind { DEADLINE, MENTION, REQUEST, QUESTION }

    /** Скільки днів назад дивимось: старше — вже неактуально. */
    public static final Duration WINDOW = Duration.ofDays(7);

    /** Повідомлення чату (лише те, що потрібно правилам). */
    public static final class Msg {
        public final String id, senderId, senderName, text, replyToId;
        public final Instant at;

        public Msg(String id, String senderId, String senderName, String text, Instant at, String replyToId) {
            this.id = id;
            this.senderId = senderId;
            this.senderName = senderName;
            this.text = text;
            this.at = at;
            this.replyToId = replyToId;
        }
    }

    /** Рядок панелі: чат, найсвіжіше повідомлення, яке чекає, і скільки їх усього. */
    public static final class Item {
        public final String chatId;
        public final boolean group;
        public final Msg msg;
        public final EnumSet<Kind> kinds;
        public final int count;

        Item(String chatId, boolean group, Msg msg, EnumSet<Kind> kinds, int count) {
            this.chatId = chatId;
            this.group = group;
            this.msg = msg;
            this.kinds = kinds;
            this.count = count;
        }

        /** Найважливіший вид — для значка рядка. */
        public Kind main() { return kinds.iterator().next(); }
    }

    // класифікація тексту

    // Межі слова явно через класи літер: \b і \w у Java за замовчуванням лише латинські,
    // а прапорець UNICODE_CHARACTER_CLASS на Android не підтримується (Pattern.compile кидає виняток)
    private static final String W0 = "(?<![\\p{L}\\p{N}_])";
    private static final String W1 = "(?![\\p{L}\\p{N}_])";
    private static final String WORD = "[\\p{L}\\p{N}_']*";

    /** Питальні слова на початку речення (uk / ru / en). */
    private static final Pattern QUESTION_START = Pattern.compile(
            "(^|[.!\\n]\\s*)(чи|коли|де|куди|звідки|як|що|шо|чому|чого|навіщо|нащо|хто|кого|кому|скільки|який|яка|яке|які|котра|котрий"
            + "|ти\\s+(можеш|зможеш|будеш|прийдеш|знаєш|бачив|бачила)|ви\\s+(можете|зможете|будете|прийдете)"
            + "|ли|когда|где|куда|почему|зачем|кто|сколько|какой|какая|какое|какие|ты\\s+(можешь|сможешь|будешь|придешь)"
            + "|when|where|what|why|how|who|which|can\\s+you|could\\s+you|will\\s+you|do\\s+you|did\\s+you|are\\s+you|is\\s+it)" + W1,
            Pattern.UNICODE_CASE | Pattern.CASE_INSENSITIVE);

    private static final Pattern REQUEST = Pattern.compile(
            W0 + "(будь\\s*ласка|будьласка|прошу|please|pls|plz|плз|пліз|пожалуйста|пожалуйста"
            + "|можеш|можете|зможеш|зможете|можешь|можете|сможешь|сможете"
            + "|скинь|скиньте|скинеш|надішли|надішліть|надішлеш|відправ|відправте|відправиш"
            + "|подивись|подивіться|глянь|гляньте|глянеш|перевір|перевірте|перевіриш"
            + "|допоможи|допоможіть|допоможеш|напиши|напишіть|напишеш|передзвони|передзвоніть|набери|наберіть"
            + "|дай\\s+знати|дайте\\s+знати|нагадай|нагадайте|зроби|зробіть|зробиш|принеси|принесіть|підтверди|підтвердіть"
            + "|сделай|сделаешь|посмотри|посмотришь|отправь|пришли|скинешь|помоги|напиши|перезвони"
            + "|can\\s+you|could\\s+you|would\\s+you|send\\s+me|let\\s+me\\s+know|check\\s+(this|it)|call\\s+me)" + W1,
            Pattern.UNICODE_CASE | Pattern.CASE_INSENSITIVE);

    private static final String DAYS = "(понеділ|вівтор|серед|четвер|п'ятниц|суббот|субот|неділ|понедельник|вторник|сред|четверг|пятниц|воскресень)[\\p{L}']*"
            + "|monday|tuesday|wednesday|thursday|friday|saturday|sunday";

    private static final Pattern DEADLINE = Pattern.compile(
            W0 + "(дедлайн" + WORD + "|deadline" + WORD + "|терміново|срочно|asap|urgent" + WORD + "|горить|горит"
            + "|до\\s+(завтра|вечора|ранку|обіду|кінця\\s+(дня|тижня)|вечера|утра|конца\\s+дня|" + DAYS + ")"
            + "|до\\s+\\d{1,2}([:.]\\d{2})?(\\s*(год|годин|часов|ч))?(?![\\d])"
            + "|до\\s+\\d{1,2}\\s+(січ|лют|бер|квіт|трав|черв|лип|серп|верес|жовт|листоп|груд)" + WORD
            + "|сьогодні\\s+до|сегодня\\s+до|завтра\\s+до|здати\\s+до|здача|by\\s+(tomorrow|tonight|today|eod|" + DAYS + "))" + W1,
            Pattern.UNICODE_CASE | Pattern.CASE_INSENSITIVE);

    /** Службові повідомлення й медіа («IMAGE:…», «VOICE:…», «CALL:…») — не текст, правила до них не застосовуємо. */
    private static final Pattern MARKER = Pattern.compile("^[A-Z][A-Z_]{2,}:");

    static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replace('ё', 'е').replace('’', '\'').replace('ʼ', '\'').replace('`', '\'');
    }

    /** Звичайний текст (не медіа й не службове)? */
    public static boolean isText(String content) {
        return content != null && !content.isBlank() && !MARKER.matcher(content).find();
    }

    /**
     * Види очікування в тексті. handles — як до людини звертаються в групах: «@тег», ім'я
     * (лише ціле слово; порожні й короткі за 3 літери ігноруються).
     */
    public static EnumSet<Kind> classify(String content, Collection<String> handles) {
        EnumSet<Kind> out = EnumSet.noneOf(Kind.class);
        if (!isText(content)) return out;
        String t = norm(content.trim());
        if (t.length() < 2) return out;
        if (DEADLINE.matcher(t).find()) out.add(Kind.DEADLINE);
        if (REQUEST.matcher(t).find()) out.add(Kind.REQUEST);
        if (t.indexOf('?') >= 0 || QUESTION_START.matcher(t).find()) out.add(Kind.QUESTION);
        if (handles != null) {
            for (String h : handles) {
                if (h == null) continue;
                String n = norm(h.trim());
                if (n.startsWith("@")) n = n.substring(1);
                if (n.length() < 3) continue;
                Pattern p = Pattern.compile("(^|[^\\p{L}\\p{N}_])@?" + Pattern.quote(n) + "($|[^\\p{L}\\p{N}_])",
                        Pattern.UNICODE_CASE | Pattern.CASE_INSENSITIVE);
                if (p.matcher(t).find()) { out.add(Kind.MENTION); break; }
            }
        }
        return out;
    }

    // що чекає в чаті

    /**
     * Що в чаті чекає на мене: повідомлення інших після мого останнього, за {@link #WINDOW}.
     * В особистому чаті — питання, прохання, дедлайни; у групі — лише згадка мене або відповідь
     * на моє повідомлення (інакше кожне питання в групі «чекало б» на всіх).
     *
     * @param msgs      повідомлення чату в будь-якому порядку
     * @param dismissed id, які людина сама позначила «готово»: вони й усе раніше в чаті більше не показуються
     * @return рядок для панелі або null, якщо нічого не чекає
     */
    public static Item forChat(String chatId, boolean group, List<Msg> msgs, String myId,
                               Collection<String> handles, Instant now, Set<String> dismissed) {
        if (msgs == null || msgs.isEmpty() || myId == null) return null;
        List<Msg> sorted = new ArrayList<>(msgs);
        sorted.removeIf(m -> m == null || m.at == null);
        sorted.sort(Comparator.comparing(m -> m.at));

        Instant cutoff = now.minus(WINDOW);
        Set<String> mine = new HashSet<>();
        Instant myLast = null;
        Instant doneUpTo = null;
        for (Msg m : sorted) {
            if (myId.equals(m.senderId)) {
                mine.add(m.id);
                myLast = m.at;
            }
            if (dismissed != null && m.id != null && dismissed.contains(m.id)) doneUpTo = m.at;
        }

        Msg latest = null;
        EnumSet<Kind> kinds = EnumSet.noneOf(Kind.class);
        int count = 0;
        for (Msg m : sorted) {
            if (myId.equals(m.senderId) || m.at.isBefore(cutoff)) continue;
            if (myLast != null && !m.at.isAfter(myLast)) continue;
            if (doneUpTo != null && !m.at.isAfter(doneUpTo)) continue;
            EnumSet<Kind> k = classify(m.text, group ? handles : null);
            if (group) {
                boolean toMe = k.contains(Kind.MENTION) || (m.replyToId != null && mine.contains(m.replyToId));
                if (!toMe) continue;
                if (k.isEmpty()) k.add(Kind.MENTION);   // відповідь на моє — теж «до мене»
            }
            if (k.isEmpty()) continue;
            kinds.addAll(k);
            latest = m;
            count++;
        }
        return latest == null ? null : new Item(chatId, group, latest, kinds, count);
    }

    /** Порядок панелі: спершу дедлайни, далі — найсвіжіші. */
    public static List<Item> sort(Collection<Item> items) {
        List<Item> out = new ArrayList<>();
        for (Item i : items) if (i != null) out.add(i);
        out.sort(Comparator.<Item, Integer>comparing(i -> i.kinds.contains(Kind.DEADLINE) ? 0 : 1)
                .thenComparing(i -> i.msg.at, Comparator.reverseOrder()));
        return Collections.unmodifiableList(out);
    }
}
