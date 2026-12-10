package it.uniroma3.jts.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.zip.GZIPOutputStream;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The reader on tables written here in the three formats. For the archive, a small .tar.gz is
 * built in the test with the same layout as the real one (gzip, tar, one JSON table per line),
 * so the whole path is exercised: decompression, tar entries, streaming JSON, grid.
 */
class TableReaderTest {

    @TempDir
    Path dir;

    /** One cell of the original format, with the fields the reader must skip. */
    private static String cell(int row, int col, Object header, String text) {
        String h = header instanceof String ? "\"" + header + "\"" : String.valueOf(header);
        return "{\"className\":\"x\",\"innerHTML\":\"<b>" + text + "</b>\",\"isHeader\":" + h
                + ",\"type\":\"TEXT\",\"Coordinates\":{\"row\":" + row + ",\"column\":" + col
                + "},\"cleanedText\":\"" + text + "\",\"Rows\":[{\"Title\":\"t\",\"Href\":\"h\"}]}";
    }

    private static String table(String oid, String page, int maxRow, int maxCol, int key,
                                boolean headersCleaned, List<String> cells) {
        return "{\"_id\":{\"$oid\":\"" + oid + "\"},\"className\":\"x\",\"id\":\"http://x\","
                + "\"cells\":[" + String.join(",", cells) + "],\"beginIndex\":\"1\","
                + "\"referenceContext\":\"" + page + "\",\"classe\":\"wikitable\","
                + "\"maxDimensions\":{\"row\":" + maxRow + ",\"column\":" + maxCol + "},"
                + (headersCleaned ? "\"headersCleaned\":[\"b\",\"a\"]," : "")
                + "\"keyColumn\":" + key + "}";
    }

    private Path archive(String... lines) throws IOException {
        Path p = dir.resolve("tables.tar.gz");
        try (OutputStream os = new GZIPOutputStream(Files.newOutputStream(p));
             TarArchiveOutputStream tar = new TarArchiveOutputStream(os)) {
            // a macOS metadata file, as created by tar on a Mac: must be skipped
            byte[] junk = "not json".getBytes(StandardCharsets.UTF_8);
            TarArchiveEntry meta = new TarArchiveEntry("._tables.json");
            meta.setSize(junk.length);
            tar.putArchiveEntry(meta);
            tar.write(junk);
            tar.closeArchiveEntry();
            byte[] data = (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8);
            TarArchiveEntry e = new TarArchiveEntry("tables.json");
            e.setSize(data.length);
            tar.putArchiveEntry(e);
            tar.write(data);
            tar.closeArchiveEntry();
        }
        return p;
    }

    private static List<Table> readAll(TableReader r) {
        List<Table> out = new ArrayList<>();
        r.forEach(out::add);
        return out;
    }

