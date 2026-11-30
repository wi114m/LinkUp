package com.linkup.linkupmobile.ui.chat;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuTheme;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Капсула часу: повідомлення, яке відкриється в обраний день. До того сервер не віддає його вміст нікому,
 * навіть відправнику, — у чаті видно лише запечатаний конверт із датою.
 */
public final class CapsuleSheet {

    public interface OnSeal { void seal(String text, String unlockIso); }

    private static final Interpolator SOFT = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    public static void show(Activity a, OnSeal cb) { new CapsuleSheet(a, cb).open(); }

    private final Activity a;
    private final OnSeal cb;
    private final float d;
    private final int accent;
    private FrameLayout root;
    private LinearLayout sheet;
    private View dim;
    private EditText input;
    private TextView when, seal;
    private LinearLayout chips;
    private ZonedDateTime at;
    private boolean closing;
    private OnBackPressedCallback back;

    private CapsuleSheet(Activity a, OnSeal cb) {
        this.a = a;
        this.cb = cb;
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

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        return t;
    }

    private void open() {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        WindowInsetsCompat wi = ViewCompat.getRootWindowInsets(decor);
        Insets bars = wi != null ? wi.getInsets(WindowInsetsCompat.Type.systemBars()) : Insets.NONE;
        root = new FrameLayout(a);
        root.setTag(FloatingPlayer.OVERLAY_TAG);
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
        sbg.setColor(a.getColor(R.color.lu_bg_solid));
        sheet.setBackground(com.linkup.linkupmobile.utils.Glass.frost(a, sbg));
        sheet.setElevation(dp(24));
        sheet.setClickable(true);
        sheet.setPadding(dp(20), 0, dp(20), bars.bottom + dp(18));
        root.addView(sheet, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, ins) -> {
            int ime = ins.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            sheet.setPadding(dp(20), 0, dp(20), Math.max(ime, bars.bottom) + dp(18));
            return ins;
        });

