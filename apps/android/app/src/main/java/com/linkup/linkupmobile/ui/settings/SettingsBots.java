package com.linkup.linkupmobile.ui.settings;

import android.app.DatePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;

import com.bumptech.glide.Glide;
import com.canhub.cropper.CropImageContract;
import com.canhub.cropper.CropImageContractOptions;
import com.canhub.cropper.CropImageOptions;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.ProfileStyle;
import com.linkup.linkupmobile.data.repository.AuthRepository;
import com.linkup.linkupmobile.data.repository.Bots;
import com.linkup.linkupmobile.data.repository.SettingsRepository;
import com.linkup.linkupmobile.ui.auth.LoginActivity;
import com.linkup.linkupmobile.ui.chat.ChatActivity;
import com.linkup.linkupmobile.ui.custom.BannerEffectView;
import com.linkup.linkupmobile.ui.custom.LuSwitch;
import com.linkup.linkupmobile.ui.custom.ProfileDecor;
import com.linkup.linkupmobile.ui.custom.ProfileFrameView;
import com.linkup.linkupmobile.utils.AppLock;
import com.linkup.linkupmobile.utils.AppPrefs;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.SessionManager;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Налаштування → «Мої боти»: список, створення, редактор (основне, конструктор відповідей, API/webhook). Винесено з SettingsActivity; сторінки, шторки й будівельні блоки лишились там.
 */
final class SettingsBots {

    private final SettingsActivity act;

    SettingsBots(SettingsActivity act) { this.act = act; }

    private static final String[] KW_MODES = {"contains", "exact", "starts"};

    private static String kwModeLabel(String m) {
        if ("exact".equals(m)) return L.t("дорівнює");
        if ("starts".equals(m)) return L.t("починається з");
        return L.t("містить");
    }

    private static String botState(JsonObject b) {
        if (!EdgeClient.bool(b, "enabled")) return L.t("вимкнено");
        List<String> m = new ArrayList<>();
        if (EdgeClient.bool(b, "useBuilder")) m.add(L.t("конструктор"));
        if (SettingsActivity.str(b, "webhookUrl") != null) m.add("webhook");
        else if (SettingsActivity.str(b, "lastApiAt") != null) m.add("API");
        return TextUtils.join(" · ", m);
    }

