package it.uniroma3.jts.verify;

import it.uniroma3.jts.index.ColumnIndexer;
import it.uniroma3.jts.search.JoinResult;
import it.uniroma3.jts.search.JoinSearcher;
import it.uniroma3.jts.search.SearchStats;

import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.ConstantScoreQuery;
import org.apache.lucene.search.CollectorManager;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.Scorable;
import org.apache.lucene.search.ScoreMode;
import org.apache.lucene.search.SimpleCollector;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.store.FSDirectory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Oracle 2 for the correctness experiments (step D3): the same top-k computed by Lucene's own
 * query engine on Gioia's index, without MergeList's code.
 *
 * <p>The query is a {@link BooleanQuery} with one SHOULD clause per query value,
 * {@code ConstantScoreQuery(TermQuery(value:v))}, each worth exactly 1 whatever the frequency
 * of v (no TF-IDF, no BM25). The score of a column is then the number of clauses it matches,
 * i.e. |Q ∩ X|. The query's own table is removed by a MUST_NOT clause on the {@code table}
 * field. Every matching column is collected (no top-k inside Lucene, so no hit can be lost),
 * then sorted by the order of the contract: overlap descending, column key ascending.
 *
 * <p>Independent of MergeList: it does not walk the posting lists itself, and the counting,
 * the exclusion and the sorting are done by different code. A bug in one rarely appears in the
 * other in the same way.
 */
public final class BooleanQuerySearcher implements JoinSearcher {

    private final DirectoryReader reader;
    private final IndexSearcher searcher;
    private SearchStats lastStats;

    private BooleanQuerySearcher(DirectoryReader reader) {
        this.reader = reader;
        this.searcher = new IndexSearcher(reader);
        this.searcher.setQueryCache(null); // every query does the full work (fair timings)
    }

    /** Opens the column index in {@code indexDir} (docs/contracts.md section 4). */
    public static BooleanQuerySearcher open(Path indexDir) throws IOException {
        return new BooleanQuerySearcher(DirectoryReader.open(FSDirectory.open(indexDir)));
    }

    @Override
    public List<JoinResult> search(Set<String> query, int k, String excludeTableId)
            throws IOException {
        long start = System.nanoTime();
        if (query.isEmpty() || k <= 0) {
            lastStats = new SearchStats(query.size(), 0, 0, 0, System.nanoTime() - start);
            return List.of();
        }
        // Lucene refuses more than 1,024 clauses by default; a column may have more values.
        // Global setting of Lucene: it only ever grows, so it cannot break another searcher.
        if (query.size() + 1 > IndexSearcher.getMaxClauseCount()) {
            IndexSearcher.setMaxClauseCount(query.size() + 1);
        }
        BooleanQuery.Builder b = new BooleanQuery.Builder();
        for (String v : query) {
            b.add(new ConstantScoreQuery(new TermQuery(new Term(ColumnIndexer.VALUE, v))),
                    BooleanClause.Occur.SHOULD);
        }
        if (excludeTableId != null) {
            b.add(new TermQuery(new Term(ColumnIndexer.TABLE, excludeTableId)),
                    BooleanClause.Occur.MUST_NOT);
        }
        Hits hits = searcher.search(b.build(), new AllHits());

        // overlap of every match; keys are read only for the matches that can enter the top-k
        // (overlap >= the k-th largest overlap), which is all that the tie-break needs
        int[] sorted = Arrays.copyOf(hits.overlap, hits.size);
        Arrays.sort(sorted);
        int threshold = hits.size == 0 ? 1 : sorted[Math.max(0, hits.size - k)];
        StoredFields stored = searcher.storedFields();
        Set<String> keyField = Set.of(ColumnIndexer.KEY);
        List<JoinResult> results = new ArrayList<>();
        for (int i = 0; i < hits.size; i++) {
            if (hits.overlap[i] >= threshold) {
                String key = stored.document(hits.doc[i], keyField).get(ColumnIndexer.KEY);
                results.add(new JoinResult(key, hits.overlap[i]));
            }
        }
        results.sort(Comparator.comparingInt(JoinResult::overlap).reversed()
                .thenComparing(JoinResult::columnKey));
        List<JoinResult> top = List.copyOf(results.subList(0, Math.min(k, results.size())));
        // listsRead and postingsRead are not measured here (Lucene reads the lists itself);
        // candidates = columns matching at least one clause
        lastStats = new SearchStats(query.size(), 0, 0, hits.size, System.nanoTime() - start);
        return top;
    }

    @Override
    public SearchStats lastStats() {
        return lastStats;
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }

    /** Every matching document with its score turned back into an integer overlap. */
    private static final class Hits extends SimpleCollector {
        int size;
        int[] doc = new int[1024];
        int[] overlap = new int[1024];
        private int docBase;
        private Scorable scorer;

        @Override
        protected void doSetNextReader(org.apache.lucene.index.LeafReaderContext context) {
            docBase = context.docBase;
        }

        @Override
        public void setScorer(Scorable scorer) {
            this.scorer = scorer;
        }

        @Override
        public void collect(int d) throws IOException {
            float score = scorer.score();
            int o = Math.round(score);
            if (o != score) { // a sum of 1s is exact in float up to 2^24: never happens
                throw new IllegalStateException("non-integer score " + score);
            }
            if (size == doc.length) {
                doc = Arrays.copyOf(doc, size * 2);
                overlap = Arrays.copyOf(overlap, size * 2);
            }
            doc[size] = docBase + d;
            overlap[size] = o;
            size++;
        }

        @Override
        public ScoreMode scoreMode() {
            return ScoreMode.COMPLETE;
        }
    }

    /** One collector over the whole index (one segment: one slice, no merging needed). */
    private static final class AllHits implements CollectorManager<Hits, Hits> {
        @Override
        public Hits newCollector() {
            return new Hits();
        }

        @Override
        public Hits reduce(Collection<Hits> collectors) {
            if (collectors.size() != 1) {
                // merging would be easy, but our index is one segment: fail loudly if not
                throw new IllegalStateException("expected one slice, got " + collectors.size());
            }
            return collectors.iterator().next();
        }
    }
}
