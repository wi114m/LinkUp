package com.linkup.linkupmobile.ui.chat;

import android.view.ViewOutlineProvider;
import android.graphics.Outline;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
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
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.linkup.linkupmobile.utils.LetterAvatar;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.ContentFormat;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.ui.adapters.MessageAdapter;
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
import java.util.function.Consumer;

/**
 * Пересилання (як у Telegram): шторка зі списком чатів і пошуком, можна обрати кілька;
 * повідомлення йде з тим самим вмістом і позначкою «Переслано від <автор оригіналу>».
 */
public final class ForwardSheet {

    private static final Interpolator SOFT = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final Interpolator SPRING = Motion.POP;

    /** Чи можна переслати це повідомлення (тимчасові, дзвінки, секретні й службові — ні). */
    public static boolean canForward(Message m) {
        if (m == null || m.getId() == null || m.getId().startsWith("temp_")) return false;
        String raw = m.getRaw() != null ? m.getRaw() : m.getContent();
        boolean has = (raw != null && !raw.trim().isEmpty()) || m.getImageUrl() != null;
        if (!has) return false;
        return raw == null || !(raw.startsWith("CALL:") || raw.startsWith("E2E:") || raw.startsWith("SECRET_TTL:"));
    }

    public static void show(Activity a, Message m, String myId, String myName) {
        if (!canForward(m)) return;
        new ForwardSheet(a, m, myId, myName).open();
    }

    /** Кілька повідомлень разом (вибрані в чаті) — у кожен чат по черзі, у тому ж порядку. */
    public static void show(Activity a, List<Message> ms, String myId, String myName) {
        List<Message> ok = new ArrayList<>();
        for (Message m : ms) if (canForward(m)) ok.add(m);
        if (ok.isEmpty()) return;
        ForwardSheet f = new ForwardSheet(a, ok.get(0), myId, myName);
        f.msgs.clear();
        f.msgs.addAll(ok);
        f.open();
    }

    private final Activity a;
    private final Message msg;
    private final List<Message> msgs = new ArrayList<>();
    private final String myId, myName;
    private final float d;
    private final int accent;
    private final ChatRepository repo = new ChatRepository();
    private final List<Chat> all = new ArrayList<>();
    private final List<Chat> shown = new ArrayList<>();
    private final Map<String, Chat> selected = new LinkedHashMap<>();
    private FrameLayout root, sheet;
    private View dim;
    private TextView cta, empty;
    private ProgressBar ctaProgress;
    private View ctaBox;
    private RecyclerView list;
    private String query = "";
    private boolean closing, sending;
    private OnBackPressedCallback back;

    private ForwardSheet(Activity a, Message m, String myId, String myName) {
        this.a = a;
        this.msg = m;
        this.msgs.add(m);
        this.myId = myId;
        this.myName = myName;
        this.d = a.getResources().getDisplayMetrics().density;
        this.accent = LuTheme.accent(a);
    }

    private int dp(float v) { return Math.round(v * d); }

    private TextView text(String s, float size, int colorRes, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(a.getColor(colorRes));
        if (bold) t.setTypeface(LuFont.bold());
        return t;
    }

