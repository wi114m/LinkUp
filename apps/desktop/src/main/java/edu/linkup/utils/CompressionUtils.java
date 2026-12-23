package edu.linkup.utils;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Iterator;

public class CompressionUtils {

    /**
     * Файл для завантаження у чат.
     * compress = true — JPEG ~85 %, довгий бік до 2560;
     * compress = false — оригінал (повна якість, як «без стиснення» в Telegram), але фото, яке не влазить
     * у ліміт сервера (10 МБ), або BMP (сховище його не приймає як картинку) все одно стискається.
     */
    public static File prepareForUpload(File file, boolean compress) {
        if (compress || file == null) return compressImageIfNeeded(file);
        String n = file.getName().toLowerCase();
        boolean bmp = n.endsWith(".bmp");
        // Скільки важить фото «без стиснення», вирішує сервер: сховище спільне для всіх
        boolean photo = MediaUploader.mimeOf(n).startsWith("image/");
        boolean tooBig = file.length() > MediaUploader.limitForFile(file.getName()) || photo && file.length() > RemoteConfig.rawImageLimit();
        return bmp || tooBig ? compressImageIfNeeded(file) : file;
    }

    /**
     * EXIF Orientation (1..8) для JPEG; 1 — якщо тегу немає або це не JPEG.
     * Читаємо лише заголовок (сегмент APP1), без сторонніх бібліотек.
     */
    public static int exifOrientation(File file) {
        if (file == null) return 1;
        String n = file.getName().toLowerCase();
        if (!n.endsWith(".jpg") && !n.endsWith(".jpeg") && !n.endsWith(".jfif")) return 1;
        try (java.io.DataInputStream in = new java.io.DataInputStream(
                new java.io.BufferedInputStream(new java.io.FileInputStream(file)))) {
            if (in.readUnsignedShort() != 0xFFD8) return 1;               // SOI
            while (true) {
                int marker = in.readUnsignedShort();
                if ((marker & 0xFF00) != 0xFF00 || marker == 0xFFDA) return 1;   // SOS — далі лише дані
                int len = in.readUnsignedShort() - 2;
                if (len < 0) return 1;
                if (marker != 0xFFE1) { in.skipNBytes(len); continue; }
                byte[] seg = new byte[len];
                in.readFully(seg);
                if (len < 14 || seg[0] != 'E' || seg[1] != 'x' || seg[2] != 'i' || seg[3] != 'f') { continue; }
                int t = 6;                                                  // початок TIFF
                boolean le = seg[t] == 'I';
                int ifd = t + readInt(seg, t + 4, le);
                int count = readShort(seg, ifd, le);
                for (int i = 0; i < count; i++) {
                    int e = ifd + 2 + i * 12;
                    if (e + 10 > len) break;
                    if (readShort(seg, e, le) == 0x0112) {
                        int v = readShort(seg, e + 8, le);
                        return v >= 1 && v <= 8 ? v : 1;
                    }
                }
                return 1;
            }
        } catch (Exception e) {
            return 1;
        }
    }

    private static int readShort(byte[] b, int o, boolean le) {
        return le ? (b[o] & 0xFF) | (b[o + 1] & 0xFF) << 8 : (b[o] & 0xFF) << 8 | (b[o + 1] & 0xFF);
    }

    private static int readInt(byte[] b, int o, boolean le) {
        return le ? readShort(b, o, true) | readShort(b, o + 2, true) << 16
                  : readShort(b, o, false) << 16 | readShort(b, o + 2, false);
    }

