package it.uniroma3.jts.stats;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Every number of the three CSV files checked against values computed by hand on three tables
 * written here. The reasoning for each expected row is in the comments.
 */
class StatsExporterTest {

    /**
     * Stand-in for the real Normalizer, so that this test does not depend on its exact rules:
     * trim and lower case; null for "", "-" and "n/a". The tables below only use these cases.
     */
    private static final UnaryOperator<String> NORMALIZE = s -> {
        String v = s.trim().toLowerCase(Locale.ROOT);
        return v.isEmpty() || v.equals("-") || v.equals("n/a") ? null : v;
    };

    @TempDir
    Path out;

    private static Column col(String table, int index, String header, List<String> cells) {
        Set<String> values = new LinkedHashSet<>();
        for (String cell : cells) {
            String v = NORMALIZE.apply(cell);
            if (v != null) {
                values.add(v);
            }
        }
        return new Column(table, index, header, cells, values);
    }

    /*
     * Table a: 4 rows, 1 header row, key column 0.
     *   Country | Pop, millions
     *   Italy   | 59
     *   France  | 68
     *   Italy   | -
     * Table b: 3 rows, no header row, no key column; a page title with double quotes.
     *   1,000   | 1990
     *   (empty) | 1990
     *   Italy   | n/a
     * Table c: 1 row, the header row only: no data cells at all.
     */
    private static List<Table> tables() {
        Table a = new Table("a", "Page A", 4, 1, 0, List.of(
                col("a", 0, "Country", List.of("Italy", "France", "Italy")),
                col("a", 1, "Pop, millions", List.of("59", "68", "-"))));
        Table b = new Table("b", "Page \"B\"", 3, 0, -1, List.of(
                col("b", 0, "", List.of("1,000", "", "Italy")),
                col("b", 1, "Year", List.of("1990", "1990", "n/a"))));
        Table c = new Table("c", "Page C", 1, 1, -1, List.of(
                col("c", 0, "Only header", List.of())));
        return List.of(a, b, c);
    }

    private List<String> lines(String file) throws IOException {
        return Files.readAllLines(out.resolve(file), StandardCharsets.UTF_8);
    }

    @Test
    void tablesCsvMatchesHandCount() throws IOException {
        new StatsExporter(NORMALIZE, false).export(tables(), out);
        assertEquals(List.of(
                "table_id,page,rows,header_rows,data_rows,columns,cells,empty_cells,null_cells,key_column",
                // a: 4 rows - 1 header = 3 data rows; 2 columns -> 6 cells; no "" cell; "-" is null
                "a,Page A,4,1,3,2,6,0,1,0",
                // b: 3 data rows x 2 columns = 6 cells; one "" cell; nulls: "" and "n/a" = 2
                "b,\"Page \"\"B\"\"\",3,0,3,2,6,1,2,-1",
                // c: 1 row, all header: 0 data rows, 0 cells
                "c,Page C,1,1,0,1,0,0,0,-1"),
                lines(StatsExporter.TABLES_CSV));
    }

    @Test
    void columnsCsvMatchesHandCount() throws IOException {
        new StatsExporter(NORMALIZE, false).export(tables(), out);
        assertEquals(List.of(
                "column_key,table_id,index,header,data_cells,empty_cells,null_cells,distinct_values,numeric_share",
                // Italy, France, Italy: distinct {italy, france} = 2; no number among 3 non-null
                "a#0,a,0,Country,3,0,0,2,0.0000",
                // 59, 68, -: one null; distinct {59, 68}; 2 numbers out of 2 non-null
                "a#1,a,1,\"Pop, millions\",3,0,1,2,1.0000",
                // 1,000, "", Italy: one empty (also null); distinct {1,000, italy}; 1 number of 2
                "b#0,b,0,,3,1,1,2,0.5000",
                // 1990, 1990, n/a: one null; distinct {1990}; 2 numbers of 2
                "b#1,b,1,Year,3,0,1,1,1.0000",
                // no data cells: numeric share undefined, written as an empty field
                "c#0,c,0,Only header,0,0,0,0,"),
                lines(StatsExporter.COLUMNS_CSV));
    }

