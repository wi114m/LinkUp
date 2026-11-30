package com.linkup.linkupmobile.ui.chat;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.constraintlayout.widget.ConstraintLayout;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.MediaInfo;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Пошук у чаті: рядок у шапці («✕ · поле · 3 з 12 · ↑ ↓»), збіги підсвічуються в бульбашках,
 * стрілки стрибають між ними (від найновішого до старіших).
 * Шукаємо по вже завантаженому; якщо в ньому нічого (або дійшли до найстарішого збігу),
 * один раз довантажуємо всю історію — це той самий запит, що й при прокручуванні до верху.
 */
final class ChatSearch {

    interface Host {
        List<Message> messages();
        void jumpTo(int position);
        void highlight(String query);
        boolean fullHistory();
        /** Довантажити всю історію; done — коли список оновився (або не вдалося). */
        void loadHistory(Runnable done);
    }

    private final Context c;
    private final ConstraintLayout header;
    private final Host host;
    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout bar;
    private EditText field;
    private TextView count;
    private ImageView up, down;
    private final List<Integer> hits = new ArrayList<>(); // позиції, від найновішої
    private int cur = -1;
    private String query = "";
    private boolean open, loading;

    ChatSearch(ConstraintLayout header, Host host) {
        this.c = header.getContext();
        this.header = header;
        this.host = host;
    }

    boolean isOpen() { return open; }

    private int dp(float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    void open() {
        if (open) return;
        open = true;
        if (bar == null) build();
        HeaderBar.swap(header, bar, true);
        field.setText("");
        render();
        field.requestFocus();
        field.postDelayed(() -> {
            InputMethodManager imm = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && open) imm.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
        }, 120);
    }

    void close() {
        if (!open) return;
        open = false;
        h.removeCallbacksAndMessages(null);
        InputMethodManager imm = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(field.getWindowToken(), 0);
        field.clearFocus();
        query = "";
        hits.clear();
        cur = -1;
        host.highlight(null);
        HeaderBar.swap(header, bar, false);
    }

    private void build() {
        bar = HeaderBar.create(header, R.id.avatarWrapper);
        bar.addView(HeaderBar.icon(c, R.drawable.lu_ic_close, 0, L.t("Закрити"), v -> close()));

        field = new EditText(c);
        field.setHint(L.t("Пошук у чаті"));
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        field.setTextSize(16);
        field.setTypeface(LuFont.semibold());
        field.setTextColor(c.getColor(R.color.lu_text_primary));
        field.setHintTextColor(c.getColor(R.color.lu_text_hint));
        field.setBackgroundResource(R.drawable.lu_search_field);
        field.setPadding(dp(16), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(0, dp(42), 1f);
        fl.setMarginStart(dp(8));
        bar.addView(field, fl);
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int n) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int n) { }
            @Override public void afterTextChanged(Editable e) {
                h.removeCallbacksAndMessages(null);
                h.postDelayed(() -> run(e.toString().trim(), true), 220);
            }
        });
        field.setOnEditorActionListener((v, id, ev) -> {
            InputMethodManager imm = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(field.getWindowToken(), 0);
            return true;
        });

        count = new TextView(c);
        count.setTextSize(12.5f);
        count.setTypeface(LuFont.bold());
        count.setTextColor(c.getColor(R.color.lu_text_secondary));
        count.setGravity(Gravity.CENTER);
        count.setMinWidth(dp(44));
        count.setPadding(dp(6), 0, dp(2), 0);
        bar.addView(count, new LinearLayout.LayoutParams(-2, -2));

        up = HeaderBar.icon(c, R.drawable.lu_ic_arrow_down, 180, L.t("Старіший збіг"), v -> step(+1));
        down = HeaderBar.icon(c, R.drawable.lu_ic_arrow_down, 0, L.t("Новіший збіг"), v -> step(-1));
        up.setBackground(null);
        down.setBackground(null);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(dp(36), dp(40));
        bar.addView(up, al);
        bar.addView(down, new LinearLayout.LayoutParams(dp(36), dp(40)));
    }

    /** Що шукаємо в повідомленні: текст, підпис фото/відео, назву файлу. */
    private static String hay(Message m) {
        MediaInfo mi = MediaInfo.parse(m.getRaw());
        switch (mi.type) {
            case TEXT: return m.getImageUrl() == null ? m.getContent() : null;
            case IMAGE:
            case VIDEO: return mi.caption;
            case FILE:
            case AUDIO: return mi.name;
            default: return null;
        }
    }

    private void run(String q, boolean jump) {
        if (!open) return;
        query = q;
        hits.clear();
        cur = -1;
        host.highlight(q.isEmpty() ? null : q);
        if (q.isEmpty()) { render(); return; }
        String needle = q.toLowerCase(Locale.ROOT);
        List<Message> list = host.messages();
        for (int i = list.size() - 1; i >= 0; i--) {
            String t = hay(list.get(i));
            if (t != null && t.toLowerCase(Locale.ROOT).contains(needle)) hits.add(i);
        }
        if (hits.isEmpty() && !host.fullHistory() && !loading) { // у завантаженому немає — шукаємо в усій історії
            loading = true;
            render();
            host.loadHistory(() -> { loading = false; if (open && q.equals(query)) run(q, jump); });
            return;
        }
        if (!hits.isEmpty()) {
            cur = 0;
            if (jump) host.jumpTo(hits.get(0));
        }
        render();
    }

    /** +1 — до старішого збігу, −1 — до новішого. */
    private void step(int dir) {
        if (hits.isEmpty()) return;
        int next = cur + dir;
        if (next >= hits.size()) {
            if (!host.fullHistory() && !loading) { // старіших немає в завантаженому — довантажуємо історію
                loading = true;
                render();
                final String q = query;
                final int was = hits.size();
                host.loadHistory(() -> {
                    loading = false;
                    if (!open || !q.equals(query)) return;
                    run(q, false);
                    if (hits.size() > was) { cur = was; host.jumpTo(hits.get(cur)); }
                    else if (!hits.isEmpty()) { cur = hits.size() - 1; host.jumpTo(hits.get(cur)); }
                    render();
                });
            }
            return;
        }
        if (next < 0) return;
        cur = next;
        host.jumpTo(hits.get(cur));
        render();
    }

    private void render() {
        if (count == null) return;
        if (loading) count.setText("…");
        else if (query.isEmpty()) count.setText("");
        else if (hits.isEmpty()) count.setText("0");
        else count.setText((cur + 1) + "/" + hits.size());
        boolean older = !hits.isEmpty() && (cur < hits.size() - 1 || !host.fullHistory());
        boolean newer = cur > 0;
        up.setEnabled(older);
        down.setEnabled(newer);
        up.setAlpha(older ? 1f : 0.3f);
        down.setAlpha(newer ? 1f : 0.3f);
    }
}
