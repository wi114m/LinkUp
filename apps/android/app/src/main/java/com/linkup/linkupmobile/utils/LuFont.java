package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.graphics.Typeface;

import androidx.core.content.res.ResourcesCompat;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;

/** Шрифт застосунку (Manrope) для тексту, що створюється в коді: 400 / 600 / 700 / 800. */
public final class LuFont {

    private static Typeface regular, semibold, bold, extrabold;

    private LuFont() { }

    public static Typeface regular() { if (regular == null) regular = load(R.font.onest_regular, Typeface.DEFAULT); return regular; }

    public static Typeface semibold() { if (semibold == null) semibold = load(R.font.onest_semibold, Typeface.DEFAULT_BOLD); return semibold; }

    public static Typeface bold() { if (bold == null) bold = load(R.font.onest_bold, Typeface.DEFAULT_BOLD); return bold; }

    public static Typeface extrabold() { if (extrabold == null) extrabold = load(R.font.onest_extrabold, Typeface.DEFAULT_BOLD); return extrabold; }

    private static Typeface load(int id, Typeface fallback) {
        Context c = EdgeClient.context();
        if (c == null) return fallback;
        try {
            Typeface t = ResourcesCompat.getFont(c, id);
            return t != null ? t : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }
}
