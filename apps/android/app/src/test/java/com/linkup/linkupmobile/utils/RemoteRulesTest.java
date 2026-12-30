package com.linkup.linkupmobile.utils;

import static org.junit.Assert.*;

import com.google.gson.JsonParser;

import org.junit.Test;

import java.time.Instant;

public class RemoteRulesTest {

    private static RemoteRules.Data of(String json) { return RemoteRules.parse(JsonParser.parseString(json).getAsJsonObject()); }

    @Test public void emptyMeansAsBuilt() {
        RemoteRules.Data d = RemoteRules.parse(null);
        assertTrue(d.on("calls"));
        assertEquals(5, d.num("undo_ms", 5, 1, 10), 0);
        assertNull(d.banner);
    }

    @Test public void flagsOnlyBooleans() {
        RemoteRules.Data d = of("{'flags':{'calls':false,'polls':true,'folders':'false','nearby':0,'player':null}}");
        assertFalse(d.on("calls"));
        for (String f : new String[]{"polls", "folders", "nearby", "player", "unknown"}) assertTrue(f, d.on(f));
    }

    @Test public void numbersAreClampedAndBadOnesIgnored() {
        RemoteRules.Data d = of("{'numbers':{'a':999999,'b':-4,'c':'7','d':3}}");
        assertEquals(10, d.num("a", 5, 1, 10), 0);
        assertEquals(1, d.num("b", 5, 1, 10), 0);
        assertEquals(5, d.num("c", 5, 1, 10), 0);
        assertEquals(3, d.num("d", 5, 1, 10), 0);
    }

    @Test public void textsKeepPlaceholders() {
        assertTrue(RemoteRules.safeText("Привіт", "Вітаю"));
        assertTrue(RemoteRules.safeText("%d з %s", "%d of %s"));
        assertFalse("переставлено", RemoteRules.safeText("%d з %s", "%s: %d"));
        assertTrue(RemoteRules.safeText("%1$d з %2$s", "%2$s: %1$d"));
        assertFalse("зайва", RemoteRules.safeText("Привіт", "Привіт, %s"));
        assertFalse("загублена", RemoteRules.safeText("Привіт, %s", "Привіт"));
        assertFalse(RemoteRules.safeText("Привіт", "  "));
        assertFalse(RemoteRules.safeText("Привіт", null));
    }

    @Test public void oneBadTextDoesNotDropOthers() {
        RemoteRules.Data d = of("{'texts':{'en':{'Чати':'Chats!','Є %s':'none','x':5},'de':'?'}}");
        assertEquals(1, d.texts.get("en").size());
        assertEquals("Chats!", d.texts.get("en").get("Чати"));
        assertNull(d.texts.get("de"));
    }

    @Test public void bannerLanguageAndTerm() {
        RemoteRules.Banner b = of("{'banner':{'id':'1','warn':true,'until':'2026-12-22T12:00:00+00:00','text':{'uk':'Роботи','en':'Works'}}}").banner;
        assertTrue(b.warn);
        assertEquals("Роботи", b.text("uk"));
        assertEquals("Works", b.text("de"));
        assertTrue(b.active(Instant.parse("2026-12-22T11:59:59Z")));
        assertFalse(b.active(Instant.parse("2026-12-22T12:00:00Z")));
    }

    @Test public void brokenBannerIsNotShown() {
        assertNull(of("{'banner':{'id':'1','text':{}}}").banner);
        assertNull(of("{'banner':{'text':{'uk':'a'}}}").banner);
        assertNull(of("{'banner':{'id':'1','until':'завтра','text':{'uk':'a'}}}").banner);
        assertNull(of("{'banner':null}").banner);
    }

    @Test public void creditsComeOnePerLine() {
        RemoteRules.Data d = of("{'texts':{'uk':{'credits.dev':'Олена Коваль\\n\\n  void \\n'}}}");
        assertEquals(java.util.Arrays.asList("Олена Коваль", "void"), d.names("credits.dev"));
        assertTrue(d.names("credits.test").isEmpty());
        assertTrue(RemoteRules.parse(null).names("credits.dev").isEmpty());
    }
}
