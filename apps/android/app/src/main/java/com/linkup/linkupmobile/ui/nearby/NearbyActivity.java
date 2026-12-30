package com.linkup.linkupmobile.ui.nearby;

import android.provider.Settings;
import android.os.SystemClock;
import android.net.Uri;
import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.mesh.Envelope;
import com.linkup.linkupmobile.mesh.MeshKeys;
import com.linkup.linkupmobile.mesh.MeshNet;
import com.linkup.linkupmobile.mesh.MeshSync;
import com.linkup.linkupmobile.ui.LuActivity;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.RemoteConfig;
import com.linkup.linkupmobile.utils.SessionManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * «Поруч» — чат без інтернету: телефони з відкритим цим екраном з'єднуються через Bluetooth / Wi-Fi
 * і передають повідомлення по ланцюжку. Дві вкладки: «Кімната» (усі поруч) і «Особисті» (зашифровано для контакту;
 * коли в когось у ланцюжку з'явиться інтернет — доставиться й у звичайний чат).
 * Працює, лише поки екран відкритий (так домовились — без фонової служби), тому екран не гасне.
 */
public class NearbyActivity extends LuActivity implements MeshNet.Listener {

    private static final int REQ = 7301;

    private MeshNet net;
    private String me, myName;
    private int accent;
    private float d;

    private TextView status, tabRoom, tabDm, empty;
    private LinearLayout list, inputBar;
    private ScrollView scroll;
    private EditText input;
    private View permCard;

    /** null — кімната; "" — список особистих; id — розмова з людиною. */
    private String mode = null;
    private ConnectivityManager.NetworkCallback netCb;

    private int dp(float v) { return Math.round(v * d); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        d = getResources().getDisplayMetrics().density;
        accent = LuTheme.accent(this);
        SessionManager sm = new SessionManager(this);
        me = EdgeClient.getMyUserId() != null ? EdgeClient.getMyUserId() : sm.getUserId();
        if (me == null) { finish(); return; }
        if (EdgeClient.getMyUserId() == null) EdgeClient.setMyUserId(me);
        myName = sm.getCurrentUser() != null ? sm.getCurrentUser().getName() : "";
        net = MeshNet.get(this);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); // мережа живе, поки екран відкритий
        setContentView(build());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (mode != null && !mode.isEmpty()) { show(""); return; }
                finish();
            }
        });
        MeshKeys.prepare(this); // з інтернетом — оновити ключі контактів
        show(null);
    }

    // розмітка

    private GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }

    private View build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.lu_bg_solid));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(8), dp(8), dp(16), dp(8));
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.lu_ic_back);
        back.setColorFilter(getColor(R.color.lu_text_primary));
        back.setPadding(dp(10), dp(10), dp(10), dp(10));
        back.setBackgroundResource(R.drawable.lu_btn_round_icon);
        back.setContentDescription(L.t("Назад"));
        back.setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        head.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(10));
        head.addView(titles, tl);
        TextView title = new TextView(this);
        title.setText(L.t("Поруч"));
        title.setTextSize(20);
        title.setTypeface(LuFont.extrabold());
        title.setTextColor(getColor(R.color.lu_text_primary));
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(title);
        TextView beta = new TextView(this);
        beta.setText(L.t("Тест"));
        beta.setTextSize(11);
        beta.setTypeface(LuFont.bold());
        beta.setTextColor(getColor(R.color.lu_tile_peach_ink));
        beta.setBackground(round(getColor(R.color.lu_tile_peach), dp(8)));
        beta.setPadding(dp(7), dp(2), dp(7), dp(2));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
        bl.setMarginStart(dp(8));
        titleRow.addView(beta, bl);
        titles.addView(titleRow);
        status = new TextView(this);
        status.setOnClickListener(v -> showLog()); // діагностика: журнал з'єднань
        status.setTextSize(13);
        status.setTextColor(getColor(R.color.lu_text_secondary));
        titles.addView(status);
        ImageView radar = new ImageView(this);
        radar.setImageResource(R.drawable.lu_ic_nearby);
        radar.setColorFilter(accent);
        head.addView(radar, new LinearLayout.LayoutParams(dp(26), dp(26)));
        root.addView(head);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setPadding(dp(16), 0, dp(16), dp(8));
        tabRoom = tab(L.t("Кімната"), v -> show(null));
        tabDm = tab(L.t("Особисті"), v -> show(""));
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, dp(40), 1f);
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(0, dp(40), 1f);
        b.setMarginStart(dp(8));
        tabs.addView(tabRoom, a);
        tabs.addView(tabDm, b);
        root.addView(tabs);

        permCard = permissionCard();
        root.addView(permCard);

        FrameLayout body = new FrameLayout(this);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(14), dp(4), dp(14), dp(12));
        scroll.addView(list, new ScrollView.LayoutParams(-1, -2));
        body.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        empty = new TextView(this);
        empty.setGravity(Gravity.CENTER);
        empty.setTextSize(14);
        empty.setLineSpacing(dp(3), 1f);
        empty.setTextColor(getColor(R.color.lu_text_secondary));
        empty.setPadding(dp(32), 0, dp(32), dp(40));
        body.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));

        inputBar = new LinearLayout(this);
        inputBar.setGravity(Gravity.CENTER_VERTICAL);
        inputBar.setPadding(dp(12), dp(8), dp(12), dp(10));
        input = new EditText(this);
        input.setHint(L.message());
        input.setTextSize(16);
        input.setMaxLines(5);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setTextColor(getColor(R.color.lu_text_primary));
        input.setHintTextColor(getColor(R.color.lu_text_hint));
        input.setBackground(round(getColor(R.color.lu_card), dp(22)));
        input.setPadding(dp(16), dp(10), dp(16), dp(10));
        inputBar.addView(input, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView send = new ImageView(this);
        send.setImageResource(R.drawable.lu_ic_send);
        send.setColorFilter(Color.WHITE);
        send.setPadding(dp(11), dp(11), dp(11), dp(11));
        GradientDrawable sb = new GradientDrawable();
        sb.setShape(GradientDrawable.OVAL);
        sb.setColor(accent);
        send.setBackground(sb);
        send.setContentDescription(L.t("Надіслати"));
        send.setOnClickListener(v -> send());
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(dp(46), dp(46));
        sl.setMarginStart(dp(8));
        inputBar.addView(send, sl);
        root.addView(inputBar);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, wi) -> {
            Insets bars = wi.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            int ime = wi.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            v.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime));
            return WindowInsetsCompat.CONSUMED;
        });
        return root;
    }

    private TextView tab(String text, View.OnClickListener click) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(14);
        t.setTypeface(LuFont.bold());
        t.setOnClickListener(click);
        return t;
    }

    private void paintTabs() {
        boolean room = mode == null;
        for (TextView t : new TextView[]{tabRoom, tabDm}) {
            boolean on = (t == tabRoom) == room;
            t.setBackground(round(on ? accent : getColor(R.color.lu_card), dp(20)));
            t.setTextColor(on ? Color.WHITE : getColor(R.color.lu_text_primary));
        }
    }

    private View permissionCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(getColor(R.color.lu_card), dp(20)));
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        TextView t = new TextView(this);
        t.setText(L.t("Щоб знаходити телефони поруч без інтернету, LinkUp потрібен доступ до Bluetooth і пристроїв поблизу. Ваше місцезнаходження нікуди не передається."));
        t.setTextSize(14);
        t.setTextColor(getColor(R.color.lu_text_primary));
        t.setLineSpacing(dp(2), 1f);
        c.addView(t);
        TextView btn = new TextView(this);
        btn.setText(L.t("Дозволити"));
        btn.setTextColor(Color.WHITE);
        btn.setTypeface(LuFont.bold());
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(round(accent, dp(16)));
        btn.setOnClickListener(v -> askPermissions());
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(44));
        bl.topMargin = dp(10);
        c.addView(btn, bl);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(14), 0, dp(14), dp(8));
        c.setLayoutParams(lp);
        c.setVisibility(View.GONE);
        return c;
    }

    // дозволи

    private String[] permissions() {
        List<String> p = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) {
            p.add(Manifest.permission.BLUETOOTH_SCAN);
            p.add(Manifest.permission.BLUETOOTH_ADVERTISE);
            p.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        if (Build.VERSION.SDK_INT >= 33) p.add(Manifest.permission.NEARBY_WIFI_DEVICES);
        else p.add(Manifest.permission.ACCESS_FINE_LOCATION);
        return p.toArray(new String[0]);
    }

    private boolean granted() {
        for (String s : permissions()) if (ContextCompat.checkSelfPermission(this, s) != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    private long askedAt;

    private void askPermissions() {
        askedAt = SystemClock.elapsedRealtime();
        ActivityCompat.requestPermissions(this, permissions(), REQ);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQ) return;
        if (granted()) { permCard.setVisibility(View.GONE); net.start(); }
        else {
            permCard.setVisibility(View.VISIBLE);
            // раніше відмовили назавжди: система вікна не показує, тож кнопка нічого б не робила
            if (SystemClock.elapsedRealtime() - askedAt < 400) {
                try {
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
                } catch (Exception ignored) { }
            }
            Toast.makeText(this, L.t("Без цих дозволів телефони поруч не знайдуться"), Toast.LENGTH_LONG).show();
        }
    }

    // життєвий цикл

    @Override
    protected void onStart() {
        super.onStart();
        net.addListener(this);
        MeshSync.setOnDelivered(() -> runOnUiThread(this::render));
        if (granted()) { permCard.setVisibility(View.GONE); net.start(); }
        else permCard.setVisibility(View.VISIBLE); // запит — лише після кнопки: спершу людина читає, навіщо доступ
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        if (cm != null) {
            netCb = new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(@NonNull Network network) { MeshSync.flushSoon(NearbyActivity.this); runOnUiThread(() -> onPeers(net.connectedCount(), net.running())); }
                @Override public void onLost(@NonNull Network network) { runOnUiThread(() -> onPeers(net.connectedCount(), net.running())); }
            };
            try { cm.registerDefaultNetworkCallback(netCb); } catch (Exception ignored) { netCb = null; }
        }
        MeshSync.flush(this);
        onPeers(net.connectedCount(), net.running());
        render();
    }

    @Override
    protected void onStop() {
        super.onStop();
        net.removeListener(this);
        MeshSync.setOnDelivered(null);
        net.stop(); // лише при відкритому екрані
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        if (cm != null && netCb != null) try { cm.unregisterNetworkCallback(netCb); } catch (Exception ignored) { }
        netCb = null;
    }

    @Override
    public void onPeers(int connected, boolean running) {
        boolean online = MeshSync.online(this);
        String s;
        BluetoothAdapter bt = null;
        try {
            BluetoothManager bm = getSystemService(BluetoothManager.class);
            bt = bm != null ? bm.getAdapter() : null;
        } catch (Exception ignored) { }
        if (isEmulator()) s = L.t("На емуляторі «Поруч» не працює — потрібні два справжні телефони");
        else if (bt == null) s = L.t("На цьому пристрої немає Bluetooth (емулятор?) — «Поруч» тут не працює");
        else if (!btOn(bt)) s = L.t("Увімкніть Bluetooth, щоб знаходити телефони поруч");
        else if (net.startError() != null) s = L.t("Не вдалося запустити: ") + net.startError() + " · " + L.t("журнал");
        else if (!running) s = L.t("Вимкнено");
        else if (connected == 0) s = L.t("Шукаємо телефони поруч…");
        else s = L.t("Поруч на зв'язку: ") + connected;
        if (online) s += " · " + L.t("є інтернет");
        status.setText(s);
    }

    /** Емулятор Android Studio: Nearby там стартує, але нікого не знаходить. */
    static boolean isEmulator() {
        String f = Build.FINGERPRINT == null ? "" : Build.FINGERPRINT.toLowerCase(Locale.ROOT);
        String m = Build.MODEL == null ? "" : Build.MODEL.toLowerCase(Locale.ROOT);
        String pr = Build.PRODUCT == null ? "" : Build.PRODUCT.toLowerCase(Locale.ROOT);
        return f.startsWith("generic") || f.contains("emulator") || m.contains("sdk_gphone") || m.contains("emulator")
                || m.contains("android sdk built for") || pr.contains("sdk_gphone") || pr.startsWith("sdk") || "goldfish".equals(Build.HARDWARE)
                || "ranchu".equals(Build.HARDWARE);
    }

    private static boolean btOn(BluetoothAdapter bt) {
        try { return bt.isEnabled(); } catch (Exception e) { return true; }
    }

    private void showLog() {
        List<String> ev = net.events();
        StringBuilder sb = new StringBuilder();
        sb.append("Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append("), ")
                .append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        for (String p : permissions())
            sb.append(p.substring(p.lastIndexOf('.') + 1)).append(": ")
                    .append(ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED ? "так" : "НІ").append('\n');
        sb.append('\n');
        for (String e : ev) sb.append(e).append('\n');
        String text = sb.toString();
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setTextIsSelectable(true);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setPadding(dp(20), dp(8), dp(20), dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        Glass.dialog(new MaterialAlertDialogBuilder(this)
                .setTitle(L.t("Журнал «Поруч»"))
                .setView(sv)
                .setPositiveButton(L.t("Копіювати"), (dl, w) -> {
                    ClipboardManager cm = getSystemService(ClipboardManager.class);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("LinkUp mesh log", text));
                    Toast.makeText(this, L.t("Скопійовано"), Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(L.t("Закрити"), null)
                .create()).show();
    }

    @Override
    public void onEnvelope(Envelope.Checked c) {
        render();
    }

    // вигляд

    private void show(String m) {
        mode = m;
        paintTabs();
        inputBar.setVisibility(mode == null || !mode.isEmpty() ? View.VISIBLE : View.GONE);
        input.setHint(mode == null ? L.t("Повідомлення всім поруч") : L.t("Особисте повідомлення"));
        render();
    }

    private void render() {
        list.removeAllViews();
        List<Envelope.Checked> all = net.history();
        if (mode == null) renderRoom(all);
        else if (mode.isEmpty()) renderThreads(all);
        else renderThread(all, mode);
        scroll.post(() -> { if (mode == null || !mode.isEmpty()) scroll.fullScroll(View.FOCUS_DOWN); });
    }

    private void renderRoom(List<Envelope.Checked> all) {
        int n = 0;
        for (Envelope.Checked c : all) {
            if (!c.env.isRoom()) continue;
            list.addView(bubble(c, c.env.text(this, me)));
            n++;
        }
        empty.setVisibility(n == 0 ? View.VISIBLE : View.GONE);
        empty.setText(L.t("Тут пишуть усім, хто поруч і теж відкрив «Поруч» — без інтернету.\nПовідомлення передаються від телефона до телефона, тож долетять і трохи далі."));
    }

    private void renderThreads(List<Envelope.Checked> all) {
        Map<String, MeshKeys.Peer> peers = net.peers();
        LinkedHashMap<String, Envelope.Checked> last = new LinkedHashMap<>();
        for (Envelope.Checked c : all) {
            if (c.env.isRoom()) continue;
            String other = me.equals(c.env.from()) ? c.env.to() : me.equals(c.env.to()) ? c.env.from() : null;
            if (other == null) continue;
            last.remove(other);
            last.put(other, c);
        }
        List<String> order = new ArrayList<>(last.keySet());
        Collections.reverse(order);

        TextView add = new TextView(this);
        add.setText("＋  " + L.t("Написати контакту"));
        add.setTextSize(15);
        add.setTypeface(LuFont.bold());
        add.setTextColor(accent);
        add.setGravity(Gravity.CENTER_VERTICAL);
        add.setPadding(dp(16), 0, dp(16), 0);
        add.setBackground(round(getColor(R.color.lu_card), dp(18)));
        add.setOnClickListener(v -> pickContact());
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, dp(52));
        al.bottomMargin = dp(10);
        list.addView(add, al);

        for (String id : order) {
            Envelope.Checked c = last.get(id);
            MeshKeys.Peer p = peers.get(id);
            String name = p != null && p.name != null ? p.name : (me.equals(c.env.from()) ? L.t("Контакт") : c.name);
            String txt = c.env.text(this, me);
            list.addView(threadRow(id, name, (me.equals(c.env.from()) ? L.t("Ви: ") : "") + (txt != null ? txt : "…"), c.env.time()));
        }
        boolean none = order.isEmpty();
        empty.setVisibility(none ? View.VISIBLE : View.GONE);
        empty.setText(peers.isEmpty()
                ? L.t("Ключів контактів ще немає. Відкрийте LinkUp хоча б раз з інтернетом — тоді особисті повідомлення працюватимуть і без нього.")
                : L.t("Особисті повідомлення шифруються для однієї людини. Телефони в ланцюжку їх лише передають, прочитати не можуть.\nКоли в когось з'явиться інтернет — повідомлення прийде й у ваш звичайний чат."));
    }

    private View threadRow(String id, String name, String preview, long t) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setBackground(round(getColor(R.color.lu_card), dp(18)));
        TextView n = new TextView(this);
        n.setText(name + "   " + time(t));
        n.setTextSize(15);
        n.setTypeface(LuFont.bold());
        n.setTextColor(getColor(R.color.lu_text_primary));
        row.addView(n);
        TextView p = new TextView(this);
        p.setText(preview);
        p.setTextSize(14);
        p.setSingleLine(true);
        p.setEllipsize(TextUtils.TruncateAt.END);
        p.setTextColor(getColor(R.color.lu_text_secondary));
        row.addView(p);
        row.setOnClickListener(v -> show(id));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);
        return row;
    }

    private void renderThread(List<Envelope.Checked> all, String other) {
        MeshKeys.Peer p = net.peers().get(other);
        TextView head = new TextView(this);
        head.setText("🔒 " + (p != null && p.name != null ? p.name : L.t("Контакт")));
        head.setTextSize(16);
        head.setTypeface(LuFont.bold());
        head.setTextColor(getColor(R.color.lu_text_primary));
        head.setPadding(dp(4), dp(4), dp(4), dp(10));
        list.addView(head);
        int n = 0;
        for (Envelope.Checked c : all) {
            if (c.env.isRoom()) continue;
            boolean mine = me.equals(c.env.from()) && other.equals(c.env.to());
            boolean theirs = other.equals(c.env.from()) && me.equals(c.env.to());
            if (!mine && !theirs) continue;
            list.addView(bubble(c, c.env.text(this, me)));
            n++;
        }
        empty.setVisibility(n == 0 ? View.VISIBLE : View.GONE);
        empty.setText(L.t("Напишіть перше повідомлення. Воно дійде, якщо людина поруч (або в ланцюжку телефонів), чи пізніше — через інтернет."));
    }

    private View bubble(Envelope.Checked c, String text) {
        boolean mine = me.equals(c.env.from());
        LinearLayout wrap = new LinearLayout(this);
        wrap.setGravity(mine ? Gravity.END : Gravity.START);
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(dp(14), dp(9), dp(14), dp(8));
        b.setBackground(round(mine ? ((accent & 0x00FFFFFF) | 0x2E000000) : getColor(R.color.lu_card), dp(18)));
        if (!mine && c.env.isRoom()) {
            TextView who = new TextView(this);
            who.setText(c.verified ? c.name + " ✓" : c.name + " · " + L.t("неперевірено"));
            who.setTextSize(12.5f);
            who.setTypeface(LuFont.bold());
            who.setTextColor(c.verified ? accent : getColor(R.color.lu_text_secondary));
            b.addView(who);
        }
        TextView t = new TextView(this);
        t.setText(text != null ? text : L.t("🔒 Не вдалося розшифрувати"));
        t.setTextSize(15.5f);
        t.setTextColor(getColor(R.color.lu_text_primary));
        t.setTextIsSelectable(true);
        b.addView(t);
        TextView meta = new TextView(this);
        String m = time(c.env.time());
        if (mine && !c.env.isRoom()) m += net.isUploaded(c.env.id()) ? "  ·  " + L.t("доставлено через інтернет") : "  ·  " + L.t("чекає інтернету");
        meta.setText(m);
        meta.setTextSize(11);
        meta.setTextColor(getColor(R.color.lu_text_secondary));
        meta.setGravity(Gravity.END);
        b.addView(meta);
        wrap.addView(b, new LinearLayout.LayoutParams(-2, -2));
        b.setMinimumWidth(dp(80));
        ((LinearLayout.LayoutParams) b.getLayoutParams()).width = ViewGroup.LayoutParams.WRAP_CONTENT;
        b.post(() -> { int max = Math.round(list.getWidth() * 0.82f); if (max > 0 && b.getWidth() > max) { b.getLayoutParams().width = max; b.requestLayout(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(6);
        wrap.setLayoutParams(lp);
        return wrap;
    }

    private static String time(long t) {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(t));
    }

    // надсилання

    private void pickContact() {
        Map<String, MeshKeys.Peer> peers = net.peers();
        if (peers.isEmpty()) {
            Toast.makeText(this, L.t("Ключів контактів ще немає — відкрийте LinkUp з інтернетом хоча б раз"), Toast.LENGTH_LONG).show();
            return;
        }
        List<MeshKeys.Peer> ps = new ArrayList<>(peers.values());
        ps.removeIf(x -> me.equals(x.id));
        Collections.sort(ps, (x, y) -> String.valueOf(x.name).compareToIgnoreCase(String.valueOf(y.name)));
        String[] names = new String[ps.size()];
        for (int i = 0; i < ps.size(); i++) names[i] = ps.get(i).name != null ? ps.get(i).name : L.t("Користувач");
        Glass.dialog(new MaterialAlertDialogBuilder(this)
                .setTitle(L.t("Кому написати?"))
                .setItems(names, (dlg, which) -> show(ps.get(which).id))
                .create()).show();
    }

    private void send() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        try {
            Envelope e;
            if (mode == null) e = Envelope.room(this, me, myName, text);
            else {
                MeshKeys.Peer p = net.peers().get(mode);
                if (p == null) { Toast.makeText(this, L.t("Немає ключа цієї людини"), Toast.LENGTH_SHORT).show(); return; }
                e = Envelope.dm(this, me, myName, p, text);
            }
            input.setText("");
            net.publish(e);
        } catch (Exception ex) {
            Toast.makeText(this, L.t("Не вдалося. Спробуйте ще раз."), Toast.LENGTH_SHORT).show();
        }
    }

    public static void open(Context c) {
        if (RemoteConfig.blocked(c, RemoteConfig.NEARBY)) return;
        c.startActivity(new Intent(c, NearbyActivity.class));
    }
}
