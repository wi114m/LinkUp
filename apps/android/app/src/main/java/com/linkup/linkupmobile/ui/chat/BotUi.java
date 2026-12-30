package com.linkup.linkupmobile.ui.chat;

import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.ViewCompat;
import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.ReplacementSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.repository.Bots;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.Perf;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Вигляд ботів у чаті: значок «🤖 БОТ» після імені, кнопки під повідомленнями (inline-клавіатура),
 * підказки команд після «/» над полем введення і шторка «Меню» зі списком команд.
 */
public final class BotUi {

    private BotUi() { }

    private static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    // Значок «БОТ»

    /** Плашка кольору акценту з білим текстом — малюється як частина рядка, одразу після імені. */
    public static final class BadgeSpan extends ReplacementSpan {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int bg;
        private final String label;
        private final float padH, gapStart, textSize;

        BadgeSpan(Context c, float nameTextSizePx) {
            bg = LuTheme.accent(c);
            label = L.t("🤖 БОТ");
            textSize = Math.max(nameTextSizePx * 0.62f, dp(c, 9.5f));
            padH = textSize * 0.55f;
            gapStart = textSize * 0.45f;
            paint.setTypeface(LuFont.extrabold());
            paint.setTextSize(textSize);
        }

        @Override
        public int getSize(@NonNull Paint p, CharSequence t, int s, int e, Paint.FontMetricsInt fm) {
            if (fm != null) p.getFontMetricsInt(fm);
            return Math.round(gapStart + padH * 2 + paint.measureText(label) + 1);
        }

        @Override
        public void draw(@NonNull Canvas c, CharSequence t, int s, int e, float x, int top, int y, int bottom, @NonNull Paint p) {
            Paint.FontMetrics fm = p.getFontMetrics();
            float cy = y + (fm.ascent + fm.descent) / 2f;
            float h = textSize * 1.55f;
            float w = padH * 2 + paint.measureText(label);
            RectF r = new RectF(x + gapStart, cy - h / 2f, x + gapStart + w, cy + h / 2f);
            Paint.Style st = paint.getStyle();
            paint.setColor(bg);
            c.drawRoundRect(r, h / 2f, h / 2f, paint);
            paint.setStyle(st);
            paint.setColor(0xFFFFFFFF);
            Paint.FontMetrics qm = paint.getFontMetrics();
            c.drawText(label, r.left + padH, cy - (qm.ascent + qm.descent) / 2f, paint);
        }
    }

