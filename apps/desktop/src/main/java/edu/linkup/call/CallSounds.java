package edu.linkup.call;

import javafx.scene.media.AudioClip;

import java.net.URL;
import java.util.HashMap;
import java.util.Map;

/** Звуки дзвінків: мелодія вхідного, гудки очікування, сигнали з'єднання/завершення. */
final class CallSounds {

    private static final Map<String, AudioClip> CLIPS = new HashMap<>();
    private static AudioClip looping;

    private CallSounds() {}

    private static AudioClip clip(String name) {
        return CLIPS.computeIfAbsent(name, n -> {
            URL url = CallSounds.class.getResource("/edu/linkup/sounds/call/" + n + ".wav");
            return url == null ? null : new AudioClip(url.toExternalForm());
        });
    }

    /** Мелодія вхідного дзвінка (по колу). */
    static void ringIncoming() { loop("ring_in", 0.85); }

    /** Гудки, поки співрозмовник не відповів (по колу). */
    static void ringback() { loop("ringback", 0.55); }

    static void connected() { once("connect", 0.6); }
    static void ended() { once("end", 0.6); }
    static void busy() { once("busy", 0.6); }

    static synchronized void stop() {
        if (looping != null) {
            try { looping.stop(); } catch (Exception ignored) {}
            looping = null;
        }
    }

    private static synchronized void loop(String name, double volume) {
        stop();
        AudioClip c = clip(name);
        if (c == null) return;
        c.setCycleCount(AudioClip.INDEFINITE);
        c.setVolume(volume);
        c.play();
        looping = c;
    }

    private static void once(String name, double volume) {
        AudioClip c = clip(name);
        if (c == null) return;
        c.setCycleCount(1);
        c.play(volume);
    }
}
