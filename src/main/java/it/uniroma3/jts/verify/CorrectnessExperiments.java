package it.uniroma3.jts.verify;

import it.uniroma3.jts.data.TableReader;
import it.uniroma3.jts.index.ColumnIndexer;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;
import it.uniroma3.jts.search.JoinResult;
import it.uniroma3.jts.search.JoinSearcher;
import it.uniroma3.jts.search.MergeListSearcher;
import it.uniroma3.jts.search.SearchStats;

import org.apache.lucene.document.Document;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.store.FSDirectory;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * The correctness experiments of step D4 (PLAN.md, E1-E3), one command each:
 *
 * <pre>
 * jts verify e1 [toyDir] [outDir]                      hand-made answers (data/toy)
 * jts verify e2 [sample] [outDir] [--seed 42]          sample: MergeList = two oracles
 * jts verify e3 [archive] [indexDir] [outDir] [--queries 500] [--seed 42]
 * </pre>
 *
 * Each writes a Markdown report (and a CSV per query for E2 and E3) to {@code outDir}
 * (default {@code results/correctness}) and exits with 1 if any answer differs. The mutation
 * check of E2 is in the tests ({@code MutationCheckTest}): the broken copies of MergeList live
 * only in the test code.
 */
public final class CorrectnessExperiments {

    static final int[] KS = {1, 5, 10, 50};
    static final int K_MAX = 50;

    // ------------------------------------------------------------------ E1

    /** E1: MergeList and both oracles against the answers computed by hand. */
    static boolean e1(Path toyDir, Path outDir) throws IOException {
        long start = System.nanoTime();
        List<ToyCases.Case> cases = ToyCases.load(toyDir.resolve("expected.json"));
        Path tmp = Files.createTempDirectory("jts-e1-");
        try {
            try (TableReader r = TableReader.open(toyDir)) {
                ColumnIndexer.build(r, tmp.resolve("index"), 1.0, 42);
            }
            StringBuilder rows = new StringBuilder();
            int[] ok = new int[3];
            int[] okCounters = new int[3];
            int withCounters = 0;
            try (MergeListSearcher ml = MergeListSearcher.open(tmp.resolve("index"));
                 BooleanQuerySearcher bq = BooleanQuerySearcher.open(tmp.resolve("index"))) {
                BruteForceSearcher bf = BruteForceSearcher.load(toyDir);
                JoinSearcher[] all = {ml, bf, bq};
                // every case twice, the second time in reverse order: no state left between calls
                List<ToyCases.Case> order = new ArrayList<>(cases);
                Map<String, boolean[]> listOk = new HashMap<>();
                Map<String, boolean[]> countersOk = new HashMap<>();
                for (int round = 0; round < 2; round++) {
                    for (ToyCases.Case c : order) {
                        boolean[] lo = listOk.computeIfAbsent(c.id(), x -> new boolean[]{true, true, true});
                        boolean[] co = countersOk.computeIfAbsent(c.id(), x -> new boolean[]{true, true, true});
                        for (int s = 0; s < 3; s++) {
                            List<JoinResult> got = all[s].search(c.values(), c.k(), c.exclude());
                            lo[s] &= c.expected().equals(got);
                            if (c.stats() != null && s < 2) { // BooleanQuery: no posting counters
                                SearchStats st = all[s].lastStats();
                                co[s] &= c.stats().equals(new ToyCases.Stats(st.queryValues(),
                                        st.listsRead(), st.postingsRead(), st.candidates()));
                            }
                        }
                    }
                    Collections.reverse(order);
                }
                for (ToyCases.Case c : cases) {
                    boolean[] lo = listOk.get(c.id());
                    boolean[] co = countersOk.get(c.id());
                    for (int s = 0; s < 3; s++) {
                        ok[s] += lo[s] ? 1 : 0;
                        okCounters[s] += co[s] && c.stats() != null ? 1 : 0;
                    }
                    withCounters += c.stats() != null ? 1 : 0;
                    rows.append(String.format(Locale.ROOT, "| %s | %s | %d | %d | %s | %s | %s | %s |%n",
                            c.id(), c.group(), c.k(), c.expected().size(), mark(lo[0]),
                            c.stats() == null ? "-" : mark(co[0]), mark(lo[1]), mark(lo[2])));
                }
            }
            boolean pass = ok[0] == cases.size() && ok[1] == cases.size() && ok[2] == cases.size()
                    && okCounters[0] == withCounters && okCounters[1] == withCounters;
            StringBuilder b = header("E1 - MergeList gives the answers computed by hand",
                    "verify e1 " + toyDir + " " + outDir, start);
            b.append("""
                    **Goal.** MergeList returns exactly the top-k computed by hand (step D2) on the \
                    toy tables of `data/toy/`: the slide example, exercises 1-2 of slides 55-56, \
                    normalization and duplicates, placeholders and empty cells, exclusion of the \
                    query's table, ties decided by the key, numbers, values not in the index, k \
                    larger than the candidates.

                    **Dataset.** %d CSV tables, %d cases (`data/toy/expected.json`; reasoning in \
                    `data/toy/README.md`), index built from them for this run.

                    **Metric.** cases with an identical list (order included) / total, each case \
                    run twice (file order, then reverse order: no state left between queries); \
                    for the %d cases without exclusion also the counters of `SearchStats` \
                    (values, lists read, postings read, candidates) computed by hand.

                    """.formatted(countCsv(toyDir), cases.size(), withCounters));
            b.append("| Searcher | Identical lists | Identical counters |\n|---|---|---|\n");
            b.append(String.format(Locale.ROOT, "| MergeList | %d / %d | %d / %d |%n", ok[0], cases.size(), okCounters[0], withCounters));
            b.append(String.format(Locale.ROOT, "| Brute force (oracle 1) | %d / %d | %d / %d |%n", ok[1], cases.size(), okCounters[1], withCounters));
            b.append(String.format(Locale.ROOT, "| BooleanQuery (oracle 2) | %d / %d | not measured |%n%n", ok[2], cases.size()));
            b.append("**Result: ").append(pass ? "all identical" : "MISMATCHES").append(".**\n\n");
            b.append("| Case | Group | k | Expected results | MergeList list | MergeList counters | Brute force | BooleanQuery |\n");
            b.append("|---|---|---|---|---|---|---|---|\n").append(rows);
            write(outDir.resolve("e1.md"), b.toString());
            System.out.println(b);
            return pass;
        } finally {
            deleteTree(tmp);
        }
    }

