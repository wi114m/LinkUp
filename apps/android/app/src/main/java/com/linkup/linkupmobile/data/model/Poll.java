package com.linkup.linkupmobile.data.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Опитування. Саме питання — звичайне повідомлення: POLL:{"q":"…","o":["…","…"],"m":true,"a":true}
 * (m — кілька відповідей, a — анонімне). Голоси живуть окремо, у функції "polls" за id повідомлення.
 */
public final class Poll {

    public static final String PREFIX = "POLL:";
    public static final int MIN_OPTIONS = 2, MAX_OPTIONS = 10, MAX_QUESTION = 255, MAX_OPTION = 100;

    public final String question;
    public final List<String> options;
    public final boolean multi, anonymous;

    public Poll(String question, List<String> options, boolean multi, boolean anonymous) {
        this.question = question;
        this.options = Collections.unmodifiableList(new ArrayList<>(options));
        this.multi = multi;
        this.anonymous = anonymous;
    }

    /** null — це не опитування або рядок зламано. */
    public static Poll parse(String raw) {
        if (raw == null || !raw.startsWith(PREFIX)) return null;
        try {
            JsonObject o = JsonParser.parseString(raw.substring(PREFIX.length())).getAsJsonObject();
            String q = o.get("q").getAsString().trim();
            List<String> opts = new ArrayList<>();
            for (JsonElement e : o.getAsJsonArray("o")) opts.add(e.getAsString());
            if (q.isEmpty() || opts.size() < MIN_OPTIONS || opts.size() > MAX_OPTIONS) return null;
            return new Poll(q, opts, flag(o, "m"), flag(o, "a"));
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean flag(JsonObject o, String k) { return o.has(k) && o.get(k).getAsBoolean(); }

    public String encode() {
        JsonObject o = new JsonObject();
        o.addProperty("q", question);
        JsonArray a = new JsonArray();
        for (String s : options) a.add(s);
        o.add("o", a);
        if (multi) o.addProperty("m", true);
        if (anonymous) o.addProperty("a", true);
        return PREFIX + o;
    }

    /** Введене у формі → варіанти: без порожніх і повторів. */
    public static List<String> cleanOptions(List<String> raw) {
        List<String> out = new ArrayList<>();
        for (String s : raw) {
            String t = s == null ? "" : s.trim().replaceAll("\\s+", " ");
            if (!t.isEmpty() && !out.contains(t) && out.size() < MAX_OPTIONS) out.add(t);
        }
        return out;
    }

    /** Підсумок голосування для одного опитування. */
    public static final class Result {
        public final int[] counts;
        /** Скільки людей проголосувало (у «кількох відповідях» голосів буває більше). */
        public final int voters;
        public final Set<Integer> mine;
        public final boolean closed;
        /** Хто за що (лише в неанонімних): імена за варіантами. */
        public final List<List<String>> who;

        public Result(int[] counts, int voters, Set<Integer> mine, boolean closed, List<List<String>> who) {
            this.counts = counts;
            this.voters = voters;
            this.mine = Collections.unmodifiableSet(new TreeSet<>(mine));
            this.closed = closed;
            this.who = who;
        }

        public static Result empty(int options) {
            return new Result(new int[options], 0, Collections.emptySet(), false, null);
        }

        public static Result parse(JsonObject o, int options) {
            int[] c = new int[options];
            JsonArray a = o.has("counts") && o.get("counts").isJsonArray() ? o.getAsJsonArray("counts") : new JsonArray();
            for (int i = 0; i < options && i < a.size(); i++) c[i] = Math.max(0, a.get(i).getAsInt());
            Set<Integer> mine = new TreeSet<>();
            if (o.has("mine") && o.get("mine").isJsonArray())
                for (JsonElement e : o.getAsJsonArray("mine")) if (e.getAsInt() >= 0 && e.getAsInt() < options) mine.add(e.getAsInt());
            List<List<String>> who = null;
            if (o.has("who") && o.get("who").isJsonArray()) {
                who = new ArrayList<>();
                for (JsonElement e : o.getAsJsonArray("who")) {
                    List<String> names = new ArrayList<>();
                    if (e.isJsonArray()) for (JsonElement n : e.getAsJsonArray()) if (!n.isJsonNull()) names.add(n.getAsString());
                    who.add(names);
                }
            }
            return new Result(c, o.has("voters") ? Math.max(0, o.get("voters").getAsInt()) : 0, mine, flag(o, "closed"), who);
        }

        public boolean voted() { return !mine.isEmpty(); }

        /** Мій новий вибір (порожній — голос знято) — одразу на екран, до відповіді сервера. */
        public Result withMine(Set<Integer> pick) {
            int[] c = counts.clone();
            for (int i : mine) c[i] = Math.max(0, c[i] - 1);
            for (int i : pick) if (i >= 0 && i < c.length) c[i]++;
            int v = voters + (pick.isEmpty() ? 0 : 1) - (mine.isEmpty() ? 0 : 1);
            return new Result(c, Math.max(0, v), pick, closed, who);
        }

        public Result asClosed() { return new Result(counts, voters, mine, true, who); }

        public String signature() { return Arrays.toString(counts) + voters + mine + closed + who; }

        /**
         * Відсотки за варіантами. Одна відповідь — у сумі рівно 100 (найбільші залишки),
         * кілька — частка людей, що обрали варіант.
         */
        public int[] percents(boolean multi) {
            int n = counts.length, sum = 0;
            int[] out = new int[n];
            if (multi) {
                for (int i = 0; i < n; i++) out[i] = voters > 0 ? Math.min(100, Math.round(counts[i] * 100f / voters)) : 0;
                return out;
            }
            for (int c : counts) sum += c;
            if (sum == 0) return out;
            int left = 100;
            int[] rest = new int[n];
            for (int i = 0; i < n; i++) {
                out[i] = counts[i] * 100 / sum;
                rest[i] = counts[i] * 100 % sum;
                left -= out[i];
            }
            while (left-- > 0) {
                int best = 0;
                for (int i = 1; i < n; i++) if (rest[i] > rest[best]) best = i;
                out[best]++;
                rest[best] = -1;
            }
            return out;
        }
    }
}
