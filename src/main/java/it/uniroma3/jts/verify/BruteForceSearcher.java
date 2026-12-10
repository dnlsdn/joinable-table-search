package it.uniroma3.jts.verify;

import it.uniroma3.jts.data.TableReader;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;
import it.uniroma3.jts.search.JoinResult;
import it.uniroma3.jts.search.JoinSearcher;
import it.uniroma3.jts.search.SearchStats;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Oracle 1 for the correctness experiments (step D3): the definition of the problem written
 * out, with no index and no cleverness. It keeps every column of a small collection in memory
 * and, for each query, computes |Q ∩ X| for every column X by checking each query value with
 * {@code HashSet.contains}, then sorts all the columns with overlap &gt; 0 by the order of the
 * contract (overlap descending, column key ascending) and keeps the first k.
 *
 * <p>Slow (it looks at every column for every query) but obviously correct, so it can judge
 * MergeList on the toy tables and on the sample. It reads the tables with {@link TableReader},
 * not from the Lucene index, so it shares nothing with MergeList except the normalizer.
 *
 * <p>Like the index (docs/contracts.md section 4), it leaves out values longer than Lucene's
 * term limit (0 in the whole archive) and columns with no value.
 */
public final class BruteForceSearcher implements JoinSearcher {

    /** Lucene's maximum term length in UTF-8 bytes: longer values are not in the index. */
    static final int MAX_TERM_BYTES = 32_766;

    private record Entry(String key, String tableId, Set<String> values) {
    }

    private final List<Entry> columns = new ArrayList<>();
    private SearchStats lastStats;

    /** Keeps in memory the columns of the given tables. */
    public BruteForceSearcher(Iterable<Table> tables) {
        for (Table t : tables) {
            for (Column c : t.columns()) {
                Set<String> x = new HashSet<>();
                for (String v : c.values()) {
                    if (v.getBytes(StandardCharsets.UTF_8).length <= MAX_TERM_BYTES) {
                        x.add(v);
                    }
                }
                if (!x.isEmpty()) {
                    columns.add(new Entry(c.key(), c.tableId(), x));
                }
            }
        }
    }

    /** Reads the tables of {@code path} (archive, sample or toy folder) with {@link TableReader}. */
    public static BruteForceSearcher load(Path path) throws IOException {
        try (TableReader r = TableReader.open(path)) {
            return new BruteForceSearcher(r);
        }
    }

    /** Number of columns kept (columns with at least one value). */
    public int columns() {
        return columns.size();
    }

    @Override
    public List<JoinResult> search(Set<String> query, int k, String excludeTableId) {
        long start = System.nanoTime();
        List<JoinResult> hits = new ArrayList<>();
        Set<String> found = new HashSet<>(); // query values contained in some column
        long pairs = 0;                      // (value, column) pairs with the value in the column
        for (Entry x : columns) {
            int overlap = 0;
            for (String q : query) {
                if (x.values().contains(q)) {
                    overlap++;
                    found.add(q);
                }
            }
            pairs += overlap;
            if (overlap > 0 && !x.tableId().equals(excludeTableId)) {
                hits.add(new JoinResult(x.key(), overlap));
            }
        }
        hits.sort(Comparator.comparingInt(JoinResult::overlap).reversed()
                .thenComparing(JoinResult::columnKey));
        List<JoinResult> top = List.copyOf(hits.subList(0, Math.max(0, Math.min(k, hits.size()))));
        // no posting lists here, but the counters of SearchStats follow from their definition,
        // so they can check MergeList's: the list of value v holds exactly the columns
        // containing v, hence listsRead = query values found in some column, postingsRead =
        // number of (value, column) pairs with the value in the column (columns of the excluded
        // table included: MergeList reads them), candidates = columns with overlap > 0 outside
        // the excluded table (set2count of the slides)
        lastStats = new SearchStats(query.size(), found.size(), pairs, hits.size(),
                System.nanoTime() - start);
        return top;
    }

    @Override
    public SearchStats lastStats() {
        return lastStats;
    }
}
