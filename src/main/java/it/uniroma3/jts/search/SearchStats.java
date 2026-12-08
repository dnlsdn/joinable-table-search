package it.uniroma3.jts.search;

/**
 * Work done by one search, for the efficiency experiments (contract, docs/contracts.md section 3).
 *
 * @param queryValues    distinct values in the query
 * @param listsRead      posting lists actually read (query values found in the dictionary)
 * @param postingsRead   total number of postings read, i.e. the sum of the lengths of the lists
 * @param candidates     distinct candidate columns met (size of set2count)
 * @param nanos          wall-clock time of the search, in nanoseconds
 */
public record SearchStats(int queryValues, int listsRead, long postingsRead, int candidates,
                          long nanos) {
}
