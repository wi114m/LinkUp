package com.linkup.linkupmobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.linkup.linkupmobile.utils.SignInEvents;

import org.junit.Test;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SignInEventsTest {

    private static JsonArray events(String s) { return JsonParser.parseString(s.replace('\'', '"')).getAsJsonArray(); }

    @Test public void manyLoginsFromOneDeviceAreOneRecord() {
        List<SignInEvents.Device> r = SignInEvents.byDevice(events("[{'id':'1','deviceInfo':'A','sessionId':'s1','active':true,'createdAt':'t1'},"
                + "{'id':'2','deviceInfo':'B','sessionId':'s2','active':true},"
                + "{'id':'3','deviceInfo':'A','sessionId':'s3','active':false},"
                + "{'id':'4','deviceInfo':'A','sessionId':'s4','active':true,'createdAt':'t4'}]"), new HashSet<>());
        assertEquals(2, r.size());
        assertEquals("A", r.get(0).name);
        assertEquals(3, r.get(0).count);
        assertEquals("t4", r.get(0).last.get("createdAt").getAsString());
        assertEquals(Arrays.asList("s1", "s4"), new ArrayList<>(r.get(0).live)); // завершений сеанс закривати не треба
    }

    @Test public void sameEventIsNotShownTwice() {
        Set<String> seen = new HashSet<>();
        JsonArray e = events("[{'id':'1','deviceInfo':'A','sessionId':'s1','active':true}]");
        assertEquals(1, SignInEvents.byDevice(e, seen).size());
        assertTrue(SignInEvents.byDevice(e, seen).isEmpty());
    }

    @Test public void unknownDeviceSurvivesNulls() {
        List<SignInEvents.Device> r = SignInEvents.byDevice(events("[{'id':'1','deviceInfo':null,'sessionId':null,'active':null},{'id':'2','deviceInfo':' '}]"), new HashSet<>());
        assertEquals(1, r.size());
        assertNull(r.get(0).name);
        assertTrue(r.get(0).live.isEmpty());
    }

    @Test public void mergeKeepsBothSessions() {
        Set<String> seen = new HashSet<>();
        SignInEvents.Device a = SignInEvents.byDevice(events("[{'id':'1','deviceInfo':'A','sessionId':'s1','active':true}]"), seen).get(0);
        a.merge(SignInEvents.byDevice(events("[{'id':'2','deviceInfo':'A','sessionId':'s2','active':true}]"), seen).get(0));
        assertEquals(2, a.count);
        assertEquals(2, a.live.size());
    }
}