        View grab = new View(a);
        grab.setBackground(round(a.getColor(R.color.lu_k_1f), dp(3)));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(40), dp(5));
        gl.gravity = Gravity.CENTER_HORIZONTAL;
        gl.topMargin = dp(10);
        sheet.addView(grab, gl);

        // конверт
        TextView env = new TextView(a);
        env.setText("💌");
        env.setTextSize(40);
        env.setGravity(Gravity.CENTER);
        env.setBackground(round(ColorUtils.setAlphaComponent(accent, 0x1F), dp(28)));
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(dp(76), dp(76));
        el.gravity = Gravity.CENTER_HORIZONTAL;
        el.topMargin = dp(14);
        sheet.addView(env, el);
        TextView title = text(L.t("Капсула часу"), 21, a.getColor(R.color.lu_text_primary), true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = dp(10);
        sheet.addView(title, tl);
        TextView sub = text(L.t("Повідомлення відкриється в обраний день. До того його не побачить ніхто — навіть ви."), 13.5f,
                a.getColor(R.color.lu_text_secondary), false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(dp(8), dp(4), dp(8), dp(12));
        sheet.addView(sub);

        input = new EditText(a);
        input.setHint(L.t("Напишіть щось для майбутнього…"));
        input.setTextSize(16);
        input.setTextColor(a.getColor(R.color.lu_text_primary));
        input.setHintTextColor(a.getColor(R.color.lu_text_hint));
        input.setBackgroundResource(R.drawable.lu_input_field);
        input.setPadding(dp(18), dp(14), dp(18), dp(14));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMinLines(3);
        input.setMaxLines(7);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4000)});
        sheet.addView(input, new LinearLayout.LayoutParams(-1, -2));

        TextView wl = text(L.t("Коли відкрити"), 13, a.getColor(R.color.lu_text_secondary), true);
        wl.setPadding(dp(6), dp(16), 0, dp(8));
        sheet.addView(wl);
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        chips = new LinearLayout(a);
        hs.addView(chips);
        sheet.addView(hs, new LinearLayout.LayoutParams(-1, -2));
        ZonedDateTime now = ZonedDateTime.now(ZoneId.systemDefault());
        chip(L.t("Завтра"), now.plusDays(1));
        chip(L.t("Через тиждень"), now.plusWeeks(1));
        chip(L.t("Через місяць"), now.plusMonths(1));
        chip(L.t("Через рік"), now.plusYears(1));
        chip(L.t("Обрати дату…"), null);

        when = text("", 14, accent, true);
        when.setGravity(Gravity.CENTER);
        when.setPadding(0, dp(14), 0, dp(4));
        sheet.addView(when);

        seal = text(L.t("Запечатати"), 16, Color.WHITE, true);
        seal.setGravity(Gravity.CENTER);
        seal.setBackground(round(accent, dp(28)));
        seal.setOnClickListener(v -> submit());
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, dp(56));
        sl.topMargin = dp(10);
        sheet.addView(seal, sl);

        pick(now.plusMonths(1), 2);

        decor.addView(root, new FrameLayout.LayoutParams(-1, -1));
        sheet.setTranslationY(decor.getHeight() > 0 ? decor.getHeight() : dp(800));
        sheet.animate().translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SOFT).start();
        dim.animate().alpha(0.45f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).start();
        if (a instanceof ComponentActivity) {
            back = new OnBackPressedCallback(true) { @Override public void handleOnBackPressed() { close(); } };
            ((ComponentActivity) a).getOnBackPressedDispatcher().addCallback(back);
        }
    }

    private void chip(String label, ZonedDateTime t) {
        final int index = chips.getChildCount();
        TextView c = text(label, 14, a.getColor(R.color.lu_text_primary), true);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(16), 0, dp(16), 0);
        c.setOnClickListener(v -> {
            if (t != null) { pick(t, index); return; }
            ZonedDateTime base = at != null ? at : ZonedDateTime.now().plusDays(1);
            new DatePickerDialog(a, (dp, y, mo, day) -> new TimePickerDialog(a, (tp, h, mi) -> {
                ZonedDateTime chosen = ZonedDateTime.of(y, mo + 1, day, h, mi, 0, 0, ZoneId.systemDefault());
                if (chosen.isBefore(ZonedDateTime.now().plusMinutes(2))) {
                    android.widget.Toast.makeText(a, L.t("Оберіть час у майбутньому"), android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                pick(chosen, index);
            }, base.getHour(), base.getMinute(), true).show(), base.getYear(), base.getMonthValue() - 1, base.getDayOfMonth()) {{
                getDatePicker().setMinDate(System.currentTimeMillis());
                getDatePicker().setMaxDate(System.currentTimeMillis() + 5L * 365 * 86400_000L);
            }}.show();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(40));
        lp.setMarginEnd(dp(8));
        chips.addView(c, lp);
    }

    private void pick(ZonedDateTime t, int index) {
        at = t;
        for (int i = 0; i < chips.getChildCount(); i++) {
            TextView c = (TextView) chips.getChildAt(i);
            boolean on = i == index;
            GradientDrawable g = round(on ? accent : a.getColor(R.color.lu_card), dp(20));
            if (!on) g.setStroke(Math.max(1, dp(1)), a.getColor(R.color.lu_card_edge));
            c.setBackground(g);
            c.setTextColor(on ? Color.WHITE : a.getColor(R.color.lu_text_primary));
        }
        when.setText(L.t("Відкриється") + " " + t.format(DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", L.locale())));
    }

    private void submit() {
        String txt = input.getText().toString().trim();
        if (txt.isEmpty()) { input.setError(L.t("Напишіть повідомлення")); return; }
        if (at == null || at.isBefore(ZonedDateTime.now().plusMinutes(1))) { pick(ZonedDateTime.now().plusDays(1), 0); return; }
        String iso = at.toInstant().toString();
        close();
        cb.seal(txt, iso);
    }

    private void close() {
        if (closing) return;
        closing = true;
        if (back != null) back.remove();
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
        sheet.animate().translationY(sheet.getHeight() + dp(40)).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE)
                .withEndAction(() -> {
                    ViewGroup p = (ViewGroup) root.getParent();
                    if (p != null) p.removeView(root);
                }).start();
        dim.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
    }
}
