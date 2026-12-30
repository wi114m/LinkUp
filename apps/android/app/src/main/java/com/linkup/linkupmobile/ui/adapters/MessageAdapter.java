package com.linkup.linkupmobile.ui.adapters;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.RequestManager;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.linkup.linkupmobile.utils.LetterAvatar;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.ContentFormat;
import com.linkup.linkupmobile.data.api.MediaInfo;
import com.linkup.linkupmobile.data.api.MediaRestore;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.repository.Bots;
import com.linkup.linkupmobile.ui.chat.AlbumGrid;
import com.linkup.linkupmobile.ui.chat.BotUi;
import com.linkup.linkupmobile.ui.chat.ChatActivity;
import com.linkup.linkupmobile.ui.chat.IMessageBubble;
import com.linkup.linkupmobile.ui.chat.LinkPreview;
import com.linkup.linkupmobile.ui.chat.MediaBinder;
import com.linkup.linkupmobile.ui.chat.Mentions;
import com.linkup.linkupmobile.ui.chat.ReactionChips;
import com.linkup.linkupmobile.ui.chat.SpoilerSpan;
import com.linkup.linkupmobile.ui.custom.ClockDrawable;
import com.linkup.linkupmobile.ui.custom.FlowRow;
import com.linkup.linkupmobile.utils.A11y;
import com.linkup.linkupmobile.utils.AppPrefs;
import com.linkup.linkupmobile.utils.AutoDownload;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.ChatLook;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.MultiReply;
import com.linkup.linkupmobile.utils.Spoiler;
import com.linkup.linkupmobile.utils.Springs;
import com.linkup.linkupmobile.utils.theme.ThemeRuntime;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;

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

    // Поява нових повідомлень (як у Telegram: виїжджає з поля вводу, а не «вистрибує»)

    private final Set<String> seenRows = new HashSet<>();
    private final Map<String, Long> arrived = new HashMap<>();
    private final long createdAt = SystemClock.uptimeMillis();

    private void arrive(MessageViewHolder h, Message m, int position, boolean mine) {
        View v = h.itemView;
        String id = m.getId();
        if (id == null) return;
        // ключ без id: тимчасове повідомлення після надсилання отримує справжній id — двічі не анімуємо
        String key = (m.getSenderId() != null ? m.getSenderId() : "") + '\u0001' + (m.getRaw() != null ? m.getRaw() : m.getContent());
        boolean fresh = seenRows.add(id);
        long now = SystemClock.uptimeMillis();
        boolean recentSame = arrived.containsKey(key) && now - arrived.get(key) < 6000;
        if (!fresh || recentSame || now - createdAt < 1500 || position < getItemCount() - 2
                || !DesignConcept.motion()) return;
        arrived.put(key, now);
        v.animate().cancel();
        v.setPivotX(mine ? v.getWidth() : 0f);
        v.setPivotY(v.getHeight());
        float d = v.getResources().getDisplayMetrics().density;
        v.setTranslationY(mine ? 34 * d : 18 * d);
        v.setScaleX(mine ? 0.92f : 0.96f);
        v.setScaleY(mine ? 0.92f : 0.96f);
        v.setAlpha(mine ? 0.35f : 0f);
        v.animate().translationY(0f).scaleX(1f).scaleY(1f).alpha(1f)
                .setStartDelay(0)
                .setDuration(mine ? 300 : 260)
                .setInterpolator(new PathInterpolator(0.2f, 0.9f, 0.25f, 1f))
                .setListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationCancel(Animator an) { settleRow(v); }
                    @Override public void onAnimationEnd(Animator an) { v.animate().setListener(null); }
                }).start();
    }

    private static void settleRow(View v) {
        v.animate().setListener(null);
        v.setTranslationY(0f);
        v.setScaleX(1f);
        v.setScaleY(1f);
        v.setAlpha(1f);
    }

    @Override
    public void onViewRecycled(@NonNull MessageViewHolder h) {
        h.itemView.animate().cancel();
        settleRow(h.itemView);
        super.onViewRecycled(h);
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
        if (h.textContent != null) h.textContent.setTextSize(AppPrefs.textSize(parent.getContext()));
        return h;
    }

    // Групування й дати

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
            if (!mine && m.isMentionsMe()) h.bubble.setBackground(Mentions.mentionBubble(h.bubble.getContext(), last));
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
    private static Drawable bubbleBg(Context c, boolean mine, boolean first, boolean last, boolean joined) {
        float d = c.getResources().getDisplayMetrics().density;
        int col;
        if (mine) {
            col = LuTheme.accent(c);
            TypedValue tv = new TypedValue();
            if (c.getTheme().resolveAttribute(R.attr.luAccent, tv, true) && tv.type >= TypedValue.TYPE_FIRST_COLOR_INT
                    && tv.type <= TypedValue.TYPE_LAST_COLOR_INT) col = tv.data;
            // тема з файлу: окремий колір своїх бульбашок або її акцент
            Integer themed = ThemeRuntime.value("bubbleOut");
            if (themed == null) themed = ThemeRuntime.accent();
            if (themed != null) col = themed;
            Integer own = ChatLook.currentBubble(); // оформлення цього чату
            if (own != null) col = own;
        } else {
            col = c.getColor(R.color.lu_bubble_in);
        }
        if (DesignConcept.enabled(c)) // тестовий концепт (лише debug + прихований перемикач)
            return DesignConcept.bubble(c, mine, first, last, col);
        return new IMessageBubble(d, col, mine, first, last, joined);
    }

    /** Картка з нижніми прямими кутами — щоб підпис під нею читався як частина тієї ж бульбашки. */
    private static final ViewOutlineProvider JOIN_OUTLINE = new ViewOutlineProvider() {
        @Override public void getOutline(View v, Outline o) {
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
        h.cardMessagePhoto.setOutlineProvider(joined ? JOIN_OUTLINE : ViewOutlineProvider.BACKGROUND);
        h.cardMessagePhoto.setClipToOutline(true);
        h.cardMessagePhoto.invalidateOutline();
    }

    /** Прев'ю посилань: увімкнені в налаштуваннях і чат не секретний. */
    private boolean linkPreviews = true;

    public void setLinkPreviews(boolean on) { linkPreviews = on; }

    // Пошук у чаті: підсвітка збігів

    private String search;

    /** Запит пошуку в чаті (null — пошук закрили): збіги в бульбашках підсвічуються. */
    public void setSearch(String q) {
        String n = q == null || q.trim().isEmpty() ? null : q.trim();
        if (Objects.equals(n, search)) return;
        search = n;
        notifyItemRangeChanged(0, getItemCount(), "SEARCH");
    }

    /** Повідомлення, де вже відкрили спойлер (поки працює застосунок). */
    private static final Set<String> revealedSpoilers = new HashSet<>();

    /** Текст із ~тегами й спойлерами ||…|| (затерті, доки не торкнуться). */
    private CharSequence spoilered(Context c, Message m, String content, boolean mine) {
        if (!Spoiler.has(content))
            return Mentions.decorate(c, content, mine);
        Spoiler.Parsed p = Spoiler.parse(content);
        SpannableString s = new SpannableString(Mentions.decorate(c, p.text, mine));
        boolean open = m.getId() != null && revealedSpoilers.contains(m.getId());
        int col = mine ? 0xCCFFFFFF : ColorUtils.setAlphaComponent(c.getColor(R.color.lu_text_secondary), 0xCC);
        for (int[] r : p.ranges) {
            SpoilerSpan sp = new SpoilerSpan(col);
            sp.revealed = open;
            s.setSpan(sp, r[0], r[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return s;
    }

    /** Тап по повідомленню із затертим спойлером — відкрити. true — було що відкривати. */
    static boolean revealSpoiler(MessageViewHolder h) {
        if (h.textContent == null || h.bound == null || !(h.textContent.getText() instanceof Spanned)) return false;
        Spanned t = (Spanned) h.textContent.getText();
        SpoilerSpan[] sp = t.getSpans(0, t.length(), SpoilerSpan.class);
        boolean any = false;
        for (SpoilerSpan x : sp) if (!x.revealed) { x.revealed = true; any = true; }
        if (!any) return false;
        if (h.bound.getId() != null) revealedSpoilers.add(h.bound.getId());
        if (h.baseText instanceof Spanned) { // підсвітка пошуку будує копію з baseText — там теж відкрити
            for (SpoilerSpan x : ((Spanned) h.baseText).getSpans(0, h.baseText.length(),
                    SpoilerSpan.class)) x.revealed = true;
        }
        h.textContent.setText(h.textContent.getText()); // перемалювати
        h.textContent.announceForAccessibility(h.textContent.getText());
        return true;
    }

    private CharSequence marked(CharSequence base, boolean mine, Context c) {
        if (search == null || base == null) return base;
        String hay = base.toString().toLowerCase(Locale.ROOT);
        String needle = search.toLowerCase(Locale.ROOT);
        if (hay.length() != base.length()) return base; // рідкісні літери змінюють довжину — без підсвітки
        int at = hay.indexOf(needle);
        if (at < 0) return base;
        SpannableStringBuilder b = new SpannableStringBuilder(base);
        int bg = mine ? 0x66FFFFFF : ColorUtils.setAlphaComponent(LuTheme.accent(c), 0x55);
        while (at >= 0) {
            b.setSpan(new BackgroundColorSpan(bg), at, at + needle.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            at = hay.indexOf(needle, at + needle.length());
        }
        return b;
    }

    // Вибір кількох повідомлень

    private final Set<String> picked = new LinkedHashSet<>();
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
        List<Message> out = new ArrayList<>();
        for (Message m : messageList) if (m.getId() != null && picked.contains(m.getId())) out.add(m);
        return out;
    }

    /** Усі медіа альбому, до якого належить повідомлення (або воно саме). */
    public List<Message> albumMembers(Message m) {
        int p = messageList.indexOf(m);
        if (p < 0 && m != null && m.getId() != null) // старий об'єкт після оновлення списку — шукаємо за id
            for (int i = 0; i < messageList.size(); i++) if (m.getId().equals(messageList.get(i).getId())) { p = i; break; }
        if (p < 0 || albumOf(m) == null) return Collections.singletonList(m);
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
    private static final class PickMark extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path tick = new Path();
        private final boolean on;
        private final float d;
        private final int accent, hint;

        PickMark(Context c, boolean on) {
            this.on = on;
            d = c.getResources().getDisplayMetrics().density;
            accent = LuTheme.accent(c);
            hint = c.getColor(R.color.lu_text_hint);
        }

        @Override public void draw(@NonNull Canvas c) {
            Rect b = getBounds();
            if (on) {
                p.setStyle(Paint.Style.FILL);
                p.setColor((accent & 0x00FFFFFF) | 0x1C000000);
                c.drawRect(b, p);
            }
            float r = 11 * d, cx = b.left + 25 * d, cy = b.exactCenterY();
            if (on) {
                p.setColor(accent);
                c.drawCircle(cx, cy, r, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.2f * d);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                p.setColor(Color.WHITE);
                tick.reset();
                tick.moveTo(cx - 5 * d, cy + 0.2f * d);
                tick.lineTo(cx - 1.5f * d, cy + 3.6f * d);
                tick.lineTo(cx + 5 * d, cy - 3.4f * d);
                c.drawPath(tick, p);
            } else {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.6f * d);
                p.setColor(hint);
                c.drawCircle(cx, cy, r, p);
            }
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // Альбоми

    private final Map<Message, Object[]> infoCache = new WeakHashMap<>();
    /** Підпис учасників показаного альбому (id першого → підпис) і сховані рядки — щоб знати, що перемалювати. */
    private final Map<String, String> albumShown = new HashMap<>();
    private final Set<String> hiddenRows = new HashSet<>();
    private final Set<Message> flying = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean albumsPosted;

    private MediaInfo info(Message m) {
        String raw = m != null ? m.getRaw() : null;
        if (m == null) return MediaInfo.parse(null);
        Object[] c = infoCache.get(m);
        if (c != null && Objects.equals(c[0], raw)) return (MediaInfo) c[1];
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
        List<Message> out = new ArrayList<>();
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
        AlbumGrid g = box.findViewWithTag(AlbumGrid.TAG);
        if (items == null) {
            if (g != null) g.setVisibility(View.GONE);
            h.imgMessagePhoto.setVisibility(View.VISIBLE);
            return;
        }
        if (g == null) {
            g = new AlbumGrid(h.itemView.getContext());
            box.addView(g, 0, new FrameLayout.LayoutParams(-2, -2));
        }
        g.setVisibility(View.VISIBLE);
        Glide.with(h.itemView.getContext()).clear(h.imgMessagePhoto);
        h.imgMessagePhoto.setVisibility(View.GONE);
        if (h.videoPlay != null) h.videoPlay.setVisibility(View.GONE);
        ((CardView) h.cardMessagePhoto).setCardBackgroundColor(0x33FFFFFF);
        g.bind(items, this::isFlying, new AlbumGrid.Tap() {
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
            Glide.with(h.itemView.getContext()).load(Img.avatar(m.getSenderAvatarUrl()))
                    .placeholder(LetterAvatar.of(m.getSenderName())).error(LetterAvatar.of(m.getSenderName()))
                    .transform(AvatarCrop.get()).into(h.imgAvatar);
        } else {
            Glide.with(h.itemView.getContext()).clear(h.imgAvatar);
            h.imgAvatar.setImageDrawable(LetterAvatar.of(m.getSenderName()));
        }
        h.imgAvatar.setOnClickListener(v -> {
            ChatActivity a = getActivity(v);
            if (a != null) a.expandUserProfile(h.imgAvatar, m.getSenderId(), m.getSenderAvatarUrl());
        });
    }

    // Основне прив'язування

    @Override
    public void onBindViewHolder(@NonNull MessageViewHolder h, int position) {
        Message message = messageList.get(position);
        if (albumTail(position)) { hideRow(h, message, position); return; }
        showRow(h, message);
        boolean isMe = isMine(message);
        arrive(h, message, position, isMe);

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
                || type == MediaInfo.Type.CAPSULE || type == MediaInfo.Type.POLL;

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
            h.baseText = hasText ? spoilered(h.textContent.getContext(), message, content, isMe) : null;
            h.baseMine = isMe;
            h.textContent.setText(h.baseText != null ? marked(h.baseText, isMe, h.textContent.getContext()) : "");
            h.textContent.setVisibility(hasText ? View.VISIBLE : View.GONE);
        }
        // прев'ю першого посилання — лише під звичайним текстом
        if (h.bubble instanceof ViewGroup)
            LinkPreview.bind((ViewGroup) h.bubble,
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
        bindA11y(h, message, tail, album != null ? album.size() : 0);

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

    // Переслано / відповідь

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

    /**
     * TalkBack: увесь рядок читається одним реченням — хто, коли, що (медіа — словами), статус мого.
     * Окремі кнопки всередині (відтворити, відкрити фото) лишаються доступними.
     */
    private void bindA11y(MessageViewHolder h, Message m, Message tail, int albumSize) {
        String raw = m.getRaw() != null ? m.getRaw() : m.getContent();
        String body;
        if (albumSize > 1) body = L.t("Альбом:") + " " + albumSize;
        else {
            body = raw != null ? ContentFormat.displayText(raw) : "";
            if (body == null || body.isEmpty()) body = m.getContent() != null ? m.getContent() : "";
        }
        boolean mine = isMine(m);
        h.itemView.setContentDescription(A11y.message(
                mine ? null : displayName(h.itemView, m), body, tail.getTimestamp(), mine, tail.getLocalStatus(), m.isEdited()));
        // «Натисніть, щоб завантажити» (автозавантаження вимкнено) не перетираємо
        if (h.imgMessagePhoto != null && !L.t("Натисніть, щоб завантажити").contentEquals(
                h.imgMessagePhoto.getContentDescription() != null ? h.imgMessagePhoto.getContentDescription() : "")) {
            MediaInfo.Type t = info(m).type;
            h.imgMessagePhoto.setContentDescription(t == MediaInfo.Type.VIDEO ? L.t("Відео, відкрити")
                    : t == MediaInfo.Type.STICKER ? L.t("Стікер") : L.t("Фото, відкрити"));
        }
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
        List<List<Bots.Btn>> rows = mine || m.getId() == null ? null : Bots.keyboard(m.getId());
        return BotUi.bindKeyboard((ViewGroup) h.bubble, m.getId(), rows, mine, (id, b, v) -> {
            ChatActivity a = getActivity(v);
            if (a != null) a.pressBotButton(id, b, v);
        });
    }

    /** Короткий текст повідомлення для цитати. */
    public static String quoteText(Message o) {
        if (o == null) return "";
        if (o.getImageUrl() != null && !o.getImageUrl().isEmpty()) return ContentFormat.PHOTO_PLACEHOLDER;
        String raw = o.getRaw() != null ? o.getRaw() : o.getContent();
        String t = ContentFormat.previewText(raw);
        return t != null ? t.replace('\n', ' ') : "";
    }

    /** Малює шапку; false — шапки немає. */
    private boolean bindHead(MessageViewHolder h, Message m, boolean mine, int position) {
        if (h.head == null) return false;
        boolean fwd = m.isForwarded();
        List<String> qids = m.quoteIds();
        boolean multi = qids.size() >= MultiReply.MIN;
        String rid = qids.size() == 1 ? qids.get(0) : null;
        if (!fwd && qids.isEmpty()) {
            h.head.setVisibility(View.GONE);
            return false;
        }
        Context c = h.itemView.getContext();
        int accent = LuTheme.accent(c);
        h.head.setVisibility(View.VISIBLE);

        h.fwdLabel.setVisibility(fwd ? View.VISIBLE : View.GONE);
        if (fwd) {
            int col = mine ? 0xE6FFFFFF : accent;
            h.fwdLabel.setText(L.t("Переслано від") + " " + forwardName(h.itemView, m));
            h.fwdLabel.setTextColor(col);
            Drawable ic = h.fwdLabel.getCompoundDrawablesRelative()[0];
            if (ic != null) ic.setTint(col);
        }

        ChatActivity host = getActivity(h.itemView);
        boolean complete = host != null && host.historyComplete();
        h.quote.setVisibility(rid != null ? View.VISIBLE : View.GONE);
        bindMultiQuotes(h, multi ? qids : null, mine, fwd, position, complete, accent);
        if (rid != null) {
            Message o = find(rid, position);
            MultiReply.Status st = MultiReply.resolve(o != null, complete);
            String name = o == null ? L.message() : (isMine(o) ? L.t("Ви") : displayName(h.itemView, o));
            String txt = st == MultiReply.Status.DELETED ? L.t("Повідомлення видалено")
                    : o == null ? L.t("Натисніть, щоб знайти") : quoteText(o);
            h.quoteName.setText(name);
            h.quoteText.setText(Spoiler.mask(txt));
            int nameCol = mine ? 0xFFFFFFFF : (o != null && !isMine(o) && isGroupChat ? nameColor(o.getSenderId()) : accent);
            h.quoteName.setTextColor(nameCol);
            h.quoteText.setTextColor(mine ? 0xD9FFFFFF : c.getColor(R.color.lu_text_secondary));
            ((GradientDrawable) h.quoteBar.getBackground()).setColor(mine ? 0xFFFFFFFF : nameCol);
            ((GradientDrawable) h.quote.getBackground())
                    .setColor(mine ? 0x26FFFFFF : ColorUtils.setAlphaComponent(nameCol, 0x1C));
            h.quote.setOnClickListener(v -> {
                ChatActivity a = getActivity(v);
                if (a != null) a.jumpToMessage(rid);
            });
        }
        ((ViewGroup.MarginLayoutParams) h.quote.getLayoutParams()).topMargin =
                fwd ? Math.round(4 * c.getResources().getDisplayMetrics().density) : 0;
        return true;
    }

    /**
     * Відповідь на кілька повідомлень: компактний блок — по рядку «Ім'я: текст» на цитату.
     * Тап по рядку — до оригіналу з підсвіткою; видаленого оригіналу немає — «Повідомлення видалено».
     */
    private void bindMultiQuotes(MessageViewHolder h, List<String> ids, boolean mine, boolean fwd, int position, boolean complete, int accent) {
        if (ids == null) {
            if (h.multiQuotes != null) h.multiQuotes.setVisibility(View.GONE);
            return;
        }
        Context c = h.itemView.getContext();
        float d = c.getResources().getDisplayMetrics().density;
        if (h.multiQuotes == null) {
            h.multiQuotes = new LinearLayout(c);
            h.multiQuotes.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(10 * d);
            h.multiQuotes.setBackground(bg);
            h.multiQuotes.setPadding(Math.round(4 * d), Math.round(3 * d), Math.round(8 * d), Math.round(3 * d));
            h.head.addView(h.multiQuotes, new LinearLayout.LayoutParams(-1, -2));
        }
        h.multiQuotes.setVisibility(View.VISIBLE);
        ((GradientDrawable) h.multiQuotes.getBackground())
                .setColor(mine ? 0x26FFFFFF : ColorUtils.setAlphaComponent(accent, 0x1C));
        ((ViewGroup.MarginLayoutParams) h.multiQuotes.getLayoutParams()).topMargin = fwd ? Math.round(4 * d) : 0;
        while (h.multiQuotes.getChildCount() > ids.size()) h.multiQuotes.removeViewAt(h.multiQuotes.getChildCount() - 1);
        for (int i = 0; i < ids.size(); i++) {
            TextView row;
            if (i < h.multiQuotes.getChildCount()) row = (TextView) h.multiQuotes.getChildAt(i);
            else {
                row = new TextView(c);
                row.setTextSize(12.5f);
                row.setSingleLine(true);
                row.setEllipsize(TextUtils.TruncateAt.END);
                row.setPadding(Math.round(6 * d), Math.round(2 * d), 0, Math.round(2 * d));
                GradientDrawable bar = new GradientDrawable();
                bar.setSize(Math.round(3 * d), Math.round(14 * d));
                bar.setCornerRadius(2 * d);
                row.setCompoundDrawablesRelativeWithIntrinsicBounds(bar, null, null, null);
                row.setCompoundDrawablePadding(Math.round(6 * d));
                h.multiQuotes.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            final String id = ids.get(i);
            Message o = find(id, position);
            MultiReply.Status st = MultiReply.resolve(o != null, complete);
            int nameCol = mine ? 0xFFFFFFFF : (o != null && !isMine(o) && isGroupChat ? nameColor(o.getSenderId()) : accent);
            SpannableStringBuilder sb = new SpannableStringBuilder();
            if (o != null) {
                sb.append(isMine(o) ? L.t("Ви") : displayName(h.itemView, o)).append(": ");
                sb.setSpan(new StyleSpan(Typeface.BOLD), 0, sb.length(), 0);
                sb.setSpan(new ForegroundColorSpan(nameCol), 0, sb.length(), 0);
                sb.append(quoteText(o));
            } else {
                sb.append(st == MultiReply.Status.DELETED
                        ? L.t("Повідомлення видалено") : L.t("Натисніть, щоб знайти"));
                sb.setSpan(new StyleSpan(Typeface.ITALIC), 0, sb.length(), 0);
            }
            row.setText(sb);
            row.setTextColor(mine ? 0xD9FFFFFF : c.getColor(R.color.lu_text_secondary));
            Drawable bar = row.getCompoundDrawablesRelative()[0];
            if (bar instanceof GradientDrawable)
                ((GradientDrawable) bar).setColor(mine ? 0xFFFFFFFF : nameCol);
            row.setOnClickListener(st == MultiReply.Status.DELETED ? null : v -> {
                ChatActivity a = getActivity(v);
                if (a != null) a.jumpToMessage(id);
            });
            row.setClickable(st != MultiReply.Status.DELETED);
            row.setOnLongClickListener(v -> h.quote.performLongClick()); // довге натискання — меню повідомлення, як на цитаті
        }
    }

    /** Картка над бульбашкою: фото (240×240), відео (обкладинка + ▶) або стікер (без фону). */
    private void bindVisual(MessageViewHolder h, Message message, MediaInfo media, boolean isImage, boolean isSticker, boolean isVideo) {
        float d = h.itemView.getResources().getDisplayMetrics().density;
        CardView card = (CardView) h.cardMessagePhoto;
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

        RequestManager g = Glide.with(h.itemView.getContext());
        if (isSticker && media.stickerLocal != null) {
            g.clear(h.imgMessagePhoto);
            h.imgMessagePhoto.setImageResource(MediaBinder.localSticker(media.stickerLocal));
        } else if (isSticker) {
            withRestore(h, g.load(media.url).fitCenter().error(R.drawable.lu_media_gone), media.url).into(h.imgMessagePhoto);
        } else if (isVideo) {
            String vt = MediaInfo.videoThumb(media.url);
            if (deferMedia(h, isMine(message), AutoDownload.Kind.VIDEO, vt, g)) {
                // автозавантаження вимкнено — лише кеш, інакше «завантажити»
            } else
            // без обкладинки (кадр ще вантажиться або файл в архіві) — заглушка; відео повертаємо разом з обкладинкою
            withRestore(h, g.load(MediaInfo.isLocal(vt) ? Uri.parse(vt) : vt).placeholder(R.drawable.lu_skeleton_bubble)
                    .error(R.drawable.lu_media_gone).centerCrop(), vt, media.url).into(h.imgMessagePhoto);
        } else {
            String pu = Img.photo(message.getImageUrl());
            if (!deferMedia(h, isMine(message), AutoDownload.Kind.PHOTO, pu, g))
            withRestore(h, g.load(pu).placeholder(R.drawable.lu_skeleton_bubble)
                    .error(R.drawable.lu_media_gone).centerCrop(), pu).into(h.imgMessagePhoto); // файл зник — охайна заглушка
        }

        final String probe = isVideo ? media.url : isSticker ? media.url : message.getImageUrl();
        final String deferredUrl = isVideo ? MediaInfo.videoThumb(media.url) : isImage ? Img.photo(message.getImageUrl()) : null;
        h.imgMessagePhoto.setOnClickListener(v -> {
            ChatActivity a = getActivity(v);
            if (a == null) return;
            // не завантажено через налаштування автозавантаження — перший дотик завантажує
            if (deferredUrl != null && Boolean.TRUE.equals(h.imgMessagePhoto.getTag(R.id.lu_deferred_tag))) {
                AutoDownload.allow(deferredUrl);
                int pos = h.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) notifyItemChanged(pos);
                return;
            }
            // файл зараз в архіві (або повертається) — пояснюємо, замість порожнього переглядача
            String st = MediaRestore.state(probe);
            if (st != null && !MediaRestore.AVAILABLE.equals(st)) {
                MediaRestore.explain(v.getContext(), st);
                return;
            }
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

    // Автозавантаження (Wi-Fi / мобільна)

    /**
     * Автозавантаження для цієї мережі вимкнено — показуємо лише те, що вже в кеші; немає — плитка «завантажити».
     * true — картинку вже обробили тут (виклику withRestore не треба).
     */
    private boolean deferMedia(MessageViewHolder h, boolean mine, AutoDownload.Kind kind,
                               String url, RequestManager g) {
        if (Boolean.TRUE.equals(h.imgMessagePhoto.getTag(R.id.lu_deferred_tag))) h.imgMessagePhoto.setContentDescription(null);
        h.imgMessagePhoto.setTag(R.id.lu_deferred_tag, null);
        if (url == null || MediaInfo.isLocal(url)
                || AutoDownload.shouldLoad(h.itemView.getContext(), kind, url, mine)) return false;
        h.imgMessagePhoto.setTag(R.id.lu_restore_tag, null);
        h.imgMessagePhoto.setTag(R.id.lu_deferred_tag, Boolean.TRUE);
        h.imgMessagePhoto.setContentDescription(L.t("Натисніть, щоб завантажити"));
        g.load(url).onlyRetrieveFromCache(true).centerCrop().placeholder(R.drawable.lu_media_tap_download)
                .error(R.drawable.lu_media_tap_download)
                .listener(new RequestListener<Drawable>() {
                    @Override public boolean onLoadFailed(@Nullable GlideException e, Object model,
                                                          @NonNull Target<Drawable> t, boolean first) {
                        return false;
                    }
                    @Override public boolean onResourceReady(@NonNull Drawable r, @NonNull Object model,
                                                             Target<Drawable> t,
                                                             @NonNull DataSource ds, boolean first) {
                        h.imgMessagePhoto.setTag(R.id.lu_deferred_tag, null); // уже в кеші — тап відкриває як завжди
                        return false;
                    }
                })
                .into(h.imgMessagePhoto);
        return true;
    }

    // Повернення з архіву

    private static final int RESTORE_TRIES = 10;
    private static final long RESTORE_RETRY_MS = 15_000;
    private final Map<String, Integer> restoreTries = new HashMap<>();

    /**
     * Файл не відкрився, а він наш (Supabase Storage) — найімовірніше, його прибрали, бо він уже в архіві на
     * сервері коледжу. Просимо повернути й перемальовуємо бульбашку кожні 15 с, поки не з'явиться.
     */
    private RequestBuilder<Drawable> withRestore(
            MessageViewHolder h, RequestBuilder<Drawable> rb, String... urls) {
        final Object token = new Object();
        h.imgMessagePhoto.setTag(R.id.lu_restore_tag, token);
        return rb.listener(new RequestListener<Drawable>() {
            @Override
            public boolean onLoadFailed(@Nullable GlideException e, Object model,
                                        @NonNull Target<Drawable> target, boolean first) {
                for (String u : urls) {
                    if (!MediaRestore.isOurs(u)) continue;
                    MediaRestore.request(u, state -> {
                        if (!MediaRestore.QUEUED.equals(state)
                                && !MediaRestore.AVAILABLE.equals(state)) return;
                        Integer n = restoreTries.get(u);
                        if (n != null && n >= RESTORE_TRIES) return;
                        restoreTries.put(u, n == null ? 1 : n + 1);
                        h.imgMessagePhoto.postDelayed(() -> {
                            if (h.imgMessagePhoto.getTag(R.id.lu_restore_tag) != token) return; // рядок уже інший
                            int pos = h.getBindingAdapterPosition();
                            if (pos != RecyclerView.NO_POSITION) notifyItemChanged(pos);
                        }, RESTORE_RETRY_MS);
                    });
                }
                return false; // заглушку (error) показує сам Glide
            }

            @Override
            public boolean onResourceReady(@NonNull Drawable resource, @NonNull Object model,
                                           Target<Drawable> target,
                                           @NonNull DataSource ds, boolean first) {
                for (String u : urls) { MediaRestore.loaded(u); restoreTries.remove(u); }
                return false;
            }
        });
    }

    private void bindTime(MessageViewHolder h, Message m) {
        String t = m.getTimestamp() != null ? m.getTimestamp() : "";
        if (m.isEdited()) t = L.t("ред. ") + t;
        if (m.getLocalStatus() == Message.STATUS_FAILED && isMine(m)) t = L.t("Повторити"); // тап по бульбашці — ще раз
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
            case Message.STATUS_FAILED:
                icon = R.drawable.lu_ic_error;
                tint = 0xFFFF5A5F; // червоний: не надіслано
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
            // те саме повідомлення щойно дійшло: годинник не підміняється, а «клацає» галочкою
            boolean arrived = iv.getTag(R.id.iconStatus) == m && m.getLocalStatus() == Message.STATUS_SENT;
            iv.setTag(R.id.iconStatus, m.getLocalStatus() == Message.STATUS_SENDING ? m : null);
            iv.animate().cancel();
            iv.setRotation(0f);
            iv.setScaleX(1f);
            iv.setScaleY(1f);
            if (m.getLocalStatus() != Message.STATUS_SENDING) iv.setImageResource(icon);
            else if (!(iv.getDrawable() instanceof ClockDrawable))
                iv.setImageDrawable(new ClockDrawable(iv.getResources().getDisplayMetrics().density,
                        DesignConcept.motion()));
            iv.setColorFilter(tint);
            if (arrived && DesignConcept.motion()) {
                iv.setScaleX(0.2f);
                iv.setScaleY(0.2f);
                iv.setRotation(-35f);
                iv.animate().scaleX(1f).scaleY(1f).rotation(0f).setDuration(320)
                        .setInterpolator(new OvershootInterpolator(2.4f)).start();
            }
        }
    }

    // Часткові оновлення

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
                    h.baseText = spoilered(h.textContent.getContext(), message, message.getContent(), isMine(message));
                    h.baseMine = isMine(message);
                    h.textContent.setText(marked(h.baseText, h.baseMine, h.textContent.getContext()));
                }
                if (h.bubble instanceof ViewGroup)
                    LinkPreview.bind((ViewGroup) h.bubble, message.getContent(), isMine(message), linkPreviews);
                bindTime(h, message);
                if (h.bubble != null) {
                    h.bubble.setVisibility(View.VISIBLE);
                    h.bubble.animate().cancel();
                    h.bubble.setScaleX(0.92f);
                    h.bubble.setScaleY(0.92f);
                    h.bubble.setAlpha(0.5f);
                    h.bubble.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(Motion.SLOW)
                            .setInterpolator(Motion.POP).start();
                }
            } else if ("MEDIA".equals(p)) { // голоси опитування чи текст голосового — без перемальовування рядка
                if (h.mediaSlot != null && h.mediaSlot.getVisibility() == View.VISIBLE)
                    MediaBinder.bind(h.mediaSlot, message, info(message), isMine(message), getActivity(h.itemView));
            } else if ("KB".equals(p)) {
                boolean kb = bindKb(h, message);
                if (kb && h.bubble != null && h.bubble.getVisibility() == View.GONE) h.bubble.setVisibility(View.VISIBLE);
            } else if ("TIME".equals(p) || "STATUS".equals(p)) {
                bindTime(h, message);
                if (isMine(message)) bindStatus(h, message);
                bindA11y(h, message, message, 0);
            } else if ("HEAD".equals(p)) {
                bindHead(h, message, isMine(message), position);
            } else if ("REACTIONS".equals(p)) {
                h.bound = message;
                ReactionChips.bind(h.reactionsRow, message, isMine(message), takePop(message.getId()), this::onChip);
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
            v.animate().alpha(1f).setDuration(Motion.FAST).setInterpolator(EASE).start();
            Springs.to(v, DynamicAnimation.TRANSLATION_Y, 0f, 520f, 0.72f);
            Springs.to(v, DynamicAnimation.TRANSLATION_X, 0f, 520f, 0.8f);
            Springs.to(v, DynamicAnimation.SCALE_X, 1f, 600f, 0.62f);
            Springs.to(v, DynamicAnimation.SCALE_Y, 1f, 600f, 0.62f);
            lastAnimatedPosition = position;
        } else {
            v.animate().cancel();
            Springs.cancel(v);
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
        while (c instanceof ContextWrapper) {
            if (c instanceof ChatActivity) return (ChatActivity) c;
            c = ((ContextWrapper) c).getBaseContext();
        }
        return null;
    }

    private final Map<String, String> pops = new HashMap<>();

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
        FrameLayout mediaSlot;
        ImageView imgStatus, photoStatus, imgAvatar, imgMessagePhoto;
        FlowRow reactionsRow;
        Message bound;
        /** Фото й підпис — одна бульбашка (картка зверху, текст знизу). */
        boolean joined;
        /** Текст бульбашки без підсвітки пошуку — щоб підсвітку можна було змінити без повного перемальовування. */
        CharSequence baseText;
        boolean baseMine;
        GestureDetector gestures;
        // шапка бульбашки: переслано / цитата відповіді
        LinearLayout head, quote;
        TextView fwdLabel, quoteName, quoteText;
        View quoteBar;
        LinearLayout multiQuotes; // відповідь на кілька: по рядку на цитату (створюється за потреби)

        /** Шапка створюється один раз на рядок і вставляється першою дитиною бульбашки (tag="head"). */
        private void buildHead(Context c, ViewGroup b) {
            float d = c.getResources().getDisplayMetrics().density;
            head = new LinearLayout(c);
            head.setOrientation(LinearLayout.VERTICAL);
            head.setTag("head");
            head.setVisibility(View.GONE);

            fwdLabel = new TextView(c);
            fwdLabel.setTextSize(12.5f);
            fwdLabel.setTypeface(LuFont.semibold());
            fwdLabel.setSingleLine(true);
            fwdLabel.setEllipsize(TextUtils.TruncateAt.END);
            Drawable ic = ContextCompat.getDrawable(c, R.drawable.lu_ic_forward);
            if (ic != null) {
                ic = ic.mutate();
                int s = Math.round(14 * d);
                ic.setBounds(0, 0, s, s);
                fwdLabel.setCompoundDrawablesRelative(ic, null, null, null);
                fwdLabel.setCompoundDrawablePadding(Math.round(4 * d));
            }
            head.addView(fwdLabel, new LinearLayout.LayoutParams(-2, -2));

            quote = new LinearLayout(c);
            GradientDrawable qb = new GradientDrawable();
            qb.setCornerRadius(10 * d);
            quote.setBackground(qb);
            quoteBar = new View(c);
            GradientDrawable bb = new GradientDrawable();
            bb.setCornerRadius(2 * d);
            quoteBar.setBackground(bb);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Math.round(3 * d), -1);
            bl.setMargins(Math.round(5 * d), Math.round(5 * d), 0, Math.round(5 * d));
            quote.addView(quoteBar, bl);
            LinearLayout t = new LinearLayout(c);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setPadding(Math.round(8 * d), Math.round(4 * d), Math.round(10 * d), Math.round(5 * d));
            quoteName = new TextView(c);
            quoteName.setTextSize(12.5f);
            quoteName.setTypeface(LuFont.bold());
            quoteName.setSingleLine(true);
            quoteName.setEllipsize(TextUtils.TruncateAt.END);
            t.addView(quoteName);
            quoteText = new TextView(c);
            quoteText.setTextSize(13f);
            quoteText.setSingleLine(true);
            quoteText.setEllipsize(TextUtils.TruncateAt.END);
            t.addView(quoteText);
            quote.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            head.addView(quote, new LinearLayout.LayoutParams(-1, -2));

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
            gestures = new GestureDetector(v.getContext(), new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) { return true; }
                @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                    // не надіслане (черга без інтернету) — тап означає «Повторити»
                    if (bound != null && bound.getLocalStatus() == Message.STATUS_FAILED) {
                        Context c = v.getContext();
                        while (c instanceof ContextWrapper && !(c instanceof ChatActivity)) c = ((ContextWrapper) c).getBaseContext();
                        if (c instanceof ChatActivity) ((ChatActivity) c).retryQueued(bound);
                        return true;
                    }
                    if (revealSpoiler(MessageViewHolder.this)) return true; // спершу — відкрити спойлер
                    // тап по ~тегу — профіль цієї людини
                    String tag = Mentions.tagAt(textContent, e.getRawX(), e.getRawY());
                    if (tag == null) return false;
                    Context c = v.getContext();
                    while (c instanceof ContextWrapper && !(c instanceof ChatActivity)) c = ((ContextWrapper) c).getBaseContext();
                    if (c instanceof ChatActivity) ((ChatActivity) c).openMention(tag);
                    return true;
                }
                @Override public boolean onDoubleTap(MotionEvent e) {
                    Context c = v.getContext();
                    while (c instanceof ContextWrapper && !(c instanceof ChatActivity)) c = ((ContextWrapper) c).getBaseContext();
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
