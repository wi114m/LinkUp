package com.linkup.linkupmobile.ui.chat;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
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
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.Perf;
import com.linkup.linkupmobile.utils.SafeArea;

/**
 * Запрошення за посиланням: шторка «аватар · назва · N учасників · опис · [Приєднатися]».
 * Якщо людина вже в чаті — кнопка просто відкриває його.
 */
public final class JoinSheet {

    public interface OnOpen { void open(String chatId); }

    private static final Interpolator SOFT = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static String showing; // код, для якого шторка вже відкрита

    public static void show(Activity a, String code, OnOpen onOpen) {
        if (a == null || a.isFinishing() || code == null || code.equals(showing)) return;
        showing = code;
        new JoinSheet(a, code, onOpen).open();
    }

    private final Activity a;
    private final String code;
    private final OnOpen onOpen;
    private final float d;
    private final int accent;
    private FrameLayout root;
    private LinearLayout sheet, body;
    private View dim;
    private TextView cta;
    private OnBackPressedCallback back;
    private String chatId;
    private boolean joined, channel, busy, closing;

    private JoinSheet(Activity a, String code, OnOpen onOpen) {
        this.a = a;
        this.code = code;
        this.onOpen = onOpen;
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
        sheet.setPadding(dp(20), 0, dp(20), dp(16));
        root.addView(sheet, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        View grab = new View(a);
        grab.setBackground(round(a.getColor(R.color.lu_k_1f), dp(3)));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(40), dp(5));
        gl.gravity = Gravity.CENTER_HORIZONTAL;
        gl.topMargin = dp(10);
        sheet.addView(grab, gl);

        body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setMinimumHeight(dp(150));
        sheet.addView(body, new LinearLayout.LayoutParams(-1, -2));
        ProgressBar pb = new ProgressBar(a);
        pb.setIndeterminateTintList(ColorStateList.valueOf(accent));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(dp(36), dp(36));
        pl.topMargin = dp(56);
        body.addView(pb, pl);

        cta = new TextView(a);
        cta.setTextSize(15);
        cta.setTypeface(LuFont.bold());
        cta.setTextColor(Color.WHITE);
        cta.setGravity(Gravity.CENTER);
        cta.setBackground(round(accent, dp(18)));
        cta.setText(L.t("Приєднатися"));
        cta.setAlpha(0.5f);
        cta.setEnabled(false);
        cta.setOnClickListener(v -> act());
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, dp(52));
        cl.topMargin = dp(18);
        sheet.addView(cta, cl);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, wi) -> {
            int nav = SafeArea.of(wi).bottom;
            sheet.setPadding(dp(20), 0, dp(20), dp(16) + nav);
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
        load();
    }

    private void load() {
        new ChatRepository().inviteInfo(code, new ChatRepository.JsonObjectCallback() {
            @Override public void onResult(JsonObject r) {
                if (closing || a.isFinishing()) return;
                chatId = EdgeClient.str(r, "chatId");
                joined = EdgeClient.bool(r, "joined");
                channel = "channel".equals(EdgeClient.str(r, "type"));
                fill(EdgeClient.str(r, "name"), EdgeClient.str(r, "description"), EdgeClient.str(r, "avatarUrl"),
                        EdgeClient.integer(r, "membersCount"));
            }
            @Override public void onError(String message) {
                if (closing || a.isFinishing()) return;
                failed();
            }
        });
    }

    private void fill(String name, String desc, String avatar, int members) {
        body.removeAllViews();
        String title = name != null && !name.trim().isEmpty() ? name.trim() : (channel ? L.t("Канал") : L.t("Група"));

        FrameLayout ava = new FrameLayout(a);
        ava.setBackground(round((accent & 0x00FFFFFF) | 0x26000000, dp(40)));
        ava.setClipToOutline(true);
        TextView letter = new TextView(a);
        letter.setText(title.substring(0, title.offsetByCodePoints(0, 1)).toUpperCase());
        letter.setTextSize(30);
        letter.setTypeface(LuFont.bold());
        letter.setTextColor(accent);
        letter.setGravity(Gravity.CENTER);
        ava.addView(letter, new FrameLayout.LayoutParams(-1, -1));
        if (avatar != null && !avatar.isEmpty()) {
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            ava.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            Glide.with(a).load(avatar).transform(AvatarCrop.get()).into(iv);
        }
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(dp(80), dp(80));
        al.topMargin = dp(22);
        body.addView(ava, al);

        TextView t = new TextView(a);
        t.setText(title);
        t.setTextSize(21);
        t.setTypeface(LuFont.bold());
        t.setTextColor(a.getColor(R.color.lu_text_primary));
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = dp(14);
        body.addView(t, tl);

        TextView sub = new TextView(a);
        String kind = channel ? L.t("Канал") : L.t("Група");
        sub.setText(members > 0 ? kind + " · " + membersText(members) : kind);
        sub.setTextSize(14);
        sub.setTypeface(LuFont.semibold());
        sub.setTextColor(a.getColor(R.color.lu_text_secondary));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.topMargin = dp(4);
        body.addView(sub, sl);

        if (desc != null && !desc.trim().isEmpty()) {
            TextView ds = new TextView(a);
            ds.setText(desc.trim());
            ds.setTextSize(14.5f);
            ds.setTextColor(a.getColor(R.color.lu_text_primary));
            ds.setGravity(Gravity.CENTER);
            ds.setMaxLines(4);
            ds.setEllipsize(TextUtils.TruncateAt.END);
            ds.setLineSpacing(dp(2), 1f);
            ds.setBackground(round(a.getColor(R.color.lu_k_1f) & 0x00FFFFFF | 0x0F000000, dp(18)));
            ds.setPadding(dp(16), dp(12), dp(16), dp(12));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
            dl.topMargin = dp(16);
            body.addView(ds, dl);
        }

        if (joined) {
            TextView in = new TextView(a);
            in.setText(channel ? L.t("Ви вже підписані") : L.t("Ви вже в цій групі"));
            in.setTextSize(13);
            in.setTypeface(LuFont.semibold());
            in.setTextColor(accent);
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-2, -2);
            il.topMargin = dp(12);
            body.addView(in, il);
        }
        cta.setText(joined ? L.t("Відкрити") : channel ? L.t("Підписатися") : L.t("Приєднатися"));
        cta.setAlpha(1f);
        cta.setEnabled(true);
        body.setAlpha(0f);
        body.animate().alpha(1f).setDuration(Motion.NORMAL).start();
    }

    private String membersText(int n) {
        int m10 = n % 10, m100 = n % 100;
        String form;
        if (channel) form = m10 == 1 && m100 != 11 ? L.t("підписник") : m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14) ? L.t("підписники") : L.t("підписників");
        else form = m10 == 1 && m100 != 11 ? L.t("учасник") : m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14) ? L.t("учасники") : L.t("учасників");
        return n + " " + form;
    }

    private void failed() {
        body.removeAllViews();
        ImageView ic = new ImageView(a);
        ic.setImageResource(R.drawable.lu_ic_group);
        ic.setColorFilter(a.getColor(R.color.lu_text_muted));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(44), dp(44));
        il.topMargin = dp(32);
        body.addView(ic, il);
        TextView t = new TextView(a);
        t.setText(L.t("Запрошення недійсне"));
        t.setTextSize(19);
        t.setTypeface(LuFont.bold());
        t.setTextColor(a.getColor(R.color.lu_text_primary));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = dp(12);
        body.addView(t, tl);
        TextView s = new TextView(a);
        s.setText(L.t("Можливо, групу видалили. Попросіть надіслати нове посилання."));
        s.setTextSize(14);
        s.setGravity(Gravity.CENTER);
        s.setTextColor(a.getColor(R.color.lu_text_secondary));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.topMargin = dp(4);
        body.addView(s, sl);
        cta.setText(L.t("Закрити"));
        cta.setAlpha(1f);
        cta.setEnabled(true);
        chatId = null;
    }

    private void act() {
        if (busy) return;
        if (chatId == null) { close(); return; }
        if (joined) { done(chatId); return; }
        busy = true;
        cta.setText("…");
        new ChatRepository().joinByLink(code, new ChatRepository.StringCallback() {
            @Override public void onResult(String id) {
                if (a.isFinishing()) return;
                Toast.makeText(a, channel ? L.t("Ви підписалися") : L.t("Ви в групі"), Toast.LENGTH_SHORT).show();
                done(id);
            }
            @Override public void onError(String error) {
                busy = false;
                if (a.isFinishing()) return;
                cta.setText(channel ? L.t("Підписатися") : L.t("Приєднатися"));
                Toast.makeText(a, L.t("Не вдалося. Спробуйте ще раз."), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void done(String id) {
        close();
        if (onOpen != null && id != null) onOpen.open(id);
    }

    private void close() {
        if (closing || root == null) return;
        closing = true;
        showing = null;
        if (back != null) back.remove();
        dim.animate().alpha(0f).setDuration(Motion.NORMAL).start();
        sheet.animate().translationY(sheet.getHeight()).setDuration(Motion.NORMAL).setInterpolator(EASE).withEndAction(() -> {
            ViewGroup p = (ViewGroup) root.getParent();
            if (p != null) p.removeView(root);
            root = null;
        }).start();
    }
}
