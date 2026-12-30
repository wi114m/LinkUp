package com.linkup.linkupmobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.linkup.linkupmobile.utils.AutoDelete;

import org.junit.Test;

public class AutoDeleteTest {

    @Test
    public void onlyServerAllowedValuesAreValid() {
        for (int o : AutoDelete.OPTIONS) assertTrue(AutoDelete.valid(o));
        assertFalse(AutoDelete.valid(5));
        assertFalse(AutoDelete.valid(3600));
    }

    @Test
    public void serviceMessageText() {
        assertNull(AutoDelete.serviceText("привіт"));
        assertNull(AutoDelete.serviceText(null));
        assertTrue(AutoDelete.serviceText("AUTO_DELETE:604800").endsWith(AutoDelete.label(AutoDelete.WEEK)));
        assertEquals(AutoDelete.serviceText("AUTO_DELETE:0"), AutoDelete.serviceText("AUTO_DELETE:зламано"));
    }

    @Test
    public void rememberSanitizes() {
        AutoDelete.remember("c1", AutoDelete.DAY);
        assertEquals(Integer.valueOf(AutoDelete.DAY), AutoDelete.known("c1"));
        AutoDelete.remember("c2", 12345);
        assertEquals(Integer.valueOf(AutoDelete.OFF), AutoDelete.known("c2"));
        assertNull(AutoDelete.known(null));
    }
}
