package com.linkup.linkupmobile.service;

import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.Nullable;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.ui.chat.FloatingPlayer;
import com.linkup.linkupmobile.ui.chat.MusicMeta;
import com.linkup.linkupmobile.ui.chat.NowPlaying;
import com.linkup.linkupmobile.ui.chat.VoicePlayer;
import com.linkup.linkupmobile.ui.main.MainActivity;
import com.linkup.linkupmobile.utils.AppLock;
import com.linkup.linkupmobile.utils.AppVisible;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.RemoteConfig;

/**
 * Плеєр поза застосунком: екран блокування, шторка, кнопки навушників і годинника. Сам нічого не грає —
 * лише показує VoicePlayer і передає йому команди, а ще не дає системі приспати звук у фоні.
 * Музика — одразу; голосове — лише коли LinkUp згорнули посеред нього (інакше сповіщення блимало б на кожному).
 */
public class PlaybackService extends Service implements VoicePlayer.Listener {

    private static final String CHANNEL = "lu_player";
    private static final int ID = 0x4E08;
    private static final String TAG = "PlaybackService";
    private static final String ACT_TOGGLE = "toggle", ACT_NEXT = "next", ACT_PREV = "prev", ACT_CLOSE = "close";
    /** Стільки тримаємо плеєр у шторці на паузі. */
    private static final long PAUSED_MS = 10 * 60_000L;

    private static boolean running;

    // Коли вмикатись

    public static void install(Application app) {
        VoicePlayer.get().addListener(new VoicePlayer.Listener() {
            @Override public void onTrack(VoicePlayer.Track t) { }
            @Override public void onState(boolean playing, boolean loading, float progress, int positionMs, int durationMs) {
                if (playing && !running) launch(app, AppVisible.active());
            }
        });
        AppVisible.listen(new AppVisible.Listener() {
            @Override public void onLeaving() { if (VoicePlayer.get().isPlaying() && !running) launch(app, false); }
            // плеєр вимкнено — керувати музикою у фоні нічим, тож не лишаємо її грати
            @Override public void onHidden() { if (!RemoteConfig.on(RemoteConfig.PLAYER)) VoicePlayer.get().pause(); }
        });
    }

    private static void launch(Context c, boolean appOpen) {
        VoicePlayer.Track t = VoicePlayer.get().track();
        if (t == null || t.voice && appOpen || !RemoteConfig.on(RemoteConfig.PLAYER)) return;
        running = true; // одразу: стан плеєра приходить 25 разів на секунду
        try {
            c.startForegroundService(new Intent(c, PlaybackService.class));
        } catch (Exception e) { // Android 12+: з фону службу запускати не можна — звук грає й без неї
            Log.w(TAG, "start: " + e);
            new Handler(Looper.getMainLooper()).postDelayed(() -> running = false, 5_000);
        }
    }

    // Служба

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final PlaybackClock clock = new PlaybackClock();
    private MediaSession session;
    private boolean alive;
    private String trackId, title, artist;
    private Bitmap art;
    private final Runnable idle = this::finish;

