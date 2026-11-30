package com.linkup.linkupmobile.call;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuTheme;

import org.webrtc.RendererCommon;
import org.webrtc.SurfaceViewRenderer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Екран дзвінка: вхідний (прийняти / з відео / відхилити), вихідний і розмова.
 * Велике відео співрозмовника, своє — у віконці; пульсуючий аватар, поки дзвонить; таймер розмови;
 * кнопки: мікрофон, камера, перемкнути камеру, гучномовець, завершити.
 */
public class CallActivity extends AppCompatActivity implements CallManager.Ui {

    private static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    /** «Відповісти» зі сповіщення вхідного дзвінка. */
    public static final String EXTRA_ACCEPT = "lu_accept";

    private CallManager cm;
    private final Handler h = new Handler(Looper.getMainLooper());
    private SurfaceViewRenderer remoteView;
    private TextureViewRenderer localView;
    private View localBox, center, controls, incoming, remoteBox;
    private ImageView avatar;
    private TextView name, status, letter;
    private final List<ObjectAnimator> rings = new ArrayList<>();
    private ImageView btnMic, btnCam, btnSwitch, btnSpeaker;
    private boolean renderersReady, finishing, inPip;
    private Runnable pendingAccept;

    private final ActivityResultLauncher<String[]> perms = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), res -> {
                Runnable r = pendingAccept;
                pendingAccept = null;
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    if (r != null) r.run();
                } else if (cm.phase() == CallManager.Phase.INCOMING) {
                    cm.decline(); // без мікрофона прийняти дзвінок не вийде
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        com.linkup.linkupmobile.utils.EdgeToEdge.apply(this);
        cm = CallManager.get(this);
        if (!cm.busy()) { finish(); return; }
        try {
            setContentView(build());
        } catch (Throwable t) {
            CallManager.reportFailure(t);
            cm.hangup();
            finish();
            return;
        }
        com.linkup.linkupmobile.utils.SafeArea.padRoot(this); // кнопки й імʼя не під статус-баром і не під смужкою жестів
        cm.setUi(this);
        initRenderers();
        onState();
        playEntrance();
        handleAccept(getIntent());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                // дзвінок не кидаємо випадково: "назад" лише згортає вікно (з відео — у маленьке вікно)
                if (!enterPip()) moveTaskToBack(true);
            }
        });
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleAccept(intent);
    }

    /** «Відповісти» зі сповіщення — одразу приймаємо голосом (дозвіл на мікрофон спитаємо, якщо треба). */
    private void handleAccept(android.content.Intent i) {
        if (i == null || cm == null || !i.getBooleanExtra(EXTRA_ACCEPT, false)) return;
        i.removeExtra(EXTRA_ACCEPT);
        IncomingNotif.cancel(this);
        if (cm.phase() == CallManager.Phase.INCOMING) acceptWith(false);
    }

    // ═════════════ Розмітка ═════════════

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private View build() {
        FrameLayout root = new FrameLayout(this);
        int aura = auraColor();
        root.setBackgroundResource(R.drawable.lu_bg_app);

        // м'яке сяйво кольору аури за аватаркою
        View glow = new View(this);
        GradientDrawable gl = new GradientDrawable();
        gl.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        gl.setGradientRadius(dp(260));
        gl.setColors(new int[]{(aura & 0x00FFFFFF) | 0x47000000, (aura & 0x00FFFFFF) | 0x14000000, 0x00000000});
        glow.setBackground(gl);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(dp(540), dp(540), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        glp.topMargin = -dp(60);
        root.addView(glow, glp);

        // відео співрозмовника — на весь екран
        FrameLayout rb = new FrameLayout(this);
        remoteBox = rb;
        remoteView = new SurfaceViewRenderer(this);
        rb.addView(remoteView, new FrameLayout.LayoutParams(-1, -1));
        View vshade = new View(this);
        vshade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x66000000, 0x00000000, 0x00000000, 0x80000000}));
        rb.addView(vshade, new FrameLayout.LayoutParams(-1, -1));
        rb.setVisibility(View.GONE);
        root.addView(rb, new FrameLayout.LayoutParams(-1, -1));

        // верхня смужка: згорнути · тип дзвінка
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(10), dp(16), dp(10));
        ImageView min = new ImageView(this);
        min.setImageResource(R.drawable.lu_ic_back);
        min.setBackgroundResource(R.drawable.lu_btn_round_icon);
        min.setPadding(dp(10), dp(10), dp(10), dp(10));
        min.setRotation(-90f);
        min.setContentDescription(L.t("Згорнути"));
        min.setOnClickListener(v -> { press(v); moveTaskToBack(true); });
        top.addView(min, new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView kind = new TextView(this);
        kind.setText(cm.isVideo() ? L.t("Відеодзвінок") : L.t("Аудіодзвінок"));
        kind.setTextSize(14.5f);
        kind.setTypeface(com.linkup.linkupmobile.utils.LuFont.semibold());
        kind.setTextColor(getColor(R.color.lu_text_secondary));
        kind.setGravity(Gravity.CENTER);
        top.addView(kind, new LinearLayout.LayoutParams(0, -2, 1f));
        // маски — праворуч у шапці (з'являються, коли камера ввімкнена)
        ImageView mk = new ImageView(this);
        mk.setImageResource(R.drawable.lu_ic_masks);
        mk.setPadding(dp(10), dp(10), dp(10), dp(10));
        mk.setContentDescription(L.t("Маски"));
        mk.setOnClickListener(v -> { press(v); toggleMasks(); });
        btnMasks = mk;
        top.addView(mk, new LinearLayout.LayoutParams(dp(42), dp(42)));
        topBar = top;
        topKind = kind;
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // аватар, ім'я, статус
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        center = col;
        FrameLayout av = new FrameLayout(this);
        for (int i = 0; i < 3; i++) {
            View ring = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor((aura & 0x00FFFFFF) | 0x2E000000);
            ring.setBackground(g);
            av.addView(ring, new FrameLayout.LayoutParams(dp(150), dp(150), Gravity.CENTER));
            ObjectAnimator an = ObjectAnimator.ofPropertyValuesHolder(ring,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.75f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.75f),
                    PropertyValuesHolder.ofFloat(View.ALPHA, 0.9f, 0f));
            an.setDuration(2400);
            an.setStartDelay(i * 800L);
            an.setRepeatCount(ValueAnimator.INFINITE);
            rings.add(an);
        }
        // біла облямівка й тінь — як аватар у профілі
        View frame = new View(this);
        GradientDrawable fr = new GradientDrawable();
        fr.setShape(GradientDrawable.OVAL);
        fr.setColor(getColor(R.color.lu_card));
        frame.setBackground(fr);
        frame.setElevation(dp(10));
        av.addView(frame, new FrameLayout.LayoutParams(dp(158), dp(158), Gravity.CENTER));
        avatar = new ImageView(this);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable ab = new GradientDrawable();
        ab.setShape(GradientDrawable.OVAL);
        ab.setColors(new int[]{lighten(aura, 0.25f), aura});
        avatar.setBackground(ab);
        avatar.setElevation(dp(10));
        av.addView(avatar, new FrameLayout.LayoutParams(dp(146), dp(146), Gravity.CENTER));
        letter = new TextView(this);
        letter.setTextColor(Color.WHITE);
        letter.setTextSize(52);
        letter.setGravity(Gravity.CENTER);
        letter.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
        letter.setElevation(dp(11));
        av.addView(letter, new FrameLayout.LayoutParams(dp(146), dp(146), Gravity.CENTER));
        col.addView(av, new LinearLayout.LayoutParams(dp(270), dp(270)));
        name = new TextView(this);
        name.setTextColor(getColor(R.color.lu_text_primary));
        name.setTextSize(30);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
        name.setPadding(dp(28), 0, dp(28), 0);
        col.addView(name);
        // статус / таймер — у пігулці
        LinearLayout chip = new LinearLayout(this);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(dp(14), dp(7), dp(16), dp(7));
        GradientDrawable cg = new GradientDrawable();
        cg.setCornerRadius(dp(20));
        cg.setColor(getColor(R.color.lu_card));
        cg.setStroke(Math.max(1, dp(1)), getColor(R.color.lu_card_edge));
        chip.setBackground(cg);
        liveDot = new View(this);
        GradientDrawable dg = new GradientDrawable();
        dg.setShape(GradientDrawable.OVAL);
        dg.setColor(0xFF20BF6B);
        liveDot.setBackground(dg);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(8), dp(8));
        dl.setMarginEnd(dp(8));
        chip.addView(liveDot, dl);
        status = new TextView(this);
        status.setTextColor(getColor(R.color.lu_text_secondary));
        status.setTextSize(15f);
        status.setTypeface(com.linkup.linkupmobile.utils.LuFont.semibold());
        chip.addView(status);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.topMargin = dp(12);
        col.addView(chip, sl);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        cl.topMargin = dp(70);
        root.addView(col, cl);

        // своє відео — у віконці, яке можна перетягнути в будь-який кут (як у FaceTime)
        FrameLayout lb = new FrameLayout(this);
        localBox = lb;
        GradientDrawable lbg = new GradientDrawable();
        lbg.setCornerRadius(dp(LOCAL_RADIUS));
        lbg.setColor(0xFF1C1C1E);
        lb.setBackground(lbg);
        lb.setClipToOutline(true); // TextureView обрізається рамкою (SurfaceView — ні, звідси були «криві» кути)
        lb.setElevation(dp(12));
        localView = new TextureViewRenderer(this);
        lb.addView(localView, new FrameLayout.LayoutParams(-1, -1));
        // тонка світла облямівка поверх відео — рівно по краю віконця
        View edge = new View(this);
        GradientDrawable eg = new GradientDrawable();
        eg.setCornerRadius(dp(LOCAL_RADIUS));
        eg.setColor(Color.TRANSPARENT);
        eg.setStroke(Math.max(1, dp(1.5f)), 0x59FFFFFF);
        edge.setBackground(eg);
        lb.addView(edge, new FrameLayout.LayoutParams(-1, -1));
        lb.setVisibility(View.GONE);
        FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(dp(LOCAL_W), dp(LOCAL_W * 16 / 9f), Gravity.TOP | Gravity.START);
        root.addView(lb, ll);
        localCorner = getPreferences(MODE_PRIVATE).getInt("local_corner", 1); // за замовчуванням — угорі праворуч
        lb.setOnTouchListener(new LocalDrag());
        lb.setTag(R.id.lu_no_press, true); // своє віконце має власну анімацію натиску й перетягування
        lb.setOnClickListener(v -> cm.switchCamera()); // дотик без руху — інша камера
        lb.setContentDescription(L.t("Перемкнути камеру"));
        lb.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (!dragging) snapLocal(false); });
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (!dragging) snapLocal(false); });

        // ── картка керування (бенто) ──
        LinearLayout ctl = card();
        controls = ctl;
        ctl.addView(buildMasksStrip(), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        btnSpeaker = round(R.drawable.lu_ic_volume_up, false, v -> cm.toggleSpeaker());
        btnCam = round(R.drawable.lu_ic_videocam, false, v -> withPerm(true, cm::toggleCam));
        btnSwitch = round(R.drawable.lu_ic_flip_camera, false, v -> cm.switchCamera());
        btnMic = round(R.drawable.lu_ic_mic, false, v -> cm.toggleMic());
        row.addView(tileLabeled(btnSpeaker, L.t("Динамік"), 0));
        row.addView(tileLabeled(btnCam, L.t("Камера"), 1));
        switchTile = tileLabeled(btnSwitch, L.t("Перемкнути"), 2);
        row.addView(switchTile);
        row.addView(tileLabeled(btnMic, L.t("Мікрофон"), 3));
        ctl.addView(row, new LinearLayout.LayoutParams(-1, -2));
        View end = pill(R.drawable.lu_ic_call_end, L.t("Завершити"), 0xFFE5484D, Color.WHITE, v -> cm.hangup());
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, dp(58));
        el.topMargin = dp(16);
        ctl.addView(end, el);
        root.addView(ctl, cardLp());

        // ── вхідний: відхилити / прийняти (/ з відео) ──
        LinearLayout inc = card();
        incoming = inc;
        if (cm.isVideo()) {
            View withVideo = pill(R.drawable.lu_ic_videocam, L.t("Прийняти з відео"), getColor(R.color.lu_tile_mint), getColor(R.color.lu_tile_mint_ink), v -> acceptWith(true));
            inc.addView(withVideo, new LinearLayout.LayoutParams(-1, dp(56)));
        }
        LinearLayout two = new LinearLayout(this);
        View decline = pill(R.drawable.lu_ic_call_end, L.t("Відхилити"), 0xFFE5484D, Color.WHITE, v -> cm.decline());
        View accept = pill(R.drawable.lu_ic_phone, L.t("Прийняти"), 0xFF20BF6B, Color.WHITE, v -> acceptWith(false));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, dp(60), 1f);
        dlp.setMarginEnd(dp(6));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0, dp(60), 1f);
        alp.setMarginStart(dp(6));
        two.addView(decline, dlp);
        two.addView(accept, alp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        if (cm.isVideo()) tlp.topMargin = dp(12);
        inc.addView(two, tlp);
        root.addView(inc, cardLp());
        // кнопка "Прийняти" ледь "дихає", поки дзвонять
        breathe = ObjectAnimator.ofPropertyValuesHolder(accept,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.04f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.04f));
        breathe.setDuration(900);
        breathe.setRepeatMode(ValueAnimator.REVERSE);
        breathe.setRepeatCount(ValueAnimator.INFINITE);
        return root;
    }

    private View topBar, switchTile, liveDot;
    private TextView topKind;
    private ObjectAnimator breathe;

    private static final int[][] TONES = {
            {R.color.lu_tile_sky, R.color.lu_tile_sky_ink},
            {R.color.lu_tile_mint, R.color.lu_tile_mint_ink},
            {R.color.lu_tile_peach, R.color.lu_tile_peach_ink},
            {R.color.lu_tile_lilac, R.color.lu_tile_lilac_ink}};

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(18), dp(16), dp(16));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(34));
        g.setColor(getColor(R.color.lu_card));
        g.setStroke(Math.max(1, dp(1)), getColor(R.color.lu_card_edge));
        c.setBackground(g);
        c.setElevation(dp(14));
        return c;
    }

    private FrameLayout.LayoutParams cardLp() {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lp.setMargins(dp(14), 0, dp(14), dp(18));
        return lp;
    }

    private View tileLabeled(ImageView b, String label, int tone) {
        b.setTag(R.id.lu_safe_area, tone);
        setRoundOn(b, false);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.addView(b, new LinearLayout.LayoutParams(dp(58), dp(58)));
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(12.5f);
        t.setTypeface(com.linkup.linkupmobile.utils.LuFont.semibold());
        t.setTextColor(getColor(R.color.lu_text_primary));
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(t, 9, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, dp(17));
        tl.topMargin = dp(7);
        c.addView(t, tl);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(dp(2), 0, dp(2), 0);
        c.setLayoutParams(lp);
        return c;
    }

    private ImageView round(int icon, boolean on, View.OnClickListener l) {
        ImageView b = new ImageView(this);
        b.setImageResource(icon);
        b.setPadding(dp(16), dp(16), dp(16), dp(16));
        b.setOnClickListener(v -> { press(v); l.onClick(v); });
        setRoundOn(b, on);
        return b;
    }

    /** on — увімкнено/виділено (заливка кольором акценту), інакше — пастельний сквіркл. */
    private void setRoundOn(ImageView b, boolean on) {
        Object t = b.getTag(R.id.lu_safe_area);
        int[] tone = TONES[t instanceof Integer ? (Integer) t : 3];
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(20));
        g.setColor(on ? LuTheme.accent(this) : getColor(tone[0]));
        b.setBackground(g);
        b.setColorFilter(on ? Color.WHITE : getColor(tone[1]));
    }

    /** Широка кнопка-пігулка з іконкою й підписом. */
    private View pill(int icon, String label, int bg, int ink, View.OnClickListener l) {
        LinearLayout p = new LinearLayout(this);
        p.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(30));
        g.setColor(bg);
        p.setBackground(g);
        ImageView ic = new ImageView(this);
        ic.setImageResource(icon);
        ic.setColorFilter(ink);
        p.addView(ic, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(16);
        t.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        t.setTextColor(ink);
        t.setSingleLine(true);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.setMarginStart(dp(10));
        p.addView(t, tl);
        p.setOnClickListener(v -> { press(v); l.onClick(v); });
        return p;
    }

    private static int lighten(int c, float k) {
        return Color.rgb(Math.round(Color.red(c) + (255 - Color.red(c)) * k), Math.round(Color.green(c) + (255 - Color.green(c)) * k),
                Math.round(Color.blue(c) + (255 - Color.blue(c)) * k));
    }

    private void press(View v) {
        v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(80).withEndAction(() ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start()).start();
    }

    // ═════════════ Відео ═════════════

    private void initRenderers() {
        try {
            org.webrtc.EglBase.Context ctx = CallEngine.egl().getEglBaseContext();
            remoteView.init(ctx, null);
            remoteView.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL);
            remoteView.setEnableHardwareScaler(true);
            localView.init(ctx, this::onLocalFrameSize);
            localView.setMirror(true);
            renderersReady = true;
            attachSinks();
        } catch (Throwable t) {
            renderersReady = false;
        }
    }

    private void attachSinks() {
        CallEngine e = cm.engine();
        if (e == null || !renderersReady) return;
        e.setLocalSink(localView);
        e.setRemoteSink(remoteView);
    }

    // ═════════════ Стан ═════════════

    private void acceptWith(boolean video) {
        withPerm(video, () -> {
            cm.accept(video);
            attachSinks();
        });
    }

    /** Мікрофон (і камера для відео) — перед тим, як прийняти/увімкнути. */
    private void withPerm(boolean video, Runnable r) {
        List<String> need = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.RECORD_AUDIO);
        if (video && ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.CAMERA);
        if (need.isEmpty()) { r.run(); return; }
        pendingAccept = r;
        perms.launch(need.toArray(new String[0]));
    }

    @Override
    public void onState() {
        if (finishing) return;
        CallManager.Phase p = cm.phase();
        CallManager.Peer peer = cm.peer();
        if (peer != null) {
            String n = peer.name != null && !peer.name.isEmpty() ? peer.name : L.t("Користувач");
            name.setText(n);
            if (peer.avatar != null && !peer.avatar.isEmpty()) {
                Glide.with(this).load(peer.avatar).circleCrop().into(avatar);
                letter.setVisibility(View.GONE);
            } else {
                letter.setText(n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT));
                letter.setVisibility(View.VISIBLE);
            }
        }
        boolean isIncoming = p == CallManager.Phase.INCOMING;
        incoming.setVisibility(isIncoming ? View.VISIBLE : View.GONE);
        controls.setVisibility(isIncoming ? View.GONE : View.VISIBLE);
        boolean ringing = p == CallManager.Phase.INCOMING || p == CallManager.Phase.RINGING || p == CallManager.Phase.OUTGOING;
        for (ObjectAnimator a : rings) {
            if (ringing && !a.isStarted()) a.start();
            else if (!ringing && a.isStarted()) { a.cancel(); ((View) a.getTarget()).setAlpha(0f); }
        }
        // відео
        boolean remoteVid = cm.remoteCam() && p == CallManager.Phase.ACTIVE;
        fade(remoteBox, remoteVid);
        center.animate().alpha(remoteVid ? 0f : 1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        if (topKind != null) topKind.setTextColor(remoteVid ? Color.WHITE : getColor(R.color.lu_text_secondary));
        androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
                .setAppearanceLightStatusBars(!remoteVid && (getResources().getConfiguration().uiMode
                        & android.content.res.Configuration.UI_MODE_NIGHT_MASK) != android.content.res.Configuration.UI_MODE_NIGHT_YES);
        if (liveDot != null) liveDot.setVisibility(p == CallManager.Phase.ACTIVE ? View.VISIBLE : View.GONE);
        if (breathe != null) {
            if (isIncoming && !breathe.isStarted()) breathe.start();
            else if (!isIncoming && breathe.isStarted()) breathe.cancel();
        }
        fade(localBox, cm.camOn());
        // дзеркало — лише для фронтальної камери (основна показує світ як є)
        CallEngine eng = cm.engine();
        if (localView != null) localView.setMirror(eng == null || eng.isFrontCamera());
        attachSinks();
        // кнопки
        setRoundOn(btnMic, !cm.micOn());
        btnMic.setImageResource(cm.micOn() ? R.drawable.lu_ic_mic : R.drawable.lu_ic_mic_off);
        setRoundOn(btnCam, cm.camOn());
        btnCam.setImageResource(cm.camOn() ? R.drawable.lu_ic_videocam : R.drawable.lu_ic_videocam_off);
        if (switchTile != null) switchTile.setVisibility(cm.camOn() ? View.VISIBLE : View.GONE);
        updateMasks(isIncoming);
        setRoundOn(btnSpeaker, cm.speakerOn());
        btnSpeaker.setImageResource(cm.speakerOn() ? R.drawable.lu_ic_volume_up : R.drawable.lu_ic_volume_mute);
        updateStatus();
        updatePip();
        if (inPip) pipLayout(true);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            updateStatus();
            if (cm.phase() == CallManager.Phase.ACTIVE) h.postDelayed(this, 1000);
        }
    };

    private void updateStatus() {
        if (cm.phase() == CallManager.Phase.ACTIVE && cm.connectedAt() > 0) {
            long s = (System.currentTimeMillis() - cm.connectedAt()) / 1000;
            String t = String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
            if (cm.reconnecting()) t = L.t("Відновлюємо з'єднання…");
            else if (!cm.remoteMic()) t += " · " + L.t("мікрофон вимкнено");
            status.setText(t);
            h.removeCallbacks(tick);
            h.postDelayed(tick, 1000);
        } else {
            status.setText(cm.status());
        }
    }

    private void fade(View v, boolean show) {
        if (show && (v.getVisibility() != View.VISIBLE || Boolean.TRUE.equals(v.getTag(R.id.lu_fade_hiding)))) {
            // показати, навіть якщо саме йде анімація приховування (інакше вона в кінці сховає знову)
            v.animate().cancel();
            v.setTag(R.id.lu_fade_hiding, null);
            if (v.getVisibility() != View.VISIBLE) { v.setVisibility(View.VISIBLE); v.setAlpha(0f); }
            v.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        } else if (!show && v.getVisibility() == View.VISIBLE && !Boolean.TRUE.equals(v.getTag(R.id.lu_fade_hiding))) {
            v.setTag(R.id.lu_fade_hiding, Boolean.TRUE);
            v.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).withEndAction(() -> {
                if (Boolean.TRUE.equals(v.getTag(R.id.lu_fade_hiding))) { v.setVisibility(View.GONE); v.setTag(R.id.lu_fade_hiding, null); }
            }).start();
        }
    }

    @Override
    public void onRemoteVideo() { attachSinks(); onState(); }

    @Override
    public void onFinished(String reason) {
        finishing = true;
        h.removeCallbacks(tick);
        for (ObjectAnimator a : rings) a.cancel();
        if (breathe != null) breathe.cancel();
        if (liveDot != null) liveDot.setVisibility(View.GONE);
        status.setText(reason != null ? reason : L.t("Дзвінок завершено"));
        center.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        controls.animate().alpha(0f).translationY(dp(30)).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        incoming.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        fade(remoteBox, false);
        fade(localBox, false);
        h.postDelayed(() -> {
            cm.reset();
            finish();
            overridePendingTransition(0, android.R.anim.fade_out);
        }, reason != null ? 1100 : 300);
    }

    private void playEntrance() {
        center.setAlpha(0f);
        center.setTranslationY(-dp(24));
        center.animate().alpha(1f).translationY(0f).setDuration(480).setInterpolator(EASE).start();
        for (View v : new View[]{controls, incoming}) {
            v.setAlpha(0f);
            v.setTranslationY(dp(40));
            v.animate().alpha(1f).translationY(0f).setStartDelay(120).setDuration(480).setInterpolator(EASE).start();
        }
    }

    // ═════════════ Маски й фон ═════════════

    private ImageView btnMasks;
    private LinearLayout masksStrip, fxRow;
    private TextView masksTitle, tabMasks, tabBg;
    private final List<View> fxItems = new ArrayList<>();
    private boolean masksOpen, bgTab;

    /**
     * Стрічка ефектів угорі картки кнопок (як лінзи в Snapchat / ефекти у FaceTime): вкладки «Маски» і «Фон»,
     * кружечки з прев'ю, обраний — з обідком акценту; над ними — назва й підказка, як «оживити» маску.
     */
    private View buildMasksStrip() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setVisibility(View.GONE);
        masksStrip = box;

        // вкладки
        LinearLayout tabs = new LinearLayout(this);
        tabs.setGravity(Gravity.CENTER);
        GradientDrawable tg = new GradientDrawable();
        tg.setCornerRadius(dp(16));
        tg.setColor(getColor(R.color.lu_glass_field));
        tabs.setBackground(tg);
        tabs.setPadding(dp(3), dp(3), dp(3), dp(3));
        tabMasks = tab(L.t("Маски"), () -> { bgTab = false; fillFx(); onState(); });
        tabBg = tab(L.t("Фон"), () -> { bgTab = true; fillFx(); onState(); });
        tabs.addView(tabMasks, new LinearLayout.LayoutParams(0, dp(30), 1f));
        tabs.addView(tabBg, new LinearLayout.LayoutParams(0, dp(30), 1f));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(dp(220), -2);
        tl.gravity = Gravity.CENTER_HORIZONTAL;
        tl.bottomMargin = dp(8);
        box.addView(tabs, tl);

        masksTitle = new TextView(this);
        masksTitle.setTextSize(13f);
        masksTitle.setTypeface(com.linkup.linkupmobile.utils.LuFont.semibold());
        masksTitle.setTextColor(getColor(R.color.lu_text_secondary));
        masksTitle.setGravity(Gravity.CENTER);
        masksTitle.setMaxLines(2);
        box.addView(masksTitle, new LinearLayout.LayoutParams(-1, -2));

        android.widget.HorizontalScrollView sc = new android.widget.HorizontalScrollView(this);
        sc.setHorizontalScrollBarEnabled(false);
        sc.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sc.setClipToPadding(false);
        fxRow = new LinearLayout(this);
        fxRow.setPadding(dp(2), dp(10), dp(2), dp(6));
        sc.addView(fxRow);
        box.addView(sc, new LinearLayout.LayoutParams(-1, -2));
        fillFx();

        View sep = new View(this);
        sep.setBackgroundColor(getColor(R.color.lu_divider));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.7f)));
        sl.topMargin = dp(6);
        sl.bottomMargin = dp(14);
        box.addView(sep, sl);
        return box;
    }

    private TextView tab(String text, Runnable click) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(13f);
        t.setTypeface(com.linkup.linkupmobile.utils.LuFont.semibold());
        t.setOnClickListener(v -> { press(v); click.run(); });
        return t;
    }

    /** Кружечки поточної вкладки. */
    private void fillFx() {
        if (fxRow == null) return;
        fxRow.removeAllViews();
        fxItems.clear();
        if (bgTab) {
            for (Backdrops.Backdrop b : Backdrops.all()) addFx(b.id, b.icon, b.name, () -> cm.setBackdrop(b.id));
        } else {
            for (FaceMasks.Mask m : FaceMasks.all()) addFx(m.id, m.icon, m.name, () -> cm.setMask(m.id));
        }
    }

    private void addFx(String id, String icon, String name, Runnable pick) {
        FrameLayout item = new FrameLayout(this);
        item.setTag(id);
        TextView t = new TextView(this);
        t.setText(icon);
        t.setTextSize(25f);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        item.addView(t, new FrameLayout.LayoutParams(-1, -1));
        item.setContentDescription(name);
        item.setOnClickListener(v -> {
            press(v);
            pick.run();
            v.animate().scaleX(1.12f).scaleY(1.12f).setDuration(110)
                    .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(160).start()).start();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(54), dp(54));
        lp.setMargins(dp(4), 0, dp(4), 0);
        fxRow.addView(item, lp);
        fxItems.add(item);
    }

    private void toggleMasks() {
        masksOpen = !masksOpen;
        onState();
    }

    private void updateMasks(boolean isIncoming) {
        if (btnMasks == null || masksStrip == null) return;
        boolean can = cm.camOn() && !isIncoming && !inPip && cm.phase() != CallManager.Phase.ENDED;
        btnMasks.setVisibility(can ? View.VISIBLE : View.INVISIBLE);
        String maskSel = cm.maskId(), bgSel = cm.backdropId();
        boolean on = !FaceMasks.NONE.equals(maskSel) || !Backdrops.NONE.equals(bgSel);
        int accent = LuTheme.accent(this);
        GradientDrawable bgd = new GradientDrawable();
        bgd.setShape(GradientDrawable.OVAL);
        bgd.setColor(on || masksOpen ? accent : getColor(R.color.lu_card));
        if (!(on || masksOpen)) bgd.setStroke(Math.max(1, dp(1)), getColor(R.color.lu_card_edge));
        btnMasks.setBackground(bgd);
        btnMasks.setColorFilter(on || masksOpen ? Color.WHITE : getColor(R.color.lu_text_primary));

        boolean show = can && masksOpen;
        if (show != (masksStrip.getVisibility() == View.VISIBLE)) {
            android.transition.TransitionManager.beginDelayedTransition((android.view.ViewGroup) controls,
                    new android.transition.AutoTransition().setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL));
            masksStrip.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        if (!can) masksOpen = false;

        // вкладки
        for (TextView tv : new TextView[]{tabMasks, tabBg}) {
            boolean act = (tv == tabBg) == bgTab;
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(13));
            g.setColor(act ? getColor(R.color.lu_card) : Color.TRANSPARENT);
            tv.setBackground(g);
            tv.setElevation(act ? dp(1) : 0);
            tv.setTextColor(getColor(act ? R.color.lu_text_primary : R.color.lu_text_secondary));
        }

        // назва / підказка
        String title;
        if (cm.maskUnavailable()) {
            title = L.t("Ефекти готуються: потрібні інтернет і Google Play services");
        } else if (bgTab) {
            Backdrops.Backdrop b = Backdrops.byId(bgSel);
            title = b != null ? b.name : L.t("Розмий або заміни все, що позаду тебе");
        } else {
            FaceMasks.Mask m = FaceMasks.byId(maskSel);
            title = m == null ? L.t("Оберіть маску — її побачить і співрозмовник")
                    : m.hint != null ? m.name + " · " + m.hint : m.name;
        }
        masksTitle.setText(title);

        String selected = bgTab ? bgSel : maskSel;
        for (View item : fxItems) {
            boolean sel = selected.equals(item.getTag());
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(sel ? (accent & 0x00FFFFFF) | 0x2E000000 : getColor(R.color.lu_glass_field));
            if (sel) g.setStroke(dp(2.5f), accent);
            item.setBackground(g);
        }
    }

    // ═════════════ Своє відео: віконце, що перетягується ═════════════

    private static final float LOCAL_W = 104f;       // ширина віконця (dp) для вертикального кадру
    private static final float LOCAL_RADIUS = 20f;
    private static final float LOCAL_MARGIN = 14f;
    private int localCorner;                          // 0 — угорі ліворуч, 1 — угорі праворуч, 2 — внизу ліворуч, 3 — внизу праворуч
    private boolean dragging;

    /** Віконце має ті ж пропорції, що й кадр камери (вертикальний / горизонтальний) — без «кривого» обрізання. */
    private void onLocalFrameSize(int w, int h) {
        if (localBox == null || w <= 0 || h <= 0) return;
        float ratio = Math.max(0.5625f, Math.min(1.7778f, h / (float) w));
        float width = ratio >= 1f ? LOCAL_W : LOCAL_W * 1.45f;
        android.view.ViewGroup.LayoutParams lp = localBox.getLayoutParams();
        int nw = dp(width), nh = dp(width * ratio);
        if (lp.width == nw && lp.height == nh) return;
        lp.width = nw;
        lp.height = nh;
        localBox.setLayoutParams(lp);
    }

    /** Межі, в яких живе віконце: під шапкою, над карткою кнопок, з відступами від країв. */
    private android.graphics.RectF localBounds() {
        View root = (View) localBox.getParent();
        float m = dp(LOCAL_MARGIN);
        float left = root.getPaddingLeft() + m;
        float right = root.getWidth() - root.getPaddingRight() - m - localBox.getWidth();
        float top = (topBar != null && topBar.getVisibility() == View.VISIBLE ? topBar.getBottom() : root.getPaddingTop()) + dp(6);
        float bottomEdge = controls != null && controls.getVisibility() == View.VISIBLE ? controls.getTop()
                : incoming != null && incoming.getVisibility() == View.VISIBLE ? incoming.getTop()
                : root.getHeight() - root.getPaddingBottom();
        float bottom = bottomEdge - m - localBox.getHeight();
        return new android.graphics.RectF(left, top, Math.max(left, right), Math.max(top, bottom));
    }

    private void snapLocal(boolean animate) {
        if (localBox == null || localBox.getWidth() == 0 || ((View) localBox.getParent()).getWidth() == 0) return;
        android.graphics.RectF b = localBounds();
        float x = (localCorner % 2 == 0 ? b.left : b.right) - localBox.getLeft();
        float y = (localCorner < 2 ? b.top : b.bottom) - localBox.getTop();
        if (!animate) {
            // cancel() зупиняє ВСІ анімації віконця, зокрема його появу (alpha 0 → 1). Саме так віконце
            // назавжди лишалось прозорим: воно з'являлось, одразу перекладалось (layout) — і поява зупинялась на alpha 0.
            boolean hiding = Boolean.TRUE.equals(localBox.getTag(R.id.lu_fade_hiding));
            if (localBox.animate() != null) localBox.animate().cancel();
            localBox.setTranslationX(x);
            localBox.setTranslationY(y);
            if (localBox.getVisibility() == View.VISIBLE) {
                if (hiding) { localBox.setTag(R.id.lu_fade_hiding, null); localBox.setVisibility(View.GONE); }
                else { localBox.setAlpha(1f); localBox.setScaleX(1f); localBox.setScaleY(1f); }
            }
            return;
        }
        localBox.animate().translationX(x).translationY(y).scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(380).setInterpolator(new android.view.animation.OvershootInterpolator(0.9f)).start();
    }

    /** Перетягування з «прилипанням» до найближчого кута (враховує швидкість кидка). Дотик без руху — змінити камеру. */
    private final class LocalDrag implements View.OnTouchListener {
        private float downX, downY, startTx, startTy;
        private android.view.VelocityTracker vt;
        private final int slop = android.view.ViewConfiguration.get(CallActivity.this).getScaledTouchSlop();

        @Override
        public boolean onTouch(View v, android.view.MotionEvent e) {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startTx = v.getTranslationX();
                    startTy = v.getTranslationY();
                    v.animate().cancel();
                    vt = android.view.VelocityTracker.obtain();
                    vt.addMovement(e);
                    v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(120).start();
                    return true;
                case android.view.MotionEvent.ACTION_MOVE: {
                    if (vt != null) vt.addMovement(e);
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (!dragging && Math.hypot(dx, dy) > slop) {
                        dragging = true;
                        v.animate().scaleX(1.04f).scaleY(1.04f).setDuration(120).start();
                    }
                    if (dragging) {
                        v.setTranslationX(startTx + dx);
                        v.setTranslationY(startTy + dy);
                    }
                    return true;
                }
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL: {
                    float vx = 0, vy = 0;
                    if (vt != null) {
                        vt.addMovement(e);
                        vt.computeCurrentVelocity(1000);
                        vx = vt.getXVelocity();
                        vy = vt.getYVelocity();
                        vt.recycle();
                        vt = null;
                    }
                    if (!dragging) {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
                        if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) v.performClick();
                        return true;
                    }
                    dragging = false;
                    // куди «долетить» віконце за інерцією — той кут і обираємо
                    android.graphics.RectF b = localBounds();
                    float cx = v.getLeft() + v.getTranslationX() + vx * 0.12f;
                    float cy = v.getTop() + v.getTranslationY() + vy * 0.12f;
                    boolean right = cx > (b.left + b.right) / 2f;
                    boolean bottom = cy > (b.top + b.bottom) / 2f;
                    localCorner = (bottom ? 2 : 0) + (right ? 1 : 0);
                    getPreferences(MODE_PRIVATE).edit().putInt("local_corner", localCorner).apply();
                    snapLocal(true);
                    return true;
                }
            }
            return false;
        }
    }

    // ═════════════ Картинка в картинці ═════════════

    private boolean pipEligible() {
        return cm != null && cm.phase() == CallManager.Phase.ACTIVE && (cm.remoteCam() || cm.camOn())
                && getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
    }

    private android.app.PictureInPictureParams pipParams() {
        android.app.PictureInPictureParams.Builder b = new android.app.PictureInPictureParams.Builder()
                .setAspectRatio(new android.util.Rational(9, 16));
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(pipEligible()).setSeamlessResizeEnabled(true);
        return b.build();
    }

    /** Android 12+: вийшли з відеодзвінка — він сам стає маленьким вікном. */
    private void updatePip() {
        if (Build.VERSION.SDK_INT >= 31) {
            try { setPictureInPictureParams(pipParams()); } catch (Exception ignored) { }
        }
    }

    private boolean enterPip() {
        if (Build.VERSION.SDK_INT < 26 || !pipEligible()) return false;
        try { return enterPictureInPictureMode(pipParams()); } catch (Exception e) { return false; }
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (Build.VERSION.SDK_INT < 31) enterPip(); // з Android 12 — само (setAutoEnterEnabled)
    }

    @Override
    public void onPictureInPictureModeChanged(boolean pip, @androidx.annotation.NonNull android.content.res.Configuration cfg) {
        super.onPictureInPictureModeChanged(pip, cfg);
        inPip = pip;
        pipLayout(pip);
        if (!pip) onState();
    }

    /** У маленькому вікні — лише відео співрозмовника, без кнопок і шапки. */
    private void pipLayout(boolean on) {
        if (!on) {
            if (topBar != null) topBar.setVisibility(View.VISIBLE);
            center.setVisibility(View.VISIBLE);
            return;
        }
        controls.setVisibility(View.GONE);
        incoming.setVisibility(View.GONE);
        if (topBar != null) topBar.setVisibility(View.GONE);
        localBox.animate().cancel();
        localBox.setTag(R.id.lu_fade_hiding, null);
        localBox.setVisibility(View.GONE);
        if (cm.remoteCam()) center.setVisibility(View.GONE);
    }

    // ═════════════ Дрібниці ═════════════

    private int auraColor() {
        CallManager.Peer p = cm.peer();
        try {
            if (p != null && p.aura != null) return Color.parseColor(p.aura);
        } catch (Exception ignored) { }
        return LuTheme.accent(this);
    }

    private static int darken(int c, float k) {
        return Color.rgb(Math.round(Color.red(c) * k), Math.round(Color.green(c) * k), Math.round(Color.blue(c) * k));
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        for (ObjectAnimator a : rings) a.cancel();
        if (cm != null) {
            CallEngine e = cm.engine();
            if (e != null) { e.setLocalSink(null); e.setRemoteSink(null); }
            cm.setUi(null);
        }
        try { if (remoteView != null) remoteView.release(); } catch (Throwable ignored) { }
        try { if (localView != null) localView.release(); } catch (Throwable ignored) { }
        super.onDestroy();
    }
}
