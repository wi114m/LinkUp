package edu.linkup.controller.chat;

import edu.linkup.model.Message;
import edu.linkup.model.SearchHit;
import edu.linkup.utils.SearchText;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Список результатів пошуку в чаті з фейковим екраном: голосові з «сервера», текст із
 * завантажених повідомлень, підсвітка слова, вибір і перехід до повідомлення.
 */
class ChatSearchResultsTest {

    private static final String ME = "u-me";
    private static final LocalDateTime NOW = LocalDateTime.now();

    /** Фейковий екран чату: що показано в стрічці, що «повертає сервер», куди перейшли. */
    static final class FakeHost implements ChatSearchResults.Host {
        String chatId = "c1";
        boolean secret;
        final List<Message> loaded = new ArrayList<>();
        final List<SearchHit> voice = new ArrayList<>();
        final List<String> voiceQueries = new CopyOnWriteArrayList<>();
        final List<SearchHit> opened = new CopyOnWriteArrayList<>();
        volatile Exception voiceError;
        volatile long slowMsFor = -1; volatile String slowQuery;

        @Override public String chatId() { return chatId; }
        @Override public boolean secretChat() { return secret; }
        @Override public List<Message> loadedMessages() { return loaded; }
        @Override public String senderLabel(String id, String serverName) { return ME.equals(id) ? "Ви" : serverName != null ? serverName : "?"; }
        @Override public List<SearchHit> searchVoice(String chatId, String query) throws Exception {
            voiceQueries.add(query);
            if (query.equals(slowQuery)) Thread.sleep(slowMsFor);
            if (voiceError != null) throw voiceError;
            // як сервер: лише ті голосові, в розшифровці яких є запит
            return voice.stream().filter(h -> !SearchText.findHits(h.fullText(), query).isEmpty())
                    .map(h -> withQuery(h, query)).collect(Collectors.toList());
        }
        @Override public void open(SearchHit hit) { opened.add(hit); }
    }

    /** Голосове з розшифровкою; фрагмент і підсвітку рахуємо так само, як сервер. */
    static SearchHit voice(String id, String sender, LocalDateTime t, String transcript) {
        return new SearchHit(id, SearchHit.Kind.VOICE, "u-ola", sender, t, transcript, List.of(), 0, transcript);
    }

    static SearchHit withQuery(SearchHit h, String needle) {
        List<int[]> found = SearchText.findHits(h.fullText(), needle);
        SearchText.Snippet sn = SearchText.snippet(h.fullText(), found);
        return new SearchHit(h.messageId(), h.kind(), h.senderId(), h.sender(), h.time(), sn.text(), sn.hits(), found.size(), h.fullText());
    }

    static Message msg(String id, String sender, String content, LocalDateTime t) {
        Message m = new Message(id, "c1", sender, null, content, t, true, null, null, false);
        m.setSenderName(ME.equals(sender) ? null : "Оля");
        return m;
    }

    private FakeHost host;
    private StackPane layer;
    private ChatSearchResults results;

    @BeforeAll
    static void fx() { Fx.start(); }

    @BeforeEach
    void setUp() throws Exception {
        host = new FakeHost();
        Fx.run(() -> {
            layer = new StackPane();
            TextField field = new TextField();
            layer.getChildren().add(field);
            new Scene(layer, 520, 600);
            results = new ChatSearchResults(layer, field, host);
        });
    }

    // ───── допоміжне: що зараз показано ─────

    private List<Node> rows() throws Exception {
        return Fx.call(() -> {
            layer.applyCss();
            layer.layout();
            return new ArrayList<>(layer.lookupAll(".chat-search-row"));
        });
    }

    private String status() throws Exception {
        return Fx.call(() -> ((Label) layer.lookup(".chat-search-status")).getText());
    }

    /** Підсвічені шматки фрагмента в рядку. */
    private static List<String> marks(Node row) {
        TextFlow flow = (TextFlow) row.lookup(".chat-search-row-snippet");
        return flow.getChildren().stream()
                .filter(n -> n instanceof Text t && t.getStyleClass().contains("chat-search-mark"))
                .map(n -> ((Text) n).getText()).collect(Collectors.toList());
    }