    /** Ім'я + значок «🤖 БОТ» (повторно не додається). */
    public static CharSequence badge(Context c, CharSequence name, float textSizePx) {
        if (name == null) name = "";
        if (hasBadge(name)) return name;
        SpannableStringBuilder sb = new SpannableStringBuilder(name);
        int st = sb.length();
        sb.append('￼');
        sb.setSpan(new BadgeSpan(c, textSizePx), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    public static boolean hasBadge(CharSequence s) {
        return s instanceof Spanned && ((Spanned) s).getSpans(0, s.length(), BadgeSpan.class).length > 0;
    }

    /** Підказка до значка (довге натискання). */
    public static void tooltip(Context c) {
        Toast.makeText(c, L.t("Це бот — автоматичний акаунт, яким керує програма"), Toast.LENGTH_SHORT).show();
    }

    // Кнопки під повідомленням

    public interface OnPress { void press(String messageId, Bots.Btn b, TextView v); }

    /** Клавіатура — останній дочірній елемент бульбашки (tag="kb"); ChatBubbleLayout ставить її під текстом. */
    static final class Keyboard extends LinearLayout {
        String sig = "";
        Keyboard(Context c) { super(c); }
    }

    private static String sig(String messageId, List<List<Bots.Btn>> rows) {
        StringBuilder sb = new StringBuilder(String.valueOf(messageId));
        for (List<Bots.Btn> row : rows) {
            sb.append('\u0003');
            for (Bots.Btn b : row) sb.append(b.text).append('\u0001').append(b.data).append('\u0001').append(b.url).append('\u0002');
        }
        return sb.toString();
    }

    /** Показати / сховати кнопки під повідомленням. true — кнопки є. */
    public static boolean bindKeyboard(ViewGroup bubble, String messageId, List<List<Bots.Btn>> rows, boolean mine, OnPress press) {
        View last = bubble.getChildCount() > 0 ? bubble.getChildAt(bubble.getChildCount() - 1) : null;
        Keyboard kb = last instanceof Keyboard ? (Keyboard) last : null;
        if (rows == null || rows.isEmpty()) {
            if (kb != null && kb.getVisibility() != View.GONE) kb.setVisibility(View.GONE);
            return false;
        }
        Context c = bubble.getContext();
        if (kb == null) {
            kb = new Keyboard(c);
            kb.setOrientation(LinearLayout.VERTICAL);
            kb.setTag("kb");
            bubble.addView(kb, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        kb.setVisibility(View.VISIBLE);
        String s = sig(messageId, rows) + (mine ? "m" : "o");
        if (!s.equals(kb.sig)) {
            kb.sig = s;
            kb.removeAllViews();
            int accent = LuTheme.accent(c);
            int gap = dp(c, 3);
            for (int r = 0; r < rows.size(); r++) {
                LinearLayout line = new LinearLayout(c);
                line.setOrientation(LinearLayout.HORIZONTAL);
                for (Bots.Btn b : rows.get(r)) {
                    TextView t = new TextView(c);
                    t.setGravity(Gravity.CENTER);
                    t.setTextSize(13.5f);
                    t.setTypeface(LuFont.bold());
                    t.setMaxLines(2);
                    t.setEllipsize(TextUtils.TruncateAt.END);
                    t.setMinHeight(dp(c, 36));
                    t.setPadding(dp(c, 8), dp(c, 6), dp(c, 8), dp(c, 6));
                    t.setTextColor(mine ? 0xFFFFFFFF : accent);
                    GradientDrawable g = new GradientDrawable();
                    g.setCornerRadius(dp(c, 12));
                    g.setColor(mine ? 0x33FFFFFF : ColorUtils.setAlphaComponent(accent, 0x24));
                    t.setBackground(new RippleDrawable(
                            ColorStateList.valueOf(ColorUtils.setAlphaComponent(mine ? 0xFFFFFFFF : accent, 0x40)), g, null));
                    t.setTag(b);
                    final TextView tv = t;
                    t.setOnClickListener(v -> { if (press != null) press.press(messageId, b, tv); });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    lp.setMargins(gap, gap, gap, gap);
                    line.addView(t, lp);
                }
                kb.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
        // підписи й «⏳» на натиснутих — щоразу (стан натискання міг змінитися без зміни кнопок)
        for (int r = 0; r < kb.getChildCount(); r++) {
            ViewGroup line = (ViewGroup) kb.getChildAt(r);
            for (int i = 0; i < line.getChildCount(); i++) {
                View v = line.getChildAt(i);
                if (!(v instanceof TextView) || !(v.getTag() instanceof Bots.Btn)) continue;
                Bots.Btn b = (Bots.Btn) v.getTag();
                boolean busy = !b.isUrl() && Bots.isPressing(messageId, b.data);
                ((TextView) v).setText(busy ? "⏳" : b.isUrl() ? b.text + "  ↗" : b.text);
                v.setEnabled(!busy);
                v.setAlpha(busy ? 0.75f : 1f);
            }
        }
        return true;
    }

    // Команди

    /** Пункт меню команд: що надіслати («/help» або «/help~weather_bot»), опис і чий бот. */
    public static final class Cmd {
        public final String send, description, bot;
        public Cmd(String send, String description, String bot) {
            this.send = send;
            this.description = description != null ? description : "";
            this.bot = bot;
        }
    }

    private static View cmdRow(Context c, Cmd cmd, Runnable click) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8));
        r.setMinimumHeight(dp(c, 48));
        GradientDrawable press = new GradientDrawable();
        press.setColor(ColorUtils.setAlphaComponent(LuTheme.accent(c), 0x1A));
        press.setCornerRadius(dp(c, 14));
        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_pressed}, press);
        r.setBackground(sld);
        r.setOnClickListener(v -> click.run());

        TextView line = new TextView(c);
        SpannableStringBuilder sb = new SpannableStringBuilder(cmd.send);
        sb.setSpan(new ForegroundColorSpan(LuTheme.accent(c)), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new StyleSpan(Typeface.BOLD), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (!cmd.description.isEmpty()) {
            int st = sb.length();
            sb.append(" — ").append(cmd.description);
            sb.setSpan(new ForegroundColorSpan(c.getColor(R.color.lu_text_secondary)), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        line.setText(sb);
        line.setTextSize(14.5f);
        line.setTextColor(c.getColor(R.color.lu_text_primary));
        line.setMaxLines(2);
        line.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(line);
        if (cmd.bot != null && !cmd.bot.isEmpty()) {
            TextView who = new TextView(c);
            who.setText(cmd.bot);
            who.setTextSize(11.5f);
            who.setTextColor(c.getColor(R.color.lu_text_hint));
            who.setSingleLine(true);
            r.addView(who);
        }
        return r;
    }

    /** Підказки команд над полем введення, коли текст починається з «/» і без пробілу. */
    public static final class SlashPopup {
        private final Activity a;
        private final EditText input;
        private final View anchor;
        private final Supplier<List<Cmd>> source;
        private final Consumer<String> send;
        private FrameLayout overlay;
        private LinearLayout box;
        private ScrollView scroll;

        public SlashPopup(Activity a, EditText input, View anchor, Supplier<List<Cmd>> source, Consumer<String> send) {
            this.a = a;
            this.input = input;
            this.anchor = anchor != null ? anchor : input;
            this.source = source;
            this.send = send;
            input.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
                @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
                @Override public void afterTextChanged(Editable e) { refresh(); }
            });
        }

        public void refresh() {
            String t = input.getText() != null ? input.getText().toString() : "";
            if (!t.startsWith("/") || t.contains(" ") || t.contains("\n")) { hide(); return; }
            String q = t.substring(1).toLowerCase(Locale.ROOT);
            List<Cmd> all = source.get();
            List<Cmd> starts = new ArrayList<>(), contains = new ArrayList<>();
            for (Cmd c : all) {
                String name = c.send.substring(1).toLowerCase(Locale.ROOT);
                if (name.startsWith(q)) starts.add(c);
                else if (!q.isEmpty() && name.contains(q)) contains.add(c);
            }
            starts.addAll(contains);
            // уже набрано рівно команду — підказка не потрібна
            if (starts.isEmpty() || (starts.size() == 1 && starts.get(0).send.equalsIgnoreCase(t))) { hide(); return; }
            show(starts.size() > 30 ? starts.subList(0, 30) : starts);
        }

        public boolean isShowing() { return overlay != null && overlay.getParent() != null; }

        private void show(List<Cmd> list) {
            boolean fresh = !isShowing();
            if (fresh) build();
            box.removeAllViews();
            for (Cmd c : list) box.addView(cmdRow(a, c, () -> { hide(); send.accept(c.send); }));
            place();
            if (fresh && !Perf.isLowEnd(a)) {
                View card = overlay.getChildAt(0);
                card.setAlpha(0f);
                card.setTranslationY(dp(a, 14));
                card.animate().alpha(1f).translationY(0f).setDuration(Motion.NORMAL)
                        .setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f)).start();
            }
        }

        private void build() {
            ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
            overlay = new FrameLayout(a);
            FrameLayout card = new FrameLayout(a);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(a.getColor(R.color.lu_card));
            bg.setCornerRadius(dp(a, 20));
            bg.setStroke(Math.max(1, dp(a, 1)), a.getColor(R.color.lu_card_edge));
            card.setBackground(bg);
            card.setElevation(dp(a, 10));
            Glass.attach(card, null,
                    new Glass.Style(a.getColor(R.color.lu_glass_field), a.getColor(R.color.lu_card))
                            .blur(20).corners(dp(a, 20)).edge(a.getColor(R.color.lu_card_edge), 0),
                    on -> {
                        card.setBackground(on ? Glass.of(card).drawable() : bg);
                        card.setElevation(on ? 0 : dp(a, 10));
                    });
            card.setClipToOutline(true);
            scroll = new ScrollView(a);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            box = new LinearLayout(a);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(a, 6), dp(a, 6), dp(a, 6), dp(a, 6));
            scroll.addView(box, new FrameLayout.LayoutParams(-1, -2));
            card.addView(scroll, new FrameLayout.LayoutParams(-1, -2));
            overlay.addView(card, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
            decor.addView(overlay, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        }

        private void place() {
            if (overlay == null) return;
            ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
            int[] l = new int[2];
            anchor.getLocationInWindow(l);
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) overlay.getLayoutParams();
            lp.width = anchor.getWidth();
            lp.leftMargin = l[0];
            lp.bottomMargin = Math.max(0, decor.getHeight() - l[1] + dp(a, 8));
            overlay.setLayoutParams(lp);
            ViewGroup.LayoutParams sl = scroll.getLayoutParams();
            sl.height = box.getChildCount() > 4 ? dp(a, 52 * 4.5f + 12) : ViewGroup.LayoutParams.WRAP_CONTENT;
            scroll.setLayoutParams(sl);
        }

        public void hide() {
            if (overlay == null) return;
            FrameLayout o = overlay;
            overlay = null;
            ViewGroup p = (ViewGroup) o.getParent();
            if (p == null) return;
            if (Perf.isLowEnd(a)) { p.removeView(o); return; }
            o.getChildAt(0).animate().alpha(0f).translationY(dp(a, 10)).setDuration(Motion.FAST)
                    .withEndAction(() -> p.removeView(o)).start();
        }
    }

