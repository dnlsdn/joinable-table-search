package it.uniroma3.jts.search;

import it.uniroma3.jts.data.Normalizer;
import it.uniroma3.jts.index.ColumnCatalog;
import it.uniroma3.jts.index.TableStore;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * {@code jts query <indexDir> (--column <tableId#index> | --values "a|b|c") [--k 10]}: runs
 * MergeList on the index built by {@code jts index} and prints the top k.
 *
 * <ul>
 *   <li>{@code --column}: the query is the set X of that column, read from the table store, and
 *       the columns of its own table are excluded (otherwise the column finds itself);</li>
 *   <li>{@code --values}: the values are separated by "|", normalized with {@link Normalizer}
 *       (the same function used when indexing; empty values and placeholders are dropped), and
 *       nothing is excluded. A value cannot contain "|".</li>
 * </ul>
 *
 * <p>Output: lines starting with "#" describe the query, the time and the {@link SearchStats};
 * then one tab-separated line per result under the header
 * {@code rank overlap size column header page} ({@code size} = |X| of the candidate). Tabs and
 * line breaks inside a header or a page become spaces, so every result is exactly one line and
 * the output can be read by a script as well as by a person.
 */
public final class QueryCommand {

    static final String USAGE = """
            Usage: jts query <indexDir> --column <tableId#index> [--k 10]
                   jts query <indexDir> --values "a|b|c" [--k 10]""";

    /** Values shown in the "# values" line. */
    private static final int SHOWN_VALUES = 10;

    /** The query of {@code --values}: each piece between "|" normalized, nulls dropped. */
    public static Set<String> parseValues(String text) {
        Set<String> values = new LinkedHashSet<>();
        for (String piece : text.split("\\|", -1)) {
            String v = Normalizer.normalize(piece);
            if (v != null) {
                values.add(v);
            }
        }
        return values;
    }

    /** Runs the command, writes to {@code out}; returns the exit code (0 ok, 2 bad input). */
    static int run(String[] args, PrintStream out) throws IOException {
        if (args.length < 3) {
            out.println(USAGE);
            return 2;
        }
        Path indexDir = Path.of(args[0]);
        String column = null;
        String values = null;
        int k = 10;
        for (int a = 1; a < args.length; a += 2) {
            if (a + 1 >= args.length) {
                out.println("Missing value for " + args[a] + "\n" + USAGE);
                return 2;
            }
            switch (args[a]) {
                case "--column" -> column = args[a + 1];
                case "--values" -> values = args[a + 1];
                case "--k" -> {
                    try {
                        k = Integer.parseInt(args[a + 1]);
                    } catch (NumberFormatException e) {
                        out.println("--k must be a number: " + args[a + 1]);
                        return 2;
                    }
                }
                default -> {
                    out.println("Unknown option " + args[a] + "\n" + USAGE);
                    return 2;
                }
            }
        }
        if ((column == null) == (values == null)) {
            out.println("Give exactly one of --column and --values.\n" + USAGE);
            return 2;
        }
        if (k < 1) {
            out.println("--k must be at least 1.");
            return 2;
        }
        if (!Files.isDirectory(indexDir.resolve(TableStore.DIR))) {
            out.println("No index in " + indexDir + " (build it with jts index).");
            return 2;
        }

        long openStart = System.nanoTime();
        try (MergeListSearcher searcher = MergeListSearcher.open(indexDir);
             ColumnCatalog catalog = ColumnCatalog.open(indexDir);
             TableStore store = TableStore.open(indexDir)) {
            long openNanos = System.nanoTime() - openStart;
            Set<String> query;
            String exclude;
            if (column != null) {
                Column c = column(store, column);
                if (c == null) {
                    out.println("Column " + column + " is not in the index: the key is unknown, "
                            + "or its table has no column with values.");
                    return 2;
                }
                query = c.values();
                exclude = c.tableId();
                Table t = store.get(c.tableId());
                out.printf("# query: column %s, header \"%s\", page \"%s\" (its table is excluded)%n",
                        column, oneLine(c.header()), oneLine(t.page()));
            } else {
                query = parseValues(values);
                exclude = null;
                out.println("# query: values given on the command line (nothing excluded)");
            }
            out.println("# values: " + query.size() + " distinct normalized: " + shown(query));
            out.printf(Locale.ROOT, "# index: %s, %,d columns, opened in %.1f s%n", indexDir,
                    searcher.columns(), openNanos / 1e9);

            List<JoinResult> results = searcher.search(query, k, exclude);
            SearchStats st = searcher.lastStats();
            out.printf(Locale.ROOT, "# search: %.2f ms, k=%d, %d results%n", st.nanos() / 1e6, k,
                    results.size());
            out.printf(Locale.ROOT, "# stats: queryValues=%d listsRead=%d postingsRead=%d "
                            + "candidates=%d%n", st.queryValues(), st.listsRead(),
                    st.postingsRead(), st.candidates());
            out.println("rank\toverlap\tsize\tcolumn\theader\tpage");
            int rank = 0;
            for (JoinResult r : results) {
                ColumnCatalog.Info info = catalog.get(r.columnKey());
                out.printf("%d\t%d\t%d\t%s\t%s\t%s%n", ++rank, r.overlap(), info.size(),
                        r.columnKey(), oneLine(info.header()), oneLine(info.page()));
            }
        }
        return 0;
    }

    /** The column with this key, read from the table store, or null if it is not there. */
    public static Column column(TableStore store, String key) throws IOException {
        int hash = key.lastIndexOf('#');
        if (hash <= 0 || hash == key.length() - 1) {
            return null;
        }
        int index;
        try {
            index = Integer.parseInt(key.substring(hash + 1));
        } catch (NumberFormatException e) {
            return null;
        }
        Table t = store.get(key.substring(0, hash));
        if (t == null) {
            return null;
        }
        for (Column c : t.columns()) {
            if (c.index() == index) {
                return c;
            }
        }
        return null;
    }

    private static String shown(Set<String> values) {
        List<String> first = new ArrayList<>();
        for (String v : values) {
            if (first.size() == SHOWN_VALUES) {
                break;
            }
            first.add(v.length() > 40 ? v.substring(0, 40) + "..." : v);
        }
        return oneLine(String.join(" | ", first)) + (values.size() > SHOWN_VALUES ? " | ..." : "");
    }

    /** Tabs and line breaks become spaces, so a field stays inside one tab-separated line. */
    static String oneLine(String s) {
        return s == null ? "" : s.replaceAll("[\\t\\r\\n]+", " ");
    }

    public static void main(String[] args) throws IOException {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        int code = run(args, out);
        out.flush();
        if (code != 0) {
            System.exit(code);
        }
    }

    private QueryCommand() {
    }
}