    private static String snippetText(Node row) {
        TextFlow flow = (TextFlow) row.lookup(".chat-search-row-snippet");
        return flow.getChildren().stream().map(n -> ((Text) n).getText()).collect(Collectors.joining());
    }

    private void searchAndWait(String q, int expectedRows) throws Exception {
        Fx.run(() -> results.flush(q));
        Fx.waitUntil(expectedRows + " рядків для «" + q + "»", () -> {
            layer.applyCss();
            layer.layout();
            Label st = (Label) layer.lookup(".chat-search-status");
            boolean loading = st.getText().contains("…") && st.getText().toLowerCase().contains("голосов");
            return !loading && layer.lookupAll(".chat-search-row").size() == expectedRows;
        });
    }

    // ───── тести ─────

    @Test
    void findsWordInsideVoiceTranscriptWithHighlightedSnippet() throws Exception {
        host.voice.add(voice("v1", "Оля Коваль", NOW.minusMinutes(5),
                "Ну я тут подумала і думаю що найкраще поїхати на МОРЕ в серпні поки ще тепло"));
        host.voice.add(voice("v2", "Оля Коваль", NOW.minusMinutes(3), "Купи хліба, будь ласка"));

        searchAndWait("море", 1);

        Node row = rows().get(0);
        assertTrue(row.lookup(".chat-search-row-badge").getStyleClass().contains("chat-search-row-badge-voice"), "позначка голосового");
        assertEquals(List.of("МОРЕ"), marks(row), "підсвічене саме знайдене слово");
        assertTrue(snippetText(row).contains("поїхати на МОРЕ в серпні"), snippetText(row));
        assertEquals(List.of("море"), host.voiceQueries, "сервер отримав нормалізований запит");
        assertTrue(Fx.call(() -> results.isShowing()));
    }

    @Test
    void enterOpensSelectedVoiceMessageAndHidesPanel() throws Exception {
        host.voice.add(voice("v1", "Оля", NOW.minusMinutes(5), "поїдемо на море"));
        searchAndWait("море", 1);

        assertTrue(Fx.call(() -> results.openSelected()));

        assertEquals(1, host.opened.size());
        SearchHit hit = host.opened.get(0);
        assertEquals("v1", hit.messageId());
        assertTrue(hit.isVoice());
        assertEquals("поїдемо на море", hit.fullText(), "повна розшифровка — щоб розгорнути її без запиту");
        assertFalse(Fx.call(() -> results.isShowing()));
    }

    @Test
    void clickOnRowOpensThatMessage() throws Exception {
        host.loaded.add(msg("t1", ME, "Я за море", NOW.minusHours(2)));
        host.voice.add(voice("v1", "Оля", NOW.minusMinutes(5), "на море в серпні"));
        searchAndWait("море", 2);

        Node second = rows().get(1);   // від найновішого: v1, потім t1
        Fx.run(() -> Event.fireEvent(second, new MouseEvent(MouseEvent.MOUSE_CLICKED, 1, 1, 1, 1, MouseButton.PRIMARY, 1,
                false, false, false, false, false, false, false, false, false, true, null)));

        assertEquals(List.of("t1"), host.opened.stream().map(SearchHit::messageId).toList());
    }

    @Test
    void textAndVoiceMergedNewestFirstAndMediaUrlsIgnored() throws Exception {
        host.loaded.add(msg("t-old", "u-ola", "Може на море у вересні?", NOW.minusDays(40)));
        host.loaded.add(msg("img", ME, "IMAGE:https://res.cloudinary.com/x/море.jpg|море.jpg|", NOW.minusDays(3)));
        host.loaded.add(msg("voice-msg", "u-ola", "VOICE:https://res.cloudinary.com/x/море.wav|3000|", NOW.minusDays(2)));
        host.loaded.add(msg("t-new", ME, "Я за МОРЕ", NOW.minusHours(3)));
        host.voice.add(voice("v1", "Оля", NOW.minusMinutes(20), "найкраще на море"));

        // Порядок рядків перевіряємо так, як ним користується людина: k разів ↓, потім Enter
        List<String> order = new ArrayList<>();
        for (int k = 0; k < 3; k++) {
            searchAndWait("море", 3);
            final int steps = k;
            Fx.run(() -> { for (int j = 0; j < steps; j++) results.move(1); results.openSelected(); });
            order.add(host.opened.get(host.opened.size() - 1).messageId());
        }
        assertEquals(List.of("v1", "t-new", "t-old"), order, "від найновішого; фото й голосове за URL не знайдено");
        searchAndWait("море", 3);
        assertTrue(status().contains("3"), status());
    }

