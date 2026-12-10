package it.uniroma3.jts.verify;

import it.uniroma3.jts.index.ColumnIndexer;
import it.uniroma3.jts.search.JoinResult;
import it.uniroma3.jts.search.JoinSearcher;
import it.uniroma3.jts.search.SearchStats;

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
import org.apache.lucene.index.LeafReaderContext;
import org.apache.lucene.index.PostingsEnum;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.search.DocIdSetIterator;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.BytesRef;

/**
 * A copy of {@code MergeListSearcher} (Gioia's G2, commit 1d01fed) into which ONE deliberate
 * bug can be injected, for the mutation check of E2: the comparison with the oracles must
 * catch every bug. With {@link Fault#NONE} it is a faithful copy and must pass (control).
 * Test code only: it never enters the jar.
 */
final class MergeListMutant implements JoinSearcher {

    enum Fault {
        /** faithful copy: must agree with the oracles. */
        NONE("faithful copy (control)"),
        /** stops reading every posting list one posting before its end. */
        STOP_LIST_EARLY("stops each posting list one posting early"),
        /** sorts by overlap only, ties left in the order the columns were met. */
        NO_TIE_BREAK("ignores the tie-break by column key"),
        /** counts the columns of the excluded table too. */
        NO_EXCLUSION("forgets excludeTableId"),
        /** adds 2 instead of 1 for the last query value read. */
        COUNT_TWICE("counts one query value twice"),
        /** does not clear set2count after a query: counts leak into the next query. */
        NO_RESET("does not reset set2count between queries"),
        /** stops lowering the top-k threshold one candidate too early. */
        THRESHOLD_OFF_BY_ONE("top-k threshold off by one");

        final String description;

        Fault(String description) {
            this.description = description;
        }
    }

    private final Fault fault;
    private final DirectoryReader reader;
    private final List<LeafReaderContext> leaves;
    private final String[] tableIds;
    private final int[] tableOf;
    private final int[] colOf;
    private final int[] set2count;
    private final int[] met;
    private final Set<Integer> leaked = new HashSet<>();
    private SearchStats lastStats;

    MergeListMutant(Path indexDir, Fault fault) throws IOException {
        this.fault = fault;
        this.reader = DirectoryReader.open(FSDirectory.open(indexDir));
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

    private String key(int doc) {
        return tableIds[tableOf[doc]] + "#" + colOf[doc];
    }

    @Override
    public List<JoinResult> search(Set<String> query, int k, String excludeTableId)
            throws IOException {
        long start = System.nanoTime();
        Set<Integer> excluded = excludeTableId == null || fault == Fault.NO_EXCLUSION
                ? Set.of() : docsOfTable(excludeTableId);
        int listsRead = 0;
        long postingsRead = 0;
        int candidates = 0;
        if (fault == Fault.NO_RESET) {
            // the docs left over from the previous query are still "met"
            for (int doc : leaked) {
                met[candidates++] = doc;
            }
            leaked.clear();
        }
        PostingsEnum pe = null;
        int valueNo = 0;
        for (String value : query) {
            valueNo++;
            int add = fault == Fault.COUNT_TWICE && valueNo == query.size() ? 2 : 1;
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
                int length = te.docFreq();
                int read = 0;
                pe = te.postings(pe, PostingsEnum.NONE);
                for (int d = pe.nextDoc(); d != DocIdSetIterator.NO_MORE_DOCS; d = pe.nextDoc()) {
                    if (fault == Fault.STOP_LIST_EARLY && length > 1 && read == length - 1) {
                        break;
                    }
                    read++;
                    postingsRead++;
                    int doc = ctx.docBase + d;
                    if (excluded.contains(doc)) {
                        continue;
                    }
                    if (set2count[doc] == 0) {
                        met[candidates++] = doc;
                    }
                    set2count[doc] += add;
                }
            }
            if (found) {
                listsRead++;
            }
        }
        List<JoinResult> results = topK(candidates, k);
        for (int i = 0; i < candidates; i++) {
            if (fault == Fault.NO_RESET) {
                leaked.add(met[i]);
            } else {
                set2count[met[i]] = 0;
            }
        }
        lastStats = new SearchStats(query.size(), listsRead, postingsRead, candidates,
                System.nanoTime() - start);
        return results;
    }

    private List<JoinResult> topK(int n, int k) {
        if (k <= 0 || n == 0) {
            return List.of();
        }
        int max = 0;
        for (int i = 0; i < n; i++) {
            max = Math.max(max, set2count[met[i]]);
        }
        int[] withCount = new int[max + 1];
        for (int i = 0; i < n; i++) {
            withCount[set2count[met[i]]]++;
        }
        int threshold = max;
        int better = withCount[max];
        int need = fault == Fault.THRESHOLD_OFF_BY_ONE ? k - 1 : k;
        while (better < need && threshold > 1) {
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
        Comparator<JoinResult> order = Comparator.comparingInt(JoinResult::overlap).reversed();
        if (fault != Fault.NO_TIE_BREAK) {
            order = order.thenComparing(JoinResult::columnKey);
        }
        selected.sort(order);
        return List.copyOf(selected.subList(0, Math.min(k, selected.size())));
    }

    private Set<Integer> docsOfTable(String tableId) throws IOException {
        Set<Integer> docs = new HashSet<>();
        BytesRef term = new BytesRef(tableId);
        for (LeafReaderContext ctx : leaves) {
            Terms terms = ctx.reader().terms(ColumnIndexer.TABLE);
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