    @Nullable @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL, L.t("Плеєр"), NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);

        session = new MediaSession(this, "LinkUp");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { if (!VoicePlayer.get().isPlaying()) VoicePlayer.get().togglePause(); }
            @Override public void onPause() { VoicePlayer.get().pause(); }
            @Override public void onSkipToNext() { VoicePlayer.get().next(); }
            @Override public void onSkipToPrevious() { VoicePlayer.get().prev(); }
            @Override public void onSeekTo(long pos) { VoicePlayer.get().seekMs((int) pos); }
            @Override public void onStop() { VoicePlayer.get().stop(); }
        }, handler);
        session.setSessionActivity(open(null));
        session.setActive(true);
        alive = true;
        VoicePlayer.get().addListener(this); // одразу надсилає трек і стан
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String act = intent != null ? intent.getAction() : null;
        // після startForegroundService показати сповіщення обов'язково, навіть якщо трек уже скінчився
        if (act == null) show();
        VoicePlayer p = VoicePlayer.get();
        if (p.track() == null) { finish(); return START_NOT_STICKY; }
        if (ACT_TOGGLE.equals(act)) p.togglePause();
        else if (ACT_NEXT.equals(act)) p.next();
        else if (ACT_PREV.equals(act)) p.prev();
        else if (ACT_CLOSE.equals(act)) p.stop();
        return START_NOT_STICKY;
    }

    /** Застосунок змахнули з «Недавніх»: музика грає далі, а плеєр на паузі більше не потрібен. */
    @Override
    public void onTaskRemoved(Intent rootIntent) {
        if (!VoicePlayer.get().isPlaying()) VoicePlayer.get().stop();
    }

    private void finish() {
        if (!alive) return;
        alive = false;
        handler.removeCallbacks(idle);
        VoicePlayer.get().removeListener(this);
        stopForeground(STOP_FOREGROUND_REMOVE);
        session.setActive(false);
        session.release();
        running = false;
        stopSelf();
    }

    @Override
    public void onDestroy() {
        finish();
        super.onDestroy();
    }

    // Стан плеєра

    @Override
    public void onTrack(VoicePlayer.Track t) {
        if (!alive) return;
        if (t == null) { finish(); return; }
        trackId = t.id;
        clock.reset();
        boolean hide = t.voice && AppLock.enabled(this); // з код-паролем не показуємо, від кого голосове
        title = hide ? L.t("Голосове повідомлення") : t.voice ? t.title : NowPlaying.baseName(t.title);
        artist = hide ? "LinkUp" : t.subtitle;
        art = MusicMeta.drawn(hide ? "LinkUp" : t.title).art;
        if (!t.voice) {
            MusicMeta.load(t.url, t.title, i -> {
                if (!alive || !t.id.equals(trackId)) return;
                art = i.art;
                if (i.title != null) title = i.title;
                if (i.artist != null) artist = i.artist;
                metadata();
                show();
            });
        }
        metadata();
    }

    @Override
    public void onState(boolean playing, boolean loading, float progress, int positionMs, int durationMs) {
        if (!alive || VoicePlayer.get().track() == null) return;
        boolean wait = loading || durationMs <= 0;
        float speed = VoicePlayer.get().speed();
        int change = clock.update(playing, wait, positionMs, durationMs, speed, SystemClock.elapsedRealtime());
        if (change == PlaybackClock.NONE) return;
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP
                        | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                .setState(playing ? PlaybackState.STATE_PLAYING : wait ? PlaybackState.STATE_BUFFERING : PlaybackState.STATE_PAUSED,
                        positionMs, playing ? speed : 0f)
                .build());
        if (change == PlaybackClock.POSITION) return;
        metadata(); // тривалість стає відомою разом зі стартом
        show();
        handler.removeCallbacks(idle);
        if (!playing && !wait) handler.postDelayed(idle, PAUSED_MS);
    }

    private void metadata() {
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, clock.duration() > 0 ? clock.duration() : -1)
                .build());
    }

    // Сповіщення

    private void show() {
        if (!alive) return;
        VoicePlayer.Track t = VoicePlayer.get().track();
        boolean playing = VoicePlayer.get().isPlaying();
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.lu_ic_notification)
                .setContentTitle(title != null ? title : "LinkUp")
                .setContentText(artist)
                .setLargeIcon(art)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setOngoing(playing)
                .setContentIntent(open(t))
                .setDeleteIntent(act(ACT_CLOSE))
                .addAction(button(R.drawable.lu_ic_prev, L.t("Попередній"), ACT_PREV))
                .addAction(playing ? button(R.drawable.lu_ic_pause, L.t("Пауза"), ACT_TOGGLE) : button(R.drawable.lu_ic_play, L.t("Грати"), ACT_TOGGLE))
                .addAction(button(R.drawable.lu_ic_next, L.t("Наступний"), ACT_NEXT))
                .addAction(button(R.drawable.lu_ic_close, L.t("Закрити"), ACT_CLOSE))
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(ID, b.build());
        } catch (Exception e) {
            Log.w(TAG, "foreground: " + e);
        }
    }

    private Notification.Action button(int icon, String label, String act) {
        return new Notification.Action.Builder(Icon.createWithResource(this, icon), label, act(act)).build();
    }

    private PendingIntent act(String act) {
        return PendingIntent.getService(this, 0, new Intent(this, PlaybackService.class).setAction(act),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** Тап по плеєру — у чат, до повідомлення, що грає. */
    private PendingIntent open(VoicePlayer.Track t) {
        Intent i = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (t != null && t.chatId != null) i.putExtra(MainActivity.EXTRA_OPEN_CHAT, t.chatId).putExtra(FloatingPlayer.EXTRA_JUMP, t.id);
        return PendingIntent.getActivity(this, ID, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