    /** Відкрита шторка «Меню»: список можна перемалювати, коли прийдуть свіжі команди. */
    public static final class MenuSheet {
        private final Activity a;
        private final BottomSheetDialog dialog;
        private final LinearLayout list;
        private final Consumer<String> send;

        private MenuSheet(Activity a, Consumer<String> send) {
            this.a = a;
            this.send = send;
            dialog = Glass.dialog(new BottomSheetDialog(a));
            boolean frosted = Glass.canBlurDialogs(a);
            LinearLayout root = new LinearLayout(a);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackground(Glass.sheetBackground(a, frosted, dp(a, 28)));
            root.setPadding(dp(a, 14), dp(a, 10), dp(a, 14), dp(a, 18));
            ViewCompat.setOnApplyWindowInsetsListener(root, (v, ins) -> {
                v.setPadding(dp(a, 14), dp(a, 10), dp(a, 14), dp(a, 18) + ins.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom);
                return ins;
            });
            View handle = new View(a);
            handle.setBackgroundResource(R.drawable.lu_sheet_handle);
            LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(dp(a, 38), dp(a, 4));
            hl.gravity = Gravity.CENTER_HORIZONTAL;
            hl.bottomMargin = dp(a, 12);
            root.addView(handle, hl);

            LinearLayout head = new LinearLayout(a);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(dp(a, 6), 0, dp(a, 6), dp(a, 8));
            FrameLayout chip = new FrameLayout(a);
            GradientDrawable cg = new GradientDrawable();
            cg.setShape(GradientDrawable.OVAL);
            cg.setColor(LuTheme.accent(a));
            chip.setBackground(cg);
            ImageView robot = new ImageView(a);
            robot.setImageResource(R.drawable.lu_ic_robot);
            robot.setColorFilter(0xFFFFFFFF);
            chip.addView(robot, new FrameLayout.LayoutParams(dp(a, 18), dp(a, 18), Gravity.CENTER));
            head.addView(chip, new LinearLayout.LayoutParams(dp(a, 34), dp(a, 34)));
            TextView title = new TextView(a, null, 0, R.style.LuText_Title);
            title.setTextSize(18);
            title.setText(L.t("Команди бота"));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.setMarginStart(dp(a, 10));
            head.addView(title, tl);
            root.addView(head);

            ScrollView sc = new ScrollView(a);
            sc.setVerticalScrollBarEnabled(false);
            list = new LinearLayout(a);
            list.setOrientation(LinearLayout.VERTICAL);
            sc.addView(list, new FrameLayout.LayoutParams(-1, -2));
            root.addView(sc, new LinearLayout.LayoutParams(-1, -2));
            dialog.setContentView(root);
            dialog.setOnShowListener(d -> {
                View bs = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
                if (bs != null) bs.setBackgroundColor(Color.TRANSPARENT);
            });
        }

