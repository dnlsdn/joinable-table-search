package it.uniroma3.jts.model;

import java.util.List;

/**
 * One Wikipedia table of the Mentor dataset, after reading and cleaning (contract, see
 * docs/contracts.md section 1). Built by the reader in {@code it.uniroma3.jts.data}.
 *
 * @param id         short unique id of the table: the MongoDB {@code _id.$oid} of the dump
 * @param page       Wikipedia page the table comes from ({@code referenceContext})
 * @param rows       number of rows of the grid, header rows included ({@code maxDimensions.row + 1})
 * @param headerRows number of leading rows made only of header cells
 * @param keyColumn  key column according to the T2K heuristic of the dump, or -1 if absent
 * @param columns    the columns, in grid order (index 0 first)
 */
public record Table(String id, String page, int rows, int headerRows, int keyColumn,
                    List<Column> columns) {

    public int columnCount() {
        return columns.size();
    }
}
