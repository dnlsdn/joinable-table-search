package it.uniroma3.jts.index;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.uniroma3.jts.data.TableReader;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.IndexOptions;
import org.apache.lucene.index.LeafReader;
import org.apache.lucene.index.PostingsEnum;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.search.DocIdSetIterator;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.BytesRef;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The column index is checked with Lucene's own API, against answers obtained without the
 * indexer: posting lists written by hand for tables built here, and, on the toy tables and the
 * whole sample, an inverted index computed in plain Java from {@code Column.values()}.
 */
class ColumnIndexerTest {

    @TempDir
    Path dir;

    private static final String LONG_1 = "x".repeat(40_000);
    private static final String LONG_2 = "y".repeat(40_000);

    /** A column whose set X is written by hand (it is what the normalizer gives on the cells). */
    private static Column col(String table, int index, String header, List<String> cells,
                              String... values) {
        return new Column(table, index, header, cells, Set.of(values));
    }

    /**
     * Four tables. t1#2 has only null cells and t4#0 only a value too long for Lucene: both are
     * skipped, so t4 has no indexed column and is not in the table store.
     */
    private static List<Table> handMade() {
        return List.of(
                new Table("t1", "Page_one", 4, 1, 0, List.of(
                        col("t1", 0, "City", List.of("Roma", "Milano", "Roma"), "roma", "milano"),
                        col("t1", 1, "Year", List.of("1990", "2000", ""), "1990", "2000"),
                        col("t1", 2, "Note", List.of("", "-", "n/a")))),
                new Table("t2", "Page_two", 3, 1, -1, List.of(
                        col("t2", 0, "Town", List.of("Roma", "Vienna"), "roma", "vienna"),
                        col("t2", 1, "", List.of("2000", "2000"), "2000"))),
                new Table("t3", "Page_three", 3, 1, 0, List.of(
                        col("t3", 0, "City", List.of("MILANO", ""), "milano"),
                        col("t3", 1, "Text", List.of(LONG_1, "OK"), LONG_1.toLowerCase(), "ok"))),
                new Table("t4", "Page_four", 2, 1, 0, List.of(
                        col("t4", 0, "Text", List.of(LONG_2), LONG_2))));
    }

    /** Every term of {@code value} with the keys of the columns in its posting list. */
    private static Map<String, Set<String>> postings(Path indexDir) throws IOException {
        Map<String, Set<String>> out = new TreeMap<>();
        try (DirectoryReader r = DirectoryReader.open(FSDirectory.open(indexDir))) {
            assertEquals(1, r.leaves().size(), "one segment");
            LeafReader leaf = r.leaves().get(0).reader();
            StoredFields stored = leaf.storedFields();
            Terms terms = leaf.terms(ColumnIndexer.VALUE);
            if (terms == null) {
                return out;
            }
            TermsEnum te = terms.iterator();
            for (BytesRef t = te.next(); t != null; t = te.next()) {
                Set<String> keys = new TreeSet<>();
                PostingsEnum pe = te.postings(null, PostingsEnum.NONE);
                for (int d = pe.nextDoc(); d != DocIdSetIterator.NO_MORE_DOCS; d = pe.nextDoc()) {
                    assertTrue(keys.add(stored.document(d).get(ColumnIndexer.KEY)), "no duplicate");
                }
                assertEquals(te.docFreq(), keys.size(), "docFreq = length of the list");
                out.put(t.utf8ToString(), keys);
            }
        }
        return out;
    }

    @Test
    void postingListsAreTheOnesComputedByHand() throws IOException {
        Path idx = dir.resolve("idx");
        ColumnIndexer.Summary s = ColumnIndexer.build(handMade().iterator(), idx, 1.0, 42);

        Map<String, Set<String>> expected = new TreeMap<>(Map.of(
                "roma", Set.of("t1#0", "t2#0"),
                "milano", Set.of("t1#0", "t3#0"),
                "vienna", Set.of("t2#0"),
                "1990", Set.of("t1#1"),
                "2000", Set.of("t1#1", "t2#1"),
                "ok", Set.of("t3#1")));
        Map<String, Set<String>> actual = postings(idx);
        assertEquals(expected.keySet(), actual.keySet(), "the terms, no more and no less");
        for (String v : expected.keySet()) {
            assertEquals(new TreeSet<>(expected.get(v)), actual.get(v), "posting list of " + v);
        }

        assertEquals(4, s.tablesRead());
        assertEquals(4, s.tablesKept());
        assertEquals(3, s.tablesIndexed());
        assertEquals(6, s.columnsIndexed());
        assertEquals(2, s.columnsSkipped());
        assertEquals(2, s.valuesTooLong());
        assertEquals(6, s.terms());
        assertEquals(9, s.postings());
        assertEquals(2, s.longestList());
        assertEquals("2000", s.mostFrequentValue(), "first term in byte order among those of length 2");
        assertTrue(s.columnIndexBytes() > 0 && s.tableStoreBytes() > 0);
    }

