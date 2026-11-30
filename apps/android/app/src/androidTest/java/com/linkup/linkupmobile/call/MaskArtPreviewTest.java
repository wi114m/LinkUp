package com.linkup.linkupmobile.call;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Прев'ю AR-масок і фонів у PNG (для перевірки вигляду без дзвінка): кожна маска — на намальованому обличчі
 * у «спрацьованому» стані (рот відкритий, усмішка, брови підняті), фони — зменшені сцени.
 * Файли: /sdcard/Android/data/com.linkup.linkupmobile/files/fx-preview/
 */
@RunWith(AndroidJUnit4.class)
public class MaskArtPreviewTest {

    @Test
    public void renderPreviews() throws Exception {
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File dir = new File(c.getExternalFilesDir(null), "fx-preview");
        dir.mkdirs();

        FaceMasks.Mask[] all = FaceMasks.all();
        int cell = 360, cols = 4, rows = (all.length - 1 + cols - 1) / cols;
        Bitmap sheet = Bitmap.createBitmap(cell * cols, cell * rows, Bitmap.Config.ARGB_8888);
        Canvas sc = new Canvas(sheet);
        sc.drawColor(0xFF6E7F8F);
        for (int i = 1; i < all.length; i++) {
            Bitmap one = renderMask(all[i], 720, 720);
            int col = (i - 1) % cols, row = (i - 1) / cols;
            sc.drawBitmap(one, null, new RectF(col * cell, row * cell, (col + 1) * cell, (row + 1) * cell), null);
            Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
            label.setColor(Color.WHITE);
            label.setTextSize(26);
            sc.drawText(all[i].id, col * cell + 12, row * cell + 32, label);
        }
        save(sheet, new File(dir, "masks.png"));

        Backdrops.Backdrop[] bgs = Backdrops.all();
        Bitmap bsheet = Bitmap.createBitmap(180 * (bgs.length - 2), 320, Bitmap.Config.ARGB_8888);
        Canvas bc = new Canvas(bsheet);
        int k = 0;
        for (Backdrops.Backdrop b : bgs) {
            Bitmap s = Backdrops.scene(b.id);
            if (s == null) continue;
            bc.drawBitmap(s, null, new RectF(k * 180, 0, (k + 1) * 180, 320), null);
            k++;
        }
        save(bsheet, new File(dir, "backdrops.png"));
    }

    private static void save(Bitmap b, File f) throws Exception {
        try (FileOutputStream out = new FileOutputStream(f)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    /** Та сама геометрія, що й у MaskProcessor.drawPart, але на Canvas і для нерухомого обличчя. */
    private static Bitmap renderMask(FaceMasks.Mask m, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(0xFF8FA3B5);
        // обличчя-манекен
        float u = 300f; // ширина обличчя
        float ox = 360, oy = 380;
        Paint skin = new Paint(Paint.ANTI_ALIAS_FLAG);
        skin.setColor(0xFFF1C7A5);
        c.drawOval(new RectF(ox - u / 2, 250, ox + u / 2, 640), skin);
        Paint hair = new Paint(Paint.ANTI_ALIAS_FLAG);
        hair.setColor(0xFF4A3426);
        c.drawArc(new RectF(ox - u / 2 - 6, 236, ox + u / 2 + 6, 470), 180, 180, true, hair);
        Paint eye = new Paint(Paint.ANTI_ALIAS_FLAG);
        eye.setColor(0xFF2B2B2B);
        c.drawCircle(ox - 62, oy, 13, eye);
        c.drawCircle(ox + 62, oy, 13, eye);
        Paint mouth = new Paint(Paint.ANTI_ALIAS_FLAG);
        mouth.setColor(0xFF8A2E3B);
        c.drawOval(new RectF(ox - 45, 535, ox + 45, 575), mouth);

        float[][] anchor = new float[11][];
        anchor[FaceMasks.Anchor.EYE_L.ordinal()] = new float[]{ox - 62, oy};
        anchor[FaceMasks.Anchor.EYE_R.ordinal()] = new float[]{ox + 62, oy};
        anchor[FaceMasks.Anchor.EYE_MID.ordinal()] = new float[]{ox, oy};
        anchor[FaceMasks.Anchor.NOSE.ordinal()] = new float[]{ox, 470};
        anchor[FaceMasks.Anchor.MOUTH_TOP.ordinal()] = new float[]{ox, 538};
        anchor[FaceMasks.Anchor.MOUTH_BOTTOM.ordinal()] = new float[]{ox, 572};
        anchor[FaceMasks.Anchor.MOUTH.ordinal()] = new float[]{ox, 555};
        anchor[FaceMasks.Anchor.FOREHEAD.ordinal()] = new float[]{ox, 252};
        anchor[FaceMasks.Anchor.CHEEK_L.ordinal()] = new float[]{ox - 92, 488};
        anchor[FaceMasks.Anchor.CHEEK_R.ordinal()] = new float[]{ox + 92, 488};
        anchor[FaceMasks.Anchor.SCREEN_TOP.ordinal()] = new float[]{w / 2f, 0};

        for (FaceMasks.Part p : m.parts) {
            Bitmap s = MaskArt.draw(p.sprite);
            float sw = p.w * u, sh = p.h * u;
            if (p.anim == FaceMasks.Anim.TONGUE) sh *= 1f;
            float[] a = anchor[p.anchor.ordinal()];
            float x = a[0] + p.dx * u, y = a[1] + p.dy * u;
            Matrix mx = new Matrix();
            mx.postScale((p.flip ? -1f : 1f) * sw / s.getWidth(), sh / s.getHeight());
            mx.postTranslate(p.flip ? sw : 0, 0);
            mx.postTranslate(-p.px * sw, -p.py * sh);
            mx.postRotate(p.rot);
            mx.postTranslate(x, y);
            Paint pp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            pp.setAlpha(Math.round(255 * p.alpha));
            c.drawBitmap(s, mx, pp);
        }
        // кілька частинок кожного джерела — щоб побачити, як вони виглядають
        for (FaceMasks.Emitter e : m.emitters) {
            Bitmap s = MaskArt.draw(e.sprite);
            float[] a = anchor[e.anchor.ordinal()];
            for (int i = 0; i < 5; i++) {
                float sz = e.size * u * (1 + i * 0.35f);
                float x = (e.anchor == FaceMasks.Anchor.SCREEN_TOP ? 80 + i * 140 : a[0] + (i - 2) * e.spreadX * u * 0.25f);
                float y = (e.anchor == FaceMasks.Anchor.SCREEN_TOP ? 60 + i * 120 : a[1] + e.dy * u + (e.dir < 90 ? 1 : -1) * i * sz * 0.8f);
                c.drawBitmap(s, null, new RectF(x - sz / 2, y - sz / 2, x + sz / 2, y + sz / 2), null);
            }
        }
        return b;
    }
}
