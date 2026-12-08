package it.uniroma3.jts.model;

import java.util.List;
import java.util.Set;

/**
 * One column of a {@link Table} (contract, see docs/contracts.md section 1).
 *
 * @param tableId id of the table it belongs to
 * @param index   position in the table, from 0
 * @param header  header text (cells of the header rows joined by " / "), "" if none
 * @param cells   cleaned text of the data cells, one per data row in row order; "" for an empty
 *                or missing cell (so cells.size() == rows - headerRows)
 * @param values  the set of distinct NORMALIZED non-null values (docs/contracts.md section 2):
 *                this is the set X used by the join search
 */
public record Column(String tableId, int index, String header, List<String> cells,
                     Set<String> values) {

    /** Unique key of a column in the whole collection: {@code <tableId>#<index>}. */
    public String key() {
        return key(tableId, index);
    }

    public static String key(String tableId, int index) {
        return tableId + "#" + index;
    }
}
