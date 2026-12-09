package it.uniroma3.jts.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.uniroma3.jts.data.TableReader;
import it.uniroma3.jts.index.ColumnIndexer;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;
import it.uniroma3.jts.verify.ToyCases;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.store.FSDirectory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * MergeList against answers that do not come from it: the slide example rebuilt here from the
 * posting lists of the slide, the hand-made answers of D2 ({@code data/toy/expected.json}), and,
 * on the sample, a brute force written here (overlap of Q with every column, then sort).
 */
class MergeListSearcherTest {

    @TempDir
    Path dir;

    // ---------------------------------------------------------------- slide example

    /** Posting lists of slides 19-23: value -> sets. Vienna is in no set. */
    private static final Map<String, List<Integer>> SLIDE = Map.of(
            "Roma", List.of(1, 2, 4, 11, 31, 45, 73, 74),
            "La Spezia", List.of(1, 22, 34, 35, 36, 73, 83, 92),
            "Milano", List.of(1, 5, 6, 9, 11, 40, 45, 73));

    private Path slideIndex() throws IOException {
        Map<Integer, List<String>> cells = new TreeMap<>();
        SLIDE.forEach((v, sets) -> sets.forEach(s ->
                cells.computeIfAbsent(s, x -> new ArrayList<>()).add(v)));
        List<Table> tables = new ArrayList<>();
        cells.forEach((s, vs) -> {
            String id = "X" + s;
            Set<String> values = new LinkedHashSet<>();
            vs.forEach(v -> values.add(v.toLowerCase()));
            values.add("other" + s); // every set has other values too
            tables.add(new Table(id, "Slide", vs.size() + 1, 1, 0,
                    List.of(new Column(id, 0, id, vs, values))));
        });
        Path idx = dir.resolve("slide");
        ColumnIndexer.build(tables.iterator(), idx, 1.0, 42);
        return idx;
    }

    @Test
    void slideExample() throws IOException {
        Set<String> q = Set.of("roma", "la spezia", "milano", "vienna");
        try (MergeListSearcher s = MergeListSearcher.open(slideIndex())) {
            assertEquals(List.of(new JoinResult("X1#0", 3), new JoinResult("X73#0", 3)),
                    s.search(q, 2, null));
            SearchStats st = s.lastStats();
            assertEquals(4, st.queryValues());
            assertEquals(3, st.listsRead(), "vienna is not in the dictionary");
            assertEquals(24, st.postingsRead(), "three whole lists of 8");
            assertEquals(18, st.candidates());

            // the omega of the slide: two sets with count 3, then X11 and X45 with count 2
            assertEquals(List.of(new JoinResult("X1#0", 3), new JoinResult("X73#0", 3),
                    new JoinResult("X11#0", 2), new JoinResult("X45#0", 2)), s.search(q, 4, null));
            // k = 3 cuts the tie at 2: the smaller key wins
            assertEquals(new JoinResult("X11#0", 2), s.search(q, 3, null).get(2));
            assertEquals(18, s.search(q, 100, null).size(), "k larger than the candidates");
            assertEquals(List.of(), s.search(q, 0, null));
            assertEquals(List.of(), s.search(Set.of("vienna"), 5, null));
            assertEquals(0, s.lastStats().postingsRead());
            // the columns of X73 are read but not counted
            assertEquals(List.of(new JoinResult("X1#0", 3), new JoinResult("X11#0", 2)),
                    s.search(q, 2, "X73"));
            assertEquals(24, s.lastStats().postingsRead());
            assertEquals(17, s.lastStats().candidates());
        }
    }

    // ---------------------------------------------------------------- hand-made cases (D2)

