package com.linkup.linkupmobile.ui.chat;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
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
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.linkup.linkupmobile.utils.LetterAvatar;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.Perf;
import com.linkup.linkupmobile.utils.SafeArea;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Додати учасників у групу / канал: люди з особистих чатів, кілька за раз. */
public final class AddMembersSheet {

    private static final Interpolator SOFT = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    public static void show(Activity a, String chatId, boolean channel, List<String> exclude, Runnable done) {
        new AddMembersSheet(a, chatId, channel, exclude, done).open();
    }

    private final Activity a;
    private final String chatId;
    private final boolean channel;
    private final List<String> exclude;
    private final Runnable done;
    private final float d;
    private final int accent;
    private final List<Chat> people = new ArrayList<>();
    private final Map<String, Chat> picked = new LinkedHashMap<>();
    private FrameLayout root;
    private LinearLayout sheet, list;
    private View dim;
    private TextView cta;
    private String query = "";
    private boolean closing, sending;
    private OnBackPressedCallback back;

    private AddMembersSheet(Activity a, String chatId, boolean channel, List<String> exclude, Runnable done) {
        this.a = a;
        this.chatId = chatId;
        this.channel = channel;
        this.exclude = exclude != null ? exclude : new ArrayList<>();
        this.done = done;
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
        Glass.backdrop(dim, 0.45f); // під шторкою — розмитий екран

        sheet = new LinearLayout(a);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable sbg = new GradientDrawable();
        float r = dp(30);
        sbg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sbg.setColor(a.getColor(R.color.lu_bg_solid));
        sheet.setBackground(Glass.frost(a, sbg));
        sheet.setElevation(dp(24));
        sheet.setClickable(true);
        sheet.setPadding(dp(16), 0, dp(16), dp(16));
        root.addView(sheet, new FrameLayout.LayoutParams(-1, Math.round(H * 0.75f), Gravity.BOTTOM));

        View grab = new View(a);
        grab.setBackground(round(a.getColor(R.color.lu_k_1f), dp(3)));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(40), dp(5));
        gl.gravity = Gravity.CENTER_HORIZONTAL;
        gl.topMargin = dp(10);
        sheet.addView(grab, gl);

        TextView title = new TextView(a);
        title.setText(channel ? L.t("Додати підписників") : L.t("Додати учасників"));
        title.setTextSize(19);
        title.setTypeface(LuFont.bold());
        title.setTextColor(a.getColor(R.color.lu_text_primary));
        title.setPadding(dp(4), dp(14), 0, dp(10));
        sheet.addView(title);