        public void update(List<Cmd> cmds) {
            if (!dialog.isShowing() && list.getChildCount() > 0) return;
            list.removeAllViews();
            if (cmds.isEmpty()) {
                TextView t = new TextView(a);
                t.setText(L.t("У бота поки немає команд"));
                t.setTextColor(a.getColor(R.color.lu_text_hint));
                t.setPadding(dp(a, 12), dp(a, 12), dp(a, 12), dp(a, 12));
                list.addView(t);
                return;
            }
            for (Cmd c : cmds) list.addView(cmdRow(a, c, () -> { dialog.dismiss(); send.accept(c.send); }));
        }
    }

    public static MenuSheet showMenu(Activity a, List<Cmd> cmds, Consumer<String> send) {
        MenuSheet s = new MenuSheet(a, send);
        s.update(cmds);
        s.dialog.show();
        return s;
    }

    /** Кнопка «Меню» (робот + текст) ліворуч від поля введення. */
    public static View menuButton(Context c, Runnable click) {
        LinearLayout b = new LinearLayout(c);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 12), 0, dp(c, 14), 0);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, 25));
        g.setColor(LuTheme.accent(c));
        b.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x40FFFFFF), g, null));
        b.setElevation(dp(c, 6));
        ImageView ic = new ImageView(c);
        ic.setImageResource(R.drawable.lu_ic_robot);
        ic.setColorFilter(0xFFFFFFFF);
        b.addView(ic, new LinearLayout.LayoutParams(dp(c, 20), dp(c, 20)));
        TextView t = new TextView(c);
        t.setText(L.t("Меню"));
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(14f);
        t.setTypeface(LuFont.bold());
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.setMarginStart(dp(c, 6));
        b.addView(t, tl);
        b.setContentDescription(L.t("Команди бота"));
        b.setOnClickListener(v -> click.run());
        return b;
    }
}
