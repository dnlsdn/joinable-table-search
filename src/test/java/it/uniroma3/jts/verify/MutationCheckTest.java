package it.uniroma3.jts.verify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.uniroma3.jts.index.ColumnIndexer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Mutation check of E2 (step D4): the comparison of E2, with the same queries, run on broken
 * copies of MergeList ({@link MergeListMutant}). The faithful copy must agree with the brute
 * force; every broken copy must be caught (at least one wrong list). This shows that E2's
 * "all identical" means something: the harness can see these bugs.
 *
 * <p>Report for the slides: {@code ./mvnw -q test -Dtest=MutationCheckTest
 * -Djts.report=results/correctness} writes {@code e2-mutation.md}.
 */
class MutationCheckTest {

    @TempDir
    Path dir;

    @Test
    void everyBrokenCopyIsCaught() throws IOException {
        long start = System.nanoTime();
        Path sample = Path.of("data", "sample", "tables-sample.jsonl.gz");
        CorrectnessExperiments.E2Data d = CorrectnessExperiments.e2Data(sample, 1000, 1000, 42);
        ColumnIndexer.build(d.tables().iterator(), dir.resolve("index"), 1.0, 42);
        List<Agreement.Query> queries = new ArrayList<>(d.columnQueries());
        queries.addAll(d.syntheticQueries());
        List<Agreement.Answer> ref = Agreement.reference(queries, CorrectnessExperiments.K_MAX,
                new BruteForceSearcher(d.tables()));

        StringBuilder rows = new StringBuilder();
        for (MergeListMutant.Fault f : MergeListMutant.Fault.values()) {
            Agreement.Tally t;
            try (MergeListMutant m = new MergeListMutant(dir.resolve("index"), f)) {
                t = Agreement.compare(f.name(), queries, ref, CorrectnessExperiments.KS, m,
                        Agreement.Counters.ALL);
            }
            long wrongLists = t.comparisons - t.identicalLists;
            long wrongCounters = t.comparisons - t.identicalCounters;
            String example = t.mismatches.stream().filter(m -> m.what().equals("list"))
                    .findFirst().map(m -> String.format("%s, k = %d: expected %s; got %s",
                            m.queryId(), m.k(), m.expected(), m.actual())).orElse("-");
            if (f == MergeListMutant.Fault.NONE) {
                assertEquals(0, t.mismatchCount, "the faithful copy must agree");
            } else {
                assertTrue(wrongLists > 0, f + " not caught by the lists");
            }
            rows.append(String.format(Locale.ROOT, "| %s | %s | %,d | %,d | %,d | %s |%n",
                    f.description, f == MergeListMutant.Fault.NONE ? "passes (as it must)"
                            : "**caught**", wrongLists, wrongCounters,
                    queries.size() - t.identicalQueries,
                    example.replace("|", "\\|")));
        }

        String out = System.getProperty("jts.report");
        if (out != null && !out.isBlank()) {
            StringBuilder b = CorrectnessExperiments.header(
                    "E2 - mutation check: can the comparison see bugs?",
                    "./mvnw -q test -Dtest=MutationCheckTest -Djts.report=" + out, start);
            b.append(String.format(Locale.ROOT, """
                    **Goal.** show that E2's "all identical" is meaningful: the same comparison \
                    (same %,d queries, k in {1, 5, 10, 50}, %,d comparisons per searcher, \
                    reference = brute force) is run on copies of MergeList, each with one \
                    deliberate bug. The faithful copy must pass, every broken copy must fail.

                    **Copies.** `src/test/java/.../verify/MergeListMutant.java`: a copy of \
                    `MergeListSearcher` (commit 1d01fed) with one switch per bug; test code \
                    only, never in the jar.

                    | Copy | Outcome | Comparisons with a wrong list | With wrong counters | Queries caught (of %,d) | First wrong list |
                    |---|---|---|---|---|---|
                    """, queries.size(), queries.size() * CorrectnessExperiments.KS.length, queries.size()));
            b.append(rows).append("\n");
            b.append("""
                    Reading: the bugs that change the answer often (stopping a list early, \
                    counting a value twice, forgetting the exclusion) are caught on many \
                    queries; the subtle ones only on the queries that reach them (a tie at the \
                    k-th place, a k-th count shared with a lower group), which is why E2 mixes \
                    four values of k and synthetic queries built to produce ties.
                    """);
            CorrectnessExperiments.write(Path.of(out).resolve("e2-mutation.md"), b.toString());
        }
    }
}
