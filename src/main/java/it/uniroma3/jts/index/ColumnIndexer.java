package it.uniroma3.jts.index;

import it.uniroma3.jts.data.TableReader;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;

import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.MultiTerms;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.BytesRef;

/**
 * Builds the column index of docs/contracts.md section 4: one Lucene document per column with
 * at least one non-null value. The field {@code value} holds one term per distinct normalized
 * value of the column (its set X), indexed with DOCS only: no frequencies and no positions,
 * because MergeList only needs to know which columns contain a value. The posting list of a
 * value is therefore exactly the list of the columns whose set X contains it.
 *
 * <p>Next to it, in {@code <indexDir>/tables/}, the {@link TableStore} keeps every table that has
 * at least one indexed column, for display.
 *
 * <p>Lucene refuses terms longer than {@link IndexWriter#MAX_TERM_LENGTH} bytes (UTF-8): such
 * values (whole paragraphs pasted in one cell) are left out of the index and counted, so their
 * number is known; a column whose values are all too long is skipped like an empty one.
 *
 * <p>The index is written in one pass, committed once at the end and merged into one segment:
 * it is never updated afterwards, and with one segment every query value is looked up in one
 * term dictionary only.
 */
public final class ColumnIndexer {

    public static final String VALUE = "value";
    public static final String KEY = "key";
    public static final String TABLE = "table";
    public static final String COL = "col";
    public static final String SIZE = "size";
    public static final String PAGE = "page";
    public static final String HEADER = "header";

    /** What one build did; printed by the command and written in the log. */
    public record Summary(long tablesRead, long tablesKept, long tablesIndexed,
                          long columnsIndexed, long columnsSkipped, long postings,
                          long valuesTooLong, long terms, long longestList,
                          String mostFrequentValue, long addNanos, long mergeNanos,
                          long columnIndexBytes, long tableStoreBytes) {

        @Override
        public String toString() {
            return String.join("\n",
                    "tables read                  " + tablesRead,
                    "tables kept (fraction)       " + tablesKept,
                    "tables indexed (>= 1 column) " + tablesIndexed,
                    "columns indexed              " + columnsIndexed,
                    "columns skipped (no values)  " + columnsSkipped,
                    "distinct values (terms)      " + terms,
                    "postings (sum of |X|)        " + postings,
                    "values too long, left out    " + valuesTooLong,
                    "longest posting list         " + longestList + " (\"" + mostFrequentValue + "\")",
                    String.format(java.util.Locale.ROOT, "time: adding %.1f s, merging %.1f s, total %.1f s",
                            addNanos / 1e9, mergeNanos / 1e9, (addNanos + mergeNanos) / 1e9),
                    String.format(java.util.Locale.ROOT, "size on disk: column index %s, table store %s, total %s",
                            human(columnIndexBytes), human(tableStoreBytes),
                            human(columnIndexBytes + tableStoreBytes)));
        }
    }

    /** Whether a normalized value can be a Lucene term (at most 32766 bytes in UTF-8). */
    static boolean indexable(String value) {
        // a char is at most 3 bytes in UTF-8: skip the encoding for the usual short values
        return value.length() * 3 <= IndexWriter.MAX_TERM_LENGTH
                || value.getBytes(StandardCharsets.UTF_8).length <= IndexWriter.MAX_TERM_LENGTH;
    }

    /**
     * The document of one column, or null if no value of the column can be indexed.
     *
     * @param tooLong receives, in position 0, the number of values left out for their length
     */
    static Document columnDocument(Table table, Column column, long[] tooLong) {
        Document d = null;
        for (String v : column.values()) {
            if (!indexable(v)) {
                tooLong[0]++;
                continue;
            }
            if (d == null) {
                d = new Document();
            }
            // StringField: not tokenized, no norms, index options DOCS (see the test)
            d.add(new StringField(VALUE, v, Field.Store.NO));
        }
        if (d == null) {
            return null;
        }
        d.add(new StringField(KEY, column.key(), Field.Store.YES));
        d.add(new StringField(TABLE, table.id(), Field.Store.YES));
        d.add(new StoredField(COL, column.index()));
        d.add(new StoredField(SIZE, column.values().size()));
        d.add(new StoredField(PAGE, table.page()));
        d.add(new StoredField(HEADER, column.header()));
        return d;
    }