    private static GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }

    // Побудова

    private void open() {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        root = new FrameLayout(a);
        root.setClickable(true);
        dim = new View(a);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        dim.setOnClickListener(v -> close());
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        Glass.backdrop(dim, 0.45f); // під шторкою — розмитий екран

        sheet = new FrameLayout(a);
        GradientDrawable sbg = new GradientDrawable();
        float r = dp(30);
        sbg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sbg.setColor(a.getColor(R.color.lu_bg_solid));
        sheet.setBackground(Glass.frost(a, sbg));
        sheet.setElevation(dp(24));
        sheet.setClickable(true);
        sheet.setClipToOutline(true);
        int H = decor.getHeight() > 0 ? decor.getHeight() : a.getResources().getDisplayMetrics().heightPixels;
        root.addView(sheet, new FrameLayout.LayoutParams(-1, Math.round(H * 0.78f), Gravity.BOTTOM));

        View glow = new View(a);
        glow.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{ColorUtils.setAlphaComponent(accent, 0x24), Color.TRANSPARENT}));
        sheet.addView(glow, new FrameLayout.LayoutParams(-1, dp(220)));

        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        sheet.addView(body, new FrameLayout.LayoutParams(-1, -1));

        View grab = new View(a);
        grab.setBackground(round(a.getColor(R.color.lu_k_1f), dp(3)));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(40), dp(5));
        gl.gravity = Gravity.CENTER_HORIZONTAL;
        gl.topMargin = dp(10);
        body.addView(grab, gl);

        // Заголовок і що пересилаємо
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(20), dp(14), dp(14), dp(6));
        FrameLayout tile = new FrameLayout(a);
        tile.setBackground(round(ColorUtils.setAlphaComponent(accent, 0x22), dp(15)));
        ImageView ti = new ImageView(a);
        ti.setImageResource(R.drawable.lu_ic_forward);
        ti.setColorFilter(accent);
        tile.addView(ti, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        head.addView(tile, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout ht = new LinearLayout(a);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.addView(text(L.t("Переслати"), 19, R.color.lu_text_primary, true));
        TextView what = text(msgs.size() > 1 ? L.t("Повідомлень:") + " " + msgs.size() : MessageAdapter.quoteText(msg),
                12.5f, R.color.lu_text_secondary, false);
        what.setSingleLine(true);
        what.setEllipsize(TextUtils.TruncateAt.END);
        ht.addView(what);
        LinearLayout.LayoutParams htl = new LinearLayout.LayoutParams(0, -2, 1f);
        htl.setMarginStart(dp(13));
        head.addView(ht, htl);
        ImageView x = new ImageView(a);
        x.setImageResource(R.drawable.lu_ic_close_dark);
        x.setPadding(dp(9), dp(9), dp(9), dp(9));
        x.setContentDescription(L.t("Закрити"));
        x.setOnClickListener(v -> close());
        head.addView(x, new LinearLayout.LayoutParams(dp(40), dp(40)));
        body.addView(head);

        // Пошук
        LinearLayout sr = new LinearLayout(a);
        sr.setGravity(Gravity.CENTER_VERTICAL);
        sr.setBackgroundResource(R.drawable.lu_input_field);
        sr.setPadding(dp(16), 0, dp(12), 0);
        ImageView si = new ImageView(a);
        si.setImageResource(R.drawable.lu_ic_search);
        si.setColorFilter(a.getColor(R.color.lu_text_muted));
        sr.addView(si, new LinearLayout.LayoutParams(dp(19), dp(19)));
        EditText search = new EditText(a, null, 0, R.style.LuEditField_Code);
        search.setBackground(null);
        search.setPadding(dp(10), 0, 0, 0);
        search.setSingleLine(true);
        search.setHint(L.t("Пошук чату"));
        search.setOnFocusChangeListener((v, f) -> sr.setActivated(f));
        sr.addView(search, new LinearLayout.LayoutParams(0, dp(50), 1f));
        LinearLayout.LayoutParams srl = new LinearLayout.LayoutParams(-1, dp(50));
        srl.setMargins(dp(20), dp(8), dp(20), dp(6));
        body.addView(sr, srl);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                query = e.toString().trim().toLowerCase(Locale.ROOT);
                filter();
            }
        });

        // Список
        FrameLayout listBox = new FrameLayout(a);
        list = new RecyclerView(a);
        list.setLayoutManager(new LinearLayoutManager(a));
        list.setItemAnimator(null);
        list.setClipToPadding(false);
        list.setPadding(0, dp(4), 0, dp(96));
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setAdapter(adapter);
        listBox.addView(list, new FrameLayout.LayoutParams(-1, -1));
        empty = text(L.t("Завантажуємо чати…"), 13.5f, R.color.lu_text_muted, false);
        empty.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams el = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        el.topMargin = dp(48);
        listBox.addView(empty, el);
        body.addView(listBox, new LinearLayout.LayoutParams(-1, 0, 1f));

        // Кнопка внизу: з'являється, коли щось обрано
        FrameLayout cb = new FrameLayout(a);
        cb.setBackgroundResource(R.drawable.lu_btn_cta);
        cb.setElevation(dp(8));
        cta = text("", 15.5f, R.color.lu_g_ff, true);
        cta.setTextColor(Color.WHITE);
        cta.setGravity(Gravity.CENTER);
        cb.addView(cta, new FrameLayout.LayoutParams(-1, -1));
        ctaProgress = new ProgressBar(a);
        ctaProgress.setIndeterminateTintList(ColorStateList.valueOf(Color.WHITE));
        ctaProgress.setVisibility(View.GONE);
        cb.addView(ctaProgress, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-1, dp(54), Gravity.BOTTOM);
        cl.setMargins(dp(20), 0, dp(20), dp(18));
        sheet.addView(cb, cl);
        cb.setOnClickListener(v -> send());
        ctaBox = cb;
        ctaBox.setVisibility(View.INVISIBLE);

        // Відступ під навігацію і клавіатуру
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, wi) -> {
            int nav = SafeArea.of(wi).bottom;
            int ime = wi.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            ((FrameLayout.LayoutParams) cb.getLayoutParams()).bottomMargin = dp(18) + Math.max(nav, ime);
            cb.requestLayout();
            list.setPadding(0, dp(4), 0, dp(96) + Math.max(nav, ime));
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
        sheet.animate().translationY(0f).setDuration(Perf.isLowEnd(a) ? 320 : 460).setInterpolator(SOFT).start();
        load();
    }

    // Дані

    private void load() {
        repo.cachedChats(new ChatRepository.ChatsCallback() {
            @Override public void onSuccess(List<Chat> chats) { if (all.isEmpty()) setChats(chats); }
            @Override public void onError(String e) { }
        });
        repo.getUserChats(myId, new ChatRepository.ChatsCallback() {
            @Override public void onSuccess(List<Chat> chats) { setChats(chats); }
            @Override public void onError(String e) {
                if (all.isEmpty() && empty != null) empty.setText(L.t("Не вдалося завантажити чати"));
            }
        });
    }

    private void setChats(List<Chat> chats) {
        if (root == null || chats == null) return;
        all.clear();
        for (Chat c : chats) if (c.getId() != null) all.add(c);
        filter();
    }

    private String name(Chat c) {
        return "notes".equals(c.getType()) ? L.t("Мої нотатки") : (c.getName() != null ? c.getName() : L.t("Чат"));
    }

    private void filter() {
        shown.clear();
        for (Chat c : all) if (query.isEmpty() || name(c).toLowerCase(Locale.ROOT).contains(query)) shown.add(c);
        adapter.notifyDataSetChanged();
        empty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        if (shown.isEmpty()) empty.setText(all.isEmpty() ? L.t("Завантажуємо чати…") : L.t("Нічого не знайдено"));
    }

    // Рядки

    private final class Row extends RecyclerView.ViewHolder {
        final ImageView avatar;
        final TextView letter, title, sub;
        final FrameLayout check;

        Row(LinearLayout v) {
            super(v);
            v.setGravity(Gravity.CENTER_VERTICAL);
            v.setPadding(dp(16), dp(8), dp(20), dp(8));
            v.setMinimumHeight(dp(64));
            v.setBackgroundResource(android.R.drawable.list_selector_background);
            FrameLayout av = new FrameLayout(a);
            avatar = new ImageView(a);
            av.addView(avatar, new FrameLayout.LayoutParams(-1, -1));
            letter = text("", 17, R.color.lu_g_ff, true);
            letter.setTextColor(Color.WHITE);
            letter.setGravity(Gravity.CENTER);
            av.addView(letter, new FrameLayout.LayoutParams(-1, -1));
            v.addView(av, new LinearLayout.LayoutParams(dp(46), dp(46)));
            LinearLayout t = new LinearLayout(a);
            t.setOrientation(LinearLayout.VERTICAL);
            title = text("", 15, R.color.lu_text_primary, true);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            t.addView(title);
            sub = text("", 12.5f, R.color.lu_text_secondary, false);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            t.addView(sub);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.setMarginStart(dp(13));
            tl.setMarginEnd(dp(10));
            v.addView(t, tl);
            check = new FrameLayout(a);
            ImageView mark = new ImageView(a);
            mark.setImageResource(R.drawable.lu_ic_check);
            mark.setColorFilter(Color.WHITE);
            check.addView(mark, new FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER));
            v.addView(check, new LinearLayout.LayoutParams(dp(26), dp(26)));
        }

        void paint(boolean on) {
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            if (on) g.setColor(accent);
            else g.setStroke(dp(2), a.getColor(R.color.lu_k_1f));
            check.setBackground(g);
            check.getChildAt(0).setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private final RecyclerView.Adapter<Row> adapter = new RecyclerView.Adapter<Row>() {
        @NonNull
        @Override
        public Row onCreateViewHolder(@NonNull ViewGroup p, int type) {
            LinearLayout v = new LinearLayout(a);
            v.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new Row(v);
        }

        @Override
        public void onBindViewHolder(@NonNull Row h, int pos) {
            Chat c = shown.get(pos);
            String n = name(c);
            h.title.setText(n);
            String type = c.getType();
            h.sub.setText("group".equals(type) ? L.t("Група") : "channel".equals(type) ? L.t("Канал")
                    : "notes".equals(type) ? L.t("Збережене для себе") : L.t("Особистий чат"));
            String url = c.getAvatarUrl();
            h.avatar.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), v.getWidth() * 0.3f); }
            });
            h.avatar.setClipToOutline(true); // значок нотаток — квадрат, кути як у решти
            if (url != null && !url.isEmpty() && !"notes".equals(type)) {
                h.letter.setVisibility(View.GONE);
                Glide.with(a).load(Img.avatar(url)).placeholder(LetterAvatar.of(n)).error(LetterAvatar.of(n)).transform(AvatarCrop.get()).into(h.avatar);
            } else {
                Glide.with(a).clear(h.avatar);
                h.letter.setVisibility(View.GONE);
                if ("notes".equals(type)) h.avatar.setImageResource(R.drawable.lu_avatar_notes_sq);
                else h.avatar.setImageDrawable(LetterAvatar.of(n));
            }
            h.paint(selected.containsKey(c.getId()));
            h.itemView.setOnClickListener(v -> {
                if (sending) return;
                boolean on = !selected.containsKey(c.getId());
                if (on) selected.put(c.getId(), c);
                else selected.remove(c.getId());
                h.paint(on);
                h.check.setScaleX(0.5f);
                h.check.setScaleY(0.5f);
                h.check.animate().scaleX(1f).scaleY(1f).setDuration(Motion.SLOW).setInterpolator(SPRING).start();
                updateCta();
            });
        }

        @Override
        public int getItemCount() { return shown.size(); }
    };

    private void updateCta() {
        int n = selected.size();
        cta.setText(n <= 1 ? L.t("Надіслати") : L.t("Надіслати") + " · " + n);
        boolean show = n > 0;
        if (show && ctaBox.getVisibility() != View.VISIBLE) {
            ctaBox.setVisibility(View.VISIBLE);
            ctaBox.setTranslationY(dp(90));
            ctaBox.animate().translationY(0f).setDuration(Motion.SLOW).setInterpolator(SPRING).start();
        } else if (!show && ctaBox.getVisibility() == View.VISIBLE) {
            ctaBox.animate().translationY(dp(90)).setDuration(Motion.NORMAL).setInterpolator(EASE)
                    .withEndAction(() -> ctaBox.setVisibility(View.INVISIBLE)).start();
        }
    }

    // Надсилання

    private void send() {
        if (sending || selected.isEmpty()) return;
        sending = true;
        cta.setVisibility(View.INVISIBLE);
        ctaProgress.setVisibility(View.VISIBLE);
        final List<Chat> targets = new ArrayList<>(selected.values());
        final int[] left = {targets.size()}, ok = {0};
        final String[] err = {null};
        for (Chat c : targets) {
            forwardFrom(c.getId(), 0, new boolean[]{false}, () -> { ok[0]++; doneOne(left, ok, targets.size(), err); },
                    e -> { err[0] = e; doneOne(left, ok, targets.size(), err); });
        }
    }

    private void doneOne(int[] left, int[] ok, int total, String[] err) {
        if (--left[0] > 0) return;
        EdgeClient.main(() -> finish(ok[0], total, err[0]));
    }

    /** Повідомлення i і далі — в один чат, по черзі (порядок зберігається). */
    private void forwardFrom(String chatId, int i, boolean[] anyOk, Runnable ok, Consumer<String> fail) {
        if (i >= msgs.size()) { if (anyOk[0]) ok.run(); else fail.accept(null); return; }
        Message m = msgs.get(i);
        String raw = m.getRaw() != null ? m.getRaw()
                : (m.getImageUrl() != null ? ContentFormat.image(m.getImageUrl(), "photo.jpg") : m.getContent());
        // автор оригіналу: якщо вже переслане — той самий, інакше відправник
        String fromId = m.isForwarded() ? m.getForwardFromId() : m.getSenderId();
        String fromName = m.isForwarded() ? m.getForwardFromName()
                : (m.getSenderId() != null && m.getSenderId().equals(myId) ? myName : m.getSenderName());
        // зашифроване ім'я (старі дані) не показуємо — краще «Користувач»
        final String fromNameSafe = fromName != null && !MessageAdapter.looksEncrypted(fromName) ? fromName : null;
        repo.forward(chatId, raw, fromId, fromNameSafe, new ChatRepository.SendMessageCallback() {
            @Override public void onSuccess() { anyOk[0] = true; forwardFrom(chatId, i + 1, anyOk, ok, fail); }
            @Override public void onError(String message) {
                if (i == msgs.size() - 1 && !anyOk[0]) fail.accept(message);
                else forwardFrom(chatId, i + 1, anyOk, ok, fail);
            }
        });
    }

    private void finish(int ok, int total, String err) {
        sending = false;
        if (ok == 0) {
            cta.setVisibility(View.VISIBLE);
            ctaProgress.setVisibility(View.GONE);
            Toast.makeText(a, err != null ? err : L.t("Не вдалося переслати"), Toast.LENGTH_SHORT).show();
            return;
        }
        String t = ok == total ? (total == 1 ? L.t("Переслано") : L.t("Переслано") + " · " + total)
                : L.t("Переслано не в усі чати") + " (" + ok + "/" + total + ")";
        Toast.makeText(a, t, Toast.LENGTH_SHORT).show();
        close();
    }

    private void close() {
        if (closing || root == null) return;
        closing = true;
        if (back != null) back.remove();
        View f = a.getCurrentFocus();
        if (f != null) {
            InputMethodManager imm = (InputMethodManager) a.getSystemService(Activity.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
        }
        dim.animate().alpha(0f).setDuration(Motion.NORMAL).start();
        sheet.animate().translationY(sheet.getHeight()).setDuration(Motion.NORMAL).setInterpolator(EASE).withEndAction(() -> {
            ViewGroup p = (ViewGroup) root.getParent();
            if (p != null) p.removeView(root);
            root = null;
        }).start();
    }
}
