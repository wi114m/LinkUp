package edu.linkup.call;

import edu.linkup.utils.EdgeFunctionClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Виклики Edge Function `calls` (сигналізація дзвінків). Усі методи блокуючі — лише не з потоку JavaFX. */
final class CallApi {

    private static final String FN = "calls";

    private CallApi() {}

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> iceServers() {
        try {
            Object list = EdgeFunctionClient.action(FN, "ice").get("iceServers");
            if (list instanceof List<?> l) {
                List<Map<String, Object>> out = new ArrayList<>();
                for (Object o : l) if (o instanceof Map<?, ?> m) out.add((Map<String, Object>) m);
                if (!out.isEmpty()) return out;
            }
        } catch (Exception e) {
            System.err.println("[calls:ice] " + e.getMessage());
        }
        return List.of(Map.of("urls", List.of("stun:stun.cloudflare.com:3478", "stun:stun.l.google.com:19302")));
    }

    static Map<String, Object> start(String chatId, boolean video, String offer) throws Exception {
        return EdgeFunctionClient.action(FN, "start", "chatId", chatId, "kind", video ? "video" : "audio", "offer", offer);
    }

    static Map<String, Object> get(String callId) throws Exception {
        return EdgeFunctionClient.action(FN, "get", "callId", callId);
    }

    static Map<String, Object> answer(String callId, String sdp) throws Exception {
        return EdgeFunctionClient.action(FN, "answer", "callId", callId, "answer", sdp);
    }

    static Map<String, Object> poll(String callId) throws Exception {
        return EdgeFunctionClient.action(FN, "poll", "callId", callId);
    }

    static String end(String callId, String reason) {
        try {
            Object s = EdgeFunctionClient.action(FN, "end", "callId", callId, "reason", reason).get("status");
            return s != null ? String.valueOf(s) : null;
        } catch (Exception e) {
            System.err.println("[calls:end] " + e.getMessage());
            return null;
        }
    }

    static String str(Map<String, Object> m, String key) {
        Object v = m == null ? null : m.get(key);
        return v == null ? null : String.valueOf(v);
    }
}
