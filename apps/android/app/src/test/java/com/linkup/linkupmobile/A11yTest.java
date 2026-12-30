package com.linkup.linkupmobile;

import static org.junit.Assert.assertEquals;

import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.utils.A11y;

import org.junit.Test;

public class A11yTest {

    @Test
    public void foreignMessageHasNoStatus() {
        assertEquals("Оля, 10:05: Привіт", A11y.message("Оля", " Привіт ", "10:05", false, Message.STATUS_READ, false));
    }

    @Test
    public void mineSaysYouAndStatus() {
        assertEquals("Ви, 10:05: Ок. Змінено. Прочитано", A11y.message("Я", "Ок", "10:05", true, Message.STATUS_READ, true));
        assertEquals("Ви: Ок. Надсилається", A11y.message(null, "Ок", null, true, Message.STATUS_SENDING, false));
        assertEquals("Не надіслано", A11y.status(3));
    }

    @Test
    public void chatRowReadsAsSentence() {
        assertEquals("Група Друзі. Непрочитаних: 3. Без звуку. Оля: привіт, 10:05",
                A11y.chat("Друзі", "group", 3, true, false, "Оля: привіт", "10:05"));
        assertEquals("Тарас", A11y.chat("Тарас", "private", 0, false, false, null, null));
    }
}
