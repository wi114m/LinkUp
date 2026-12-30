package com.linkup.linkupmobile.ui.main;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.view.ViewCompat;

import com.bumptech.glide.Glide;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.Accounts;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.Perf;
import com.linkup.linkupmobile.utils.SafeArea;

import java.util.List;

/**
 * Перемикач акаунтів (затиснути вкладку «Профіль» або «Акаунти» в Налаштуваннях):
 * список акаунтів цього телефона, активний — з галочкою; «Додати акаунт», поки їх менше {@link Accounts#MAX}.
 */
public final class AccountsSheet {

    private static final Interpolator SOFT = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final String TAG = "lu_accounts";

    public static void show(Activity a) {
        if (a.isFinishing() || a.getWindow().getDecorView().findViewWithTag(TAG) != null) return;
        new AccountsSheet(a).open();
    }

    private final Activity a;
    private final float d;
    private final int accent;
    private FrameLayout root;
    private LinearLayout sheet;
    private View dim;
    private OnBackPressedCallback back;
    private boolean closing, busy;

    private AccountsSheet(Activity a) {
        this.a = a;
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

    private void open() {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        int H = decor.getHeight() > 0 ? decor.getHeight() : a.getResources().getDisplayMetrics().heightPixels;
        root = new FrameLayout(a);
        root.setClickable(true);
        root.setTag(TAG);
        dim = new View(a);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        dim.setOnClickListener(v -> close());
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        Glass.backdrop(dim, 0.45f);

        sheet = new LinearLayout(a);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable sbg = new GradientDrawable();
        float r = dp(30);
        sbg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sbg.setColor(a.getColor(R.color.lu_bg_solid));
        sheet.setBackground(Glass.frost(a, sbg));
        sheet.setElevation(dp(24));
        sheet.setClickable(true);
        sheet.setPadding(dp(16), 0, dp(16), dp(14));
        root.addView(sheet, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        View grab = new View(a);
        grab.setBackground(round(a.getColor(R.color.lu_k_1f), dp(3)));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(40), dp(5));
        gl.gravity = Gravity.CENTER_HORIZONTAL;
        gl.topMargin = dp(10);
        sheet.addView(grab, gl);

        TextView title = new TextView(a);
        title.setText(L.t("Акаунти"));
        title.setTextSize(20);
        title.setTypeface(LuFont.extrabold());
        title.setTextColor(a.getColor(R.color.lu_text_primary));
        title.setPadding(dp(6), dp(14), dp(6), dp(8));
        sheet.addView(title);

        List<Accounts.Account> list = Accounts.list(a);
        String active = Accounts.activeId(a);
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(a.getColor(R.color.lu_card), dp(22)));
        card.setClipToOutline(true);
        for (Accounts.Account acc : list) card.addView(row(acc, acc.id.equals(active)));
        if (list.size() < Accounts.MAX) card.addView(addRow());
        sheet.addView(card, new LinearLayout.LayoutParams(-1, -2));

        TextView hint = new TextView(a);
        hint.setText(list.size() < Accounts.MAX
                ? L.t("До 3 акаунтів на телефоні. Сповіщення приходять з усіх — тап по сповіщенню сам перемкне акаунт.")
                : L.t("Це максимум — 3 акаунти. Щоб додати інший, вийдіть з одного з них у налаштуваннях."));
        hint.setTextSize(13);
        hint.setTextColor(a.getColor(R.color.lu_text_secondary));
        hint.setLineSpacing(dp(2), 1f);
        hint.setPadding(dp(8), dp(12), dp(8), dp(4));
        sheet.addView(hint);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, wi) -> {
            int nav = SafeArea.of(wi).bottom;
            sheet.setPadding(dp(16), 0, dp(16), dp(14) + nav);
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
        dim.animate().alpha(0.45f).setDuration(Motion.NORMAL).start();
        sheet.setTranslationY(H);
        sheet.animate().translationY(0f).setDuration(Perf.isLowEnd(a) ? 300 : 440).setInterpolator(SOFT).start();
    }

