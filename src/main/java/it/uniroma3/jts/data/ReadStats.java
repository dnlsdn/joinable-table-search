package it.uniroma3.jts.data;

/**
 * Counters of the peculiarities met while reading the original archive (docs/dataset-format.md).
 * Filled by {@link TableReader}; printed by the {@code sample} command, so the numbers of the
 * format document come from one full pass over the whole archive.
 */
public final class ReadStats {

    public long tables;
    public long cells;
    /** Grid positions (row, column) with no cell at all: they become "". */
    public long holes;
    public long tablesWithHoles;
    /** Two cells with the same coordinates: the first one is kept. */
    public long duplicateCells;
    /** Cells beyond {@code maxDimensions}: the grid is enlarged to hold them. */
    public long cellsOutsideDimensions;
    /** {@code isHeader} written as a string ("true"/"false") instead of a boolean. */
    public long headerFlagsAsString;
    public long cellsWithoutText;
    public long tablesWithoutKeyColumn;
    public long tablesWithoutHeaderRow;
    public long tablesOnlyHeaderRows;
    /** Rows made only of header cells that come after a data row (kept as data, e.g. totals). */
    public long headerRowsAfterData;
    /** Header cells inside data rows (row headers): kept as data. */
    public long headerCellsInData;
    public long tablesWithoutHeadersCleaned;
    /** Columns dropped because identical to an earlier column of the same table. */
    public long duplicateColumns;
    /** Columns kept (after dropping the duplicates). */
    public long columns;
    public long maxGridCells;
    public long maxRows;
    public long maxColumns;

    @Override
    public String toString() {
        return String.join("\n",
                "tables                         " + tables,
                "cells                          " + cells,
                "columns kept                   " + columns,
                "duplicate columns dropped      " + duplicateColumns,
                "holes (missing grid positions) " + holes + " in " + tablesWithHoles + " tables",
                "duplicate coordinates          " + duplicateCells,
                "cells outside maxDimensions    " + cellsOutsideDimensions,
                "isHeader written as a string   " + headerFlagsAsString,
                "cells without cleanedText      " + cellsWithoutText,
                "tables without keyColumn       " + tablesWithoutKeyColumn,
                "tables without header row      " + tablesWithoutHeaderRow,
                "tables with only header rows   " + tablesOnlyHeaderRows,
                "all-header rows after data     " + headerRowsAfterData,
                "header cells in data rows      " + headerCellsInData,
                "tables without headersCleaned  " + tablesWithoutHeadersCleaned,
                "largest grid                   " + maxRows + " rows, " + maxColumns + " columns, "
                        + maxGridCells + " grid positions");
    }
}
