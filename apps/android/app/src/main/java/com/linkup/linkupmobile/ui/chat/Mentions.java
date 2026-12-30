package com.linkup.linkupmobile.ui.chat;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.CharacterStyle;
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
import androidx.core.graphics.ColorUtils;

import com.bumptech.glide.Glide;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.utils.LetterAvatar;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.Perf;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Звернення за ~тегами (як на десктопі): підказки учасників над полем вводу,
 * підсвічені клікабельні ~теги в повідомленнях і виділення бульбашки, де звертаються до мене.
 * Тригер: "~ " на початку порожнього поля або "~" на початку / після пробілу.
 */
public final class Mentions {

    public static final class Person {
        public final String id, first, last, avatar, tag, aura;
        Person(JsonObject o) {
            id = s(o, "id");
            first = s(o, "first_name");
            last = s(o, "last_name");
            avatar = s(o, "avatar_url");
            tag = s(o, "link_tag");
            aura = s(o, "aura_color");
        }
        /** Що вставляємо після "~": link-тег, інакше ім'я без пробілів. */
        public String handle() {
            if (!tag.trim().isEmpty()) return tag.trim();
            return first.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        }
        public String fullName() { return (first + " " + last).trim(); }
        private static String s(JsonObject o, String k) {
            JsonElement e = o.get(k);
            return e != null && !e.isJsonNull() ? e.getAsString() : "";
        }
    }

    private static final Pattern TAG = Pattern.compile("(?<![\\p{L}\\p{N}_~])~([\\p{L}\\p{N}_.]{2,32})");

    private final Activity a;
    private final EditText input;
    private final View anchor;
    private final String myId;
    private final float d;
    private final List<Person> people = new ArrayList<>();
    private FrameLayout overlay;
    private LinearLayout box;
    private int start = -1, offset = 1;
    private boolean inserting;

