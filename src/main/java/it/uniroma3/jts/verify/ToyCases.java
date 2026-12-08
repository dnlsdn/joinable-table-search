package it.uniroma3.jts.verify;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import it.uniroma3.jts.search.JoinResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The hand-made test queries of {@code data/toy/expected.json} (step D2), with their expected
 * answers computed by hand (reasoning in {@code data/toy/README.md}).
 *
 * <p>Use: build the searcher on the tables of {@code data/toy} (read with
 * {@code TableReader.open}), then for every case call
 * {@code search(c.values(), c.k(), c.exclude())} and compare the list with {@code c.expected()}
 * with {@code equals}: the order is part of the answer. When {@code c.stats()} is not null, the
 * counters of {@code lastStats()} must match it too (nanos excepted).
 */
public final class ToyCases {

    /** Default location of the file, relative to the repository root. */
    public static final Path EXPECTED = Path.of("data", "toy", "expected.json");

    /**
     * One test query.
     *
     * @param column  the column the query is built from ({@code <table>#<index>}), or null for a
     *                query given as a list of values
     * @param values  the query set Q, already normalized (for a column query, its set X)
     * @param exclude the table to exclude, or null
     * @param stats   expected counters (only for queries with no exclusion), or null
     */
    public record Case(String id, String group, String column, Set<String> values,
                       String exclude, int k, List<JoinResult> expected, Stats stats,
                       String note) {
    }

    /** Expected counters of {@code SearchStats}, without the time. */
    public record Stats(int queryValues, int listsRead, long postingsRead, int candidates) {
    }

    public static List<Case> load() throws IOException {
        return load(EXPECTED);
    }

    public static List<Case> load(Path file) throws IOException {
        JsonNode root = new ObjectMapper().readTree(Files.readString(file));
        List<Case> cases = new ArrayList<>();
        for (JsonNode q : root.get("queries")) {
            Set<String> values = new LinkedHashSet<>();
            q.get("values").forEach(v -> values.add(v.asText()));
            List<JoinResult> expected = new ArrayList<>();
            q.get("expected").forEach(e ->
                    expected.add(new JoinResult(e.get("key").asText(), e.get("overlap").asInt())));
            JsonNode s = q.get("stats");
            Stats stats = s == null ? null : new Stats(s.get("queryValues").asInt(),
                    s.get("listsRead").asInt(), s.get("postingsRead").asLong(),
                    s.get("candidates").asInt());
            cases.add(new Case(q.get("id").asText(), q.get("group").asText(),
                    text(q, "column"), Set.copyOf(values), text(q, "exclude"), q.get("k").asInt(),
                    List.copyOf(expected), stats, q.get("note").asText()));
        }
        return List.copyOf(cases);
    }

    private static String text(JsonNode q, String field) {
        JsonNode n = q.get(field);
        return n == null || n.isNull() ? null : n.asText();
    }

    private ToyCases() {
    }
}