    @Test
    void arrowsMoveSelectionAndWrapAround() throws Exception {
        host.voice.add(voice("v1", "Оля", NOW.minusMinutes(1), "море раз"));
        host.voice.add(voice("v2", "Оля", NOW.minusMinutes(2), "море два"));
        searchAndWait("море", 2);
        Fx.run(() -> { results.move(1); results.openSelected(); });
        assertEquals("v2", host.opened.get(0).messageId());

        searchAndWait("море", 2);
        Fx.run(() -> { results.move(-1); results.openSelected(); });   // з першого вгору — на останній
        assertEquals("v2", host.opened.get(1).messageId());
    }

    @Test
    void selectionPickedByUserSurvivesLateVoiceResults() throws Exception {
        host.loaded.add(msg("t1", ME, "море текстом", NOW.minusHours(2)));
        host.loaded.add(msg("t2", ME, "ще море текстом", NOW.minusHours(1)));
        host.voice.add(voice("v1", "Оля", NOW.minusMinutes(1), "море голосом"));
        host.slowQuery = "море";
        host.slowMsFor = 400;
        Fx.run(() -> results.flush("море"));
        Fx.waitUntil("локальні рядки", () -> { layer.applyCss(); layer.layout(); return layer.lookupAll(".chat-search-row").size() == 2; });
        Fx.run(() -> results.move(1));         // людина вибрала t1, поки сервер ще шукає
        Fx.waitUntil("дійшли голосові", () -> { layer.applyCss(); layer.layout(); return layer.lookupAll(".chat-search-row").size() == 3; });
        Fx.run(() -> results.openSelected());
        assertEquals("t1", host.opened.get(0).messageId());
    }

    @Test
    void secretChatSearchesOnlyLocally() throws Exception {
        host.secret = true;
        host.loaded.add(msg("t1", "u-ola", "секретне море", NOW.minusMinutes(1)));
        host.voice.add(voice("v1", "Оля", NOW.minusMinutes(2), "море"));
        searchAndWait("море", 1);
        assertTrue(host.voiceQueries.isEmpty(), "сервер не викликається для секретного чату");
        assertEquals(List.of("море"), marks(rows().get(0)));
    }

    @Test
    void oneLetterQueryDoesNotHitServer() throws Exception {
        host.loaded.add(msg("t1", "u-ola", "м", NOW));
        searchAndWait("м", 1);
        assertTrue(host.voiceQueries.isEmpty());
    }

    @Test
    void serverFailureKeepsLocalResultsAndSaysSo() throws Exception {
        host.voiceError = new RuntimeException("offline");
        host.loaded.add(msg("t1", "u-ola", "море", NOW));
        searchAndWait("море", 1);
        assertTrue(status().toLowerCase().contains("недоступн") || status().toLowerCase().contains("unavailable"), status());
    }

    @Test
    void nothingFoundShowsEmptyState() throws Exception {
        searchAndWait("море", 0);
        assertTrue(status().contains("Нічого") || status().contains("Nothing"), status());
        assertFalse(Fx.call(() -> results.openSelected()), "Enter без результатів нічого не відкриває");
        assertTrue(host.opened.isEmpty());
    }

    @Test
    void staleServerAnswerIsIgnored() throws Exception {
        host.voice.add(voice("v-sea", "Оля", NOW.minusMinutes(1), "море"));
        host.voice.add(voice("v-mount", "Оля", NOW.minusMinutes(2), "гори"));
        host.slowQuery = "море";
        host.slowMsFor = 600;
        Fx.run(() -> results.flush("море"));   // повільна відповідь
        searchAndWait("гори", 1);              // людина вже шукає інше
        Thread.sleep(800);                     // стара відповідь прийшла
        List<Node> r = rows();
        assertEquals(1, r.size());
        assertEquals(List.of("гори"), marks(r.get(0)));
        assertTrue(Fx.call(() -> results.isCurrent("гори")));
        assertFalse(Fx.call(() -> results.isCurrent("море")));
    }

