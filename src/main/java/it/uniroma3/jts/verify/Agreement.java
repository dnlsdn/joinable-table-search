package it.uniroma3.jts.verify;

import it.uniroma3.jts.search.JoinResult;
import it.uniroma3.jts.search.JoinSearcher;
import it.uniroma3.jts.search.SearchStats;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The comparison used by the correctness experiments E1-E3 (step D4): a searcher under test
 * against reference answers computed by an oracle.
 *
 * <p>The reference is computed once per query with the largest k; the answer for a smaller k is
 * its first k results. This holds for any correct searcher because the order of the contract
 * (overlap descending, column key ascending) is a total order: the top k is always the first k
 * of the full ranking. The searcher under test is instead called once for every k, because its
 * top-k selection depends on k (MergeList's threshold on the k-th count).
 */
public final class Agreement {

    /** One query: the set Q (normalized values) and the table to exclude (or null). */
    public record Query(String id, Set<String> values, String exclude) {
    }

    /** The answer of the oracle for one query: its top kMax and its counters. */
    public record Answer(List<JoinResult> top, SearchStats stats) {

        List<JoinResult> top(int k) {
            return top.subList(0, Math.min(k, top.size()));
        }
    }

    /** Which counters of {@link SearchStats} the searcher under test must match. */
    public enum Counters {
        /** queryValues, listsRead, postingsRead and candidates (MergeList). */
        ALL,
        /** queryValues and candidates only (BooleanQuery does not see the posting lists). */
        CANDIDATES,
        /** none. */
        NONE
    }

    /** One disagreement, as text for the report. */
    public record Mismatch(String queryId, int k, String what, String expected, String actual) {
    }

    /** Outcome of the comparison of one searcher on all the queries and all the k. */
    public static final class Tally {
        public final String searcher;
        public long comparisons;
        public long identicalLists;
        public long identicalCounters;
        /** queries whose answer is identical for every k (lists and counters). */
        public long identicalQueries;
        public long mismatchCount;
        /** the first {@link #KEPT} mismatches. */
        public final List<Mismatch> mismatches = new ArrayList<>();
        /** total time of the searcher under test (sum of {@code SearchStats.nanos}). */
        public long nanos;

        static final int KEPT = 50;

        Tally(String searcher) {
            this.searcher = searcher;
        }

        void mismatch(Mismatch m) {
            mismatchCount++;
            if (mismatches.size() < KEPT) {
                mismatches.add(m);
            }
        }

        public boolean allIdentical() {
            return mismatchCount == 0 && identicalLists == comparisons;
        }
    }

    /** Answers of the oracle, each with the top {@code kMax}. */
    public static List<Answer> reference(List<Query> queries, int kMax, JoinSearcher oracle)
            throws IOException {
        List<Answer> answers = new ArrayList<>(queries.size());
        for (Query q : queries) {
            List<JoinResult> top = oracle.search(q.values(), kMax, q.exclude());
            answers.add(new Answer(List.copyOf(top), oracle.lastStats()));
        }
        return answers;
    }

    /**
     * Calls {@code searcher} on every query for every k (in the order given) and compares its
     * list, and the chosen counters, with the reference answers.
     */
    public static Tally compare(String name, List<Query> queries, List<Answer> reference,
                                int[] ks, JoinSearcher searcher, Counters counters)
            throws IOException {
        if (queries.size() != reference.size()) {
            throw new IllegalArgumentException("one reference answer per query");
        }
        Tally t = new Tally(name);
        for (int i = 0; i < queries.size(); i++) {
            Query q = queries.get(i);
            Answer ref = reference.get(i);
            boolean queryOk = true;
            for (int k : ks) {
                List<JoinResult> got = searcher.search(q.values(), k, q.exclude());
                SearchStats st = searcher.lastStats();
                t.comparisons++;
                if (st != null) {
                    t.nanos += st.nanos();
                }
                List<JoinResult> want = ref.top(k);
                if (want.equals(got)) {
                    t.identicalLists++;
                } else {
                    queryOk = false;
                    int r = firstDifference(want, got);
                    t.mismatch(new Mismatch(q.id(), k, "list",
                            "rank " + (r + 1) + ": " + at(want, r) + " (" + want.size() + " results)",
                            "rank " + (r + 1) + ": " + at(got, r) + " (" + got.size() + " results)"));
                }
                String wantC = counters(ref.stats(), counters);
                String gotC = counters(st, counters);
                if (wantC.equals(gotC)) {
                    t.identicalCounters++;
                } else {
                    queryOk = false;
                    t.mismatch(new Mismatch(q.id(), k, "counters", wantC, gotC));
                }
            }
            if (queryOk) {
                t.identicalQueries++;
            }
        }
        return t;
    }

    static String counters(SearchStats s, Counters which) {
        if (which == Counters.NONE) {
            return "";
        }
        if (s == null) {
            return "no stats";
        }
        if (which == Counters.CANDIDATES) {
            return "queryValues=" + s.queryValues() + " candidates=" + s.candidates();
        }
        return "queryValues=" + s.queryValues() + " listsRead=" + s.listsRead()
                + " postingsRead=" + s.postingsRead() + " candidates=" + s.candidates();
    }

    static int firstDifference(List<JoinResult> a, List<JoinResult> b) {
        int i = 0;
        while (i < a.size() && i < b.size() && a.get(i).equals(b.get(i))) {
            i++;
        }
        return i;
    }

    private static String at(List<JoinResult> list, int i) {
        return i < list.size() ? list.get(i).columnKey() + " overlap " + list.get(i).overlap()
                : "nothing";
    }

    /** At most the first 5 results, for the report. */
    static String show(List<JoinResult> list) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < Math.min(5, list.size()); i++) {
            if (i > 0) {
                b.append(", ");
            }
            b.append(list.get(i).columnKey()).append(':').append(list.get(i).overlap());
        }
        if (list.size() > 5) {
            b.append(", ... ").append(list.size()).append(" results");
        }
        return b.append(']').toString();
    }

    private Agreement() {
    }
}
