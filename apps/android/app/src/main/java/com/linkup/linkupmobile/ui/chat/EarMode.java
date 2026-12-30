package com.linkup.linkupmobile.ui.chat;

import android.annotation.SuppressLint;
import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

import com.linkup.linkupmobile.utils.AppPrefs;
import com.linkup.linkupmobile.utils.AppVisible;

/**
 * Голосове біля вуха: піднесли телефон — звук переходить у розмовний динамік, а екран гасне, щоб не натиснути щокою.
 * Відвели — пауза (решту не почує весь автобус), піднесли знову — грає далі.
 * З навушниками, під час дзвінка й для музики не діє.
 */
public final class EarMode implements VoicePlayer.Listener, SensorEventListener {

    public static final String PREF = "ear_voice";
    /** Скільки чекаємо, що телефон піднесуть знову. */
    private static final long WAIT_MS = 30_000, NEXT_MS = 1_500;

    private static EarMode instance;

    public static void install(Context c) {
        if (instance == null) instance = new EarMode(c.getApplicationContext());
    }

    private final Context c;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SensorManager sensors;
    private final Sensor proximity;
    private PowerManager.WakeLock screenOff;
    private boolean listening, sawFar, engaged, waiting, resting; // resting — датчик вимкнеться за мить
    private final Runnable rest = this::rest;

    private EarMode(Context c) {
        this.c = c;
        sensors = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        proximity = sensors != null ? sensors.getDefaultSensor(Sensor.TYPE_PROXIMITY) : null;
        if (proximity != null) VoicePlayer.get().addListener(this);
    }

    @Override
    public void onTrack(VoicePlayer.Track t) {
        if (t == null || !t.voice) { waiting = false; if (engaged) leave(); rest(); }
    }

    @Override
    public void onState(boolean playing, boolean loading, float progress, int positionMs, int durationMs) {
        VoicePlayer.Track t = VoicePlayer.get().track();
        if (t == null || !t.voice) return;
        if (playing) {
            if (waiting && !engaged) waiting = false; // натиснули ▶ самі
            handler.removeCallbacks(rest);
            resting = false;
            if (!listening && AppVisible.active() && AppPrefs.bool(c, PREF, true)) {
                sawFar = false;
                listening = sensors.registerListener(this, proximity, SensorManager.SENSOR_DELAY_NORMAL, handler);
            }
        } else if (listening && !engaged && !waiting && !resting) {
            resting = true;
            handler.postDelayed(rest, NEXT_MS); // між сусідніми голосовими — коротка перерва
        }
    }

    private void rest() {
        waiting = false;
        resting = false;
        handler.removeCallbacks(rest);
        if (engaged || !listening) return;
        listening = false;
        sensors.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        boolean near = e.values[0] < Math.min(5f, proximity.getMaximumRange());
        if (!near) {
            sawFar = true;
            if (engaged) away();
        } else if (sawFar && !engaged && (VoicePlayer.get().isPlaying() || waiting) && allowed()) {
            engaged = true;
            waiting = false;
            handler.removeCallbacks(rest);
            resting = false;
            screen(false);
            VoicePlayer.get().ear(true, true);
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    private void away() {
        boolean was = VoicePlayer.get().isPlaying();
        leave();
        waiting = was;
        handler.removeCallbacks(rest);
        handler.postDelayed(rest, was ? WAIT_MS : NEXT_MS);
        resting = true;
    }

    private void leave() {
        engaged = false;
        screen(true);
        VoicePlayer.get().ear(false, false);
    }

    /** Телефон у кишені зі згорнутим застосунком — не вухо; у навушниках і під час дзвінка звук не чіпаємо. */
    private boolean allowed() {
        if (!AppVisible.active()) return false;
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null || am.getMode() != AudioManager.MODE_NORMAL) return false;
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            switch (d.getType()) {
                case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                case AudioDeviceInfo.TYPE_USB_HEADSET:
                case AudioDeviceInfo.TYPE_USB_DEVICE:
                case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
                case AudioDeviceInfo.TYPE_HEARING_AID:
                case AudioDeviceInfo.TYPE_BLE_HEADSET:
                case AudioDeviceInfo.TYPE_BLE_SPEAKER:
                    return false;
                default:
            }
        }
        return true;
    }

    @SuppressLint("WakelockTimeout")
    private void screen(boolean on) {
        try {
            if (screenOff == null) {
                PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
                if (pm == null || !pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) return;
                screenOff = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "LinkUp:ear");
                screenOff.setReferenceCounted(false);
            }
            if (!on) screenOff.acquire(30 * 60_000L);
            else if (screenOff.isHeld()) screenOff.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY);
        } catch (Exception ignored) { }
    }
}
