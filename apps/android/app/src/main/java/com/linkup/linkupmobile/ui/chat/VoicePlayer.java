package com.linkup.linkupmobile.ui.chat;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.os.Handler;
import android.os.Looper;

import com.linkup.linkupmobile.data.api.EdgeClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Один плеєр на весь застосунок для голосових і аудіо (як у Telegram).
 * Рядки чату "під'єднують" свій UI (bind) — плеєр оновлює той, що показує повідомлення, яке грає,
 * навіть після прокрутки й перевикористання рядків. Міні-плеєр слухає через Listener.
 * Після кінця запису вмикається наступне голосове з черги чату. Швидкість 1× / 1.5× / 2× запам'ятовується.
 * На час відтворення беремо аудіофокус (музика стає на паузу), витягнуті навушники — пауза.
 * Чат закрили — звук грає далі, а керувати ним можна з міні-плеєра на головному екрані.
 */
public final class VoicePlayer {

    public interface Ui {
        /** loading — ще буферизуємо; progress 0..1; positionMs / durationMs для таймера. */
        void onState(boolean playing, boolean loading, float progress, int positionMs, int durationMs);
    }

    /** Що грає: для міні-плеєра й черги. */
    public static final class Track {
        public final String id, url, title, subtitle, chatId;
        public final boolean voice;

        public Track(String id, String url, String title, String subtitle, String chatId, boolean voice) {
            this.id = id;
            this.url = url;
            this.title = title;
            this.subtitle = subtitle;
            this.chatId = chatId;
            this.voice = voice;
        }
    }

    public interface Listener {
        /** Змінився трек; null — нічого не грає (плеєр закрито). */
        void onTrack(Track t);

        void onState(boolean playing, boolean loading, float progress, int positionMs, int durationMs);
    }

    /** Наступний трек після цього (черга чату) або null. */
    public interface Queue {
        Track next(Track after);
    }

    private static final String PREF_SPEED = "lu_voice_speed";
    private static final AudioAttributes ATTRS = new AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .setUsage(AudioAttributes.USAGE_MEDIA).build();

    private static VoicePlayer instance;

