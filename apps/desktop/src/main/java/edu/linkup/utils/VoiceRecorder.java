package edu.linkup.utils;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.TargetDataLine;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * Запис голосового повідомлення з мікрофона за замовчуванням (javax.sound).
 * Формат — WAV 16 кГц, 16 біт, моно (~32 КБ/с; 5 хв ≈ 9,6 МБ — у межах ліміту аудіо 10 МБ). Стискати в AAC/m4a,
 * як Android, без нової залежності-кодека Java не вміє; WAV приймає сховище (audio/wav), Whisper і обидва
 * застосунки відтворюють його напряму.
 *
 * Поки йде запис, кожні ~50 мс у колбек приходить рівень гучності 0..1 — для живої хвилі.
 * Після stop() повертається файл, тривалість і «хвиля» з WAVE_BARS стовпчиків (символи 0-9a-f).
 */
public final class VoiceRecorder {

    public static final int SAMPLE_RATE = 16_000;
    public static final int WAVE_BARS = 48;
    public static final long MAX_MS = 5 * 60_000L;
    public static final long MIN_MS = 700;

    public record Result(File file, long durationMs, String wave) {}

    private static final AudioFormat FORMAT = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);

    private final TargetDataLine line;
    private final ByteArrayOutputStream pcm = new ByteArrayOutputStream(64 * 1024);
    private final List<Double> levels = new ArrayList<>();
    private final Thread reader;
    private volatile boolean running = true;
    private final long startedAt = System.currentTimeMillis();

    private VoiceRecorder(TargetDataLine line, DoubleConsumer onLevel) {
        this.line = line;
        this.reader = new Thread(() -> readLoop(onLevel), "voice-recorder");
        this.reader.setDaemon(true);
    }

    /** Почати запис. Кидає виняток, якщо мікрофон недоступний (немає пристрою / заборонено в Windows). */
    public static VoiceRecorder start(DoubleConsumer onLevel) throws Exception {
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
        if (!AudioSystem.isLineSupported(info)) throw new IllegalStateException("NO_MIC");
        TargetDataLine line = (TargetDataLine) AudioSystem.getLine(info);
        line.open(FORMAT, SAMPLE_RATE / 5 * 2);   // буфер ~200 мс
        line.start();
        VoiceRecorder r = new VoiceRecorder(line, onLevel);
        r.reader.start();
        return r;
    }

    private void readLoop(DoubleConsumer onLevel) {
        byte[] buf = new byte[SAMPLE_RATE / 20 * 2];   // 50 мс
        while (running) {
            int n = line.read(buf, 0, buf.length);
            if (n <= 0) continue;
            synchronized (pcm) { pcm.write(buf, 0, n); }
            double sum = 0;
            int samples = n / 2;
            for (int i = 0; i + 1 < n; i += 2) {
                short s = (short) ((buf[i] & 0xff) | (buf[i + 1] << 8));
                sum += (double) s * s;
            }
            double rms = samples == 0 ? 0 : Math.sqrt(sum / samples) / 32768.0;
            // Логарифмічна шкала: тиха мова теж помітна на хвилі
            double level = rms <= 0 ? 0 : Math.max(0, Math.min(1, (20 * Math.log10(rms) + 50) / 44));
            synchronized (levels) { levels.add(level); }
            if (onLevel != null) {
                try { onLevel.accept(level); } catch (Exception ignored) {}
            }
            if (elapsedMs() >= MAX_MS) running = false;
        }
    }

    public long elapsedMs() { return System.currentTimeMillis() - startedAt; }

    /** Запис зупинився сам (досягнуто ліміту). */
    public boolean isLimitReached() { return !running && elapsedMs() >= MAX_MS; }

    private void close() {
        running = false;
        try { line.stop(); } catch (Exception ignored) {}
        try { line.close(); } catch (Exception ignored) {}
        try { reader.join(500); } catch (InterruptedException ignored) {}
    }

    /** Скасувати без збереження. */
    public void cancel() { close(); }

    /** Зупинити й зберегти у тимчасовий WAV. null — запис закороткий. */
    public Result stop() throws Exception {
        close();
        byte[] data;
        synchronized (pcm) { data = pcm.toByteArray(); }
        long durationMs = data.length / 2 * 1000L / SAMPLE_RATE;
        if (durationMs < MIN_MS) return null;

        File out = File.createTempFile("linkup-voice-", ".wav");
        out.deleteOnExit();
        try (AudioInputStream in = new AudioInputStream(new ByteArrayInputStream(data), FORMAT, data.length / 2)) {
            AudioSystem.write(in, AudioFileFormat.Type.WAVE, out);
        }
        return new Result(out, durationMs, wave());
    }

    /** Стискаємо рівні до WAVE_BARS стовпчиків (максимум у кожному відрізку), нормуємо до 0..15. */
    private String wave() {
        List<Double> l;
        synchronized (levels) { l = new ArrayList<>(levels); }
        StringBuilder sb = new StringBuilder(WAVE_BARS);
        if (l.isEmpty()) return "0".repeat(WAVE_BARS);
        // Шум кімнати (10-й перцентиль) віднімаємо — інакше вся хвиля однакової висоти
        List<Double> sorted = new ArrayList<>(l);
        java.util.Collections.sort(sorted);
        double floor = sorted.get(Math.min(sorted.size() - 1, sorted.size() / 10));
        double peak = floor + 0.08;
        double[] bars = new double[WAVE_BARS];
        for (int b = 0; b < WAVE_BARS; b++) {
            int from = (int) ((long) b * l.size() / WAVE_BARS);
            int to = Math.max(from + 1, (int) ((long) (b + 1) * l.size() / WAVE_BARS));
            double m = 0;
            for (int i = from; i < to && i < l.size(); i++) m = Math.max(m, l.get(i));
            bars[b] = m;
            peak = Math.max(peak, m);
        }
        for (double v : bars) {
            double n = Math.max(0, (v - floor) / (peak - floor));
            sb.append(Character.forDigit((int) Math.round(Math.min(1, n) * 15), 16));
        }
        return sb.toString();
    }

    /** Розібрати «хвилю» з повідомлення. */
    public static double[] parseWave(String s) {
        double[] out = new double[WAVE_BARS];
        if (s == null) return out;
        for (int i = 0; i < WAVE_BARS && i < s.length(); i++) {
            int d = Character.digit(s.charAt(i), 16);
            out[i] = d < 0 ? 0 : d / 15.0;
        }
        return out;
    }
}
