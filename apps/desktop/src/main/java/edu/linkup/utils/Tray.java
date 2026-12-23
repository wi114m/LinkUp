package edu.linkup.utils;

import javafx.application.Platform;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.net.URL;
import java.util.prefs.Preferences;

/** Значок біля годинника: хрестик ховає вікно, а LinkUp далі отримує повідомлення. */
public final class Tray {

    private static final Preferences PREFS = Preferences.userNodeForPackage(Tray.class);
    private static final String PREF_ON = "trayOnClose", PREF_TOLD = "trayTold";

    private static TrayIcon icon;
    private static Image plain, dotted;
    private static MenuItem openItem, quitItem;
    private static volatile Runnable opener;
    private static int unread;

    private Tray() { }

    /** Вікно вміємо ховати лише на Windows, та й GNOME значків у треї не показує. */
    public static boolean supported() { return Os.WINDOWS && SystemTray.isSupported(); }

    public static boolean enabled() { return PREFS.getBoolean(PREF_ON, true); }
    public static void setEnabled(boolean on) { PREFS.putBoolean(PREF_ON, on); }

    /** Дія «показати вікно» або null, якщо значка немає. */
    public static Runnable opener() { return opener; }
    public static synchronized boolean installed() { return icon != null; }

    /** Обидві дії виконуються в потоці JavaFX. */
    public static void install(Runnable open, Runnable quit) {
        remove();
        opener = open;
        EventQueue.invokeLater(() -> add(open, quit));
    }

    private static synchronized void add(Runnable open, Runnable quit) {
        if (opener != open) return;   // поки чекали, вийшли з акаунта
        try {
            if (!supported()) return;
            SystemTray tray = SystemTray.getSystemTray();
            Dimension size = tray.getTrayIconSize();
            URL logo = Tray.class.getResource("/edu/linkup/images/linkup-logo-256.png");
            BufferedImage src = javax.imageio.ImageIO.read(logo);
            plain = draw(src, size, false);
            dotted = draw(src, size, true);
            openItem = new MenuItem();
            quitItem = new MenuItem();
            openItem.addActionListener(e -> Platform.runLater(open));
            quitItem.addActionListener(e -> Platform.runLater(quit));
            PopupMenu menu = new PopupMenu();
            menu.add(openItem);
            menu.addSeparator();
            menu.add(quitItem);
            TrayIcon t = new TrayIcon(plain, "LinkUp", menu);
            t.addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) {
                    if (e.getButton() == MouseEvent.BUTTON1) Platform.runLater(open);
                }
            });
            tray.add(t);
            icon = t;
            refresh();
            relabel();
        } catch (Throwable e) {
            System.err.println("[tray] " + e);
        }
    }

    /** Мова змінилась. */
    public static synchronized void relabel() {
        if (icon == null) return;
        openItem.setLabel(I18n.tr("tray.open", "Відкрити LinkUp"));
        quitItem.setLabel(I18n.tr("tray.quit", "Вийти з програми"));
    }

    public static synchronized void remove() {
        opener = null;
        TrayIcon t = icon;
        icon = null;
        unread = 0;
        if (t != null) EventQueue.invokeLater(() -> SystemTray.getSystemTray().remove(t));
    }

    public static synchronized void setUnread(int n) {
        if (n == unread) return;
        unread = n;
        refresh();
    }

    private static void refresh() {
        if (icon == null) return;
        icon.setImage(unread > 0 ? dotted : plain);
        icon.setToolTip(unread > 0 ? "LinkUp (" + (unread > 99 ? "99+" : unread) + ")" : "LinkUp");
    }

    /** Один раз пояснити, куди поділось вікно. */
    public static synchronized void explainOnce() {
        if (icon == null || PREFS.getBoolean(PREF_TOLD, false)) return;
        PREFS.putBoolean(PREF_TOLD, true);
        icon.displayMessage("LinkUp", I18n.tr("tray.hint", "LinkUp працює далі й покаже нові повідомлення. Вийти можна через цей значок."), TrayIcon.MessageType.NONE);
    }

    static BufferedImage draw(BufferedImage src, Dimension size, boolean dot) {
        BufferedImage cur = src;
        // Зменшуємо вдвічі за крок, інакше дрібний значок рябить
        while (cur.getWidth() / 2 > size.width) cur = scale(cur, cur.getWidth() / 2, cur.getHeight() / 2);
        cur = scale(cur, size.width, size.height);
        if (!dot) return cur;
        Graphics2D g = cur.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int d = Math.max(6, size.width / 2), x = size.width - d, y = size.height - d;
        g.setComposite(AlphaComposite.Clear);
        g.fillOval(x - 1, y - 1, d + 2, d + 2);
        g.setComposite(AlphaComposite.SrcOver);
        g.setColor(new Color(0xFF3B30));
        g.fillOval(x, y, d, d);
        g.dispose();
        return cur;
    }

    private static BufferedImage scale(BufferedImage s, int w, int h) {
        BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = o.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(s, 0, 0, w, h, null);
        g.dispose();
        return o;
    }
}