    public Mentions(Activity a, EditText input, View anchor, String myId) {
        this.a = a;
        this.input = input;
        this.anchor = anchor != null ? anchor : input;
        this.myId = myId;
        this.d = a.getResources().getDisplayMetrics().density;
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { if (!inserting) onText(); }
        });
    }

    private int dp(float v) { return Math.round(v * d); }

    public void setPeople(JsonArray arr) {
        people.clear();
        if (arr == null) return;
        for (JsonElement e : arr) {
            if (!e.isJsonObject()) continue;
            Person p = new Person(e.getAsJsonObject());
            if (p.id.isEmpty() || p.id.equals(myId)) continue;
            people.add(p);
        }
    }

    /** Учасник за ~тегом (або іменем без пробілів), без регістру. */
    public Person find(String tag) {
        if (tag == null) return null;
        String t = tag.toLowerCase(Locale.ROOT);
        for (Person p : people) if (p.tag.toLowerCase(Locale.ROOT).equals(t)) return p;
        for (Person p : people) if (p.handle().toLowerCase(Locale.ROOT).equals(t)) return p;
        return null;
    }

    public boolean isShowing() { return overlay != null && overlay.getParent() != null; }

    // Тригер

    private void onText() {
        String text = input.getText() != null ? input.getText().toString() : "";
        if (text.isEmpty() || people.isEmpty()) { hide(); return; }
        int caret = Math.min(Math.max(0, input.getSelectionStart()), text.length());

        if (start >= 0) {
            if (start >= text.length() || text.charAt(start) != '~') { hide(); return; }
            if (offset == 2 && (start + 1 >= text.length() || text.charAt(start + 1) != ' ')) { hide(); return; }
            int qs = start + offset;
            if (caret < qs) { hide(); return; }
            String q = text.substring(qs, caret);
            if (q.contains(" ") || q.contains("\n")) { hide(); return; }
            filter(q.toLowerCase(Locale.ROOT));
            return;
        }
        // "~ " на початку поля (як на десктопі)
        if (caret == 2 && text.charAt(0) == '~' && text.charAt(1) == ' ') {
            start = 0;
            offset = 2;
            filter("");
            return;
        }
        // "~" на початку або після пробілу — одразу
        if (caret >= 1 && text.charAt(caret - 1) == '~' && (caret == 1 || Character.isWhitespace(text.charAt(caret - 2)))) {
            start = caret - 1;
            offset = 1;
            filter("");
        }
    }

    private void filter(String q) {
        List<Person> found = new ArrayList<>();
        for (Person p : people) {
            String tag = p.tag.toLowerCase(Locale.ROOT), name = p.first.toLowerCase(Locale.ROOT);
            if (tag.startsWith(q) || name.startsWith(q)) {
                found.add(p);
                if (found.size() >= 20) break;
            }
        }
        if (found.isEmpty()) { dismissOverlay(); return; }
        show(found);
    }

    private void insert(Person p) {
        String text = input.getText().toString();
        int caret = Math.min(Math.max(0, input.getSelectionStart()), text.length());
        if (start < 0 || start > caret) { hide(); return; }
        String ins = "~" + p.handle() + " ";
        inserting = true;
        input.getText().replace(start, caret, ins);
        input.setSelection(Math.min(input.getText().length(), start + ins.length()));
        inserting = false;
        hide();
    }

    public void hide() {
        start = -1;
        offset = 1;
        dismissOverlay();
    }

    // Список підказок

    private void show(List<Person> list) {
        boolean fresh = !isShowing();
        if (fresh) build();
        box.removeAllViews();
        for (Person p : list) box.addView(row(p));
        place();
        if (fresh && !Perf.isLowEnd(a)) {
            View card = overlay.getChildAt(0);
            card.setAlpha(0f);
            card.setTranslationY(dp(14));
            card.setScaleX(0.96f);
            card.setScaleY(0.96f);
            card.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL)
                    .setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f)).start();
        }
    }

    private void build() {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        overlay = new FrameLayout(a);
        FrameLayout card = new FrameLayout(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.getColor(R.color.lu_card));
        bg.setCornerRadius(dp(20));
        bg.setStroke(Math.max(1, dp(1)), a.getColor(R.color.lu_card_edge));
        card.setBackground(bg);
        card.setElevation(dp(10));
        Glass.attach(card, null,
                new Glass.Style(a.getColor(R.color.lu_glass_field), a.getColor(R.color.lu_card))
                        .blur(20).corners(dp(20)).edge(a.getColor(R.color.lu_card_edge), 0),
                on -> {
                    card.setBackground(on ? Glass.of(card).drawable() : bg);
                    card.setElevation(on ? 0 : dp(10)); // крізь скло тінь виглядала б плямою
                });
        card.setClipToOutline(true);
        ScrollView sc = new ScrollView(a);
        sc.setVerticalScrollBarEnabled(false);
        sc.setOverScrollMode(View.OVER_SCROLL_NEVER);
        box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(6), dp(6), dp(6), dp(6));
        sc.addView(box, new FrameLayout.LayoutParams(-1, -2));
        card.addView(sc, new FrameLayout.LayoutParams(-1, -2));
        overlay.addView(card, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        decor.addView(overlay, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
    }

    /** Над капсулою вводу, по її ширині, не вище 4,5 рядків. */
    private void place() {
        if (overlay == null) return;
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        int[] l = new int[2];
        anchor.getLocationInWindow(l);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) overlay.getLayoutParams();
        lp.width = anchor.getWidth();
        lp.leftMargin = l[0];
        lp.bottomMargin = Math.max(0, decor.getHeight() - l[1] + dp(8));
        overlay.setLayoutParams(lp);
        View sc = ((ViewGroup) overlay.getChildAt(0)).getChildAt(0);
        int rows = box.getChildCount();
        ViewGroup.LayoutParams sl = sc.getLayoutParams();
        sl.height = rows > 4 ? dp(48 * 4.5f + 12) : ViewGroup.LayoutParams.WRAP_CONTENT;
        sc.setLayoutParams(sl);
    }

    private View row(Person p) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(8), 0, dp(8), 0);
        r.setMinimumHeight(dp(48));
        GradientDrawable press = new GradientDrawable();
        press.setColor(ColorUtils.setAlphaComponent(LuTheme.accent(a), 0x1A));
        press.setCornerRadius(dp(14));
        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_pressed}, press);
        r.setBackground(sld);
        r.setOnClickListener(v -> insert(p));

        ImageView av = new ImageView(a);
        if (!p.avatar.isEmpty()) {
            Glide.with(a).load(Img.avatar(p.avatar))
                    .placeholder(LetterAvatar.of(p.fullName())).error(LetterAvatar.of(p.fullName())).transform(AvatarCrop.get()).into(av);
        } else {
            av.setImageDrawable(LetterAvatar.of(p.fullName()));
        }
        r.addView(av, new LinearLayout.LayoutParams(dp(30), dp(30)));

        TextView name = new TextView(a);
        name.setText(p.fullName().isEmpty() ? p.handle() : p.fullName());
        name.setTextSize(14);
        name.setTypeface(LuFont.bold());
        name.setTextColor(a.getColor(R.color.lu_text_primary));
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1f);
        nl.setMarginStart(dp(10));
        nl.setMarginEnd(dp(8));
        r.addView(name, nl);

        r.addView(chip(p));
        return r;
    }

    /** Тег кольором аури (текст темний чи світлий за яскравістю) — як на десктопі. */
    private TextView chip(Person p) {
        TextView t = new TextView(a);
        t.setText("~" + p.handle());
        t.setTextSize(11.5f);
        t.setTypeface(LuFont.bold());
        t.setPadding(dp(9), dp(3), dp(9), dp(3));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(9));
        int base;
        if (!p.tag.trim().isEmpty()) {
            try { base = Color.parseColor(p.aura.isEmpty() ? "#6c5ce7" : p.aura); } catch (Exception e) { base = 0xFF6C5CE7; }
            float[] hsv = new float[3];
            Color.colorToHSV(base, hsv);
            hsv[2] *= 0.7f;
            g.setColor(base);
            g.setStroke(Math.max(1, dp(1.5f)), Color.HSVToColor(hsv));
            double lum = (0.299 * Color.red(base) + 0.587 * Color.green(base) + 0.114 * Color.blue(base)) / 255.0;
            t.setTextColor(lum > 0.65 ? 0xFF2D3436 : Color.WHITE);
        } else {
            g.setColor(a.getColor(R.color.lu_divider));
            t.setTextColor(a.getColor(R.color.lu_text_secondary));
        }
        t.setBackground(g);
        return t;
    }

    private void dismissOverlay() {
        if (overlay == null) return;
        FrameLayout o = overlay;
        overlay = null;
        ViewGroup p = (ViewGroup) o.getParent();
        if (p == null) return;
        View card = o.getChildAt(0);
        if (Perf.isLowEnd(a)) { p.removeView(o); return; }
        card.animate().alpha(0f).translationY(dp(10)).setDuration(Motion.FAST).withEndAction(() -> p.removeView(o)).start();
    }

    // ~теги в повідомленнях

    /** Підсвічений ~тег; tag — без тильди. */
    public static final class MentionSpan extends CharacterStyle {
        public final String tag;
        private final int color, bg;
        MentionSpan(String tag, int color, int bg) { this.tag = tag; this.color = color; this.bg = bg; }
        @Override public void updateDrawState(TextPaint tp) {
            tp.setColor(color);
            tp.setFakeBoldText(true);
            if (bg != 0) tp.bgColor = bg;
        }
    }

    /** Текст повідомлення з підсвіченими ~тегами (на своїй бульбашці — білим із підкладкою). */
    public static CharSequence decorate(Context c, CharSequence text, boolean mine) {
        if (text == null || text.length() < 3 || TextUtils.indexOf(text, '~') < 0) return text;
        Matcher m = TAG.matcher(text);
        SpannableString out = null;
        int col = mine ? Color.WHITE : LuTheme.accent(c);
        int bg = mine ? 0x2EFFFFFF : 0;
        while (m.find()) {
            String tag = m.group(1);
            int end = m.end();
            while (tag.endsWith(".")) { tag = tag.substring(0, tag.length() - 1); end--; }
            if (tag.length() < 2) continue;
            if (out == null) out = new SpannableString(text);
            out.setSpan(new MentionSpan(tag, col, bg), m.start(), end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return out != null ? out : text;
    }

    /** ~тег під точкою екрана (rawX/rawY) у TextView, або null. */
    public static String tagAt(TextView tv, float rawX, float rawY) {
        if (tv == null || !(tv.getText() instanceof Spanned) || tv.getLayout() == null) return null;
        int[] l = new int[2];
        tv.getLocationOnScreen(l);
        float x = rawX - l[0], y = rawY - l[1];
        if (x < 0 || y < 0 || x > tv.getWidth() || y > tv.getHeight()) return null;
        int off = tv.getOffsetForPosition(x, y);
        Spanned sp = (Spanned) tv.getText();
        MentionSpan[] s = sp.getSpans(Math.max(0, off - 1), Math.min(sp.length(), off + 1), MentionSpan.class);
        if (s.length == 0) return null;
        // точно в межах тегу, а не поруч
        for (MentionSpan ms : s) {
            int a = sp.getSpanStart(ms), b = sp.getSpanEnd(ms);
            if (off >= a && off <= b) return ms.tag;
        }
        return null;
    }

    /** Бульбашка вхідного повідомлення, де звертаються до мене: легкий відтінок акценту й обвідка. */
    public static Drawable mentionBubble(Context c, boolean last) {
        float dd = c.getResources().getDisplayMetrics().density;
        int accent = LuTheme.accent(c);
        GradientDrawable g = new GradientDrawable();
        g.setColor(ColorUtils.blendARGB(c.getColor(R.color.lu_card), accent, 0.10f));
        g.setStroke(Math.round(1.5f * dd), ColorUtils.setAlphaComponent(accent, 0x8C));
        float r = 18 * dd, s = (last ? 8 : 18) * dd;
        g.setCornerRadii(new float[]{r, r, r, r, r, r, s, s});
        return g;
    }
}
