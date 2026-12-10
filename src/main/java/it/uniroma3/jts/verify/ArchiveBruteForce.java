package it.uniroma3.jts.verify;

import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;
import it.uniroma3.jts.search.JoinResult;
import it.uniroma3.jts.search.SearchStats;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Oracle 3, for E3 (step D4): the brute force of {@link BruteForceSearcher} done in ONE pass
 * over a stream of tables, for many queries at once, so it can run on the whole archive (2.3
 * million columns) without keeping it in memory and without the Lucene index.
 *
 * <p>For every column X read, it counts |Q ∩ X| for every query Q by looking up each value of
 * X in a map value -&gt; queries containing it; then the column is offered to the top-k of each
 * query it touches (a bounded heap ordered as the contract: overlap descending, key
 * ascending). The counters of {@link SearchStats} follow from their definition, as in
 * {@link BruteForceSearcher}: postingsRead = (value, column) pairs with the value of Q in the
 * column, excluded table included; listsRead = values of Q found in some column; candidates =
 * columns with overlap &gt; 0 outside the excluded table.
 *
 * <p>Same rules as the index: values longer than Lucene's term limit are left out (0 in the
 * archive).
 */
public final class ArchiveBruteForce {

    /** Worst result first: overlap ascending, then key descending. */
    private static final Comparator<JoinResult> WORST_FIRST =
            Comparator.comparingInt(JoinResult::overlap)
                    .thenComparing(JoinResult::columnKey, Comparator.reverseOrder());

    /** Contract order: overlap descending, key ascending. */
    private static final Comparator<JoinResult> CONTRACT =
            Comparator.comparingInt(JoinResult::overlap).reversed()
                    .thenComparing(JoinResult::columnKey);

    /** Answers in the order of {@code queries}, each with its top {@code kMax}. */
    public static List<Agreement.Answer> run(Iterator<Table> tables,
                                             List<Agreement.Query> queries, int kMax) {
        int n = queries.size();
        Map<String, List<Integer>> lists = new HashMap<>();
        for (int q = 0; q < n; q++) {
            for (String v : queries.get(q).values()) {
                lists.computeIfAbsent(v, x -> new ArrayList<>()).add(q);
            }
        }
        Map<String, int[]> byValue = new HashMap<>();
        lists.forEach((v, qs) -> byValue.put(v, qs.stream().mapToInt(Integer::intValue).toArray()));

        int[] count = new int[n];
        int[] touched = new int[n];
        long[] postings = new long[n];
        int[] candidates = new int[n];
        List<PriorityQueue<JoinResult>> heaps = new ArrayList<>(n);
        for (int q = 0; q < n; q++) {
            heaps.add(new PriorityQueue<>(WORST_FIRST));
        }
        Set<String> found = new HashSet<>();
        long start = System.nanoTime();

        while (tables.hasNext()) {
            Table t = tables.next();
            for (Column c : t.columns()) {
                int m = 0;
                for (String v : c.values()) {
                    int[] qs = byValue.get(v);
                    if (qs == null || !indexable(v)) {
                        continue;
                    }
                    found.add(v);
                    for (int q : qs) {
                        if (count[q]++ == 0) {
                            touched[m++] = q;
                        }
                    }
                }
                for (int i = 0; i < m; i++) {
                    int q = touched[i];
                    int overlap = count[q];
                    count[q] = 0;
                    postings[q] += overlap;
                    if (t.id().equals(queries.get(q).exclude())) {
                        continue;
                    }
                    candidates[q]++;
                    offer(heaps.get(q), new JoinResult(c.key(), overlap), kMax);
                }
            }
        }
        long nanos = System.nanoTime() - start;

        List<Agreement.Answer> answers = new ArrayList<>(n);
        for (int q = 0; q < n; q++) {
            Set<String> values = queries.get(q).values();
            int lists2 = 0;
            for (String v : values) {
                if (found.contains(v)) {
                    lists2++;
                }
            }
            List<JoinResult> top = new ArrayList<>(heaps.get(q));
            top.sort(CONTRACT);
            // time of the whole pass, shared by all the queries: not a per-query latency
            answers.add(new Agreement.Answer(List.copyOf(top),
                    new SearchStats(values.size(), lists2, postings[q], candidates[q], nanos)));
        }
        return answers;
    }

    private static void offer(PriorityQueue<JoinResult> heap, JoinResult r, int k) {
        if (k <= 0) {
            return;
        }
        if (heap.size() < k) {
            heap.add(r);
        } else if (WORST_FIRST.compare(r, heap.peek()) > 0) {
            heap.poll();
            heap.add(r);
        }
    }

    private static boolean indexable(String v) {
        return v.getBytes(StandardCharsets.UTF_8).length <= BruteForceSearcher.MAX_TERM_BYTES;
    }

    private ArchiveBruteForce() {
    }
}
