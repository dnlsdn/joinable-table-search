package it.uniroma3.jts.data;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.StreamReadConstraints;

import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;

import java.io.BufferedInputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;

/**
 * Streams the tables of a collection one at a time (docs/contracts.md section 1). Never more than
 * one table is in memory, so the 15.3 GB archive is read without extracting it. Three formats,
 * chosen by {@link #open(Path)} from the path:
 * <ol>
 *   <li>a {@code .tar.gz} / {@code .tgz} file: the original Mentor archive (gzip, then tar, then
 *       one JSON table per line), read with Jackson's streaming parser;</li>
 *   <li>a {@code .jsonl.gz} / {@code .jsonl} file: our sample format ({@link SampleFormat});</li>
 *   <li>a directory: the hand-made tables, one {@code <id>.csv} file per table, first line =
 *       header row (format in {@code data/toy/README.md}).</li>
 * </ol>
 * Use it in a try-with-resources block: {@code for (Table t : reader)} iterates once.
 */
public final class TableReader implements Iterable<Table>, Iterator<Table>, Closeable {

    static final JsonFactory JSON = JsonFactory.builder()
            .streamReadConstraints(StreamReadConstraints.builder()
                    .maxStringLength(Integer.MAX_VALUE).build())
            .disable(JsonFactory.Feature.INTERN_FIELD_NAMES)
            .build();

    private interface Source extends Closeable {
        /** Next table, or null at the end. */
        Table next() throws IOException;
    }

    private final Source source;
    private final ReadStats stats;
    private Table lookahead;
    private boolean done;

    private TableReader(Source source, ReadStats stats) {
        this.source = source;
        this.stats = stats;
    }

    /** Opens a collection in any of the three formats (see the class comment). */
    public static TableReader open(Path path) throws IOException {
        String name = path.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        ReadStats stats = new ReadStats();
        if (Files.isDirectory(path)) {
            return new TableReader(new CsvDirectorySource(path), stats);
        }
        if (name.endsWith(".tar.gz") || name.endsWith(".tgz")) {
            return new TableReader(new ArchiveSource(path, stats), stats);
        }
        if (name.endsWith(".jsonl.gz") || name.endsWith(".jsonl")) {
            return new TableReader(new SampleSource(path, name.endsWith(".gz")), stats);
        }
        throw new IllegalArgumentException("Unknown format (expected .tar.gz, .jsonl.gz or a "
                + "directory of .csv files): " + path);
    }

    /** Peculiarities met so far (filled only when reading the original archive). */
    public ReadStats stats() {
        return stats;
    }

    @Override
    public Iterator<Table> iterator() {
        return this;
    }

