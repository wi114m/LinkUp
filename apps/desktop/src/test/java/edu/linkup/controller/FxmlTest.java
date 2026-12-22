package edu.linkup.controller;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Розмітка вікон: XML цілий, обробники кнопок є в контролері, файли стилів існують. */
class FxmlTest {

    private static final Path DIR = Path.of("src/main/resources/edu/linkup");

    @Test
    void everyWindowIsConsistent() throws Exception {
        List<Path> files;
        try (Stream<Path> s = Files.list(DIR)) { files = s.filter(p -> p.toString().endsWith(".fxml")).toList(); }
        assertTrue(files.size() > 10);
        List<String> problems = new ArrayList<>();
        for (Path f : files) {
            Element root;
            try {
                root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f.toFile()).getDocumentElement();
            } catch (org.xml.sax.SAXException e) {
                problems.add(f.getFileName() + ": " + e.getMessage());
                continue;
            }
            for (String css : root.getAttribute("stylesheets").split(",")) {
                String name = css.trim().replaceFirst("^@", "");
                if (!name.isEmpty() && !Files.exists(DIR.resolve(name))) problems.add(f.getFileName() + ": немає " + name);
            }
            String controller = root.getAttribute("fx:controller");
            if (controller.isEmpty()) continue;
            List<String> methods = methods(Class.forName(controller, false, getClass().getClassLoader()));
            NodeList all = root.getElementsByTagName("*");
            for (int i = -1; i < all.getLength(); i++) {
                Element el = i < 0 ? root : (Element) all.item(i);
                for (int a = 0; a < el.getAttributes().getLength(); a++) {
                    String attr = el.getAttributes().item(a).getNodeName(), v = el.getAttributes().item(a).getNodeValue();
                    if (attr.startsWith("on") && v.startsWith("#") && !methods.contains(v.substring(1)))
                        problems.add(f.getFileName() + ": немає методу " + v);
                }
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    private static List<String> methods(Class<?> c) {
        List<String> out = new ArrayList<>();
        for (; c != null && c != Object.class; c = c.getSuperclass()) for (Method m : c.getDeclaredMethods()) out.add(m.getName());
        return out;
    }
}
