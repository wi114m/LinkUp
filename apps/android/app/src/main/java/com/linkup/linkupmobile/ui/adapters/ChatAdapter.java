package com.linkup.linkupmobile.ui.adapters;

import com.linkup.linkupmobile.utils.L;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Chat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Рядок чату на шторці головного екрана (і в результатах пошуку). */
public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.ChatViewHolder> {

    public interface OnChatClickListener {
        void onChatClick(Chat chat);
    }

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE", L.locale());
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM");

    private final List<Chat> chatList;
    private final OnChatClickListener listener;
    private String myUserId;
    private Map<String, Boolean> presence = Collections.emptyMap();
    private Map<String, Decor> decor = Collections.emptyMap();

    /** Premium-оформлення співрозмовника (з user-profile list). */
    public static final class Decor {
        public final com.linkup.linkupmobile.data.model.ProfileStyle style;
        public final String aura;
        public Decor(com.linkup.linkupmobile.data.model.ProfileStyle style, String aura) { this.style = style; this.aura = aura; }

        private String key() { return (style != null ? style.toJson().toString() : "") + "|" + aura; }
        @Override public boolean equals(Object o) { return o instanceof Decor && ((Decor) o).key().equals(key()); }
        @Override public int hashCode() { return key().hashCode(); }
    }

    /** Premium-співрозмовники: userId → оформлення. Оновлює лише ім'я й рамку в рядках. */
    public void setDecor(Map<String, Decor> d) {
        Map<String, Decor> nd = d != null ? d : Collections.emptyMap();
        if (nd.equals(decor)) return;
        decor = nd;
        notifyItemRangeChanged(0, getItemCount(), "decor");
    }

    public ChatAdapter(List<Chat> chatList, OnChatClickListener listener) {
        this.chatList = chatList;
        this.listener = listener;
    }

    public void setMyUserId(String myUserId) {
        this.myUserId = myUserId;
    }

    /** Онлайн співрозмовників (з messages/sync). */
    public void setPresence(Map<String, Boolean> presence) {
        this.presence = presence != null ? presence : Collections.emptyMap();
        notifyItemRangeChanged(0, getItemCount(), "presence");
    }

    @NonNull
    @Override
    public ChatViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_chat_glass, parent, false);
        return new ChatViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ChatViewHolder h, int position, @NonNull List<Object> payloads) {
        if (payloads.contains("presence") || payloads.contains("decor")) {
            if (payloads.contains("presence")) bindPresence(h, chatList.get(position));
            if (payloads.contains("decor")) {
                bindDecor(h, chatList.get(position));
                bindMute(h, chatList.get(position));
            }
            return;
        }
        super.onBindViewHolder(h, position, payloads);
    }

    @Override
    public void onBindViewHolder(@NonNull ChatViewHolder h, int position) {
        Chat chat = chatList.get(position);
        boolean unread = chat.getUnreadCount() > 0;

        // Назва + значок типу
        bindDecor(h, chat);
        bindMute(h, chat);
        if ("group".equals(chat.getType())) {
            h.typeIcon.setImageResource(R.drawable.lu_ic_group);
            h.typeIcon.setVisibility(View.VISIBLE);
        } else if ("channel".equals(chat.getType())) {
            h.typeIcon.setImageResource(R.drawable.lu_ic_channel);
            h.typeIcon.setVisibility(View.VISIBLE);
        } else {
            h.typeIcon.setVisibility(View.GONE);
        }

        // Прев'ю: "Ви: ..." для власних повідомлень
        String preview = chat.getLastMessage();
        if (preview == null || preview.isEmpty()) {
            preview = "notes".equals(chat.getType()) ? L.t("Збережені повідомлення") : L.t("Немає повідомлень");
        } else if (myUserId != null && myUserId.equals(chat.getLastSenderId()) && !"notes".equals(chat.getType())) {
            preview = L.t("Ви: ") + preview;
        }
        if (preview.length() > 150) preview = preview.substring(0, 150) + "…";
        android.content.Context cx = h.itemView.getContext();
        String draft = com.linkup.linkupmobile.utils.Drafts.get(cx, chat.getId());
        if (draft != null) {
            // недописане — червоним «Чернетка:», як у Telegram
            String label = L.t("Чернетка:") + " ";
            String body = draft.replace('\n', ' ').trim();
            if (body.length() > 150) body = body.substring(0, 150) + "…";
            android.text.SpannableString sp = new android.text.SpannableString(label + body);
            sp.setSpan(new android.text.style.ForegroundColorSpan(cx.getColor(R.color.lu_error)), 0, label.length(), 0);
            h.message.setText(sp);
            h.message.setTypeface(null, Typeface.NORMAL);
            h.message.setTextColor(cx.getColor(R.color.lu_text_hint));
        } else {
            h.message.setText(preview);
            h.message.setTypeface(null, unread ? Typeface.BOLD : Typeface.NORMAL);
            h.message.setTextColor(cx.getColor(unread ? R.color.lu_text_primary : R.color.lu_text_hint));
        }

        // Час і лічильник
        h.time.setText(formatTime(chat.getTimestamp()));
        h.time.setTextColor(unread ? com.linkup.linkupmobile.utils.LuTheme.accent(cx) : cx.getColor(R.color.lu_text_hint));
        if (unread) {
            h.badge.setBackgroundResource(R.drawable.lu_badge);
            h.badge.setCompoundDrawablesRelative(null, null, null, null);
            h.badge.setVisibility(View.VISIBLE);
            h.badge.setText(chat.getUnreadCount() > 99 ? "99+" : String.valueOf(chat.getUnreadCount()));
        } else if (chat.isPinned()) {
            // закріплений (як у Telegram): шпилька там, де був би лічильник
            h.badge.setText("");
            h.badge.setBackground(null);
            android.graphics.drawable.Drawable pin = androidx.core.content.ContextCompat.getDrawable(cx, R.drawable.lu_ic_pin);
            if (pin != null) {
                pin = pin.mutate();
                pin.setTint(cx.getColor(R.color.lu_text_hint));
                int sz = Math.round(15 * cx.getResources().getDisplayMetrics().density);
                pin.setBounds(0, 0, sz, sz);
            }
            h.badge.setCompoundDrawablesRelative(pin, null, null, null);
            h.badge.setVisibility(View.VISIBLE);
        } else {
            h.badge.setVisibility(View.GONE);
        }

        bindAvatar(h.avatar, h.letter, chat);
        bindPresence(h, chat);

        h.itemView.setOnClickListener(v -> { if (listener != null) listener.onChatClick(chat); });
    }

    /** Після імені: ланцюжок (від 3 днів, розірвана ланка — якщо сьогодні ще не писали обоє) і "без звуку". */
    private static void bindMute(ChatViewHolder h, Chat chat) {
        com.linkup.linkupmobile.data.model.Streak st = ("private".equals(chat.getType()) || "group".equals(chat.getType())) && !isBotChat(chat) ? chat.getStreak() : null;
        boolean streak = st != null && st.visible();
        if (h.mention != null) h.mention.setVisibility(chat.getUnreadMentions() > 0 ? View.VISIBLE : View.GONE);
        if (!chat.isMuted() && !streak) {
            h.name.setCompoundDrawablesRelative(null, null, null, null);
            return;
        }
        android.content.Context c = h.name.getContext();
        float dp = c.getResources().getDisplayMetrics().density;
        android.graphics.drawable.Drawable d = null;
        if (chat.isMuted()) {
            d = androidx.core.content.ContextCompat.getDrawable(c, R.drawable.lu_ic_volume_mute);
            if (d != null) {
                d = d.mutate();
                d.setTint(c.getColor(R.color.lu_text_muted));
                int s = Math.round(15 * dp);
                d.setBounds(0, 0, s, s);
            }
        }
        if (streak) {
            d = new com.linkup.linkupmobile.ui.custom.StreakBadge(c, st, d, 12f);
            d.setBounds(0, 0, d.getIntrinsicWidth(), d.getIntrinsicHeight());
        }
        if (d == null) { h.name.setCompoundDrawablesRelative(null, null, null, null); return; }
        h.name.setCompoundDrawablePadding(Math.round(5 * dp));
        h.name.setCompoundDrawablesRelative(null, null, d, null);
    }

    /** Особистий чат із ботом (відомо з bots.info). */
    private static boolean isBotChat(Chat c) {
        String t = c.getType();
        return !"group".equals(t) && !"channel".equals(t) && !"notes".equals(t)
                && com.linkup.linkupmobile.data.repository.Bots.isBot(c.getPartnerId());
    }

    private static void markBot(ChatViewHolder h, Chat chat) {
        if (isBotChat(chat)) h.name.setText(com.linkup.linkupmobile.ui.chat.BotUi.badge(h.name.getContext(), h.name.getText(), h.name.getTextSize()));
    }

    /** Ім'я (з Premium-градієнтом, шрифтом, емодзі й значком) і анімована рамка навколо аватара. */
    private void bindDecor(ChatViewHolder h, Chat chat) {
        String name = chat.getName() != null && !chat.getName().isEmpty() ? chat.getName() : L.t("Чат");
        Decor dc = chat.getPartnerId() != null && !"notes".equals(chat.getType()) ? decor.get(chat.getPartnerId()) : null;
        if (dc == null) {
            h.name.setTag(R.id.lu_decor_token, null);
            h.name.getPaint().setShader(null);
            h.name.setTypeface(h.baseTypeface);
            h.name.setTextColor(h.baseColor);
            h.name.setText(chat.isSystem() ? com.linkup.linkupmobile.ui.custom.Verified.name(h.name.getContext(), name, h.name.getTextSize()) : name);
            markBot(h, chat);
            if (h.frame != null) h.frame.setFrame("none", 0, 0);
            return;
        }
        com.linkup.linkupmobile.ui.custom.ProfileDecor.decorateName(h.name, name, dc.style, true, h.baseTypeface, h.baseColor);
        markBot(h, chat);
        String fr = dc.style != null ? dc.style.frame() : "none";
        if (!"none".equals(fr) && h.frame == null) {
            // рамка більша за аватар: кільце лягає довкола нього, сяйву є куди розійтися
            android.content.Context cx = h.itemView.getContext();
            float dp = cx.getResources().getDisplayMetrics().density;
            h.frame = new com.linkup.linkupmobile.ui.custom.ProfileFrameView(cx);
            h.frame.setListMode(true);
            h.frame.setRingInset(6.5f * dp); // кільце 29.5dp від центру (аватар — 26dp): не впирається в аватар
            // блок аватара сам 72dp (аватар 52dp по центру) — рамка заповнює його без виходу за межі
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(-1, -1);
            ViewGroup box = (ViewGroup) h.avatar.getParent();
            box.setClipChildren(false);
            if (box.getParent() instanceof ViewGroup) ((ViewGroup) box.getParent()).setClipChildren(false);
            box.addView(h.frame, box.indexOfChild(h.online), lp); // над аватаром, під крапкою "онлайн"
        }
        if (h.frame != null) {
            int[] pal = com.linkup.linkupmobile.ui.custom.ProfileDecor.palette(dc.style, dc.aura);
            h.frame.setFrame(fr, pal[0], pal[1]);
        }
    }

    private void bindPresence(ChatViewHolder h, Chat chat) {
        boolean online = chat.getPartnerId() != null && Boolean.TRUE.equals(presence.get(chat.getPartnerId()));
        h.online.setVisibility(online ? View.VISIBLE : View.GONE);
    }

    /** Аватар: фото, "Мої нотатки" або коло з першою літерою (спільне для обох адаптерів). */
    static void bindAvatar(ImageView avatar, TextView letter, Chat chat) {
        letter.setVisibility(View.GONE);
        // форму (коло чи заокруглений квадрат) задає сам ShapeableImageView — картинку лише обрізаємо по центру
        boolean shaped = avatar instanceof com.google.android.material.imageview.ShapeableImageView;
        if ("notes".equals(chat.getType())) {
            Glide.with(avatar.getContext()).clear(avatar);
            avatar.setImageResource(shaped ? R.drawable.lu_avatar_notes_sq : R.drawable.lu_avatar_notes);
        } else if (chat.getAvatarUrl() != null && !chat.getAvatarUrl().isEmpty()) {
            com.bumptech.glide.RequestBuilder<android.graphics.drawable.Drawable> rb = Glide.with(avatar.getContext())
                    .load(com.linkup.linkupmobile.utils.Img.avatar(chat.getAvatarUrl()))
                    .placeholder(shaped ? R.drawable.lu_avatar_placeholder_sq : R.drawable.lu_avatar_placeholder);
            (shaped ? rb.centerCrop() : rb.circleCrop()).into(avatar);
        } else {
            Glide.with(avatar.getContext()).clear(avatar);
            avatar.setImageResource(shaped ? R.drawable.lu_avatar_placeholder_sq : R.drawable.lu_avatar_placeholder);
            String n = chat.getName() != null ? chat.getName().trim() : "";
            if (!n.isEmpty()) {
                letter.setText(n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase());
                letter.setVisibility(View.VISIBLE);
            }
        }
    }

    /** Сьогодні — HH:mm, цього тижня — день тижня, давніше — дата. */
    static String formatTime(String iso) {
        if (iso == null || iso.isEmpty()) return "";
        try {
            ZonedDateTime t = OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault());
            LocalDate today = LocalDate.now();
            LocalDate d = t.toLocalDate();
            if (d.equals(today)) return t.format(HH_MM);
            if (d.isAfter(today.minusDays(6))) {
                String s = t.format(DAY);
                return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
            }
            return t.format(DATE);
        } catch (Exception e) {
            return iso.length() >= 16 ? iso.substring(11, 16) : "";
        }
    }

    @Override
    public int getItemCount() {
        return chatList != null ? chatList.size() : 0;
    }

    public static class ChatViewHolder extends RecyclerView.ViewHolder {
        final ImageView avatar, typeIcon;
        final TextView letter, name, message, time, badge, mention;
        final View online;
        final android.graphics.Typeface baseTypeface;
        final int baseColor;
        com.linkup.linkupmobile.ui.custom.ProfileFrameView frame;

        public ChatViewHolder(@NonNull View v) {
            super(v);
            avatar = v.findViewById(R.id.chatAvatar);
            letter = v.findViewById(R.id.chatAvatarLetter);
            online = v.findViewById(R.id.chatOnlineDot);
            typeIcon = v.findViewById(R.id.chatTypeIcon);
            name = v.findViewById(R.id.chatName);
            message = v.findViewById(R.id.chatLastMessage);
            time = v.findViewById(R.id.textTime);
            badge = v.findViewById(R.id.textUnreadCount);
            mention = v.findViewById(R.id.textMentionBadge);
            baseTypeface = name.getTypeface();
            baseColor = name.getCurrentTextColor();
        }
    }
}
