package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.ui.settings.SettingsActivity;

import java.time.OffsetDateTime;

/**
 * Нові правила імені й тегу: якщо в людини ім'я з емодзі / ієрогліфами чи тег не латиницею, сервер дає 12 годин
 * (user-profile/me → nameFix { deadline, name, tag }), а потім сам підставляє ім'я й тег з пошти
 * (nameFix { autoFixed: true }). Тут — шторка з поясненням і кнопкою «Змінити», раз за запуск застосунку.
 */
public final class NameFix {

    private static String shownKey;

    private NameFix() { }

    /** Відповідь user-profile/me (з полем nameFix або без нього). */
    public static void check(Activity a, JsonObject me) {
        JsonObject fix = me != null ? EdgeClient.obj(me, "nameFix") : null;
        if (fix == null || a.isFinishing() || a.isDestroyed()) return;
        boolean auto = EdgeClient.bool(fix, "autoFixed");
        String deadline = EdgeClient.str(fix, "deadline");
        String key = auto ? "auto" : deadline;
        if (key == null || key.equals(shownKey)) return;
        boolean name = EdgeClient.bool(fix, "name"), tag = EdgeClient.bool(fix, "tag");
        JsonObject u = EdgeClient.obj(me, "user");
        SharedPreferences sp = a.getSharedPreferences("lu_namefix", Context.MODE_PRIVATE);
        if (auto) {
            // відповідь могла прийти з кешу — про автозаміну кажемо один раз
            String uid = u != null ? EdgeClient.str(u, "id") : null;
            if (uid == null || sp.getBoolean("auto_" + uid, false)) return;
            sp.edit().putBoolean("auto_" + uid, true).apply();
        } else if (u != null) {
            // відповідь могла прийти з кешу, а людина вже все виправила — перевіряємо поточні значення
            boolean badName = !NameRules.validName(EdgeClient.str(u, "firstName"), false)
                    || !NameRules.validName(EdgeClient.str(u, "lastName"), true);
            boolean badTag = !NameRules.validTag(EdgeClient.str(u, "link_tag"));
            if (!badName && !badTag) return;
            name = badName;
            tag = badTag;
        }
        shownKey = key;
        String rules = L.t("Тепер в імені можна використовувати лише літери (латиниця, кирилиця), цифри та знаки _ . ' ! ? ( ) -, а в тезі — латиницю, цифри й _ . -.");
        if (auto) {
            show(a, L.t("Ми оновили ваш профіль"), rules + "\n\n" + (name && tag
                    ? L.t("Ми підставили ім'я та тег з вашої пошти. Їх можна змінити будь-коли в профілі.")
                    : tag ? L.t("Ми підставили тег з вашої пошти. Його можна змінити будь-коли в профілі.")
                    : L.t("Ми підставили ім'я з вашої пошти. Його можна змінити будь-коли в профілі.")), L.t("Добре"));
        } else {
            String t = when(a, deadline);
            show(a, L.t("Оновіть ім'я та тег"), rules + "\n\n" + (name && tag
                    ? L.t("Змініть ім'я та тег до %s, інакше ми підставимо їх з вашої пошти.")
                    : tag ? L.t("Змініть тег до %s, інакше ми підставимо його з вашої пошти.")
                    : L.t("Змініть ім'я до %s, інакше ми підставимо його з вашої пошти.")).replace("%s", t), L.t("Пізніше"));
        }
    }

    private static String when(Activity a, String iso) {
        try {
            long t = OffsetDateTime.parse(iso).toInstant().toEpochMilli();
            return DateUtils.formatDateTime(a, t, DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_ABBREV_MONTH);
        } catch (Throwable e) {
            return L.t("12 годин");
        }
    }

    private static int dp(Activity a, float v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    private static void show(Activity a, String titleText, String body, String laterText) {
        BottomSheetDialog d = Glass.dialog(new BottomSheetDialog(a));
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.sheetBackground(a, Glass.canBlurDialogs(a), dp(a, 32)));
        int pad = dp(a, 20);
        root.setPadding(pad, dp(a, 10), pad, pad);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, ins) -> {
            Insets nav = ins.getInsets(WindowInsetsCompat.Type.navigationBars());
            v.setPadding(pad, dp(a, 10), pad, pad + nav.bottom);
            return ins;
        });

        View handle = new View(a);
        handle.setBackgroundResource(R.drawable.lu_sheet_handle);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(dp(a, 38), dp(a, 4));
        hl.gravity = Gravity.CENTER_HORIZONTAL;
        hl.bottomMargin = dp(a, 18);
        root.addView(handle, hl);

        FrameLayout badge = new FrameLayout(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(a.getColor(R.color.lu_tile_lilac));
        badge.setBackground(bg);
        TextView glyph = new TextView(a);
        glyph.setText("Aa");
        glyph.setTextSize(22);
        glyph.setTypeface(LuFont.extrabold());
        glyph.setTextColor(a.getColor(R.color.lu_tile_lilac_ink));
        glyph.setGravity(Gravity.CENTER);
        badge.addView(glyph, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(a, 64), dp(a, 64));
        bl.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(badge, bl);

        TextView title = new TextView(a, null, 0, R.style.LuText_Title);
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER);
        title.setText(titleText);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = dp(a, 14);
        root.addView(title, tl);

        TextView text = new TextView(a, null, 0, R.style.LuText_Subtitle);
        text.setGravity(Gravity.CENTER);
        text.setText(body);
        LinearLayout.LayoutParams xl = new LinearLayout.LayoutParams(-1, -2);
        xl.topMargin = dp(a, 10);
        root.addView(text, xl);

        TextView change = button(a, L.t("Змінити зараз"), true);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, dp(a, 54));
        cl.topMargin = dp(a, 18);
        root.addView(change, cl);
        change.setOnClickListener(v -> {
            d.dismiss();
            a.startActivity(new Intent(a, SettingsActivity.class)
                    .putExtra("lu_open_page", "edit").putExtra("lu_only_page", true));
        });
        TextView later = button(a, laterText, false);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, dp(a, 50));
        ll.topMargin = dp(a, 8);
        root.addView(later, ll);
        later.setOnClickListener(v -> d.dismiss());

        d.setContentView(root);
        d.getBehavior().setSkipCollapsed(true);
        d.setOnShowListener(x -> {
            View bs = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bs != null) bs.setBackgroundColor(Color.TRANSPARENT);
            d.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        });
        d.show();
    }

    private static TextView button(Activity a, String text, boolean primary) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(15.5f);
        t.setTypeface(LuFont.bold());
        if (primary) {
            t.setTextColor(Color.WHITE);
            t.setBackgroundResource(R.drawable.lu_btn_cta);
        } else {
            t.setTextColor(a.getColor(R.color.lu_text_secondary));
        }
        if (DesignConcept.enabled(a)) { // тестовий редизайн: основна — синя, другорядна — текстова синя
            DesignConcept.Role role = primary ? DesignConcept.Role.PRIMARY : DesignConcept.Role.TERTIARY;
            t.setBackground(DesignConcept.button(a.getResources(), role));
            t.setTextColor(DesignConcept.buttonText(a.getResources(), role));
            t.setTypeface(LuFont.semibold());
            t.setMinHeight(Math.round(DesignConcept.dp(a, DesignConcept.H_BUTTON)));
        }
        return t;
    }
}