    /**
     * Indexes the tables into {@code indexDir} (created; must not hold an index already).
     * Every table read draws one random number with {@code new Random(seed)} and is kept if the
     * number is below {@code fraction}: the draws do not depend on the fraction, so with the
     * same seed the tables kept at 10% are also kept at 25%, 50% and 100%.
     */
    public static Summary build(Iterator<Table> tables, Path indexDir, double fraction, long seed)
            throws IOException {
        if (!(fraction > 0 && fraction <= 1)) {
            throw new IllegalArgumentException("fraction must be in (0, 1]: " + fraction);
        }
        Random random = new Random(seed);
        long tablesRead = 0;
        long tablesKept = 0;
        long tablesIndexed = 0;
        long columnsIndexed = 0;
        long columnsSkipped = 0;
        long[] tooLong = new long[1];
        long start = System.nanoTime();
        long addNanos;
        long mergeNanos;
        Files.createDirectories(indexDir);
        try (FSDirectory columnDir = FSDirectory.open(indexDir);
             FSDirectory tableDir = FSDirectory.open(indexDir.resolve(TableStore.DIR));
             IndexWriter columns = new IndexWriter(columnDir, config(256));
             IndexWriter store = new IndexWriter(tableDir, config(64))) {
            List<Document> docs = new ArrayList<>();
            while (tables.hasNext()) {
                Table t = tables.next();
                tablesRead++;
                if (random.nextDouble() >= fraction) {
                    continue;
                }
                tablesKept++;
                docs.clear();
                for (Column c : t.columns()) {
                    Document d = columnDocument(t, c, tooLong);
                    if (d == null) {
                        columnsSkipped++;
                    } else {
                        docs.add(d);
                    }
                }
                if (!docs.isEmpty()) {
                    columns.addDocuments(docs);
                    store.addDocument(TableStore.document(t));
                    tablesIndexed++;
                    columnsIndexed += docs.size();
                }
            }
            addNanos = System.nanoTime() - start;
            long mergeStart = System.nanoTime();
            columns.forceMerge(1);
            store.forceMerge(1);
            columns.commit();
            store.commit();
            mergeNanos = System.nanoTime() - mergeStart;
        }
        long terms = 0;
        long postings = 0;
        long longest = 0;
        String mostFrequent = "";
        try (DirectoryReader reader = DirectoryReader.open(FSDirectory.open(indexDir))) {
            Terms t = MultiTerms.getTerms(reader, VALUE);
            if (t != null) {
                TermsEnum te = t.iterator();
                for (BytesRef term = te.next(); term != null; term = te.next()) {
                    terms++;
                    int df = te.docFreq();
                    postings += df;
                    if (df > longest) {
                        longest = df;
                        mostFrequent = term.utf8ToString();
                    }
                }
            }
        }
        long storeBytes = bytes(indexDir.resolve(TableStore.DIR));
        return new Summary(tablesRead, tablesKept, tablesIndexed, columnsIndexed, columnsSkipped,
                postings, tooLong[0], terms, longest, mostFrequent, addNanos, mergeNanos,
                bytes(indexDir) - storeBytes, storeBytes);
    }

    private static IndexWriterConfig config(double ramBufferMb) {
        IndexWriterConfig c = new IndexWriterConfig();
        c.setOpenMode(IndexWriterConfig.OpenMode.CREATE);
        c.setRAMBufferSizeMB(ramBufferMb);
        c.setCommitOnClose(false);
        return c;
    }

    /** Total size of the files under {@code dir}. */
    static long bytes(Path dir) throws IOException {
        try (Stream<Path> files = Files.walk(dir)) {
            return files.filter(Files::isRegularFile).mapToLong(p -> {
                try {
                    return Files.size(p);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }).sum();
        }
    }

    static String human(long bytes) {
        if (bytes < 1 << 20) {
            return String.format(java.util.Locale.ROOT, "%.1f KB", bytes / 1024.0);
        }
        if (bytes < 1L << 30) {
            return String.format(java.util.Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024));
        }
        return String.format(java.util.Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024 * 1024));
    }

    /** {@code jts index <input> <indexDir> [--limit N] [--fraction F] [--seed S]} */
    public static void main(String[] args) throws IOException {
        if (args.length < 2) {
            System.out.println("Usage: jts index <input> <indexDir> [--limit N] [--fraction F] [--seed 42]");
            return;
        }
        Path input = Path.of(args[0]);
        Path indexDir = Path.of(args[1]);
        long limit = Long.MAX_VALUE;
        double fraction = 1.0;
        long seed = 42;
        for (int a = 2; a < args.length; a += 2) {
            if (a + 1 >= args.length) {
                throw new IllegalArgumentException("Missing value for " + args[a]);
            }
            switch (args[a]) {
                case "--limit" -> limit = Long.parseLong(args[a + 1]);
                case "--fraction" -> fraction = Double.parseDouble(args[a + 1]);
                case "--seed" -> seed = Long.parseLong(args[a + 1]);
                default -> throw new IllegalArgumentException("Unknown option " + args[a]);
            }
        }
        if (Files.exists(indexDir)) {
            try (Stream<Path> s = Files.list(indexDir)) {
                if (s.findAny().isPresent()) {
                    System.out.println("Not overwriting: " + indexDir + " is not empty. Delete it "
                            + "first or choose another directory.");
                    System.exit(1);
                }
            }
        }
        Summary summary;
        try (TableReader reader = TableReader.open(input)) {
            final long max = limit;
            Iterator<Table> limited = new Iterator<>() {
                long read;

                public boolean hasNext() {
                    return read < max && reader.hasNext();
                }

                public Table next() {
                    read++;
                    return reader.next();
                }
            };
            summary = build(limited, indexDir, fraction, seed);
        }
        System.out.printf("Indexed %s into %s (fraction %s, seed %d)%n", input, indexDir,
                fraction, seed);
        System.out.println(summary);
    }

    private ColumnIndexer() {
    }
}