    public static VoicePlayer get() {
        if (instance == null) instance = new VoicePlayer();
        return instance;
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Ui> uis = new HashMap<>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private MediaPlayer player;
    private Track track;
    private Queue queue;
    private boolean prepared, playing, noisyOn;
    private float speed = -1f;
    private AudioFocusRequest focus;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            push();
            if (playing) handler.postDelayed(this, 40);
        }
    };

    /** Витягнули навушники / відключили Bluetooth — пауза, щоб не заграло на весь автобус. */
    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) { pause(); }
    };

    private VoicePlayer() { }

    // ═════════════ Прив'язка UI ═════════════

    /** Рядок прив'язався до повідомлення id (null — від'єднатися). Якщо воно зараз грає — одразу показуємо стан. */
    public void bind(String id, Ui newUi) {
        if (newUi == null) return;
        uis.values().removeIf(u -> u == newUi); // цей UI тепер показує інше повідомлення
        if (id == null) return;
        uis.put(id, newUi);
        if (isCurrent(id)) push();
    }

    /** Чат закрито — його рядків більше немає. */
    public void clearUis() { uis.clear(); }

    public void addListener(Listener l) {
        if (l == null || listeners.contains(l)) return;
        listeners.add(l);
        l.onTrack(track);
        push();
    }

    public void removeListener(Listener l) { listeners.remove(l); }

    public void setQueue(Queue q) { queue = q; }

    public Queue queue() { return queue; }

    public boolean isCurrent(String id) { return id != null && track != null && id.equals(track.id); }

    public Track track() { return track; }

    public boolean isPlaying() { return playing; }

    // ═════════════ Швидкість ═════════════

    public float speed() {
        if (speed < 0f) {
            Context c = EdgeClient.context();
            speed = c != null ? c.getSharedPreferences("lu_player", Context.MODE_PRIVATE).getFloat(PREF_SPEED, 1f) : 1f;
        }
        return speed;
    }

    /** 1× → 1.5× → 2× → 1×. */
    public float cycleSpeed() {
        float s = speed();
        speed = s < 1.25f ? 1.5f : (s < 1.75f ? 2f : 1f);
        Context c = EdgeClient.context();
        if (c != null) c.getSharedPreferences("lu_player", Context.MODE_PRIVATE).edit().putFloat(PREF_SPEED, speed).apply();
        if (playing) applySpeed(); // на паузі не чіпаємо: setPlaybackParams сам запускає відтворення
        push();
        return speed;
    }

    public static String speedLabel(float s) {
        return (s == Math.round(s) ? String.valueOf(Math.round(s)) : String.valueOf(s)) + "×";
    }

    private void applySpeed() {
        if (player == null || !prepared) return;
        try {
            PlaybackParams p = player.getPlaybackParams();
            p.setSpeed(speed());
            player.setPlaybackParams(p);
        } catch (Exception ignored) { }
    }

    // ═════════════ Керування ═════════════

    /** Старий виклик без метаданих. */
    public void toggle(String id, String url, Ui ui) {
        toggle(new Track(id, url, null, null, null, true), ui);
    }

    /** Натиснули ▶/⏸ у рядку: те саме повідомлення — пауза/продовження, інше — грати його. */
    public void toggle(Track t, Ui ui) {
        if (t == null) return;
        if (ui != null) bind(t.id, ui);
        if (isCurrent(t.id) && player != null) {
            togglePause();
            return;
        }
        play(t);
    }

    /** Пауза / продовження поточного (кнопка міні-плеєра). */
    public void togglePause() {
        if (player == null || !prepared) return;
        if (playing) {
            try { player.pause(); } catch (Exception ignored) { }
            playing = false;
            handler.removeCallbacks(ticker);
            abandonFocus();
            noisy(false);
        } else {
            requestFocus();
            try { player.start(); } catch (Exception e) { stop(); return; }
            applySpeed();
            playing = true;
            noisy(true);
            handler.post(ticker);
        }
        push();
    }

    public void pause() {
        if (playing) togglePause();
    }

    public void seek(String id, float fraction) {
        if (player == null || !prepared || !isCurrent(id)) return;
        try { player.seekTo((int) (safeDuration() * fraction)); } catch (Exception ignored) { }
        push();
    }

    private void play(Track t) {
        Track old = track;
        release();
        if (old != null) resetRow(old.id, 0);
        track = t;
        notifyTrack();
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(ATTRS);
            player.setDataSource(t.url);
            player.setOnPreparedListener(mp -> {
                if (mp != player) return;
                prepared = true;
                requestFocus();
                mp.start();
                applySpeed();
                playing = true;
                noisy(true);
                handler.post(ticker);
            });
            player.setOnCompletionListener(mp -> {
                if (mp != player) return;
                Track done = track;
                int d = safeDuration();
                Track next = queue != null && done != null ? queue.next(done) : null;
                if (next != null) {
                    play(next); // наступне голосове — без паузи між ними
                    if (done != null) resetRow(done.id, d);
                } else {
                    stop();
                    if (done != null) resetRow(done.id, d);
                }
            });
            player.setOnErrorListener((mp, w, e) -> {
                if (mp == player) stop();
                return true;
            });
            player.prepareAsync();
            push();
        } catch (Exception e) {
            stop();
        }
    }

    /** Зупинити й закрити (хрестик міні-плеєра, відео, вихід із акаунта). */
    public void stop() {
        Track old = track;
        release();
        track = null;
        abandonFocus();
        if (old != null) resetRow(old.id, 0);
        notifyTrack();
        for (Listener l : listeners) l.onState(false, false, 0f, 0, 0);
    }

    private void release() {
        handler.removeCallbacks(ticker);
        noisy(false);
        if (player != null) {
            MediaPlayer p = player;
            player = null;
            try { p.stop(); } catch (Exception ignored) { }
            try { p.release(); } catch (Exception ignored) { }
        }
        prepared = false;
        playing = false;
    }

    private void resetRow(String id, int durationMs) {
        Ui u = uis.get(id);
        if (u != null) u.onState(false, false, 0f, 0, durationMs);
    }

    // ═════════════ Система: аудіофокус, навушники ═════════════

    private AudioManager am() {
        Context c = EdgeClient.context();
        return c != null ? (AudioManager) c.getSystemService(Context.AUDIO_SERVICE) : null;
    }

    private void requestFocus() {
        AudioManager am = am();
        if (am == null) return;
        if (focus == null) {
            focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(ATTRS)
                    .setOnAudioFocusChangeListener(ch -> {
                        if (ch == AudioManager.AUDIOFOCUS_LOSS || ch == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause();
                    }, handler)
                    .build();
        }
        try { am.requestAudioFocus(focus); } catch (Exception ignored) { }
    }

    private void abandonFocus() {
        AudioManager am = am();
        if (am != null && focus != null) {
            try { am.abandonAudioFocusRequest(focus); } catch (Exception ignored) { }
        }
    }

    private void noisy(boolean on) {
        Context c = EdgeClient.context();
        if (c == null || on == noisyOn) return;
        try {
            if (on) androidx.core.content.ContextCompat.registerReceiver(c, noisy,
                    new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);
            else c.unregisterReceiver(noisy);
            noisyOn = on;
        } catch (Exception ignored) { }
    }

    // ═════════════ Стан ═════════════

    private int safeDuration() {
        try { return player != null && prepared ? player.getDuration() : 0; } catch (Exception e) { return 0; }
    }

    private void notifyTrack() {
        for (Listener l : listeners) l.onTrack(track);
    }

    private void push() {
        int dur = safeDuration();
        int pos = 0;
        try { pos = player != null && prepared ? player.getCurrentPosition() : 0; } catch (Exception ignored) { }
        boolean loading = player != null && !prepared;
        float pr = dur > 0 ? Math.min(1f, (float) pos / dur) : 0f;
        Ui u = track != null ? uis.get(track.id) : null;
        if (u != null) u.onState(playing, loading, pr, pos, dur);
        for (Listener l : listeners) l.onState(playing, loading, pr, pos, dur);
    }

    /** Черга з готового списку (чат закрили — грає далі по збереженому порядку). */
    public static Queue listQueue(List<Track> list) {
        return after -> {
            if (after == null || after.id == null) return null;
            for (int i = 0; i < list.size(); i++) {
                if (!after.id.equals(list.get(i).id)) continue;
                for (int j = i + 1; j < list.size(); j++) if (list.get(j).voice == after.voice) return list.get(j);
                return null;
            }
            return null;
        };
    }
}
