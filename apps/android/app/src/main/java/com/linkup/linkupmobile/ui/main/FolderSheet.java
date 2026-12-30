package com.linkup.linkupmobile.ui.main;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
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
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.ui.custom.SheetFrame;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.ChatFolders;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;

import java.util.ArrayList;
import java.util.List;

/** Нова папка чатів або зміна наявної: назва, типи чатів, фільтри й окремі чати. */
final class FolderSheet extends SheetFrame {

    interface Host {
        void saved(ChatFolders.Folder f);
        void deleted(ChatFolders.Folder f);
    }

    /** folder == null — нова; preset — чат, який одразу в ній (або null). */
    static void show(Activity a, ChatFolders.Folder folder, List<Chat> chats, String preset, Host host) {
        new FolderSheet(a, folder, chats, preset, host).show();
    }

    private final ChatFolders.Folder f;
    private final boolean fresh;
    private final List<Chat> chats = new ArrayList<>();
    private final Host host;
    private EditText name;

    private FolderSheet(Activity a, ChatFolders.Folder folder, List<Chat> all, String preset, Host host) {
        super(a);
        fresh = folder == null;
        f = fresh ? new ChatFolders.Folder() : folder.copy();
        if (preset != null) f.chats.add(preset);
        this.host = host;
        // уже додані — згори, далі як у списку
        for (Chat c : all) if (c.getId() != null && !c.isArchived() && f.chats.contains(c.getId())) chats.add(c);
        for (Chat c : all) if (c.getId() != null && !c.isArchived() && !f.chats.contains(c.getId())) chats.add(c);
    }

