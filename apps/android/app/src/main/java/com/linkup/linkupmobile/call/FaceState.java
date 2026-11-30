package com.linkup.linkupmobile.call;

import android.graphics.PointF;
import android.graphics.Rect;

import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceContour;
import com.google.mlkit.vision.face.FaceLandmark;

import java.util.List;

/**
 * Обличчя для AR-масок: ключові точки й «вирази» (рот відкритий, усмішка, брови підняті, очі заплющені).
 * Точки — у координатах вертикального кадру, частками ширини (x) і висоти (y), тож не залежать від розміру
 * копії, на якій шукали обличчя. Вирази — 0…1.
 */
final class FaceState {

    // точки (частки кадру)
    float eyeLx, eyeLy, eyeRx, eyeRy;      // ліве / праве око на картинці
    float noseX, noseY;                    // кінчик носа
    float mouthTopX, mouthTopY;            // нижній край верхньої губи (середина)
    float mouthBotX, mouthBotY;            // верхній край нижньої губи (середина)
    float foreheadX, foreheadY;            // верх овалу обличчя
    float chinX, chinY;
    float cheekLx, cheekLy, cheekRx, cheekRy;
    float width;                            // ширина обличчя, частка ширини кадру
    // вирази
    float mouthOpen, smile, browRaise, eyesClosed;
    float yaw;                              // поворот голови вліво-вправо, градуси

    FaceState copy() {
        FaceState s = new FaceState();
        s.eyeLx = eyeLx; s.eyeLy = eyeLy; s.eyeRx = eyeRx; s.eyeRy = eyeRy;
        s.noseX = noseX; s.noseY = noseY;
        s.mouthTopX = mouthTopX; s.mouthTopY = mouthTopY; s.mouthBotX = mouthBotX; s.mouthBotY = mouthBotY;
        s.foreheadX = foreheadX; s.foreheadY = foreheadY; s.chinX = chinX; s.chinY = chinY;
        s.cheekLx = cheekLx; s.cheekLy = cheekLy; s.cheekRx = cheekRx; s.cheekRy = cheekRy;
        s.width = width;
        s.mouthOpen = mouthOpen; s.smile = smile; s.browRaise = browRaise; s.eyesClosed = eyesClosed; s.yaw = yaw;
        return s;
    }

    /** Плавно наблизитися до t: точки — швидше (k), вирази — трохи повільніше, щоб не блимали. */
    void approach(FaceState t, float k) {
        eyeLx += (t.eyeLx - eyeLx) * k; eyeLy += (t.eyeLy - eyeLy) * k;
        eyeRx += (t.eyeRx - eyeRx) * k; eyeRy += (t.eyeRy - eyeRy) * k;
        noseX += (t.noseX - noseX) * k; noseY += (t.noseY - noseY) * k;
        mouthTopX += (t.mouthTopX - mouthTopX) * k; mouthTopY += (t.mouthTopY - mouthTopY) * k;
        mouthBotX += (t.mouthBotX - mouthBotX) * k; mouthBotY += (t.mouthBotY - mouthBotY) * k;
        foreheadX += (t.foreheadX - foreheadX) * k; foreheadY += (t.foreheadY - foreheadY) * k;
        chinX += (t.chinX - chinX) * k; chinY += (t.chinY - chinY) * k;
        cheekLx += (t.cheekLx - cheekLx) * k; cheekLy += (t.cheekLy - cheekLy) * k;
        cheekRx += (t.cheekRx - cheekRx) * k; cheekRy += (t.cheekRy - cheekRy) * k;
        width += (t.width - width) * k;
        float e = k * 0.7f;
        mouthOpen += (t.mouthOpen - mouthOpen) * e;
        smile += (t.smile - smile) * e;
        browRaise += (t.browRaise - browRaise) * e;
        eyesClosed += (t.eyesClosed - eyesClosed) * e;
        yaw += (t.yaw - yaw) * k;
    }

    // ── базова відстань «брова — око» для цієї людини (повільно підлаштовується) ──
    private static float browBase = -1f;

