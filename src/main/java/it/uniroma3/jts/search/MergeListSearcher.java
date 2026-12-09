package it.uniroma3.jts.search;

import it.uniroma3.jts.index.ColumnIndexer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.lucene.document.Document;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.LeafReader;
import org.apache.lucene.index.LeafReaderContext;
import org.apache.lucene.index.PostingsEnum;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.search.DocIdSetIterator;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.BytesRef;

/**
 * MergeList (course slides id-04, 19-23) on the column index of {@code ColumnIndexer}.
 *
 * <ol>
 *   <li>For every query value, look it up in the term dictionary of the field {@code value}
 *       ({@link TermsEnum#seekExact}); a value that is not there has no list.</li>
 *   <li>If it is there, read its <b>whole</b> posting list and add 1 to {@code set2count} of every
 *       column in it (the columns of {@code excludeTableId} are read but not counted). At the end
 *       {@code set2count[X]} = |Q ∩ X|, because each value of Q is read once and X is in the
 *       list of a value exactly when the value is in X.</li>
 *   <li>Sort the candidates by count descending, ties by column key ascending (the contract),
 *       and keep the first k.</li>
 * </ol>
 *
 * <p>No Lucene scoring and no {@code BooleanQuery}: the algorithm is implemented by hand on
 * the posting lists. {@code set2count} is an array indexed by Lucene document id plus the list
 * of the ids met: a hash map whose hash is the id itself (ids are dense, 0..maxDoc-1), cleared
 * after each query by walking the ids met. To sort, only the candidates whose count is at least
 * the count of the k-th best can enter the top k, so only those are given their key and sorted:
 * the result is the same as sorting every candidate, without building millions of keys.
 *
 * <p>At opening, the table and the column index of every document are loaded into arrays
 * (stored fields {@code table} and {@code col}), so the key of a result costs no disk access.
 * Not thread-safe: one search at a time.
 */
public final class MergeListSearcher implements JoinSearcher {

    private final DirectoryReader reader;
    private final List<LeafReaderContext> leaves;
    private final String[] tableIds;  // distinct table ids
    private final int[] tableOf;      // doc -> index in tableIds
    private final int[] colOf;        // doc -> column index
    private final int[] set2count;    // doc -> count in the current query
    private final int[] met;          // docs met in the current query
    private SearchStats lastStats;

    private MergeListSearcher(DirectoryReader reader) throws IOException {
        this.reader = reader;
        this.leaves = reader.leaves();
        int maxDoc = reader.maxDoc();
        tableOf = new int[maxDoc];
        colOf = new int[maxDoc];
        set2count = new int[maxDoc];
        met = new int[maxDoc];
        Map<String, Integer> ordinals = new HashMap<>();
        List<String> ids = new ArrayList<>();
        Set<String> fields = Set.of(ColumnIndexer.TABLE, ColumnIndexer.COL);
        for (LeafReaderContext ctx : leaves) {
            StoredFields stored = ctx.reader().storedFields();
            for (int d = 0; d < ctx.reader().maxDoc(); d++) {
                Document doc = stored.document(d, fields);
                String table = doc.get(ColumnIndexer.TABLE);
                Integer ord = ordinals.get(table);
                if (ord == null) {
                    ord = ids.size();
                    ordinals.put(table, ord);
                    ids.add(table);
                }
                tableOf[ctx.docBase + d] = ord;
                colOf[ctx.docBase + d] = doc.getField(ColumnIndexer.COL).numericValue().intValue();
            }
        }
        tableIds = ids.toArray(new String[0]);
    }

    /** Opens the column index in {@code indexDir}. */
    public static MergeListSearcher open(Path indexDir) throws IOException {
        return new MergeListSearcher(DirectoryReader.open(FSDirectory.open(indexDir)));
    }

    /** Number of columns in the index. */
    public int columns() {
        return reader.numDocs();
    }

    /** Key {@code <tableId>#<index>} of a document. */
    String key(int doc) {
        return tableIds[tableOf[doc]] + "#" + colOf[doc];
    }

    @Override
    public List<JoinResult> search(Set<String> query, int k, String excludeTableId)
            throws IOException {
        long start = System.nanoTime();
        Set<Integer> excluded = excludeTableId == null ? Set.of() : docsOfTable(excludeTableId);
        int listsRead = 0;
        long postingsRead = 0;
        int candidates = 0;
        PostingsEnum pe = null;
        for (String value : query) {
            BytesRef term = new BytesRef(value);
            boolean found = false;
            for (LeafReaderContext ctx : leaves) {
                Terms terms = ctx.reader().terms(ColumnIndexer.VALUE);
                if (terms == null) {
                    continue;
                }
                TermsEnum te = terms.iterator();
                if (!te.seekExact(term)) {
                    continue;
                }
                found = true;
                pe = te.postings(pe, PostingsEnum.NONE);
                for (int d = pe.nextDoc(); d != DocIdSetIterator.NO_MORE_DOCS; d = pe.nextDoc()) {
                    postingsRead++;
                    int doc = ctx.docBase + d;
                    if (excluded.contains(doc)) {
                        continue;
                    }
                    if (set2count[doc]++ == 0) {
                        met[candidates++] = doc;
                    }
                }
            }
            if (found) {
                listsRead++;
            }
        }
        List<JoinResult> results = topK(candidates, k);
        for (int i = 0; i < candidates; i++) {
            set2count[met[i]] = 0;
        }
        lastStats = new SearchStats(query.size(), listsRead, postingsRead, candidates,
                System.nanoTime() - start);
        return results;
    }

    /** The k best of the candidates met[0..n), by count descending and key ascending. */
    private List<JoinResult> topK(int n, int k) {
        if (k <= 0 || n == 0) {
            return List.of();
        }
        // how many candidates have each count (a count is at most the number of query values)
        int max = 0;
        for (int i = 0; i < n; i++) {
            max = Math.max(max, set2count[met[i]]);
        }
        int[] withCount = new int[max + 1];
        for (int i = 0; i < n; i++) {
            withCount[set2count[met[i]]]++;
        }
        // threshold = count of the k-th best: below it nothing can enter the top k
        int threshold = max;
        int better = withCount[max];
        while (better < k && threshold > 1) {
            threshold--;
            better += withCount[threshold];
        }
        List<JoinResult> selected = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int doc = met[i];
            if (set2count[doc] >= threshold) {
                selected.add(new JoinResult(key(doc), set2count[doc]));
            }
        }
        selected.sort(Comparator.comparingInt(JoinResult::overlap).reversed()
                .thenComparing(JoinResult::columnKey));
        return List.copyOf(selected.subList(0, Math.min(k, selected.size())));
    }

    /** Lucene ids of the columns of a table, from the posting list of the field {@code table}. */
    private Set<Integer> docsOfTable(String tableId) throws IOException {
        Set<Integer> docs = new HashSet<>();
        BytesRef term = new BytesRef(tableId);
        for (LeafReaderContext ctx : leaves) {
            LeafReader leaf = ctx.reader();
            Terms terms = leaf.terms(ColumnIndexer.TABLE);
            if (terms == null) {
                continue;
            }
            TermsEnum te = terms.iterator();
            if (te.seekExact(term)) {
                PostingsEnum p = te.postings(null, PostingsEnum.NONE);
                for (int d = p.nextDoc(); d != DocIdSetIterator.NO_MORE_DOCS; d = p.nextDoc()) {
                    docs.add(ctx.docBase + d);
                }
            }
        }
        return docs;
    }

    @Override
    public SearchStats lastStats() {
        return lastStats;
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }
}
