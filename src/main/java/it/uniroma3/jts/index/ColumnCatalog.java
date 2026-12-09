package it.uniroma3.jts.index;

import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;

import org.apache.lucene.document.Document;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.store.FSDirectory;

/**
 * The stored fields of the column index (docs/contracts.md section 4), looked up by column key:
 * what a result needs to be shown (page, header, |X|) without opening the whole table in the
 * table store.
 */
public final class ColumnCatalog implements Closeable {

    /** What the column index stores about one column. */
    public record Info(String key, String tableId, int col, int size, String page, String header) {
    }

    private static final Set<String> FIELDS = Set.of(ColumnIndexer.KEY, ColumnIndexer.TABLE,
            ColumnIndexer.COL, ColumnIndexer.SIZE, ColumnIndexer.PAGE, ColumnIndexer.HEADER);

    private final DirectoryReader reader;
    private final IndexSearcher searcher;

    private ColumnCatalog(DirectoryReader reader) {
        this.reader = reader;
        this.searcher = new IndexSearcher(reader);
    }

    /** Opens the column index in {@code indexDir}. */
    public static ColumnCatalog open(Path indexDir) throws IOException {
        return new ColumnCatalog(DirectoryReader.open(FSDirectory.open(indexDir)));
    }

    /** The stored fields of the column with this key, or null if it is not in the index. */
    public Info get(String key) throws IOException {
        TopDocs top = searcher.search(new TermQuery(new Term(ColumnIndexer.KEY, key)), 1);
        if (top.scoreDocs.length == 0) {
            return null;
        }
        Document d = reader.storedFields().document(top.scoreDocs[0].doc, FIELDS);
        return new Info(d.get(ColumnIndexer.KEY), d.get(ColumnIndexer.TABLE),
                d.getField(ColumnIndexer.COL).numericValue().intValue(),
                d.getField(ColumnIndexer.SIZE).numericValue().intValue(),
                d.get(ColumnIndexer.PAGE), d.get(ColumnIndexer.HEADER));
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }
}