    private LinearLayout baseRow() {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(10), dp(14), dp(10));
        row.setMinimumHeight(dp(66));
        TypedValue tv = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        row.setForeground(a.getDrawable(tv.resourceId));
        return row;
    }

    private View row(Accounts.Account acc, boolean isActive) {
        LinearLayout row = baseRow();
        String name = acc.name != null && !acc.name.trim().isEmpty() ? acc.name.trim() : L.t("Користувач");

        FrameLayout ava = new FrameLayout(a);
        ava.setBackground(round((accent & 0x00FFFFFF) | 0x26000000, dp(14)));
        ava.setClipToOutline(true);
        TextView letter = new TextView(a);
        letter.setText(name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase());
        letter.setTextSize(18);
        letter.setTypeface(LuFont.bold());
        letter.setTextColor(accent);
        letter.setGravity(Gravity.CENTER);
        ava.addView(letter, new FrameLayout.LayoutParams(-1, -1));
        if (acc.avatar != null && !acc.avatar.isEmpty()) {
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            ava.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            Glide.with(a).load(Img.avatar(acc.avatar)).transform(AvatarCrop.square()).into(iv);
        }
        if (isActive) { // кільце акценту навколо активного
            GradientDrawable ring = new GradientDrawable();
            ring.setCornerRadius(dp(14));
            ring.setStroke(dp(2), accent);
            ava.setForeground(ring);
        }
        row.addView(ava, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(14));
        row.addView(texts, tl);
        TextView n = new TextView(a);
        n.setText(name);
        n.setTextSize(16);
        n.setTypeface(LuFont.bold());
        n.setTextColor(a.getColor(R.color.lu_text_primary));
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(n);
        TextView sub = new TextView(a);
        sub.setText(isActive ? L.t("зараз відкрито") : (acc.email != null && !acc.email.isEmpty() ? acc.email : L.t("натисніть, щоб перемкнутись")));
        sub.setTextSize(13);
        sub.setTextColor(isActive ? accent : a.getColor(R.color.lu_text_secondary));
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(sub);

        if (isActive) {
            ImageView ok = new ImageView(a);
            ok.setImageResource(R.drawable.lu_ic_check);
            ok.setColorFilter(accent);
            row.addView(ok, new LinearLayout.LayoutParams(dp(22), dp(22)));
            row.setOnClickListener(v -> close());
        } else {
            row.setOnClickListener(v -> {
                if (busy) return;
                busy = true;
                ProgressBar pb = new ProgressBar(a);
                pb.setIndeterminateTintList(ColorStateList.valueOf(accent));
                row.addView(pb, new LinearLayout.LayoutParams(dp(22), dp(22)));
                sub.setText(L.t("перемикаємось…"));
                // невелика пауза — щоб людина побачила відгук, а не «блимання» перезапуску
                row.postDelayed(() -> Accounts.switchTo(a, acc.id, null), 220);
            });
        }
        return row;
    }

    private View addRow() {
        LinearLayout row = baseRow();
        FrameLayout ic = new FrameLayout(a);
        ic.setBackground(round((accent & 0x00FFFFFF) | 0x1F000000, dp(14)));
        ImageView plus = new ImageView(a);
        plus.setImageResource(R.drawable.lu_ic_plus);
        plus.setColorFilter(accent);
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER);
        ic.addView(plus, pl);
        row.addView(ic, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView t = new TextView(a);
        t.setText(L.t("Додати акаунт"));
        t.setTextSize(16);
        t.setTypeface(LuFont.bold());
        t.setTextColor(accent);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(14));
        row.addView(t, tl);
        row.setOnClickListener(v -> {
            if (busy) return;
            busy = true;
            if (!Accounts.startAdd(a)) {
                busy = false;
                Toast.makeText(a, L.t("Не вдалося. Спробуйте ще раз."), Toast.LENGTH_SHORT).show();
            }
        });
        return row;
    }

    private void close() {
        if (closing || root == null) return;
        closing = true;
        if (back != null) back.remove();
        dim.animate().alpha(0f).setDuration(Motion.NORMAL).start();
        sheet.animate().translationY(sheet.getHeight()).setDuration(Motion.NORMAL).setInterpolator(EASE).withEndAction(() -> {
            ViewGroup p = (ViewGroup) root.getParent();
            if (p != null) p.removeView(root);
            root = null;
        }).start();
    }
}
