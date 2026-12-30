package com.linkup.linkupmobile.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** «Поділитися → LinkUp»: чужий застосунок не може підсунути наші власні файли. */
public class SafeLinksShareTest {
    private static final String PKG = "com.linkup.linkupmobile";

    @Test public void acceptsOtherApps() {
        assertTrue(SafeLinks.isForeign(PKG, "content", "media"));
        assertTrue(SafeLinks.isForeign(PKG, "content", "com.google.android.apps.photos.contentprovider"));
        assertTrue(SafeLinks.isForeign(PKG, "content", "10@media"));
        assertTrue(SafeLinks.isForeign(PKG, "content", "com.linkup.linkupmobileother.files"));
    }

    @Test public void rejectsFilesAndOwnProviders() {
        assertFalse(SafeLinks.isForeign(PKG, "file", ""));
        assertFalse(SafeLinks.isForeign(PKG, "file", "media"));
        assertFalse(SafeLinks.isForeign(PKG, null, "media"));
        assertFalse(SafeLinks.isForeign(PKG, "content", null));
        assertFalse(SafeLinks.isForeign(PKG, "content", PKG + ".fileprovider"));
        assertFalse(SafeLinks.isForeign(PKG, "content", "0@" + PKG + ".fileprovider"));
        assertFalse(SafeLinks.isForeign(PKG, "content", "COM.LinkUp.LinkUpMobile.FileProvider"));
    }
}
