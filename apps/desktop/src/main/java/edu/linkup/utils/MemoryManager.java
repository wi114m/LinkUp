package edu.linkup.utils;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

public class MemoryManager {

    // Дефолтний ліміт - 512 МБ (дуже економно для JavaFX)
    private static final int DEFAULT_MAX_RAM_MB = 512;
    private static final String LAUNCHER_FILE = "Run_LinkUp.bat";
    private static final String JAR_NAME = "LinkUp.jar"; // Заміни на реальну назву твого JAR-файлу

    /**
     * Метод, який генерує .bat файл для запуску програми з лімітом ОЗП.
     * @param maxRamMb Максимальна кількість мегабайт, яку дозволено з'їсти програмі.
     */
    public static void applyRamLimit(int maxRamMb) {
        // Мінімальний захист від дурня (щоб юзер не поставив 10 МБ і не зламав програму)
        if (maxRamMb < 256) maxRamMb = 256;

        String command = String.format("start javaw -Xms128m -Xmx%dm -jar %s", maxRamMb, JAR_NAME);

        try {
            File batFile = new File(LAUNCHER_FILE);
            FileWriter writer = new FileWriter(batFile, false); // false = перезаписувати файл
            writer.write("@echo off\n");
            writer.write("echo Starting LinkUp Messenger...\n");
            writer.write(command + "\n");
            writer.write("exit\n");
            writer.close();

            System.out.println("[MEMORY] Згенеровано лаунчер з лімітом ОЗП: " + maxRamMb + "MB");

        } catch (IOException e) {
            System.err.println("[MEMORY] Помилка створення лаунчера: " + e.getMessage());
        }
    }

    // Викликаємо це при першому запуску, щоб створити базовий файл
    public static void ensureLauncherExists() {
        File batFile = new File(LAUNCHER_FILE);
        if (!batFile.exists()) {
            applyRamLimit(DEFAULT_MAX_RAM_MB);
        }
    }
}