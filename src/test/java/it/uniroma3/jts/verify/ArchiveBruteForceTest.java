package it.uniroma3.jts.verify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.uniroma3.jts.data.TableReader;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The one-pass brute force of E3 gives, for many queries at once, the same top-k and the same
 * counters as the in-memory brute force (itself checked against the hand-made answers in
 * {@code OraclesTest}): on all the toy cases and toy columns, and on the E2 queries of the
 * sample.
 */
class ArchiveBruteForceTest {

    private static void same(List<Table> tables, List<Agreement.Query> queries, int kMax)
            throws IOException {
        List<Agreement.Answer> oneByOne = Agreement.reference(queries, kMax,
                new BruteForceSearcher(tables));
        List<Agreement.Answer> onePass = ArchiveBruteForce.run(tables.iterator(), queries, kMax);
        assertEquals(queries.size(), onePass.size());
        for (int i = 0; i < queries.size(); i++) {
            String id = queries.get(i).id();
            assertEquals(oneByOne.get(i).top(), onePass.get(i).top(), id);
            assertEquals(Agreement.counters(oneByOne.get(i).stats(), Agreement.Counters.ALL),
                    Agreement.counters(onePass.get(i).stats(), Agreement.Counters.ALL), id);
        }
    }

    private static List<Table> read(Path p) throws IOException {
        List<Table> tables = new ArrayList<>();
        try (TableReader r = TableReader.open(p)) {
            r.forEachRemaining(tables::add);
        }
        return tables;
    }

    @Test
    void toyCasesAndColumns() throws IOException {
        List<Table> toy = read(Path.of("data", "toy"));
        List<Agreement.Query> queries = new ArrayList<>();
        for (ToyCases.Case c : ToyCases.load()) {
            queries.add(new Agreement.Query(c.id(), c.values(), c.exclude()));
        }
        for (Column c : CorrectnessExperiments.indexedColumns(toy)) {
            queries.add(new Agreement.Query(c.key(), c.values(), c.tableId()));
            queries.add(new Agreement.Query(c.key() + "-noexcl", c.values(), null));
        }
        for (int k : new int[]{1, 3, 50}) {
            same(toy, queries, k);
        }
        // the hand-made answers directly, too
        List<Agreement.Answer> a = ArchiveBruteForce.run(toy.iterator(), queries, 50);
        List<ToyCases.Case> cases = ToyCases.load();
        for (int i = 0; i < cases.size(); i++) {
            ToyCases.Case c = cases.get(i);
            assertEquals(c.expected(), a.get(i).top(c.k()), c.id());
        }
    }

    @Test
    void sampleQueries() throws IOException {
        CorrectnessExperiments.E2Data d = CorrectnessExperiments.e2Data(
                Path.of("data", "sample", "tables-sample.jsonl.gz"), 300, 300, 7);
        List<Agreement.Query> queries = new ArrayList<>(d.columnQueries());
        queries.addAll(d.syntheticQueries());
        same(d.tables(), queries, 50);
        assertTrue(queries.size() == 600);
    }
}
