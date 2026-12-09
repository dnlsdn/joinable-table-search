package it.uniroma3.jts.index;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.StreamReadConstraints;

import it.uniroma3.jts.data.Normalizer;
import it.uniroma3.jts.data.SampleFormat;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;

import java.io.Closeable;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.store.FSDirectory;

/**
 * The table store for display (docs/contracts.md section 4): a second, small Lucene index in
 * {@code <indexDir>/tables/} with one document per table that has at least one indexed column.
 * The whole table is kept as one stored field, in the compact JSON of our sample format
 * ({@link SampleFormat}), so a result of the search can be shown, and a column of the
 * collection can be turned back into a query, by reading one document by table id.
 *
 * <p>Fields: {@code id} (StringField, stored: the table id), {@code page} (stored: the Wikipedia
 * page), {@code pageText} (TextField, not stored: the page name with "_" turned into spaces, so
 * that the demo can look a table up by the words of its page), {@code json} (stored: the table).
 */
public final class TableStore implements Closeable {

    public static final String DIR = "tables";
    public static final String ID = "id";
    public static final String PAGE = "page";
    public static final String PAGE_TEXT = "pageText";
    public static final String JSON = "json";

    private static final JsonFactory JSON_FACTORY = JsonFactory.builder()
            .streamReadConstraints(StreamReadConstraints.builder()
                    .maxStringLength(Integer.MAX_VALUE).build())
            .build();

    private final DirectoryReader reader;
    private final IndexSearcher searcher;

    private TableStore(DirectoryReader reader) {
        this.reader = reader;
        this.searcher = new IndexSearcher(reader);
    }

    /** Opens the table store of the index in {@code indexDir}. */
    public static TableStore open(Path indexDir) throws IOException {
        return new TableStore(DirectoryReader.open(FSDirectory.open(indexDir.resolve(DIR))));
    }

    /** Number of tables in the store. */
    public int size() {
        return reader.numDocs();
    }

    /** The table with this id, or null if it is not in the store. */
    public Table get(String tableId) throws IOException {
        TopDocs top = searcher.search(new TermQuery(new Term(ID, tableId)), 1);
        if (top.scoreDocs.length == 0) {
            return null;
        }
        return parse(reader.storedFields().document(top.scoreDocs[0].doc).get(JSON));
    }

    /** A table found by {@link #findByPage}. */
    public record Hit(String id, String page) {
    }

    /**
     * Tables whose page name contains every word of {@code words} (field {@code pageText},
     * analyzed with the {@link StandardAnalyzer} it was indexed with), best first (Lucene's
     * BM25, so shorter page names come first), at most {@code n}. This is a plain Lucene text
     * search used only by the demo to pick a table, not part of MergeList.
     */
    public List<Hit> findByPage(String words, int n) throws IOException {
        BooleanQuery.Builder q = new BooleanQuery.Builder();
        int terms = 0;
        try (Analyzer analyzer = new StandardAnalyzer();
             TokenStream ts = analyzer.tokenStream(PAGE_TEXT, words.replace('_', ' '))) {
            CharTermAttribute term = ts.addAttribute(CharTermAttribute.class);
            ts.reset();
            while (ts.incrementToken()) {
                q.add(new TermQuery(new Term(PAGE_TEXT, term.toString())), BooleanClause.Occur.MUST);
                terms++;
            }
            ts.end();
        }
        if (terms == 0 || n <= 0) {
            return List.of();
        }
        List<Hit> hits = new ArrayList<>();
        StoredFields stored = reader.storedFields();
        for (ScoreDoc sd : searcher.search(q.build(), n).scoreDocs) {
            Document d = stored.document(sd.doc, Set.of(ID, PAGE));
            hits.add(new Hit(d.get(ID), d.get(PAGE)));
        }
        return hits;
    }

    /** The Lucene document of one table. */
    static Document document(Table t) {
        Document d = new Document();
        d.add(new StringField(ID, t.id(), Field.Store.YES));
        d.add(new StoredField(PAGE, t.page()));
        d.add(new TextField(PAGE_TEXT, t.page().replace('_', ' '), Field.Store.NO));
        d.add(new StoredField(JSON, toJson(t)));
        return d;
    }

    /** One table in the compact JSON of the sample format. */
    static String toJson(Table t) {
        StringWriter out = new StringWriter();
        try (JsonGenerator g = JSON_FACTORY.createGenerator(out)) {
            SampleFormat.write(g, t);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toString();
    }

    /**
     * Reads back a table written by {@link #toJson}. The set X of each column is recomputed from
     * its cells with the {@link Normalizer}, as the reader does; the tests check on the whole
     * sample that the result equals the table given by {@code TableReader}.
     */
    static Table parse(String json) throws IOException {
        try (JsonParser p = JSON_FACTORY.createParser(json)) {
            if (p.nextToken() != JsonToken.START_OBJECT) {
                throw new IOException("Not a table: " + json.substring(0, Math.min(80, json.length())));
            }
            String id = null;
            String page = "";
            int rows = 0;
            int headerRows = 0;
            int keyColumn = -1;
            List<Column> columns = new ArrayList<>();
            while (p.nextToken() == JsonToken.FIELD_NAME) {
                String f = p.currentName();
                p.nextToken();
                switch (f) {
                    case "id" -> id = p.getText();
                    case "page" -> page = p.getText();
                    case "rows" -> rows = p.getIntValue();
                    case "headerRows" -> headerRows = p.getIntValue();
                    case "keyColumn" -> keyColumn = p.getIntValue();
                    case "columns" -> {
                        while (p.nextToken() == JsonToken.START_OBJECT) {
                            int index = -1;
                            String header = "";
                            List<String> cells = new ArrayList<>();
                            while (p.nextToken() == JsonToken.FIELD_NAME) {
                                String cf = p.currentName();
                                p.nextToken();
                                switch (cf) {
                                    case "index" -> index = p.getIntValue();
                                    case "header" -> header = p.getText();
                                    case "cells" -> {
                                        while (p.nextToken() == JsonToken.VALUE_STRING) {
                                            cells.add(p.getText());
                                        }
                                    }
                                    default -> p.skipChildren();
                                }
                            }
                            columns.add(column(id, index, header, cells));
                        }
                    }
                    default -> p.skipChildren();
                }
            }
            return new Table(id, page, rows, headerRows, keyColumn, List.copyOf(columns));
        }
    }

    private static Column column(String tableId, int index, String header, List<String> cells) {
        Set<String> values = new LinkedHashSet<>();
        for (String cell : cells) {
            String v = Normalizer.normalize(cell);
            if (v != null) {
                values.add(v);
            }
        }
        return new Column(tableId, index, header, List.copyOf(cells),
                Collections.unmodifiableSet(values));
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }
}
