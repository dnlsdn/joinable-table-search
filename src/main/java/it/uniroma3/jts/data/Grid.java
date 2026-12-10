package it.uniroma3.jts.data;

import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Rebuilds the rows x columns grid of one table of the archive from its list of cells, then cuts
 * it into {@link Column}s. The choices are those of docs/dataset-format.md:
 * <ul>
 *   <li>size: {@code maxDimensions + 1}, enlarged if a cell lies beyond it;</li>
 *   <li>a grid position with no cell (a hole) becomes "";</li>
 *   <li>two cells on the same position: the first one is kept;</li>
 *   <li>header rows: the leading rows whose positions all hold a header cell; the header cells
 *       found later (row headers, totals rows) stay data;</li>
 *   <li>spans: the dump already copies the text of a merged cell into every position it
 *       covers, so nothing is done here;</li>
 *   <li>a column identical to an earlier column of the same table (same header, same cells) is
 *       dropped: a wrong colspan in the dump copies whole columns up to hundreds of times, and a
 *       copy adds nothing to the join search (same set X, same table). The remaining columns are
 *       numbered again from 0, so {@code Column.index} is the position in the cleaned table.</li>
 *   <li>the key column is numbered again in the same way (issue #11): it becomes the new index
 *       of the key column, or of the earlier identical column kept in its place when the key
 *       column itself was a copy; -1 when the dump gives no key or one outside the grid.</li>
 * </ul>
 */
final class Grid {

    /** One cell as read from the archive. */
    record Cell(int row, int column, boolean header, String text) {
    }

    /** Builds the table; updates {@code stats} (may be null). */
    static Table build(String id, String page, int maxRow, int maxColumn, int keyColumn,
                       List<Cell> cells, ReadStats stats) {
        int rows = maxRow + 1;
        int cols = maxColumn + 1;
        for (Cell c : cells) {
            if (c.row() >= rows || c.column() >= cols) {
                if (stats != null) {
                    stats.cellsOutsideDimensions++;
                }
                rows = Math.max(rows, c.row() + 1);
                cols = Math.max(cols, c.column() + 1);
            }
        }
        rows = Math.max(rows, 0);
        cols = Math.max(cols, 0);
        String[][] text = new String[rows][cols];
        boolean[][] header = new boolean[rows][cols];
        int filled = 0;
        for (Cell c : cells) {
            if (c.row() < 0 || c.column() < 0) {
                continue;
            }
            if (text[c.row()][c.column()] != null) {
                if (stats != null) {
                    stats.duplicateCells++;
                }
                continue;
            }
            text[c.row()][c.column()] = c.text() == null ? "" : c.text();
            header[c.row()][c.column()] = c.header();
            filled++;
        }

        int headerRows = 0;
        while (headerRows < rows && allHeader(text, header, headerRows)) {
            headerRows++;
        }

        if (stats != null) {
            stats.tables++;
            stats.cells += cells.size();
            long holes = (long) rows * cols - filled;
            stats.holes += holes;
            if (holes > 0) {
                stats.tablesWithHoles++;
            }
            if (headerRows == 0) {
                stats.tablesWithoutHeaderRow++;
            }
            if (headerRows == rows && rows > 0) {
                stats.tablesOnlyHeaderRows++;
            }
            for (int r = headerRows; r < rows; r++) {
                if (allHeader(text, header, r)) {
                    stats.headerRowsAfterData++;
                }
                for (int k = 0; k < cols; k++) {
                    if (header[r][k]) {
                        stats.headerCellsInData++;
                    }
                }
            }
            if (keyColumn < 0) {
                stats.tablesWithoutKeyColumn++;
            }
            stats.maxRows = Math.max(stats.maxRows, rows);
            stats.maxColumns = Math.max(stats.maxColumns, cols);
        }

        List<Column> columns = new ArrayList<>(cols);
        // whole column (header + cells) -> its index in the cleaned table
        java.util.Map<List<String>, Integer> seen = new java.util.HashMap<>();
        int newKey = -1;
        for (int k = 0; k < cols; k++) {
            List<String> parts = new ArrayList<>();
            for (int r = 0; r < headerRows; r++) {
                String t = trim(text[r][k]);
                // a header spanning two header rows is copied in both: write it once
                if (!t.isEmpty() && (parts.isEmpty() || !parts.get(parts.size() - 1).equals(t))) {
                    parts.add(t);
                }
            }
            List<String> data = new ArrayList<>(rows - headerRows);
            for (int r = headerRows; r < rows; r++) {
                data.add(text[r][k] == null ? "" : text[r][k]);
            }
            String head = String.join(" / ", parts);
            List<String> whole = new ArrayList<>(data.size() + 1);
            whole.add(head);
            whole.addAll(data);
            Integer kept = seen.get(whole);
            if (kept != null) {
                if (stats != null) {
                    stats.duplicateColumns++;
                }
            } else {
                kept = columns.size();
                seen.put(whole, kept);
                columns.add(column(id, kept, head, data));
            }
            if (k == keyColumn) {
                newKey = kept;
            }
        }
        if (stats != null) {
            stats.columns += columns.size();
            stats.maxGridCells = Math.max(stats.maxGridCells, (long) rows * cols);
        }
        return new Table(id, page, rows, headerRows, newKey, List.copyOf(columns));
    }

    /** A column whose set X is computed from its cells with the {@link Normalizer}. */
    static Column column(String tableId, int index, String header, List<String> cells) {
        Set<String> values = new LinkedHashSet<>();
        for (String cell : cells) {
            String v = Normalizer.normalize(cell);
            if (v != null) {
                values.add(v);
            }
        }
        return new Column(tableId, index, header, List.copyOf(cells),
                java.util.Collections.unmodifiableSet(values));
    }

    /**
     * Removes leading and trailing spaces of every kind, also the non-breaking ones that
     * {@link String#strip()} keeps (U+00A0, U+2007, U+202F): the same notion of space as the
     * {@link Normalizer}.
     */
    static String trim(String s) {
        int b = 0;
        int e = s.length();
        while (b < e && isSpace(s.charAt(b))) {
            b++;
        }
        while (e > b && isSpace(s.charAt(e - 1))) {
            e--;
        }
        return s.substring(b, e);
    }

    private static boolean isSpace(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    private static boolean allHeader(String[][] text, boolean[][] header, int row) {
        if (text[row].length == 0) {
            return false;
        }
        for (int k = 0; k < text[row].length; k++) {
            if (text[row][k] == null || !header[row][k]) {
                return false;
            }
        }
        return true;
    }

    private Grid() {
    }
}
