package com.linkup.linkupmobile.ui.custom;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.ui.chat.FloatingPlayer;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;

/** Каркас висувної шторки на весь зріст: ручка, шапка «× назва дія», вміст. Клавіатура її піднімає, «назад» закриває. */
public class SheetFrame {

    private static final Interpolator SOFT = new PathInterpolator(0.16f, 1f, 0.3f, 1f);

    protected final Activity a;
    protected final int accent;
    private final float d;
    private FrameLayout root;
    private LinearLayout sheet;
    private View dim;
    private boolean closing;
    private OnBackPressedCallback back;
    /** Кнопка дії в шапці. */
    protected TextView action;

    protected SheetFrame(Activity a) {
        this.a = a;
        this.d = a.getResources().getDisplayMetrics().density;
        this.accent = LuTheme.accent(a);
    }

    protected int dp(float v) { return Math.round(v * d); }

    protected static GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }

    protected GradientDrawable card(float r) {
        GradientDrawable g = round(a.getColor(R.color.lu_card), dp(r));
        g.setStroke(Math.max(1, dp(1)), a.getColor(R.color.lu_card_edge));
        return g;
    }

    protected TextView text(String s, float size, int colorRes, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(a.getColor(colorRes));
        if (bold) t.setTypeface(LuFont.bold());
        return t;
    }

    protected TextView label(String s) {
        TextView t = text(s, 13, R.color.lu_text_secondary, true);
        t.setPadding(dp(6), dp(18), dp(6), dp(8));
        return t;
    }

    protected EditText field(String hint, String value, int max) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setText(value != null ? value : "");
        e.setTextSize(16);
        e.setTextColor(a.getColor(R.color.lu_text_primary));
        e.setHintTextColor(a.getColor(R.color.lu_text_hint));
        e.setBackgroundResource(R.drawable.lu_input_field);
        e.setPadding(dp(18), dp(14), dp(18), dp(14));
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        return e;
    }

    /** Рядок «назва + пояснення + перемикач». */
    protected LinearLayout switchRow(String head, String sub, boolean on, LuSwitch.OnChange change) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(14), dp(11), dp(12), dp(11));
        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(text(head, 15.5f, R.color.lu_text_primary, false));
        if (sub != null) tx.addView(text(sub, 12.5f, R.color.lu_text_secondary, false));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginEnd(dp(12));
        r.addView(tx, tl);
        LuSwitch sw = new LuSwitch(a);
        sw.setChecked(on, false);
        sw.setOnChange(change);
        sw.setContentDescription(head);
        r.addView(sw, new LinearLayout.LayoutParams(dp(52), dp(32)));
        r.setOnClickListener(v -> sw.performClick()); // увесь рядок — перемикач
        return r;
    }

    protected final void open(String title, String actionText, Runnable onAction, View content) {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        int h = decor.getHeight() > 0 ? decor.getHeight() : a.getResources().getDisplayMetrics().heightPixels;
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
        Glass.backdrop(dim, 0.45f);

        sheet = new LinearLayout(a);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        float r = dp(30);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        bg.setColor(a.getColor(R.color.lu_bg_solid));
        sheet.setBackground(Glass.frost(a, bg));
        sheet.setElevation(dp(24));
        sheet.setClickable(true);
        root.addView(sheet, new FrameLayout.LayoutParams(-1, Math.round(h * 0.88f), Gravity.BOTTOM));
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, ins) -> {
            int ime = ins.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            sheet.setPadding(0, 0, 0, Math.max(ime, bars.bottom));
            return ins;
        });

        View grab = new View(a);
        grab.setBackground(round(a.getColor(R.color.lu_k_1f), dp(3)));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(40), dp(5));
        gl.gravity = Gravity.CENTER_HORIZONTAL;
        gl.topMargin = dp(10);
        sheet.addView(grab, gl);

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(10), dp(8), dp(14), dp(4));
        ImageView x = new ImageView(a);
        x.setImageResource(R.drawable.lu_ic_close_dark);
        x.setPadding(dp(10), dp(10), dp(10), dp(10));
        x.setContentDescription(L.t("Закрити"));
        x.setOnClickListener(v -> close());
        head.addView(x, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView t = text(title, 18, R.color.lu_text_primary, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(6));
        tl.setMarginEnd(dp(8));
        head.addView(t, tl);
        action = text(actionText, 15, R.color.lu_text_primary, true);
        action.setTextColor(Color.WHITE);
        action.setGravity(Gravity.CENTER);
        action.setPadding(dp(18), 0, dp(18), 0);
        action.setBackground(round(accent, dp(20)));
        action.setOnClickListener(v -> onAction.run());
        head.addView(action, new LinearLayout.LayoutParams(-2, dp(40)));
        sheet.addView(head);
        sheet.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        decor.addView(root, new FrameLayout.LayoutParams(-1, -1));
        sheet.setTranslationY(h);
        sheet.animate().translationY(0f).setDuration(Motion.SLOW).setInterpolator(SOFT).start();
        dim.animate().alpha(0.45f).setDuration(Motion.SLOW).start();
        if (a instanceof ComponentActivity) {
            back = new OnBackPressedCallback(true) { @Override public void handleOnBackPressed() { close(); } };
            ((ComponentActivity) a).getOnBackPressedDispatcher().addCallback(back);
        }
    }

    /** Дія в шапці: недоступна — бліда. */
    protected void setActionEnabled(boolean on) {
        action.setEnabled(on);
        action.setAlpha(on ? 1f : 0.45f);
    }

    protected final void close() {
        if (closing || root == null) return;
        closing = true;
        if (back != null) back.remove();
        InputMethodManager imm = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
        sheet.animate().translationY(sheet.getHeight() + dp(40)).setDuration(Motion.NORMAL).setInterpolator(Motion.EASE)
                .withEndAction(() -> {
                    ViewGroup p = (ViewGroup) root.getParent();
                    if (p != null) p.removeView(root);
                }).start();
        dim.animate().alpha(0f).setDuration(Motion.NORMAL).start();
    }
}
