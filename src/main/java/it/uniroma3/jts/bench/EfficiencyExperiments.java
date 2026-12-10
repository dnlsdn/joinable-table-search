package it.uniroma3.jts.bench;

import it.uniroma3.jts.data.TableReader;
import it.uniroma3.jts.index.ColumnIndexer;
import it.uniroma3.jts.model.Table;
import it.uniroma3.jts.search.JoinResult;
import it.uniroma3.jts.search.JoinSearcher;
import it.uniroma3.jts.search.MergeListSearcher;
import it.uniroma3.jts.search.SearchStats;
import it.uniroma3.jts.verify.BooleanQuerySearcher;
import it.uniroma3.jts.verify.BruteForceSearcher;

import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.MultiTerms;
import org.apache.lucene.index.Term;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.BytesRef;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.stream.Stream;

import static it.uniroma3.jts.verify.CorrectnessExperiments.deleteTree;
import static it.uniroma3.jts.verify.CorrectnessExperiments.header;
import static it.uniroma3.jts.verify.CorrectnessExperiments.machine;
import static it.uniroma3.jts.verify.CorrectnessExperiments.write;

/**
 * The efficiency experiments of step D5 (PLAN.md, E4-E5), one command each:
 *
 * <pre>
 * jts bench e4 [indexDir=index/full] [outDir=results/efficiency] [--per-stratum 200] [--seed 42] [--k 10]
 * jts bench e5 [input=data/raw/tables.tar.gz] [workDir=index] [outDir] [--fractions 0.1,0.25,0.5,1]
 *              [--per-stratum 50] [--seed 42] [--k 10] [--keep]
 * </pre>
 *
 * Every time is the wall-clock time of one {@code search} call (System.nanoTime around it), the
 * same way for every searcher. Each query runs once as a warm-up (not recorded: the JVM compiles
 * the code and the operating system caches the index files), then {@link #REPS} times, each
 * repetition over the whole workload in a different random order. A query's time is the median
 * of its repetitions; a stratum's median and p95 are taken over those per-query medians.
 */
public final class EfficiencyExperiments {

    static final int REPS = 5;
    /** A value is "frequent" if its posting list has at least this many columns (as in F2). */
    static final int FREQUENT = 1000;

    // ------------------------------------------------------------------ timing harness

    /** Times of one searcher on a workload: nanos[query][repetition], answers and stats of rep 1. */
    record Run(long[][] nanos, List<List<JoinResult>> answers, List<SearchStats> stats) {

        double medianMs(int q) {
            double[] ms = new double[nanos[q].length];
            for (int r = 0; r < ms.length; r++) {
                ms[r] = nanos[q][r] / 1e6;
            }
            return Measures.median(ms);
        }

        double[] medianMs() {
            double[] out = new double[nanos.length];
            for (int q = 0; q < out.length; q++) {
                out[q] = medianMs(q);
            }
            return out;
        }

        /** (slowest - fastest repetition) / median repetition, for one query. */
        double spread(int q) {
            long min = Long.MAX_VALUE;
            long max = 0;
            for (long t : nanos[q]) {
                min = Math.min(min, t);
                max = Math.max(max, t);
            }
            return (max - min) / 1e6 / medianMs(q);
        }
    }