    // ------------------------------------------------------------------ E2

    /** The tables of the sample with their columns, and the queries of E2 drawn from them. */
    record E2Data(List<Table> tables, List<Agreement.Query> columnQueries,
                  List<Agreement.Query> syntheticQueries) {
    }

    /** Columns with at least one indexable value (the ones the index holds). */
    static List<Column> indexedColumns(List<Table> tables) {
        List<Column> cols = new ArrayList<>();
        for (Table t : tables) {
            for (Column c : t.columns()) {
                if (!indexable(c.values()).isEmpty()) {
                    cols.add(c);
                }
            }
        }
        return cols;
    }

    /**
     * The queries of E2. Column queries: {@code nColumns} columns of the sample, shuffled with
     * {@code Random(seed)} and taken in order; Q = the column's values, its own table excluded.
     * Synthetic queries ({@code Random(seed + 1)}), four sizes (1-5, 6-20, 21-100, 101-500): half
     * a random part of a random column filled up with random values of the sample (so overlaps
     * above 1 occur), half random values only (many ties at overlap 1); 0-2 values that are in
     * no column; a third of them exclude a table (the base column's or a random one).
     */
    static E2Data e2Data(Path sample, int nColumns, int nSynthetic, long seed) throws IOException {
        List<Table> tables = new ArrayList<>();
        try (TableReader r = TableReader.open(sample)) {
            r.forEachRemaining(tables::add);
        }
        List<Column> cols = indexedColumns(tables);
        List<Column> shuffled = new ArrayList<>(cols);
        Collections.shuffle(shuffled, new Random(seed));
        List<Agreement.Query> columnQueries = new ArrayList<>();
        for (Column c : shuffled.subList(0, Math.min(nColumns, shuffled.size()))) {
            columnQueries.add(new Agreement.Query(c.key(), indexable(c.values()), c.tableId()));
        }

        Set<String> vocabSet = new TreeSet<>();
        for (Column c : cols) {
            vocabSet.addAll(indexable(c.values()));
        }
        List<String> vocab = new ArrayList<>(vocabSet);
        Random rnd = new Random(seed + 1);
        List<Agreement.Query> synthetic = new ArrayList<>();
        int[][] sizes = {{1, 5}, {6, 20}, {21, 100}, {101, 500}};
        for (int i = 0; i < nSynthetic; i++) {
            int[] range = sizes[i % 4];
            int size = range[0] + rnd.nextInt(range[1] - range[0] + 1);
            Set<String> q = new LinkedHashSet<>();
            Column base = cols.get(rnd.nextInt(cols.size()));
            if (i % 8 < 4) {
                List<String> xs = new ArrayList<>(new TreeSet<>(indexable(base.values())));
                Collections.shuffle(xs, rnd);
                q.addAll(xs.subList(0, Math.min(xs.size(), 1 + rnd.nextInt(size))));
            }
            while (q.size() < size) {
                q.add(vocab.get(rnd.nextInt(vocab.size())));
            }
            int absent = rnd.nextInt(3);
            for (int a = 0; a < absent; a++) {
                String v = "absent value " + i + " " + a;
                if (vocabSet.contains(v)) {
                    throw new IllegalStateException("not absent: " + v);
                }
                q.add(v);
            }
            String exclude = null;
            int e = rnd.nextInt(6);
            if (e == 0) {
                exclude = base.tableId();
            } else if (e == 1) {
                exclude = tables.get(rnd.nextInt(tables.size())).id();
            }
            synthetic.add(new Agreement.Query("syn-" + i, Collections.unmodifiableSet(q), exclude));
        }
        return new E2Data(tables, columnQueries, synthetic);
    }

