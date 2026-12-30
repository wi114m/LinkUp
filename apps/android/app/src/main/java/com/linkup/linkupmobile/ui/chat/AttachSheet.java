package com.linkup.linkupmobile.ui.chat;

import android.Manifest;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.Size;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsAnimationCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.MediaInfo;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Шторка вкладень із трьома вкладками, як у Telegram:
 *  • «Фото та відео» — уся галерея сіткою 3×N (мініатюри з MediaStore, фіксовані клітинки, перелік у фоні),
 *    у відео — тривалість; вибір до 10 з номерами, перегляд довгим натисканням, камера;
 *  • «Файли» — системний вибір документів (будь-що, оригінали фото/відео, аудіофайли);
 *  • «Аудіо» — музика з телефона списком із вибором.
 * Низ шторки (вкладки / «Надіслати N») закріплений на екрані, хай як висунута шторка.
 * Тягнеться за шапку: вгору — на весь екран, вниз — закрити.
 */
public final class AttachSheet {

    /** Що надсилаємо: uri і тип за форматом десктопа (IMAGE, VIDEO, AUDIO, FILE). */
    public static final class Pick {
        public final Uri uri;
        public final String kind;
        /** Звідки летить мініатюра (координати вікна) і сама мініатюра — для польоту в чат; можуть бути null. */
        public RectF from;
        public Bitmap thumb;

        public Pick(Uri uri, String kind) {
            this.uri = uri;
            this.kind = kind;
        }
    }

    public interface Host {
        /** Вибране у шторці — у порядку вибору. */
        void send(@NonNull List<Pick> items);
        /** Те саме з підписом до фото/відео (null — без підпису). */
        default void send(@NonNull List<Pick> items, @Nullable String caption) { send(items); }
        /** Системний вибір файлів; kind — як надсилати (FILE чи AUDIO). */
        void pickFiles(@NonNull String[] mimes, @NonNull String kind);
        void openCamera();
        void requestGalleryAccess();
        void requestAudioAccess();
        /** Капсула часу (null-реалізація — кнопки немає). */
        default boolean canCapsule() { return false; }
        default void openCapsule() { }
        default boolean canPoll() { return false; }
        default void openPoll() { }
    }

    private static final int MAX = 10;
    private static final int TAB_MEDIA = 0, TAB_FILES = 1, TAB_AUDIO = 2;
    private static final String P_VIDEO = "android.permission.READ_MEDIA_VIDEO";
    private static final String P_AUDIO = "android.permission.READ_MEDIA_AUDIO";
    private static final Interpolator SOFT = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final Interpolator SPRING = Motion.POP;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static AttachSheet current;

    /** Відкрити шторку (повторний виклик, поки відкрита, — закриває її). */
    public static void toggle(Activity a, Host host) {
        if (current != null && current.a == a && !current.closing) { current.close(); return; }
        new AttachSheet(a, host).open();
    }

    public static boolean isOpen() { return current != null && !current.closing; }

    /** Після дозволу — перечитати галерею й аудіо. */
    public static void reload() {
        if (current == null) return;
        current.load();
        current.loadAudio();
    }

    public static void dismiss() { if (current != null) current.close(); }

    private final Activity a;
    private final Host host;
    private final float d;
    private final int accent;
    private final Handler main = new Handler(Looper.getMainLooper());
    // фото та відео
    private final List<Long> ids = new ArrayList<>();
    private final Set<Long> videos = new HashSet<>();
    private final Map<Long, Long> durs = new HashMap<>();
    private final List<Long> picked = new ArrayList<>();
    // аудіо
    private final List<Aud> auds = new ArrayList<>();
    private final List<Long> pickedAud = new ArrayList<>();

    private FrameLayout root, sheet, viewer;
    private View dim, sendBar, tabsRow, tabInd, banner, emptyBox, filesPane;
    private LinearLayout[] tabViews;
    private TextView title, subtitle, sendText, emptyText, emptyBtn, emptyAlt, bannerText, bannerBtn;
    private LinearLayout dock;
    private EditText captionField;
    private View captionBox;
    private float imeShift;
    private RecyclerView grid, audioList;
    private Grid adapter;
    private AudList audAdapter;
    private OnBackPressedCallback back;
    private boolean closing, mediaLoaded, audLoaded;
    private int tab = TAB_MEDIA;
    private int H, peekY, bottomInset;
    private int loadGen, audGen;
    private ValueAnimator indAnim;
    private boolean navContrast;

    private static final class Aud {
        long id, dur;
        String title, artist;
    }

    private AttachSheet(Activity a, Host host) {
        this.a = a;
        this.host = host;
        this.d = a.getResources().getDisplayMetrics().density;
        this.accent = LuTheme.accent(a);
    }

    private int dp(float v) { return Math.round(v * d); }

