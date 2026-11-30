package com.linkup.linkupmobile.ui.share;

import android.content.ClipData;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.model.User;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.ui.chat.ChatActivity;
import com.linkup.linkupmobile.utils.ChatShortcuts;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * «Поділитися → LinkUp» з будь-якого застосунку: текст, посилання, фото, відео, аудіо, файли.
 * Вибір чату (або одразу чат, якщо людина тапнула його в системному меню — Direct Share),
 * далі відкривається сам чат: текст — у полі вводу, вкладення надсилаються.
 */
public class ShareActivity extends AppCompatActivity {

    private final List<Chat> all = new ArrayList<>();
    private final List<Chat> shown = new ArrayList<>();
    private Rows adapter;
    private String query = "";
    private String text;
    private final ArrayList<Uri> uris = new ArrayList<>();
    private User me;
    private boolean done;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        com.linkup.linkupmobile.utils.EdgeToEdge.apply(this);
        super.onCreate(savedInstanceState);
        SessionManager sm = new SessionManager(this);
        me = sm.isLoggedIn() ? sm.getCurrentUser() : null;
        if (me == null) {
            Toast.makeText(this, L.t("Спершу увійдіть у LinkUp"), Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, com.linkup.linkupmobile.ui.auth.WelcomeActivity.class));
            finish();
            return;
        }
        readPayload(getIntent());
        if (text == null && uris.isEmpty()) { finish(); return; }

        // Тапнули чат прямо в меню «Поділитися» — вибір не потрібен
        String direct = ChatShortcuts.chatIdOf(getIntent().getStringExtra(ShortcutManagerCompat.EXTRA_SHORTCUT_ID));
        build();
        load(direct);
    }

    private void readPayload(Intent in) {
        String action = in.getAction();
        CharSequence t = in.getCharSequenceExtra(Intent.EXTRA_TEXT);
        String subject = in.getStringExtra(Intent.EXTRA_SUBJECT);
        if (t != null && t.length() > 0) text = (subject != null && !subject.isEmpty() && !t.toString().contains(subject) ? subject + "\n" : "") + t;
        if (Intent.ACTION_SEND.equals(action)) {
            Uri u = stream(in);
            if (u != null) uris.add(u);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> list = Build.VERSION.SDK_INT >= 33
                    ? in.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri.class)
                    : legacyList(in);
            if (list != null) for (Uri u : list) if (u != null) uris.add(u);
        }
        while (uris.size() > 10) uris.remove(uris.size() - 1);
    }

    @SuppressWarnings("deprecation")
    private static ArrayList<Uri> legacyList(Intent in) { return in.getParcelableArrayListExtra(Intent.EXTRA_STREAM); }

    @SuppressWarnings("deprecation")
    private static Uri stream(Intent in) {
        return Build.VERSION.SDK_INT >= 33 ? in.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class) : in.getParcelableExtra(Intent.EXTRA_STREAM);
    }

    // ═════════════ Розмітка ═════════════

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void build() {
        int accent = LuTheme.accent(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(getColor(R.color.lu_bg_solid));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(10), dp(8), dp(16), dp(6));
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.lu_ic_back);
        back.setColorFilter(getColor(R.color.lu_text_primary));
        back.setPadding(dp(12), dp(12), dp(12), dp(12));
        back.setContentDescription(L.t("Назад"));
        back.setOnClickListener(v -> finish());
        head.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(6), 0, 0, 0);
        TextView title = new TextView(this);
        title.setText(L.t("Надіслати в…"));
        title.setTextSize(22);
        title.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        title.setTextColor(getColor(R.color.lu_text_primary));
        titles.addView(title);
        TextView sub = new TextView(this);
        sub.setText(describe());
        sub.setTextSize(13.5f);
        sub.setTextColor(getColor(R.color.lu_text_secondary));
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(sub);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(head);

        EditText search = new EditText(this);
        search.setHint(L.t("Знайти чат"));
        search.setSingleLine(true);
        search.setTextSize(15.5f);
        search.setTextColor(getColor(R.color.lu_text_primary));
        search.setHintTextColor(getColor(R.color.lu_text_hint));
        search.setPadding(dp(18), 0, dp(18), 0);
        GradientDrawable sb = new GradientDrawable();
        sb.setCornerRadius(dp(24));
        sb.setColor(getColor(R.color.lu_card));
        sb.setStroke(Math.max(1, dp(1)), getColor(R.color.lu_card_edge));
        search.setBackground(sb);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { query = s.toString().trim().toLowerCase(Locale.ROOT); filter(); }
        });
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, dp(48));
        sl.setMargins(dp(16), dp(6), dp(16), dp(8));
        col.addView(search, sl);

        RecyclerView list = new RecyclerView(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setClipToPadding(false);
        adapter = new Rows();
        list.setAdapter(adapter);
        col.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));

        setContentView(root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, wi) -> {
            Insets b = com.linkup.linkupmobile.utils.SafeArea.of(wi);
            col.setPadding(b.left, b.top, b.right, 0);
            list.setPadding(0, 0, 0, b.bottom + dp(12));
            return wi;
        });
    }

    private String describe() {
        if (uris.isEmpty()) return text != null ? text.replace('\n', ' ') : "";
        int img = 0, vid = 0, other = 0;
        for (Uri u : uris) {
            String m = getContentResolver().getType(u);
            if (m == null) other++;
            else if (m.startsWith("image/")) img++;
            else if (m.startsWith("video/")) vid++;
            else other++;
        }
        List<String> parts = new ArrayList<>();
        if (img > 0) parts.add(img + " " + L.t("фото"));
        if (vid > 0) parts.add(vid + " " + L.t("відео"));
        if (other > 0) parts.add(other + " " + L.t("файлів"));
        return TextUtils.join(", ", parts);
    }

    // ═════════════ Чати ═════════════

    private void load(String direct) {
        ChatRepository repo = new ChatRepository();
        repo.cachedChats(new ChatRepository.ChatsCallback() {
            @Override public void onSuccess(List<Chat> chats) {
                if (isFinishing() || chats == null) return;
                if (all.isEmpty()) { all.addAll(chats); filter(); }
                if (direct != null) tryDirect(direct);
            }
            @Override public void onError(String message) { }
        });
        repo.getUserChats(me.getId(), new ChatRepository.ChatsCallback() {
            @Override public void onSuccess(List<Chat> chats) {
                if (isFinishing() || chats == null) return;
                all.clear();
                all.addAll(chats);
                filter();
                if (direct != null && !tryDirect(direct)) openById(direct);
            }
            @Override public void onError(String message) {
                if (direct != null && !done) openById(direct);
            }
        });
    }

    private boolean tryDirect(String id) {
        if (done) return true;
        for (Chat c : all) if (id.equals(c.getId())) { open(c); return true; }
        return false;
    }

    private void filter() {
        shown.clear();
        for (Chat c : all) {
            if (c.isSystem()) continue;
            String n = c.getName() != null ? c.getName().toLowerCase(Locale.ROOT) : "";
            if (query.isEmpty() || n.contains(query)) shown.add(c);
        }
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void open(Chat chat) {
        if (done) return;
        done = true;
        Intent i = new Intent(this, ChatActivity.class);
        i.putExtra("CHAT_ID", chat.getId());
        i.putExtra("CHAT_NAME", "notes".equals(chat.getType()) ? L.t("Мої нотатки") : chat.getName());
        i.putExtra("CHAT_AVATAR", chat.getAvatarUrl());
        i.putExtra("CURRENT_USER_ID", me.getId());
        i.putExtra("CHAT_TYPE", chat.getType() != null ? chat.getType() : "private");
        i.putExtra("CHAT_SYSTEM", chat.isSystem());
        if (chat.getPartnerId() != null) i.putExtra("OTHER_USER_ID", chat.getPartnerId());
        attach(i);
        startActivity(i);
        finish();
    }

    /** Чату немає в списку (новий / ще не завантажився) — відкриваємо за id. */
    private void openById(String id) {
        if (done) return;
        done = true;
        Intent i = new Intent(this, ChatActivity.class);
        i.putExtra("CHAT_ID", id);
        i.putExtra("CURRENT_USER_ID", me.getId());
        attach(i);
        startActivity(i);
        finish();
    }

    /** Що ділимось — чату; доступ до файлів передаємо разом із ним. */
    private void attach(Intent i) {
        if (text != null) i.putExtra(ChatActivity.EXTRA_SHARE_TEXT, text);
        if (!uris.isEmpty()) {
            i.putParcelableArrayListExtra(ChatActivity.EXTRA_SHARE_URIS, uris);
            ClipData clip = ClipData.newRawUri("LinkUp", uris.get(0));
            for (int k = 1; k < uris.size(); k++) clip.addItem(new ClipData.Item(uris.get(k)));
            i.setClipData(clip);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
    }

    private final class Rows extends RecyclerView.Adapter<Rows.H> {
        @NonNull @Override
        public H onCreateViewHolder(@NonNull ViewGroup p, int t) {
            LinearLayout row = new LinearLayout(ShareActivity.this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(18), dp(9), dp(18), dp(9));
            row.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            android.util.TypedValue tv = new android.util.TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            row.setBackgroundResource(tv.resourceId);
            FrameLayout av = new FrameLayout(ShareActivity.this);
            ImageView img = new ImageView(ShareActivity.this);
            av.addView(img, new FrameLayout.LayoutParams(-1, -1));
            TextView letter = new TextView(ShareActivity.this);
            letter.setGravity(Gravity.CENTER);
            letter.setTextSize(18);
            letter.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            letter.setTextColor(0xFFFFFFFF);
            av.addView(letter, new FrameLayout.LayoutParams(-1, -1));
            row.addView(av, new LinearLayout.LayoutParams(dp(48), dp(48)));
            LinearLayout tx = new LinearLayout(ShareActivity.this);
            tx.setOrientation(LinearLayout.VERTICAL);
            tx.setPadding(dp(14), 0, 0, 0);
            TextView name = new TextView(ShareActivity.this);
            name.setTextSize(16);
            name.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            name.setTextColor(getColor(R.color.lu_text_primary));
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            tx.addView(name);
            TextView kind = new TextView(ShareActivity.this);
            kind.setTextSize(13);
            kind.setTextColor(getColor(R.color.lu_text_secondary));
            kind.setSingleLine(true);
            tx.addView(kind);
            row.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
            return new H(row, img, letter, name, kind);
        }

        @Override
        public void onBindViewHolder(@NonNull H h, int pos) {
            Chat c = shown.get(pos);
            boolean notes = "notes".equals(c.getType());
            String n = notes ? L.t("Мої нотатки") : (c.getName() != null ? c.getName() : "");
            h.name.setText(n);
            String t = c.getType();
            h.kind.setText(notes ? L.t("Лише для вас") : "channel".equals(t) ? L.t("Канал") : c.isGroup() ? L.t("Група") : L.t("Особистий чат"));
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(LuTheme.accent(ShareActivity.this));
            h.letter.setBackground(g);
            if (c.getAvatarUrl() != null && !c.getAvatarUrl().isEmpty()) {
                h.letter.setVisibility(View.GONE);
                Glide.with(h.img).load(c.getAvatarUrl()).circleCrop().into(h.img);
            } else {
                Glide.with(h.img).clear(h.img);
                h.img.setImageDrawable(null);
                h.letter.setVisibility(View.VISIBLE);
                h.letter.setText(notes ? "📝" : n.isEmpty() ? "?" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT));
            }
            h.itemView.setOnClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) open(shown.get(p));
            });
        }

        @Override public int getItemCount() { return shown.size(); }

        final class H extends RecyclerView.ViewHolder {
            final ImageView img;
            final TextView letter, name, kind;
            H(View v, ImageView img, TextView letter, TextView name, TextView kind) {
                super(v);
                this.img = img;
                this.letter = letter;
                this.name = name;
                this.kind = kind;
            }
        }
    }
}
