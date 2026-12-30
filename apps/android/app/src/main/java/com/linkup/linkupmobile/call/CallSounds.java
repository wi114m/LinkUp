package com.linkup.linkupmobile.call;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;

import com.linkup.linkupmobile.R;

/** Звуки дзвінків — ті самі, що на десктопі (ring_in, ringback, connect, end, busy) + вібрація на вхідний. */
final class CallSounds {

    private static MediaPlayer loop;
    private static Vibrator vibrator;

    private CallSounds() { }

    static void ringIncoming(Context c) {
        play(c, R.raw.lu_call_ring_in, true, AudioAttributes.USAGE_NOTIFICATION_RINGTONE, 0.9f);
        vibrator = (Vibrator) c.getApplicationContext().getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator != null && vibrator.hasVibrator()) {
            long[] pattern = {0, 600, 900};
            if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0));
            else vibrator.vibrate(pattern, 0);
        }
    }

    static void ringback(Context c) { play(c, R.raw.lu_call_ringback, true, AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING, 0.6f); }

    static void connected(Context c) { once(c, R.raw.lu_call_connect); }

    static void ended(Context c) { once(c, R.raw.lu_call_end); }

    static void busy(Context c) { once(c, R.raw.lu_call_busy); }

    static synchronized void stop() {
        if (loop != null) {
            try { loop.stop(); } catch (Throwable ignored) { }
            loop.release();
            loop = null;
        }
        if (vibrator != null) {
            vibrator.cancel();
            vibrator = null;
        }
    }

    private static synchronized void play(Context c, int res, boolean looping, int usage, float vol) {
        stop();
        loop = create(c, res, usage);
        if (loop == null) return;
        loop.setLooping(looping);
        loop.setVolume(vol, vol);
        loop.start();
    }

    private static void once(Context c, int res) {
        MediaPlayer mp = create(c, res, AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING);
        if (mp == null) return;
        mp.setVolume(0.6f, 0.6f);
        mp.setOnCompletionListener(MediaPlayer::release);
        mp.start();
    }

    private static MediaPlayer create(Context c, int res, int usage) {
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            AssetFileDescriptor fd = c.getResources().openRawResourceFd(res);
            mp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            fd.close();
            mp.prepare();
            return mp;
        } catch (Throwable t) {
            return null;
        }
    }
}