        LinearLayout sr = new LinearLayout(a);
        sr.setGravity(Gravity.CENTER_VERTICAL);
        sr.setBackgroundResource(R.drawable.lu_input_field);
        sr.setPadding(dp(16), 0, dp(12), 0);
        ImageView si = new ImageView(a);
        si.setImageResource(R.drawable.lu_ic_search);
        si.setColorFilter(a.getColor(R.color.lu_text_muted));
        sr.addView(si, new LinearLayout.LayoutParams(dp(19), dp(19)));
        EditText search = new EditText(a);
        search.setBackground(null);
        search.setHint(L.t("Пошук"));
        search.setTextSize(15);
        search.setSingleLine(true);
        search.setTextColor(a.getColor(R.color.lu_text_primary));
        search.setHintTextColor(a.getColor(R.color.lu_text_hint));
        search.setPadding(dp(10), 0, 0, 0);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { query = e.toString().trim().toLowerCase(Locale.ROOT); fill(); }
        });
        sr.addView(search, new LinearLayout.LayoutParams(0, -1, 1f));
        sheet.addView(sr, new LinearLayout.LayoutParams(-1, dp(46)));

        ScrollView sc = new ScrollView(a);
        sc.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(8), 0, dp(8));
        sc.addView(list, new FrameLayout.LayoutParams(-1, -2));
        sheet.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1f));

        cta = new TextView(a);
        cta.setTextSize(15);
        cta.setTypeface(LuFont.bold());
        cta.setTextColor(Color.WHITE);
        cta.setGravity(Gravity.CENTER);
        cta.setBackground(round(accent, dp(18)));
        cta.setOnClickListener(v -> send());
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, dp(52));
        cl.topMargin = dp(8);
        sheet.addView(cta, cl);
        paintCta();

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, wi) -> {
            int nav = SafeArea.of(wi).bottom;
            int ime = wi.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            sheet.setPadding(dp(16), 0, dp(16), dp(16) + Math.max(nav, ime));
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
        new ChatRepository().cachedChats(new ChatRepository.ChatsCallback() {
            @Override public void onSuccess(List<Chat> chats) {
                people.clear();
                for (Chat c : chats) {
                    if (!"private".equals(c.getType()) || c.getPartnerId() == null) continue;
                    if (exclude.contains(c.getPartnerId())) continue;
                    people.add(c);
                }
                fill();
            }
            @Override public void onError(String message) { fill(); }
        });
    }

    private void fill() {
        if (list == null) return;
        list.removeAllViews();
        int n = 0;
        for (Chat c : people) {
            String name = c.getName() != null ? c.getName() : "";
            if (!query.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(query)) continue;
            list.addView(row(c));
            n++;
        }
        if (n == 0) {
            TextView t = new TextView(a);
            t.setText(people.isEmpty() ? L.t("Немає кого додати — спершу напишіть людині в особисті") : L.t("Нікого не знайдено"));
            t.setTextColor(a.getColor(R.color.lu_text_hint));
            t.setTextSize(13.5f);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(12), dp(28), dp(12), dp(28));
            list.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private View row(Chat c) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(6), dp(7), dp(6), dp(7));
        r.setBackgroundResource(android.R.drawable.list_selector_background);
        ImageView av = new ImageView(a);
        if (c.getAvatarUrl() != null && !c.getAvatarUrl().isEmpty()) {
            Glide.with(a).load(Img.avatar(c.getAvatarUrl()))
                    .placeholder(LetterAvatar.of(c.getName())).error(LetterAvatar.of(c.getName())).transform(AvatarCrop.get()).into(av);
        } else {
            av.setImageDrawable(LetterAvatar.of(c.getName()));
        }
        r.addView(av, new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView n = new TextView(a);
        n.setText(c.getName());
        n.setTextSize(15);
        n.setTypeface(LuFont.semibold());
        n.setTextColor(a.getColor(R.color.lu_text_primary));
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1f);
        nl.setMarginStart(dp(12));
        r.addView(n, nl);
        ImageView check = new ImageView(a);
        check.setPadding(dp(4), dp(4), dp(4), dp(4));
        r.addView(check, new LinearLayout.LayoutParams(dp(24), dp(24)));
        Runnable paint = () -> {
            boolean on = picked.containsKey(c.getPartnerId());
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            if (on) g.setColor(accent);
            else g.setStroke(dp(2), a.getColor(R.color.lu_text_hint));
            check.setBackground(g);
            check.setImageResource(on ? R.drawable.lu_ic_check : 0);
            check.setColorFilter(Color.WHITE);
        };
        paint.run();
        r.setOnClickListener(v -> {
            if (picked.containsKey(c.getPartnerId())) picked.remove(c.getPartnerId());
            else picked.put(c.getPartnerId(), c);
            paint.run();
            paintCta();
        });
        return r;
    }

    private void paintCta() {
        int n = picked.size();
        cta.setText(n == 0 ? L.t("Оберіть людей") : L.t("Додати") + " (" + n + ")");
        cta.setAlpha(n == 0 ? 0.5f : 1f);
        cta.setEnabled(n > 0);
    }

    private void send() {
        if (sending || picked.isEmpty()) return;
        sending = true;
        cta.setText("…");
        new ChatRepository().addMembers(chatId, new ArrayList<>(picked.keySet()), new ChatRepository.ActionCallback() {
            @Override public void onSuccess() {
                Toast.makeText(a, L.t("Додано"), Toast.LENGTH_SHORT).show();
                close();
                if (done != null) done.run();
            }
            @Override public void onError(String message) {
                sending = false;
                paintCta();
                Toast.makeText(a, L.t("Не вдалося. Спробуйте ще раз."), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void close() {
        if (closing || root == null) return;
        closing = true;
        if (back != null) back.remove();
        View f = a.getCurrentFocus();
        InputMethodManager imm = (InputMethodManager) a.getSystemService(Activity.INPUT_METHOD_SERVICE);
        if (f != null && imm != null) imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
        dim.animate().alpha(0f).setDuration(Motion.NORMAL).start();
        sheet.animate().translationY(sheet.getHeight()).setDuration(Motion.NORMAL).setInterpolator(EASE).withEndAction(() -> {
            ViewGroup p = (ViewGroup) root.getParent();
            if (p != null) p.removeView(root);
            root = null;
        }).start();
    }
}