    static Run time(JoinSearcher s, List<Workload.Query> qs, int k, int reps, long seed)
            throws IOException {
        for (Workload.Query q : qs) { // warm-up, not recorded
            s.search(q.values(), k, q.tableId());
        }
        int n = qs.size();
        long[][] nanos = new long[n][reps];
        List<List<JoinResult>> answers = new ArrayList<>(Collections.nCopies(n, null));
        List<SearchStats> stats = new ArrayList<>(Collections.nCopies(n, null));
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            order.add(i);
        }
        for (int r = 0; r < reps; r++) {
            Collections.shuffle(order, new Random(seed + 100 + r));
            for (int i : order) {
                Workload.Query q = qs.get(i);
                long t0 = System.nanoTime();
                List<JoinResult> res = s.search(q.values(), k, q.tableId());
                nanos[i][r] = System.nanoTime() - t0;
                if (r == 0) {
                    answers.set(i, res);
                    stats.set(i, s.lastStats());
                }
            }
        }
        return new Run(nanos, answers, stats);
    }

    // ------------------------------------------------------------------ E4

    /** How the posting lists of a query are made: from the index's document frequencies. */
    record Profile(long sumDf, long maxDf, String maxDfValue, long frequentPostings,
                   int frequentValues) {
    }

    static Profile profile(DirectoryReader reader, Workload.Query q) throws IOException {
        long sum = 0;
        long max = -1;
        String maxValue = "";
        long freq = 0;
        int freqValues = 0;
        for (String v : q.values().stream().sorted().toList()) {
            int df = reader.docFreq(new Term(ColumnIndexer.VALUE, v));
            sum += df;
            if (df > max) {
                max = df;
                maxValue = v;
            }
            if (df >= FREQUENT) {
                freq += df;
                freqValues++;
            }
        }
        return new Profile(sum, max, maxValue, freq, freqValues);
    }

    /** E4: where the time goes, on one index (the full one). */
    static void e4(Path indexDir, Path outDir, int perStratum, long seed, int k) throws IOException {
        long start = System.nanoTime();
        List<Workload.Query> qs = Workload.draw(indexDir, perStratum, seed);
        int n = qs.size();
        List<Profile> prof = new ArrayList<>();
        int maxDoc;
        long terms = 0;
        long indexPostings = 0;
        long frequentTerms = 0;
        long frequentTermPostings = 0;
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(indexDir))) {
            maxDoc = reader.maxDoc();
            for (Workload.Query q : qs) {
                prof.add(profile(reader, q));
            }
            // the same split on the whole index: how many values are frequent, and their share
            Terms t = MultiTerms.getTerms(reader, ColumnIndexer.VALUE);
            TermsEnum te = t.iterator();
            for (BytesRef term = te.next(); term != null; term = te.next()) {
                int df = te.docFreq();
                terms++;
                indexPostings += df;
                if (df >= FREQUENT) {
                    frequentTerms++;
                    frequentTermPostings += df;
                }
            }
        }
        long t0 = System.nanoTime();
        Run run;
        long openNanos;
        try (MergeListSearcher ml = MergeListSearcher.open(indexDir)) {
            openNanos = System.nanoTime() - t0;
            run = time(ml, qs, k, REPS, seed);
        }
        // the counter postingsRead must be the sum of the lengths of the lists of Q, which the
        // index gives independently of MergeList (one segment, no deletions)
        for (int i = 0; i < n; i++) {
            if (run.stats().get(i).postingsRead() != prof.get(i).sumDf()) {
                throw new IllegalStateException("postingsRead differs from the sum of docFreq for "
                        + qs.get(i).key());
            }
        }
        double[] ms = run.medianMs();

        // per-query CSV
        List<String> csv = new ArrayList<>();
        StringBuilder head = new StringBuilder("query,stratum,query_values,lists_read,postings_read,"
                + "candidates,results,max_df,frequent_values,frequent_postings");
        for (int r = 1; r <= REPS; r++) {
            head.append(",rep").append(r).append("_ms");
        }
        csv.add(head.append(",median_ms").toString());
        for (int i = 0; i < n; i++) {
            Workload.Query q = qs.get(i);
            SearchStats st = run.stats().get(i);
            Profile p = prof.get(i);
            StringBuilder row = new StringBuilder(String.format(Locale.ROOT, "%s,%s,%d,%d,%d,%d,%d,%d,%d,%d",
                    csvField(q.key()), Workload.LABEL[q.stratum()], q.values().size(), st.listsRead(),
                    st.postingsRead(), st.candidates(), run.answers().get(i).size(), p.maxDf(),
                    p.frequentValues(), p.frequentPostings()));
            for (int r = 0; r < REPS; r++) {
                row.append(String.format(Locale.ROOT, ",%.4f", run.nanos()[i][r] / 1e6));
            }
            csv.add(row.append(String.format(Locale.ROOT, ",%.4f", ms[i])).toString());
        }

        // per-stratum summary
        List<String> strata = new ArrayList<>();
        strata.add("stratum,queries,min_values,max_values,median_postings,median_ms,p95_ms,max_ms,median_spread");
        StringBuilder strataMd = new StringBuilder("| |Q| | Queries | |Q| measured | Postings read (median) "
                + "| Latency median (ms) | p95 (ms) | Max (ms) | Spread of the 5 repetitions (median) |\n"
                + "|---|---|---|---|---|---|---|---|\n");
        for (int s = 0; s < Workload.LOWER.length; s++) {
            List<Integer> idx = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                if (qs.get(i).stratum() == s) {
                    idx.add(i);
                }
            }
            double[] t = new double[idx.size()];
            double[] post = new double[idx.size()];
            double[] spread = new double[idx.size()];
            int minV = Integer.MAX_VALUE;
            int maxV = 0;
            for (int j = 0; j < idx.size(); j++) {
                int i = idx.get(j);
                t[j] = ms[i];
                post[j] = run.stats().get(i).postingsRead();
                spread[j] = run.spread(i);
                minV = Math.min(minV, qs.get(i).values().size());
                maxV = Math.max(maxV, qs.get(i).values().size());
            }
            double maxT = Arrays.stream(t).max().orElse(0);
            strata.add(String.format(Locale.ROOT, "%s,%d,%d,%d,%.1f,%.4f,%.4f,%.4f,%.4f", Workload.LABEL[s],
                    idx.size(), minV, maxV, Measures.median(post), Measures.median(t),
                    Measures.percentile(t, 95), maxT, Measures.median(spread)));
            strataMd.append(String.format(Locale.ROOT, "| %s | %d | %d-%d | %,.0f | %.2f | %.2f | %.2f | %.0f%% |%n",
                    Workload.LABEL[s], idx.size(), minV, maxV, Measures.median(post),
                    Measures.median(t), Measures.percentile(t, 95), maxT,
                    100 * Measures.median(spread)));
        }
        double[] all = ms.clone();

        // cost model: time against postings read, and, for comparison, against |Q|
        double[] postings = new double[n];
        double[] sizes = new double[n];
        for (int i = 0; i < n; i++) {
            postings[i] = run.stats().get(i).postingsRead();
            sizes[i] = qs.get(i).values().size();
        }
        Measures.Fit byPostings = Measures.linearFit(postings, ms);
        Measures.Fit bySize = Measures.linearFit(sizes, ms);
        List<String> fit = List.of("x,n,intercept_ms,slope_ms_per_unit,r2",
                String.format(Locale.ROOT, "postings_read,%d,%.6f,%.9e,%.6f", byPostings.n(),
                        byPostings.intercept(), byPostings.slope(), byPostings.r2()),
                String.format(Locale.ROOT, "query_values,%d,%.6f,%.9e,%.6f", bySize.n(),
                        bySize.intercept(), bySize.slope(), bySize.r2()));

        // the slowest queries and their most frequent values
        List<Integer> bySlow = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            bySlow.add(i);
        }
        bySlow.sort(Comparator.comparingDouble((Integer i) -> ms[i]).reversed()
                .thenComparing(i -> qs.get(i).key()));
        StringBuilder slowMd = new StringBuilder("| Query column | Page | |Q| | Postings read "
                + "| Median (ms) | Longest list of Q (columns) | Postings from values in >= 1,000 columns |\n"
                + "|---|---|---|---|---|---|---|\n");
        for (int i : bySlow.subList(0, Math.min(10, n))) {
            Workload.Query q = qs.get(i);
            Profile p = prof.get(i);
            slowMd.append(String.format(Locale.ROOT, "| `%s` (%s) | %s | %d | %,d | %.2f | \"%s\" (%,d) | %d of the values, %.0f%% |%n",
                    q.key(), md(q.header()), md(q.page()), q.values().size(), p.sumDf(), ms[i],
                    md(p.maxDfValue()), p.maxDf(), p.frequentValues(),
                    p.sumDf() == 0 ? 0.0 : 100.0 * p.frequentPostings() / p.sumDf()));
        }
        long totalPostings = 0;
        long totalFrequent = 0;
        long slowPostings = 0;
        long slowFrequent = 0;
        int slowN = Math.max(1, n / 10);
        for (int j = 0; j < n; j++) {
            int i = bySlow.get(j);
            totalPostings += prof.get(i).sumDf();
            totalFrequent += prof.get(i).frequentPostings();
            if (j < slowN) {
                slowPostings += prof.get(i).sumDf();
                slowFrequent += prof.get(i).frequentPostings();
            }
        }

        StringBuilder b = header("E4 - where the time goes",
                String.format(Locale.ROOT, "bench e4 %s %s --per-stratum %d --seed %d --k %d",
                        indexDir, outDir, perStratum, seed, k), start);
        b.append(String.format(Locale.ROOT, """
                **Goal.** how long MergeList takes, and on what the time depends: the cost model \
                of slide 24 says it reads the whole posting list of every query value, so the \
                time should grow with the number of postings read, not with |Q| itself.

                **Dataset.** full index `%s` (%,d columns, opened in %.1f s). Workload: %d real \
                columns per stratum of |Q| (1-5, 6-20, 21-100, more than 100 values; drawn with \
                seed %d from all the columns of the index), each used as a query with its own \
                table excluded, k = %d.

                **Metric.** wall-clock time of one `search` call. One warm-up pass over the \
                whole workload (not recorded), then %d repetitions, each in a different random \
                order; a query's latency is the median of its %d times. Median and p95 \
                (nearest rank) per stratum over those latencies. Postings read = sum of the \
                lengths of the posting lists of Q (`SearchStats.postingsRead`, checked for every \
                query against Lucene's `docFreq` of each value).

                """, indexDir, maxDoc, openNanos / 1e9, perStratum, seed, k, REPS, REPS));
        b.append("## Latency by stratum\n\n").append(strataMd).append('\n');
        b.append(String.format(Locale.ROOT, """
                All %d queries: median %.2f ms, p95 %.2f ms, max %.2f ms.

                ## Cost model (slide 24)

                Least-squares line of the latency (ms) against postings read, over the %d \
                queries: latency = %.4f ms + %.2f ns x postings, **R² = %.3f**. Against |Q| \
                instead: R² = %.3f. So the number of postings, not the number of query values, \
                explains the time: a single frequent value costs more than many rare ones.

                ## Why the slowest queries are slow

                In the index, %,d of the %,d distinct values (%.3f%%) are in at least %,d \
                columns, and they hold %.1f%% of all the %,d postings (the value-frequency \
                distribution of F2). These frequent values give %.0f%% of the postings read by \
                the whole workload and %.0f%% of those read by its slowest 10%% (%d queries).

                """, n, Measures.median(all), Measures.percentile(all, 95),
                Arrays.stream(all).max().orElse(0), n, byPostings.intercept(),
                byPostings.slope() * 1e6, byPostings.r2(), bySize.r2(), frequentTerms, terms,
                100.0 * frequentTerms / terms, FREQUENT, 100.0 * frequentTermPostings / indexPostings,
                indexPostings,
                totalPostings == 0 ? 0.0 : 100.0 * totalFrequent / totalPostings,
                slowPostings == 0 ? 0.0 : 100.0 * slowFrequent / slowPostings, slowN));
        b.append(slowMd).append('\n');
        b.append("Per-query numbers: `e4-queries.csv`; strata: `e4-strata.csv`; fits: `e4-fit.csv`; "
                + "figures: `bench/efficiency_figures.py`.\n");
        write(outDir.resolve("e4.md"), b.toString());
        write(outDir.resolve("e4-queries.csv"), String.join("\n", csv) + "\n");
        write(outDir.resolve("e4-strata.csv"), String.join("\n", strata) + "\n");
        write(outDir.resolve("e4-fit.csv"), String.join("\n", fit) + "\n");
        System.out.println(b);
    }

    // ------------------------------------------------------------------ E5

    /** Reads tables from another iterator and adds up the time spent reading them. */
    static final class TimedIterator implements Iterator<Table> {
        private final Iterator<Table> in;
        long nanos;

        TimedIterator(Iterator<Table> in) {
            this.in = in;
        }

        @Override
        public boolean hasNext() {
            long t0 = System.nanoTime();
            boolean h = in.hasNext();
            nanos += System.nanoTime() - t0;
            return h;
        }

        @Override
        public Table next() {
            long t0 = System.nanoTime();
            Table t = in.next();
            nanos += System.nanoTime() - t0;
            return t;
        }
    }

    /**
     * The tables {@link ColumnIndexer#build} keeps for this fraction and seed: the same rule
     * (one {@code nextDouble()} per table read, kept if below the fraction), applied here to a
     * new reader; the caller checks that the columns are as many as in the index.
     */
    static Iterable<Table> fractionOf(TableReader reader, double fraction, long seed) {
        return () -> new Iterator<>() {
            final Random random = new Random(seed);
            Table next = advance();

            private Table advance() {
                while (reader.hasNext()) {
                    Table t = reader.next();
                    if (random.nextDouble() < fraction) {
                        return t;
                    }
                }
                return null;
            }

            public boolean hasNext() {
                return next != null;
            }

            public Table next() {
                Table t = next;
                next = advance();
                return t;
            }
        };
    }

    /** Index size, build times and latencies of one fraction, one row per searcher. */
    record Point(double fraction, String searcher, double[] ms, double meanPostings,
                 int identical, int compared) {
    }

    static int identical(List<List<JoinResult>> a, List<List<JoinResult>> b) {
        int same = 0;
        for (int i = 0; i < a.size(); i++) {
            same += a.get(i).equals(b.get(i)) ? 1 : 0;
        }
        return same;
    }

    /** E5: how it scales with the size of the collection. */
    static void e5(Path input, Path workDir, Path outDir, double[] fractions, int perStratum,
                   long seed, int k, boolean keep) throws IOException {
        long start = System.nanoTime();
        long indexSeed = 42; // the --seed of jts index: nested fractions
        double[] fs = fractions.clone();
        Arrays.sort(fs);
        List<String> build = new ArrayList<>();
        build.add("fraction,tables_kept,tables_indexed,columns,terms,postings,longest_list,"
                + "read_s,index_s,merge_s,total_s,column_index_mb,table_store_mb,mergelist_open_s");
        StringBuilder buildMd = new StringBuilder("| Tables | Kept | Columns | Terms | Postings "
                + "| Reading the archive (s) | Indexing (s) | Merging (s) | Column index (MB) "
                + "| Table store (MB) | MergeList opening (s) |\n|---|---|---|---|---|---|---|---|---|---|---|\n");
        List<String> perQuery = new ArrayList<>();
        StringBuilder pqHead = new StringBuilder("fraction,searcher,query,stratum,query_values,postings_read");
        for (int r = 1; r <= REPS; r++) {
            pqHead.append(",rep").append(r).append("_ms");
        }
        perQuery.add(pqHead.append(",median_ms").toString());
        List<Point> points = new ArrayList<>();
        List<Workload.Query> qs = null;

        for (double f : fs) {
            String pct = String.format(Locale.ROOT, "%d", Math.round(f * 100));
            Path dir = workDir.resolve("e5-" + pct);
            if (Files.exists(dir)) {
                try (Stream<Path> s = Files.list(dir)) {
                    if (s.findAny().isPresent()) {
                        throw new IllegalStateException(dir + " is not empty: delete it first");
                    }
                }
            }
            Files.createDirectories(workDir);
            long free = Files.getFileStore(workDir.toAbsolutePath()).getUsableSpace();
            if (free < 2L << 30) {
                throw new IllegalStateException("less than 2 GB free on disk: stopping");
            }
            System.out.printf(Locale.ROOT, "E5: building the %s%% index in %s%n", pct, dir);
            ColumnIndexer.Summary sum;
            TimedIterator it;
            try (TableReader r = TableReader.open(input)) {
                it = new TimedIterator(r);
                sum = ColumnIndexer.build(it, dir, f, indexSeed);
            }
            double readS = it.nanos / 1e9;
            double indexS = (sum.addNanos() - it.nanos) / 1e9;
            double mergeS = sum.mergeNanos() / 1e9;
            if (qs == null) {
                qs = Workload.draw(dir, perStratum, seed); // smallest index: in every larger one
            }
            List<Point> here = new ArrayList<>();
            Run ml;
            double meanPostings;
            long t0 = System.nanoTime();
            double openS;
            try (MergeListSearcher m = MergeListSearcher.open(dir)) {
                openS = (System.nanoTime() - t0) / 1e9;
                System.out.printf(Locale.ROOT, "E5 %s%%: MergeList%n", pct);
                ml = time(m, qs, k, REPS, seed);
            }
            long sumPostings = 0;
            for (SearchStats st : ml.stats()) {
                sumPostings += st.postingsRead();
            }
            meanPostings = (double) sumPostings / qs.size();
            here.add(new Point(f, "MergeList", ml.medianMs(), meanPostings, qs.size(), qs.size()));
            addRows(perQuery, f, "MergeList", qs, ml, ml);
            try (BooleanQuerySearcher bq = BooleanQuerySearcher.open(dir)) {
                System.out.printf(Locale.ROOT, "E5 %s%%: BooleanQuery%n", pct);
                Run r = time(bq, qs, k, REPS, seed);
                here.add(new Point(f, "BooleanQuery", r.medianMs(), meanPostings,
                        identical(ml.answers(), r.answers()), qs.size()));
                addRows(perQuery, f, "BooleanQuery", qs, r, ml);
            }
            if (f == fs[0]) {
                System.out.printf(Locale.ROOT, "E5 %s%%: brute force (loading the columns)%n", pct);
                BruteForceSearcher bf;
                try (TableReader r = TableReader.open(input)) {
                    bf = new BruteForceSearcher(fractionOf(r, f, indexSeed));
                }
                if (bf.columns() != sum.columnsIndexed()) {
                    throw new IllegalStateException("brute force holds " + bf.columns()
                            + " columns, the index " + sum.columnsIndexed());
                }
                Run r = time(bf, qs, k, REPS, seed);
                here.add(new Point(f, "Brute force", r.medianMs(), meanPostings,
                        identical(ml.answers(), r.answers()), qs.size()));
                addRows(perQuery, f, "Brute force", qs, r, ml);
            }
            points.addAll(here);
            double colMb = sum.columnIndexBytes() / (1024.0 * 1024);
            double storeMb = sum.tableStoreBytes() / (1024.0 * 1024);
            build.add(String.format(Locale.ROOT, "%s,%d,%d,%d,%d,%d,%d,%.2f,%.2f,%.2f,%.2f,%.1f,%.1f,%.2f",
                    f, sum.tablesKept(), sum.tablesIndexed(), sum.columnsIndexed(), sum.terms(),
                    sum.postings(), sum.longestList(), readS, indexS, mergeS, readS + indexS + mergeS,
                    colMb, storeMb, openS));
            buildMd.append(String.format(Locale.ROOT, "| %s%% | %,d | %,d | %,d | %,d | %.0f | %.1f | %.1f | %.0f | %.0f | %.1f |%n",
                    pct, sum.tablesKept(), sum.columnsIndexed(), sum.terms(), sum.postings(), readS,
                    indexS, mergeS, colMb, storeMb, openS));
            if (!keep) {
                deleteTree(dir);
            }
        }

        List<String> summary = new ArrayList<>();
        summary.add("fraction,searcher,queries,median_ms,p95_ms,max_ms,mean_postings,identical_to_mergelist");
        StringBuilder latMd = new StringBuilder("| Tables | Searcher | Median (ms) | p95 (ms) | Max (ms) "
                + "| Postings read (mean) | Same top-k as MergeList |\n|---|---|---|---|---|---|---|\n");
        for (Point p : points) {
            summary.add(String.format(Locale.ROOT, "%s,%s,%d,%.4f,%.4f,%.4f,%.1f,%d", p.fraction(),
                    p.searcher(), p.ms().length, Measures.median(p.ms()),
                    Measures.percentile(p.ms(), 95), Arrays.stream(p.ms()).max().orElse(0),
                    p.meanPostings(), p.identical()));
            latMd.append(String.format(Locale.ROOT, "| %d%% | %s | %.2f | %.2f | %.2f | %,.0f | %d / %d |%n",
                    Math.round(p.fraction() * 100), p.searcher(), Measures.median(p.ms()),
                    Measures.percentile(p.ms(), 95), Arrays.stream(p.ms()).max().orElse(0),
                    p.meanPostings(), p.identical(), p.compared()));
        }

        StringBuilder b = header("E5 - how it scales",
                String.format(Locale.ROOT, "bench e5 %s %s %s --fractions %s --per-stratum %d --seed %d --k %d%s",
                        input, workDir, outDir, join(fs), perStratum, seed, k, keep ? " --keep" : ""),
                start);
        b.append(String.format(Locale.ROOT, """
                **Goal.** how indexing time, index size and query latency grow with the \
                collection, and how MergeList compares with the two other ways of answering the \
                same query: Lucene's `BooleanQuery` (every matching column collected) and the \
                brute force (every column compared with Q).

                **Dataset.** indices built with `jts index --fraction F --seed 42` on %s of the \
                %s tables (nested: the 10%% is inside the 25%%, and so on). Workload: %d columns \
                per stratum of |Q| (1-5, 6-20, 21-100, more than 100) drawn with seed %d from the \
                smallest index, so the same %d queries (own table excluded, k = %d) exist in every \
                index. Brute force on the smallest fraction only (its columns are held in memory).

                **Metric.** as in E4: warm-up, %d repetitions in random order, median per query, \
                then median and p95 over the queries. Reading the archive (gzip + JSON, the same \
                for every fraction because every table must be read to draw it) is measured \
                apart from indexing. Index sizes are on disk. Each index is deleted after its \
                measures.

                ## Building the index

                """, join(fs), input, perStratum, seed, qs == null ? 0 : qs.size(), k, REPS));
        b.append(buildMd).append("\n## Query latency\n\n").append(latMd).append('\n');
        b.append("Per-query numbers: `e5-queries.csv`; build: `e5-build.csv`; summary: `e5-summary.csv`.\n");
        write(outDir.resolve("e5.md"), b.toString());
        write(outDir.resolve("e5-build.csv"), String.join("\n", build) + "\n");
        write(outDir.resolve("e5-summary.csv"), String.join("\n", summary) + "\n");
        write(outDir.resolve("e5-queries.csv"), String.join("\n", perQuery) + "\n");
        System.out.println(b);
    }

    private static void addRows(List<String> out, double f, String searcher,
                                List<Workload.Query> qs, Run run, Run ml) {
        for (int i = 0; i < qs.size(); i++) {
            Workload.Query q = qs.get(i);
            StringBuilder row = new StringBuilder(String.format(Locale.ROOT, "%s,%s,%s,%s,%d,%d", f,
                    csvField(searcher), csvField(q.key()), Workload.LABEL[q.stratum()],
                    q.values().size(), ml.stats().get(i).postingsRead()));
            for (int r = 0; r < run.nanos()[i].length; r++) {
                row.append(String.format(Locale.ROOT, ",%.4f", run.nanos()[i][r] / 1e6));
            }
            out.add(row.append(String.format(Locale.ROOT, ",%.4f", run.medianMs(i))).toString());
        }
    }

    // ------------------------------------------------------------------ helpers

    static String csvField(String s) {
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    /** Text safe inside a Markdown table cell. */
    private static String md(String s) {
        String t = s.replace("|", "\\|").replace("\n", " ").replace("\r", " ");
        return t.length() > 60 ? t.substring(0, 57) + "..." : t;
    }

    private static String join(double[] fs) {
        StringBuilder b = new StringBuilder();
        for (double f : fs) {
            b.append(b.isEmpty() ? "" : ",").append(f);
        }
        return b.toString();
    }

    /** {@code jts bench e4|e5 ...}: see the class comment. */
    public static void main(String[] args) throws IOException {
        Locale.setDefault(Locale.ROOT);
        if (args.length == 0) {
            System.out.println("""
                    Usage: jts bench e4 [indexDir=index/full] [outDir=results/efficiency] [--per-stratum 200] [--seed 42] [--k 10]
                           jts bench e5 [input=data/raw/tables.tar.gz] [workDir=index] [outDir] [--fractions 0.1,0.25,0.5,1] [--per-stratum 50] [--seed 42] [--k 10] [--keep]""");
            return;
        }
        List<String> pos = new ArrayList<>();
        long seed = 42;
        int k = 10;
        Integer perStratum = null;
        double[] fractions = {0.1, 0.25, 0.5, 1.0};
        boolean keep = false;
        for (int a = 1; a < args.length; a++) {
            switch (args[a]) {
                case "--seed" -> seed = Long.parseLong(args[++a]);
                case "--k" -> k = Integer.parseInt(args[++a]);
                case "--per-stratum" -> perStratum = Integer.parseInt(args[++a]);
                case "--fractions" -> fractions = Arrays.stream(args[++a].split(","))
                        .mapToDouble(Double::parseDouble).toArray();
                case "--keep" -> keep = true;
                default -> pos.add(args[a]);
            }
        }
        String out = Path.of("results", "efficiency").toString();
        System.out.println("Machine: " + machine());
        switch (args[0]) {
            case "e4" -> e4(Path.of(arg(pos, 0, "index/full")), Path.of(arg(pos, 1, out)),
                    perStratum == null ? 200 : perStratum, seed, k);
            case "e5" -> e5(Path.of(arg(pos, 0, "data/raw/tables.tar.gz")), Path.of(arg(pos, 1, "index")),
                    Path.of(arg(pos, 2, out)), fractions, perStratum == null ? 50 : perStratum, seed,
                    k, keep);
            default -> throw new IllegalArgumentException("Unknown experiment " + args[0]);
        }
    }

    private static String arg(List<String> pos, int i, String dflt) {
        return i < pos.size() ? pos.get(i) : dflt;
    }

    private EfficiencyExperiments() {
    }
}
