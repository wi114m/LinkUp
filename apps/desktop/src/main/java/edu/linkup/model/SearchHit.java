package edu.linkup.model;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Один результат пошуку в чаті: повідомлення, фрагмент тексту навколо збігу і де в ньому
 * підсвітити шукане. Для голосових фрагмент — з розшифровки, а {@code fullText} — уся
 * розшифровка (щоб розгорнути її в бульбашці без ще одного запиту).
 *
 * @param messageId повідомлення, до якого переходити
 * @param kind      текст чи голосове
 * @param senderId  автор (може бути null для системних)
 * @param sender    ім'я автора для підпису (може бути null)
 * @param time      час повідомлення (локальний)
 * @param snippet   фрагмент із «…» там, де текст обрізано
 * @param hits      діапазони збігів у snippet, [start, end) у символах UTF-16
 * @param count     скільки всього збігів у повідомленні
 * @param fullText  уся розшифровка голосового; для тексту — null
 */
public record SearchHit(String messageId, Kind kind, String senderId, String sender, LocalDateTime time,
                        String snippet, List<int[]> hits, int count, String fullText) {

    /** Звідки збіг. */
    public enum Kind { TEXT, VOICE }

    public SearchHit {
        hits = hits == null ? List.of() : List.copyOf(hits);
    }

    public boolean isVoice() { return kind == Kind.VOICE; }
}