    private static GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }

    private static int tint(int color, int alpha) { return (color & 0x00FFFFFF) | (alpha << 24); }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(LuFont.bold());
        return t;
    }

    // Побудова

    @SuppressLint("ClickableViewAccessibility")
    private void open() {
        current = this;
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        H = decor.getHeight() > 0 ? decor.getHeight() : a.getResources().getDisplayMetrics().heightPixels;
        WindowInsetsCompat wi = ViewCompat.getRootWindowInsets(decor);
        Insets bars = wi != null ? wi.getInsets(WindowInsetsCompat.Type.systemBars()) : Insets.NONE;
        bottomInset = bars.bottom;
        int top = Math.max(bars.top, dp(24)) + dp(8);
        int sheetH = H - top;
        peekY = Math.round(sheetH - H * 0.62f); // спершу — ~62% екрана

        root = new FrameLayout(a);
        root.setTag(FloatingPlayer.OVERLAY_TAG);
        dim = new View(a);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        dim.setOnClickListener(v -> close());
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        Glass.backdrop(dim, 0.42f); // під шторкою — розмитий екран

        sheet = new DragSheet();
        GradientDrawable sbg = new GradientDrawable();
        float r = dp(30);
        sbg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sbg.setColor(a.getColor(R.color.lu_bg_solid));
        sheet.setBackground(Glass.frost(a, sbg));
        sheet.setElevation(dp(24));
        sheet.setClipToOutline(true);
        sheet.setClickable(true);
        root.addView(sheet, new FrameLayout.LayoutParams(-1, sheetH, Gravity.BOTTOM));

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        sheet.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // ручка
        View handle = new View(a);
        handle.setBackground(round(a.getColor(R.color.lu_text_hint), dp(3)));
        handle.setAlpha(0.5f);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(dp(40), dp(5));
        hl.gravity = Gravity.CENTER_HORIZONTAL;
        hl.topMargin = dp(10);
        col.addView(handle, hl);

        // шапка: назва вкладки, підпис, капсула, камера
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(20), dp(10), dp(14), dp(12));
        LinearLayout titles = new LinearLayout(a);
        titles.setOrientation(LinearLayout.VERTICAL);
        title = text(L.t("Фото та відео"), 21, a.getColor(R.color.lu_text_primary), true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(title);
        subtitle = text(L.t("Завантажуємо…"), 13, a.getColor(R.color.lu_text_secondary), false);
        subtitle.setSingleLine(true);
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(subtitle);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        if (host.canCapsule()) {
            TextView cap = text("💌", 18, a.getColor(R.color.lu_text_primary), false);
            cap.setGravity(Gravity.CENTER);
            cap.setBackground(round(tint(accent, 0x1F), dp(22)));
            cap.setContentDescription(L.t("Капсула часу"));
            cap.setOnClickListener(v -> { press(v); host.openCapsule(); });
            LinearLayout.LayoutParams capl = new LinearLayout.LayoutParams(dp(44), dp(44));
            capl.setMarginEnd(dp(8));
            head.addView(cap, capl);
        }
        final boolean poll = host.canPoll(); // разом з опитуванням камера — лише значком, щоб назва вміщалась
        if (poll) {
            TextView pl = text("📊", 18, a.getColor(R.color.lu_text_primary), false);
            pl.setGravity(Gravity.CENTER);
            pl.setBackground(round(tint(accent, 0x1F), dp(22)));
            pl.setContentDescription(L.t("Опитування"));
            pl.setOnClickListener(v -> { press(v); host.openPoll(); });
            LinearLayout.LayoutParams pll = new LinearLayout.LayoutParams(dp(44), dp(44));
            pll.setMarginEnd(dp(8));
            head.addView(pl, pll);
        }
        LinearLayout cam = new LinearLayout(a);
        cam.setGravity(Gravity.CENTER_VERTICAL);
        cam.setContentDescription(L.t("Камера"));
        cam.setPadding(dp(poll ? 11 : 14), 0, dp(poll ? 11 : 18), 0);
        cam.setBackground(round(tint(accent, 0x1F), dp(22)));
        ImageView ci = new ImageView(a);
        ci.setImageResource(R.drawable.lu_ic_camera);
        ci.setColorFilter(accent);
        cam.addView(ci, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView ct = text(L.t("Камера"), 14.5f, accent, true);
        ct.setPadding(dp(8), 0, 0, 0);
        if (!poll) cam.addView(ct);
        cam.setOnClickListener(v -> { press(v); host.openCamera(); });
        head.addView(cam, new LinearLayout.LayoutParams(-2, dp(44)));
        col.addView(head);

        // банер "доступ лише до вибраних" (Android 14+) або "дозвольте й відео"
        LinearLayout bn = new LinearLayout(a);
        bn.setGravity(Gravity.CENTER_VERTICAL);
        bn.setPadding(dp(14), dp(10), dp(10), dp(10));
        bn.setBackground(round(tint(accent, 0x14), dp(16)));
        bannerText = text(L.t("Ви дали доступ лише до частини фото"), 13.5f, a.getColor(R.color.lu_text_primary), false);
        bn.addView(bannerText, new LinearLayout.LayoutParams(0, -2, 1f));
        bannerBtn = text(L.t("Обрати ще"), 13.5f, accent, true);
        bannerBtn.setPadding(dp(10), dp(4), dp(6), dp(4));
        bannerBtn.setOnClickListener(v -> host.requestGalleryAccess());
        bn.addView(bannerBtn);
        LinearLayout.LayoutParams bnl = new LinearLayout.LayoutParams(-1, -2);
        bnl.setMargins(dp(14), 0, dp(14), dp(10));
        bn.setVisibility(View.GONE);
        banner = bn;
        col.addView(bn, bnl);

        FrameLayout body = new FrameLayout(a);
        col.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        int listBottom = bottomInset + dp(104); // під закріплений низ

        RecyclerView.OnScrollListener expand = new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                if (dy > dp(4) && sheet.getTranslationY() > 1) settle(0); // гортаємо — шторка розгортається на весь екран
            }
        };

        grid = new RecyclerView(a);
        grid.setLayoutManager(new GridLayoutManager(a, 3));
        grid.setHasFixedSize(true);
        grid.setItemViewCacheSize(24);
        grid.setItemAnimator(null);
        grid.setClipToPadding(false);
        grid.setPadding(dp(2), 0, dp(2), listBottom);
        grid.setOverScrollMode(View.OVER_SCROLL_NEVER);
        grid.setTag("lu_hard_edge"); // без «мʼяких країв» SoftEdges: тут під нижнім відступом вони давали смугу
        grid.setVerticalFadingEdgeEnabled(false);
        grid.setFadingEdgeLength(0);
        grid.addItemDecoration(new RecyclerView.ItemDecoration() {
            @Override public void getItemOffsets(@NonNull Rect out, @NonNull View v, @NonNull RecyclerView p, @NonNull RecyclerView.State s) {
                out.set(dp(1.5f), dp(1.5f), dp(1.5f), dp(1.5f));
            }
        });
        adapter = new Grid();
        grid.setAdapter(adapter);
        grid.addOnScrollListener(expand);
        body.addView(grid, new FrameLayout.LayoutParams(-1, -1));

        // файли — системний вибір
        filesPane = buildFilesPane();
        filesPane.setVisibility(View.GONE);
        body.addView(filesPane, new FrameLayout.LayoutParams(-1, -1));

        // аудіо — список
        audioList = new RecyclerView(a);
        audioList.setLayoutManager(new LinearLayoutManager(a));
        audioList.setHasFixedSize(true);
        audioList.setItemAnimator(null);
        audioList.setClipToPadding(false);
        audioList.setPadding(0, 0, 0, listBottom);
        audioList.setOverScrollMode(View.OVER_SCROLL_NEVER);
        audioList.setTag("lu_hard_edge");
        audioList.setVerticalFadingEdgeEnabled(false);
        audioList.setFadingEdgeLength(0);
        audAdapter = new AudList();
        audioList.setAdapter(audAdapter);
        audioList.addOnScrollListener(expand);
        audioList.setVisibility(View.GONE);
        body.addView(audioList, new FrameLayout.LayoutParams(-1, -1));

        // порожньо / немає доступу
        LinearLayout eb = new LinearLayout(a);
        eb.setOrientation(LinearLayout.VERTICAL);
        eb.setGravity(Gravity.CENTER_HORIZONTAL);
        eb.setPadding(dp(32), dp(48), dp(32), 0);
        emptyText = text("", 15, a.getColor(R.color.lu_text_secondary), false);
        emptyText.setGravity(Gravity.CENTER);
        eb.addView(emptyText);
        emptyBtn = text(L.t("Дозволити доступ"), 15, Color.WHITE, true);
        emptyBtn.setGravity(Gravity.CENTER);
        emptyBtn.setPadding(dp(24), dp(12), dp(24), dp(12));
        emptyBtn.setBackground(round(accent, dp(24)));
        emptyBtn.setOnClickListener(v -> {
            press(v);
            if (tab == TAB_AUDIO) host.requestAudioAccess();
            else host.requestGalleryAccess();
        });
        LinearLayout.LayoutParams ebl = new LinearLayout.LayoutParams(-2, -2);
        ebl.topMargin = dp(16);
        eb.addView(emptyBtn, ebl);
        emptyAlt = text(L.t("Обрати файл"), 15, accent, true);
        emptyAlt.setGravity(Gravity.CENTER);
        emptyAlt.setPadding(dp(24), dp(12), dp(24), dp(12));
        emptyAlt.setBackground(round(tint(accent, 0x1F), dp(24)));
        emptyAlt.setOnClickListener(v -> { press(v); host.pickFiles(new String[]{"audio/*"}, "AUDIO"); });
        LinearLayout.LayoutParams eal = new LinearLayout.LayoutParams(-2, -2);
        eal.topMargin = dp(10);
        eb.addView(emptyAlt, eal);
        eb.setVisibility(View.GONE);
        emptyBox = eb;
        body.addView(eb, new FrameLayout.LayoutParams(-1, -2));

        buildDock();

        decor.addView(root, new FrameLayout.LayoutParams(-1, -1));
        if (Build.VERSION.SDK_INT >= 29) {
            navContrast = a.getWindow().isNavigationBarContrastEnforced();
            a.getWindow().setNavigationBarContrastEnforced(false);
        }

        // поява
        sheet.setTranslationY(sheetH);
        syncDock();
        sheet.animate().translationY(peekY).setDuration(Motion.SLOW).setInterpolator(SOFT)
                .setUpdateListener(x -> syncDock()).start();
        dim.animate().alpha(0.42f).setDuration(Motion.SLOW).start();

        if (a instanceof ComponentActivity) {
            back = new OnBackPressedCallback(true) {
                @Override public void handleOnBackPressed() {
                    if (viewer != null) closeViewer();
                    else close();
                }
            };
            ((ComponentActivity) a).getOnBackPressedDispatcher().addCallback(back);
        }
        applyState();
        load();
        loadAudio();
    }

    /**
     * Закріплений низ: м'який перехід від сітки до суцільної панелі (жодної різкої смуги),
     * на панелі — вкладки категорій; коли щось вибрано — замість них «✕» і «Надіслати N».
     */
    private void buildDock() {
        LinearLayout dk = new LinearLayout(a);
        dk.setOrientation(LinearLayout.VERTICAL);
        dk.setClipChildren(false);
        dk.setClipToPadding(false);
        FrameLayout pn = new FrameLayout(a);
        pn.setClipChildren(false);
        pn.setClipToPadding(false);
        pn.setPadding(dp(14), dp(16), dp(14), bottomInset + dp(12)); // торкання між пігулками йдуть у сітку
        int card = a.getColor(R.color.lu_card);
        int edge = a.getColor(R.color.lu_card_edge);

        // підпис до фото/відео — з'являється, коли щось вибрано
        EditText cf = new EditText(a);
        cf.setHint(L.t("Додати підпис…"));
        cf.setTextSize(15.5f);
        cf.setTextColor(a.getColor(R.color.lu_text_primary));
        cf.setHintTextColor(a.getColor(R.color.lu_text_hint));
        cf.setTypeface(LuFont.semibold());
        cf.setBackground(null);
        cf.setMaxLines(4);
        cf.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        cf.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1000)});
        cf.setPadding(dp(18), dp(12), dp(18), dp(12));
        FrameLayout cbx = new FrameLayout(a);
        GradientDrawable cbg = round(card, dp(24));
        cbg.setStroke(Math.max(1, dp(1)), edge);
        cbx.setBackground(cbg);
        cbx.setElevation(dp(8));
        cbx.addView(cf, new FrameLayout.LayoutParams(-1, -2));
        cbx.setVisibility(View.GONE);
        LinearLayout.LayoutParams cbl = new LinearLayout.LayoutParams(-1, -2);
        cbl.setMargins(dp(14), dp(10), dp(14), 0);
        dk.addView(cbx, cbl);
        captionField = cf;
        captionBox = cbx;
        dk.addView(pn, new LinearLayout.LayoutParams(-1, -2));

        // вкладки з ковзним індикатором-«пігулкою»
        FrameLayout tw = new FrameLayout(a);
        GradientDrawable twb = round(card, dp(28));
        twb.setStroke(Math.max(1, dp(1)), edge);
        tw.setBackground(twb);
        tw.setElevation(dp(8));
        tw.setClickable(true);
        tw.setPadding(dp(4), 0, dp(4), 0);
        View ind = new View(a);
        ind.setBackground(round(tint(accent, 0x24), dp(24)));
        tw.addView(ind, new FrameLayout.LayoutParams(1, dp(48), Gravity.CENTER_VERTICAL | Gravity.START));
        tabInd = ind;
        LinearLayout tb = new LinearLayout(a);
        tb.setGravity(Gravity.CENTER_VERTICAL);
        String[] names = {L.t("Фото та відео"), L.t("Файли"), L.t("Аудіо")};
        int[] icons = {R.drawable.lu_ic_gallery, R.drawable.lu_ic_file, R.drawable.lu_ic_music};
        float[] weights = {1.45f, 1f, 1f};
        tabViews = new LinearLayout[3];
        for (int i = 0; i < 3; i++) {
            LinearLayout t = new LinearLayout(a);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(6), 0, dp(6), 0);
            ImageView ic = new ImageView(a);
            ic.setImageResource(icons[i]);
            t.addView(ic, new LinearLayout.LayoutParams(dp(19), dp(19)));
            TextView tl = text(names[i], 13.5f, a.getColor(R.color.lu_text_secondary), true);
            tl.setSingleLine(true);
            tl.setEllipsize(TextUtils.TruncateAt.END);
            tl.setPadding(dp(7), 0, 0, 0);
            t.addView(tl, new LinearLayout.LayoutParams(-2, -2));
            final int k = i;
            t.setOnClickListener(v -> { press(v); selectTab(k); });
            tb.addView(t, new LinearLayout.LayoutParams(0, dp(48), weights[i]));
            tabViews[i] = t;
        }
        tw.addView(tb, new FrameLayout.LayoutParams(-1, -1));
        pn.addView(tw, new FrameLayout.LayoutParams(-1, dp(56)));
        tabsRow = tw;
        paintTabs(false);

        // «✕» + «Надіслати N» (без тіні — на матовому тлі вона давала світлий ореол)
        LinearLayout sw = new LinearLayout(a);
        sw.setGravity(Gravity.CENTER_VERTICAL);
        ImageView clr = new ImageView(a);
        clr.setImageResource(R.drawable.lu_ic_close);
        clr.setColorFilter(a.getColor(R.color.lu_text_primary));
        clr.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        clr.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable cb = round(card, dp(28));
        cb.setStroke(Math.max(1, dp(1)), edge);
        clr.setBackground(cb);
        clr.setElevation(dp(8));
        clr.setContentDescription(L.t("Скасувати вибір"));
        clr.setOnClickListener(v -> { press(v); clearPicked(); });
        sw.addView(clr, new LinearLayout.LayoutParams(dp(56), dp(56)));
        LinearLayout sb = new LinearLayout(a);
        sb.setGravity(Gravity.CENTER);
        sb.setBackground(round(accent, dp(28)));
        sb.setElevation(dp(8));
        ImageView si = new ImageView(a);
        si.setImageResource(R.drawable.lu_ic_send);
        si.setColorFilter(Color.WHITE);
        sb.addView(si, new LinearLayout.LayoutParams(dp(22), dp(22)));
        sendText = text("", 16, Color.WHITE, true);
        sendText.setPadding(dp(10), 0, 0, 0);
        sb.addView(sendText);
        sb.setOnClickListener(v -> { press(v); send(); });
        LinearLayout.LayoutParams sbl = new LinearLayout.LayoutParams(0, dp(56), 1f);
        sbl.setMarginStart(dp(10));
        sw.addView(sb, sbl);
        sw.setClipChildren(false);
        sw.setClipToPadding(false);
        sw.setVisibility(View.GONE);
        pn.addView(sw, new FrameLayout.LayoutParams(-1, dp(56)));
        sendBar = sw;

        dk.setElevation(dp(30));
        dk.setOutlineProvider(null); // без тіні від прозорого градієнта
        root.addView(dk, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        dock = dk;

        // клавіатура для підпису — низ піднімається разом з нею
        ViewCompat.setOnApplyWindowInsetsListener(dk, (v, ins) -> {
            setIme(ins.getInsets(WindowInsetsCompat.Type.ime()).bottom);
            return ins;
        });
        ViewCompat.setWindowInsetsAnimationCallback(dk, new WindowInsetsAnimationCompat.Callback(
                WindowInsetsAnimationCompat.Callback.DISPATCH_MODE_STOP) {
            @NonNull @Override
            public WindowInsetsCompat onProgress(@NonNull WindowInsetsCompat ins,
                                                 @NonNull List<WindowInsetsAnimationCompat> running) {
                setIme(ins.getInsets(WindowInsetsCompat.Type.ime()).bottom);
                return ins;
            }
        });
    }

    private void setIme(int ime) {
        imeShift = Math.max(0, ime - bottomInset);
        syncDock();
    }

    /** Підпис видно лише у «Фото та відео», коли щось вибрано. */
    private void showCaption(boolean show) {
        if (captionBox == null) return;
        boolean now = captionBox.getVisibility() == View.VISIBLE;
        if (show == now) return;
        captionBox.animate().cancel();
        if (show) {
            captionBox.setVisibility(View.VISIBLE);
            captionBox.setAlpha(0f);
            captionBox.setTranslationY(dp(14));
            captionBox.animate().alpha(1f).translationY(0f).setDuration(Motion.SLOW).setInterpolator(SPRING).start();
        } else {
            if (captionField.hasFocus()) {
                InputMethodManager imm = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(captionField.getWindowToken(), 0);
                captionField.clearFocus();
            }
            captionBox.animate().alpha(0f).translationY(dp(14)).setDuration(Motion.FAST).setInterpolator(EASE)
                    .withEndAction(() -> captionBox.setVisibility(View.GONE)).start();
        }
    }

    private View buildFilesPane() {
        LinearLayout p = new LinearLayout(a);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(14), dp(4), dp(14), 0);
        p.addView(fileCard(R.drawable.lu_ic_file, L.t("Файл з телефона"), L.t("Документи, архіви, будь-що до 20 МБ"),
                () -> host.pickFiles(new String[]{"*/*"}, "FILE")));
        p.addView(fileCard(R.drawable.lu_ic_gallery, L.t("Фото чи відео без стиснення"), L.t("Оригінал прийде файлом"),
                () -> host.pickFiles(new String[]{"image/*", "video/*"}, "FILE")));
        p.addView(fileCard(R.drawable.lu_ic_music, L.t("Аудіофайл"), L.t("Музика чи запис із плеєром у чаті"),
                () -> host.pickFiles(new String[]{"audio/*"}, "AUDIO")));
        return p;
    }

    private View fileCard(int icon, String head, String sub, Runnable go) {
        LinearLayout c = new LinearLayout(a);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(14), dp(14), dp(12), dp(14));
        GradientDrawable g = round(a.getColor(R.color.lu_card), dp(22));
        g.setStroke(Math.max(1, dp(1)), a.getColor(R.color.lu_card_edge));
        c.setBackground(g);
        ImageView ic = new ImageView(a);
        ic.setImageResource(icon);
        ic.setColorFilter(accent);
        ic.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        ic.setPadding(dp(12), dp(12), dp(12), dp(12));
        ic.setBackground(round(tint(accent, 0x1F), dp(23)));
        c.addView(ic, new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(dp(14), 0, dp(8), 0);
        tx.addView(text(head, 15.5f, a.getColor(R.color.lu_text_primary), true));
        TextView s = text(sub, 13, a.getColor(R.color.lu_text_secondary), false);
        s.setPadding(0, dp(2), 0, 0);
        tx.addView(s);
        c.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView ch = new ImageView(a);
        ch.setImageResource(R.drawable.lu_ic_chevron);
        ch.setColorFilter(a.getColor(R.color.lu_text_hint));
        c.addView(ch, new LinearLayout.LayoutParams(dp(20), dp(20)));
        c.setOnClickListener(v -> { press(v); v.postDelayed(go, 90); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        c.setLayoutParams(lp);
        return c;
    }

    private void press(View v) {
        v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(80)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(SPRING).start()).start();
    }

    /** Низ іде за шторкою лише тоді, коли її тягнуть нижче початкового положення. */
    private void syncDock() {
        if (dock == null || closing) return;
        dock.setTranslationY(Math.max(0f, sheet.getTranslationY() - peekY) - imeShift);
    }

    // Вкладки

    private void selectTab(int k) {
        if (k == tab || closing) return;
        tab = k;
        paintTabs(true);
        applyState();
        View in = emptyBox.getVisibility() == View.VISIBLE ? emptyBox
                : k == TAB_MEDIA ? grid : k == TAB_FILES ? filesPane : audioList;
        in.setAlpha(0f);
        in.setTranslationY(dp(14));
        in.animate().alpha(1f).translationY(0f).setDuration(Motion.SLOW).setInterpolator(SOFT).start();
        title.setAlpha(0.4f);
        title.animate().alpha(1f).setDuration(Motion.NORMAL).start();
        updateSend();
    }

    private void paintTabs(boolean animate) {
        for (int i = 0; i < tabViews.length; i++) {
            int c = i == tab ? accent : a.getColor(R.color.lu_text_secondary);
            ((ImageView) tabViews[i].getChildAt(0)).setColorFilter(c);
            ((TextView) tabViews[i].getChildAt(1)).setTextColor(c);
        }
        View t = tabViews[tab];
        if (t.getWidth() == 0) { t.post(() -> { if (t.getWidth() > 0) paintTabs(false); }); return; }
        final int l = t.getLeft(), w = t.getWidth();
        if (indAnim != null) indAnim.cancel();
        if (!animate) { setInd(l, w); return; }
        final int l0 = Math.round(tabInd.getTranslationX()), w0 = tabInd.getLayoutParams().width;
        indAnim = ValueAnimator.ofFloat(0f, 1f);
        indAnim.setDuration(Motion.SLOW);
        indAnim.setInterpolator(SOFT);
        indAnim.addUpdateListener(an -> {
            float f = (float) an.getAnimatedValue();
            setInd(Math.round(l0 + (l - l0) * f), Math.round(w0 + (w - w0) * f));
        });
        indAnim.start();
    }

    private void setInd(int l, int w) {
        tabInd.setTranslationX(l);
        ViewGroup.LayoutParams p = tabInd.getLayoutParams();
        if (p.width != w) {
            p.width = w;
            tabInd.setLayoutParams(p);
        }
    }

    /** Шапка, банер, порожній стан і що видно — за поточною вкладкою. */
    private void applyState() {
        if (closing || grid == null) return;
        String[] heads = {L.t("Фото та відео"), L.t("Файли"), L.t("Аудіо")};
        title.setText(heads[tab]);
        emptyAlt.setVisibility(View.GONE);
        emptyBtn.setVisibility(View.GONE);
        banner.setVisibility(View.GONE);
        boolean showEmpty = false;
        if (tab == TAB_MEDIA) {
            boolean full = hasFull(), partial = !full && hasPartial();
            boolean noVideo = full && Build.VERSION.SDK_INT >= 33 && !granted(P_VIDEO);
            if (partial || noVideo) {
                bannerText.setText(partial ? L.t("Ви дали доступ лише до частини фото") : L.t("Дозвольте доступ і до відео"));
                bannerBtn.setText(partial ? L.t("Обрати ще") : L.t("Дозволити"));
                banner.setVisibility(View.VISIBLE);
            }
            if (!full && !partial) {
                subtitle.setText(L.t("Немає доступу до фото"));
                emptyText.setText(L.t("Дозвольте LinkUp бачити ваші фото й відео, щоб надсилати їх у чат"));
                emptyBtn.setVisibility(View.VISIBLE);
                showEmpty = true;
            } else if (!mediaLoaded) {
                subtitle.setText(L.t("Завантажуємо…"));
            } else {
                int nv = videos.size(), np = ids.size() - nv;
                String s = np + " " + L.t("фото");
                if (nv > 0) s += " · " + nv + " " + L.t("відео");
                subtitle.setText(ids.isEmpty() ? L.t("Немає фото й відео") : s);
                emptyText.setText(L.t("У галереї поки немає фото й відео"));
                showEmpty = ids.isEmpty();
            }
        } else if (tab == TAB_FILES) {
            subtitle.setText(L.t("Будь-які файли до 20 МБ"));
        } else {
            if (!hasAudio()) {
                subtitle.setText(L.t("Немає доступу до аудіо"));
                emptyText.setText(L.t("Дозвольте доступ до аудіо або оберіть файл вручну"));
                emptyBtn.setVisibility(View.VISIBLE);
                emptyAlt.setVisibility(View.VISIBLE);
                showEmpty = true;
            } else if (!audLoaded) {
                subtitle.setText(L.t("Завантажуємо…"));
            } else {
                subtitle.setText(auds.isEmpty() ? L.t("Аудіо не знайдено") : auds.size() + " " + L.t("треків"));
                emptyText.setText(L.t("На телефоні немає аудіо"));
                emptyAlt.setVisibility(View.VISIBLE);
                showEmpty = auds.isEmpty();
            }
        }
        grid.setVisibility(tab == TAB_MEDIA ? View.VISIBLE : View.GONE);
        filesPane.setVisibility(tab == TAB_FILES ? View.VISIBLE : View.GONE);
        audioList.setVisibility(tab == TAB_AUDIO && !showEmpty ? View.VISIBLE : View.GONE);
        emptyBox.setVisibility(showEmpty ? View.VISIBLE : View.GONE);
    }

    // Галерея: фото та відео

    private boolean granted(String p) {
        return ContextCompat.checkSelfPermission(a, p) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasFull() {
        return granted(Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_EXTERNAL_STORAGE);
    }

    private boolean hasPartial() {
        return Build.VERSION.SDK_INT >= 34 && granted("android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
    }

    private boolean hasAudio() {
        return granted(Build.VERSION.SDK_INT >= 33 ? P_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE);
    }

    private void load() {
        if (!hasFull() && !hasPartial()) {
            ids.clear();
            videos.clear();
            picked.clear();
            adapter.notifyDataSetChanged();
            mediaLoaded = true;
            applyState();
            updateSend();
            return;
        }
        final int gen = ++loadGen;
        IO.execute(() -> {
            // лише id, тип і тривалість — миттєво навіть для десятків тисяч; мініатюри вантажаться при прокрутці
            List<Long> out = new ArrayList<>();
            Set<Long> vids = new HashSet<>();
            Map<Long, Long> dd = new HashMap<>();
            Uri coll = Build.VERSION.SDK_INT >= 29
                    ? MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
                    : MediaStore.Files.getContentUri("external");
            String typeCol = MediaStore.Files.FileColumns.MEDIA_TYPE;
            String[] proj = Build.VERSION.SDK_INT >= 29
                    ? new String[]{MediaStore.Files.FileColumns._ID, typeCol, MediaStore.MediaColumns.DURATION}
                    : new String[]{MediaStore.Files.FileColumns._ID, typeCol};
            String sel = typeCol + "=" + MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE + " OR " + typeCol + "=" + MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO;
            try (Cursor c = a.getContentResolver().query(coll, proj, sel, null, MediaStore.Files.FileColumns.DATE_ADDED + " DESC")) {
                if (c != null) {
                    int idc = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID);
                    int tc = c.getColumnIndexOrThrow(typeCol);
                    int dc = proj.length > 2 ? c.getColumnIndex(MediaStore.MediaColumns.DURATION) : -1;
                    while (c.moveToNext()) {
                        long id = c.getLong(idc);
                        out.add(id);
                        if (c.getInt(tc) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO) {
                            vids.add(id);
                            if (dc >= 0 && !c.isNull(dc)) dd.put(id, c.getLong(dc));
                        }
                    }
                }
            } catch (Exception ignored) { }
            main.post(() -> {
                if (gen != loadGen || closing) return;
                ids.clear();
                ids.addAll(out);
                videos.clear();
                videos.addAll(vids);
                durs.clear();
                durs.putAll(dd);
                picked.retainAll(out);
                adapter.notifyDataSetChanged();
                mediaLoaded = true;
                applyState();
                updateSend();
            });
        });
    }

    private Uri uri(long id) {
        return ContentUris.withAppendedId(videos.contains(id) ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
    }

    // Аудіо

    private void loadAudio() {
        if (!hasAudio()) {
            auds.clear();
            pickedAud.clear();
            audAdapter.notifyDataSetChanged();
            audLoaded = true;
            applyState();
            updateSend();
            return;
        }
        final int gen = ++audGen;
        IO.execute(() -> {
            List<Aud> out = new ArrayList<>();
            Uri coll = Build.VERSION.SDK_INT >= 29
                    ? MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                    : MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
            String[] proj = {MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DISPLAY_NAME};
            try (Cursor c = a.getContentResolver().query(coll, proj, null, null, MediaStore.Audio.Media.DATE_ADDED + " DESC")) {
                if (c != null) {
                    while (c.moveToNext()) {
                        Aud x = new Aud();
                        x.id = c.getLong(0);
                        x.title = c.getString(1);
                        if (x.title == null || x.title.trim().isEmpty()) x.title = c.getString(4);
                        x.artist = c.getString(2);
                        if (x.artist != null && (x.artist.trim().isEmpty() || "<unknown>".equals(x.artist))) x.artist = null;
                        x.dur = c.isNull(3) ? 0 : c.getLong(3);
                        out.add(x);
                    }
                }
            } catch (Exception ignored) { }
            main.post(() -> {
                if (gen != audGen || closing) return;
                auds.clear();
                auds.addAll(out);
                List<Long> keep = new ArrayList<>();
                for (Aud x : out) keep.add(x.id);
                pickedAud.retainAll(keep);
                audAdapter.notifyDataSetChanged();
                audLoaded = true;
                applyState();
                updateSend();
            });
        });
    }

    private void toggleAudio(long id, int pos) {
        int i = pickedAud.indexOf(id);
        if (i >= 0) {
            pickedAud.remove(i);
            for (int k = 0; k < auds.size(); k++) if (pickedAud.contains(auds.get(k).id)) audAdapter.notifyItemChanged(k, "n");
        } else {
            if (pickedAud.size() >= MAX) {
                Toast.makeText(a, L.t("Можна вибрати до 10"), Toast.LENGTH_SHORT).show();
                return;
            }
            pickedAud.add(id);
        }
        audAdapter.notifyItemChanged(pos, "n");
        updateSend();
    }

    // Мініатюри
    // Системні мініатюри (ContentResolver.loadThumbnail) рівно під розмір клітинки: швидко, чітко,
    // система сама їх кешує. Плюс свій кеш у пам'яті — повторна прокрутка миттєва.

    private static final LruCache<Long, Bitmap> THUMBS =
            new LruCache<Long, Bitmap>((int) Math.min(48L * 1024, Runtime.getRuntime().maxMemory() / 1024 / 8)) {
                @Override protected int sizeOf(Long key, Bitmap b) { return Math.max(1, b.getByteCount() / 1024); }
            };
    private static final ExecutorService DECODE = Executors.newFixedThreadPool(3);

    private void bindThumb(ImageView img, long id, int size) {
        img.setTag(R.id.lu_depth_radius, id);
        Bitmap b = THUMBS.get(id);
        if (b != null) { img.setImageBitmap(b); img.setAlpha(1f); return; }
        img.setImageDrawable(null);
        final int px = Math.max(160, size);
        final boolean video = videos.contains(id);
        final Uri u = uri(id);
        DECODE.execute(() -> {
            if (!Long.valueOf(id).equals(img.getTag(R.id.lu_depth_radius))) return; // клітинку вже перевикористали
            Bitmap bm = null;
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    bm = a.getContentResolver().loadThumbnail(u, new Size(px, px), null);
                } else if (video) {
                    //noinspection deprecation
                    bm = MediaStore.Video.Thumbnails.getThumbnail(a.getContentResolver(), id, MediaStore.Video.Thumbnails.MINI_KIND, null);
                } else {
                    //noinspection deprecation
                    bm = MediaStore.Images.Thumbnails.getThumbnail(a.getContentResolver(), id, MediaStore.Images.Thumbnails.MINI_KIND, null);
                }
            } catch (Throwable ignored) { }
            if (bm == null) return;
            THUMBS.put(id, bm);
            final Bitmap fb = bm;
            main.post(() -> {
                if (!Long.valueOf(id).equals(img.getTag(R.id.lu_depth_radius))) return;
                img.setImageBitmap(fb);
                img.setAlpha(0f);
                img.animate().alpha(1f).setDuration(120).start();
            });
        });
    }

    private void toggle(long id, int pos) {
        int i = picked.indexOf(id);
        if (i >= 0) {
            picked.remove(i);
            // номери решти зсуваються — оновлюємо лише вибрані клітинки
            for (long p : picked) { int k = ids.indexOf(p); if (k >= 0) adapter.notifyItemChanged(k, "n"); }
        } else {
            if (picked.size() >= MAX) {
                Toast.makeText(a, L.t("Можна вибрати до 10"), Toast.LENGTH_SHORT).show();
                return;
            }
            picked.add(id);
        }
        adapter.notifyItemChanged(pos, "n");
        updateSend();
    }

    private void clearPicked() {
        List<Long> was = new ArrayList<>(picked);
        picked.clear();
        for (long p : was) { int k = ids.indexOf(p); if (k >= 0) adapter.notifyItemChanged(k, "n"); }
        List<Long> wasA = new ArrayList<>(pickedAud);
        pickedAud.clear();
        for (int k = 0; k < auds.size(); k++) if (wasA.contains(auds.get(k).id)) audAdapter.notifyItemChanged(k, "n");
        updateSend();
    }

    private int pickedCount() { return tab == TAB_AUDIO ? pickedAud.size() : tab == TAB_MEDIA ? picked.size() : 0; }

    /** Є вибране — замість вкладок «✕» і «Надіслати N»; нема — вкладки повертаються. */
    private void updateSend() {
        if (sendBar == null) return;
        int n = pickedCount();
        showCaption(n > 0 && tab == TAB_MEDIA);
        if (n > 0) {
            sendText.setText(L.t("Надіслати") + " " + n);
            if (sendBar.getVisibility() != View.VISIBLE) {
                sendBar.animate().cancel();
                tabsRow.animate().cancel();
                sendBar.setVisibility(View.VISIBLE);
                sendBar.setAlpha(0f);
                sendBar.setTranslationY(dp(18));
                sendBar.setScaleX(0.96f);
                sendBar.setScaleY(0.96f);
                sendBar.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(Motion.SLOW).setInterpolator(SPRING).start();
                tabsRow.animate().alpha(0f).translationY(-dp(10)).setDuration(Motion.FAST).setInterpolator(EASE)
                        .withEndAction(() -> { if (pickedCount() > 0) tabsRow.setVisibility(View.INVISIBLE); }).start();
            } else {
                sendText.animate().cancel();
                sendText.setScaleX(1.12f);
                sendText.setScaleY(1.12f);
                sendText.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(SPRING).start();
            }
        } else if (sendBar.getVisibility() == View.VISIBLE) {
            sendBar.animate().cancel();
            tabsRow.animate().cancel();
            sendBar.animate().alpha(0f).translationY(dp(18)).setDuration(Motion.NORMAL).setInterpolator(EASE)
                    .withEndAction(() -> { if (pickedCount() == 0) sendBar.setVisibility(View.GONE); }).start();
            tabsRow.setVisibility(View.VISIBLE);
            tabsRow.setTranslationY(-dp(10));
            tabsRow.animate().alpha(1f).translationY(0f).setDuration(Motion.SLOW).setInterpolator(SOFT).start();
        }
    }

    private void send() {
        List<Pick> out = new ArrayList<>();
        String caption = null;
        if (tab == TAB_AUDIO) {
            for (long id : pickedAud) out.add(new Pick(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id), "AUDIO"));
        } else {
            for (long id : picked) {
                Pick p = new Pick(uri(id), videos.contains(id) ? "VIDEO" : "IMAGE");
                flightFrom(p, id);
                out.add(p);
            }
            String c = captionField != null ? captionField.getText().toString().trim() : "";
            caption = c.isEmpty() ? null : c;
        }
        if (out.isEmpty()) return;
        picked.clear();
        pickedAud.clear();
        if (captionField != null) {
            InputMethodManager imm = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(captionField.getWindowToken(), 0);
        }
        close();
        host.send(out, caption);
    }

    /** Звідки злетить мініатюра: клітинка в сітці (якщо видно), інакше — кнопка «Надіслати». */
    private void flightFrom(Pick p, long id) {
        Bitmap bm = THUMBS.get(id);
        RecyclerView.ViewHolder vh = grid != null ? grid.findViewHolderForItemId(id) : null;
        View src = null;
        if (vh instanceof Grid.H) {
            ImageView img = ((Grid.H) vh).img;
            Rect vis = new Rect();
            if (img.isShown() && img.getGlobalVisibleRect(vis) && vis.height() > img.getHeight() / 3) src = img;
            if (bm == null && img.getDrawable() instanceof BitmapDrawable)
                bm = ((BitmapDrawable) img.getDrawable()).getBitmap();
        }
        if (src == null) src = sendBar;
        if (src != null && src.getWidth() > 0) {
            int[] l = new int[2];
            src.getLocationInWindow(l);
            float w = src.getWidth() * src.getScaleX(), h = src.getHeight() * src.getScaleY();
            if (src == sendBar) { // з кнопки — маленький квадратик по центру
                float cx = l[0] + w / 2f, cy = l[1] + h / 2f, s = dp(44);
                p.from = new RectF(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2);
            } else p.from = new RectF(l[0], l[1], l[0] + w, l[1] + h);
        }
        p.thumb = bm;
    }

    // Сітка

    private final class Grid extends RecyclerView.Adapter<Grid.H> {
        int cell;

        Grid() { setHasStableIds(true); }

        @Override public long getItemId(int position) { return ids.get(position); }

        @Override public int getItemCount() { return ids.size(); }

        @NonNull
        @Override
        public H onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (cell == 0) {
                int w = parent.getWidth() > 0 ? parent.getWidth() : a.getResources().getDisplayMetrics().widthPixels;
                cell = (w - parent.getPaddingLeft() - parent.getPaddingRight()) / 3 - dp(3);
            }
            FrameLayout f = new FrameLayout(a);
            f.setLayoutParams(new RecyclerView.LayoutParams(-1, cell));
            ImageView img = new ImageView(a);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setBackgroundColor((a.getColor(R.color.lu_text_hint) & 0x00FFFFFF) | 0x22000000);
            f.addView(img, new FrameLayout.LayoutParams(-1, -1));
            View shade = new View(a);
            shade.setBackgroundColor(tint(accent, 0x33));
            shade.setVisibility(View.GONE);
            f.addView(shade, new FrameLayout.LayoutParams(-1, -1));
            // відео: ▶ і тривалість у кутку
            TextView dur = new TextView(a);
            dur.setTextSize(11.5f);
            dur.setTypeface(LuFont.bold());
            dur.setTextColor(Color.WHITE);
            dur.setGravity(Gravity.CENTER_VERTICAL);
            dur.setPadding(dp(6), dp(2), dp(7), dp(2));
            dur.setBackground(round(0x80000000, dp(10)));
            Drawable pl = a.getDrawable(R.drawable.lu_ic_play);
            if (pl != null) {
                pl = pl.mutate();
                pl.setBounds(0, 0, dp(10), dp(10));
                dur.setCompoundDrawablesRelative(pl, null, null, null);
                dur.setCompoundDrawablePadding(dp(3));
            }
            dur.setVisibility(View.GONE);
            FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
            dl.setMargins(dp(6), 0, 0, dp(6));
            f.addView(dur, dl);
            TextView badge = new TextView(a);
            badge.setGravity(Gravity.CENTER);
            badge.setTextSize(12.5f);
            badge.setTypeface(LuFont.bold());
            badge.setTextColor(Color.WHITE);
            FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.TOP | Gravity.END);
            bl.setMargins(0, dp(6), dp(6), 0);
            f.addView(badge, bl);
            // зона дотику для вибору — більша за сам кружечок
            View hit = new View(a);
            f.addView(hit, new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.END));
            return new H(f, img, shade, badge, hit, dur);
        }

        @Override
        public void onBindViewHolder(@NonNull H h, int position, @NonNull List<Object> payloads) {
            if (!payloads.isEmpty()) { bindPick(h, ids.get(position), true); return; }
            super.onBindViewHolder(h, position, payloads);
        }

        @Override
        public void onBindViewHolder(@NonNull H h, int position) {
            long id = ids.get(position);
            bindThumb(h.img, id, cell);
            bindPick(h, id, false);
            if (videos.contains(id)) {
                Long ms = durs.get(id);
                h.dur.setText(ms != null && ms > 0 ? MediaInfo.formatDuration(ms) : "");
                h.dur.setVisibility(View.VISIBLE);
            } else h.dur.setVisibility(View.GONE);
            View.OnClickListener tap = v -> {
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) toggle(ids.get(p), p);
            };
            h.hit.setOnClickListener(tap);
            h.itemView.setOnClickListener(tap);
            h.itemView.setOnLongClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) openViewer(ids.get(p), h.img);
                return true;
            });
        }

        void bindPick(H h, long id, boolean animate) {
            int i = picked.indexOf(id);
            boolean on = i >= 0;
            h.badge.setText(on ? String.valueOf(i + 1) : "");
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(on ? accent : 0x33000000);
            g.setStroke(dp(2), Color.WHITE);
            h.badge.setBackground(g);
            h.shade.setVisibility(on ? View.VISIBLE : View.GONE);
            float s = on ? 0.88f : 1f;
            if (animate) {
                h.img.animate().scaleX(s).scaleY(s).setDuration(Motion.NORMAL).setInterpolator(SPRING).start();
                h.badge.setScaleX(0.6f);
                h.badge.setScaleY(0.6f);
                h.badge.animate().scaleX(1f).scaleY(1f).setDuration(Motion.SLOW).setInterpolator(SPRING).start();
            } else {
                h.img.setScaleX(s);
                h.img.setScaleY(s);
            }
        }

        final class H extends RecyclerView.ViewHolder {
            final ImageView img;
            final View shade, hit;
            final TextView badge, dur;

            H(View v, ImageView img, View shade, TextView badge, View hit, TextView dur) {
                super(v);
                this.img = img;
                this.shade = shade;
                this.badge = badge;
                this.hit = hit;
                this.dur = dur;
            }
        }
    }

    // Список аудіо

    private final class AudList extends RecyclerView.Adapter<AudList.H> {

        AudList() { setHasStableIds(true); }

        @Override public long getItemId(int position) { return auds.get(position).id; }

        @Override public int getItemCount() { return auds.size(); }

        @NonNull
        @Override
        public H onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(18), dp(9), dp(18), dp(9));
            row.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            FrameLayout disc = new FrameLayout(a);
            ImageView ic = new ImageView(a);
            ic.setImageResource(R.drawable.lu_ic_music);
            ic.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            ic.setPadding(dp(12), dp(12), dp(12), dp(12));
            disc.addView(ic, new FrameLayout.LayoutParams(-1, -1));
            TextView num = text("", 15, Color.WHITE, true);
            num.setGravity(Gravity.CENTER);
            disc.addView(num, new FrameLayout.LayoutParams(-1, -1));
            row.addView(disc, new LinearLayout.LayoutParams(dp(46), dp(46)));
            LinearLayout tx = new LinearLayout(a);
            tx.setOrientation(LinearLayout.VERTICAL);
            tx.setPadding(dp(14), 0, 0, 0);
            TextView t1 = text("", 15, a.getColor(R.color.lu_text_primary), true);
            t1.setSingleLine(true);
            t1.setEllipsize(TextUtils.TruncateAt.END);
            tx.addView(t1);
            TextView t2 = text("", 13, a.getColor(R.color.lu_text_secondary), false);
            t2.setSingleLine(true);
            t2.setEllipsize(TextUtils.TruncateAt.END);
            t2.setPadding(0, dp(2), 0, 0);
            tx.addView(t2);
            row.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
            return new H(row, disc, ic, num, t1, t2);
        }

        @Override
        public void onBindViewHolder(@NonNull H h, int position, @NonNull List<Object> payloads) {
            if (!payloads.isEmpty()) { bindPick(h, auds.get(position).id, true); return; }
            super.onBindViewHolder(h, position, payloads);
        }

        @Override
        public void onBindViewHolder(@NonNull H h, int position) {
            Aud x = auds.get(position);
            h.t1.setText(x.title != null ? x.title : L.t("Аудіо"));
            String who = x.artist != null ? x.artist : L.t("Невідомий виконавець");
            h.t2.setText(x.dur > 0 ? who + " · " + MediaInfo.formatDuration(x.dur) : who);
            bindPick(h, x.id, false);
            h.itemView.setOnClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) toggleAudio(auds.get(p).id, p);
            });
        }

        void bindPick(H h, long id, boolean animate) {
            int i = pickedAud.indexOf(id);
            boolean on = i >= 0;
            h.disc.setBackground(round(on ? accent : tint(accent, 0x1F), dp(23)));
            h.ic.setColorFilter(accent);
            h.ic.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
            h.num.setText(on ? String.valueOf(i + 1) : "");
            h.itemView.setBackgroundColor(on ? tint(accent, 0x10) : Color.TRANSPARENT);
            if (animate) {
                h.disc.setScaleX(0.8f);
                h.disc.setScaleY(0.8f);
                h.disc.animate().scaleX(1f).scaleY(1f).setDuration(Motion.SLOW).setInterpolator(SPRING).start();
            }
        }

        final class H extends RecyclerView.ViewHolder {
            final FrameLayout disc;
            final ImageView ic;
            final TextView num, t1, t2;

            H(View v, FrameLayout disc, ImageView ic, TextView num, TextView t1, TextView t2) {
                super(v);
                this.disc = disc;
                this.ic = ic;
                this.num = num;
                this.t1 = t1;
                this.t2 = t2;
            }
        }
    }

    // Перегляд (довге натискання)

    private void openViewer(long id, View src) {
        if (viewer != null) return;
        FrameLayout v = new FrameLayout(a);
        v.setBackgroundColor(0xF2000000);
        v.setAlpha(0f);
        v.setClickable(true);
        ImageView img = new ImageView(a);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(-1, -1);
        il.setMargins(0, dp(60), 0, dp(120) + bottomInset);
        v.addView(img, il);
        Glide.with(img).load(uri(id)).override(1600).fitCenter().into(img);
        if (videos.contains(id)) {
            ImageView play = new ImageView(a);
            play.setImageResource(R.drawable.lu_ic_play);
            play.setColorFilter(Color.WHITE);
            play.setPadding(dp(22), dp(20), dp(18), dp(20));
            play.setBackground(round(0x66000000, dp(36)));
            FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(dp(72), dp(72), Gravity.CENTER);
            pp.bottomMargin = dp(60) + bottomInset / 2;
            v.addView(play, pp);
        }
        TextView pick = text("", 16, Color.WHITE, true);
        pick.setGravity(Gravity.CENTER);
        pick.setPadding(dp(26), 0, dp(26), 0);
        Runnable sync = () -> {
            boolean on = picked.contains(id);
            pick.setText(on ? L.t("Вибрано") + " ✓" : L.t("Вибрати"));
            pick.setBackground(round(on ? accent : 0x40FFFFFF, dp(26)));
        };
        sync.run();
        pick.setOnClickListener(x -> {
            int p = ids.indexOf(id);
            if (p >= 0) toggle(id, p);
            sync.run();
            press(pick);
        });
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-2, dp(52), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        pl.bottomMargin = bottomInset + dp(40);
        v.addView(pick, pl);
        v.setOnClickListener(x -> closeViewer());
        v.setElevation(dp(40));
        v.setOutlineProvider(null);
        root.addView(v, new FrameLayout.LayoutParams(-1, -1));
        viewer = v;
        img.setScaleX(0.86f);
        img.setScaleY(0.86f);
        img.animate().scaleX(1f).scaleY(1f).setDuration(Motion.SLOW).setInterpolator(SOFT).start();
        v.animate().alpha(1f).setDuration(Motion.NORMAL).start();
    }

    private void closeViewer() {
        FrameLayout v = viewer;
        viewer = null;
        if (v == null) return;
        v.animate().alpha(0f).setDuration(Motion.FAST).withEndAction(() -> root.removeView(v)).start();
    }

    // Перетягування й закриття

    private void settle(float to) {
        sheet.animate().cancel();
        sheet.animate().translationY(to).setDuration(Motion.SLOW).setInterpolator(SOFT)
                .setUpdateListener(x -> syncDock()).start();
    }

    public void close() {
        if (closing) return;
        closing = true;
        if (current == this) current = null;
        if (back != null) back.remove();
        sheet.animate().cancel();
        sheet.animate().translationY(sheet.getHeight() > 0 ? sheet.getHeight() : H).setDuration(Motion.SLOW).setInterpolator(EASE)
                .setUpdateListener(null)
                .withEndAction(() -> {
                    ViewGroup p = (ViewGroup) root.getParent();
                    if (p != null) p.removeView(root);
                    if (Build.VERSION.SDK_INT >= 29 && navContrast && current == null) a.getWindow().setNavigationBarContrastEnforced(true);
                }).start();
        if (dock != null) {
            dock.animate().cancel();
            dock.animate().translationY(dock.getHeight() + dp(24)).setDuration(Motion.NORMAL).setInterpolator(EASE).start();
        }
        dim.animate().alpha(0f).setDuration(Motion.NORMAL).start();
    }

    /** Чи список активної вкладки прокручений до верху (тоді жест униз тягне шторку). */
    private boolean listAtTop() {
        if (tab == TAB_FILES) return true;
        RecyclerView rv = tab == TAB_AUDIO ? audioList : grid;
        return rv.getVisibility() != View.VISIBLE || !rv.canScrollVertically(-1);
    }

    /** Шторка, що тягнеться: за шапку завжди, за список — коли він угорі й палець іде вниз. */
    private final class DragSheet extends FrameLayout {
        private final int slop = ViewConfiguration.get(a).getScaledTouchSlop();
        private float downY, lastY, startTy;
        private boolean dragging;
        private VelocityTracker vt;

        DragSheet() { super(a); }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downY = lastY = e.getRawY();
                    startTy = getTranslationY();
                    dragging = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    float dy = e.getRawY() - downY;
                    if (Math.abs(dy) < slop) break;
                    boolean inHeader = e.getY() < dp(86);
                    if (inHeader || (dy > 0 && listAtTop()) || (dy < 0 && getTranslationY() > 1)) {
                        dragging = true;
                        downY = lastY = e.getRawY();
                        startTy = getTranslationY();
                        return true;
                    }
                    break;
            }
            return false;
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (vt == null) vt = VelocityTracker.obtain();
            vt.addMovement(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downY = lastY = e.getRawY();
                    startTy = getTranslationY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float ty = startTy + (e.getRawY() - downY);
                    if (ty < 0) ty = ty * 0.25f; // гумка вгорі
                    setTranslationY(ty);
                    syncDock();
                    dim.setAlpha(0.42f * Math.max(0f, Math.min(1f, 1f - (ty - peekY) / (float) Math.max(1, getHeight() - peekY))));
                    lastY = e.getRawY();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    vt.computeCurrentVelocity(1000);
                    float vy = vt.getYVelocity();
                    vt.recycle();
                    vt = null;
                    float t = getTranslationY();
                    dim.animate().alpha(0.42f).setDuration(Motion.NORMAL).start();
                    if (vy > 1400 * d || t > peekY + (getHeight() - peekY) * 0.35f) close();
                    else if (vy < -900 || t < peekY * 0.5f) settle(0);
                    else settle(peekY);
                    dragging = false;
                    return true;
            }
            return super.onTouchEvent(e);
        }
    }
}