    @Test
    void chatSwitchDropsAnswerForPreviousChat() throws Exception {
        host.voice.add(voice("v1", "Оля", NOW, "море"));
        host.slowQuery = "море";
        host.slowMsFor = 400;
        Fx.run(() -> results.flush("море"));
        host.chatId = "c2";                    // відкрили інший чат, поки чекали сервер
        Thread.sleep(700);
        assertTrue(rows().stream().noneMatch(n -> !marks(n).isEmpty()), "відповідь для старого чату не показано");
    }

    @Test
    void hideForgetsResults() throws Exception {
        host.voice.add(voice("v1", "Оля", NOW, "море"));
        searchAndWait("море", 1);
        Fx.run(() -> results.hide());
        assertFalse(Fx.call(() -> results.isShowing()));
        assertFalse(Fx.call(() -> results.isCurrent("море")));
    }

    @Test
    void highlightedSplitsSnippetIntoPlainAndMarkedText() throws Exception {
        Fx.run(() -> {
            TextFlow f = ChatSearchResults.highlighted("…на море і ще море", List.of(new int[]{4, 8}, new int[]{14, 18}));
            List<String> parts = f.getChildren().stream().map(n -> ((Text) n).getText()).toList();
            assertEquals(List.of("…на ", "море", " і ще ", "море"), parts);
            assertEquals(List.of(false, true, false, true),
                    f.getChildren().stream().map(n -> n.getStyleClass().contains("chat-search-mark")).toList());
            // діапазони за межами тексту не ламають побудову
            TextFlow bad = ChatSearchResults.highlighted("море", List.of(new int[]{2, 99}));
            assertEquals("море", bad.getChildren().stream().map(n -> ((Text) n).getText()).collect(Collectors.joining()));
        });
    }

    @Test
    void panelDoesNotStretchHeader() throws Exception {
        // Справжня шапка: поле в острові (HBox), острів у StackPane шапки, висота шапки — за вмістом
        StackPane[] header = new StackPane[1];
        javafx.scene.layout.HBox[] island = new javafx.scene.layout.HBox[1];
        ChatSearchResults[] r = new ChatSearchResults[1];
        Fx.run(() -> {
            TextField field = new TextField();
            island[0] = new javafx.scene.layout.HBox(field);
            island[0].setMinHeight(48);
            island[0].setMaxHeight(48);
            header[0] = new StackPane(island[0]);
            javafx.scene.layout.VBox page = new javafx.scene.layout.VBox(header[0], new StackPane());
            new Scene(page, 520, 600);
            page.applyCss();
            page.layout();
            r[0] = new ChatSearchResults(header[0], field, host);
        });
        double before = Fx.call(() -> header[0].getHeight());
        host.voice.add(voice("v1", "Оля", NOW, "привіт, як справи"));
        host.voice.add(voice("v2", "Оля", NOW.minusMinutes(1), "привіт ще раз"));
        Fx.run(() -> r[0].flush("при"));
        Fx.waitUntil("2 рядки", () -> header[0].lookupAll(".chat-search-row").size() == 2);
        Thread.sleep(400);   // анімація висоти
        Fx.run(() -> { header[0].getParent().applyCss(); header[0].getParent().layout(); });

        assertEquals(before, Fx.call(() -> header[0].getHeight()), 0.5, "шапка не має рости через панель");
        Node panel = Fx.call(() -> header[0].lookup(".chat-search-panel"));
        double islandBottom = Fx.call(() -> island[0].getBoundsInParent().getMaxY());
        assertTrue(Fx.call(() -> panel.getLayoutY()) >= islandBottom, "панель — під островом пошуку");
        assertEquals(Fx.call(() -> panel.prefHeight(panel.getLayoutBounds().getWidth())),
                Fx.call(() -> panel.getLayoutBounds().getHeight()), 1.0, "висота панелі — за вмістом");
        javafx.scene.control.ScrollPane sp = Fx.call(() -> (javafx.scene.control.ScrollPane) header[0].lookup(".chat-search-scroll"));
        assertEquals(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER, Fx.call(sp::getVbarPolicy),
                "два рядки вміщаються — смуги прокрутки немає");
    }
}
