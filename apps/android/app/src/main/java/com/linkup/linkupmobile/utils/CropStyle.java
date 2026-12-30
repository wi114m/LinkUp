package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;

import com.canhub.cropper.CropImageOptions;
import com.canhub.cropper.CropImageView;
import com.linkup.linkupmobile.utils.theme.ThemeRuntime;

/**
 * Екран обрізки (бібліотека canhub cropper) у стилі LinkUp: темне «студійне» тло, акцентна рамка,
 * «Готово» замість «CROP». Джерело зображення вибираємо самі (своя шторка), тож її вікно «Камера / Галерея» не показується.
 */
public final class CropStyle {

    private CropStyle() { }

    public static CropImageOptions avatar(Context c) {
        CropImageOptions o = base(c, L.t("Аватар"));
        o.aspectRatioX = 1;
        o.aspectRatioY = 1;
        // рамка обрізки така ж, як аватар у застосунку: у новому стилі — квадрат, у старому — коло
        o.cropShape = ThemeRuntime.isConcept()
                ? CropImageView.CropShape.RECTANGLE : CropImageView.CropShape.OVAL;
        return o;
    }

    public static CropImageOptions banner(Context c) {
        CropImageOptions o = base(c, L.t("Банер"));
        o.aspectRatioX = 3;
        o.aspectRatioY = 1;
        o.cropShape = CropImageView.CropShape.RECTANGLE;
        return o;
    }

    private static CropImageOptions base(Context c, String title) {
        int accent = LuTheme.accent(c);
        int bar = 0xFF14121F, ground = 0xFF0E0C16;
        CropImageOptions o = new CropImageOptions();
        o.fixAspectRatio = true;
        o.imageSourceIncludeCamera = false;
        o.imageSourceIncludeGallery = true;
        o.showIntentChooser = false;
        o.activityTitle = title;
        o.toolbarColor = bar;
        o.toolbarTitleColor = Color.WHITE;
        o.toolbarBackButtonColor = Color.WHITE;
        o.toolbarTintColor = Color.WHITE;
        o.activityBackgroundColor = ground;
        o.activityMenuIconColor = Color.WHITE;
        o.activityMenuTextColor = accent;
        o.cropMenuCropButtonTitle = L.t("Готово");
        o.borderLineColor = accent;
        o.borderCornerColor = accent;
        o.guidelinesColor = 0x55FFFFFF;
        o.backgroundColor = 0xB30E0C16; // затемнення поза рамкою
        o.progressBarColor = accent;
        o.showCropLabel = false;
        o.outputCompressFormat = Bitmap.CompressFormat.JPEG;
        o.outputCompressQuality = 92;
        return o;
    }
}