    /**
     * Table A, 4 rows x 3 columns (maxDimensions 3, 2), cells given out of order:
     * <pre>
     *   row 0: *City     *Country  *Pop        (all header: header row)
     *   row 1: *Italy    Roma      2.8         (row header "Italy" stays data)
     *   row 2: Milano    (hole)    1.4
     *   row 3: *Total    *-        *4.2        (all header, but after data: stays data)
     * </pre>
     * Table B, 2 rows x 3 columns, no header row, isHeader as strings, column 2 a copy of
     * column 1 (dropped), keyColumn -1, no headersCleaned.
     */
    @Test
    void archiveGridHeaderRowsHolesDuplicates() throws IOException {
        String a = table("aaaaaaaaaaaaaaaaaaaaaaaa", "Cities", 3, 2, 0, true, List.of(
                cell(1, 1, false, "Roma"), cell(0, 0, true, "City"), cell(0, 1, true, "Country"),
                cell(0, 2, true, "Pop"), cell(1, 0, true, "Italy"), cell(1, 2, false, "2.8"),
                cell(2, 0, false, "Milano"), cell(2, 2, false, "1.4"),
                cell(3, 0, true, "Total"), cell(3, 1, true, "-"), cell(3, 2, true, "4.2")));
        String b = table("bbbbbbbbbbbbbbbbbbbbbbbb", "Pairs", 1, 2, -1, false, List.of(
                cell(0, 0, "false", "x"), cell(0, 1, "false", "Same"), cell(0, 2, "false", "Same"),
                cell(1, 0, "true", "y"), cell(1, 1, "false", "same "),
                cell(1, 2, "false", "same ")));
        List<Table> tables;
        ReadStats stats;
        try (TableReader r = TableReader.open(archive(a, b))) {
            tables = readAll(r);
            stats = r.stats();
        }
        assertEquals(2, tables.size());

        Table ta = tables.get(0);
        assertEquals("aaaaaaaaaaaaaaaaaaaaaaaa", ta.id());
        assertEquals("Cities", ta.page());
        assertEquals(4, ta.rows());
        assertEquals(1, ta.headerRows());
        assertEquals(0, ta.keyColumn());
        assertEquals(3, ta.columnCount());
        Column city = ta.columns().get(0);
        assertEquals("City", city.header());
        assertEquals(List.of("Italy", "Milano", "Total"), city.cells());
        assertEquals(Set.of("italy", "milano", "total"), city.values());
        assertEquals("aaaaaaaaaaaaaaaaaaaaaaaa#0", city.key());
        Column country = ta.columns().get(1);
        assertEquals(List.of("Roma", "", "-"), country.cells()); // hole -> "", "-" kept as text
        assertEquals(Set.of("roma"), country.values());          // "" and "-" are null values
        assertEquals(List.of("2.8", "1.4", "4.2"), ta.columns().get(2).cells());

        Table tb = tables.get(1);
        assertEquals(2, tb.rows());
        assertEquals(0, tb.headerRows());
        assertEquals(-1, tb.keyColumn());
        assertEquals(2, tb.columnCount(), "the copy of column 1 is dropped");
        assertEquals(List.of("x", "y"), tb.columns().get(0).cells());
        assertEquals("", tb.columns().get(1).header());
        assertEquals(List.of("Same", "same "), tb.columns().get(1).cells());
        assertEquals(Set.of("same"), tb.columns().get(1).values());
        assertEquals(1, tb.columns().get(1).index());

        assertEquals(2, stats.tables);
        assertEquals(17, stats.cells);
        assertEquals(1, stats.holes);
        assertEquals(1, stats.tablesWithHoles);
        assertEquals(6, stats.headerFlagsAsString);
        assertEquals(1, stats.tablesWithoutKeyColumn);
        assertEquals(1, stats.tablesWithoutHeaderRow);
        assertEquals(1, stats.headerRowsAfterData);
        assertEquals(5, stats.headerCellsInData);  // Italy, Total, -, 4.2, y
        assertEquals(1, stats.tablesWithoutHeadersCleaned);
        assertEquals(1, stats.duplicateColumns);
        assertEquals(5, stats.columns);
    }

    /**
     * Two header rows: a spanning header copied over both rows is written once, a two-level
     * header is joined with " / "; the figure space and the non-breaking space around a header
     * are trimmed (found on real data by verify_sample.py). Duplicate coordinates keep the first cell; a cell beyond
     * maxDimensions enlarges the grid.
     */
    /**
     * Issue #11: the key column is numbered like the kept columns. Three tables of 2 rows x 4
     * columns where column 1 is a copy of column 0 (dropped), so the kept columns are
     * 0 = old 0, 1 = old 2, 2 = old 3:
     * key 2 becomes 1; key 1 (the copy itself) becomes 0 (the kept identical column);
     * key 7 (outside the grid) becomes -1.
     */
    @Test
    void keyColumnRenumberedAfterDroppedCopies() throws IOException {
        List<Table> tables = new ArrayList<>();
        String[] ids = {"c1", "c2", "c3"};
        int[] keys = {2, 1, 7};
        String[] lines = new String[3];
        for (int t = 0; t < 3; t++) {
            lines[t] = table(ids[t].repeat(12), "Copies", 1, 3, keys[t], false, List.of(
                    cell(0, 0, true, "Name"), cell(0, 1, true, "Name"),
                    cell(0, 2, true, "Club"), cell(0, 3, true, "Year"),
                    cell(1, 0, false, "Rossi"), cell(1, 1, false, "Rossi"),
                    cell(1, 2, false, "Roma"), cell(1, 3, false, "2001")));
        }
        try (TableReader r = TableReader.open(archive(lines))) {
            r.forEach(tables::add);
        }
        assertEquals(3, tables.get(0).columnCount());
        assertEquals(1, tables.get(0).keyColumn());
        assertEquals("Club", tables.get(0).columns().get(tables.get(0).keyColumn()).header());
        assertEquals(0, tables.get(1).keyColumn());
        assertEquals(-1, tables.get(2).keyColumn());
    }