    /** E2: on the sample, MergeList against the brute force and the BooleanQuery oracle. */
    static boolean e2(Path sample, Path outDir, long seed) throws IOException {
        long start = System.nanoTime();
        E2Data data = e2Data(sample, 1000, 1000, seed);
        Path tmp = Files.createTempDirectory("jts-e2-");
        try {
            long t0 = System.nanoTime();
            ColumnIndexer.build(data.tables().iterator(), tmp.resolve("index"), 1.0, 42);
            long indexNanos = System.nanoTime() - t0;
            BruteForceSearcher bf = new BruteForceSearcher(data.tables());
            List<Agreement.Query> all = new ArrayList<>(data.columnQueries());
            all.addAll(data.syntheticQueries());
            t0 = System.nanoTime();
            List<Agreement.Answer> ref = Agreement.reference(all, K_MAX, bf);
            long bfNanos = System.nanoTime() - t0;

            Agreement.Tally mlCol;
            Agreement.Tally mlSyn;
            Agreement.Tally bqCol;
            Agreement.Tally bqSyn;
            List<String> csv = new ArrayList<>();
            int nc = data.columnQueries().size();
            try (MergeListSearcher ml = MergeListSearcher.open(tmp.resolve("index"));
                 BooleanQuerySearcher bq = BooleanQuerySearcher.open(tmp.resolve("index"))) {
                mlCol = Agreement.compare("MergeList", data.columnQueries(), ref.subList(0, nc), KS, ml, Agreement.Counters.ALL);
                mlSyn = Agreement.compare("MergeList", data.syntheticQueries(), ref.subList(nc, all.size()), KS, ml, Agreement.Counters.ALL);
                bqCol = Agreement.compare("BooleanQuery", data.columnQueries(), ref.subList(0, nc), KS, bq, Agreement.Counters.CANDIDATES);
                bqSyn = Agreement.compare("BooleanQuery", data.syntheticQueries(), ref.subList(nc, all.size()), KS, bq, Agreement.Counters.CANDIDATES);
                csv.add("query,kind,query_values,exclude,lists_read,postings_read,candidates,top1_overlap,results_k50");
                for (int i = 0; i < all.size(); i++) {
                    Agreement.Query q = all.get(i);
                    SearchStats st = ref.get(i).stats();
                    List<JoinResult> top = ref.get(i).top();
                    csv.add(String.join(",", q.id(), i < nc ? "column" : "synthetic",
                            String.valueOf(q.values().size()), q.exclude() == null ? "" : q.exclude(),
                            String.valueOf(st.listsRead()), String.valueOf(st.postingsRead()),
                            String.valueOf(st.candidates()),
                            String.valueOf(top.isEmpty() ? 0 : top.get(0).overlap()),
                            String.valueOf(top.size())));
                }
            }
            boolean pass = mlCol.allIdentical() && mlSyn.allIdentical() && bqCol.allIdentical()
                    && bqSyn.allIdentical();
            long empty = ref.stream().filter(a -> a.top().isEmpty()).count();
            long tiesAtK = 0; // answers where the k-th and the (k+1)-th have the same overlap
            for (Agreement.Answer a : ref) {
                for (int k : new int[]{1, 5, 10}) {
                    if (a.top().size() > k && a.top().get(k - 1).overlap() == a.top().get(k).overlap()) {
                        tiesAtK++;
                    }
                }
            }

            StringBuilder b = header("E2 - MergeList agrees with two independent oracles on the sample",
                    "verify e2 " + sample + " " + outDir + " --seed " + seed, start);
            b.append("""
                    **Goal.** MergeList returns the same top-k as two methods that share none of \
                    its code: the brute force (oracle 1: every column in memory, |Q ∩ X| with \
                    `HashSet.contains`, full sort) and Lucene's own query engine (oracle 2: a \
                    `BooleanQuery` of `ConstantScoreQuery(TermQuery)` clauses worth 1 each).

                    **Dataset.** the sample, %,d tables, %,d columns with values (index built from \
                    it for this run in %.1f s). Queries: %,d columns of the sample (shuffled with \
                    seed %d; Q = its values, its own table excluded) and %,d synthetic queries \
                    (seed %d; sizes 1-5, 6-20, 21-100, 101-500; half built around a real column, \
                    half random values; 0-2 values in no column; a third with an excluded table). \
                    k in {1, 5, 10, 50}.

                    **Metric.** identical lists (order included) / comparisons; for MergeList also \
                    the counters of `SearchStats` (values, lists read, postings read, candidates), \
                    which the brute force derives from their definition.

                    """.formatted(data.tables().size(), indexedColumns(data.tables()).size(),
                    indexNanos / 1e9, nc, seed, data.syntheticQueries().size(), seed + 1));
            b.append("| Searcher | Queries | Comparisons | Identical lists | Identical counters | Time (s) |\n|---|---|---|---|---|---|\n");
            for (Agreement.Tally t : List.of(mlCol, mlSyn, bqCol, bqSyn)) {
                String kind = (t == mlCol || t == bqCol) ? "columns" : "synthetic";
                b.append(String.format(Locale.ROOT, "| %s | %s | %,d | %,d | %,d | %.2f |%n",
                        t.searcher, kind, t.comparisons, t.identicalLists, t.identicalCounters, t.nanos / 1e9));
            }
            b.append(String.format(Locale.ROOT, "| Brute force (reference, k = 50 once) | all | %,d | - | - | %.2f |%n%n",
                    all.size(), bfNanos / 1e9));
            b.append("**Result: ").append(pass ? "all identical" : "MISMATCHES").append(".**\n\n");
            b.append(String.format(Locale.ROOT, """
                    What the queries exercised: %,d answers empty (no column shares a value); \
                    %,d times a tie straddles the k-th place (k = 1, 5, 10), so the tie-break by \
                    key decides what enters the top k. Per-query numbers: `e2-queries.csv`.

                    The mutation check (deliberately broken copies of MergeList, each must be \
                    caught by this same comparison) is in `e2-mutation.md`.

                    """, empty, tiesAtK));
            mismatches(b, List.of(mlCol, mlSyn, bqCol, bqSyn));
            write(outDir.resolve("e2.md"), b.toString());
            write(outDir.resolve("e2-queries.csv"), String.join("\n", csv) + "\n");
            System.out.println(b);
            return pass;
        } finally {
            deleteTree(tmp);
        }
    }

