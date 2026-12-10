package it.uniroma3.jts.stats;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonGenerator;

import it.uniroma3.jts.data.SampleFormat;
import it.uniroma3.jts.index.TableStore;
import it.uniroma3.jts.model.Table;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.PrintStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * {@code jts dump <indexDir> <idsFile> <out.jsonl>}: writes the tables whose ids are listed in
 * {@code idsFile} (one per line, a column key {@code <tableId>#<index>} is accepted too), taken
 * from the table store of the index, one per line in the format of the sample
 * ({@link SampleFormat}). Used by {@code evaluation/build_pool.py} to show the two tables of
 * each pair to judge (F4). Ids not found are counted and reported, not written.
 */
public final class TableDump {

    static final String USAGE = "Usage: jts dump <indexDir> <idsFile> <out.jsonl>";

    private TableDump() {
    }

    public static void main(String[] args) throws IOException {
        int code = run(args, System.out);
        if (code != 0) {
            System.exit(code);
        }
    }

    static int run(String[] args, PrintStream out) throws IOException {
        if (args.length != 3) {
            out.println(USAGE);
            return 2;
        }
        Path indexDir = Path.of(args[0]);
        Set<String> ids = readIds(Path.of(args[1]));
        Path target = Path.of(args[2]);
        int written = 0;
        int missing = 0;
        JsonFactory factory = new JsonFactory();
        try (TableStore store = TableStore.open(indexDir);
             Writer w = new BufferedWriter(Files.newBufferedWriter(target, StandardCharsets.UTF_8))) {
            for (String id : ids) {
                Table t = store.get(id);
                if (t == null) {
                    missing++;
                    continue;
                }
                try (JsonGenerator g = factory.createGenerator(w)) {
                    g.disable(JsonGenerator.Feature.AUTO_CLOSE_TARGET);
                    SampleFormat.write(g, t);
                }
                w.write('\n');
                written++;
            }
        }
        out.printf("tables written: %d, not found: %d%n", written, missing);
        return 0;
    }

    /** Distinct table ids of the file, in order; "#index" suffixes and blank lines dropped. */
    static Set<String> readIds(Path file) throws IOException {
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        Set<String> ids = new LinkedHashSet<>();
        for (String line : lines) {
            String s = line.strip();
            int hash = s.indexOf('#');
            if (hash >= 0) {
                s = s.substring(0, hash);
            }
            if (!s.isEmpty()) {
                ids.add(s);
            }
        }
        return ids;
    }
}
