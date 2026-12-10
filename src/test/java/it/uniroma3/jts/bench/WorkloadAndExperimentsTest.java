package it.uniroma3.jts.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.uniroma3.jts.data.TableReader;
import it.uniroma3.jts.index.ColumnIndexer;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;
import it.uniroma3.jts.search.MergeListSearcher;
import it.uniroma3.jts.verify.BruteForceSearcher;
import it.uniroma3.jts.verify.CorrectnessExperiments;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Step D5: the workload of E4-E5 is what it claims to be (strata, values, determinism), the
 * timing harness records the searcher's real answers, and both experiments run end to end on
 * the sample, where every searcher must return the same top-k.
 */
class WorkloadAndExperimentsTest {

    static final Path SAMPLE = Path.of("data", "sample", "tables-sample.jsonl.gz");

    @TempDir
    static Path dir;

    private static Path sampleIndex;
    /** key -> indexable values of every column of the sample, read with TableReader. */
    private static final Map<String, Set<String>> COLUMNS = new HashMap<>();

    @BeforeAll
    static void buildSampleIndex() throws IOException {
        sampleIndex = dir.resolve("sample");
        try (TableReader r = TableReader.open(SAMPLE)) {
            ColumnIndexer.build(r, sampleIndex, 1.0, 42);
        }
        try (TableReader r = TableReader.open(SAMPLE)) {
            while (r.hasNext()) {
                Table t = r.next();
                for (Column c : t.columns()) {
                    Set<String> v = CorrectnessExperiments.indexable(c.values());
                    if (!v.isEmpty()) {
                        COLUMNS.put(c.key(), v);
                    }
                }
            }
        }
    }

    @Test
    void strataBoundaries() {
        assertEquals(0, Workload.stratum(1));
        assertEquals(0, Workload.stratum(5));
        assertEquals(1, Workload.stratum(6));
        assertEquals(1, Workload.stratum(20));
        assertEquals(2, Workload.stratum(21));
        assertEquals(2, Workload.stratum(100));
        assertEquals(3, Workload.stratum(101));
        assertEquals(3, Workload.stratum(5000));
        assertThrows(IllegalArgumentException.class, () -> Workload.stratum(0));
    }

    @Test
    void workloadIsStratifiedDeterministicAndHasTheReadersValues() throws IOException {
        int per = 40;
        List<Workload.Query> qs = Workload.draw(sampleIndex, per, 42);
        // how many columns each stratum holds, counted from the reader (not from the index)
        int[] available = new int[4];
        for (Set<String> v : COLUMNS.values()) {
            available[Workload.stratum(v.size())]++;
        }
        int[] got = new int[4];
        Set<String> keys = new HashSet<>();
        for (Workload.Query q : qs) {
            got[q.stratum()]++;
            assertTrue(keys.add(q.key()), "drawn twice: " + q.key());
            assertEquals(COLUMNS.get(q.key()), q.values(), q.key());
            assertEquals(Workload.stratum(q.values().size()), q.stratum());
            assertTrue(q.key().startsWith(q.tableId() + "#"));
        }
        for (int s = 0; s < 4; s++) {
            assertEquals(Math.min(per, available[s]), got[s], "stratum " + s);
        }
        assertTrue(available[3] > 0, "the sample has columns with more than 100 values");
        assertEquals(qs, Workload.draw(sampleIndex, per, 42));
        assertFalse(qs.equals(Workload.draw(sampleIndex, per, 43)));
    }

    @Test
    void timingHarnessKeepsTheSearchersAnswers() throws IOException {
        List<Workload.Query> qs = Workload.draw(sampleIndex, 10, 7);
        BruteForceSearcher bf = BruteForceSearcher.load(SAMPLE);
        try (MergeListSearcher ml = MergeListSearcher.open(sampleIndex)) {
            EfficiencyExperiments.Run run = EfficiencyExperiments.time(ml, qs, 10, 3, 7);
            for (int i = 0; i < qs.size(); i++) {
                Workload.Query q = qs.get(i);
                assertEquals(bf.search(q.values(), 10, q.tableId()), run.answers().get(i));
                assertEquals(3, run.nanos()[i].length);
                for (long t : run.nanos()[i]) {
                    assertTrue(t > 0);
                }
                assertEquals(q.values().size(), run.stats().get(i).queryValues());
            }
        }
    }

    @Test
    void fractionFilterKeepsTheTablesOfTheIndex() throws IOException {
        Path idx = dir.resolve("half");
        ColumnIndexer.Summary s;
        try (TableReader r = TableReader.open(SAMPLE)) {
            s = ColumnIndexer.build(r, idx, 0.5, 42);
        }
        Set<String> kept = new HashSet<>();
        try (TableReader r = TableReader.open(SAMPLE)) {
            for (Table t : EfficiencyExperiments.fractionOf(r, 0.5, 42)) {
                kept.add(t.id());
            }
        }
        assertEquals(s.tablesKept(), kept.size());
        try (MergeListSearcher ml = MergeListSearcher.open(idx)) {
            BruteForceSearcher bf;
            try (TableReader r = TableReader.open(SAMPLE)) {
                bf = new BruteForceSearcher(EfficiencyExperiments.fractionOf(r, 0.5, 42));
            }
            assertEquals(ml.columns(), bf.columns());
        }
    }

    @Test
    void e4AndE5RunOnTheSampleAndAllSearchersAgree() throws IOException {
        Path out = dir.resolve("out");
        EfficiencyExperiments.e4(sampleIndex, out, 15, 42, 10);
        List<String> q4 = Files.readAllLines(out.resolve("e4-queries.csv"), StandardCharsets.UTF_8);
        assertEquals(1 + 60, q4.size());
        assertEquals(5, Files.readAllLines(out.resolve("e4-strata.csv")).size());
        assertTrue(Files.readString(out.resolve("e4.md")).contains("R²"));

        Path work = dir.resolve("work");
        EfficiencyExperiments.e5(SAMPLE, work, out, new double[]{1.0, 0.5}, 10, 42, 10, false);
        List<String> sum = Files.readAllLines(out.resolve("e5-summary.csv"));
        // 0.5: MergeList, BooleanQuery, brute force; 1.0: MergeList, BooleanQuery
        assertEquals(1 + 5, sum.size());
        for (String row : sum.subList(1, sum.size())) {
            String[] f = row.split(",");
            assertEquals(f[2], f[7], "same top-k as MergeList: " + row);
        }
        assertEquals(1 + 2, Files.readAllLines(out.resolve("e5-build.csv")).size());
        int queries = Integer.parseInt(sum.get(1).split(",")[2]);
        assertTrue(queries >= 35, "about 10 per stratum: " + queries);
        assertEquals(1 + 5 * queries, Files.readAllLines(out.resolve("e5-queries.csv")).size());
        assertFalse(Files.exists(work.resolve("e5-50")), "index deleted after its measures");
        assertFalse(Files.exists(work.resolve("e5-100")));
    }
}
