package it.uniroma3.jts.web;

import it.uniroma3.jts.data.Normalizer;
import it.uniroma3.jts.index.TableStore;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;
import it.uniroma3.jts.search.JoinResult;
import it.uniroma3.jts.search.MergeListSearcher;
import it.uniroma3.jts.search.QueryCommand;
import it.uniroma3.jts.search.SearchStats;

import java.io.Closeable;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The HTML pages of the demo ({@code jts serve}), built on the server: no JavaScript, no file
 * fetched from the internet, so the demo works offline. Every text that comes from the data is
 * escaped with {@link #esc}.
 *
 * <ul>
 *   <li>{@link #home}: look a table up by the words of its Wikipedia page, or type values;</li>
 *   <li>{@link #table}: a preview of one table, every column a link that makes it the query;</li>
 *   <li>{@link #query}: MergeList for a column (its own table excluded) or for typed values,
 *       the top k with overlap, |X|, header, page and a preview of each candidate table with
 *       the joining column highlighted and the cells whose value is in the query marked.</li>
 * </ul>
 *
 * <p>Each result row carries {@code data-key} and {@code data-overlap}, so the tests can read
 * the ranking from the page. One search at a time ({@link MergeListSearcher} is not
 * thread-safe), hence the synchronized methods.
 */
public final class DemoPages implements Closeable {

    /** Thrown for a request that cannot be answered: becomes an error page with this status. */
    public static final class BadRequest extends Exception {
        final int status;

        BadRequest(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    static final int DEFAULT_K = 10;
    static final int MAX_K = 100;
    static final int FOUND_TABLES = 20;
    static final int PREVIEW_ROWS = 8;
    static final int TABLE_ROWS = 15;
    static final int CELL_CHARS = 60;

    private final Path indexDir;
    private final MergeListSearcher searcher;
    private final TableStore store;

    private DemoPages(Path indexDir, MergeListSearcher searcher, TableStore store) {
        this.indexDir = indexDir;
        this.searcher = searcher;
        this.store = store;
    }

    public static DemoPages open(Path indexDir) throws IOException {
        MergeListSearcher searcher = MergeListSearcher.open(indexDir);
        try {
            return new DemoPages(indexDir, searcher, TableStore.open(indexDir));
        } catch (IOException | RuntimeException e) {
            searcher.close();
            throw e;
        }
    }

    // ---------------------------------------------------------------- pages

    /** Home: the two forms, and the tables whose page matches {@code words} if given. */
    public synchronized String home(String words) throws IOException {
        StringBuilder b = new StringBuilder();
        b.append("<form action=\"/\" method=\"get\"><label>Wikipedia page: <input name=\"q\" "
                + "size=\"40\" value=\"").append(esc(words == null ? "" : words))
                .append("\" autofocus></label> <button>Find tables</button></form>\n");
        b.append("<form action=\"/query\" method=\"get\"><label>or values separated by | : "
                + "<input name=\"values\" size=\"50\"></label> ").append(kField(DEFAULT_K))
                .append(" <button>Search</button></form>\n");
        if (words != null && !words.isBlank()) {
            List<TableStore.Hit> hits = store.findByPage(words, FOUND_TABLES);
            b.append("<h2>").append(hits.size() == FOUND_TABLES ? "First " : "")
                    .append(hits.size()).append(hits.size() == 1 ? " table" : " tables")
                    .append(" for “").append(esc(words))
                    .append("”</h2>\n");
            if (hits.isEmpty()) {
                b.append("<p>No table whose page contains all these words.</p>\n");
            }
            b.append("<ol class=\"found\">\n");
            for (TableStore.Hit h : hits) {
                Table t = store.get(h.id());
                b.append("<li><a href=\"/table?id=").append(url(t.id())).append("\">")
                        .append(esc(pageName(t.page()))).append("</a> <span class=\"meta\">")
                        .append(t.rows() - t.headerRows()).append(" rows, ")
                        .append(t.columnCount()).append(" columns</span><br>query with: ");
                appendColumnLinks(b, t);
                b.append("</li>\n");
            }
            b.append("</ol>\n");
        }
        return page("Joinable table search", b.toString());
    }

    /** Preview of one table; each column header is a link that runs it as a query. */
    public synchronized String table(String id) throws IOException, BadRequest {
        Table t = id == null ? null : store.get(id);
        if (t == null) {
            throw new BadRequest(404, "No table with id " + id + " in the index.");
        }
        StringBuilder b = new StringBuilder();
        b.append("<p>").append(wikiLink(t.page())).append(" <span class=\"meta\">table ")
                .append(esc(t.id())).append(", ").append(t.rows() - t.headerRows())
                .append(" rows, ").append(t.columnCount()).append(" columns</span></p>\n");
        b.append("<p>Pick the query column: ");
        appendColumnLinks(b, t);
        b.append("</p>\n");
        appendPreview(b, t, -1, Set.of(), TABLE_ROWS);
        return page(pageName(t.page()), b.toString());
    }

    /**
     * MergeList for the column {@code columnKey} (its table excluded) or, if that is null, for
     * the values typed in {@code values}.
     */
    public synchronized String query(String columnKey, String values, String kText)
            throws IOException, BadRequest {
        int k = k(kText);
        boolean byColumn = columnKey != null && !columnKey.isBlank();
        if (byColumn == (values != null && !values.isBlank())) {
            throw new BadRequest(400, "Give either a column or some values.");
        }
        StringBuilder b = new StringBuilder();
        Set<String> query;
        String exclude;
        String title;
        if (byColumn) {
            Column c = QueryCommand.column(store, columnKey);
            if (c == null) {
                throw new BadRequest(404, "Column " + columnKey + " is not in the index.");
            }
            Table t = store.get(c.tableId());
            query = c.values();
            exclude = c.tableId();
            title = "Joinable with " + label(c) + " of " + pageName(t.page());
            b.append("<h2>Query: column ").append(esc(label(c))).append(" of ")
                    .append(wikiLink(t.page())).append("</h2>\n");
            b.append("<p class=\"meta\">").append(query.size())
                    .append(" distinct values; the other columns of this table are excluded. "
                            + "Query column highlighted.</p>\n");
            appendPreview(b, t, c.index(), Set.of(), PREVIEW_ROWS);
        } else {
            query = QueryCommand.parseValues(values);
            exclude = null;
            title = "Joinable with typed values";
            b.append("<h2>Query: ").append(query.size()).append(" typed values</h2>\n<p>");
            List<String> shown = new ArrayList<>();
            for (String v : query) {
                shown.add("<span class=\"hit\">" + esc(v) + "</span>");
            }
            b.append(String.join(" | ", shown)).append("</p>\n");
        }
        b.append("<form action=\"/query\" method=\"get\">");
        if (byColumn) {
            b.append("<input type=\"hidden\" name=\"column\" value=\"").append(esc(columnKey));
        } else {
            b.append("<input type=\"hidden\" name=\"values\" value=\"").append(esc(values));
        }
        b.append("\"> ").append(kField(k)).append(" <button>Search again</button></form>\n");

        List<JoinResult> results = searcher.search(query, k, exclude);
        SearchStats st = searcher.lastStats();
        b.append(String.format(Locale.ROOT, "<p class=\"time\">MergeList: <b>%.2f ms</b> "
                        + "&middot; %d of %d query values in the index (lists read) &middot; "
                        + "%,d postings read &middot; %,d candidate columns &middot; top %d of "
                        + "%,d columns</p>\n", st.nanos() / 1e6, st.listsRead(), st.queryValues(),
                st.postingsRead(), st.candidates(), k, searcher.columns()));
        if (results.isEmpty()) {
            b.append("<p>No column shares a value with the query.</p>\n");
        }
        int rank = 0;
        for (JoinResult r : results) {
            String key = r.columnKey();
            int hash = key.lastIndexOf('#');
            Table t = store.get(key.substring(0, hash));
            int col = Integer.parseInt(key.substring(hash + 1));
            Column c = columnAt(t, col);
            b.append("<div class=\"result\" data-key=\"").append(esc(key))
                    .append("\" data-overlap=\"").append(r.overlap()).append("\">\n<h3>")
                    .append(++rank).append(". overlap <b>").append(r.overlap()).append("</b>")
                    .append(" <span class=\"meta\">(|X| = ").append(c.values().size())
                    .append(")</span> &middot; ").append(esc(label(c))).append(" &middot; ")
                    .append(wikiLink(t.page())).append(" <a class=\"meta\" href=\"/query?column=")
                    .append(url(key)).append("&amp;k=").append(k)
                    .append("\">use as query</a></h3>\n");
            appendPreview(b, t, col, query, PREVIEW_ROWS);
            b.append("</div>\n");
        }
        return page(title, b.toString());
    }

    // ---------------------------------------------------------------- pieces

    /**
     * Rows of {@code t} as an HTML table, at most {@code maxRows}. Column {@code joinCol} (-1:
     * none) is highlighted; its cells whose normalized value is in {@code query} are marked, and
     * those rows come first, so the preview shows why the column joins.
     */
    static void appendPreview(StringBuilder b, Table t, int joinCol, Set<String> query,
                              int maxRows) {
        int rows = t.rows() - t.headerRows();
        Column join = joinCol < 0 ? null : columnAt(t, joinCol);
        List<Integer> order = new ArrayList<>();
        List<Integer> rest = new ArrayList<>();
        int matching = 0;
        for (int i = 0; i < rows; i++) {
            if (join != null && isHit(join, i, query)) {
                order.add(i);
                matching++;
            } else {
                rest.add(i);
            }
        }
        order.addAll(rest);
        List<Integer> shown = order.subList(0, Math.min(maxRows, order.size()));
        b.append("<div class=\"scroll\"><table>\n<tr>");
        for (Column c : t.columns()) {
            b.append(c.index() == joinCol ? "<th class=\"join\">" : "<th>")
                    .append(esc(cut(c.header()))).append("</th>");
        }
        b.append("</tr>\n");
        for (int i : shown) {
            b.append("<tr>");
            for (Column c : t.columns()) {
                String cell = i < c.cells().size() ? c.cells().get(i) : "";
                boolean hit = c.index() == joinCol && isHit(c, i, query);
                b.append(c.index() == joinCol ? (hit ? "<td class=\"join hit\">"
                                : "<td class=\"join\">") : "<td>")
                        .append(esc(cut(cell))).append("</td>");
            }
            b.append("</tr>\n");
        }
        b.append("</table></div>\n<p class=\"meta\">").append(shown.size()).append(" of ")
                .append(rows).append(" rows shown");
        if (join != null && !query.isEmpty()) {
            b.append(", ").append(matching).append(" with a query value (marked, shown first)");
        }
        b.append("</p>\n");
    }

    private static boolean isHit(Column c, int row, Set<String> query) {
        if (query.isEmpty() || row >= c.cells().size()) {
            return false;
        }
        String v = Normalizer.normalize(c.cells().get(row));
        return v != null && query.contains(v);
    }

    private static Column columnAt(Table t, int index) {
        for (Column c : t.columns()) {
            if (c.index() == index) {
                return c;
            }
        }
        throw new IllegalStateException("No column " + index + " in table " + t.id());
    }

    private static void appendColumnLinks(StringBuilder b, Table t) {
        List<String> links = new ArrayList<>();
        for (Column c : t.columns()) {
            if (c.values().isEmpty()) {
                continue;
            }
            links.add("<a href=\"/query?column=" + url(c.key()) + "\">" + esc(label(c)) + "</a>");
        }
        b.append(links.isEmpty() ? "<span class=\"meta\">no column with values</span>"
                : String.join(" &middot; ", links));
    }

    private static String label(Column c) {
        return c.header().isBlank() ? "column " + c.index() : "“" + cut(c.header()) + "”";
    }

    private static int k(String text) throws BadRequest {
        if (text == null || text.isBlank()) {
            return DEFAULT_K;
        }
        try {
            int k = Integer.parseInt(text.trim());
            if (k >= 1 && k <= MAX_K) {
                return k;
            }
        } catch (NumberFormatException e) {
            // fall through
        }
        throw new BadRequest(400, "k must be a number from 1 to " + MAX_K + ": " + text);
    }

    private static String kField(int k) {
        return "<label>k <input name=\"k\" size=\"3\" value=\"" + k + "\"></label>";
    }

    private static String wikiLink(String page) {
        return "<a href=\"https://en.wikipedia.org/wiki/" + url(page) + "\">" + esc(pageName(page))
                + "</a>";
    }

    private static String pageName(String page) {
        return page == null || page.isBlank() ? "(no page)" : page.replace('_', ' ');
    }

    private static String cut(String s) {
        return s.length() <= CELL_CHARS ? s : s.substring(0, CELL_CHARS) + "…";
    }

    /** HTML escape of a text from the data. */
    static String esc(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '<' -> b.append("&lt;");
                case '>' -> b.append("&gt;");
                case '&' -> b.append("&amp;");
                case '"' -> b.append("&quot;");
                case '\'' -> b.append("&#39;");
                default -> b.append(ch);
            }
        }
        return b.toString();
    }

    static String url(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    /** A whole page: the content inside the common frame. */
    String page(String title, String content) {
        return "<!DOCTYPE html>\n<html lang=\"en\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<title>" + esc(title) + "</title>\n<style>\n" + CSS + "</style></head>\n"
                + "<body><header><a href=\"/\">Joinable table search</a> <span class=\"meta\">"
                + "MergeList on " + esc(indexDir.toString()) + ", "
                + String.format(Locale.ROOT, "%,d", searcher.columns()) + " columns, "
                + String.format(Locale.ROOT, "%,d", store.size()) + " tables</span></header>\n"
                + "<main>\n" + content + "</main></body></html>\n";
    }

    /** Error page for a {@link BadRequest}. */
    String error(BadRequest e) {
        return page("Error", "<p class=\"error\">" + esc(e.getMessage())
                + "</p><p><a href=\"/\">Back</a></p>\n");
    }

    private static final String CSS = """
            body { font: 15px/1.4 -apple-system, "Segoe UI", Helvetica, Arial, sans-serif;
                   margin: 0; color: #222; background: #fff; }
            header { padding: 10px 24px; border-bottom: 1px solid #ddd; background: #f7f7f7; }
            header a { font-weight: 600; color: #222; text-decoration: none; }
            main { padding: 8px 24px 40px; max-width: 1200px; }
            h2 { font-size: 18px; margin: 18px 0 6px; }
            h3 { font-size: 15px; font-weight: normal; margin: 22px 0 6px; }
            form { margin: 10px 0; }
            input, button { font: inherit; }
            a { color: #1a5fb4; }
            .meta { color: #666; font-size: 13px; }
            .time { background: #f2f6fb; border-left: 3px solid #1a5fb4; padding: 6px 10px; }
            .error { color: #a40000; }
            .found li { margin-bottom: 8px; }
            .scroll { overflow-x: auto; }
            table { border-collapse: collapse; font-size: 13px; }
            th, td { border: 1px solid #ddd; padding: 3px 6px; text-align: left;
                     vertical-align: top; white-space: nowrap; }
            th { background: #f4f4f4; }
            .join { background: #fff7d6; }
            th.join { background: #f5e6a8; }
            .hit { font-weight: 700; }
            td.hit { background: #f5e6a8; }
            span.hit { background: #f5e6a8; padding: 0 3px; }
            """;

    @Override
    public void close() throws IOException {
        try {
            searcher.close();
        } finally {
            store.close();
        }
    }
}
