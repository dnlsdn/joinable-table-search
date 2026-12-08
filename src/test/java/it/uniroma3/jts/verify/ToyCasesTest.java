package it.uniroma3.jts.verify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.uniroma3.jts.data.TableReader;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;
import it.uniroma3.jts.search.JoinResult;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The hand-made tables of data/toy and their expected answers (step D2). These tests do not
 * search: they check that the Java reader and normalizer see the tables exactly as they were
 * read by hand in data/toy/README.md, and that every expected answer obeys the contract
 * (overlap > 0, at most k, overlap descending, ties by key ascending). The answers themselves
 * are checked against a brute-force Python recomputation in data/toy/verify_expected.py, and
 * are used by the oracles (D3), MergeList (G2) and experiment E1.
 */
class ToyCasesTest {

    private static final Map<String, Column> COLUMNS = new HashMap<>();
    private static final Map<String, Table> TABLES = new HashMap<>();
    private static List<ToyCases.Case> cases;

    @BeforeAll
    static void load() throws IOException {
        try (TableReader r = TableReader.open(Path.of("data", "toy"))) {
            for (Table t : r) {
                TABLES.put(t.id(), t);
                t.columns().forEach(c -> COLUMNS.put(c.key(), c));
            }
        }
        cases = ToyCases.load();
    }

    @Test
    void collectionSize() {
        assertEquals(35, TABLES.size());
        assertEquals(54, COLUMNS.size());
        assertEquals(18, cases.size());
    }

    @Test
    void columnQueriesHaveTheValuesReadByHand() {
        for (ToyCases.Case c : cases) {
            if (c.column() != null) {
                Column col = COLUMNS.get(c.column());
                assertEquals(c.values(), col.values(), c.id());
                assertEquals(col.tableId(), c.exclude(), c.id());
            }
        }
    }

    @Test
    void normalizationCasesOfTheReadme() {
        // full-width letters, soft hyphen and no-break space disappear (norm-c)
        assertEquals(Set.of("apple", "pear", "plum"), COLUMNS.get("norm-c#0").values());
        // five cells, three distinct values (norm-b)
        assertEquals(5, COLUMNS.get("norm-b#0").cells().size());
        assertEquals(Set.of("apple", "pear", "black cherry"), COLUMNS.get("norm-b#0").values());
        // the header is not a value (norm-d)
        assertEquals(Set.of("apples", "pineapple", "plum"), COLUMNS.get("norm-d#0").values());
        // only placeholders and empty cells: no value at all (nulls-c)
        assertTrue(COLUMNS.get("nulls-c#0").values().isEmpty());
        assertEquals(Set.of("norway"), COLUMNS.get("nulls-a#1").values());
        // numbers are left as they are (num-b)
        assertEquals(Set.of("1990", "1991.0", "1,992"), COLUMNS.get("num-b#0").values());
    }

    @Test
    void expectedAnswersObeyTheContract() {
        for (ToyCases.Case c : cases) {
            List<JoinResult> e = c.expected();
            assertTrue(e.size() <= c.k(), c.id());
            for (int i = 0; i < e.size(); i++) {
                JoinResult r = e.get(i);
                assertTrue(r.overlap() > 0, c.id());
                assertTrue(COLUMNS.containsKey(r.columnKey()), c.id() + " " + r.columnKey());
                if (c.exclude() != null) {
                    assertTrue(!r.columnKey().startsWith(c.exclude() + "#"), c.id());
                }
                if (i > 0) {
                    JoinResult p = e.get(i - 1);
                    assertTrue(p.overlap() > r.overlap() || (p.overlap() == r.overlap()
                            && p.columnKey().compareTo(r.columnKey()) < 0), c.id());
                }
            }
            if (c.stats() != null) {
                assertEquals(null, c.exclude(), c.id());
                assertEquals(c.values().size(), c.stats().queryValues(), c.id());
            }
        }
    }
}
