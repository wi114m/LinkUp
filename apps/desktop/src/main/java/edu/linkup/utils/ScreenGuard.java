package edu.linkup.utils;

import javafx.stage.Stage;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.Arena;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/**
 * Захист від скріншотів і запису екрана (лише Windows 10 2004+).
 * Вмикає для вікна WDA_EXCLUDEFROMCAPTURE: на скріншотах, у записі екрана й під час демонстрації
 * вікно виглядає порожнім/чорним, а сам користувач бачить його як зазвичай.
 *
 * Виклик WinAPI — через Foreign Function API (java.lang.foreign), без сторонніх бібліотек.
 * HWND беремо як GetForegroundWindow() у момент, коли наше вікно у фокусі, і запам'ятовуємо.
 */
public final class ScreenGuard {

    private static final int WDA_NONE = 0x0;
    private static final int WDA_EXCLUDEFROMCAPTURE = 0x11;
    private static final int WDA_MONITOR = 0x1;

    private static MethodHandle getForegroundWindow, setDisplayAffinity;
    private static boolean unavailable;
    private static MemorySegment hwnd = MemorySegment.NULL;
    private static boolean enabled;
    /** Захист хоч раз вмикали. До того нативні виклики не робимо взагалі (і JDK не попереджає про native access). */
    private static boolean armed;

    private ScreenGuard() {}

    private static synchronized boolean init() {
        if (unavailable) return false;
        if (setDisplayAffinity != null) return true;
        try {
            if (!System.getProperty("os.name", "").toLowerCase().contains("win")) { unavailable = true; return false; }
            Linker linker = Linker.nativeLinker();
            SymbolLookup user32 = SymbolLookup.libraryLookup("user32", Arena.global());
            getForegroundWindow = linker.downcallHandle(user32.find("GetForegroundWindow").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.ADDRESS));
            setDisplayAffinity = linker.downcallHandle(user32.find("SetWindowDisplayAffinity").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            return true;
        } catch (Throwable t) {
            System.err.println("[screen-guard] unavailable: " + t.getMessage());
            unavailable = true;
            return false;
        }
    }

    /** Запам'ятати HWND головного вікна — викликати, коли воно у фокусі. */
    public static void capture(Stage stage) {
        if (!armed || stage == null || !stage.isFocused() || !init()) return;
        try {
            MemorySegment h = (MemorySegment) getForegroundWindow.invokeExact();
            if (h != null && h.address() != 0) {
                hwnd = h;
                if (enabled) apply(true);
            }
        } catch (Throwable ignored) {}
    }

    /** Увімкнути/вимкнути захист. Повертає true, якщо вдалося. */
    public static boolean set(Stage stage, boolean on) {
        if (!on && !armed) return true;   // нічого не вмикали — нічого вимикати
        armed = true;
        enabled = on;
        if (hwnd.address() == 0) capture(stage);
        return apply(on);
    }

    public static boolean isSupported() { return init(); }

    private static boolean apply(boolean on) {
        if (!init() || hwnd.address() == 0) return false;
        try {
            int ok = (int) setDisplayAffinity.invokeExact(hwnd, on ? WDA_EXCLUDEFROMCAPTURE : WDA_NONE);
            if (ok == 0 && on) {
                // Старіші Windows не знають EXCLUDEFROMCAPTURE — тоді хоча б чорний прямокутник
                ok = (int) setDisplayAffinity.invokeExact(hwnd, WDA_MONITOR);
            }
            return ok != 0;
        } catch (Throwable t) {
            return false;
        }
    }
}
