package com.linkup.linkupmobile.ui.adapters;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.shape.RelativeCornerSize;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.model.ProfileStyle;
import com.linkup.linkupmobile.data.model.Streak;
import com.linkup.linkupmobile.data.repository.Bots;
import com.linkup.linkupmobile.ui.chat.BotUi;
import com.linkup.linkupmobile.ui.custom.ProfileDecor;
import com.linkup.linkupmobile.ui.custom.ProfileFrameView;
import com.linkup.linkupmobile.ui.custom.StreakBadge;
import com.linkup.linkupmobile.ui.custom.Verified;
import com.linkup.linkupmobile.utils.A11y;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.Drafts;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Spoiler;
import com.linkup.linkupmobile.utils.theme.ThemeRuntime;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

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
    /** Довге натискання на незакріпленому рядку — меню дій (закріплені тягнуться). */
    public interface OnChatLongClickListener { void onChatLongClick(Chat chat, View row); }
    private OnChatLongClickListener longListener;
    public void setOnChatLongClickListener(OnChatLongClickListener l) { longListener = l; }

    /** Чат у позиції (або null) — для роздільників між рядками. */
    public Chat itemAt(int pos) { return pos >= 0 && pos < chatList.size() ? chatList.get(pos) : null; }

    /** Режим «Змін.»: null — звичайний список; інакше тап вибирає чат (id у наборі). */
    private Set<String> selected;
    public interface OnSelectToggle { void toggle(Chat chat); }
    private OnSelectToggle selectToggle;
    public void setSelection(Set<String> ids, OnSelectToggle t) {
        selected = ids;
        selectToggle = t;
        notifyItemRangeChanged(0, getItemCount(), "select");
    }
    private String myUserId;
    private Map<String, Boolean> presence = Collections.emptyMap();
    private Map<String, Decor> decor = Collections.emptyMap();

    /** Premium-оформлення співрозмовника (з user-profile list). */
    public static final class Decor {
        public final ProfileStyle style;
        public final String aura;
        public Decor(ProfileStyle style, String aura) { this.style = style; this.aura = aura; }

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
        if (DesignConcept.enabled(parent.getContext())) compact(view);
        return new ChatViewHolder(view);
    }

    /** v3: розміри рядка як на макеті — аватар 46dp, рядок ~60dp, дрібніший текст. */
    private static void compact(View v) {
        float d = v.getResources().getDisplayMetrics().density;
        View frame = v.findViewById(R.id.avatarFrame);
        if (frame != null) { // v3: як на макеті — аватар 54dp, рядок ~76dp, превʼю у два рядки
            ViewGroup.LayoutParams lp = frame.getLayoutParams();
            lp.width = Math.round(68 * d);
            lp.height = Math.round(76 * d);
            frame.setLayoutParams(lp);
        }
        for (int id : new int[]{R.id.chatAvatar, R.id.chatAvatarLetter}) {
            View a = v.findViewById(id);
            if (a == null) continue;
            ViewGroup.LayoutParams lp = a.getLayoutParams();
            lp.width = Math.round(54 * d);
            lp.height = Math.round(54 * d);
            a.setLayoutParams(lp);
        }
        TextView letter = v.findViewById(R.id.chatAvatarLetter);
        if (letter != null) letter.setTextSize(19f);
        TextView name = v.findViewById(R.id.chatName);
        if (name != null) {
            name.setTextSize(15f);
            name.setTypeface(LuFont.semibold());
        }
        TextView last = v.findViewById(R.id.chatLastMessage);
        if (last != null) {
            last.setTextSize(13.5f);
            last.setSingleLine(false); // спершу знімаємо однорядковість (вона скидає maxLines), потім — два рядки
            last.setMaxLines(2);
            last.setEllipsize(TextUtils.TruncateAt.END);
        }
        TextView time = v.findViewById(R.id.textTime);
        if (time != null) time.setTextSize(11f);
        v.setPaddingRelative(Math.round(6 * d), v.getPaddingTop(), Math.round(12 * d), v.getPaddingBottom());
    }

    @Override
    public void onBindViewHolder(@NonNull ChatViewHolder h, int position, @NonNull List<Object> payloads) {
        if (payloads.contains("presence") || payloads.contains("decor") || payloads.contains("select")) { // лише змінене, без перезавантаження аватарів
            if (payloads.contains("select")) bindSelect(h, chatList.get(position));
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
        String preview = previewLine(chat, myUserId);
        Context cx = h.itemView.getContext();
        String draft = Drafts.get(cx, chat.getId());
        if (draft != null) {
            // недописане — червоним «Чернетка:», як у Telegram
            String label = L.t("Чернетка:") + " ";
            String body = draft.replace('\n', ' ').trim();
            if (body.length() > 150) body = body.substring(0, 150) + "…";
            SpannableString sp = new SpannableString(label + body);
            sp.setSpan(new ForegroundColorSpan(cx.getColor(R.color.lu_error)), 0, label.length(), 0);
            h.message.setText(sp);
            h.message.setTypeface(LuFont.regular());
            h.message.setTextColor(cx.getColor(R.color.lu_text_hint));
        } else {
            h.message.setText(preview);
            h.message.setTypeface(unread ? LuFont.semibold() : LuFont.regular());
            h.message.setTextColor(cx.getColor(unread ? R.color.lu_text_primary : R.color.lu_text_hint));
        }

        // v3: закріплені — на трохи світлішій підкладці, як на макеті
        if (ThemeRuntime.isConcept()) { // закріплені — одним суцільним блоком
            int pos = h.getBindingAdapterPosition();
            boolean prevPinned = pos > 0 && pos - 1 < chatList.size() && chatList.get(pos - 1).isPinned();
            boolean nextPinned = pos >= 0 && pos + 1 < chatList.size() && chatList.get(pos + 1).isPinned();
            h.itemView.setBackground(DesignConcept.listRow(cx.getResources(), chat.isPinned(),
                    !chat.isPinned() || !prevPinned, !chat.isPinned() || !nextPinned));
        }
        // Час і лічильник
        h.time.setText(formatTime(chat.getTimestamp()));
        // TalkBack: рядок — одним реченням (тип, назва, непрочитані, без звуку, останнє, час)
        h.itemView.setContentDescription(A11y.chat(
                "notes".equals(chat.getType()) ? L.t("Мої нотатки") : chat.getName(), chat.getType(), chat.getUnreadCount(),
                chat.isMuted(), chat.isPinned(), draft != null ? L.t("Чернетка:") + " " + draft : preview, formatTime(chat.getTimestamp())));
        h.time.setTextColor(unread ? LuTheme.accent(cx) : cx.getColor(R.color.lu_text_hint));
        if (unread) {
            h.badge.setBackgroundResource(R.drawable.lu_badge);
            h.badge.setCompoundDrawablesRelative(null, null, null, null);
            h.badge.setVisibility(View.VISIBLE);
            h.badge.setText(chat.getUnreadCount() > 99 ? "99+" : String.valueOf(chat.getUnreadCount()));
        } else if (chat.isPinned()) {
            // закріплений (як у Telegram): шпилька там, де був би лічильник
            h.badge.setText("");
            h.badge.setBackground(null);
            Drawable pin = ContextCompat.getDrawable(cx, R.drawable.lu_ic_pin);
            if (pin != null) {
                pin = pin.mutate();
                pin.setTint(cx.getColor(R.color.lu_text_hint));
                int sz = Math.round(15 * cx.getResources().getDisplayMetrics().density);
                pin.setBounds(0, 0, sz, sz);
            }
            h.badge.setCompoundDrawablesRelative(pin, null, null, null);
            h.badge.setVisibility(View.VISIBLE);
        } else if (chat.isMarkedUnread()) {
            // позначено непрочитаним — крапка без числа
            h.badge.setBackgroundResource(R.drawable.lu_badge);
            h.badge.setCompoundDrawablesRelative(null, null, null, null);
            h.badge.setText(" ");
            h.badge.setVisibility(View.VISIBLE);
        } else {
            h.badge.setVisibility(View.GONE);
        }

        bindAvatar(h.avatar, h.letter, chat);
        bindPresence(h, chat);

        bindSelect(h, chat);
        h.itemView.setOnClickListener(v -> {
            if (selected != null) {
                if (selectToggle != null) selectToggle.toggle(chat);
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) notifyItemChanged(p, "select");
                return;
            }
            if (listener != null) listener.onChatClick(chat);
        });
        h.itemView.setOnLongClickListener(v -> {
            if (selected != null) return true;
            if (longListener == null || chat.isPinned()) return false; // закріплений — перетягування
            longListener.onChatLongClick(chat, v);
            return true;
        });
    }

    /** Після імені: ланцюжок (від 3 днів, розірвана ланка — якщо сьогодні ще не писали обоє) і "без звуку". */
    private static void bindMute(ChatViewHolder h, Chat chat) {
        Streak st = ("private".equals(chat.getType()) || "group".equals(chat.getType())) && !isBotChat(chat) ? chat.getStreak() : null;
        boolean streak = st != null && st.visible();
        if (h.mention != null) h.mention.setVisibility(chat.getUnreadMentions() > 0 ? View.VISIBLE : View.GONE);
        if (!chat.isMuted() && !streak) {
            h.name.setCompoundDrawablesRelative(null, null, null, null);
            return;
        }
        Context c = h.name.getContext();
        float dp = c.getResources().getDisplayMetrics().density;
        Drawable d = null;
        if (chat.isMuted()) {
            d = ContextCompat.getDrawable(c, R.drawable.lu_ic_volume_mute);
            if (d != null) {
                d = d.mutate();
                d.setTint(c.getColor(R.color.lu_text_muted));
                int s = Math.round(15 * dp);
                d.setBounds(0, 0, s, s);
            }
        }
        if (streak) {
            d = new StreakBadge(c, st, d, 12f);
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
                && Bots.isBot(c.getPartnerId());
    }

    private static void markBot(ChatViewHolder h, Chat chat) {
        if (isBotChat(chat)) h.name.setText(BotUi.badge(h.name.getContext(), h.name.getText(), h.name.getTextSize()));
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
            h.name.setText(chat.isSystem() ? Verified.name(h.name.getContext(), name, h.name.getTextSize()) : name);
            markBot(h, chat);
            if (h.frame != null) h.frame.setFrame("none", 0, 0);
            return;
        }
        ProfileDecor.decorateName(h.name, name, dc.style, true, h.baseTypeface, h.baseColor);
        markBot(h, chat);
        String fr = dc.style != null ? dc.style.frame() : "none";
        if (!"none".equals(fr) && h.frame == null) {
            // рамка більша за аватар: кільце лягає довкола нього, сяйву є куди розійтися
            Context cx = h.itemView.getContext();
            float dp = cx.getResources().getDisplayMetrics().density;
            h.frame = new ProfileFrameView(cx);
            h.frame.setListMode(true);
            h.frame.setRingInset(6.5f * dp); // кільце 29.5dp від центру (аватар — 26dp): не впирається в аватар
            // блок аватара сам 72dp (аватар 52dp по центру) — рамка заповнює його без виходу за межі
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -1);
            ViewGroup box = (ViewGroup) h.avatar.getParent();
            box.setClipChildren(false);
            if (box.getParent() instanceof ViewGroup) ((ViewGroup) box.getParent()).setClipChildren(false);
            box.addView(h.frame, box.indexOfChild(h.online), lp); // над аватаром, під крапкою "онлайн"
        }
        if (h.frame != null) {
            int[] pal = ProfileDecor.palette(dc.style, dc.aura);
            h.frame.setFrame(fr, pal[0], pal[1]);
        }
    }

    private void bindPresence(ChatViewHolder h, Chat chat) {
        boolean online = chat.getPartnerId() != null && Boolean.TRUE.equals(presence.get(chat.getPartnerId()));
        h.online.setVisibility(online ? View.VISIBLE : View.GONE);
    }

    /** Аватар: фото, "Мої нотатки" або коло з першою літерою (спільне для обох адаптерів). */
    public static void bindAvatar(ImageView avatar, TextView letter, Chat chat) {
        letter.setVisibility(View.GONE);
        letter.setTag(null);
        String n = chat.getName() != null ? chat.getName().trim() : "";
        String initial = n.isEmpty() ? "" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase();
        letter.setText(initial);
        // форму (коло чи заокруглений квадрат) задає сам ShapeableImageView — картинку лише обрізаємо по центру
        boolean shaped = avatar instanceof ShapeableImageView;
        if (shaped && avatar.getTag(R.id.chatAvatarLetter) == null
                && DesignConcept.enabled(avatar.getContext())) { // v3: заокруглені квадрати
            ShapeableImageView s = (ShapeableImageView) avatar;
            s.setShapeAppearanceModel(s.getShapeAppearanceModel().toBuilder()
                    .setAllCornerSizes(new RelativeCornerSize(0.3f)).build());
            avatar.setTag(R.id.chatAvatarLetter, Boolean.TRUE);
        }
        int ph = shaped ? R.drawable.lu_avatar_placeholder_sq : R.drawable.lu_avatar_placeholder;
        if ("notes".equals(chat.getType())) {
            Glide.with(avatar.getContext()).clear(avatar);
            avatar.setImageResource(shaped ? R.drawable.lu_avatar_notes_sq : R.drawable.lu_avatar_notes);
        } else if (chat.getAvatarUrl() != null && !chat.getAvatarUrl().isEmpty()) {
            String url = Img.avatar(chat.getAvatarUrl());
            letter.setTag(url);
            boolean v3 = ThemeRuntime.isConcept();
            Drawable fill = v3 ? DesignConcept.avatarFill(n) : null;
            RequestBuilder<Drawable> rb = Glide.with(avatar.getContext()).load(url);
            rb = v3 ? rb.placeholder(fill).error(fill) : rb.placeholder(ph).error(ph);
            // v3: літера на заглушці одразу (поки фото вантажиться чи якщо не завантажиться) — ховаємо, щойно фото є
            if (v3 && !initial.isEmpty()) letter.setVisibility(View.VISIBLE);
            rb = rb
                    .listener(new RequestListener<Drawable>() {
                        @Override
                        public boolean onLoadFailed(GlideException e, Object model,
                                                    @NonNull Target<Drawable> target,
                                                    boolean isFirstResource) {
                            // фото зникло (напр. старе сховище) — замість порожнього кола перша літера, як у чатів без фото
                            if (url.equals(letter.getTag()) && !initial.isEmpty()) letter.setVisibility(View.VISIBLE);
                            return false;
                        }

                        @Override
                        public boolean onResourceReady(@NonNull Drawable resource,
                                                       @NonNull Object model,
                                                       Target<Drawable> target,
                                                       @NonNull DataSource dataSource,
                                                       boolean isFirstResource) {
                            if (url.equals(letter.getTag())) letter.setVisibility(View.GONE);
                            return false;
                        }
                    });
            (shaped ? rb.transform(AvatarCrop.square()) : rb.transform(AvatarCrop.get())).into(avatar);
        } else {
            Glide.with(avatar.getContext()).clear(avatar);
            if (ThemeRuntime.isConcept()) avatar.setImageDrawable(DesignConcept.avatarFill(n));
            else avatar.setImageResource(ph);
            if (!initial.isEmpty()) letter.setVisibility(View.VISIBLE);
        }
    }

    /** Останнє повідомлення одним рядком (список чатів, віджет). */
    public static String previewLine(Chat chat, String myUserId) {
        String preview = chat.getLastMessage();
        if (preview == null || preview.isEmpty()) {
            preview = "notes".equals(chat.getType()) ? L.t("Збережені повідомлення") : L.t("Немає повідомлень");
        } else if (myUserId != null && myUserId.equals(chat.getLastSenderId()) && !"notes".equals(chat.getType())) {
            preview = L.t("Ви: ") + preview;
        }
        preview = Spoiler.mask(preview); // спойлер у списку — «▒▒▒»
        return preview.length() > 150 ? preview.substring(0, 150) + "…" : preview;
    }

    /** Сьогодні — HH:mm, цього тижня — день тижня, давніше — дата. */
    public static String formatTime(String iso) {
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

    /** Кружок вибору на куті аватара (режим «Змін.») і підсвітка рядка. */
    private void bindSelect(ChatViewHolder h, Chat chat) {
        View f = h.itemView.findViewById(R.id.avatarFrame);
        if (!(f instanceof FrameLayout)) return;
        FrameLayout frame = (FrameLayout) f;
        TextView mark = frame.findViewWithTag("lu_select");
        View dot = h.itemView.findViewById(R.id.chatOnlineDot);
        if (selected == null) {
            if (mark != null) mark.setVisibility(View.GONE);
            h.itemView.setActivated(false);
            if (dot != null) bindPresence(h, chat);
            return;
        }
        Context cx = h.itemView.getContext();
        float d = cx.getResources().getDisplayMetrics().density;
        if (mark == null) {
            mark = new TextView(cx);
            mark.setTag("lu_select");
            mark.setGravity(Gravity.CENTER);
            mark.setTextColor(0xFFFFFFFF);
            mark.setTextSize(12f);
            mark.setTypeface(LuFont.bold());
            mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.round(22 * d), Math.round(22 * d),
                    Gravity.BOTTOM | Gravity.END);
            lp.setMarginEnd(Math.round(2 * d));
            lp.bottomMargin = Math.round(7 * d);
            frame.addView(mark, lp);
        }
        boolean on = chat.getId() != null && selected.contains(chat.getId());
        DesignConcept.Pal p = DesignConcept.pal(cx);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        // порожній кружечок — суцільний: напівпрозорий чорний на межі аватара виглядав брудною плямою
        g.setColor(on ? p.accent : p.bg);
        g.setStroke(Math.round(2 * d), on ? p.bg : p.hint);
        mark.setBackground(g);
        mark.setText(on ? "✓" : "");
        mark.setVisibility(View.VISIBLE);
        if (dot != null) dot.setVisibility(View.GONE);
        h.itemView.setActivated(on);
        h.itemView.setSelected(on);
    }

    @Override
    public int getItemCount() {
        return chatList != null ? chatList.size() : 0;
    }

    public static class ChatViewHolder extends RecyclerView.ViewHolder {
        final ImageView avatar, typeIcon;
        final TextView letter, name, message, time, badge, mention;
        final View online;
        final Typeface baseTypeface;
        final int baseColor;
        ProfileFrameView frame;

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
