package it.uniroma3.jts.stats;

import it.uniroma3.jts.data.Normalizer;
import it.uniroma3.jts.data.TableReader;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * Dataset statistics exporter (step F1, docs/contracts.md section 5): one pass over the tables,
 * one CSV row per table ({@code tables.csv}) and per column ({@code columns.csv}), plus, on
 * request, the number of columns containing each value ({@code values.csv}).
 *
 * <p>The exporter never holds the collection in memory: it consumes an iterator of tables and
 * writes each row as soon as the table is read. Only {@code values.csv} needs a map over the
 * whole collection, so it is optional (fine on the sample; on the full archive the same
 * distribution is the document frequency of the terms of the index).
 *
 * <p>Definitions (the "data cells" of a column are {@link Column#cells()}, header rows excluded):
 * <ul>
 *   <li>{@code empty_cells}: data cells whose text is the empty string (empty or missing in the
 *       grid);</li>
 *   <li>{@code null_cells}: data cells the normalizer turns into a null value (the empty ones plus
 *       placeholders such as "-" or "n/a", docs/contracts.md section 2), so null &gt;= empty;</li>
 *   <li>{@code distinct_values}: size of {@link Column#values()}, the set X of the join search;</li>
 *   <li>{@code numeric_share}: among the non-null data cells, the share whose normalized value is a
 *       plain number ({@link #isNumeric(String)}); empty when the column has no non-null cell.</li>
 * </ul>
 */
public final class StatsExporter {

    public static final String TABLES_CSV = "tables.csv";
    public static final String COLUMNS_CSV = "columns.csv";
    public static final String VALUES_CSV = "values.csv";

    /**
     * A plain number after normalization: optional sign, digits with optional thousands
     * separators (comma or space), optional decimal part, optional percent sign. Years such as
     * "1990" are numbers; dates such as "12 may 1990" and codes such as "a12" are not.
     */
    private static final Pattern NUMBER = Pattern.compile(
            "[+\\-−]?(?:\\d{1,3}(?:[, ]\\d{3})+|\\d+)?(?:\\.\\d+)?%?");

    /** Totals of one export, printed by the command. */
    public record Summary(long tables, long columns, long cells, long nullCells, long values) {
    }

    private final UnaryOperator<String> normalizer;
    private final boolean withValues;

    /**
     * @param normalizer the normalization of docs/contracts.md section 2 (returns null for a null
     *                   value); the command passes {@code Normalizer::normalize}
     * @param withValues whether to also write {@code values.csv} (keeps a map of all values)
     */
    public StatsExporter(UnaryOperator<String> normalizer, boolean withValues) {
        this.normalizer = normalizer;
        this.withValues = withValues;
    }

    public Summary export(Iterable<Table> tables, Path outDir) throws IOException {
        return export(tables.iterator(), outDir);
    }

    public Summary export(Iterator<Table> tables, Path outDir) throws IOException {
        Files.createDirectories(outDir);
        Map<String, Integer> valueColumns = withValues ? new HashMap<>() : null;
        long nTables = 0;
        long nColumns = 0;
        long nCells = 0;
        long nNull = 0;
        try (Writer t = open(outDir.resolve(TABLES_CSV)); Writer c = open(outDir.resolve(COLUMNS_CSV))) {
            Csv.writeRow(t, "table_id", "page", "rows", "header_rows", "data_rows", "columns",
                    "cells", "empty_cells", "null_cells", "key_column");
            Csv.writeRow(c, "column_key", "table_id", "index", "header", "data_cells",
                    "empty_cells", "null_cells", "distinct_values", "numeric_share");
            while (tables.hasNext()) {
                Table table = tables.next();
                long tableCells = 0;
                long tableEmpty = 0;
                long tableNull = 0;
                for (Column column : table.columns()) {
                    int empty = 0;
                    int nulls = 0;
                    int numeric = 0;
                    for (String cell : column.cells()) {
                        if (cell == null || cell.isEmpty()) {
                            empty++;
                        }
                        String value = cell == null ? null : normalizer.apply(cell);
                        if (value == null) {
                            nulls++;
                        } else if (isNumeric(value)) {
                            numeric++;
                        }
                    }
                    int dataCells = column.cells().size();
                    int nonNull = dataCells - nulls;
                    String numericShare = nonNull == 0 ? ""
                            : String.format(Locale.ROOT, "%.4f", (double) numeric / nonNull);
                    Csv.writeRow(c, column.key(), table.id(), column.index(), column.header(),
                            dataCells, empty, nulls, column.values().size(), numericShare);
                    tableCells += dataCells;
                    tableEmpty += empty;
                    tableNull += nulls;
                    if (valueColumns != null) {
                        for (String v : column.values()) {
                            valueColumns.merge(v, 1, Integer::sum);
                        }
                    }
                }
                Csv.writeRow(t, table.id(), table.page(), table.rows(), table.headerRows(),
                        table.rows() - table.headerRows(), table.columnCount(), tableCells,
                        tableEmpty, tableNull, table.keyColumn());
                nTables++;
                nColumns += table.columnCount();
                nCells += tableCells;
                nNull += tableNull;
            }
        }
        long nValues = 0;
        if (valueColumns != null) {
            writeValues(valueColumns, outDir.resolve(VALUES_CSV));
            nValues = valueColumns.size();
        }
        return new Summary(nTables, nColumns, nCells, nNull, nValues);
    }

    /**
     * {@code jts stats <input> <outDir> [--values] [--limit N]}: reads the tables with
     * {@link TableReader} (archive, sample or directory of CSV) and writes the CSVs of
     * docs/contracts.md section 5 to {@code outDir}. Exit code 2 on bad arguments.
     */
    public static void main(String[] args) throws IOException {
        if (args.length < 2) {
            System.err.println("Usage: jts stats <input> <outDir> [--values] [--limit N]");
            System.exit(2);
        }
        Path input = Path.of(args[0]);
        Path outDir = Path.of(args[1]);
        boolean values = false;
        long limit = Long.MAX_VALUE;
        for (int a = 2; a < args.length; a++) {
            switch (args[a]) {
                case "--values" -> values = true;
                case "--limit" -> {
                    if (a + 1 >= args.length) {
                        System.err.println("Missing value for --limit");
                        System.exit(2);
                    }
                    limit = Long.parseLong(args[++a]);
                }
                default -> {
                    System.err.println("Unknown option " + args[a]);
                    System.exit(2);
                }
            }
        }
        long start = System.nanoTime();
        Summary s;
        try (TableReader reader = TableReader.open(input)) {
            Iterator<Table> tables = limit == Long.MAX_VALUE ? reader
                    : java.util.stream.StreamSupport.stream(reader.spliterator(), false)
                            .limit(limit).iterator();
            s = new StatsExporter(Normalizer::normalize, values).export(tables, outDir);
        }
        double seconds = (System.nanoTime() - start) / 1e9;
        System.out.printf(Locale.ROOT, "tables %d, columns %d, data cells %d, null cells %d%s%n",
                s.tables(), s.columns(), s.cells(), s.nullCells(),
                values ? ", distinct values " + s.values() : "");
        System.out.printf(Locale.ROOT, "written to %s in %.1f s%n", outDir, seconds);
    }

    /** Whether a normalized value is a plain number (see {@link #NUMBER}). */
    public static boolean isNumeric(String value) {
        return value != null && value.chars().anyMatch(Character::isDigit)
                && NUMBER.matcher(value).matches();
    }

    /** values.csv: value, columns; most frequent first, ties by value ascending. */
    private static void writeValues(Map<String, Integer> counts, Path file) throws IOException {
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(counts.entrySet());
        entries.sort(Map.Entry.<String, Integer>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey()));
        try (Writer w = open(file)) {
            Csv.writeRow(w, "value", "columns");
            for (Map.Entry<String, Integer> e : entries) {
                Csv.writeRow(w, e.getKey(), e.getValue());
            }
        }
    }

    private static BufferedWriter open(Path file) throws IOException {
        return Files.newBufferedWriter(file, StandardCharsets.UTF_8);
    }
}
