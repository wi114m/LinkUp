package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.SoundPool;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.View;

import com.linkup.linkupmobile.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Тихі звуки інтерфейсу (як в iMessage й на iPhone): надіслано, нове повідомлення у відкритому чаті, реакція,
 * а також ледь чутні «клацання» разом із вібровідгуком — перемикач, затискання, свайп до порогу, запис голосового.
 * Грають лише коли телефон не в беззвучному / вібро-режимі і перемикач «Звуки в чаті» увімкнений.
 *
 * TICK / TOCK / POP синтезуються кодом при першому використанні (кілька мс, затухаючий тон) — без файлів.
 */
public final class UiSounds {

    private UiSounds() { }

    public static final int SEND = 0, RECEIVE = 1, TAP = 2;
    /** Легке «тік» — перемикач, поріг свайпу (як клацання перемикача в iOS). */
    public static final int TICK = 3;
    /** Глухіше «ток» — затискання, відкриття контекстного меню (як ліхтарик на iPhone). */
    public static final int TOCK = 4;
    /** М'яке «поп» — фіксація (закріпити запис голосового, готово). */
    public static final int POP = 5;

    private static final int COUNT = 6;
    private static final float[] VOLUME = {0.32f, 0.38f, 0.22f, 0.16f, 0.2f, 0.16f};

    private static SoundPool pool;
    private static final int[] ids = new int[COUNT];
    private static final boolean[] ready = new boolean[COUNT];
    private static long lastReceive;

    private static synchronized void init(Context c) {
        if (pool != null) return;
        pool = new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        pool.setOnLoadCompleteListener((p, id, status) -> {
            for (int i = 0; i < ids.length; i++) if (ids[i] == id && status == 0) ready[i] = true;
        });
        Context app = c.getApplicationContext();
        ids[SEND] = pool.load(app, R.raw.lu_snd_send, 1);
        ids[RECEIVE] = pool.load(app, R.raw.lu_snd_receive, 1);
        ids[TAP] = pool.load(app, R.raw.lu_snd_tap, 1);
        ids[TICK] = loadSynth(app, "tick", 2100f, 0f, 0.010f, 0.0022f);
        ids[TOCK] = loadSynth(app, "tock", 950f, 1450f, 0.018f, 0.0045f);
        ids[POP] = loadSynth(app, "pop", 520f, 1250f, 0.045f, 0.012f);
    }

    /** Завантажити заздалегідь (при відкритті чату), щоб перший звук не запізнювався. */
    public static void warmUp(Context c) {
        if (c != null && AppPrefs.uiSounds(c)) init(c);
    }

    public static void play(Context c, int which) {
        if (c == null || which < 0 || which >= COUNT || !AppPrefs.uiSounds(c)) return;
        AudioManager am = c.getSystemService(AudioManager.class);
        if (am != null && am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) return;
        if (which == RECEIVE) { // пачка повідомлень — один звук
            long now = System.currentTimeMillis();
            if (now - lastReceive < 700) return;
            lastReceive = now;
        }
        init(c);
        if (ready[which] && ids[which] != 0) pool.play(ids[which], VOLUME[which], VOLUME[which], 1, 0, 1f);
    }

    /**
     * Вібровідгук + ледь чутний звук до нього (як на iPhone: дотик і клацання разом).
     * hapticConstant — HapticFeedbackConstants.*; звук підбирається сам.
     */
    public static void feedback(View v, int hapticConstant) {
        if (v == null) return;
        try { v.performHapticFeedback(hapticConstant); } catch (Throwable ignored) { }
        int sound;
        switch (hapticConstant) {
            case HapticFeedbackConstants.LONG_PRESS:
                sound = TOCK;
                break;
            case HapticFeedbackConstants.VIRTUAL_KEY:
                sound = POP;
                break;
            default:
                sound = TICK;
        }
        if (Build.VERSION.SDK_INT >= 30 && hapticConstant == HapticFeedbackConstants.CONFIRM) sound = POP;
        play(v.getContext(), sound);
    }

    // Синтез

    /**
     * Короткий затухаючий тон у WAV (кеш застосунку; при першому використанні) → SoundPool.
     * f0 — початкова частота, f1 — кінцева (0 — як f0; інакше легкий «чирп»), len — секунди, tau — стала затухання.
     */
    private static int loadSynth(Context app, String name, float f0, float f1, float len, float tau) {
        try {
            File f = new File(app.getCacheDir(), "lu_ui_" + name + "_v1.wav");
            if (!f.isFile() || f.length() < 64) writeWav(f, synth(f0, f1 == 0f ? f0 : f1, len, tau));
            return pool.load(f.getAbsolutePath(), 1);
        } catch (Throwable t) {
            return 0;
        }
    }

    private static final int RATE = 44100;

    private static short[] synth(float f0, float f1, float len, float tau) {
        int n = Math.max(32, Math.round(len * RATE));
        short[] out = new short[n];
        double phase = 0;
        int attack = Math.max(1, Math.round(0.0006f * RATE)); // без різкого клацання на старті
        for (int i = 0; i < n; i++) {
            double t = i / (double) RATE;
            double k = i / (double) n;
            double freq = f0 + (f1 - f0) * k;
            phase += 2 * Math.PI * freq / RATE;
            double env = Math.exp(-t / tau) * Math.min(1.0, i / (double) attack);
            // основний тон + тиха октава зверху — звук «скляніший», як в iOS
            double s = Math.sin(phase) * 0.85 + Math.sin(phase * 2) * 0.15;
            out[i] = (short) Math.round(s * env * 0.9 * Short.MAX_VALUE);
        }
        return out;
    }

    private static void writeWav(File f, short[] pcm) throws IOException {
        int dataLen = pcm.length * 2;
        ByteBuffer b = ByteBuffer.allocate(44 + dataLen).order(ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[]{'R', 'I', 'F', 'F'}).putInt(36 + dataLen).put(new byte[]{'W', 'A', 'V', 'E'});
        b.put(new byte[]{'f', 'm', 't', ' '}).putInt(16).putShort((short) 1).putShort((short) 1)
                .putInt(RATE).putInt(RATE * 2).putShort((short) 2).putShort((short) 16);
        b.put(new byte[]{'d', 'a', 't', 'a'}).putInt(dataLen);
        for (short s : pcm) b.putShort(s);
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(b.array());
        }
    }
}