    /** Повернути/відобразити картинку так, як її показує телефон (EXIF orientation 2..8). */
    private static BufferedImage applyOrientation(BufferedImage src, int o) {
        int w = src.getWidth(), h = src.getHeight();
        boolean swap = o >= 5;
        java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform();
        switch (o) {
            case 2 -> { t.translate(w, 0); t.scale(-1, 1); }
            case 3 -> { t.translate(w, h); t.rotate(Math.PI); }
            case 4 -> { t.translate(0, h); t.scale(1, -1); }
            case 5 -> { t.rotate(-Math.PI / 2); t.scale(-1, 1); }
            case 6 -> { t.translate(h, 0); t.rotate(Math.PI / 2); }
            case 7 -> { t.scale(-1, 1); t.translate(-h, 0); t.translate(0, w); t.rotate(3 * Math.PI / 2); }
            case 8 -> { t.translate(0, w); t.rotate(3 * Math.PI / 2); }
            default -> { return src; }
        }
        BufferedImage dst = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, dst.getWidth(), dst.getHeight());
        g.drawImage(src, t, null);
        g.dispose();
        return dst;
    }

    private static final int MAX_IMAGE_DIMENSION = 2560; // довгий бік (як у мобільному: чітко й на 4K-екрані)
    private static final float COMPRESSION_QUALITY = 0.85f; // JPEG ~85 %

    /**
     * 🔥 СУПЕР-ОПТИМІЗАТОР ЗОБРАЖЕНЬ (З фіксом Bogus input colorspace)
     * Перевіряє файл, усуває конфліктні колірні простори, робить м'який ресайз під FullHD та стискає вагу до 80%.
     * * @param originalFile оригінальний важкий файл від користувача
     * @return новий оптимізований тимчасовий файл, або оригінальний, якщо стиснення не потрібне
     */
    public static File compressImageIfNeeded(File originalFile) {
        if (originalFile == null || !originalFile.exists()) {
            return originalFile;
        }

        String fileName = originalFile.getName().toLowerCase();

        // Стискаємо тільки растрові зображення, які зазвичай важать багато
        if (!fileName.endsWith(".jpg") && !fileName.endsWith(".jpeg") &&
                !fileName.endsWith(".png") && !fileName.endsWith(".bmp")) {
            return originalFile; // Документи, аудіо, відео чи гіфки пропускаємо без змін
        }

        try {
            // 1. Читаємо картинку в пам'ять
            BufferedImage originalImage = ImageIO.read(originalFile);
            if (originalImage == null) return originalFile; // Якщо файл битий або формат не підтримується - повертаємо як є

            // Фото з телефона: пікселі лежать «боком», а правильний поворот записаний в EXIF.
            // ImageIO EXIF не читає, тож без цього стиснене фото приходило поверненим на 90°.
            int orientation = exifOrientation(originalFile);
            if (orientation > 1) originalImage = applyOrientation(originalImage, orientation);

            int originWidth = originalImage.getWidth();
            int originHeight = originalImage.getHeight();

            // 🔥 КРОК 1 (ФІКС БАГУ): Переганяємо картинку на стандартне RGB-полотно з білим фоном.
            // Це повністю очищує CMYK, RGBA або "неправильні" ICC профілі скріншотів, через які падала Java.
            BufferedImage rgbImage = new BufferedImage(originWidth, originHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2d = rgbImage.createGraphics();

            // Підкладаємо білий фон, щоб уникнути чорноти у прозорих PNG
            g2d.setColor(Color.WHITE);
            g2d.fillRect(0, 0, originWidth, originHeight);

            // Малюємо оригінал на безпечному полотні
            g2d.drawImage(originalImage, 0, 0, null);
            g2d.dispose();

            BufferedImage targetImage = rgbImage;

            // 2. КРОК А: Розумний ресайз (якщо фото більше ніж Full HD по будь-якій стороні)
            if (originWidth > MAX_IMAGE_DIMENSION || originHeight > MAX_IMAGE_DIMENSION) {
                int newWidth = originWidth;
                int newHeight = originHeight;

                if (originWidth > originHeight) {
                    newWidth = MAX_IMAGE_DIMENSION;
                    newHeight = (int) (originHeight * ((double) MAX_IMAGE_DIMENSION / originWidth));
                } else {
                    newHeight = MAX_IMAGE_DIMENSION;
                    newWidth = (int) (originWidth * ((double) MAX_IMAGE_DIMENSION / originHeight));
                }

                // Створюємо фінальне зменшене полотно
                targetImage = new BufferedImage(newWidth, newHeight, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = targetImage.createGraphics();

                // Налаштовуємо преміальні рендеринг-хінти для збереження чіткості тексту та згладжування деталей
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                // Заливаємо фон і малюємо картинку з очищеного rgbImage
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, newWidth, newHeight);
                g.drawImage(rgbImage, 0, 0, newWidth, newHeight, null);
                g.dispose();

                System.out.println("[COMPRESS] Ресайз проведено: з " + originWidth + "x" + originHeight + " до " + newWidth + "x" + newHeight);
            }

            // 3. КРОК Б: Глибока компресія байтів (ImageWriteParam) у тимчасовий файл
            File tempCompressedFile = File.createTempFile("linkup_upload_", ".jpg");
            tempCompressedFile.deleteOnExit(); // Автоматично видалити з ПК після закриття програми

            Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
            if (!writers.hasNext()) return originalFile;

            ImageWriter writer = writers.next();
            try (ImageOutputStream ios = ImageIO.createImageOutputStream(new FileOutputStream(tempCompressedFile))) {
                writer.setOutput(ios);

                ImageWriteParam param = writer.getDefaultWriteParam();
                if (param.canWriteCompressed()) {
                    param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                    param.setCompressionQuality(COMPRESSION_QUALITY);
                }

                writer.write(null, new IIOImage(targetImage, null, null), param);
            }
            writer.dispose();

            // Перевіряємо, чи отримали ми реальний профіт у вазі (якщо раптом оригінал важив менше — шлемо оригінал).
            // Повернуте за EXIF фото шлемо стиснене завжди: оригінал без повороту показався б боком.
            boolean mustConvert = fileName.endsWith(".bmp");
            if (mustConvert || orientation > 1 || tempCompressedFile.length() < originalFile.length()) {
                long savedBytes = originalFile.length() - tempCompressedFile.length();
                System.out.println("[COMPRESS] Успіх! Файл стиснуто. Заощаджено: " + (savedBytes / 1024) + " КБ трафіку.");
                return tempCompressedFile;
            } else {
                System.out.println("[COMPRESS] Оригінальний файл вже є оптимальним за розміром.");
                return originalFile;
            }

        } catch (IOException e) {
            System.err.println("❌ Помилка алгоритму стиснення зображення: " + e.getMessage());
            return originalFile; // У разі форс-мажору відправляємо оригінал, щоб месенджер не падав для користувача
        }
    }
}