    @Test
    void valuesCsvCountsColumnsPerValue() throws IOException {
        StatsExporter.Summary s = new StatsExporter(NORMALIZE, true).export(tables(), out);
        // italy is in a#0 and b#0 (twice in a#0, but it counts columns, not cells): 2.
        // Every other value is in one column. Ties ordered by value (String order: "1,000" <
        // "1990" because ',' < '9').
        assertEquals(List.of(
                "value,columns",
                "italy,2",
                "\"1,000\",1",
                "1990,1",
                "59,1",
                "68,1",
                "france,1"),
                lines(StatsExporter.VALUES_CSV));
        // totals: 3 tables, 5 columns, 6 + 6 + 0 cells, 1 + 2 + 0 nulls, 6 distinct values
        assertEquals(new StatsExporter.Summary(3, 5, 12, 3, 6), s);
    }

    @Test
    void valuesCsvOnlyOnRequest() throws IOException {
        new StatsExporter(NORMALIZE, false).export(tables(), out);
        assertFalse(Files.exists(out.resolve(StatsExporter.VALUES_CSV)));
    }

    /**
     * The command wired to the real reader and normalizer, on the hand-made tables of D2
     * (data/toy, 35 tables and 54 columns as counted in data/toy/README.md). Rows counted by
     * reading the CSV files by hand:
     * nulls-a = header + 5 rows: "Oslo,Norway", "-,—", ",?", "n/a,", "Bergen,unknown";
     * nulls-c = header + 6 rows: "-", "—", "n/a", "" (quoted empty), "none", "TBD";
     * num-b = header + "1990", "1991.0", "1,992" (all three plain numbers).
     */
    @Test
    void commandOnToyTables() throws IOException {
        StatsExporter.main(new String[] {Path.of("data", "toy").toString(), out.toString()});
        List<String> tables = lines(StatsExporter.TABLES_CSV);
        List<String> columns = lines(StatsExporter.COLUMNS_CSV);
        assertEquals(1 + 35, tables.size());
        assertEquals(1 + 54, columns.size());
        // nulls-a: 6 rows, 1 header row, 5 data rows, 2 columns, 10 cells; empty: "" in col 0
        // row 3 and in col 1 row 4 = 2; nulls: col 0 {-, "", n/a} = 3, col 1 {—, ?, "",
        // unknown} = 4, total 7; CSV tables have no key column (-1)
        assertTrue(tables.contains("nulls-a,nulls-a,6,1,5,2,10,2,7,-1"), tables.toString());
        // col 0: values {oslo, bergen}, no number among 2 non-null cells
        assertTrue(columns.contains("nulls-a#0,nulls-a,0,City,5,1,3,2,0.0000"));
        // col 1: values {norway}
        assertTrue(columns.contains("nulls-a#1,nulls-a,1,Country,5,1,4,1,0.0000"));
        // nulls-c: every cell is null, one empty, no value, share undefined (empty field)
        assertTrue(columns.contains("nulls-c#0,nulls-c,0,Notes,6,1,6,0,"));
        // num-b: 3 non-null cells, all numbers; 3 distinct values (not normalized as numbers)
        assertTrue(columns.contains("num-b#0,num-b,0,Year,3,0,0,3,1.0000"));
    }

    @Test
    void numericValues() {
        for (String v : List.of("0", "1990", "-3", "+3", "−3", "3.14", ".5", "1,000",
                "12,345,678", "1 000", "45%", "2.5%")) {
            assertTrue(StatsExporter.isNumeric(v), v);
        }
        for (String v : List.of("", "-", "%", ".", "a12", "12 may 1990", "1990-1991", "1,00",
                "3.", "1.2.3", "no. 5", "12th")) {
            assertFalse(StatsExporter.isNumeric(v), v);
        }
    }
}
