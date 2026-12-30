package com.linkup.linkupmobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.linkup.linkupmobile.utils.AutoDownload;
import com.linkup.linkupmobile.utils.AutoDownload.Kind;

import org.junit.Test;

public class AutoDownloadTest {

    @Test
    public void defaultsLikeTelegram() {
        assertTrue(AutoDownload.def(AutoDownload.PHOTO_WIFI));
        assertTrue(AutoDownload.def(AutoDownload.PHOTO_CELL));
        assertTrue(AutoDownload.def(AutoDownload.VIDEO_WIFI));
        assertFalse(AutoDownload.def(AutoDownload.VIDEO_CELL));
    }

    @Test
    public void meteredPicksMobileKey() {
        assertEquals(AutoDownload.PHOTO_CELL, AutoDownload.key(Kind.PHOTO, true));
        assertEquals(AutoDownload.VIDEO_WIFI, AutoDownload.key(Kind.VIDEO, false));
    }

    @Test
    public void prefDecidesOnlyForOthersMediaOnline() {
        assertFalse(AutoDownload.decide(Kind.VIDEO, true, true, false, false, false));
        assertTrue(AutoDownload.decide(Kind.VIDEO, true, true, false, false, true));
        assertTrue(AutoDownload.decide(Kind.VIDEO, true, true, true, false, false));   // своє
        assertTrue(AutoDownload.decide(Kind.VIDEO, true, true, false, true, false));   // натиснули «завантажити»
        assertTrue(AutoDownload.decide(Kind.PHOTO, false, true, false, false, false)); // офлайн — лише кеш і так
    }

    @Test
    public void manualAllowIsRemembered() {
        assertFalse(AutoDownload.allowed("https://x/1.jpg"));
        AutoDownload.allow("https://x/1.jpg");
        assertTrue(AutoDownload.allowed("https://x/1.jpg"));
        assertFalse(AutoDownload.allowed(null));
    }
}
