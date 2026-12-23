package edu.linkup.utils;

import javafx.stage.Stage;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Головне вікно LinkUp як звичайне вікно Windows без системної шапки.
 *
 * JavaFX-вікно стилю UNDECORATED отримує стилі звичайного вікна (рамка, кнопки згорнути/розгорнути),
 * а системну шапку й рамку ховаємо через WM_NCCALCSIZE — уся площа вікна лишається за JavaFX.
 * Через це Windows сама анімує розгортання, відновлення й згортання, малює тінь і заокруглені кути
 * (Windows 11), працюють Snap, перетягування за шапку LinkUp і зміна розміру за краї.
 *
 * Виклики WinAPI — через Foreign Function API (java.lang.foreign), як у {@link ScreenGuard}.
 * Якщо щось недоступно (не Windows, помилка) — {@link #attach} повертає false, і вікно лишається як було.
 */
public final class NativeWindow {

    /** Чи точка (у координатах сцени) — це «шапка» для перетягування (а не кнопка в ній). */
    public interface CaptionTest {
        boolean isCaption(double sceneX, double sceneY);
    }

    // ── повідомлення та константи WinAPI ──
    private static final int WM_NCCALCSIZE = 0x0083;
    private static final int WM_NCHITTEST = 0x0084;
    private static final int WM_NCACTIVATE = 0x0086;
    private static final int GWL_STYLE = -16;
    private static final int GWLP_WNDPROC = -4;
    private static final long WS_POPUP = 0x80000000L;
    private static final long WS_CAPTION = 0x00C00000L;
    private static final long WS_SYSMENU = 0x00080000L;
    private static final long WS_THICKFRAME = 0x00040000L;
    private static final long WS_MINIMIZEBOX = 0x00020000L;
    private static final long WS_MAXIMIZEBOX = 0x00010000L;
    private static final int SWP_NOSIZE = 0x0001, SWP_NOMOVE = 0x0002, SWP_NOZORDER = 0x0004,
            SWP_NOACTIVATE = 0x0010, SWP_FRAMECHANGED = 0x0020;
    private static final int SW_HIDE = 0, SW_MAXIMIZE = 3, SW_SHOW = 5, SW_MINIMIZE = 6, SW_RESTORE = 9;
    private static final int HTCLIENT = 1, HTCAPTION = 2, HTLEFT = 10, HTRIGHT = 11, HTTOP = 12, HTTOPLEFT = 13,
            HTTOPRIGHT = 14, HTBOTTOM = 15, HTBOTTOMLEFT = 16, HTBOTTOMRIGHT = 17;
    private static final int DWMWA_WINDOW_CORNER_PREFERENCE = 33, DWMWCP_ROUND = 2;
    private static final int MONITOR_DEFAULTTONEAREST = 2;
    private static final int ABM_GETSTATE = 4, ABS_AUTOHIDE = 1;

    private static boolean ready, unavailable;
    private static MethodHandle findWindowW, getWindowLongPtrW, setWindowLongPtrW, callWindowProcW, setWindowPos,
            showWindow, isZoomed, getWindowRect, monitorFromWindow, getMonitorInfoW, getDpiForWindow,
            dwmSetWindowAttribute, dwmExtendFrame, shAppBarMessage;
    private static MemorySegment wndProcStub;

    private static final class Entry {
        final Stage stage;
        final long oldProc;
        final CaptionTest caption;
        Entry(Stage stage, long oldProc, CaptionTest caption) { this.stage = stage; this.oldProc = oldProc; this.caption = caption; }
    }

    private static final Map<Long, Entry> windows = new ConcurrentHashMap<>();
    private static final Map<Stage, Long> handles = new ConcurrentHashMap<>();

    private NativeWindow() {}

    private static synchronized boolean init() {
        if (ready) return true;
        if (unavailable) return false;
        try {
            if (!System.getProperty("os.name", "").toLowerCase().contains("win")) { unavailable = true; return false; }
            Linker l = Linker.nativeLinker();
            SymbolLookup user32 = SymbolLookup.libraryLookup("user32", Arena.global());
            SymbolLookup dwm = SymbolLookup.libraryLookup("dwmapi", Arena.global());
            SymbolLookup shell32 = SymbolLookup.libraryLookup("shell32", Arena.global());
            ValueLayout.OfLong J = ValueLayout.JAVA_LONG;
            ValueLayout.OfInt I = ValueLayout.JAVA_INT;
            var A = ValueLayout.ADDRESS;

            findWindowW = l.downcallHandle(user32.find("FindWindowW").orElseThrow(), FunctionDescriptor.of(J, J, A));
            getWindowLongPtrW = l.downcallHandle(user32.find("GetWindowLongPtrW").orElseThrow(), FunctionDescriptor.of(J, J, I));
            setWindowLongPtrW = l.downcallHandle(user32.find("SetWindowLongPtrW").orElseThrow(), FunctionDescriptor.of(J, J, I, J));
            callWindowProcW = l.downcallHandle(user32.find("CallWindowProcW").orElseThrow(), FunctionDescriptor.of(J, J, J, I, J, J));
            setWindowPos = l.downcallHandle(user32.find("SetWindowPos").orElseThrow(), FunctionDescriptor.of(I, J, J, I, I, I, I, I));
            showWindow = l.downcallHandle(user32.find("ShowWindow").orElseThrow(), FunctionDescriptor.of(I, J, I));
            isZoomed = l.downcallHandle(user32.find("IsZoomed").orElseThrow(), FunctionDescriptor.of(I, J));
            getWindowRect = l.downcallHandle(user32.find("GetWindowRect").orElseThrow(), FunctionDescriptor.of(I, J, A));
            monitorFromWindow = l.downcallHandle(user32.find("MonitorFromWindow").orElseThrow(), FunctionDescriptor.of(J, J, I));
            getMonitorInfoW = l.downcallHandle(user32.find("GetMonitorInfoW").orElseThrow(), FunctionDescriptor.of(I, J, A));
            getDpiForWindow = user32.find("GetDpiForWindow")
                    .map(s -> l.downcallHandle(s, FunctionDescriptor.of(I, J))).orElse(null);
            dwmSetWindowAttribute = l.downcallHandle(dwm.find("DwmSetWindowAttribute").orElseThrow(), FunctionDescriptor.of(I, J, I, A, I));
            dwmExtendFrame = l.downcallHandle(dwm.find("DwmExtendFrameIntoClientArea").orElseThrow(), FunctionDescriptor.of(I, J, A));
            shAppBarMessage = l.downcallHandle(shell32.find("SHAppBarMessage").orElseThrow(), FunctionDescriptor.of(J, I, A));

            MethodHandle proc = MethodHandles.lookup().findStatic(NativeWindow.class, "wndProc",
                    MethodType.methodType(long.class, long.class, int.class, long.class, long.class));
            wndProcStub = l.upcallStub(proc, FunctionDescriptor.of(J, J, I, J, J), Arena.global());
            ready = true;
            return true;
        } catch (Throwable t) {
            System.err.println("[native-window] unavailable: " + t);
            unavailable = true;
            return false;
        }
    }

    /**
     * Зробити показане UNDECORATED-вікно «нативним». Викликати після stage.show().
     * @return true, якщо вдалося (тоді розгортання/згортання — через {@link #toggleMaximize}/{@link #minimize}).
     */
    public static boolean attach(Stage stage, CaptionTest caption) {
        if (stage == null || !stage.isShowing() || handles.containsKey(stage) || !init()) return handles.containsKey(stage);
        try {
            long hwnd = findHwnd(stage);
            if (hwnd == 0) return false;

            long oldProc = (long) getWindowLongPtrW.invokeExact(hwnd, GWLP_WNDPROC);
            windows.put(hwnd, new Entry(stage, oldProc, caption));
            handles.put(stage, hwnd);
            long r = (long) setWindowLongPtrW.invokeExact(hwnd, GWLP_WNDPROC, wndProcStub.address());

            long style = (long) getWindowLongPtrW.invokeExact(hwnd, GWL_STYLE);
            style = (style & ~WS_POPUP) | WS_CAPTION | WS_SYSMENU | WS_THICKFRAME | WS_MINIMIZEBOX | WS_MAXIMIZEBOX;
            r = (long) setWindowLongPtrW.invokeExact(hwnd, GWL_STYLE, style);

            try (Arena a = Arena.ofConfined()) {
                MemorySegment pref = a.allocate(ValueLayout.JAVA_INT);
                pref.set(ValueLayout.JAVA_INT, 0, DWMWCP_ROUND);
                int hr = (int) dwmSetWindowAttribute.invokeExact(hwnd, DWMWA_WINDOW_CORNER_PREFERENCE, pref, 4);
                // 1 піксель «скла» по краях — щоб DWM малював тінь вікна без рамки
                MemorySegment margins = a.allocate(16);
                for (int i = 0; i < 4; i++) margins.set(ValueLayout.JAVA_INT, i * 4L, 1);
                hr = (int) dwmExtendFrame.invokeExact(hwnd, margins);
            }
            int ok = (int) setWindowPos.invokeExact(hwnd, 0L, 0, 0, 0, 0,
                    SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOACTIVATE | SWP_FRAMECHANGED);

            stage.showingProperty().addListener((o, was, now) -> {
                if (!now) { Long h = handles.remove(stage); if (h != null) windows.remove(h); }
            });
            return true;
        } catch (Throwable t) {
            System.err.println("[native-window] attach failed: " + t);
            return false;
        }
    }

    public static boolean isAttached(Stage stage) { return stage != null && handles.containsKey(stage); }

    /** Розгорнути / відновити з рідною анімацією Windows. */
    public static void toggleMaximize(Stage stage) {
        Long h = handles.get(stage);
        if (h == null) return;
        try {
            int zoomed = (int) isZoomed.invokeExact((long) h);
            int ok = (int) showWindow.invokeExact((long) h, zoomed != 0 ? SW_RESTORE : SW_MAXIMIZE);
        } catch (Throwable ignored) {}
    }

    public static boolean isMaximized(Stage stage) {
        Long h = handles.get(stage);
        if (h == null) return false;
        try { return (int) isZoomed.invokeExact((long) h) != 0; } catch (Throwable t) { return false; }
    }

    /** Згорнути з рідною анімацією. */
    public static void minimize(Stage stage) {
        Long h = handles.get(stage);
        if (h == null) { stage.setIconified(true); return; }
        try { int ok = (int) showWindow.invokeExact((long) h, SW_MINIMIZE); } catch (Throwable t) { stage.setIconified(true); }
    }

    /** Сховати вікно (і кнопку на панелі завдань), не закриваючи його для JavaFX, або показати знову. */
    public static boolean setHidden(Stage stage, boolean hidden) {
        Long h = handles.get(stage);
        if (h == null) return false;
        try {
            int was = (int) showWindow.invokeExact((long) h, hidden ? SW_HIDE : SW_SHOW);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ── пошук HWND: тимчасово унікальний заголовок → FindWindowW ──
    private static long findHwnd(Stage stage) throws Throwable {
        String old = stage.getTitle();
        String tmp = "LinkUp-native-" + System.nanoTime();
        stage.setTitle(tmp);
        try (Arena a = Arena.ofConfined()) {
            MemorySegment name = a.allocateFrom(tmp + "\0", StandardCharsets.UTF_16LE);
            return (long) findWindowW.invokeExact(0L, name);
        } finally {
            stage.setTitle(old);
        }
    }

    // ── віконна процедура (викликається Windows у потоці JavaFX) ──
    @SuppressWarnings("unused")
    private static long wndProc(long hwnd, int msg, long wParam, long lParam) {
        Entry e = windows.get(hwnd);
        try {
            if (e != null) {
                switch (msg) {
                    case WM_NCCALCSIZE -> {
                        if (wParam != 0) {
                            if ((int) isZoomed.invokeExact(hwnd) != 0) fitToWorkArea(hwnd, lParam);
                            return 0;   // уся площа вікна — клієнтська (системної шапки й рамки немає)
                        }
                    }
                    case WM_NCHITTEST -> {
                        return hitTest(e, hwnd, lParam);
                    }
                    case WM_NCACTIVATE -> {
                        // -1: не перемальовувати (вже прихований) неклієнтський край
                        return (long) callWindowProcW.invokeExact(e.oldProc, hwnd, msg, wParam, -1L);
                    }
                    default -> { }
                }
                return (long) callWindowProcW.invokeExact(e.oldProc, hwnd, msg, wParam, lParam);
            }
        } catch (Throwable t) {
            // Виняток з upcall обвалив би JVM — передаємо далі як є
        }
        if (e == null) return 0;
        try {
            return (long) callWindowProcW.invokeExact(e.oldProc, hwnd, msg, wParam, lParam);
        } catch (Throwable t) {
            return 0;
        }
    }

    /** Розгорнуте вікно Windows ставить трохи за межі екрана — обрізаємо клієнтську частину до робочої області. */
    private static void fitToWorkArea(long hwnd, long lParam) throws Throwable {
        try (Arena a = Arena.ofConfined()) {
            long mon = (long) monitorFromWindow.invokeExact(hwnd, MONITOR_DEFAULTTONEAREST);
            MemorySegment mi = a.allocate(40);
            mi.set(ValueLayout.JAVA_INT, 0, 40);
            if ((int) getMonitorInfoW.invokeExact(mon, mi) == 0) return;
            int left = mi.get(ValueLayout.JAVA_INT, 20), top = mi.get(ValueLayout.JAVA_INT, 24);
            int right = mi.get(ValueLayout.JAVA_INT, 28), bottom = mi.get(ValueLayout.JAVA_INT, 32);
            // Панель завдань, що ховається: лишаємо 1 піксель знизу, щоб вона могла з'явитися
            if (taskbarAutoHide(a)) bottom -= 1;
            MemorySegment rc = MemorySegment.ofAddress(lParam).reinterpret(16);
            rc.set(ValueLayout.JAVA_INT, 0, left);
            rc.set(ValueLayout.JAVA_INT, 4, top);
            rc.set(ValueLayout.JAVA_INT, 8, right);
            rc.set(ValueLayout.JAVA_INT, 12, bottom);
        }
    }

    private static boolean taskbarAutoHide(Arena a) {
        try {
            MemorySegment abd = a.allocate(48);
            abd.set(ValueLayout.JAVA_INT, 0, 48);
            long state = (long) shAppBarMessage.invokeExact(ABM_GETSTATE, abd);
            return (state & ABS_AUTOHIDE) != 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private static long hitTest(Entry e, long hwnd, long lParam) throws Throwable {
        int x = (short) (lParam & 0xFFFF);
        int y = (short) ((lParam >> 16) & 0xFFFF);
        int left, top, right, bottom;
        try (Arena a = Arena.ofConfined()) {
            MemorySegment rc = a.allocate(16);
            if ((int) getWindowRect.invokeExact(hwnd, rc) == 0) return HTCLIENT;
            left = rc.get(ValueLayout.JAVA_INT, 0);
            top = rc.get(ValueLayout.JAVA_INT, 4);
            right = rc.get(ValueLayout.JAVA_INT, 8);
            bottom = rc.get(ValueLayout.JAVA_INT, 12);
        }
        int dpi = 96;
        if (getDpiForWindow != null) {
            int d = (int) getDpiForWindow.invokeExact(hwnd);
            if (d > 0) dpi = d;
        }
        boolean zoomed = (int) isZoomed.invokeExact(hwnd) != 0;

        // Краї для зміни розміру (лише не розгорнуте вікно)
        if (!zoomed) {
            int b = Math.round(6f * dpi / 96f);
            boolean l = x < left + b, r = x >= right - b, t = y < top + b, bt = y >= bottom - b;
            if (t && l) return HTTOPLEFT;
            if (t && r) return HTTOPRIGHT;
            if (bt && l) return HTBOTTOMLEFT;
            if (bt && r) return HTBOTTOMRIGHT;
            if (l) return HTLEFT;
            if (r) return HTRIGHT;
            if (t) return HTTOP;
            if (bt) return HTBOTTOM;
        }

        // Шапка LinkUp (крім кнопок) — перетягування, подвійний клік, Snap
        if (e.caption != null) {
            double scale = e.stage.getOutputScaleX() > 0 ? e.stage.getOutputScaleX() : dpi / 96.0;
            double sx = (x - left) / scale, sy = (y - top) / scale;
            if (e.caption.isCaption(sx, sy)) return HTCAPTION;
        }
        return HTCLIENT;
    }
}
