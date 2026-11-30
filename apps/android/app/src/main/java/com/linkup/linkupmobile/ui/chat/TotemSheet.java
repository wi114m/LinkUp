package com.linkup.linkupmobile.ui.chat;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Streak;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.ui.custom.StreakBadge;
import com.linkup.linkupmobile.ui.custom.TotemView;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Perf;

/**
 * Картка тотема пари (тап по ланцюжку в шапці чату) — як на десктопі:
 * великий тотем, ім'я з перейменуванням, етап і прогрес, статистика, хто вже написав сьогодні, підказка.
 */
public final class TotemSheet {

    public interface OnChanged { void onChanged(Streak s); }

    public static final String[] SPECIES = {"Іскра", "Крапля", "Паросток", "Зірочка", "Кристал"};
    public static final String[] STAGES = {"Яйце", "Малюк", "Пустун", "Підліток", "Дорослий", "Мудрець", "Легенда"};

    private static final Interpolator SOFT = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final Interpolator POP = com.linkup.linkupmobile.utils.Motion.POP;

    /** Параметри наступного показу (група / настрій із розмови) — скидаються після відкриття. */
    public static boolean nextGroup;
    public static TotemView.Mood nextMood;
    public static String nextNote;

    public static void show(Activity a, String chatId, Streak s, String partnerName, OnChanged cb) {
        if (a == null || s == null) return;
        new TotemSheet(a, chatId, s, partnerName, cb).open();
        nextGroup = false;
        nextMood = null;
        nextNote = null;
    }

    /** Ім'я тотема: власне, інакше назва виду (або "Яйце"). */
    public static String nameOf(Streak s) {
        if (s.totemName != null && !s.totemName.trim().isEmpty()) return s.totemName.trim();
        return s.hatched() ? L.t(SPECIES[Math.floorMod(s.species, SPECIES.length)]) : L.t("Яйце");
    }

    private final Activity a;
    private final String chatId, partner;
    private Streak s;
    private final OnChanged cb;
    private final float d;
    private final int accent;
    private FrameLayout root;
    private LinearLayout sheet;
    private View dim;
    private boolean closing;
    private OnBackPressedCallback back;
    private TextView nameView;
    private LinearLayout nameRow;

    private TotemSheet(Activity a, String chatId, Streak s, String partnerName, OnChanged cb) {
        this.a = a;
        this.chatId = chatId;
        this.s = s;
        this.cb = cb;
        String p = partnerName != null ? partnerName.trim() : "";
        int sp = p.indexOf(' ');
        this.partner = p.isEmpty() ? L.t("Співрозмовник") : (sp > 0 ? p.substring(0, sp) : p);
        this.d = a.getResources().getDisplayMetrics().density;
        this.accent = LuTheme.accent(a);
    }

    private int dp(float v) { return Math.round(v * d); }

    private TextView text(String str, float size, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(str);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(bold ? LuFont.bold() : LuFont.regular());
        return t;
    }

