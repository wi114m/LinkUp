package edu.linkup;

import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;

public class Launcher {
    public static void main(String[] args) {
        edu.linkup.utils.Os.privateDir(java.nio.file.Path.of(System.getProperty("user.home"), ".linkup"));
        if (!edu.linkup.utils.SingleInstance.acquire()) return;   // уже працює — показали те вікно
        configurePulse();
        App.main(args);
    }

    /**
     * JavaFX за замовчуванням рахує анімації 60 разів на секунду незалежно від монітора,
     * тож на 120/144 Гц вони виглядають рваними. Ставимо частоту пульсу під найшвидший монітор.
     * Властивість читається один раз при старті тулкіта — тому тут, до App.main.
     * Ручне значення: -Dlinkup.pulse=90 (0 — не чіпати).
     */
    public static void configurePulse() {
        if (System.getProperty("javafx.animation.pulse") != null) return;
        int hz;
        String manual = System.getProperty("linkup.pulse");
        if (manual != null) {
            try { hz = Integer.parseInt(manual.trim()); } catch (NumberFormatException e) { return; }
        } else {
            // macOS синхронізує кадри з дисплеєм сам; AWT там до старту FX краще не будити
            if (System.getProperty("os.name", "").toLowerCase().contains("mac")) return;
            hz = maxRefreshRate();
        }
        if (hz <= 0) return;
        hz = Math.max(60, Math.min(hz, 240));
        if (hz != 60) System.setProperty("javafx.animation.pulse", Integer.toString(hz));
    }

    static int maxRefreshRate() {
        try {
            if (GraphicsEnvironment.isHeadless()) return 0;
            int max = 0;
            for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
                int r = d.getDisplayMode().getRefreshRate();   // REFRESH_RATE_UNKNOWN == 0
                if (r > max) max = r;
            }
            return max;
        } catch (Throwable t) {
            return 0;
        }
    }
}
