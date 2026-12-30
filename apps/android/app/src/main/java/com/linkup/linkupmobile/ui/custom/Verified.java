package com.linkup.linkupmobile.ui.custom;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.DynamicDrawableSpan;
import android.text.style.ImageSpan;

import com.linkup.linkupmobile.R;

/** Назва з синьою «галочкою» офіційного каналу — значок одразу після тексту, а не біля краю рядка. */
public final class Verified {
    private Verified() { }

    public static CharSequence name(Context c, CharSequence name, float textSizePx) {
        SpannableStringBuilder sb = new SpannableStringBuilder(name).append("\u00A0 ");
        Drawable d = c.getDrawable(R.drawable.lu_ic_verified);
        if (d == null) return name;
        int s = Math.round(textSizePx * 0.95f);
        d.setBounds(0, 0, s, s);
        int align = Build.VERSION.SDK_INT >= 29 ? DynamicDrawableSpan.ALIGN_CENTER : DynamicDrawableSpan.ALIGN_BASELINE;
        sb.setSpan(new ImageSpan(d, align), sb.length() - 1, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }
}
