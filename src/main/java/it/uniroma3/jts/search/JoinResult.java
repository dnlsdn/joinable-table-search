package it.uniroma3.jts.search;

/**
 * One result of a joinable table search (contract, docs/contracts.md section 3).
 *
 * @param columnKey key of the candidate column, {@code <tableId>#<index>}
 * @param overlap   |Q ∩ X|, the number of distinct query values the candidate contains
 */
public record JoinResult(String columnKey, int overlap) {
}