    @Test
    void fieldsAreAsInTheContract() throws IOException {
        Path idx = dir.resolve("idx");
        ColumnIndexer.build(handMade().iterator(), idx, 1.0, 42);
        try (DirectoryReader r = DirectoryReader.open(FSDirectory.open(idx))) {
            assertEquals(6, r.numDocs());
            LeafReader leaf = r.leaves().get(0).reader();
            FieldInfo value = leaf.getFieldInfos().fieldInfo(ColumnIndexer.VALUE);
            assertEquals(IndexOptions.DOCS, value.getIndexOptions(), "no frequencies, no positions");
            assertTrue(value.omitsNorms());
            assertEquals(IndexOptions.DOCS,
                    leaf.getFieldInfos().fieldInfo(ColumnIndexer.TABLE).getIndexOptions());

            StoredFields stored = leaf.storedFields();
            boolean found = false;
            for (int d = 0; d < leaf.maxDoc(); d++) {
                var doc = stored.document(d);
                assertNull(doc.get(ColumnIndexer.VALUE), "value is not stored");
                if (doc.get(ColumnIndexer.KEY).equals("t3#1")) {
                    found = true;
                    assertEquals("t3", doc.get(ColumnIndexer.TABLE));
                    assertEquals(1, doc.getField(ColumnIndexer.COL).numericValue().intValue());
                    // |X| = 2: the size of the set, the value too long included
                    assertEquals(2, doc.getField(ColumnIndexer.SIZE).numericValue().intValue());
                    assertEquals("Page_three", doc.get(ColumnIndexer.PAGE));
                    assertEquals("Text", doc.get(ColumnIndexer.HEADER));
                }
            }
            assertTrue(found);
        }
    }

    @Test
    void tableStoreGivesBackTheIndexedTables() throws IOException {
        Path idx = dir.resolve("idx");
        List<Table> tables = handMade();
        ColumnIndexer.build(tables.iterator(), idx, 1.0, 42);
        try (TableStore store = TableStore.open(idx)) {
            assertEquals(3, store.size());
            for (Table t : tables.subList(0, 3)) {
                assertEquals(t, store.get(t.id()), "table " + t.id());
            }
            assertNull(store.get("t4"), "no indexed column: not stored");
            assertNull(store.get("nope"));
        }
    }

    @Test
    void lengthLimitIsLucenes() {
        // 10922 euro signs = 32766 bytes in UTF-8, the largest term Lucene accepts
        assertTrue(ColumnIndexer.indexable("€".repeat(10_922)));
        assertFalse(ColumnIndexer.indexable("€".repeat(10_923)));
        assertTrue(ColumnIndexer.indexable("a".repeat(32_766)));
        assertFalse(ColumnIndexer.indexable("a".repeat(32_767)));
    }

    @Test
    void fractionsAreNestedAndFollowTheSeed() throws IOException {
        List<Table> tables = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            String id = "t" + i;
            tables.add(new Table(id, "P", 2, 1, 0,
                    List.of(col(id, 0, "", List.of("v" + i), "v" + i))));
        }
        Set<String> previous = Set.of();
        for (double f : new double[] {0.1, 0.25, 0.5, 1.0}) {
            Path idx = dir.resolve("f" + f);
            ColumnIndexer.Summary s = ColumnIndexer.build(tables.iterator(), idx, f, 7);
            // expected: the tables whose draw of new Random(7) is below f, one draw per table
            Random random = new Random(7);
            Set<String> expected = new HashSet<>();
            for (int i = 0; i < 200; i++) {
                if (random.nextDouble() < f) {
                    expected.add("v" + i);
                }
            }
            Set<String> kept = postings(idx).keySet();
            assertEquals(expected, kept, "fraction " + f);
            assertEquals(200, s.tablesRead());
            assertEquals(expected.size(), s.tablesKept());
            assertTrue(kept.containsAll(previous), "nested: " + f);
            previous = kept;
        }
        assertEquals(200, previous.size());
    }

    /**
     * The whole posting lists of an index built from a collection equal an inverted index built
     * in plain Java from Column.values(), and every stored table equals the one of the reader.
     */
    private void checkAgainstPlainJava(Path collection) throws IOException {
        Path idx = dir.resolve("idx");
        ColumnIndexer.Summary s;
        try (TableReader reader = TableReader.open(collection)) {
            s = ColumnIndexer.build(reader, idx, 1.0, 42);
        }
        Map<String, Set<String>> expected = new TreeMap<>();
        List<Table> withColumns = new ArrayList<>();
        long columns = 0;
        try (TableReader reader = TableReader.open(collection);
             TableStore store = TableStore.open(idx)) {
            for (Table t : reader) {
                boolean indexed = false;
                for (Column c : t.columns()) {
                    boolean any = false;
                    for (String v : c.values()) {
                        if (v.getBytes(StandardCharsets.UTF_8).length <= 32_766) {
                            expected.computeIfAbsent(v, x -> new TreeSet<>()).add(c.key());
                            any = true;
                        }
                    }
                    if (any) {
                        columns++;
                        indexed = true;
                    }
                }
                if (indexed) {
                    assertEquals(t, store.get(t.id()), "stored table " + t.id());
                    withColumns.add(t);
                } else {
                    assertNull(store.get(t.id()));
                }
            }
            assertEquals(withColumns.size(), store.size());
        }
        assertEquals(expected, postings(idx));
        assertEquals(columns, s.columnsIndexed());
        assertEquals(expected.size(), s.terms());
        assertEquals(expected.values().stream().mapToLong(Set::size).sum(), s.postings());
    }

    @Test
    void toyTablesMatchPlainJava() throws IOException {
        checkAgainstPlainJava(Path.of("data", "toy"));
    }

    @Test
    void sampleMatchesPlainJava() throws IOException {
        checkAgainstPlainJava(Path.of("data", "sample", "tables-sample.jsonl.gz"));
    }
}
