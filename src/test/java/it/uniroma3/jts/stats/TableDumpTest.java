package it.uniroma3.jts.stats;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import it.uniroma3.jts.data.TableReader;
import it.uniroma3.jts.index.ColumnIndexer;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code jts dump} on the index of {@code data/toy}: the tables written must be, field by field,
 * the tables {@code TableReader} reads from the CSV files (without the index), in the order of
 * the ids file; a column key is accepted, a duplicate is written once, an unknown id is skipped.
 */
class TableDumpTest {

    @TempDir
    Path dir;

    @Test
    void dumpsTheListedTablesAsTheReaderReadsThem() throws IOException {
        Path index = dir.resolve("toy");
        List<Table> toy = new ArrayList<>();
        try (TableReader r = TableReader.open(Path.of("data", "toy"))) {
            ColumnIndexer.build(r, index, 1.0, 42);
        }
        try (TableReader r = TableReader.open(Path.of("data", "toy"))) {
            r.forEach(toy::add);
        }
        Table a = toy.get(2);
        Table b = toy.get(0);
        Path ids = dir.resolve("ids.txt");
        Files.writeString(ids, a.id() + "#1\n\nno-such-table\n" + b.id() + "\n" + a.id() + "#0\n",
                StandardCharsets.UTF_8);
        Path target = dir.resolve("out.jsonl");

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int code;
        try (PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            code = TableDump.run(new String[] {index.toString(), ids.toString(), target.toString()}, out);
        }
        assertEquals(0, code);
        assertEquals("tables written: 2, not found: 1", bytes.toString(StandardCharsets.UTF_8).strip());

        List<String> lines = Files.readAllLines(target, StandardCharsets.UTF_8);
        assertEquals(2, lines.size());
        check(a, lines.get(0));
        check(b, lines.get(1));
    }

    @Test
    void wrongArgumentsPrintTheUsage() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int code;
        try (PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            code = TableDump.run(new String[] {"only-one"}, out);
        }
        assertEquals(2, code);
        assertEquals(TableDump.USAGE, bytes.toString(StandardCharsets.UTF_8).strip());
    }

    private static void check(Table expected, String line) throws IOException {
        JsonNode t = new ObjectMapper().readTree(line);
        assertEquals(expected.id(), t.get("id").asText());
        assertEquals(expected.page(), t.get("page").asText());
        assertEquals(expected.rows(), t.get("rows").asInt());
        assertEquals(expected.headerRows(), t.get("headerRows").asInt());
        assertEquals(expected.keyColumn(), t.get("keyColumn").asInt());
        JsonNode columns = t.get("columns");
        assertEquals(expected.columnCount(), columns.size());
        for (int i = 0; i < columns.size(); i++) {
            Column c = expected.columns().get(i);
            JsonNode n = columns.get(i);
            assertEquals(c.index(), n.get("index").asInt());
            assertEquals(c.header(), n.get("header").asText());
            List<String> cells = new ArrayList<>();
            n.get("cells").forEach(x -> cells.add(x.asText()));
            assertEquals(c.cells(), cells);
        }
    }
}
