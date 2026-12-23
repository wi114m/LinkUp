package edu.linkup.utils;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Створення опитування і підрахунок голосів (розбір самого повідомлення — у {@link ServiceContent#poll}). */
public final class Poll {

    private Poll() { }

    public static final int MAX_QUESTION = 255, MAX_OPTION = 100, MIN_OPTIONS = 2, MAX_OPTIONS = 10;

    /** Варіанти без порожніх і повторів, зайві пробіли прибрано. */
    public static List<String> cleanOptions(Collection<String> raw) {
        List<String> out = new ArrayList<>();
        for (String s : raw) {
            String t = s == null ? "" : s.replaceAll("\\s+", " ").trim();
            if (t.length() > MAX_OPTION) t = t.substring(0, MAX_OPTION).trim();
            final String x = t;
            if (!t.isEmpty() && out.size() < MAX_OPTIONS && out.stream().noneMatch(x::equalsIgnoreCase)) out.add(t);
        }
        return out;
    }

    /** Повідомлення «POLL:{…}» або null, якщо бракує питання чи варіантів. */
    public static String encode(String question, Collection<String> options, boolean multi, boolean anonymous) {
        String q = question == null ? "" : question.replaceAll("\\s+", " ").trim();
        if (q.length() > MAX_QUESTION) q = q.substring(0, MAX_QUESTION).trim();
        List<String> o = cleanOptions(options);
        if (q.isEmpty() || o.size() < MIN_OPTIONS) return null;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("q", q);
        m.put("o", o);
        if (multi) m.put("m", true);
        if (anonymous) m.put("a", true);
        try { return "POLL:" + new ObjectMapper().writeValueAsString(m); }
        catch (Exception e) { return null; }
    }

    /**
     * Голоси.
     * @param voters скільки людей проголосувало (за кількох відповідей голосів буває більше)
     * @param who    хто за що, за варіантами; null в анонімних
     */
    public record Result(List<Integer> counts, int voters, Set<Integer> mine, boolean closed, List<List<String>> who) {

        public static Result empty(int options) {
            return new Result(java.util.Collections.nCopies(options, 0), 0, Set.of(), false, null);
        }

        public static Result parse(Map<?, ?> o, int options) {
            Integer[] c = new Integer[options];
            Arrays.fill(c, 0);
            if (o.get("counts") instanceof List<?> a)
                for (int i = 0; i < options && i < a.size(); i++) if (a.get(i) instanceof Number n) c[i] = Math.max(0, n.intValue());
            Set<Integer> mine = new TreeSet<>();
            if (o.get("mine") instanceof List<?> a)
                for (Object x : a) if (x instanceof Number n && n.intValue() >= 0 && n.intValue() < options) mine.add(n.intValue());
            List<List<String>> who = null;
            if (o.get("who") instanceof List<?> a) {
                who = new ArrayList<>();
                for (Object x : a) {
                    List<String> names = new ArrayList<>();
                    if (x instanceof List<?> l) for (Object n : l) if (n != null) names.add(String.valueOf(n));
                    who.add(names);
                }
            }
            int voters = o.get("voters") instanceof Number n ? Math.max(0, n.intValue()) : 0;
            return new Result(List.of(c), voters, mine, Boolean.TRUE.equals(o.get("closed")), who);
        }

        public boolean voted() { return !mine.isEmpty(); }

        /** Мій новий вибір (порожній — голос знято) одразу на екран, до відповіді сервера. */
        public Result withMine(Set<Integer> pick) {
            List<Integer> c = new ArrayList<>(counts);
            for (int i : mine) c.set(i, Math.max(0, c.get(i) - 1));
            for (int i : pick) if (i >= 0 && i < c.size()) c.set(i, c.get(i) + 1);
            int v = voters + (pick.isEmpty() ? 0 : 1) - (mine.isEmpty() ? 0 : 1);
            return new Result(List.copyOf(c), Math.max(0, v), new TreeSet<>(pick), closed, who);
        }

        public Result asClosed() { return new Result(counts, voters, mine, true, who); }

        /**
         * Відсотки за варіантами. Одна відповідь — у сумі рівно 100 (найбільші залишки),
         * кілька — частка людей, що обрали варіант.
         */
        public int[] percents(boolean multi) {
            int n = counts.size();
            int[] out = new int[n];
            if (multi) {
                for (int i = 0; i < n; i++) out[i] = voters > 0 ? Math.min(100, Math.round(counts.get(i) * 100f / voters)) : 0;
                return out;
            }
            int sum = counts.stream().mapToInt(Integer::intValue).sum();
            if (sum == 0) return out;
            int left = 100;
            int[] rest = new int[n];
            for (int i = 0; i < n; i++) {
                out[i] = counts.get(i) * 100 / sum;
                rest[i] = counts.get(i) * 100 % sum;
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