    private void copyText(String s) {
        ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("LinkUp", s));
        act.toast(L.t("Скопійовано ✓"));
    }

    /** Поле форми з підписом над ним. */
    private EditText botField(LinearLayout parent, String label, String value, String hint, boolean multi, int maxLen) {
        if (label != null) {
            TextView l = new TextView(act);
            l.setText(label);
            l.setTextSize(12.5f);
            l.setTypeface(LuFont.bold());
            l.setTextColor(act.getColor(R.color.lu_text_secondary));
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, -2);
            ll.setMargins(act.dp(4), parent.getChildCount() > 0 ? act.dp(12) : 0, act.dp(4), act.dp(6));
            parent.addView(l, ll);
        }
        EditText e = new EditText(act, null, 0, R.style.LuEditField_Code);
        e.setText(value != null ? value : "");
        e.setHint(hint);
        if (maxLen > 0) e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
        if (multi) {
            e.setSingleLine(false);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setGravity(Gravity.TOP | Gravity.START);
            e.setMinLines(2);
            e.setMaxLines(8);
            e.setPadding(act.dp(16), act.dp(13), act.dp(16), act.dp(13));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            if (label == null && parent.getChildCount() > 0) lp.topMargin = act.dp(8);
            parent.addView(e, lp);
        } else {
            e.setSingleLine(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, act.dp(50));
            if (label == null && parent.getChildCount() > 0) lp.topMargin = act.dp(8);
            parent.addView(e, lp);
        }
        return e;
    }

    private TextView botButton(LinearLayout parent, String text, boolean primary, Runnable click) {
        TextView b = new TextView(act);
        b.setText(text);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(15f);
        b.setTypeface(LuFont.bold());
        if (primary) {
            b.setTextColor(Color.WHITE);
            b.setBackgroundResource(R.drawable.lu_btn_cta);
        } else {
            b.setTextColor(act.C_ACCENT);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(act.dp(16));
            g.setColor(LuTheme.accent(act, 0x1F));
            b.setBackground(g);
        }
        boolean concept = DesignConcept.enabled(act);
        if (concept) { // тестовий редизайн: одна система кнопок — однакова висота й радіус
            DesignConcept.Role role = primary
                    ? DesignConcept.Role.PRIMARY : DesignConcept.Role.SECONDARY;
            b.setBackground(DesignConcept.button(act.getResources(), role));
            b.setTextColor(DesignConcept.buttonText(act.getResources(), role));
            b.setTypeface(LuFont.semibold());
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, act.dp(concept ? 50 : primary ? 52 : 46));
        lp.topMargin = act.dp(14);
        parent.addView(b, lp);
        b.setOnClickListener(v -> click.run());
        return b;
    }

    private TextView botLink(LinearLayout parent, String text, Runnable click) {
        TextView t = new TextView(act);
        t.setText(text);
        t.setTextColor(act.C_ACCENT);
        t.setTextSize(14.5f);
        t.setTypeface(LuFont.bold());
        t.setPadding(act.dp(6), act.dp(12), act.dp(6), act.dp(4));
        parent.addView(t);
        t.setOnClickListener(v -> click.run());
        return t;
    }

    private TextView botError(LinearLayout parent) {
        TextView e = new TextView(act);
        e.setTextColor(act.getColor(R.color.lu_error));
        e.setTextSize(13);
        e.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = act.dp(10);
        parent.addView(e, lp);
        return e;
    }

    private LinearLayout formCard(LinearLayout parent, String section) {
        LinearLayout c = act.card(parent, section);
        c.setPadding(act.dp(12), act.dp(12), act.dp(12), act.dp(12));
        return c;
    }

    private TextView bullets(LinearLayout parent, String... lines) {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            if (sb.length() > 0) sb.append("\n\n");
            sb.append("•  ").append(l);
        }
        TextView t = new TextView(act);
        t.setText(sb);
        t.setTextSize(13f);
        t.setLineSpacing(act.dp(2), 1f);
        t.setTextColor(act.getColor(R.color.lu_text_secondary));
        t.setPadding(act.dp(6), act.dp(4), act.dp(6), act.dp(4));
        parent.addView(t);
        return t;
    }

    void openBots() {
        SettingsActivity.Page p = act.newPage(L.t("Мої боти"));
        act.showPageSkeleton(p);
        act.push(p);
        p.onReturn = () -> loadBots(p);
        loadBots(p);
    }

    private void loadBots(SettingsActivity.Page p) {
        SettingsRepository.call(Bots.FN, "list", r -> {
            if (act.isDestroyed()) return;
            act.hidePageSkeleton(p);
            fillBots(p, EdgeClient.arr(r, "bots"));
        }, err -> {
            act.hidePageSkeleton(p);
            if (p.content.getChildCount() == 0) act.note(p.content, Bots.human(err));
        });
    }

    private void fillBots(SettingsActivity.Page p, JsonArray bots) {
        LinearLayout c = p.content;
        c.removeAllViews();
        act.pageHero(c, R.drawable.lu_ic_robot, SettingsActivity.H_SKY,
                bots.size() == 0 ? L.t("Ботів ще немає") : SettingsActivity.plural(bots.size(), L.t("бот"), L.t("боти"), L.t("ботів")),
                L.t("Бот відповідає в чатах сам: за правилами конструктора або через ваш код (Bot API)."));
        if (bots.size() > 0) {
            LinearLayout list = act.card(c, L.t("Боти"));
            for (JsonElement e : bots) {
                if (!e.isJsonObject()) continue;
                JsonObject b = e.getAsJsonObject();
                String tag = SettingsActivity.str(b, "tag");
                SettingsActivity.Row row = act.new Row(list, R.drawable.lu_ic_robot, EdgeClient.bool(b, "enabled") ? SettingsActivity.C_BLUE : SettingsActivity.C_GRAY,
                        SettingsActivity.nz(SettingsActivity.str(b, "name")), tag != null ? "~" + tag : null);
                String st = botState(b);
                row.value(st.isEmpty() ? null : st);
                String av = SettingsActivity.str(b, "avatarUrl");
                if (av != null && !av.isEmpty() && !act.isDestroyed()) {
                    row.iconBg.setBackground(null);
                    ViewGroup.LayoutParams lp = row.icon.getLayoutParams();
                    lp.width = lp.height = act.dp(34);
                    row.icon.setLayoutParams(lp);
                    row.icon.clearColorFilter();
                    Glide.with(act).load(av).transform(AvatarCrop.get()).into(row.icon);
                }
                row.click(() -> openBotEditor(b, 0));
            }
        }
        botButton(c, L.t("Створити бота"), true, () -> createBot(p));
        LinearLayout sec = formCard(c, L.t("Безпека"));
        bullets(sec,
                L.t("Токен показується лише раз; на сервері зберігається тільки його відбиток."),
                L.t("Бот бачить лише нові повідомлення в чатах, куди його додали. У групах — тільки /команди, згадки ~бота й відповіді йому."),
                L.t("Секретні чати й пошта користувачів ботам недоступні. Писати першим бот не може."),
                L.t("Ліміти на повідомлення, webhook — лише https на публічну адресу."));
        act.cascade(c, 0);
    }

    private void createBot(SettingsActivity.Page listPage) {
        SettingsActivity.Page p = act.newPage(L.t("Новий бот"));
        LinearLayout f = formCard(p.content, null);
        EditText name = botField(f, L.t("Назва"), "", L.t("Назва, наприклад «Погода»"), false, 64);
        EditText tag = botField(f, L.t("Тег (~)"), "", L.t("тег, наприклад weather_bot"), false, 33);
        tag.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        TextView hint = new TextView(act);
        hint.setText(L.t("Тег має закінчуватися на «bot», наприклад weather_bot. За ним бота знаходять і згадують у чатах."));
        hint.setTextSize(12.5f);
        hint.setTextColor(act.getColor(R.color.lu_text_hint));
        hint.setPadding(act.dp(4), act.dp(6), act.dp(4), 0);
        f.addView(hint);
        EditText about = botField(f, L.t("Про бота"), "", L.t("Коротко про бота (необов'язково)"), false, 300);
        TextView err = botError(f);
        TextView[] cta = new TextView[1];
        cta[0] = botButton(f, L.t("Створити"), true, () -> {
            String n = name.getText().toString().trim(), t = tag.getText().toString().trim().replaceFirst("^~", "");
            if (n.isEmpty()) { act.shake(name); return; }
            if (t.isEmpty()) { act.shake(tag); return; }
            err.setVisibility(View.GONE);
            cta[0].setEnabled(false);
            cta[0].setAlpha(0.6f);
            SettingsRepository.call(Bots.FN, "create", r -> {
                if (act.isDestroyed()) return;
                JsonObject bot = EdgeClient.obj(r, "bot");
                String token = SettingsActivity.str(r, "token");
                act.hideKeyboard();
                act.pop();
                act.handler.postDelayed(() -> showBotToken(token, true, () -> { if (bot != null) openBotEditor(bot, 0); }), 140);
            }, e -> {
                cta[0].setEnabled(true);
                cta[0].setAlpha(1f);
                err.setText(Bots.human(e));
                err.setVisibility(View.VISIBLE);
                act.shake(err);
            }, "name", n, "tag", t, "about", about.getText().toString().trim());
        });
        act.push(p);
        name.requestFocus();
    }

    /** Токен показується один раз: моноширинний, «Копіювати», попередження, «Я зберіг токен». */
    private void showBotToken(String token, boolean created, Runnable done) {
        SettingsActivity.Page p = act.newPage(L.t("Токен бота"));
        LinearLayout c = p.content;
        act.pageHero(c, R.drawable.lu_ic_key, SettingsActivity.H_MINT, created ? L.t("Бота створено!") : L.t("Новий токен"),
                L.t("Збережіть токен зараз — більше ми його не покажемо."));
        LinearLayout box = formCard(c, null);
        TextView t = new TextView(act);
        t.setText(token != null ? token : "—");
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextSize(13.5f);
        t.setTextColor(act.getColor(R.color.lu_text_primary));
        t.setTextIsSelectable(true);
        t.setPadding(act.dp(12), act.dp(12), act.dp(12), act.dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(act.dp(14));
        g.setColor(LuTheme.accent(act, 0x14));
        t.setBackground(g);
        box.addView(t, new LinearLayout.LayoutParams(-1, -2));
        botButton(box, L.t("Копіювати"), false, () -> { if (token != null) copyText(token); });
        act.note(c, L.t("Хто має токен, той керує ботом. Не публікуйте його й не вставляйте в код, який бачать інші. Якщо токен витік — згенеруйте новий: старий одразу перестане працювати."));
        botButton(c, L.t("Я зберіг токен"), true, () -> {
            act.pop();
            if (done != null) act.handler.postDelayed(done::run, 140);
        });
        act.push(p);
    }

    // ── редактор ──

    private void openBotEditor(JsonObject bot, int tab) {
        SettingsActivity.Page p = act.newPage(SettingsActivity.nz(SettingsActivity.str(bot, "name")));
        JsonObject[] cur = {bot};
        LinearLayout tabs = new LinearLayout(act);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(act.dp(4), act.dp(4), act.dp(4), act.dp(4));
        GradientDrawable tg = new GradientDrawable();
        tg.setCornerRadius(act.dp(18));
        tg.setColor(act.getColor(R.color.lu_card));
        tg.setStroke(Math.max(1, act.dp(1)), act.getColor(R.color.lu_card_edge));
        tabs.setBackground(tg);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = act.dp(8);
        p.content.addView(tabs, tl);
        LinearLayout body = new LinearLayout(act);
        body.setOrientation(LinearLayout.VERTICAL);
        p.content.addView(body, new LinearLayout.LayoutParams(-1, -2));
        String[] titles = {L.t("Основне"), L.t("Конструктор"), "Bot API"};
        TextView[] tv = new TextView[titles.length];
        int[] sel = {tab};
        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            for (int i = 0; i < tv.length; i++) {
                boolean on = i == sel[0];
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(act.dp(14));
                g.setColor(on ? act.C_ACCENT : Color.TRANSPARENT);
                tv[i].setBackground(g);
                tv[i].setTextColor(on ? Color.WHITE : act.getColor(R.color.lu_text_secondary));
            }
            body.removeAllViews();
            JsonObject b = cur[0];
            Runnable reload = render[0];
            BotSaved saved = nb -> {
                cur[0] = nb;
                p.title.setText(SettingsActivity.nz(SettingsActivity.str(nb, "name")));
                Bots.forget(SettingsActivity.str(nb, "id"));
                render[0].run();
            };
            if (sel[0] == 1) botBuilderTab(body, b, saved);
            else if (sel[0] == 2) botApiTab(body, b, saved, reload);
            else botMainTab(p, body, b, saved);
            act.cascade(body, 0);
        };
        for (int i = 0; i < titles.length; i++) {
            final int idx = i;
            TextView t = new TextView(act);
            t.setText(titles[i]);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(13.5f);
            t.setTypeface(LuFont.bold());
            t.setSingleLine(true);
            t.setOnClickListener(v -> {
                if (sel[0] == idx) return;
                sel[0] = idx;
                act.hideKeyboard();
                render[0].run();
                p.scroll.smoothScrollTo(0, 0);
            });
            tabs.addView(t, new LinearLayout.LayoutParams(0, act.dp(40), 1f));
            tv[i] = t;
        }
        render[0].run();
        act.push(p);
    }

    private interface BotSaved { void saved(JsonObject bot); }

    /** update { botId, ... } → новий вигляд бота. */
    private void botUpdate(JsonObject bot, TextView cta, TextView err, BotSaved ok, Object... kv) {
        if (cta != null) { cta.setEnabled(false); cta.setAlpha(0.6f); }
        if (err != null) err.setVisibility(View.GONE);
        Object[] args = new Object[kv.length + 2];
        args[0] = "botId";
        args[1] = SettingsActivity.str(bot, "id");
        System.arraycopy(kv, 0, args, 2, kv.length);
        SettingsRepository.call(Bots.FN, "update", r -> {
            if (act.isDestroyed()) return;
            if (cta != null) { cta.setEnabled(true); cta.setAlpha(1f); }
            act.toast(L.t("Збережено"));
            JsonObject nb = EdgeClient.obj(r, "bot");
            if (nb != null && ok != null) ok.saved(nb);
        }, e -> {
            if (cta != null) { cta.setEnabled(true); cta.setAlpha(1f); }
            String m = Bots.human(e);
            if (err != null) { err.setText(m); err.setVisibility(View.VISIBLE); act.shake(err); }
            else act.toast(m);
        }, args);
    }

    private void botMainTab(SettingsActivity.Page p, LinearLayout body, JsonObject bot, BotSaved saved) {
        LinearLayout f = formCard(body, L.t("Основне"));
        EditText name = botField(f, L.t("Назва"), SettingsActivity.str(bot, "name"), L.t("Назва"), false, 64);
        EditText about = botField(f, L.t("Про бота"), SettingsActivity.str(bot, "about"), L.t("Коротко про бота (необов'язково)"), false, 300);
        EditText desc = botField(f, L.t("Опис"), SettingsActivity.str(bot, "description"),
                L.t("Що вміє бот — це побачать у порожньому чаті перед «Почати»"), true, 512);

        boolean[] enabled = {EdgeClient.bool(bot, "enabled")}, privacy = {EdgeClient.bool(bot, "privacy")};
        LinearLayout sw = act.card(body, null);
        act.new Row(sw, R.drawable.lu_ic_robot, SettingsActivity.C_GREEN, L.t("Бот увімкнений"), null).toggle(enabled[0], on -> enabled[0] = on);
        act.new Row(sw, R.drawable.lu_ic_shield, SettingsActivity.C_PURPLE, L.t("Режим приватності"),
                L.t("У групах бот отримує лише /команди, згадки ~бота й відповіді йому")).toggle(privacy[0], on -> privacy[0] = on);

        TextView err = botError(body);
        TextView[] cta = new TextView[1];
        cta[0] = botButton(body, L.t("Зберегти"), true, () -> {
            if (name.getText().toString().trim().isEmpty()) { act.shake(name); return; }
            act.hideKeyboard();
            botUpdate(bot, cta[0], err, saved,
                    "name", name.getText().toString().trim(), "about", about.getText().toString().trim(),
                    "description", desc.getText().toString().trim(), "enabled", enabled[0], "privacy", privacy[0]);
        });

        LinearLayout use = act.card(body, L.t("Використання"));
        act.new Row(use, R.drawable.lu_ic_chat_bubble, act.C_ACCENT, L.t("Відкрити чат із ботом"), null).click(() -> openBotChat(bot));
        act.note(body, L.t("Щоб додати бота в групу, відкрийте групу → «Додати учасників» і знайдіть ~") + SettingsActivity.nz(SettingsActivity.str(bot, "tag")));

        LinearLayout danger = act.card(body, null);
        ((LinearLayout.LayoutParams) danger.getLayoutParams()).topMargin = act.dp(22);
        act.new Row(danger, R.drawable.lu_ic_delete, SettingsActivity.C_RED, L.t("Видалити бота"), null).danger().noChevron().click(() ->
                act.confirm(L.t("Видалити бота?"), L.t("Бот зникне з усіх чатів, а його тег звільниться. Повідомлення бота лишаться в історії."),
                        L.t("Видалити"), true, () -> SettingsRepository.call(Bots.FN, "delete", r -> {
                            Bots.forget(SettingsActivity.str(bot, "id"));
                            act.toast(L.t("Бота видалено"));
                            if (act.stack.peek() == p) act.pop();
                        }, e -> act.toast(Bots.human(e)), "botId", SettingsActivity.str(bot, "id"))));
    }

    private void openBotChat(JsonObject bot) {
        String id = SettingsActivity.str(bot, "id");
        if (id == null) return;
        Bots.start(id, chatId -> {
            if (act.isDestroyed() || chatId == null) return;
            Intent i = new Intent(act, ChatActivity.class);
            i.putExtra("CHAT_ID", chatId);
            i.putExtra("CHAT_NAME", SettingsActivity.nz(SettingsActivity.str(bot, "name")));
            i.putExtra("CHAT_AVATAR", SettingsActivity.str(bot, "avatarUrl"));
            i.putExtra("CURRENT_USER_ID", EdgeClient.getMyUserId());
            i.putExtra("CHAT_TYPE", "private");
            i.putExtra("OTHER_USER_ID", id);
            act.startActivity(i);
        }, act::toast);
    }

    // ── конструктор ──

    private static final class CmdRow { EditText cmd, desc, reply, buttons; View node; }
    private static final class KwRow { EditText match, reply, buttons; String[] mode = {"contains"}; View node; }

    private void botBuilderTab(LinearLayout body, JsonObject bot, BotSaved saved) {
        JsonObject rules = EdgeClient.obj(bot, "rules");
        if (rules == null) rules = new JsonObject();

        boolean[] use = {EdgeClient.bool(bot, "useBuilder")};
        LinearLayout head = act.card(body, null);
        act.new Row(head, R.drawable.lu_ic_robot, act.C_ACCENT, L.t("Відповідати за правилами конструктора"), null).toggle(use[0], on -> use[0] = on);
        act.note(body, L.t("Конструктор відповідає сам, без сервера й коду. У тексті можна писати {name} — ім'я співрозмовника, {tag} — його ~тег, {bot} — назву бота."));

        LinearLayout tips = formCard(body, L.t("Підказки"));
        bullets(tips,
                L.t("Змінні: {name}, {tag}, {bot}, {args} — текст після команди (/weather Київ → «Київ»), {text} — усе повідомлення, {date}, {time}."),
                L.t("Кілька варіантів відповіді розділіть рядком «---» — бот вибиратиме випадковий."),
                L.t("Кнопки: кожен рядок — ряд кнопок, кнопки в ряду через «|». «Текст -> /команда» запускає правило команди, «Текст -> слово» — правило ключового слова, «Текст -> https://…» відкриває посилання."),
                L.t("Поки код бота (Bot API) на зв'язку, конструктор мовчить; вмикається, коли код зупинено."));

        String btnHint = L.t("Кнопки (необов'язково): Погода -> /weather | Сайт -> https://…");

        LinearLayout st = formCard(body, L.t("Привітання (/start)"));
        EditText start = botField(st, null, SettingsActivity.str(rules, "start"), L.t("Привітання на /start, наприклад: Привіт, {name}! Я вмію…"), true, 2000);
        EditText startBtns = botField(st, null, SettingsActivity.str(rules, "start_buttons"), btnHint, true, 1000);

        // команди: меню «/» (commands) + відповіді конструктора (rules.commands)
        LinkedHashMap<String, String> descs = new LinkedHashMap<>();
        for (JsonElement e : EdgeClient.arr(bot, "commands")) {
            if (!e.isJsonObject()) continue;
            String c = SettingsActivity.str(e.getAsJsonObject(), "command");
            if (c != null) descs.put(c, SettingsActivity.nz(SettingsActivity.str(e.getAsJsonObject(), "description")));
        }
        LinkedHashMap<String, JsonObject> replies = new LinkedHashMap<>();
        for (JsonElement e : EdgeClient.arr(rules, "commands")) {
            if (!e.isJsonObject()) continue;
            String c = SettingsActivity.str(e.getAsJsonObject(), "command");
            if (c != null) replies.put(c, e.getAsJsonObject());
        }
        List<String> names = new ArrayList<>(descs.keySet());
        for (String k : replies.keySet()) if (!names.contains(k)) names.add(k);
        names.remove("start");

        LinearLayout cmds = formCard(body, L.t("Команди"));
        LinearLayout cmdBox = new LinearLayout(act);
        cmdBox.setOrientation(LinearLayout.VERTICAL);
        cmds.addView(cmdBox);
        List<CmdRow> cmdRows = new ArrayList<>();
        Consumer<String[]> addCmd = v -> {
            CmdRow row = new CmdRow();
            LinearLayout node = new LinearLayout(act);
            node.setOrientation(LinearLayout.VERTICAL);
            LinearLayout line = new LinearLayout(act);
            line.setGravity(Gravity.CENTER_VERTICAL);
            TextView slash = new TextView(act);
            slash.setText("/");
            slash.setTextSize(18);
            slash.setTypeface(LuFont.extrabold());
            slash.setTextColor(act.C_ACCENT);
            slash.setPadding(act.dp(4), 0, act.dp(6), 0);
            line.addView(slash);
            row.cmd = new EditText(act, null, 0, R.style.LuEditField_Code);
            row.cmd.setSingleLine(true);
            row.cmd.setHint("command");
            row.cmd.setText(v[0]);
            row.cmd.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            row.cmd.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
            line.addView(row.cmd, new LinearLayout.LayoutParams(0, act.dp(48), 1f));
            TextView rm = new TextView(act);
            rm.setText("✕");
            rm.setTextSize(16);
            rm.setGravity(Gravity.CENTER);
            rm.setTextColor(act.getColor(R.color.lu_text_hint));
            line.addView(rm, new LinearLayout.LayoutParams(act.dp(40), act.dp(48)));
            node.addView(line);
            row.desc = botField(node, null, v[1], L.t("Опис у меню"), false, 256);
            row.reply = botField(node, null, v[2], L.t("Відповідь (порожньо — обробляє ваш код)"), true, 2000);
            row.buttons = botField(node, null, v[3], btnHint, true, 1000);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
            if (cmdBox.getChildCount() > 0) nl.topMargin = act.dp(18);
            cmdBox.addView(node, nl);
            row.node = node;
            cmdRows.add(row);
            rm.setOnClickListener(x -> { cmdRows.remove(row); cmdBox.removeView(node); });
        };
        for (String n : names) {
            JsonObject rr = replies.get(n);
            addCmd.accept(new String[]{n, SettingsActivity.nz(descs.get(n)), rr != null ? SettingsActivity.nz(SettingsActivity.str(rr, "reply")) : "", rr != null ? SettingsActivity.nz(SettingsActivity.str(rr, "buttons")) : ""});
        }
        botLink(cmds, L.t("+ Команда"), () -> addCmd.accept(new String[]{"", "", "", ""}));

        LinearLayout kws = formCard(body, L.t("Ключові слова"));
        TextView kwNote = new TextView(act);
        kwNote.setText(L.t("Відповідь, якщо повідомлення містить слово, дорівнює йому або починається з нього."));
        kwNote.setTextSize(12.5f);
        kwNote.setTextColor(act.getColor(R.color.lu_text_hint));
        kwNote.setPadding(act.dp(4), 0, act.dp(4), act.dp(8));
        kws.addView(kwNote);
        LinearLayout kwBox = new LinearLayout(act);
        kwBox.setOrientation(LinearLayout.VERTICAL);
        kws.addView(kwBox);
        List<KwRow> kwRows = new ArrayList<>();
        Consumer<String[]> addKw = v -> {
            KwRow row = new KwRow();
            row.mode[0] = Arrays.asList(KW_MODES).contains(v[2]) ? v[2] : "contains";
            LinearLayout node = new LinearLayout(act);
            node.setOrientation(LinearLayout.VERTICAL);
            LinearLayout line = new LinearLayout(act);
            line.setGravity(Gravity.CENTER_VERTICAL);
            TextView mode = new TextView(act);
            mode.setText(kwModeLabel(row.mode[0]) + " ▾");
            mode.setTextSize(13f);
            mode.setTypeface(LuFont.bold());
            mode.setTextColor(act.C_ACCENT);
            mode.setGravity(Gravity.CENTER);
            mode.setPadding(act.dp(10), 0, act.dp(10), 0);
            GradientDrawable mg = new GradientDrawable();
            mg.setCornerRadius(act.dp(14));
            mg.setColor(LuTheme.accent(act, 0x1F));
            mode.setBackground(mg);
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-2, act.dp(40));
            ml.setMarginEnd(act.dp(8));
            line.addView(mode, ml);
            mode.setOnClickListener(x -> {
                String[] labels = new String[KW_MODES.length];
                int s = 0;
                for (int i = 0; i < KW_MODES.length; i++) {
                    labels[i] = kwModeLabel(KW_MODES[i]);
                    if (KW_MODES[i].equals(row.mode[0])) s = i;
                }
                act.choice(L.t("Режим"), null, labels, s, -1, i -> {
                    row.mode[0] = KW_MODES[i];
                    mode.setText(kwModeLabel(row.mode[0]) + " ▾");
                });
            });
            row.match = new EditText(act, null, 0, R.style.LuEditField_Code);
            row.match.setSingleLine(true);
            row.match.setHint(L.t("Слово або фраза"));
            row.match.setText(v[0]);
            row.match.setFilters(new InputFilter[]{new InputFilter.LengthFilter(64)});
            line.addView(row.match, new LinearLayout.LayoutParams(0, act.dp(48), 1f));
            TextView rm = new TextView(act);
            rm.setText("✕");
            rm.setTextSize(16);
            rm.setGravity(Gravity.CENTER);
            rm.setTextColor(act.getColor(R.color.lu_text_hint));
            line.addView(rm, new LinearLayout.LayoutParams(act.dp(40), act.dp(48)));
            node.addView(line);
            row.reply = botField(node, null, v[1], L.t("Відповідь"), true, 2000);
            row.buttons = botField(node, null, v[3], btnHint, true, 1000);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
            if (kwBox.getChildCount() > 0) nl.topMargin = act.dp(18);
            kwBox.addView(node, nl);
            row.node = node;
            kwRows.add(row);
            rm.setOnClickListener(x -> { kwRows.remove(row); kwBox.removeView(node); });
        };
        for (JsonElement e : EdgeClient.arr(rules, "keywords")) {
            if (!e.isJsonObject()) continue;
            JsonObject k = e.getAsJsonObject();
            String mode = SettingsActivity.str(k, "mode") != null ? SettingsActivity.str(k, "mode") : EdgeClient.bool(k, "exact") ? "exact" : "contains";
            addKw.accept(new String[]{SettingsActivity.nz(SettingsActivity.str(k, "match")), SettingsActivity.nz(SettingsActivity.str(k, "reply")), mode, SettingsActivity.nz(SettingsActivity.str(k, "buttons"))});
        }
        botLink(kws, L.t("+ Слово"), () -> addKw.accept(new String[]{"", "", "contains", ""}));

        LinearLayout fb = formCard(body, L.t("Інакше"));
        EditText fallback = botField(fb, null, SettingsActivity.str(rules, "fallback"),
                L.t("Якщо нічого не підійшло (лише в особистому чаті). Порожньо — мовчати."), true, 2000);
        EditText fallbackBtns = botField(fb, null, SettingsActivity.str(rules, "fallback_buttons"), btnHint, true, 1000);

        TextView err = botError(body);
        TextView[] cta = new TextView[1];
        cta[0] = botButton(body, L.t("Зберегти"), true, () -> {
            act.hideKeyboard();
            JsonArray menu = new JsonArray();
            JsonObject startCmd = new JsonObject();
            startCmd.addProperty("command", "start");
            String sd = descs.get("start");
            startCmd.addProperty("description", sd != null && !sd.isEmpty() ? sd : L.t("Почати"));
            menu.add(startCmd);
            JsonArray ruleCmds = new JsonArray();
            Set<String> seen = new HashSet<>();
            seen.add("start");
            for (CmdRow r : cmdRows) {
                String c = r.cmd.getText().toString().trim().replaceFirst("^/", "").toLowerCase(Locale.ROOT);
                if (c.isEmpty() || !seen.add(c)) continue;
                JsonObject m = new JsonObject();
                m.addProperty("command", c);
                m.addProperty("description", r.desc.getText().toString().trim());
                menu.add(m);
                String reply = r.reply.getText().toString().trim();
                if (!reply.isEmpty()) {
                    JsonObject rc = new JsonObject();
                    rc.addProperty("command", c);
                    rc.addProperty("reply", reply);
                    rc.addProperty("buttons", r.buttons.getText().toString().trim());
                    ruleCmds.add(rc);
                }
            }
            JsonArray kwArr = new JsonArray();
            for (KwRow r : kwRows) {
                String m = r.match.getText().toString().trim(), reply = r.reply.getText().toString().trim();
                if (m.isEmpty() || reply.isEmpty()) continue;
                JsonObject k = new JsonObject();
                k.addProperty("match", m);
                k.addProperty("reply", reply);
                k.addProperty("mode", r.mode[0]);
                k.addProperty("buttons", r.buttons.getText().toString().trim());
                kwArr.add(k);
            }
            JsonObject nr = new JsonObject();
            nr.addProperty("start", start.getText().toString().trim());
            nr.addProperty("start_buttons", startBtns.getText().toString().trim());
            nr.addProperty("fallback", fallback.getText().toString().trim());
            nr.addProperty("fallback_buttons", fallbackBtns.getText().toString().trim());
            nr.add("commands", ruleCmds);
            nr.add("keywords", kwArr);
            botUpdate(bot, cta[0], err, saved, "useBuilder", use[0], "commands", menu, "rules", nr);
        });
    }

    // ── Bot API ──

    private void botApiTab(LinearLayout body, JsonObject bot, BotSaved saved, Runnable reload) {
        String apiBase = Bots.API_BASE;

        LinearLayout tok = act.card(body, L.t("Токен"));
        SettingsActivity.Row tr = act.new Row(tok, R.drawable.lu_ic_key, SettingsActivity.C_GOLD, "••••••••" + SettingsActivity.nz(SettingsActivity.str(bot, "tokenHint")),
                L.t("Повний токен показується лише при створенні. Загубили — згенеруйте новий."));
        tr.title.setTypeface(Typeface.MONOSPACE);
        tr.noChevron();
        tr.value(L.t("Згенерувати новий"));
        tr.value.setTextColor(act.C_ACCENT);
        tr.click(() -> act.confirm(L.t("Згенерувати новий токен?"), L.t("Старий токен одразу перестане працювати — код бота треба буде оновити."),
                L.t("Згенерувати"), true, () -> SettingsRepository.call(Bots.FN, "token", r -> {
                    if (act.isDestroyed()) return;
                    // після «Я зберіг» — свіжий бот (нові останні 4 символи токена)
                    showBotToken(SettingsActivity.str(r, "token"), false, () -> SettingsRepository.call(Bots.FN, "get", r2 -> {
                        JsonObject nb = EdgeClient.obj(r2, "bot");
                        if (nb != null && !act.isDestroyed()) saved.saved(nb);
                    }, e -> { }, "botId", SettingsActivity.str(bot, "id")));
                }, e -> act.toast(Bots.human(e)), "botId", SettingsActivity.str(bot, "id"))));

        LinearLayout ep = formCard(body, L.t("Адреса API"));
        TextView url = new TextView(act);
        url.setText(apiBase + "<method>");
        url.setTypeface(Typeface.MONOSPACE);
        url.setTextSize(12.5f);
        url.setTextColor(act.getColor(R.color.lu_text_primary));
        url.setTextIsSelectable(true);
        url.setPadding(act.dp(4), act.dp(2), act.dp(4), act.dp(2));
        ep.addView(url);
        botButton(ep, L.t("Копіювати"), false, () -> copyText(apiBase));
        TextView epHint = new TextView(act);
        epHint.setText(L.t("Заголовок Authorization: Bot <токен>. Методи: getMe, getUpdates, sendMessage, editMessageText, editMessageReplyMarkup, deleteMessage, answerCallbackQuery, setMyCommands, setWebhook, deleteWebhook, getWebhookInfo."));
        epHint.setTextSize(12.5f);
        epHint.setTextColor(act.getColor(R.color.lu_text_hint));
        epHint.setPadding(act.dp(4), act.dp(10), act.dp(4), 0);
        ep.addView(epHint);

        LinearLayout hook = formCard(body, "Webhook");
        TextView hookHint = new TextView(act);
        hookHint.setText(L.t("Без webhook ваш код забирає події через getUpdates. З webhook LinkUp сам надсилає POST з подією на вашу адресу (лише https), а секрет приходить у заголовку X-LinkUp-Bot-Secret."));
        hookHint.setTextSize(12.5f);
        hookHint.setTextColor(act.getColor(R.color.lu_text_hint));
        hookHint.setPadding(act.dp(4), 0, act.dp(4), act.dp(4));
        hook.addView(hookHint);
        EditText hookUrl = botField(hook, L.t("Адреса"), SettingsActivity.str(bot, "webhookUrl"), "https://example.com/linkup-bot", false, 512);
        hookUrl.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText hookSecret = botField(hook, L.t("Секрет"), "", EdgeClient.bool(bot, "webhookSecretSet")
                ? L.t("Секрет задано — введіть новий, щоб змінити")
                : L.t("Секрет (необов'язково, 8–128 символів)"), false, 128);
        hookSecret.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if (SettingsActivity.str(bot, "webhookError") != null) {
            TextView we = new TextView(act);
            we.setText(L.t("Остання помилка доставки: ") + SettingsActivity.str(bot, "webhookError"));
            we.setTextSize(12.5f);
            we.setTextColor(act.getColor(R.color.lu_error));
            we.setPadding(act.dp(4), act.dp(10), act.dp(4), 0);
            hook.addView(we);
        }
        int pending = EdgeClient.integer(bot, "pendingUpdates");
        if (pending > 0) {
            TextView pu = new TextView(act);
            pu.setText(L.t("Подій у черзі: ") + pending);
            pu.setTextSize(12.5f);
            pu.setTextColor(act.getColor(R.color.lu_text_secondary));
            pu.setPadding(act.dp(4), act.dp(8), act.dp(4), 0);
            hook.addView(pu);
        }
        TextView err = botError(hook);
        TextView[] cta = new TextView[1];
        cta[0] = botButton(hook, L.t("Зберегти"), true, () -> {
            String u = hookUrl.getText().toString().trim(), s = hookSecret.getText().toString().trim();
            if (!u.isEmpty() && !u.startsWith("https://")) {
                err.setText(L.t("Webhook має бути https://"));
                err.setVisibility(View.VISIBLE);
                act.shake(err);
                return;
            }
            if (!s.isEmpty() && !s.matches("[A-Za-z0-9_\\-]{8,128}")) {
                err.setText(L.t("Секрет: 8–128 символів — латинські літери, цифри, «_», «-»"));
                err.setVisibility(View.VISIBLE);
                act.shake(err);
                return;
            }
            act.hideKeyboard();
            if (u.isEmpty()) botUpdate(bot, cta[0], err, saved, "webhookUrl", "", "webhookSecret", "");
            else if (!s.isEmpty()) botUpdate(bot, cta[0], err, saved, "webhookUrl", u, "webhookSecret", s);
            else botUpdate(bot, cta[0], err, saved, "webhookUrl", u);
        });

        LinearLayout ex = formCard(body, L.t("Приклад"));
        String curl = "curl -H \"Authorization: Bot <TOKEN>\" " + apiBase + "getMe";
        TextView code = new TextView(act);
        code.setText(curl);
        code.setTypeface(Typeface.MONOSPACE);
        code.setTextSize(12f);
        code.setTextColor(act.getColor(R.color.lu_text_primary));
        code.setTextIsSelectable(true);
        code.setPadding(act.dp(12), act.dp(12), act.dp(12), act.dp(12));
        GradientDrawable cg = new GradientDrawable();
        cg.setCornerRadius(act.dp(14));
        cg.setColor(LuTheme.accent(act, 0x14));
        code.setBackground(cg);
        ex.addView(code, new LinearLayout.LayoutParams(-1, -2));
        botButton(ex, L.t("Копіювати"), false, () -> copyText(curl));
    }
}