    private static GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }

    private int col(int res) { return a.getColor(res); }

    // ═════════════ Побудова ═════════════

    private void open() {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        root = new FrameLayout(a);
        root.setClickable(true);
        dim = new View(a);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        dim.setOnClickListener(v -> close());
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        com.linkup.linkupmobile.utils.Glass.backdrop(dim, 0.45f); // під шторкою — розмитий екран

        sheet = new LinearLayout(a);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable sbg = new GradientDrawable();
        float r = dp(30);
        sbg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sbg.setColor(col(R.color.lu_bg_solid));
        sheet.setBackground(com.linkup.linkupmobile.utils.Glass.frost(a, sbg));
        sheet.setElevation(dp(24));
        sheet.setClickable(true);
        sheet.setPadding(dp(18), 0, dp(18), dp(18));
        root.addView(sheet, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        View grab = new View(a);
        grab.setBackground(round(col(R.color.lu_k_1f), dp(3)));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(40), dp(5));
        gl.gravity = Gravity.CENTER_HORIZONTAL;
        gl.topMargin = dp(10);
        gl.bottomMargin = dp(8);
        sheet.addView(grab, gl);

        // Сцена з тотемом
        FrameLayout stage = new FrameLayout(a);
        stage.setBackground(new StageGlow(accent));
        TotemView totem = new TotemView(a);
        totem.set(s, true);
        if (nextMood != null) totem.setMood(nextMood);
        stage.addView(totem, new FrameLayout.LayoutParams(dp(160), dp(160), Gravity.CENTER));
        sheet.addView(stage, new LinearLayout.LayoutParams(-1, dp(178)));
        if (!Perf.isLowEnd(a)) {
            totem.setScaleX(0.6f);
            totem.setScaleY(0.6f);
            totem.setAlpha(0f);
            totem.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(160).setDuration(520).setInterpolator(POP).start();
        }

        // Ім'я + олівець
        nameRow = new LinearLayout(a);
        nameRow.setGravity(Gravity.CENTER);
        nameView = text(nameOf(s), 21, col(R.color.lu_text_primary), true);
        nameRow.addView(nameView);
        ImageView pen = new ImageView(a);
        pen.setImageResource(R.drawable.lu_ic_pencil);
        pen.setColorFilter(col(R.color.lu_text_secondary));
        pen.setPadding(dp(7), dp(7), dp(7), dp(7));
        pen.setBackground(round(col(R.color.lu_tile_icon_bg), dp(14)));
        pen.setContentDescription(L.t("Перейменувати"));
        pen.setOnClickListener(v -> startRename());
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(dp(30), dp(30));
        pl.setMarginStart(dp(8));
        nameRow.addView(pen, pl);
        sheet.addView(nameRow, new LinearLayout.LayoutParams(-1, dp(44)));

        String subStr = s.hatched()
                ? L.t(SPECIES[Math.floorMod(s.species, SPECIES.length)]) + " · " + L.t(STAGES[Math.min(6, s.stage())])
                : nextGroup ? L.t("Вилупиться, коли в групі щодня писатимуть щонайменше двоє — 3 дні поспіль")
                : L.t("Вилупиться, коли ви з {name} писатимете 3 дні поспіль").replace("{name}", partner);
        TextView sub = text(subStr, 13.5f, col(R.color.lu_text_secondary), false);
        sub.setGravity(Gravity.CENTER);
        sheet.addView(sub, new LinearLayout.LayoutParams(-1, -2));
        if (nextNote != null && s.hatched()) {
            TextView mood = text(nextNote, 13.5f, col(R.color.lu_text_primary), true);
            mood.setGravity(Gravity.CENTER);
            mood.setPadding(dp(14), dp(8), dp(14), dp(8));
            mood.setBackground(round(ColorUtils.setAlphaComponent(accent, 0x1A), dp(16)));
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-2, -2);
            ml.gravity = Gravity.CENTER_HORIZONTAL;
            ml.topMargin = dp(10);
            sheet.addView(mood, ml);
        } else if (nextGroup && s.hatched()) {
            TextView gnote = text(L.t("Спільний вихованець групи: росте, коли за день пишуть щонайменше двоє"), 12.5f, col(R.color.lu_text_secondary), false);
            gnote.setGravity(Gravity.CENTER);
            gnote.setPadding(dp(14), dp(6), dp(14), 0);
            sheet.addView(gnote);
        }

        // Прогрес
        float prog;
        String progText;
        if (!s.hatched()) {
            int n = Math.min(Streak.VISIBLE_FROM, s.streak);
            prog = n / (float) Streak.VISIBLE_FROM;
            progText = L.t("{n} з 3 днів").replace("{n}", String.valueOf(n));
        } else if (s.nextStageXp() > 0) {
            int st = s.stage(), from = Streak.STAGE_XP[st], to = s.nextStageXp();
            prog = Math.max(0f, Math.min(1f, (s.xp - from) / (float) (to - from)));
            progText = L.t("До етапу «{stage}» залишилось спільних днів: {n}")
                    .replace("{stage}", L.t(STAGES[st + 1])).replace("{n}", String.valueOf(Math.max(0, to - s.xp)));
        } else {
            prog = 1f;
            progText = L.t("Максимальний етап — справжня легенда!");
        }
        ProgressLine line = new ProgressLine(a, prog, col(R.color.lu_divider));
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, dp(10));
        ll.topMargin = dp(16);
        ll.leftMargin = ll.rightMargin = dp(6);
        sheet.addView(line, ll);
        TextView pt = text(progText, 12, col(R.color.lu_text_secondary), false);
        pt.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ptl = new LinearLayout.LayoutParams(-1, -2);
        ptl.topMargin = dp(6);
        sheet.addView(pt, ptl);

        // Статистика: три пастельні плитки
        LinearLayout stats = new LinearLayout(a);
        stats.addView(stat(new LinkIcon(a), String.valueOf(s.streak), L.t("ланцюжок"), R.color.lu_tile_lilac, R.color.lu_tile_lilac_ink, R.color.lu_tile_lilac_sub), statLp(false));
        ImageView trophy = new ImageView(a);
        trophy.setImageResource(R.drawable.lu_ic_trophy);
        trophy.setColorFilter(0xFFF5B82E);
        stats.addView(stat(trophy, String.valueOf(s.best), L.t("рекорд"), R.color.lu_tile_peach, R.color.lu_tile_peach_ink, R.color.lu_tile_peach_sub), statLp(true));
        ImageView ppl = new ImageView(a);
        ppl.setImageResource(R.drawable.lu_ic_group);
        ppl.setColorFilter(col(R.color.lu_tile_mint_sub));
        stats.addView(stat(ppl, String.valueOf(s.xp), L.t("спільних днів"), R.color.lu_tile_mint, R.color.lu_tile_mint_ink, R.color.lu_tile_mint_sub), statLp(true));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = dp(16);
        sheet.addView(stats, sl);

        // Сьогодні: хто вже написав
        LinearLayout today = new LinearLayout(a);
        today.setGravity(Gravity.CENTER_VERTICAL);
        today.addView(text(L.t("Сьогодні:"), 13.5f, col(R.color.lu_text_primary), true));
        today.addView(pill(L.t("ви"), s.todayMe));
        today.addView(pill(partner, s.todayOther));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = dp(16);
        tl.gravity = Gravity.CENTER_HORIZONTAL;
        sheet.addView(today, tl);

        String hint;
        if (s.todayDone()) hint = s.hatched() ? L.t("Сьогоднішній день зараховано — тотем щасливий!") : L.t("Сьогоднішній день зараховано — яйце стало теплішим!");
        else if (s.streak > 0) hint = L.t("Напишіть одне одному до кінця дня, щоб не розірвати ланцюжок.");
        else hint = L.t("День зараховується, коли пишете обоє. Тотем росте від спільних днів і засинає, коли ланцюжок рветься.");
        TextView ht = text(hint, 12.5f, col(R.color.lu_text_secondary), false);
        ht.setGravity(Gravity.CENTER);
        ht.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = dp(12);
        hl.leftMargin = hl.rightMargin = dp(10);
        sheet.addView(ht, hl);

        TextView ok = text(L.t("Зрозуміло"), 15, Color.WHITE, true);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(round(accent, dp(18)));
        ok.setOnClickListener(v -> close());
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(-1, dp(52));
        ol.topMargin = dp(18);
        sheet.addView(ok, ol);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, wi) -> {
            int nav = com.linkup.linkupmobile.utils.SafeArea.of(wi).bottom;
            int ime = wi.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            sheet.setPadding(dp(18), 0, dp(18), dp(18) + Math.max(nav, ime));
            return wi;
        });
        decor.addView(root, new FrameLayout.LayoutParams(-1, -1));
        ViewCompat.requestApplyInsets(root);
        if (a instanceof ComponentActivity) {
            back = new OnBackPressedCallback(true) {
                @Override public void handleOnBackPressed() { close(); }
            };
            ((ComponentActivity) a).getOnBackPressedDispatcher().addCallback(back);
        }
        dim.animate().alpha(0.45f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        sheet.setTranslationY(decor.getHeight() > 0 ? decor.getHeight() : dp(800));
        sheet.animate().translationY(0f).setDuration(Perf.isLowEnd(a) ? 300 : 440).setInterpolator(SOFT).start();
    }

    private LinearLayout.LayoutParams statLp(boolean gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        if (gap) lp.setMarginStart(dp(8));
        return lp;
    }

    private View stat(View icon, String value, String caption, int bg, int ink, int subCol) {
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(dp(6), dp(12), dp(6), dp(12));
        t.setBackground(round(col(bg), dp(20)));
        t.addView(icon, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView v = text(value, 19, col(ink), true);
        LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-2, -2);
        vl.topMargin = dp(4);
        t.addView(v, vl);
        TextView c = text(caption, 11.5f, col(subCol), false);
        c.setGravity(Gravity.CENTER);
        t.addView(c);
        return t;
    }

    private View pill(String who, boolean done) {
        LinearLayout p = new LinearLayout(a);
        p.setGravity(Gravity.CENTER_VERTICAL);
        p.setPadding(dp(6), dp(4), dp(11), dp(4));
        p.setBackground(round(done ? 0x2400B894 : col(R.color.lu_divider), dp(14)));
        ImageView ic = new ImageView(a);
        ic.setImageResource(done ? R.drawable.lu_ic_check : R.drawable.ic_access_time);
        ic.setColorFilter(done ? 0xFF00B894 : col(R.color.lu_text_muted));
        p.addView(ic, new LinearLayout.LayoutParams(dp(16), dp(16)));
        TextView t = text(who, 12.5f, col(R.color.lu_text_primary), true);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.setMarginStart(dp(4));
        p.addView(t, tl);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginStart(dp(8));
        p.setLayoutParams(lp);
        return p;
    }

    // ═════════════ Перейменування ═════════════

    private void startRename() {
        nameRow.removeAllViews();
        EditText in = new EditText(a);
        in.setText(s.totemName != null ? s.totemName : "");
        in.setHint(nameOf(s));
        in.setSingleLine(true);
        in.setFilters(new InputFilter[]{new InputFilter.LengthFilter(20)});
        in.setTextSize(16);
        in.setTypeface(LuFont.bold());
        in.setTextColor(col(R.color.lu_text_primary));
        in.setHintTextColor(col(R.color.lu_text_hint));
        in.setBackgroundResource(R.drawable.lu_input_field);
        in.setPadding(dp(14), 0, dp(14), 0);
        in.setImeOptions(EditorInfo.IME_ACTION_DONE);
        in.setSelection(in.getText().length());
        nameRow.addView(in, new LinearLayout.LayoutParams(dp(200), dp(42)));
        TextView done = text(L.t("Готово"), 14, Color.WHITE, true);
        done.setGravity(Gravity.CENTER);
        done.setPadding(dp(14), 0, dp(14), 0);
        done.setBackground(round(accent, dp(14)));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, dp(42));
        dl.setMarginStart(dp(8));
        nameRow.addView(done, dl);
        Runnable commit = () -> commitRename(in.getText().toString().trim());
        done.setOnClickListener(v -> commit.run());
        in.setOnEditorActionListener((v, id, e) -> { commit.run(); return true; });
        in.requestFocus();
        InputMethodManager imm = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) in.postDelayed(() -> imm.showSoftInput(in, InputMethodManager.SHOW_IMPLICIT), 120);
    }

    private void commitRename(String name) {
        hideKeyboard();
        if (name.isEmpty() || name.equals(s.totemName)) { restoreName(); return; }
        Streak prev = s;
        s = s.withName(name);
        restoreName();
        new ChatRepository().renameTotem(chatId, name, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() { if (cb != null) cb.onChanged(s); }
            @Override public void onError(String message) {
                a.runOnUiThread(() -> {
                    s = prev;
                    if (nameView != null) nameView.setText(nameOf(s));
                    Toast.makeText(a, L.t("Не вдалося перейменувати"), Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void restoreName() {
        nameRow.removeAllViews();
        nameView.setText(nameOf(s));
        nameRow.addView(nameView);
        ImageView pen = new ImageView(a);
        pen.setImageResource(R.drawable.lu_ic_pencil);
        pen.setColorFilter(col(R.color.lu_text_secondary));
        pen.setPadding(dp(7), dp(7), dp(7), dp(7));
        pen.setBackground(round(col(R.color.lu_tile_icon_bg), dp(14)));
        pen.setOnClickListener(v -> startRename());
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(dp(30), dp(30));
        pl.setMarginStart(dp(8));
        nameRow.addView(pen, pl);
    }

    private void hideKeyboard() {
        View f = a.getCurrentFocus();
        InputMethodManager imm = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (f != null && imm != null) imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
    }

    private void close() {
        if (closing || root == null) return;
        closing = true;
        if (back != null) back.remove();
        hideKeyboard();
        dim.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        sheet.animate().translationY(sheet.getHeight()).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE).withEndAction(() -> {
            ViewGroup p = (ViewGroup) root.getParent();
            if (p != null) p.removeView(root);
            root = null;
        }).start();
    }

    // ═════════════ Дрібні малюнки ═════════════

    /** М'яке фіолетове сяйво під тотемом. */
    private static final class StageGlow extends android.graphics.drawable.Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int c;
        StageGlow(int accent) { c = ColorUtils.setAlphaComponent(accent, 0x3D); }
        @Override public void draw(Canvas cv) {
            float cx = getBounds().exactCenterX(), cy = getBounds().height() * 0.6f, R = getBounds().height() * 0.62f;
            p.setShader(new RadialGradient(cx, cy, R, c, Color.TRANSPARENT, Shader.TileMode.CLAMP));
            cv.drawCircle(cx, cy, R, p);
        }
        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Смужка прогресу з градієнтом ланцюжка. */
    private static final class ProgressLine extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float value;
        ProgressLine(Context c, float value, int trackColor) {
            super(c);
            this.value = value;
            track.setColor(trackColor);
        }
        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth(), r = h / 2f;
            c.drawRoundRect(0, 0, w, h, r, r, track);
            float fw = Math.max(h, w * value);
            if (value <= 0f) return;
            bar.setShader(new LinearGradient(0, 0, fw, 0, StreakBadge.GRAD_A, StreakBadge.GRAD_B, Shader.TileMode.CLAMP));
            c.drawRoundRect(0, 0, fw, h, r, r, bar);
        }
    }

    /** Іконка ланцюжка з градієнтом (для плитки статистики). */
    static final class LinkIcon extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = StreakBadge.linkPath(false);
        LinkIcon(Context c) {
            super(c);
            p.setShader(new LinearGradient(2, 2, 22, 22, StreakBadge.GRAD_A, StreakBadge.GRAD_B, Shader.TileMode.CLAMP));
        }
        @Override protected void onDraw(Canvas c) {
            float k = Math.min(getWidth(), getHeight()) / 24f;
            c.save();
            c.scale(k, k);
            c.drawPath(path, p);
            c.restore();
        }
    }
}
