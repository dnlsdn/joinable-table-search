package it.uniroma3.jts.verify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.uniroma3.jts.data.TableReader;
import it.uniroma3.jts.index.ColumnIndexer;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;
import it.uniroma3.jts.search.JoinResult;
import it.uniroma3.jts.search.JoinSearcher;
import it.uniroma3.jts.search.SearchStats;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Step D3: both oracles give the answers computed by hand in data/toy/expected.json (D2), and
 * cases the toy tables do not cover (a query over Lucene's 1,024-clause limit, k = 0, an empty
 * query, values not in the index).
 */
class OraclesTest {

    @TempDir
    static Path dir;

    private static Path toyIndex;
    private static List<ToyCases.Case> cases;

    @BeforeAll
    static void buildToyIndex() throws IOException {
        toyIndex = dir.resolve("toy");
        try (TableReader r = TableReader.open(Path.of("data", "toy"))) {
            ColumnIndexer.build(r, toyIndex, 1.0, 42);
        }
        cases = ToyCases.load();
        assertEquals(18, cases.size());
    }

    /** Every hand-made case, in file order and then in reverse order (no state between calls). */
    private static void allCases(JoinSearcher s) throws IOException {
        List<ToyCases.Case> order = new ArrayList<>(cases);
        for (int round = 0; round < 2; round++) {
            for (ToyCases.Case c : order) {
                assertEquals(c.expected(), s.search(c.values(), c.k(), c.exclude()), c.id());
                SearchStats st = s.lastStats();
                assertEquals(c.values().size(), st.queryValues(), c.id());
                if (c.stats() != null) {
                    // candidates = columns with overlap > 0, as set2count of the slides
                    assertEquals(c.stats().candidates(), st.candidates(), c.id());
                }
            }
            java.util.Collections.reverse(order);
        }
    }

    @Test
    void bruteForceGivesTheHandMadeAnswers() throws IOException {
        BruteForceSearcher s = BruteForceSearcher.load(Path.of("data", "toy"));
        assertEquals(53, s.columns(), "54 toy columns, one (nulls-c#0) with no value at all");
        allCases(s);
        // its counters (used by E1-E3 to check MergeList's) equal the hand-made ones
        int checked = 0;
        for (ToyCases.Case c : cases) {
            if (c.stats() == null) {
                continue;
            }
            s.search(c.values(), c.k(), c.exclude());
            SearchStats st = s.lastStats();
            assertEquals(c.stats(), new ToyCases.Stats(st.queryValues(), st.listsRead(),
                    st.postingsRead(), st.candidates()), c.id());
            checked++;
        }
        assertTrue(checked >= 10, "cases with hand-made counters: " + checked);
    }

    @Test
    void booleanQueryGivesTheHandMadeAnswers() throws IOException {
        try (BooleanQuerySearcher s = BooleanQuerySearcher.open(toyIndex)) {
            allCases(s);
        }
    }

    @Test
    void emptyQueryAndZeroK() throws IOException {
        BruteForceSearcher bf = BruteForceSearcher.load(Path.of("data", "toy"));
        try (BooleanQuerySearcher bq = BooleanQuerySearcher.open(toyIndex)) {
            for (JoinSearcher s : List.of(bf, bq)) {
                assertEquals(List.of(), s.search(Set.of(), 10, null));
                assertEquals(List.of(), s.search(Set.of("roma"), 0, null));
                assertEquals(List.of(), s.search(Set.of("not in any table"), 10, null));
            }
        }
    }

    /**
     * Over Lucene's default limit of 1,024 clauses: a query of 1,500 values of which only two
     * are in the toy tables ("roma", "milano") must give the same answer as the query with only
     * those two.
     */
    @Test
    void moreThan1024Values() throws IOException {
        Set<String> big = new LinkedHashSet<>();
        for (int i = 0; i < 1498; i++) {
            big.add("absent value " + i);
        }
        big.add("roma");
        big.add("milano");
        BruteForceSearcher bf = BruteForceSearcher.load(Path.of("data", "toy"));
        try (BooleanQuerySearcher bq = BooleanQuerySearcher.open(toyIndex)) {
            List<JoinResult> small = bf.search(Set.of("roma", "milano"), 50, null);
            assertTrue(!small.isEmpty());
            assertEquals(small, bf.search(big, 50, null));
            assertEquals(small, bq.search(big, 50, null));
        }
    }

    /**
     * Each toy column used as a query against every other table, for k = 1, 3 and 100: the two
     * oracles must agree on every list (a first, small run of what E2 does on the sample).
     */
    @Test
    void oraclesAgreeOnEveryToyColumn() throws IOException {
        List<Table> tables = new ArrayList<>();
        try (TableReader r = TableReader.open(Path.of("data", "toy"))) {
            r.forEach(tables::add);
        }
        BruteForceSearcher bf = new BruteForceSearcher(tables);
        int compared = 0;
        try (BooleanQuerySearcher bq = BooleanQuerySearcher.open(toyIndex)) {
            for (Table t : tables) {
                for (Column c : t.columns()) {
                    for (int k : new int[] {1, 3, 100}) {
                        assertEquals(bf.search(c.values(), k, t.id()),
                                bq.search(c.values(), k, t.id()), c.key() + " k=" + k);
                        compared++;
                    }
                }
            }
        }
        assertEquals(54 * 3, compared);
    }
}
