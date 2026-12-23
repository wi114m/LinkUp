import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.stream.Stream;

/** Збирає LinkUp.jar: класи програми + усі бібліотеки. Запуск: java FatJar.java <target/classes> <файл із classpath> <LinkUp.jar> */
public class FatJar {
    public static void main(String[] a) throws Exception {
        Path classes = Path.of(a[0]);
        Map<String, byte[]> files = new LinkedHashMap<>();
        Map<String, StringBuilder> services = new TreeMap<>();
        try (Stream<Path> s = Files.walk(classes)) {
            for (Path p : (Iterable<Path>) s.filter(Files::isRegularFile).sorted()::iterator)
                add(files, services, classes.relativize(p).toString().replace('\\', '/'), Files.readAllBytes(p));
        }
        for (String lib : Files.readString(Path.of(a[1])).trim().split(File.pathSeparator)) {
            try (JarFile j = new JarFile(lib)) {
                for (JarEntry e : Collections.list(j.entries()))
                    if (!e.isDirectory()) try (InputStream in = j.getInputStream(e)) { add(files, services, e.getName(), in.readAllBytes()); }
            }
        }
        Manifest m = new Manifest();
        m.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        m.getMainAttributes().put(Attributes.Name.MAIN_CLASS, "edu.linkup.Launcher");
        m.getMainAttributes().put(new Attributes.Name("Multi-Release"), "true");
        try (JarOutputStream out = new JarOutputStream(new BufferedOutputStream(Files.newOutputStream(Path.of(a[2]))), m)) {
            out.setLevel(9);
            for (var e : services.entrySet()) put(out, e.getKey(), e.getValue().toString().getBytes("UTF-8"));
            for (var e : files.entrySet()) put(out, e.getKey(), e.getValue());
        }
        System.out.println(a[2] + ": " + (files.size() + services.size()) + " files, " + Files.size(Path.of(a[2])) / 1024 / 1024 + " MB");
    }

    private static void add(Map<String, byte[]> files, Map<String, StringBuilder> services, String name, byte[] data) {
        if (name.equals("META-INF/MANIFEST.MF") || name.endsWith("module-info.class") || name.endsWith(".env")
                || name.matches("META-INF/[^/]+\\.(SF|RSA|DSA|EC)")) return;
        if (name.startsWith("META-INF/services/")) {   // кілька бібліотек реєструють один сервіс — потрібні всі
            services.computeIfAbsent(name, k -> new StringBuilder()).append(new String(data, java.nio.charset.StandardCharsets.UTF_8).strip()).append('\n');
            return;
        }
        files.putIfAbsent(name, data);
    }

    private static void put(JarOutputStream out, String name, byte[] data) throws IOException {
        out.putNextEntry(new JarEntry(name));
        out.write(data);
        out.closeEntry();
    }
}
