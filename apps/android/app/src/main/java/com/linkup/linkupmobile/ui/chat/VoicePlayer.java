package com.linkup.linkupmobile.ui.chat;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.widget.Toast;
import androidx.core.content.ContextCompat;

import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.api.MediaInfo;
import com.linkup.linkupmobile.data.api.MediaRestore;
import com.linkup.linkupmobile.utils.L;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Request;
import okhttp3.Response;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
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

        /** Попередній трек того ж типу (музика / голосові) або null. */
        default Track prev(Track before) { return null; }

        /** Усі треки того ж типу по порядку — для списку «Далі» в плеєрі. */
        default List<Track> all(Track like) { return Collections.emptyList(); }
    }

    private static final String PREF_SPEED = "lu_voice_speed";
    private static final AudioAttributes ATTRS = new AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .setUsage(AudioAttributes.USAGE_MEDIA).build();
    private static final AudioAttributes MUSIC = new AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .setUsage(AudioAttributes.USAGE_MEDIA).build();

    /** Розмовний динамік: так система веде звук туди, а не в гучномовець. */
    private static final AudioAttributes EAR = new AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).build();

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
    /** Звук іде в розмовний динамік (телефон біля вуха, див. EarMode). */
    private boolean ear;
    /** Що саме відкрито (файл) і з якої мілісекунди починали. */
    private String source;
    private int startedFrom;
    private float speed = -1f;
    private AudioFocusRequest focus;
    private boolean focusMusic;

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

    // Прив'язка UI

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

    public int positionMs() {
        try { return player != null && prepared ? player.getCurrentPosition() : 0; } catch (Exception e) { return 0; }
    }

    public int durationMs() { return safeDuration(); }

    /** Перемотати поточний трек на мілісекунду. */
    public void seekMs(int ms) {
        if (player == null || !prepared) return;
        try { player.seekTo(Math.max(0, Math.min(ms, safeDuration()))); } catch (Exception ignored) { }
        push();
    }

    /** Наступний трек черги (музика — після музики). false — далі нічого. */
    public boolean next() {
        Track t = track;
        Track n = t != null && queue != null ? queue.next(t) : null;
        if (n == null) return false;
        play(n);
        return true;
    }

    /** Як у плеєрах: після 3 секунд — на початок, інакше попередній трек. */
    public boolean prev() {
        Track t = track;
        if (t == null) return false;
        if (positionMs() > 3000) { seekMs(0); return true; }
        Track p = queue != null ? queue.prev(t) : null;
        if (p == null) { seekMs(0); return false; }
        play(p);
        return true;
    }

    /** Грати саме цей трек (зі списку «Далі»). */
    public void playTrack(Track t) { if (t != null) { if (isCurrent(t.id)) { if (!playing) togglePause(); } else play(t); } }

    /** Список «Далі»: усі треки того ж типу з черги. */
    public List<Track> upNext() {
        return track != null && queue != null ? queue.all(track) : Collections.emptyList();
    }

    // Швидкість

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

    // Керування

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

    /**
     * Перемкнути голосове між розмовним динаміком і гучномовцем. Вихід обирається під час підготовки плеєра,
     * тож відкриваємо той самий файл ще раз із того самого місця. play — грати далі чи стати на паузу.
     */
    void ear(boolean on, boolean play) {
        if (ear == on) return;
        ear = on;
        Track t = track;
        String src = source;
        if (t == null || !t.voice || player == null || src == null) return; // ще вантажиться — start() врахує
        int from = Math.max(0, (prepared ? positionMs() : startedFrom) - (on ? 700 : 0)); // поки підносили — трохи пропустили
        release();
        start(t, src, from, play);
        if (!play) { abandonFocus(); push(); }
    }

    private void play(Track t) {
        Track old = track;
        release();
        if (old != null) resetRow(old.id, 0);
        track = t;
        notifyTrack();
        // Голосові з мережі спершу завантажуємо цілком (вони крихітні, десятки КБ): m4a з диктофона
        // тримає індекс у кінці файлу, і потоковий MediaPlayer на ньому довго «думає» або зависає.
        File cached = cacheFile(t.url);
        if (cached != null && !cached.exists()) {
            push();
            download(t.url, cached, ok -> {
                // Голосові, надіслані з телефона до 19.12, мають у посиланні .mp3 (лишилось від Cloudinary),
                // а файл у сховищі — .m4a: пробуємо справжнє ім'я
                String alt = ok ? null : m4aTwin(t.url);
                if (alt != null) download(alt, cached, ok2 -> handler.post(() -> loaded(t, cached, ok2)));
                else handler.post(() -> loaded(t, cached, ok));
            });
            return;
        }
        start(t, cached != null ? cached.getAbsolutePath() : t.url);
    }

    /** Більше за будь-яке вкладення LinkUp: чужий сервер не заб'є пам'ять телефона нескінченним файлом. */
    private static final long MAX_DOWNLOAD = 100L * 1024 * 1024;

    private interface Done { void on(boolean ok); }

    private void loaded(Track t, File cached, boolean ok) {
        if (track != t || player != null) return; // поки вантажилось, увімкнули інше
        if (ok) { start(t, cached.getAbsolutePath()); return; }
        // не завантажилось — не «крутимо» вічно: зупиняємо і, якщо файл наш, просимо повернути з архіву
        stop();
        if (MediaRestore.isOurs(t.url)) {
            MediaRestore.request(t.url, st -> {
                Context c = EdgeClient.context();
                if (c != null) MediaRestore.explain(c, st);
            });
        } else {
            Context c = EdgeClient.context();
            if (c != null) Toast.makeText(c, L.t("Не вдалося завантажити голосове"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private static String m4aTwin(String url) {
        if (url == null || MediaInfo.isCloudinary(url)) return null;
        return url.matches("(?i).*\\.mp3(\\?.*)?$") ? url.replaceAll("(?i)\\.mp3(\\?.*)?$", ".m4a$1") : null;
    }

    /** Локальна копія (для обкладинки й тегів): null — файла ще немає або він і так локальний. */
    static File cached(String url) { return cacheFile(url); }

    /** Локальна копія голосового з мережі (null — файл і так локальний). */
    private static File cacheFile(String url) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) return null;
        Context c = EdgeClient.context();
        if (c == null) return null;
        File dir = new File(c.getCacheDir(), "voice");
        if (!dir.exists() && !dir.mkdirs()) return null;
        return new File(dir, Integer.toHexString(url.hashCode()) + "_" + url.length() + ".audio");
    }

    private static void download(String url, File to, Done done) {
        Request req = new Request.Builder().url(url).build();
        EdgeClient.files().newCall(req).enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException e) { done.on(false); }
            @Override public void onResponse(Call call, Response r) {
                File tmp = new File(to.getPath() + ".part");
                boolean ok = false;
                try (Response res = r) {
                    if (res.isSuccessful() && res.body() != null) {
                        try (InputStream in = res.body().byteStream();
                             FileOutputStream out = new FileOutputStream(tmp)) {
                            byte[] buf = new byte[16384];
                            int n;
                            long total = 0;
                            while ((n = in.read(buf)) > 0) {
                                if ((total += n) > MAX_DOWNLOAD) throw new IOException("too big");
                                out.write(buf, 0, n);
                            }
                        }
                        ok = tmp.length() > 0 && tmp.renameTo(to);
                    }
                } catch (Exception ignored) { }
                if (!ok) //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                done.on(ok);
            }
        });
    }

    private void start(Track t, String source) { start(t, source, 0, true); }

    private void start(Track t, String source, int from, boolean play) {
        this.source = source;
        startedFrom = from;
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(!t.voice ? MUSIC : ear ? EAR : ATTRS);
            Context ctx = EdgeClient.context();
            if (ctx != null) player.setWakeMode(ctx, PowerManager.PARTIAL_WAKE_LOCK); // екран згас — звук не заїкається
            if (ear && t.voice) preferEarpiece(player);
            player.setDataSource(source);
            player.setOnPreparedListener(mp -> {
                if (mp != player) return;
                prepared = true;
                if (from > 0) mp.seekTo(from);
                if (!play) { push(); return; }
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
            final String src = t.url;
            player.setOnErrorListener((mp, w, e) -> {
                if (mp == player) stop();
                File bad = cacheFile(src); // зіпсована копія — наступного разу завантажимо заново
                if (bad != null && bad.exists()) //noinspection ResultOfMethodCallIgnored
                    bad.delete();
                // голосове з нашого сховища не грає — мабуть, воно вже лише в архіві: просимо повернути
                if (MediaRestore.isOurs(src)) {
                    MediaRestore.request(src, st -> {
                        Context c = EdgeClient.context();
                        if (c != null) MediaRestore.explain(c, st);
                    });
                }
                return true;
            });
            player.prepareAsync();
            push();
        } catch (Exception e) {
            stop();
        }
    }

    private void preferEarpiece(MediaPlayer p) {
        AudioManager am = am();
        if (am == null || Build.VERSION.SDK_INT < 28) return;
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
            if (d.getType() == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE) { p.setPreferredDevice(d); return; }
    }

    /** Зупинити й закрити (хрестик міні-плеєра, відео, вихід із акаунта). */
    public void stop() {
        Track old = track;
        release();
        track = null;
        source = null;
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

    // Система: аудіофокус, навушники

    private AudioManager am() {
        Context c = EdgeClient.context();
        return c != null ? (AudioManager) c.getSystemService(Context.AUDIO_SERVICE) : null;
    }

    private void requestFocus() {
        AudioManager am = am();
        if (am == null) return;
        boolean music = track != null && !track.voice;
        if (focus == null || focusMusic != music) {
            abandonFocus();
            focusMusic = music;
            focus = new AudioFocusRequest.Builder(music ? AudioManager.AUDIOFOCUS_GAIN : AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(music ? MUSIC : ATTRS)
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
            if (on) ContextCompat.registerReceiver(c, noisy,
                    new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED);
            else c.unregisterReceiver(noisy);
            noisyOn = on;
        } catch (Exception ignored) { }
    }

    // Стан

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
        return new Queue() {
            @Override public Track next(Track after) { return step(after, 1); }
            @Override public Track prev(Track before) { return step(before, -1); }
            @Override public List<Track> all(Track like) {
                List<Track> out = new ArrayList<>();
                for (Track t : list) if (like == null || t.voice == like.voice) out.add(t);
                return out;
            }
            private Track step(Track from, int dir) {
                if (from == null || from.id == null) return null;
                for (int i = 0; i < list.size(); i++) {
                    if (!from.id.equals(list.get(i).id)) continue;
                    for (int j = i + dir; j >= 0 && j < list.size(); j += dir) if (list.get(j).voice == from.voice) return list.get(j);
                    return null;
                }
                return null;
            }
        };
    }
}
