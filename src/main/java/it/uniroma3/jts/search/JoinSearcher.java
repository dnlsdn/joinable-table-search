package it.uniroma3.jts.search;

import java.io.IOException;
import java.util.List;
import java.util.Set;

/**
 * Top-k overlap set similarity search (contract, docs/contracts.md section 3). Implemented by
 * MergeList (Gioia) and by the oracles used to verify it (Daniel).
 */
public interface JoinSearcher extends AutoCloseable {

    /**
     * Returns the k columns X with the largest |Q ∩ X|, where Q is {@code query}.
     *
     * <ul>
     *   <li>{@code query} is already a set of NORMALIZED values (docs/contracts.md section 2);</li>
     *   <li>only columns with overlap &gt; 0 are returned, so the list may be shorter than k;</li>
     *   <li>order: overlap descending, ties broken by column key ascending (String order), so
     *       the result is deterministic and two correct implementations return the same list;</li>
     *   <li>columns of the table {@code excludeTableId} are skipped (null: skip nothing); this is
     *       how a query taken from a column of the collection avoids finding itself.</li>
     * </ul>
     */
    List<JoinResult> search(Set<String> query, int k, String excludeTableId) throws IOException;

    /** Statistics of the last call to {@link #search}, or null if not measured. */
    default SearchStats lastStats() {
        return null;
    }

    @Override
    default void close() throws IOException {
    }
}
