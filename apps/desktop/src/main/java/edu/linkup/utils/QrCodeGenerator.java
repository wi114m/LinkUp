package edu.linkup.utils;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;

public class QrCodeGenerator {

    /**
     * Генерує QR-код та повертає його як JavaFX Image.
     *
     * @param text         Текст або URL, який треба закодувати
     * @param width        Ширина картинки
     * @param height       Висота картинки
     * @param fgColor      Колір самого коду (крапок)
     * @param bgColor      Колір фону
     */
    public static Image generateQrCode(String text, int width, int height, Color fgColor, Color bgColor) {
        QRCodeWriter qrCodeWriter = new QRCodeWriter();
        try {
            // Матриця, де true - це зафарбований піксель (крапка), а false - порожній (фон)
            BitMatrix bitMatrix = qrCodeWriter.encode(text, BarcodeFormat.QR_CODE, width, height);

            WritableImage image = new WritableImage(width, height);

            for (int x = 0; x < width; x++) {
                for (int y = 0; y < height; y++) {
                    Color pixelColor = bitMatrix.get(x, y) ? fgColor : bgColor;
                    image.getPixelWriter().setColor(x, y, pixelColor);
                }
            }

            return image;

        } catch (WriterException e) {
            e.printStackTrace();
            return null;
        }
    }
}