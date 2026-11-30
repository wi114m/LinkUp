package com.linkup.linkupmobile.ui.adapters;

import com.linkup.linkupmobile.utils.L;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.api.MediaInfo;
import com.linkup.linkupmobile.ui.chat.ChatActivity;
import com.linkup.linkupmobile.ui.chat.ReactionChips;
import com.linkup.linkupmobile.ui.chat.MediaBinder;
import com.linkup.linkupmobile.ui.chat.BotUi;
import com.linkup.linkupmobile.data.repository.Bots;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Повідомлення чату у стилі десктопа: акцентні власні бульбашки, скляні вхідні,
 * час усередині бульбашки, групування підряд-повідомлень одного автора і роздільники дат.
 */
public class MessageAdapter extends RecyclerView.Adapter<MessageAdapter.MessageViewHolder> {

    private static final int TYPE_ME = 1;
    private static final int TYPE_OTHER = 2;
    private static final long GROUP_GAP_MIN = 5;
    private static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("d MMMM", L.locale());
    private static final DateTimeFormatter DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("d MMMM yyyy", L.locale());

    /** Кольори імен у групах (стабільні для кожного відправника). */
    private static final int[] NAME_COLORS = {
            0xFF5966F2, 0xFFE17055, 0xFF00A884, 0xFFD63384, 0xFF0984E3, 0xFFE58E26, 0xFF8E44AD, 0xFF16A085
    };

    private final List<Message> messageList;
    private final String currentUserId;
    private final boolean isGroupChat;
    private int lastAnimatedPosition = -1;

