package com.linkup.linkupmobile.ui.auth;

import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.ui.LuActivity;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.EdgeToEdge;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;

/**
 * Умови використання LinkUp — простий текстовий екран (відкривається з екрана входу).
 * Текст описує лише те, що в застосунку справді є; перед публікацією його варто показати юристу.
 */
public class TermsActivity extends LuActivity {

    /** Розділи: заголовок і текст (українською; переклад — через L.t). */
    private static final String[][] SECTIONS = {
            {"Що таке LinkUp",
                    "LinkUp — це месенджер: особисті й групові чати, дзвінки, канали, історії та боти. Ми можемо змінювати, додавати або прибирати функції."},
            {"Ваш акаунт",
                    "Увійти можна за одноразовим кодом, що приходить на пошту, або через Google. Не передавайте код іншим людям: хто має доступ до вашої пошти, той може увійти в акаунт. Видалити акаунт можна будь-коли в налаштуваннях."},
            {"Що заборонено",
                    "Не використовуйте LinkUp, щоб розсилати спам, ображати чи цькувати людей, видавати себе за когось іншого, поширювати незаконний вміст або шкідливі файли чи порушувати роботу сервісу."},
            {"Ваш вміст",
                    "Повідомлення, фото, відео та інші файли належать вам. Ви дозволяєте нам зберігати й передавати їх лише для того, щоб LinkUp працював: доставляти повідомлення, показувати історії, синхронізувати ваші пристрої."},
            {"Дані",
                    "Ми зберігаємо пошту, профіль, повідомлення й файли на наших серверах, щоб вони були доступні на всіх ваших пристроях. Для сповіщень і звітів про збої застосунок використовує сервіси Google Firebase. Хто бачить ваш профіль і хто може вам писати, налаштовується в розділі «Конфіденційність і безпека»."},
            {"Платні функції",
                    "Деякі функції доступні за підпискою. Ціну й умови оплати ви бачите перед покупкою."},
            {"Скарги й обмеження",
                    "На повідомлення можна поскаржитися. Якщо акаунт порушує ці умови, ми можемо обмежити його можливості або заблокувати його."},
            {"Без гарантій",
                    "Ми стараємося, щоб LinkUp працював стабільно, але не можемо гарантувати, що він завжди буде доступний і без помилок."},
            {"Зміни умов",
                    "Ми можемо оновлювати ці умови. Про важливі зміни повідомимо в застосунку. Якщо ви й далі користуєтеся LinkUp після оновлення, це означає згоду з новою редакцією."},
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.apply(this);
        DesignConcept.Pal p = DesignConcept.pal(this);
        int page = p.bg;
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(!p.dark);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightNavigationBars(!p.dark);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(page);

        // верхня панель: лише «назад»
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.lu_ic_back);
        back.setColorFilter(p.ink);
        back.setPadding(dp(10), dp(10), dp(10), dp(10));
        back.setContentDescription(L.t("Назад"));
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        back.setBackgroundResource(tv.resourceId);
        back.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(44), dp(44));
        bl.leftMargin = dp(10);
        bl.topMargin = dp(4);
        root.addView(back, bl);

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(6), dp(24), dp(32));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        TextView title = text(L.t("Умови використання"), LuFont.extrabold(), 30f, p.ink);
        title.setLetterSpacing(-0.025f);
        body.addView(title);

        TextView date = text(L.t("Редакція від 16 грудня 2026 р."), LuFont.regular(), 13.5f, p.hint);
        body.addView(date, margins(dp(6), 0));

        TextView intro = text(L.t("Ці умови описують, як користуватися LinkUp. Створюючи акаунт або входячи в нього, ви погоджуєтеся з ними."),
                LuFont.regular(), 16f, p.ink);
        intro.setLineSpacing(dp(4), 1f);
        body.addView(intro, margins(dp(20), 0));

        for (String[] s : SECTIONS) {
            TextView h = text(L.t(s[0]), LuFont.bold(), 18f, p.ink);
            body.addView(h, margins(dp(28), 0));
            TextView t = text(L.t(s[1]), LuFont.regular(), 15.5f, p.ink2);
            t.setLineSpacing(dp(4), 1f);
            body.addView(t, margins(dp(8), 0));
        }

        setContentView(root);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, 0);
            body.setPadding(dp(24), dp(6), dp(24), dp(32) + bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private TextView text(CharSequence s, Typeface tf, float sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTypeface(tf);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.START);
        t.setTextIsSelectable(false);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        return t;
    }

    private static LinearLayout.LayoutParams margins(int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = top;
        lp.bottomMargin = bottom;
        return lp;
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