    /** З результату ML Kit. upW / upH — розмір вертикальної копії кадру, на якій шукали. */
    static FaceState from(Face f, int upW, int upH) {
        FaceState s = new FaceState();
        Rect box = f.getBoundingBox();
        float bw = box.width(), bh = box.height();

        // очі: центри контурів, інакше точки, інакше оцінка з рамки
        PointF le = center(f, FaceContour.LEFT_EYE), re = center(f, FaceContour.RIGHT_EYE);
        if (le == null) le = landmark(f, FaceLandmark.LEFT_EYE);
        if (re == null) re = landmark(f, FaceLandmark.RIGHT_EYE);
        if (le == null || re == null) {
            le = new PointF(box.exactCenterX() - bw * 0.2f, box.top + bh * 0.4f);
            re = new PointF(box.exactCenterX() + bw * 0.2f, box.top + bh * 0.4f);
        }
        if (le.x > re.x) { PointF t = le; le = re; re = t; }

        PointF nose = last(f, FaceContour.NOSE_BRIDGE);
        if (nose == null) nose = landmark(f, FaceLandmark.NOSE_BASE);
        if (nose == null) nose = new PointF(box.exactCenterX(), box.top + bh * 0.6f);

        PointF mt = mid(f, FaceContour.UPPER_LIP_BOTTOM), mb = mid(f, FaceContour.LOWER_LIP_TOP);
        PointF mouth = landmark(f, FaceLandmark.MOUTH_BOTTOM);
        if (mt == null) mt = new PointF(nose.x, nose.y + bh * 0.14f);
        if (mb == null) mb = mouth != null ? new PointF(mouth.x, mouth.y - bh * 0.04f) : new PointF(mt.x, mt.y + 1);

        // овал: верх і низ (точки з найменшим / найбільшим y), ширина
        List<PointF> oval = points(f, FaceContour.FACE);
        PointF top = null, bottom = null;
        float minX = box.left, maxX = box.right;
        if (oval != null && oval.size() > 8) {
            minX = Float.MAX_VALUE; maxX = -Float.MAX_VALUE;
            for (PointF p : oval) {
                if (top == null || p.y < top.y) top = p;
                if (bottom == null || p.y > bottom.y) bottom = p;
                minX = Math.min(minX, p.x);
                maxX = Math.max(maxX, p.x);
            }
        }
        if (top == null) top = new PointF(box.exactCenterX(), box.top);
        if (bottom == null) bottom = new PointF(box.exactCenterX(), box.bottom);
        float faceW = Math.max(bw * 0.8f, maxX - minX);
        float faceH = Math.max(1f, bottom.y - top.y);

        PointF cl = landmark(f, FaceLandmark.LEFT_CHEEK), cr = landmark(f, FaceLandmark.RIGHT_CHEEK);
        float cheekY = (nose.y + mt.y) / 2f;
        if (cl == null) cl = new PointF(le.x - faceW * 0.04f, cheekY);
        if (cr == null) cr = new PointF(re.x + faceW * 0.04f, cheekY);
        if (cl.x > cr.x) { PointF t = cl; cl = cr; cr = t; }

        s.eyeLx = le.x / upW; s.eyeLy = le.y / upH;
        s.eyeRx = re.x / upW; s.eyeRy = re.y / upH;
        s.noseX = nose.x / upW; s.noseY = nose.y / upH;
        s.mouthTopX = mt.x / upW; s.mouthTopY = mt.y / upH;
        s.mouthBotX = mb.x / upW; s.mouthBotY = mb.y / upH;
        s.foreheadX = top.x / upW; s.foreheadY = top.y / upH;
        s.chinX = bottom.x / upW; s.chinY = bottom.y / upH;
        s.cheekLx = cl.x / upW; s.cheekLy = cl.y / upH;
        s.cheekRx = cr.x / upW; s.cheekRy = cr.y / upH;
        s.width = faceW / upW;

        // рот: зазор між губами відносно висоти обличчя
        float gap = (float) Math.hypot(mb.x - mt.x, mb.y - mt.y) / faceH;
        s.mouthOpen = clamp((gap - 0.025f) / 0.11f);

        Float sm = f.getSmilingProbability();
        s.smile = sm != null ? clamp((sm - 0.35f) / 0.5f) : 0f;
        Float lo = f.getLeftEyeOpenProbability(), ro = f.getRightEyeOpenProbability();
        s.eyesClosed = lo != null && ro != null ? clamp(1f - (lo + ro) / 2f * 1.4f) : 0f;

        // брови: відстань брова—око відносно висоти обличчя проти власної «спокійної» бази
        PointF bl = mid(f, FaceContour.LEFT_EYEBROW_TOP), br = mid(f, FaceContour.RIGHT_EYEBROW_TOP);
        if (bl != null && br != null) {
            float d = ((le.y + re.y) - (bl.y + br.y)) / 2f / faceH; // середнє для обох брів
            if (browBase < 0) browBase = d;
            else if (d < browBase) browBase += (d - browBase) * 0.2f;   // спокій — швидко
            else browBase += (d - browBase) * 0.005f;                    // підняті — бази майже не чіпають
            s.browRaise = clamp((d - browBase - 0.012f) / 0.035f);
        }

        s.yaw = f.getHeadEulerAngleY();
        return s;
    }

    static void resetBaseline() { browBase = -1f; }

    private static float clamp(float v) { return Math.max(0f, Math.min(1f, v)); }

    private static List<PointF> points(Face f, int type) {
        FaceContour c = f.getContour(type);
        if (c == null) return null;
        List<PointF> p = c.getPoints();
        return p == null || p.isEmpty() ? null : p;
    }

    private static PointF center(Face f, int type) {
        List<PointF> p = points(f, type);
        if (p == null) return null;
        float x = 0, y = 0;
        for (PointF q : p) { x += q.x; y += q.y; }
        return new PointF(x / p.size(), y / p.size());
    }

    private static PointF mid(Face f, int type) {
        List<PointF> p = points(f, type);
        return p == null ? null : p.get(p.size() / 2);
    }

    private static PointF last(Face f, int type) {
        List<PointF> p = points(f, type);
        return p == null ? null : p.get(p.size() - 1);
    }

    private static PointF landmark(Face f, int type) {
        FaceLandmark l = f.getLandmark(type);
        return l == null ? null : l.getPosition();
    }
}