    public MessageAdapter(List<Message> messageList, String currentUserId, boolean isGroupChat) {
        this.messageList = messageList;
        this.currentUserId = currentUserId;
        this.isGroupChat = isGroupChat;
        if (messageList != null && !messageList.isEmpty()) lastAnimatedPosition = messageList.size() - 1;

        // Коли додається нове повідомлення, сусід зверху може втратити "хвостик" — перемальовуємо його.
        registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            @Override
            public void onItemRangeInserted(int start, int count) {
                if (start > 0) notifyItemChanged(start - 1, "GROUP");
                hostGroup(start - 1);
                scheduleAlbums();
            }

            @Override
            public void onItemRangeRemoved(int start, int count) {
                if (start > 0 && start - 1 < getItemCount()) notifyItemChanged(start - 1, "GROUP");
                if (start < getItemCount()) notifyItemChanged(start, "GROUP");
                hostGroup(start - 1);
                scheduleAlbums();
            }

            @Override
            public void onItemRangeChanged(int start, int count, Object payload) {
                if ("ALBUM".equals(payload) || "GROUP".equals(payload)) return;
                scheduleAlbums();
            }

            @Override
            public void onItemRangeChanged(int start, int count) { scheduleAlbums(); }

            @Override
            public void onItemRangeMoved(int from, int to, int count) { scheduleAlbums(); }

            @Override
            public void onChanged() { scheduleAlbums(); }
        });
    }

    private boolean isMine(Message m) {
        return m != null && m.getSenderId() != null && currentUserId != null
                && m.getSenderId().trim().equals(currentUserId.trim());
    }

    @Override
    public int getItemViewType(int position) {
        return isMine(messageList.get(position)) ? TYPE_ME : TYPE_OTHER;
    }

    @NonNull
    @Override
    public MessageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layout = viewType == TYPE_ME ? R.layout.item_message_me : R.layout.item_message_other;
        MessageViewHolder h = new MessageViewHolder(LayoutInflater.from(parent.getContext()).inflate(layout, parent, false));
        // Розмір тексту з налаштувань (Оформлення)
        if (h.textContent != null) h.textContent.setTextSize(com.linkup.linkupmobile.utils.AppPrefs.textSize(parent.getContext()));
        return h;
    }

    // ═════════════ Групування й дати ═════════════

    private static ZonedDateTime time(Message m) {
        if (m == null || m.getCreatedAt() == null) return null;
        try {
            return OffsetDateTime.parse(m.getCreatedAt()).atZoneSameInstant(ZoneId.systemDefault());
        } catch (Exception e) {
            return null;
        }
    }

    private static LocalDate day(Message m) {
        ZonedDateTime t = time(m);
        return t != null ? t.toLocalDate() : LocalDate.now(); // тимчасові (щойно надіслані) — сьогодні
    }

    /** Чи належать два сусідні повідомлення до однієї "пачки". */
    private boolean sameGroup(Message a, Message b) {
        if (a == null || b == null) return false;
        if (a.getSenderId() == null || !a.getSenderId().equals(b.getSenderId())) return false;
        if (!day(a).equals(day(b))) return false;
        ZonedDateTime ta = time(a), tb = time(b);
        if (ta == null || tb == null) return true;
        return Math.abs(Duration.between(ta, tb).toMinutes()) <= GROUP_GAP_MIN;
    }

    private Message at(int pos) {
        return pos >= 0 && pos < messageList.size() ? messageList.get(pos) : null;
    }

    private static String dayLabel(LocalDate d) {
        LocalDate today = LocalDate.now();
        if (d.equals(today)) return L.t("Сьогодні");
        if (d.equals(today.minusDays(1))) return L.t("Вчора");
        return d.format(d.getYear() == today.getYear() ? DAY_MONTH : DAY_MONTH_YEAR);
    }

    /** Відступи, хвостик, аватар та ім'я залежно від сусідів. */
    private void bindGroup(MessageViewHolder h, int position) {
        Message m = messageList.get(position);
        int np = position + 1;
        while (np < messageList.size() && sameAlbum(at(np - 1), at(np))) np++; // решта альбому — у цій же картці
        Message prev = at(position - 1), next = at(np);
        boolean mine = isMine(m);
        boolean newDay = prev == null || !day(prev).equals(day(m));
        boolean first = newDay || !sameGroup(prev, m);
        boolean last = next == null || !sameGroup(m, next) || !day(next).equals(day(m));

        if (h.dateHeader != null) {
            h.dateHeader.setVisibility(newDay ? View.VISIBLE : View.GONE);
            if (newDay) h.dateHeader.setText(dayLabel(day(m)));
        }

        int dp = Math.round(h.itemView.getResources().getDisplayMetrics().density);
        h.itemView.setPadding(h.itemView.getPaddingLeft(), first && !newDay ? 8 * dp : 2 * dp,
                h.itemView.getPaddingRight(), last ? 4 * dp : 1 * dp);

        if (h.bubble != null) {
            h.bubble.setBackground(bubbleBg(h.bubble.getContext(), mine, first, last, h.joined));
            if (!mine && m.isMentionsMe()) h.bubble.setBackground(com.linkup.linkupmobile.ui.chat.Mentions.mentionBubble(h.bubble.getContext(), last));
        }

        if (!mine) {
            if (h.avatarFrame != null) {
                if (isGroupChat) {
                    h.avatarFrame.setVisibility(last ? View.VISIBLE : View.INVISIBLE);
                    if (last) bindAvatar(h, m);
                } else {
                    h.avatarFrame.setVisibility(View.GONE);
                }
            }
            if (h.textSenderName != null) {
                boolean showName = isGroupChat && first;
                h.textSenderName.setVisibility(showName ? View.VISIBLE : View.GONE);
                if (showName) {
                    String n = displayName(h.itemView, m);
                    boolean bot = Bots.isBot(m.getSenderId());
                    h.textSenderName.setText(bot ? BotUi.badge(h.itemView.getContext(), n, h.textSenderName.getTextSize()) : n);
                    h.textSenderName.setTextColor(nameColor(m.getSenderId()));
                    h.textSenderName.setOnLongClickListener(bot ? v -> { BotUi.tooltip(v.getContext()); return true; } : null);
                    if (!bot) h.textSenderName.setLongClickable(false);
                }
            }
        }
    }

    /**
     * Бульбашка в «стосі» (як у Telegram): з боку автора кути між повідомленнями однієї пачки малі,
     * верхній кут першої й нижній останньої — звичайні; хвостик — лише в останньої.
     */
    private static android.graphics.drawable.Drawable bubbleBg(Context c, boolean mine, boolean first, boolean last, boolean joined) {
        float d = c.getResources().getDisplayMetrics().density;
        int col;
        if (mine) {
            col = com.linkup.linkupmobile.utils.LuTheme.accent(c);
            android.util.TypedValue tv = new android.util.TypedValue();
            if (c.getTheme().resolveAttribute(R.attr.luAccent, tv, true) && tv.type >= android.util.TypedValue.TYPE_FIRST_COLOR_INT
                    && tv.type <= android.util.TypedValue.TYPE_LAST_COLOR_INT) col = tv.data;
        } else {
            col = c.getColor(R.color.lu_bubble_in);
        }
        return new com.linkup.linkupmobile.ui.chat.IMessageBubble(d, col, mine, first, last, joined);
    }

    /** Картка з нижніми прямими кутами — щоб підпис під нею читався як частина тієї ж бульбашки. */
    private static final android.view.ViewOutlineProvider JOIN_OUTLINE = new android.view.ViewOutlineProvider() {
        @Override public void getOutline(View v, android.graphics.Outline o) {
            float r = 18 * v.getResources().getDisplayMetrics().density;
            o.setRoundRect(0, 0, v.getWidth(), v.getHeight() + Math.round(r), r);
        }
    };

    private void joinBubble(MessageViewHolder h, boolean joined, int widthDp) {
        h.joined = joined;
        if (h.bubble == null || h.cardMessagePhoto == null) return;
        float d = h.itemView.getResources().getDisplayMetrics().density;
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) h.bubble.getLayoutParams();
        int w = joined ? Math.round(widthDp * d) : ViewGroup.LayoutParams.WRAP_CONTENT;
        if (joined) lp.topMargin = 0;
        if (lp.width != w) lp.width = w;
        h.bubble.setLayoutParams(lp);
        h.bubble.setElevation(0f); // iMessage: пласкі бульбашки без тіні
        h.cardMessagePhoto.setOutlineProvider(joined ? JOIN_OUTLINE : android.view.ViewOutlineProvider.BACKGROUND);
        h.cardMessagePhoto.setClipToOutline(true);
        h.cardMessagePhoto.invalidateOutline();
    }

    /** Прев'ю посилань: увімкнені в налаштуваннях і чат не секретний. */
    private boolean linkPreviews = true;

    public void setLinkPreviews(boolean on) { linkPreviews = on; }

    // ═════════════ Пошук у чаті: підсвітка збігів ═════════════

    private String search;

    /** Запит пошуку в чаті (null — пошук закрили): збіги в бульбашках підсвічуються. */
    public void setSearch(String q) {
        String n = q == null || q.trim().isEmpty() ? null : q.trim();
        if (java.util.Objects.equals(n, search)) return;
        search = n;
        notifyItemRangeChanged(0, getItemCount(), "SEARCH");
    }

    private CharSequence marked(CharSequence base, boolean mine, Context c) {
        if (search == null || base == null) return base;
        String hay = base.toString().toLowerCase(java.util.Locale.ROOT);
        String needle = search.toLowerCase(java.util.Locale.ROOT);
        if (hay.length() != base.length()) return base; // рідкісні літери змінюють довжину — без підсвітки
        int at = hay.indexOf(needle);
        if (at < 0) return base;
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder(base);
        int bg = mine ? 0x66FFFFFF : androidx.core.graphics.ColorUtils.setAlphaComponent(com.linkup.linkupmobile.utils.LuTheme.accent(c), 0x55);
        while (at >= 0) {
            b.setSpan(new android.text.style.BackgroundColorSpan(bg), at, at + needle.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            at = hay.indexOf(needle, at + needle.length());
        }
        return b;
    }

    // ═════════════ Вибір кількох повідомлень ═════════════

    private final java.util.Set<String> picked = new java.util.LinkedHashSet<>();
    private boolean picking;

    public boolean isPicking() { return picking; }

    public void setPicking(boolean on) {
        if (picking == on) return;
        picking = on;
        if (!on) picked.clear();
        notifyItemRangeChanged(0, getItemCount(), "PICK");
    }

    /** Вибрати / зняти (альбом — увесь разом). @return скільки вибрано */
    public int togglePick(int pos) {
        Message m = at(pos);
        if (m == null || m.getId() == null) return picked.size();
        List<Message> all = albumMembers(m);
        boolean on = !picked.contains(m.getId());
        for (Message x : all) if (x.getId() != null) { if (on) picked.add(x.getId()); else picked.remove(x.getId()); }
        notifyItemChanged(albumHost(pos), "PICK");
        return picked.size();
    }

    /** Вибрані — у порядку чату. */
    public List<Message> pickedMessages() {
        List<Message> out = new java.util.ArrayList<>();
        for (Message m : messageList) if (m.getId() != null && picked.contains(m.getId())) out.add(m);
        return out;
    }

    /** Усі медіа альбому, до якого належить повідомлення (або воно саме). */
    public List<Message> albumMembers(Message m) {
        int p = messageList.indexOf(m);
        if (p < 0 || albumOf(m) == null) return java.util.Collections.singletonList(m);
        return albumItems(albumHost(p));
    }

    private void applyPick(MessageViewHolder h, Message m) {
        View row = h.itemView;
        float d = row.getResources().getDisplayMetrics().density;
        int base = Math.round(12 * d), start = picking ? Math.round(50 * d) : base;
        if (row.getPaddingStart() != start) row.setPaddingRelative(start, row.getPaddingTop(), base, row.getPaddingBottom());
        if (picking) {
            boolean on = m.getId() != null && picked.contains(m.getId());
            row.setForeground(new PickMark(row.getContext(), on));
        } else if (row.getForeground() instanceof PickMark) row.setForeground(null);
    }

    /** Кружечок вибору ліворуч (вибраний — з галочкою) і легка підсвітка рядка. */
    private static final class PickMark extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path tick = new android.graphics.Path();
        private final boolean on;
        private final float d;
        private final int accent, hint;

        PickMark(Context c, boolean on) {
            this.on = on;
            d = c.getResources().getDisplayMetrics().density;
            accent = com.linkup.linkupmobile.utils.LuTheme.accent(c);
            hint = c.getColor(R.color.lu_text_hint);
        }

        @Override public void draw(@NonNull android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds();
            if (on) {
                p.setStyle(android.graphics.Paint.Style.FILL);
                p.setColor((accent & 0x00FFFFFF) | 0x1C000000);
                c.drawRect(b, p);
            }
            float r = 11 * d, cx = b.left + 25 * d, cy = b.exactCenterY();
            if (on) {
                p.setColor(accent);
                c.drawCircle(cx, cy, r, p);
                p.setStyle(android.graphics.Paint.Style.STROKE);
                p.setStrokeWidth(2.2f * d);
                p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
                p.setColor(Color.WHITE);
                tick.reset();
                tick.moveTo(cx - 5 * d, cy + 0.2f * d);
                tick.lineTo(cx - 1.5f * d, cy + 3.6f * d);
                tick.lineTo(cx + 5 * d, cy - 3.4f * d);
                c.drawPath(tick, p);
            } else {
                p.setStyle(android.graphics.Paint.Style.STROKE);
                p.setStrokeWidth(1.6f * d);
                p.setColor(hint);
                c.drawCircle(cx, cy, r, p);
            }
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    // ═════════════ Альбоми ═════════════

    private final java.util.Map<Message, Object[]> infoCache = new java.util.WeakHashMap<>();
    /** Підпис учасників показаного альбому (id першого → підпис) і сховані рядки — щоб знати, що перемалювати. */
    private final java.util.Map<String, String> albumShown = new java.util.HashMap<>();
    private final java.util.Set<String> hiddenRows = new java.util.HashSet<>();
    private final java.util.Set<Message> flying = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean albumsPosted;

    private MediaInfo info(Message m) {
        String raw = m != null ? m.getRaw() : null;
        if (m == null) return MediaInfo.parse(null);
        Object[] c = infoCache.get(m);
        if (c != null && java.util.Objects.equals(c[0], raw)) return (MediaInfo) c[1];
        MediaInfo mi = MediaInfo.parse(raw);
        infoCache.put(m, new Object[]{raw, mi});
        return mi;
    }

    private String albumOf(Message m) {
        if (m == null) return null;
        MediaInfo mi = info(m);
        return mi.type == MediaInfo.Type.IMAGE || mi.type == MediaInfo.Type.VIDEO ? mi.album : null;
    }

    private boolean sameAlbum(Message a, Message b) {
        String x = albumOf(a);
        return x != null && b != null && x.equals(albumOf(b))
                && a.getSenderId() != null && a.getSenderId().equals(b.getSenderId());
    }

    /** Не перше медіа альбому — окремого рядка немає, його показує картка першого. */
    public boolean albumTail(int pos) { return sameAlbum(at(pos - 1), at(pos)); }

    private int albumHost(int pos) {
        while (pos > 0 && sameAlbum(at(pos - 1), at(pos))) pos--;
        return pos;
    }

    private List<Message> albumItems(int host) {
        List<Message> out = new java.util.ArrayList<>();
        Message m = at(host);
        if (m == null) return out;
        out.add(m);
        for (int i = host + 1; i < messageList.size() && sameAlbum(at(i - 1), at(i)); i++) out.add(messageList.get(i));
        return out;
    }

    private static String albumSig(List<Message> items) {
        StringBuilder b = new StringBuilder();
        for (Message m : items) b.append(m.getId()).append('|').append(m.getRaw()).append('|').append(m.getLocalStatus())
                .append('|').append(m.getTimestamp()).append('|').append(m.isRead()).append(';');
        return b.toString();
    }

    /** Мініатюра летить зі шторки — плитку покажемо, коли вона "сяде". */
    public void setFlying(Message m, boolean on) {
        if (m == null) return;
        if (on) flying.add(m); else flying.remove(m);
    }

    public boolean isFlying(Message m) { return m != null && flying.contains(m); }

    /** Сусід над новим повідомленням — схований хвіст альбому: хвостик має втратити сама картка альбому. */
    private void hostGroup(int pos) {
        if (pos > 0 && pos < getItemCount() && albumTail(pos)) notifyItemChanged(albumHost(pos), "GROUP");
    }

    /** Після змін списку — перемалювати лише ті альбоми, склад чи стан яких змінився (одним проходом на кадр). */
    private void scheduleAlbums() {
        if (albumsPosted) return;
        albumsPosted = true;
        ui.post(() -> {
            albumsPosted = false;
            for (int i = 0; i < messageList.size(); i++) {
                Message m = messageList.get(i);
                String id = String.valueOf(m.getId());
                boolean tail = albumTail(i);
                if (tail) {
                    if (!hiddenRows.contains(id)) notifyItemChanged(i, "ALBUM");
                    continue;
                }
                if (hiddenRows.contains(id)) { notifyItemChanged(i, "ALBUM"); continue; }
                boolean album = albumOf(m) != null && sameAlbum(m, at(i + 1));
                String shown = albumShown.get(id);
                if (album) {
                    if (!albumSig(albumItems(i)).equals(shown)) notifyItemChanged(i, "ALBUM");
                } else if (shown != null) notifyItemChanged(i, "ALBUM");
            }
        });
    }

    /** Рядок схованого медіа альбому — нульової висоти. */
    private void hideRow(MessageViewHolder h, Message m, int position) {
        String id = String.valueOf(m.getId());
        hiddenRows.add(id);
        albumShown.remove(id);
        h.bound = m;
        h.itemView.animate().cancel();
        h.itemView.setVisibility(View.GONE);
        ViewGroup.LayoutParams lp = h.itemView.getLayoutParams();
        if (lp != null && lp.height != 0) { lp.height = 0; h.itemView.setLayoutParams(lp); }
        lastAnimatedPosition = Math.max(lastAnimatedPosition, position);
    }

    private void showRow(MessageViewHolder h, Message m) {
        hiddenRows.remove(String.valueOf(m.getId()));
        h.itemView.setVisibility(View.VISIBLE);
        ViewGroup.LayoutParams lp = h.itemView.getLayoutParams();
        if (lp != null && lp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            h.itemView.setLayoutParams(lp);
        }
    }

    /** Альбом у картці замість одного фото; null — звичайне фото (сітку ховаємо). */
    private void bindAlbum(MessageViewHolder h, List<Message> items) {
        if (h.imgMessagePhoto == null) return;
        ViewGroup box = (ViewGroup) h.imgMessagePhoto.getParent();
        com.linkup.linkupmobile.ui.chat.AlbumGrid g = box.findViewWithTag(com.linkup.linkupmobile.ui.chat.AlbumGrid.TAG);
        if (items == null) {
            if (g != null) g.setVisibility(View.GONE);
            h.imgMessagePhoto.setVisibility(View.VISIBLE);
            return;
        }
        if (g == null) {
            g = new com.linkup.linkupmobile.ui.chat.AlbumGrid(h.itemView.getContext());
            box.addView(g, 0, new android.widget.FrameLayout.LayoutParams(-2, -2));
        }
        g.setVisibility(View.VISIBLE);
        Glide.with(h.itemView.getContext()).clear(h.imgMessagePhoto);
        h.imgMessagePhoto.setVisibility(View.GONE);
        if (h.videoPlay != null) h.videoPlay.setVisibility(View.GONE);
        ((androidx.cardview.widget.CardView) h.cardMessagePhoto).setCardBackgroundColor(0x33FFFFFF);
        g.bind(items, this::isFlying, new com.linkup.linkupmobile.ui.chat.AlbumGrid.Tap() {
            @Override public void open(Message m, View tile) {
                ChatActivity a = getActivity(tile);
                if (a != null) a.openMedia(m, tile);
            }
            @Override public void menu(Message m, View tile) {
                ChatActivity a = getActivity(tile);
                if (a != null) a.showMessageContextMenu(h.itemView, h.cardMessagePhoto, m);
            }
        });
    }

    private static int nameColor(String id) {
        if (id == null) return NAME_COLORS[0];
        return NAME_COLORS[Math.abs(id.hashCode()) % NAME_COLORS.length];
    }

    private void bindAvatar(MessageViewHolder h, Message m) {
        if (h.imgAvatar == null) return;
        if (h.avatarLetter != null) h.avatarLetter.setVisibility(View.GONE);
        if (m.getSenderAvatarUrl() != null && !m.getSenderAvatarUrl().isEmpty()) {
            Glide.with(h.itemView.getContext()).load(com.linkup.linkupmobile.utils.Img.avatar(m.getSenderAvatarUrl()))
                    .placeholder(R.drawable.lu_avatar_placeholder).circleCrop().into(h.imgAvatar);
        } else {
            Glide.with(h.itemView.getContext()).clear(h.imgAvatar);
            h.imgAvatar.setImageResource(R.drawable.lu_avatar_placeholder);
            String n = m.getSenderName() != null ? m.getSenderName().trim() : "";
            if (!n.isEmpty() && h.avatarLetter != null) {
                h.avatarLetter.setText(n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase());
                h.avatarLetter.setVisibility(View.VISIBLE);
            }
        }
        h.imgAvatar.setOnClickListener(v -> {
            ChatActivity a = getActivity(v);
            if (a != null) a.expandUserProfile(h.imgAvatar, m.getSenderId(), m.getSenderAvatarUrl());
        });
    }

    // ═════════════ Основне прив'язування ═════════════

    @Override
    public void onBindViewHolder(@NonNull MessageViewHolder h, int position) {
        Message message = messageList.get(position);
        if (albumTail(position)) { hideRow(h, message, position); return; }
        showRow(h, message);
        boolean isMe = isMine(message);

        MediaInfo media = info(message);
        MediaInfo.Type type = media.type;
        // кілька фото/відео, надісланих разом, — одна картка-альбом
        List<Message> album = albumOf(message) != null && sameAlbum(message, at(position + 1)) ? albumItems(position) : null;
        if (album != null) albumShown.put(String.valueOf(message.getId()), albumSig(album));
        else albumShown.remove(String.valueOf(message.getId()));
        Message tail = album != null ? album.get(album.size() - 1) : message; // час і статус — найсвіжішого
        boolean isSticker = type == MediaInfo.Type.STICKER;
        boolean isVideo = type == MediaInfo.Type.VIDEO;
        boolean inBubbleMedia = type == MediaInfo.Type.VOICE || type == MediaInfo.Type.AUDIO
                || type == MediaInfo.Type.FILE || type == MediaInfo.Type.CONTACT || type == MediaInfo.Type.CALL
                || type == MediaInfo.Type.CAPSULE;

        boolean hasImage = !isSticker && !isVideo && message.getImageUrl() != null && !message.getImageUrl().isEmpty();
        boolean hasVisual = hasImage || isSticker || isVideo || album != null; // картка над бульбашкою
        String content = message.getContent();
        boolean isPhotoPlaceholder = L.t("📷 Фото").equals(content) || "📷 Photo".equals(content);
        boolean hasText = type == MediaInfo.Type.TEXT || type == MediaInfo.Type.IMAGE
                ? content != null && !content.trim().isEmpty() && !isPhotoPlaceholder
                : false; // підписи медіа ("🎤 Голосове…") не дублюємо текстом
        if (album != null || isVideo) {
            // підпис до альбому — з того медіа, що його має (зазвичай перше); у відео — свій
            String cap = null;
            if (album != null) { for (Message x : album) { String c = info(x).caption; if (c != null) { cap = c; break; } } }
            else cap = media.caption;
            content = cap;
            hasText = cap != null;
        }

        // Фото / відео / стікер / альбом
        if (h.cardMessagePhoto != null) {
            h.cardMessagePhoto.setVisibility(hasVisual ? View.VISIBLE : View.GONE);
            // одне медіа ще летить зі шторки — картку покажемо, коли воно "сяде"
            h.cardMessagePhoto.setAlpha(album == null && isFlying(message) ? 0f : 1f);
        }
        bindAlbum(h, hasVisual ? album : null);
        if (hasVisual && album == null) bindVisual(h, message, media, hasImage, isSticker, isVideo);
        if (h.photoTimeChip != null) h.photoTimeChip.setVisibility(hasVisual && !hasText && !inBubbleMedia ? View.VISIBLE : View.GONE);

        // Шапка бульбашки: "Переслано від…" і цитата повідомлення, на яке відповідають
        boolean hasHead = bindHead(h, message, isMe, position);
        if (h.photoTimeChip != null && hasHead) h.photoTimeChip.setVisibility(View.GONE);
        h.itemView.setForeground(null); // підсвітка переходу до повідомлення не переїжджає на інший рядок

        // Медіа всередині бульбашки (голосове, аудіо, файл, контакт, дзвінок)
        if (h.mediaSlot != null) {
            if (inBubbleMedia) {
                h.mediaSlot.setVisibility(View.VISIBLE);
                MediaBinder.bind(h.mediaSlot, message, media, isMe, getActivity(h.itemView));
            } else {
                h.mediaSlot.setVisibility(View.GONE);
                MediaBinder.unbind(h.mediaSlot);
            }
        }

        // Текст (з підсвіткою збігів, поки відкритий пошук у чаті)
        if (h.textContent != null) {
            h.baseText = hasText ? com.linkup.linkupmobile.ui.chat.Mentions.decorate(h.textContent.getContext(), content, isMe) : null;
            h.baseMine = isMe;
            h.textContent.setText(h.baseText != null ? marked(h.baseText, isMe, h.textContent.getContext()) : "");
            h.textContent.setVisibility(hasText ? View.VISIBLE : View.GONE);
        }
        // прев'ю першого посилання — лише під звичайним текстом
        if (h.bubble instanceof ViewGroup)
            com.linkup.linkupmobile.ui.chat.LinkPreview.bind((ViewGroup) h.bubble,
                    hasText && type == MediaInfo.Type.TEXT && !hasVisual ? content : null, isMe, linkPreviews);
        boolean hasKb = bindKb(h, message);
        if (h.bubble != null) {
            if (!hasText && !inBubbleMedia && !hasHead && !hasKb) h.bubble.setVisibility(View.GONE);
            else h.bubble.setVisibility(message.isAnimating() ? View.INVISIBLE : View.VISIBLE);
            if (hasVisual && (hasText || inBubbleMedia || hasHead || hasKb)) {
                ((ViewGroup.MarginLayoutParams) h.bubble.getLayoutParams()).topMargin =
                        Math.round(4 * h.itemView.getResources().getDisplayMetrics().density);
            } else {
                ((ViewGroup.MarginLayoutParams) h.bubble.getLayoutParams()).topMargin = 0;
            }
        }

        // Фото/відео/альбом з підписом — одна бульбашка: картка зверху, підпис під нею на всю ширину
        boolean joined = hasVisual && !isSticker && hasText && !hasHead && !inBubbleMedia && !hasKb
                && h.bubble != null && h.cardMessagePhoto != null;
        joinBubble(h, joined, album != null ? 260 : isVideo ? 250 : 240);

        bindTime(h, tail);
        if (isMe) bindStatus(h, tail);

        // Довге натискання — контекстне меню
        final boolean menuOnBubble = hasText || inBubbleMedia || hasHead;
        View.OnLongClickListener longClick = v -> {
            ChatActivity a = getActivity(v);
            if (a == null) return false;
            a.showMessageContextMenu(h.itemView, menuOnBubble ? h.bubble : h.cardMessagePhoto, message);
            return true;
        };
        if (h.quote != null) h.quote.setOnLongClickListener(longClick);
        if (h.container != null) h.container.setOnLongClickListener(longClick);
        if (h.bubble != null) h.bubble.setOnLongClickListener(longClick);
        if (h.textContent != null) h.textContent.setOnLongClickListener(longClick);

        bindGroup(h, position);
        h.bound = message;
        ReactionChips.bind(h.reactionsRow, message, isMe, takePop(message.getId()), this::onChip);
        boolean flies = isFlying(message);
        if (album != null) for (Message x : album) flies |= isFlying(x);
        if (message.isAnimating() || flies) {
            // власна відправка анімується морфом поля вводу (чи польотом мініатюр) — рядок не "виринає" окремо
            lastAnimatedPosition = Math.max(lastAnimatedPosition, position);
            h.itemView.animate().cancel();
            h.itemView.setAlpha(1f);
            h.itemView.setScaleX(1f);
            h.itemView.setScaleY(1f);
            h.itemView.setTranslationX(0f);
            h.itemView.setTranslationY(0f);
        } else setAnimation(h.itemView, position, isMe);
        applyPick(h, message);
    }

    // ═════════════ Переслано / відповідь ═════════════

    /** Повідомлення за id (спершу шукаємо вище — оригінал зазвичай раніше). */
    private Message find(String id, int from) {
        if (id == null) return null;
        for (int i = Math.min(from, messageList.size() - 1); i >= 0; i--) if (id.equals(messageList.get(i).getId())) return messageList.get(i);
        for (int i = from + 1; i < messageList.size(); i++) if (id.equals(messageList.get(i).getId())) return messageList.get(i);
        return null;
    }

    private static String nonEmpty(String s, String fallback) { return s != null && !s.trim().isEmpty() ? s.trim() : fallback; }

    /** Схоже на зашифрований рядок (base64 без пробілів), а не на ім'я. */
    public static boolean looksEncrypted(String s) {
        if (s == null) return false;
        String t = s.trim();
        return t.length() >= 24 && t.indexOf(' ') < 0 && t.matches("[A-Za-z0-9+/=_-]+");
    }

    /** «Переслано від»: моє ім'я / ім'я учасника; зашифроване (старі повідомлення) — «Користувач». */
    private String forwardName(View v, Message m) {
        String id = m.getForwardFromId(), n = m.getForwardFromName();
        ChatActivity a = getActivity(v);
        if (a != null && id != null) {
            if (id.equals(currentUserId)) {
                String me = a.myName();
                if (me != null && !me.trim().isEmpty()) return me.trim();
            }
            String pn = a.participantName(id);
            if (pn != null && !pn.trim().isEmpty()) return pn.trim();
        }
        return n != null && !n.trim().isEmpty() && !looksEncrypted(n) ? n.trim() : L.t("Користувач");
    }

    /** Ім'я автора: з учасників чату (як у профілі), інакше — з повідомлення. */
    private String displayName(View v, Message m) {
        ChatActivity a = getActivity(v);
        String pn = a != null ? a.participantName(m.getSenderId()) : null;
        if (pn != null && !pn.trim().isEmpty()) return pn.trim();
        return nonEmpty(m.getSenderName(), L.t("Користувач"));
    }

    /** Кнопки бота під повідомленням (лише під чужими). true — кнопки є. */
    private boolean bindKb(MessageViewHolder h, Message m) {
        if (!(h.bubble instanceof ViewGroup)) return false;
        boolean mine = isMine(m);
        java.util.List<java.util.List<Bots.Btn>> rows = mine || m.getId() == null ? null : Bots.keyboard(m.getId());
        return BotUi.bindKeyboard((ViewGroup) h.bubble, m.getId(), rows, mine, (id, b, v) -> {
            ChatActivity a = getActivity(v);
            if (a != null) a.pressBotButton(id, b, v);
        });
    }

    /** Короткий текст повідомлення для цитати. */
    public static String quoteText(Message o) {
        if (o == null) return "";
        if (o.getImageUrl() != null && !o.getImageUrl().isEmpty()) return com.linkup.linkupmobile.data.api.ContentFormat.PHOTO_PLACEHOLDER;
        String raw = o.getRaw() != null ? o.getRaw() : o.getContent();
        String t = com.linkup.linkupmobile.data.api.ContentFormat.previewText(raw);
        return t != null ? t.replace('\n', ' ') : "";
    }

    /** Малює шапку; false — шапки немає. */
    private boolean bindHead(MessageViewHolder h, Message m, boolean mine, int position) {
        if (h.head == null) return false;
        boolean fwd = m.isForwarded();
        String rid = m.getReplyToId();
        if (!fwd && rid == null) {
            h.head.setVisibility(View.GONE);
            return false;
        }
        Context c = h.itemView.getContext();
        int accent = com.linkup.linkupmobile.utils.LuTheme.accent(c);
        h.head.setVisibility(View.VISIBLE);

        h.fwdLabel.setVisibility(fwd ? View.VISIBLE : View.GONE);
        if (fwd) {
            int col = mine ? 0xE6FFFFFF : accent;
            h.fwdLabel.setText(L.t("Переслано від") + " " + forwardName(h.itemView, m));
            h.fwdLabel.setTextColor(col);
            android.graphics.drawable.Drawable ic = h.fwdLabel.getCompoundDrawablesRelative()[0];
            if (ic != null) ic.setTint(col);
        }

        h.quote.setVisibility(rid != null ? View.VISIBLE : View.GONE);
        if (rid != null) {
            Message o = find(rid, position);
            String name = o == null ? L.t("Повідомлення") : (isMine(o) ? L.t("Ви") : displayName(h.itemView, o));
            String txt = o == null ? L.t("Натисніть, щоб знайти") : quoteText(o);
            h.quoteName.setText(name);
            h.quoteText.setText(txt);
            int nameCol = mine ? 0xFFFFFFFF : (o != null && !isMine(o) && isGroupChat ? nameColor(o.getSenderId()) : accent);
            h.quoteName.setTextColor(nameCol);
            h.quoteText.setTextColor(mine ? 0xD9FFFFFF : c.getColor(R.color.lu_text_secondary));
            ((android.graphics.drawable.GradientDrawable) h.quoteBar.getBackground()).setColor(mine ? 0xFFFFFFFF : nameCol);
            ((android.graphics.drawable.GradientDrawable) h.quote.getBackground())
                    .setColor(mine ? 0x26FFFFFF : androidx.core.graphics.ColorUtils.setAlphaComponent(nameCol, 0x1C));
            h.quote.setOnClickListener(v -> {
                ChatActivity a = getActivity(v);
                if (a != null) a.jumpToMessage(rid);
            });
        }
        ((ViewGroup.MarginLayoutParams) h.quote.getLayoutParams()).topMargin =
                fwd ? Math.round(4 * c.getResources().getDisplayMetrics().density) : 0;
        return true;
    }

    /** Картка над бульбашкою: фото (240×240), відео (обкладинка + ▶) або стікер (без фону). */
    private void bindVisual(MessageViewHolder h, Message message, MediaInfo media, boolean isImage, boolean isSticker, boolean isVideo) {
        float d = h.itemView.getResources().getDisplayMetrics().density;
        androidx.cardview.widget.CardView card = (androidx.cardview.widget.CardView) h.cardMessagePhoto;
        ViewGroup.LayoutParams lp = h.imgMessagePhoto.getLayoutParams();
        if (isSticker) {
            lp.width = lp.height = Math.round(150 * d);
            h.imgMessagePhoto.setScaleType(ImageView.ScaleType.FIT_CENTER);
            card.setCardBackgroundColor(Color.TRANSPARENT);
        } else if (isVideo) {
            lp.width = Math.round(250 * d);
            lp.height = Math.round(170 * d);
            h.imgMessagePhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.setCardBackgroundColor(0xFF1B2140);
        } else {
            lp.width = lp.height = Math.round(240 * d);
            h.imgMessagePhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.setCardBackgroundColor(0x33FFFFFF);
        }
        h.imgMessagePhoto.setLayoutParams(lp);
        if (h.videoPlay != null) h.videoPlay.setVisibility(isVideo ? View.VISIBLE : View.GONE);

        com.bumptech.glide.RequestManager g = Glide.with(h.itemView.getContext());
        if (isSticker && media.stickerLocal != null) {
            g.clear(h.imgMessagePhoto);
            h.imgMessagePhoto.setImageResource(MediaBinder.localSticker(media.stickerLocal));
        } else if (isSticker) {
            g.load(media.url).fitCenter().into(h.imgMessagePhoto);
        } else if (isVideo) {
            String vt = MediaInfo.videoThumb(media.url);
            g.load(MediaInfo.isLocal(vt) ? android.net.Uri.parse(vt) : vt).placeholder(R.drawable.lu_skeleton_bubble).centerCrop().into(h.imgMessagePhoto);
        } else {
            g.load(com.linkup.linkupmobile.utils.Img.photo(message.getImageUrl())).placeholder(R.drawable.lu_skeleton_bubble).centerCrop().into(h.imgMessagePhoto);
        }

        h.imgMessagePhoto.setOnClickListener(v -> {
            ChatActivity a = getActivity(v);
            if (a == null) return;
            if (isVideo || isImage) a.openMedia(message, v);
            else if (media.url != null) a.openMediaUrl(media.url, v, false);
        });
        h.imgMessagePhoto.setOnLongClickListener(v -> {
            ChatActivity a = getActivity(v);
            if (a == null) return false;
            a.showMessageContextMenu(h.itemView, h.cardMessagePhoto, message);
            return true;
        });
    }

    private void bindTime(MessageViewHolder h, Message m) {
        String t = m.getTimestamp() != null ? m.getTimestamp() : "";
        if (m.isEdited()) t = L.t("ред. ") + t;
        if (h.textTime != null) h.textTime.setText(t);
        if (h.photoTime != null) h.photoTime.setText(t);
    }

    private void bindStatus(MessageViewHolder h, Message m) {
        int icon;
        int tint;
        switch (m.getLocalStatus()) {
            case Message.STATUS_SENDING:
                icon = R.drawable.ic_access_time;
                tint = 0xB3FFFFFF;
                break;
            case Message.STATUS_READ:
                icon = R.drawable.ic_done_all;
                tint = Color.WHITE;
                break;
            default:
                icon = R.drawable.ic_check;
                tint = 0xCCFFFFFF;
        }
        for (ImageView iv : new ImageView[]{h.imgStatus, h.photoStatus}) {
            if (iv == null) continue;
            iv.animate().cancel();
            iv.setRotation(0f);
            iv.setImageResource(icon);
            iv.setColorFilter(tint);
            if (m.getLocalStatus() == Message.STATUS_SENDING) {
                iv.animate().rotationBy(360f).setDuration(2000)
                        .setInterpolator(new android.view.animation.LinearInterpolator())
                        .withEndAction(() -> iv.setRotation(0)).start();
            }
        }
    }

    // ═════════════ Часткові оновлення ═════════════

    @Override
    public void onBindViewHolder(@NonNull MessageViewHolder h, int position, @NonNull List<Object> payloads) {
        if (payloads.isEmpty()) {
            super.onBindViewHolder(h, position, payloads);
            return;
        }
        Message message = messageList.get(position);
        if (payloads.contains("ALBUM")) { onBindViewHolder(h, position); return; }
        if (albumTail(position)) return; // схований рядок альбому — показує картка першого
        if (payloads.contains("SEARCH") && h.textContent != null && h.baseText != null)
            h.textContent.setText(marked(h.baseText, h.baseMine, h.textContent.getContext()));
        if (payloads.contains("PICK")) applyPick(h, message);
        for (Object p : payloads) {
            if ("GROUP".equals(p)) {
                bindGroup(h, position);
            } else if ("FLIGHT_FINISHED".equals(p)) {
                // Політ скінчився — оригінальна бульбашка стає на місце клону
                if (h.bubble != null) {
                    boolean hasText = message.getContent() != null && !message.getContent().isEmpty();
                    h.bubble.setVisibility(hasText ? View.VISIBLE : View.GONE);
                    h.bubble.setAlpha(1f);
                }
            } else if ("EDIT_ANIMATION".equals(p)) {
                if (h.textContent != null) {
                    h.baseText = com.linkup.linkupmobile.ui.chat.Mentions.decorate(h.textContent.getContext(), message.getContent(), isMine(message));
                    h.baseMine = isMine(message);
                    h.textContent.setText(marked(h.baseText, h.baseMine, h.textContent.getContext()));
                }
                if (h.bubble instanceof ViewGroup)
                    com.linkup.linkupmobile.ui.chat.LinkPreview.bind((ViewGroup) h.bubble, message.getContent(), isMine(message), linkPreviews);
                bindTime(h, message);
                if (h.bubble != null) {
                    h.bubble.setVisibility(View.VISIBLE);
                    h.bubble.animate().cancel();
                    h.bubble.setScaleX(0.92f);
                    h.bubble.setScaleY(0.92f);
                    h.bubble.setAlpha(0.5f);
                    h.bubble.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                            .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
                }
            } else if ("KB".equals(p)) {
                boolean kb = bindKb(h, message);
                if (kb && h.bubble != null && h.bubble.getVisibility() == View.GONE) h.bubble.setVisibility(View.VISIBLE);
            } else if ("TIME".equals(p)) {
                bindTime(h, message);
                if (isMine(message)) bindStatus(h, message);
            } else if ("HEAD".equals(p)) {
                bindHead(h, message, isMine(message), position);
            } else if ("REACTIONS".equals(p)) {
                h.bound = message;
                ReactionChips.bind(h.reactionsRow, message, isMine(message), takePop(message.getId()), this::onChip);
            } else if ("STATUS".equals(p)) {
                if (isMine(message)) bindStatus(h, message);
            }
        }
    }

    /**
     * Нові повідомлення «вистрибують» знизу зі свого боку на пружині (як в iMessage): швидкий старт,
     * ледь помітний переліт і м'яке осідання. Пружина підхоплює швидкість, тож пачка повідомлень не смикається.
     */
    private void setAnimation(View v, int position, boolean isMine) {
        if (position > lastAnimatedPosition) {
            float dp = v.getResources().getDisplayMetrics().density;
            v.animate().cancel();
            v.setPivotX(isMine ? v.getWidth() : 0);
            v.setPivotY(v.getHeight());
            v.setAlpha(0f);
            v.setScaleX(0.86f);
            v.setScaleY(0.86f);
            v.setTranslationX((isMine ? 14 : -14) * dp);
            v.setTranslationY(26 * dp);
            v.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).setInterpolator(EASE).start();
            com.linkup.linkupmobile.utils.Springs.to(v, androidx.dynamicanimation.animation.DynamicAnimation.TRANSLATION_Y, 0f, 520f, 0.72f);
            com.linkup.linkupmobile.utils.Springs.to(v, androidx.dynamicanimation.animation.DynamicAnimation.TRANSLATION_X, 0f, 520f, 0.8f);
            com.linkup.linkupmobile.utils.Springs.to(v, androidx.dynamicanimation.animation.DynamicAnimation.SCALE_X, 1f, 600f, 0.62f);
            com.linkup.linkupmobile.utils.Springs.to(v, androidx.dynamicanimation.animation.DynamicAnimation.SCALE_Y, 1f, 600f, 0.62f);
            lastAnimatedPosition = position;
        } else {
            v.animate().cancel();
            com.linkup.linkupmobile.utils.Springs.cancel(v);
            v.setAlpha(1f);
            v.setScaleX(1f);
            v.setScaleY(1f);
            v.setTranslationX(0f);
            v.setTranslationY(0f);
            v.setRotation(0f);
        }
    }

    private ChatActivity getActivity(View view) {
        Context c = view.getContext();
        while (c instanceof android.content.ContextWrapper) {
            if (c instanceof ChatActivity) return (ChatActivity) c;
            c = ((android.content.ContextWrapper) c).getBaseContext();
        }
        return null;
    }

    private final java.util.Map<String, String> pops = new java.util.HashMap<>();

    /** Щойно поставлена реакція: її чип "вистрибне" при наступному оновленні. */
    public void markPop(String messageId, String emoji) { if (messageId != null && emoji != null) pops.put(messageId, emoji); }

    private String takePop(String id) { return id != null ? pops.remove(id) : null; }

    private void onChip(Message m, String emoji, View from) {
        ChatActivity a = getActivity(from);
        if (a != null) a.toggleReaction(m, emoji);
    }

    public void addMessage(Message newMessage) {
        if (newMessage == null) return;
        if (!messageList.isEmpty()) {
            Message last = messageList.get(messageList.size() - 1);
            if (newMessage.getId() != null && newMessage.getId().equals(last.getId())) return;
        }
        messageList.add(newMessage);
        notifyItemInserted(messageList.size() - 1);
    }

    @Override
    public int getItemCount() {
        return messageList != null ? messageList.size() : 0;
    }

    static class MessageViewHolder extends RecyclerView.ViewHolder {
        TextView textContent, textTime, dateHeader, photoTime, textSenderName, avatarLetter;
        View container, bubble, photoTimeChip, avatarFrame, cardMessagePhoto, videoPlay;
        android.widget.FrameLayout mediaSlot;
        ImageView imgStatus, photoStatus, imgAvatar, imgMessagePhoto;
        com.linkup.linkupmobile.ui.custom.FlowRow reactionsRow;
        Message bound;
        /** Фото й підпис — одна бульбашка (картка зверху, текст знизу). */
        boolean joined;
        /** Текст бульбашки без підсвітки пошуку — щоб підсвітку можна було змінити без повного перемальовування. */
        CharSequence baseText;
        boolean baseMine;
        android.view.GestureDetector gestures;
        // шапка бульбашки: переслано / цитата відповіді
        android.widget.LinearLayout head, quote;
        TextView fwdLabel, quoteName, quoteText;
        View quoteBar;

        /** Шапка створюється один раз на рядок і вставляється першою дитиною бульбашки (tag="head"). */
        private void buildHead(Context c, ViewGroup b) {
            float d = c.getResources().getDisplayMetrics().density;
            head = new android.widget.LinearLayout(c);
            head.setOrientation(android.widget.LinearLayout.VERTICAL);
            head.setTag("head");
            head.setVisibility(View.GONE);

            fwdLabel = new TextView(c);
            fwdLabel.setTextSize(12.5f);
            fwdLabel.setTypeface(com.linkup.linkupmobile.utils.LuFont.semibold());
            fwdLabel.setSingleLine(true);
            fwdLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
            android.graphics.drawable.Drawable ic = androidx.core.content.ContextCompat.getDrawable(c, R.drawable.lu_ic_forward);
            if (ic != null) {
                ic = ic.mutate();
                int s = Math.round(14 * d);
                ic.setBounds(0, 0, s, s);
                fwdLabel.setCompoundDrawablesRelative(ic, null, null, null);
                fwdLabel.setCompoundDrawablePadding(Math.round(4 * d));
            }
            head.addView(fwdLabel, new android.widget.LinearLayout.LayoutParams(-2, -2));

            quote = new android.widget.LinearLayout(c);
            android.graphics.drawable.GradientDrawable qb = new android.graphics.drawable.GradientDrawable();
            qb.setCornerRadius(10 * d);
            quote.setBackground(qb);
            quoteBar = new View(c);
            android.graphics.drawable.GradientDrawable bb = new android.graphics.drawable.GradientDrawable();
            bb.setCornerRadius(2 * d);
            quoteBar.setBackground(bb);
            android.widget.LinearLayout.LayoutParams bl = new android.widget.LinearLayout.LayoutParams(Math.round(3 * d), -1);
            bl.setMargins(Math.round(5 * d), Math.round(5 * d), 0, Math.round(5 * d));
            quote.addView(quoteBar, bl);
            android.widget.LinearLayout t = new android.widget.LinearLayout(c);
            t.setOrientation(android.widget.LinearLayout.VERTICAL);
            t.setPadding(Math.round(8 * d), Math.round(4 * d), Math.round(10 * d), Math.round(5 * d));
            quoteName = new TextView(c);
            quoteName.setTextSize(12.5f);
            quoteName.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            quoteName.setSingleLine(true);
            quoteName.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.addView(quoteName);
            quoteText = new TextView(c);
            quoteText.setTextSize(13f);
            quoteText.setSingleLine(true);
            quoteText.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.addView(quoteText);
            quote.addView(t, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
            head.addView(quote, new android.widget.LinearLayout.LayoutParams(-1, -2));

            b.addView(head, 0, new ViewGroup.LayoutParams(-2, -2));
        }

        MessageViewHolder(@NonNull View v) {
            super(v);
            textContent = v.findViewById(R.id.textMessageContent);
            textTime = v.findViewById(R.id.textMessageTime);
            dateHeader = v.findViewById(R.id.dateHeader);
            container = v.findViewById(R.id.msgContainerLayout);
            bubble = v.findViewById(R.id.msgBubble);
            cardMessagePhoto = v.findViewById(R.id.cardMessagePhoto);
            imgMessagePhoto = v.findViewById(R.id.imgMessagePhoto);
            videoPlay = v.findViewById(R.id.videoPlay);
            mediaSlot = v.findViewById(R.id.mediaSlot);
            photoTimeChip = v.findViewById(R.id.photoTimeChip);
            photoTime = v.findViewById(R.id.photoTime);
            photoStatus = v.findViewById(R.id.photoStatus);
            imgStatus = v.findViewById(R.id.iconStatus);
            avatarFrame = v.findViewById(R.id.cardAvatar);
            imgAvatar = v.findViewById(R.id.imgSenderAvatar);
            avatarLetter = v.findViewById(R.id.avatarLetter);
            textSenderName = v.findViewById(R.id.textSenderName);
            reactionsRow = v.findViewById(R.id.reactionsRow);
            if (bubble instanceof ViewGroup) buildHead(v.getContext(), (ViewGroup) bubble);
            // подвійний тап по бульбашці — швидка реакція 👍 (як подвійний клік на десктопі)
            gestures = new android.view.GestureDetector(v.getContext(), new android.view.GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(android.view.MotionEvent e) { return true; }
                @Override public boolean onSingleTapConfirmed(android.view.MotionEvent e) {
                    // тап по ~тегу — профіль цієї людини
                    String tag = com.linkup.linkupmobile.ui.chat.Mentions.tagAt(textContent, e.getRawX(), e.getRawY());
                    if (tag == null) return false;
                    android.content.Context c = v.getContext();
                    while (c instanceof android.content.ContextWrapper && !(c instanceof ChatActivity)) c = ((android.content.ContextWrapper) c).getBaseContext();
                    if (c instanceof ChatActivity) ((ChatActivity) c).openMention(tag);
                    return true;
                }
                @Override public boolean onDoubleTap(android.view.MotionEvent e) {
                    android.content.Context c = v.getContext();
                    while (c instanceof android.content.ContextWrapper && !(c instanceof ChatActivity)) c = ((android.content.ContextWrapper) c).getBaseContext();
                    if (c instanceof ChatActivity && bound != null) ((ChatActivity) c).quickReact(bound, e.getRawX(), e.getRawY());
                    return true;
                }
            });
            View.OnTouchListener feed = (x, e) -> { gestures.onTouchEvent(e); return false; };
            if (bubble != null) bubble.setOnTouchListener(feed);
            if (textContent != null) textContent.setOnTouchListener(feed);
        }
    }
}
