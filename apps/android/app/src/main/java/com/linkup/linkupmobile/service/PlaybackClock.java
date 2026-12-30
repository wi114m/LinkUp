package com.linkup.linkupmobile.service;

/**
 * Плеєр повідомляє позицію 25 разів на секунду, а системі досить знати про зміни: між ними вона рахує час сама.
 */
public final class PlaybackClock {

    public static final int NONE = 0, POSITION = 1, STATE = 2;
    private static final int DRIFT_MS = 700;

    private boolean known, playing, wait;
    private int position, duration;
    private float speed;
    private long at;

    public void reset() { known = false; duration = 0; }

    public int duration() { return duration; }

    /** NONE — усе йде, як система й рахує; POSITION — перемотали чи змінили швидкість; STATE — старт, пауза, інша тривалість. */
    public int update(boolean playing, boolean wait, int position, int duration, float speed, long now) {
        int change = NONE;
        if (!known || playing != this.playing || wait != this.wait || duration != this.duration) change = STATE;
        else {
            double expected = this.position + (playing ? (now - at) * (double) this.speed : 0);
            if (speed != this.speed || Math.abs(position - expected) > DRIFT_MS) change = POSITION;
        }
        if (change == NONE) return NONE;
        known = true;
        this.playing = playing;
        this.wait = wait;
        this.position = position;
        this.duration = duration;
        this.speed = speed;
        this.at = now;
        return change;
    }
}