    @Override
    public boolean hasNext() {
        if (lookahead == null && !done) {
            try {
                lookahead = source.next();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            done = lookahead == null;
        }
        return lookahead != null;
    }

    @Override
    public Table next() {
        if (!hasNext()) {
            throw new NoSuchElementException();
        }
        Table t = lookahead;
        lookahead = null;
        return t;
    }

    @Override
    public void close() throws IOException {
        source.close();
    }

    // ---------------------------------------------------------------- original archive

    private static final class ArchiveSource implements Source {
        private final TarArchiveInputStream tar;
        private final ReadStats stats;
        private JsonParser parser;

        ArchiveSource(Path path, ReadStats stats) throws IOException {
            InputStream in = new GZIPInputStream(
                    new BufferedInputStream(Files.newInputStream(path), 1 << 16), 1 << 16);
            this.tar = new TarArchiveInputStream(in);
            this.stats = stats;
        }

        @Override
        public Table next() throws IOException {
            while (true) {
                if (parser == null) {
                    TarArchiveEntry e = tar.getNextEntry();
                    if (e == null) {
                        return null;
                    }
                    String n = Path.of(e.getName()).getFileName().toString();
                    if (!e.isFile() || n.startsWith("._") || !n.endsWith(".json")) {
                        continue; // directories and macOS metadata files
                    }
                    parser = JSON.createParser(tar);
                    parser.disable(JsonParser.Feature.AUTO_CLOSE_SOURCE);
                }
                JsonToken t = parser.nextToken();
                if (t == null) {
                    parser.close();
                    parser = null;
                    continue;
                }
                if (t != JsonToken.START_OBJECT) {
                    throw new IOException("Expected a table object, found " + t);
                }
                return readTable(parser, stats);
            }
        }

        @Override
        public void close() throws IOException {
            if (parser != null) {
                parser.close();
            }
            tar.close();
        }
    }

    /** Reads one table of the original format; the parser is on its START_OBJECT. */
    static Table readTable(JsonParser p, ReadStats stats) throws IOException {
        String id = null;
        String page = "";
        int maxRow = -1;
        int maxCol = -1;
        int keyColumn = -1;
        boolean headersCleaned = false;
        List<Grid.Cell> cells = new ArrayList<>();
        while (p.nextToken() == JsonToken.FIELD_NAME) {
            String field = p.currentName();
            JsonToken value = p.nextToken();
            switch (field) {
                case "_id" -> {
                    if (value == JsonToken.START_OBJECT) {
                        while (p.nextToken() == JsonToken.FIELD_NAME) {
                            String f = p.currentName();
                            p.nextToken();
                            if (f.equals("$oid")) {
                                id = p.getText();
                            } else {
                                p.skipChildren();
                            }
                        }
                    } else {
                        id = p.getText();
                    }
                }
                case "referenceContext" -> page = value == JsonToken.VALUE_NULL ? "" : p.getText();
                case "maxDimensions" -> {
                    while (p.nextToken() == JsonToken.FIELD_NAME) {
                        String f = p.currentName();
                        p.nextToken();
                        if (f.equals("row")) {
                            maxRow = intValue(p);
                        } else if (f.equals("column")) {
                            maxCol = intValue(p);
                        } else {
                            p.skipChildren();
                        }
                    }
                }
                case "keyColumn" -> keyColumn = value == JsonToken.VALUE_NULL ? -1 : intValue(p);
                case "headersCleaned" -> {
                    headersCleaned = true;
                    p.skipChildren();
                }
                case "cells" -> {
                    while (p.nextToken() == JsonToken.START_OBJECT) {
                        cells.add(readCell(p, stats));
                    }
                }
                default -> p.skipChildren();
            }
        }
        if (id == null) {
            throw new IOException("Table without _id near " + p.currentLocation());
        }
        if (stats != null && !headersCleaned) {
            stats.tablesWithoutHeadersCleaned++;
        }
        return Grid.build(id, page, maxRow, maxCol, keyColumn, cells, stats);
    }

    private static Grid.Cell readCell(JsonParser p, ReadStats stats) throws IOException {
        int row = -1;
        int col = -1;
        boolean header = false;
        String text = null;
        while (p.nextToken() == JsonToken.FIELD_NAME) {
            String field = p.currentName();
            JsonToken value = p.nextToken();
            switch (field) {
                case "isHeader" -> {
                    if (value == JsonToken.VALUE_STRING) {
                        header = Boolean.parseBoolean(p.getText().strip());
                        if (stats != null) {
                            stats.headerFlagsAsString++;
                        }
                    } else {
                        header = value == JsonToken.VALUE_TRUE;
                    }
                }
                case "Coordinates" -> {
                    while (p.nextToken() == JsonToken.FIELD_NAME) {
                        String f = p.currentName();
                        p.nextToken();
                        if (f.equals("row")) {
                            row = intValue(p);
                        } else if (f.equals("column")) {
                            col = intValue(p);
                        } else {
                            p.skipChildren();
                        }
                    }
                }
                case "cleanedText" -> text = value == JsonToken.VALUE_NULL ? null : p.getText();
                default -> p.skipChildren();
            }
        }
        if (text == null && stats != null) {
            stats.cellsWithoutText++;
        }
        return new Grid.Cell(row, col, header, text);
    }

    private static int intValue(JsonParser p) throws IOException {
        return p.currentToken() == JsonToken.VALUE_STRING
                ? Integer.parseInt(p.getText().strip()) : p.getIntValue();
    }

    // ---------------------------------------------------------------- our sample format

    private static final class SampleSource implements Source {
        private final JsonParser parser;

        SampleSource(Path path, boolean gzip) throws IOException {
            InputStream in = new BufferedInputStream(Files.newInputStream(path), 1 << 16);
            this.parser = JSON.createParser(gzip ? new GZIPInputStream(in, 1 << 16) : in);
        }

        @Override
        public Table next() throws IOException {
            JsonToken t = parser.nextToken();
            return t == null ? null : SampleFormat.read(parser);
        }

        @Override
        public void close() throws IOException {
            parser.close();
        }
    }

    // ---------------------------------------------------------------- hand-made tables

    private static final class CsvDirectorySource implements Source {
        private final Iterator<Path> files;

        CsvDirectorySource(Path dir) throws IOException {
            try (Stream<Path> s = Files.list(dir)) {
                this.files = s.filter(f -> f.getFileName().toString().endsWith(".csv"))
                        .sorted().toList().iterator();
            }
        }

        @Override
        public Table next() throws IOException {
            if (!files.hasNext()) {
                return null;
            }
            Path f = files.next();
            String id = f.getFileName().toString().replaceFirst("\\.csv$", "");
            List<List<String>> lines;
            try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                lines = CsvParser.parse(r);
            }
            if (lines.isEmpty()) {
                return new Table(id, id, 0, 0, -1, List.of());
            }
            int cols = lines.stream().mapToInt(List::size).max().orElse(0);
            List<Column> columns = new ArrayList<>(cols);
            for (int k = 0; k < cols; k++) {
                String header = k < lines.get(0).size() ? Grid.trim(lines.get(0).get(k)) : "";
                List<String> cells = new ArrayList<>(lines.size() - 1);
                for (List<String> line : lines.subList(1, lines.size())) {
                    cells.add(k < line.size() ? line.get(k) : "");
                }
                columns.add(Grid.column(id, k, header, cells));
            }
            return new Table(id, id, lines.size(), 1, -1, List.copyOf(columns));
        }

        @Override
        public void close() {
        }
    }
}
