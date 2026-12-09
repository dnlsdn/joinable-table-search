package it.uniroma3.jts.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.uniroma3.jts.data.TableReader;
import it.uniroma3.jts.index.ColumnIndexer;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;
import it.uniroma3.jts.verify.ToyCases;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code jts query} on the index of {@code data/toy}, against answers that do not come from the
 * command: the top k computed by hand in {@code data/toy/expected.json} (D2), and header, page
 * and |X| of every printed column as {@code TableReader} reads them from the CSV files.
 */
class QueryCommandTest {

    @TempDir
    static Path dir;

    static Path index;
    /** Every toy column, read from the CSV files without the index. */
    static final Map<String, Column> COLUMNS = new HashMap<>();
    static final Map<String, String> PAGES = new HashMap<>();

    @BeforeAll
    static void buildIndex() throws IOException {
        index = dir.resolve("toy");
        try (TableReader r = TableReader.open(Path.of("data", "toy"))) {
            ColumnIndexer.build(r, index, 1.0, 42);
        }
        try (TableReader r = TableReader.open(Path.of("data", "toy"))) {
            for (Table t : r) {
                PAGES.put(t.id(), t.page());
                t.columns().forEach(c -> COLUMNS.put(c.key(), c));
            }
        }
    }

    /** Output and exit code of one run. */
    record Run(int code, List<String> comments, List<String[]> rows) {
    }

    static Run run(String... args) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int code;
        try (PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            code = QueryCommand.run(args, out);
        }
        List<String> comments = new ArrayList<>();
        List<String[]> rows = new ArrayList<>();
        boolean header = false;
        for (String line : bytes.toString(StandardCharsets.UTF_8).split("\\R")) {
            if (line.startsWith("#")) {
                comments.add(line);
            } else if (line.equals("rank\toverlap\tsize\tcolumn\theader\tpage")) {
                header = true;
            } else if (header) {
                rows.add(line.split("\t", -1));
            } else {
                comments.add(line);
            }
        }
        return new Run(code, comments, rows);
    }

    /** The printed top k as JoinResults, after checking rank and the other fields of each row. */
    static List<JoinResult> results(Run run) {
        List<JoinResult> out = new ArrayList<>();
        for (String[] row : run.rows()) {
            assertEquals(6, row.length, "six tab-separated fields: " + String.join("|", row));
            assertEquals(out.size() + 1, Integer.parseInt(row[0]), "rank");
            Column c = COLUMNS.get(row[3]);
            assertNotNull(c, "printed column exists in data/toy: " + row[3]);
            assertEquals(c.values().size(), Integer.parseInt(row[2]), "size of " + row[3]);
            assertEquals(c.header(), row[4], "header of " + row[3]);
            assertEquals(PAGES.get(c.tableId()), row[5], "page of " + row[3]);
            out.add(new JoinResult(row[3], Integer.parseInt(row[1])));
        }
        return out;
    }

    static String stats(Run run) {
        return run.comments().stream().filter(l -> l.startsWith("# stats:")).findFirst()
                .orElseThrow();
    }

    @Test
    void columnQueriesGiveTheHandMadeAnswers() throws IOException {
        int checked = 0;
        for (ToyCases.Case c : ToyCases.load()) {
            if (c.column() == null || c.values().isEmpty()) {
                continue;
            }
            String table = c.column().substring(0, c.column().lastIndexOf('#'));
            assertEquals(table, c.exclude(), c.id() + ": a column query excludes its own table");
            Run run = run(index.toString(), "--column", c.column(), "--k", String.valueOf(c.k()));
            assertEquals(0, run.code(), c.id());
            assertEquals(c.expected(), results(run), c.id());
            assertTrue(stats(run).startsWith("# stats: queryValues=" + c.values().size() + " "),
                    c.id() + ": the query is the set X of the column");
            checked++;
        }
        assertEquals(5, checked, "D1, D2, E1, F1, H1");
    }

    @Test
    void valueQueriesGiveTheHandMadeAnswersAndStats() throws IOException {
        int checked = 0;
        for (ToyCases.Case c : ToyCases.load()) {
            if (c.column() != null || c.exclude() != null) {
                continue;
            }
            Run run = run(index.toString(), "--values", String.join("|", c.values()),
                    "--k", String.valueOf(c.k()));
            assertEquals(0, run.code(), c.id());
            assertEquals(c.expected(), results(run), c.id());
            ToyCases.Stats s = c.stats();
            assertEquals(String.format("# stats: queryValues=%d listsRead=%d postingsRead=%d "
                            + "candidates=%d", s.queryValues(), s.listsRead(), s.postingsRead(),
                    s.candidates()), stats(run), c.id());
            checked++;
        }
        assertTrue(checked >= 10, "value cases checked: " + checked);
    }

    @Test
    void valuesAreNormalizedLikeTheCells() throws IOException {
        // slide example, k = 4 (case A4), written with case, spaces, placeholders, empty pieces
        Run run = run(index.toString(), "--values", "  ROMA |La   Spezia|milano|Vienna|-||n/a",
                "--k", "4");
        assertEquals(0, run.code());
        assertEquals(List.of(new JoinResult("slide-x01#0", 3), new JoinResult("slide-x73#0", 3),
                new JoinResult("slide-x11#0", 2), new JoinResult("slide-x45#0", 2)), results(run));
        assertEquals("# stats: queryValues=4 listsRead=3 postingsRead=24 candidates=18",
                stats(run));

        assertEquals(Set.of("roma", "la spezia"), QueryCommand.parseValues("Roma|ROMA| roma |"
                + "-|—||TBA|La Spezia"));
        assertEquals(Set.of(), QueryCommand.parseValues(""));
    }

    @Test
    void columnWithoutValuesIsRefused() throws IOException {
        // case E2: every cell of nulls-c#0 is a placeholder, so the column (and its table,
        // which has no other column) is not in the index
        Run run = run(index.toString(), "--column", "nulls-c#0");
        assertEquals(2, run.code());
        assertTrue(run.comments().get(0).contains("not in the index"), run.comments().get(0));
        assertTrue(run.rows().isEmpty());
    }

    @Test
    void badArgumentsAreRefused() throws IOException {
        String idx = index.toString();
        for (String[] args : List.of(
                new String[] {idx},
                new String[] {idx, "--k", "3"},
                new String[] {idx, "--column", "ex1#0", "--values", "roma"},
                new String[] {idx, "--values", "roma", "--k", "0"},
                new String[] {idx, "--values", "roma", "--k", "ten"},
                new String[] {idx, "--values", "roma", "--x", "1"},
                new String[] {idx, "--column", "ex1#99"},
                new String[] {idx, "--column", "no-such-table#0"},
                new String[] {idx, "--column", "ex1"},
                new String[] {dir.resolve("missing").toString(), "--values", "roma"})) {
            Run run = run(args);
            assertEquals(2, run.code(), String.join(" ", args));
            assertTrue(run.rows().isEmpty(), String.join(" ", args));
        }
    }

    @Test
    void headerAndPageStayOnOneLine() {
        assertEquals("a b c", QueryCommand.oneLine("a\tb\r\nc"));
        assertEquals("", QueryCommand.oneLine(null));
        assertFalse(QueryCommand.oneLine("x\ny").contains("\n"));
    }
}