    private void show() {
        LinearLayout top = new LinearLayout(a);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));

        name = field(L.t("Назва папки"), f.name, ChatFolders.MAX_NAME);
        name.setSingleLine(true);
        name.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int i, int i1, int i2) { }
            @Override public void onTextChanged(CharSequence s, int i, int i1, int i2) { check(); }
            @Override public void afterTextChanged(Editable s) { }
        });
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
        nl.topMargin = dp(8);
        top.addView(name, nl);

        top.addView(label(L.t("Додати всі чати")));
        LinearLayout types = new LinearLayout(a);
        type(types, "private", L.t("Особисті"));
        type(types, "group", L.t("Групи"));
        type(types, "channel", L.t("Канали"));
        top.addView(types);

        top.addView(label(L.t("Серед них показувати")));
        LinearLayout sw = new LinearLayout(a);
        sw.setOrientation(LinearLayout.VERTICAL);
        sw.setBackground(card(22));
        sw.addView(switchRow(L.t("Лише непрочитані"), null, f.unreadOnly, on -> f.unreadOnly = on));
        View line = new View(a);
        line.setBackgroundColor(a.getColor(R.color.lu_card_edge));
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
        ll.setMarginStart(dp(14));
        sw.addView(line, ll);
        sw.addView(switchRow(L.t("Без вимкнених сповіщень"), null, f.skipMuted, on -> f.skipMuted = on));
        top.addView(sw);

        if (!fresh) {
            TextView del = text(L.t("Видалити папку"), 15.5f, R.color.lu_error, true);
            del.setGravity(Gravity.CENTER);
            del.setPadding(0, dp(14), 0, dp(14));
            del.setBackground(card(22));
            del.setOnClickListener(v -> new AlertDialog.Builder(a)
                    .setTitle(L.t("Видалити папку") + "?")
                    .setMessage(L.t("Чати залишаться на місці."))
                    .setPositiveButton(L.t("Видалити"), (dlg, w) -> { close(); host.deleted(f); })
                    .setNegativeButton(L.t("Скасувати"), null).show());
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
            dl.topMargin = dp(14);
            top.addView(del, dl);
        }
        top.addView(label(L.t("Окремі чати — видно завжди")));

        RecyclerView rv = new RecyclerView(a);
        rv.setLayoutManager(new LinearLayoutManager(a));
        rv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        rv.setClipToPadding(false);
        rv.setPadding(dp(18), 0, dp(18), dp(20));
        rv.setItemAnimator(null);
        rv.setAdapter(new Rows(top));

        open(fresh ? L.t("Нова папка") : L.t("Папка"), L.t("Зберегти"), this::submit, rv);
        check();
    }

    private void type(LinearLayout row, String type, String title) {
        TextView t = text(title, 14, R.color.lu_text_primary, false);
        t.setTypeface(LuFont.semibold());
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(dp(8), 0, dp(8), 0);
        Runnable paint = () -> {
            boolean on = f.types.contains(type);
            t.setBackground(on ? round(accent, dp(14)) : card(14));
            t.setTextColor(on ? Color.WHITE : a.getColor(R.color.lu_text_primary));
            t.setSelected(on);
        };
        paint.run();
        t.setOnClickListener(v -> {
            if (!f.types.remove(type)) f.types.add(type);
            paint.run();
            check();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        if (row.getChildCount() > 0) lp.setMarginStart(dp(8));
        row.addView(t, lp);
    }

    private void check() {
        if (action != null) setActionEnabled(!name.getText().toString().trim().isEmpty() && !(f.types.isEmpty() && f.chats.isEmpty()));
    }

    private void submit() {
        f.name = name.getText().toString().trim().replaceAll("\\s+", " ");
        close();
        host.saved(f);
    }

    private final class Rows extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final View top;

        Rows(View top) { this.top = top; }

        @Override public int getItemCount() { return chats.size() + 1; }
        @Override public int getItemViewType(int p) { return p == 0 ? 0 : 1; }

        @NonNull @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup p, int type) {
            if (type == 0) return new RecyclerView.ViewHolder(top) { };
            LinearLayout r = new LinearLayout(a);
            r.setLayoutParams(new RecyclerView.LayoutParams(-1, dp(58)));
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(4), 0, dp(4), 0);
            FrameLayout av = new FrameLayout(a);
            TextView letter = new TextView(a);
            letter.setGravity(Gravity.CENTER);
            letter.setTextColor(Color.WHITE);
            letter.setTextSize(16);
            letter.setTypeface(LuFont.bold());
            av.addView(letter, new FrameLayout.LayoutParams(-1, -1));
            ImageView img = new ImageView(a); // фото — поверх літери: не завантажилось — видно літеру
            av.addView(img, new FrameLayout.LayoutParams(-1, -1));
            r.addView(av, new LinearLayout.LayoutParams(dp(42), dp(42)));
            TextView n = text("", 15.5f, R.color.lu_text_primary, false);
            n.setSingleLine(true);
            n.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1f);
            nl.setMarginStart(dp(12));
            nl.setMarginEnd(dp(12));
            r.addView(n, nl);
            ImageView tick = new ImageView(a);
            tick.setPadding(dp(5), dp(5), dp(5), dp(5));
            r.addView(tick, new LinearLayout.LayoutParams(dp(26), dp(26)));
            return new RecyclerView.ViewHolder(r) { };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int p) {
            if (p == 0) return;
            Chat c = chats.get(p - 1);
            LinearLayout r = (LinearLayout) h.itemView;
            FrameLayout av = (FrameLayout) r.getChildAt(0);
            ImageView img = (ImageView) av.getChildAt(1);
            TextView letter = (TextView) av.getChildAt(0);
            boolean notes = "notes".equals(c.getType());
            String title = notes ? L.t("Мої нотатки") : c.getName() != null && !c.getName().trim().isEmpty() ? c.getName().trim() : "LinkUp";
            boolean photo = !notes && c.getAvatarUrl() != null && !c.getAvatarUrl().isEmpty();
            Glide.with(a).clear(img);
            img.clearColorFilter();
            int pad = notes ? dp(11) : 0;
            img.setPadding(pad, pad, pad, pad);
            av.setBackground(notes ? DesignConcept.squircleFill(accent) : DesignConcept.avatarFill(title));
            letter.setVisibility(notes ? View.GONE : View.VISIBLE);
            letter.setText(title.substring(0, title.offsetByCodePoints(0, 1)).toUpperCase());
            if (photo) Glide.with(a).load(Img.avatar(c.getAvatarUrl())).transform(AvatarCrop.get()).into(img);
            else if (notes) { img.setImageResource(R.drawable.lu_ic_bookmark); img.setColorFilter(Color.WHITE); }
            else img.setImageDrawable(null);
            ((TextView) r.getChildAt(1)).setText(title);
            boolean on = f.chats.contains(c.getId());
            ImageView tick = (ImageView) r.getChildAt(2);
            GradientDrawable g = round(on ? accent : Color.TRANSPARENT, dp(9));
            if (!on) g.setStroke(dp(1.6f), a.getColor(R.color.lu_text_hint));
            tick.setBackground(g);
            tick.setImageResource(on ? R.drawable.lu_ic_check : 0);
            tick.setColorFilter(Color.WHITE);
            r.setContentDescription(title + (on ? ", " + L.t("Вибрано") : ""));
            r.setOnClickListener(v -> {
                if (!f.chats.remove(c.getId())) f.chats.add(c.getId());
                notifyItemChanged(h.getBindingAdapterPosition());
                check();
            });
        }
    }
}