    @Test
    void handMadeCasesTwiceInBothOrders() throws IOException {
        Path idx = dir.resolve("toy");
        try (TableReader r = TableReader.open(Path.of("data", "toy"))) {
            ColumnIndexer.build(r, idx, 1.0, 42);
        }
        List<ToyCases.Case> cases = new ArrayList<>(ToyCases.load());
        assertEquals(18, cases.size());
        try (MergeListSearcher s = MergeListSearcher.open(idx)) {
            // forward, then backward: a count left over from a previous query would show
            for (int round = 0; round < 2; round++) {
                for (ToyCases.Case c : cases) {
                    assertEquals(c.expected(), s.search(c.values(), c.k(), c.exclude()), c.id());
                    if (c.stats() != null) {
                        SearchStats st = s.lastStats();
                        assertEquals(c.stats(), new ToyCases.Stats(st.queryValues(),
                                st.listsRead(), st.postingsRead(), st.candidates()), c.id());
                    }
                }
                Collections.reverse(cases);
            }
        }
    }

    // ---------------------------------------------------------------- sample, brute force

    /** Overlap of q with every column, columns of the excluded table skipped, then sorted. */
    private static List<JoinResult> bruteForce(List<Column> all, Set<String> q, int k,
                                               String exclude) {
        List<JoinResult> r = new ArrayList<>();
        for (Column c : all) {
            if (c.tableId().equals(exclude)) {
                continue;
            }
            int overlap = 0;
            for (String v : q) {
                if (c.values().contains(v)) {
                    overlap++;
                }
            }
            if (overlap > 0) {
                r.add(new JoinResult(c.key(), overlap));
            }
        }
        r.sort(Comparator.comparingInt(JoinResult::overlap).reversed()
                .thenComparing(JoinResult::columnKey));
        return r.subList(0, Math.min(k, r.size()));
    }

    @Test
    void sampleAgreesWithBruteForce() throws IOException {
        Path sample = Path.of("data", "sample", "tables-sample.jsonl.gz");
        Path idx = dir.resolve("sample");
        List<Column> all = new ArrayList<>();
        try (TableReader r = TableReader.open(sample)) {
            for (Table t : r) {
                all.addAll(t.columns());
            }
        }
        try (TableReader r = TableReader.open(sample)) {
            ColumnIndexer.build(r, idx, 1.0, 42);
        }
        List<Column> withValues = all.stream().filter(c -> !c.values().isEmpty()).toList();
        Random random = new Random(42);
        int[] ks = {1, 5, 10, 50};
        int compared = 0;
        try (MergeListSearcher s = MergeListSearcher.open(idx)) {
            // 1. query = a column of the collection, its own table excluded
            for (int i = 0; i < 400; i++) {
                Column c = withValues.get(random.nextInt(withValues.size()));
                int k = ks[i % ks.length];
                assertEquals(bruteForce(all, c.values(), k, c.tableId()),
                        s.search(c.values(), k, c.tableId()), c.key() + " k=" + k);
                compared++;
            }
            // 2. query = values drawn from several columns, plus values in no column
            for (int i = 0; i < 200; i++) {
                Set<String> q = new LinkedHashSet<>();
                for (int j = 0; j < 1 + random.nextInt(4); j++) {
                    List<String> vs = new ArrayList<>(
                            withValues.get(random.nextInt(withValues.size())).values());
                    for (int h = 0; h < 1 + random.nextInt(5); h++) {
                        q.add(vs.get(random.nextInt(vs.size())));
                    }
                }
                q.add("not a value " + i);
                int k = ks[i % ks.length];
                List<JoinResult> got = s.search(q, k, null);
                assertEquals(bruteForce(all, q, k, null), got, "random query " + i);
                assertTrue(s.lastStats().listsRead() < q.size());
                compared++;
            }
        }
        assertEquals(600, compared);
    }

    @Test
    void keysAreTheStoredOnes() throws IOException {
        Path idx = dir.resolve("toy");
        try (TableReader r = TableReader.open(Path.of("data", "toy"))) {
            ColumnIndexer.build(r, idx, 1.0, 42);
        }
        try (MergeListSearcher s = MergeListSearcher.open(idx);
             DirectoryReader r = DirectoryReader.open(FSDirectory.open(idx))) {
            StoredFields stored = r.storedFields();
            for (int d = 0; d < r.maxDoc(); d++) {
                assertEquals(stored.document(d).get(ColumnIndexer.KEY), s.key(d));
            }
        }
    }
}