    @Test
    void twoHeaderRowsDuplicateCoordinatesAndOutsideCells() throws IOException {
        String t = table("cccccccccccccccccccccccc", "Medals", 2, 1, 0, true, List.of(
                cell(0, 0, true, "\\u2007Nation\\u00a0"), cell(0, 1, true, "Medals"),
                cell(1, 0, true, "Nation"), cell(1, 1, true, "Gold"),
                cell(2, 0, false, "Italy"), cell(2, 1, false, "10"),
                cell(2, 1, false, "99"),            // duplicate coordinates: ignored
                cell(3, 0, false, "France")));      // row 3 beyond maxDimensions.row = 2
        List<Table> tables;
        ReadStats stats;
        try (TableReader r = TableReader.open(archive(t))) {
            tables = readAll(r);
            stats = r.stats();
        }
        Table m = tables.get(0);
        assertEquals(4, m.rows());
        assertEquals(2, m.headerRows());
        assertEquals("Nation", m.columns().get(0).header());
        assertEquals("Medals / Gold", m.columns().get(1).header());
        assertEquals(List.of("Italy", "France"), m.columns().get(0).cells());
        assertEquals(List.of("10", ""), m.columns().get(1).cells());
        assertEquals(1, stats.duplicateCells);
        assertEquals(1, stats.cellsOutsideDimensions);
        assertEquals(1, stats.holes);
    }

    @Test
    void sampleFormatRoundTrip() throws IOException {
        String a = table("dddddddddddddddddddddddd", "P \\\"quoted\\\", page", 2, 1, 1, true, List.of(
                cell(0, 0, true, "A"), cell(0, 1, true, "B"), cell(1, 0, false, "x\\\\y"),
                cell(1, 1, false, "N/A"), cell(2, 0, false, "\\u00e8"), cell(2, 1, false, "2")));
        List<Table> original;
        try (TableReader r = TableReader.open(archive(a))) {
            original = readAll(r);
        }
        Path sample = dir.resolve("s.jsonl.gz");
        Sampler.write(original, sample);
        List<Table> back;
        try (TableReader r = TableReader.open(sample)) {
            back = readAll(r);
        }
        assertEquals(original, back);
        assertEquals(List.of("x\\y", "\u00E8"), back.get(0).columns().get(0).cells());
        assertEquals(Set.of("2"), back.get(0).columns().get(1).values());
    }

    @Test
    void csvDirectory() throws IOException {
        Path toy = Files.createDirectories(dir.resolve("toy"));
        Files.writeString(toy.resolve("t2.csv"), "City,Note\r\nRoma,\"a, \"\"b\"\"\"\r\nMilano\r\n",
                StandardCharsets.UTF_8);
        Files.writeString(toy.resolve("t1.csv"), "X\n\"multi\nline\"\n", StandardCharsets.UTF_8);
        Files.writeString(toy.resolve("readme.txt"), "ignored", StandardCharsets.UTF_8);
        List<Table> tables;
        try (TableReader r = TableReader.open(toy)) {
            tables = readAll(r);
        }
        assertEquals(2, tables.size());
        Table t1 = tables.get(0);                       // files in name order
        assertEquals("t1", t1.id());
        assertEquals(List.of("multi\nline"), t1.columns().get(0).cells());
        Table t2 = tables.get(1);
        assertEquals(3, t2.rows());
        assertEquals(1, t2.headerRows());
        assertEquals("City", t2.columns().get(0).header());
        assertEquals(List.of("Roma", "Milano"), t2.columns().get(0).cells());
        assertEquals(List.of("a, \"b\"", ""), t2.columns().get(1).cells()); // short row -> ""
        assertEquals("t2#1", t2.columns().get(1).key());
        assertTrue(t2.columns().get(1).values().contains("a, \"b\""));
        assertFalse(t2.columns().get(1).values().contains(""));
    }
}
