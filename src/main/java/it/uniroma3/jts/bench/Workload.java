package it.uniroma3.jts.bench;

import it.uniroma3.jts.index.ColumnIndexer;
import it.uniroma3.jts.index.TableStore;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;
import it.uniroma3.jts.verify.CorrectnessExperiments;

import org.apache.lucene.document.Document;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.store.FSDirectory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * The query workload of the efficiency experiments: real columns of an index, stratified by the
 * number of query values |Q|, each used as a query with its own table excluded (the way the
 * demo and {@code jts query --column} use the system).
 */
public final class Workload {

    /** Strata of |Q|: 1-5, 6-20, 21-100, more than 100 (docs/briefs/daniel.md, D5). */
    static final int[] LOWER = {1, 6, 21, 101};
    static final String[] LABEL = {"1-5", "6-20", "21-100", ">100"};

    /** One query: a column of the index, its values, its table (excluded), where it comes from. */
    public record Query(String key, String tableId, Set<String> values, int stratum, String page,
                        String header) {
    }

    /** The stratum (0-3) of a query with {@code size} values. */
    static int stratum(int size) {
        if (size < 1) {
            throw new IllegalArgumentException("empty query");
        }
        int s = 0;
        while (s + 1 < LOWER.length && size >= LOWER[s + 1]) {
            s++;
        }
        return s;
    }

    /**
     * Draws {@code perStratum} query columns per stratum from the index in {@code indexDir}.
     * Every document's stored {@code size} (|X| of the column) decides its stratum; the doc ids
     * of each stratum, in increasing order, are shuffled with {@code Random(seed + stratum)} and
     * the first {@code perStratum} are taken. The values of each query are read from the table
     * store (the stored table, i.e. what {@code TableReader} produced when the index was built),
     * keeping those that can be Lucene terms; the stratum is checked again on them.
     */
    public static List<Query> draw(Path indexDir, int perStratum, long seed) throws IOException {
        List<List<Integer>> docs = new ArrayList<>();
        for (int s = 0; s < LOWER.length; s++) {
            docs.add(new ArrayList<>());
        }
        List<Query> out = new ArrayList<>();
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(indexDir));
             TableStore store = TableStore.open(indexDir)) {
            StoredFields stored = reader.storedFields();
            Set<String> sizeField = Set.of(ColumnIndexer.SIZE);
            for (int d = 0; d < reader.maxDoc(); d++) {
                int size = stored.document(d, sizeField).getField(ColumnIndexer.SIZE)
                        .numericValue().intValue();
                docs.get(stratum(size)).add(d);
            }
            Set<String> keyFields = Set.of(ColumnIndexer.KEY, ColumnIndexer.TABLE, ColumnIndexer.COL);
            for (int s = 0; s < LOWER.length; s++) {
                List<Integer> ds = docs.get(s);
                Collections.shuffle(ds, new Random(seed + s));
                for (int d : ds.subList(0, Math.min(perStratum, ds.size()))) {
                    Document doc = stored.document(d, keyFields);
                    String tableId = doc.get(ColumnIndexer.TABLE);
                    int col = doc.getField(ColumnIndexer.COL).numericValue().intValue();
                    Table t = store.get(tableId);
                    Column c = column(t, col);
                    Set<String> q = CorrectnessExperiments.indexable(c.values());
                    if (!c.key().equals(doc.get(ColumnIndexer.KEY)) || stratum(q.size()) != s) {
                        throw new IllegalStateException("stored column differs from the index: "
                                + doc.get(ColumnIndexer.KEY));
                    }
                    out.add(new Query(c.key(), tableId, Set.copyOf(q), s, t.page(), c.header()));
                }
            }
        }
        return out;
    }

    private static Column column(Table t, int index) {
        if (t == null) {
            throw new IllegalStateException("table missing from the table store");
        }
        for (Column c : t.columns()) {
            if (c.index() == index) {
                return c;
            }
        }
        throw new IllegalStateException("column " + index + " missing in " + t.id());
    }

    private Workload() {
    }
}