    // ------------------------------------------------------------------ E3

    /**
     * E3: on the full index, {@code n} random columns (doc ids drawn with {@code Random(seed)}).
     * The reference is {@link ArchiveBruteForce} on the raw archive, read again with
     * {@link TableReader}: the index is not used to compute it.
     */
    static boolean e3(Path archive, Path indexDir, Path outDir, int n, long seed)
            throws IOException {
        long start = System.nanoTime();
        // 1. draw the query columns: random documents of the column index
        List<String> keys = new ArrayList<>();
        Map<String, String> tableOf = new HashMap<>();
        int maxDoc;
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(indexDir))) {
            maxDoc = reader.maxDoc();
            Random rnd = new Random(seed);
            Set<Integer> docs = new LinkedHashSet<>();
            while (docs.size() < Math.min(n, maxDoc)) {
                docs.add(rnd.nextInt(maxDoc));
            }
            StoredFields stored = reader.storedFields();
            for (int d : docs) {
                Document doc = stored.document(d, Set.of(ColumnIndexer.KEY, ColumnIndexer.TABLE));
                keys.add(doc.get(ColumnIndexer.KEY));
                tableOf.put(doc.get(ColumnIndexer.KEY), doc.get(ColumnIndexer.TABLE));
            }
        }
        // 2. pass 1 over the archive: Q = the values of each query column, from the raw data
        long t0 = System.nanoTime();
        Set<String> wanted = new HashSet<>(tableOf.values());
        Map<String, Set<String>> valuesOf = new HashMap<>();
        try (TableReader r = TableReader.open(archive)) {
            while (r.hasNext()) {
                Table t = r.next();
                if (!wanted.contains(t.id())) {
                    continue;
                }
                for (Column c : t.columns()) {
                    if (tableOf.containsKey(c.key())) {
                        valuesOf.put(c.key(), indexable(c.values()));
                    }
                }
            }
        }
        long pass1 = System.nanoTime() - t0;
        List<Agreement.Query> queries = new ArrayList<>();
        for (String key : keys) {
            Set<String> q = valuesOf.get(key);
            if (q == null || q.isEmpty()) {
                throw new IllegalStateException("query column not found in the archive: " + key);
            }
            queries.add(new Agreement.Query(key, q, tableOf.get(key)));
        }
        // 3. pass 2: the brute force over every column of the archive
        t0 = System.nanoTime();
        List<Agreement.Answer> ref;
        try (TableReader r = TableReader.open(archive)) {
            ref = ArchiveBruteForce.run(r, queries, K_MAX);
        }
        long pass2 = System.nanoTime() - t0;
        // 4. MergeList and BooleanQuery on the full index
        int[] ks = {1, 10, 50};
        Agreement.Tally ml;
        Agreement.Tally bq;
        long openNanos;
        List<String> csv = new ArrayList<>();
        t0 = System.nanoTime();
        try (MergeListSearcher m = MergeListSearcher.open(indexDir)) {
            openNanos = System.nanoTime() - t0;
            ml = Agreement.compare("MergeList", queries, ref, ks, m, Agreement.Counters.ALL);
            csv.add("query,query_values,lists_read,postings_read,candidates,top1_overlap,mergelist_k10_ms");
            for (int i = 0; i < queries.size(); i++) {
                Agreement.Query q = queries.get(i);
                m.search(q.values(), 10, q.exclude());
                SearchStats st = ref.get(i).stats();
                List<JoinResult> top = ref.get(i).top();
                csv.add(String.format(Locale.ROOT, "%s,%d,%d,%d,%d,%d,%.3f", q.id(),
                        q.values().size(), st.listsRead(), st.postingsRead(), st.candidates(),
                        top.isEmpty() ? 0 : top.get(0).overlap(), m.lastStats().nanos() / 1e6));
            }
        }
        try (BooleanQuerySearcher b = BooleanQuerySearcher.open(indexDir)) {
            bq = Agreement.compare("BooleanQuery", queries, ref, ks, b, Agreement.Counters.CANDIDATES);
        }
        boolean pass = ml.allIdentical() && bq.allIdentical();
        long resultsChecked = 0;
        for (Agreement.Answer a : ref) {
            resultsChecked += a.top().size();
        }
        long empty = ref.stream().filter(a -> a.top().isEmpty()).count();

        StringBuilder b = header("E3 - correctness at full scale",
                "verify e3 " + archive + " " + indexDir + " " + outDir + " --queries " + n
                        + " --seed " + seed, start);
        b.append("""
                **Goal.** on the whole archive, every answer of MergeList is right: every \
                returned overlap, and no better column missing.

                **Dataset.** full index `%s` (%,d columns); %,d query columns = random documents \
                of the index (seed %d), Q = its values read again from the raw archive, its own \
                table excluded; k in {1, 10, 50}.

                **Method.** the reference does not use the index: one pass over the raw archive \
                with `TableReader` (%.0f s) computes |Q ∩ X| for every column X of the archive \
                and all %,d queries at once, keeping the top 50 of each (`ArchiveBruteForce`, \
                checked against the in-memory brute force in `ArchiveBruteForceTest`). So every \
                overlap MergeList returns is recomputed from the raw data, and a column missing \
                from its top-k would show up too. Second check: Lucene's `BooleanQuery` on the \
                same index. Shared with MergeList: only the reader and the normalizer (the index \
                is built with them), which D1 checks against an independent Python rebuild of \
                the sample.

                **Metric.** identical lists / comparisons; for MergeList also the counters \
                (values, lists read, postings read, candidates).

                """.formatted(indexDir, maxDoc, queries.size(), seed, pass2 / 1e9, queries.size()));
        b.append("| Searcher | Comparisons | Identical lists | Identical counters | Time (s) |\n|---|---|---|---|---|\n");
        for (Agreement.Tally t : List.of(ml, bq)) {
            b.append(String.format(Locale.ROOT, "| %s | %,d | %,d | %,d | %.2f |%n",
                    t.searcher, t.comparisons, t.identicalLists, t.identicalCounters, t.nanos / 1e9));
        }
        b.append(String.format(Locale.ROOT, "%n**Result: %s.** %,d results of the reference top-50 checked; "
                        + "%,d queries with no joinable column. Archive pass 1 (query values) %.0f s, "
                        + "pass 2 (brute force) %.0f s; MergeList index opened in %.1f s. Per-query "
                        + "numbers: `e3-queries.csv`.%n%n",
                pass ? "all identical" : "MISMATCHES", resultsChecked, empty, pass1 / 1e9,
                pass2 / 1e9, openNanos / 1e9));
        mismatches(b, List.of(ml, bq));
        write(outDir.resolve("e3.md"), b.toString());
        write(outDir.resolve("e3-queries.csv"), String.join("\n", csv) + "\n");
        System.out.println(b);
        return pass;
    }

    // ------------------------------------------------------------------ helpers

    public static Set<String> indexable(Set<String> values) {
        Set<String> out = new HashSet<>();
        for (String v : values) {
            if (v.getBytes(StandardCharsets.UTF_8).length <= BruteForceSearcher.MAX_TERM_BYTES) {
                out.add(v);
            }
        }
        return out;
    }

    private static void mismatches(StringBuilder b, List<Agreement.Tally> tallies) {
        boolean any = false;
        for (Agreement.Tally t : tallies) {
            for (Agreement.Mismatch m : t.mismatches) {
                if (!any) {
                    b.append("## Mismatches (first ").append(Agreement.Tally.KEPT).append(" per searcher)\n\n");
                    b.append("| Searcher | Query | k | What | Expected | Got |\n|---|---|---|---|---|---|\n");
                    any = true;
                }
                b.append(String.format("| %s | %s | %d | %s | %s | %s |%n", t.searcher,
                        m.queryId(), m.k(), m.what(), m.expected(), m.actual()));
            }
        }
        if (!any) {
            b.append("No mismatch.\n");
        }
    }

    public static StringBuilder header(String title, String command, long startNanos) {
        StringBuilder b = new StringBuilder("# ").append(title).append("\n\n");
        b.append("Command: `").append(command.startsWith("./") ? command
                : "java -Xmx3g -jar target/jts.jar " + command).append("`  \n");
        b.append("Run: ").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
                .append(", ").append(machine()).append("  \n");
        b.append(String.format(Locale.ROOT, "Duration: %.0f s (whole command)%n%n",
                (System.nanoTime() - startNanos) / 1e9));
        return b;
    }

    /** OS, CPU count, physical RAM, JVM heap and version: written next to every number. */
    public static String machine() {
        long ram = ((com.sun.management.OperatingSystemMXBean)
                ManagementFactory.getOperatingSystemMXBean()).getTotalMemorySize();
        return String.format(Locale.ROOT, "%s %s, %d cores, %.0f GB RAM, JVM heap max %.1f GB, Java %s",
                System.getProperty("os.name"), System.getProperty("os.arch"),
                Runtime.getRuntime().availableProcessors(), ram / (1024.0 * 1024 * 1024),
                Runtime.getRuntime().maxMemory() / (1024.0 * 1024 * 1024),
                System.getProperty("java.version"));
    }

    private static String mark(boolean ok) {
        return ok ? "yes" : "**NO**";
    }

    private static long countCsv(Path dir) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.toString().endsWith(".csv")).count();
        }
    }

    public static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    public static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path p : s.sorted(Collections.reverseOrder()).toList()) {
                Files.delete(p);
            }
        }
    }

    /** {@code jts verify e1|e2|e3 ...}: see the class comment. */
    public static void main(String[] args) throws IOException {
        Locale.setDefault(Locale.ROOT); // reports in English: 5,000 and 1.1, whatever the system
        if (args.length == 0) {
            System.out.println("""
                    Usage: jts verify e1 [toyDir=data/toy] [outDir=results/correctness]
                           jts verify e2 [sample=data/sample/tables-sample.jsonl.gz] [outDir] [--seed 42]
                           jts verify e3 [archive=data/raw/tables.tar.gz] [indexDir=index/full] [outDir] [--queries 500] [--seed 42]""");
            return;
        }
        List<String> pos = new ArrayList<>();
        long seed = 42;
        int queries = 500;
        for (int a = 1; a < args.length; a++) {
            switch (args[a]) {
                case "--seed" -> seed = Long.parseLong(args[++a]);
                case "--queries" -> queries = Integer.parseInt(args[++a]);
                default -> pos.add(args[a]);
            }
        }
        Path out = Path.of("results", "correctness");
        boolean pass = switch (args[0]) {
            case "e1" -> e1(Path.of(arg(pos, 0, "data/toy")), Path.of(arg(pos, 1, out.toString())));
            case "e2" -> e2(Path.of(arg(pos, 0, "data/sample/tables-sample.jsonl.gz")),
                    Path.of(arg(pos, 1, out.toString())), seed);
            case "e3" -> e3(Path.of(arg(pos, 0, "data/raw/tables.tar.gz")),
                    Path.of(arg(pos, 1, "index/full")), Path.of(arg(pos, 2, out.toString())),
                    queries, seed);
            default -> throw new IllegalArgumentException("Unknown experiment " + args[0]);
        };
        if (!pass) {
            System.exit(1);
        }
    }

    private static String arg(List<String> pos, int i, String dflt) {
        return i < pos.size() ? pos.get(i) : dflt;
    }

    private CorrectnessExperiments() {
    }
}
