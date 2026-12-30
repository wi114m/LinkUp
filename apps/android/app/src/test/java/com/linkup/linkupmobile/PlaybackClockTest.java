package com.linkup.linkupmobile;

import static org.junit.Assert.assertEquals;

import com.linkup.linkupmobile.service.PlaybackClock;

import org.junit.Test;

public class PlaybackClockTest {

    @Test public void ordinaryPlaybackIsSilent() {
        PlaybackClock c = new PlaybackClock();
        assertEquals(PlaybackClock.STATE, c.update(true, false, 0, 60_000, 1f, 1_000));
        for (int ms = 40; ms < 50_000; ms += 40) assertEquals(PlaybackClock.NONE, c.update(true, false, ms, 60_000, 1f, 1_000 + ms));
    }

    @Test public void doubleSpeedIsAlsoSilent() {
        PlaybackClock c = new PlaybackClock();
        c.update(true, false, 0, 60_000, 2f, 0);
        assertEquals(PlaybackClock.NONE, c.update(true, false, 20_000, 60_000, 2f, 10_000));
    }

    @Test public void seekAndSpeedMoveOnlyThePosition() {
        PlaybackClock c = new PlaybackClock();
        c.update(true, false, 0, 60_000, 1f, 0);
        assertEquals(PlaybackClock.POSITION, c.update(true, false, 30_000, 60_000, 1f, 100));
        assertEquals(PlaybackClock.POSITION, c.update(true, false, 30_100, 60_000, 1.5f, 200));
    }

    @Test public void pauseHoldsThePosition() {
        PlaybackClock c = new PlaybackClock();
        c.update(true, false, 0, 60_000, 1f, 0);
        assertEquals(PlaybackClock.STATE, c.update(false, false, 5_000, 60_000, 1f, 5_000));
        assertEquals(PlaybackClock.NONE, c.update(false, false, 5_000, 60_000, 1f, 900_000));
        assertEquals(PlaybackClock.POSITION, c.update(false, false, 9_000, 60_000, 1f, 900_100)); // перемотали на паузі
    }

    @Test public void newTrackIsAlwaysReported() {
        PlaybackClock c = new PlaybackClock();
        c.update(true, false, 0, 60_000, 1f, 0);
        c.reset();
        assertEquals(PlaybackClock.STATE, c.update(true, false, 0, 60_000, 1f, 0));
    }
}
