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
 * escaped with {@link #esc}. The look is that of the team's homework 4 search page: dark band
 * with the search forms, light grey page, white panels, thin rules, colours of the slides.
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
    /** Fewer rows for the query table, so the time and the first result are on the screen. */
    static final int QUERY_ROWS = 5;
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
        if (words != null && !words.isBlank()) {
            List<TableStore.Hit> hits = store.findByPage(words, FOUND_TABLES);
            b.append("<h2>").append(hits.size() == FOUND_TABLES ? "First " : "")
                    .append(hits.size()).append(hits.size() == 1 ? " table" : " tables")
                    .append(" for “").append(esc(words))
                    .append("”</h2>\n");
            if (hits.isEmpty()) {
                b.append("<p>No table whose page contains all these words.</p>\n");
            }
            b.append("<ol class=\"panel found\">\n");
            for (TableStore.Hit h : hits) {
                Table t = store.get(h.id());
                b.append("<li><a href=\"/table?id=").append(url(t.id())).append("\">")
                        .append(esc(pageName(t.page()))).append("</a> <span class=\"meta\">")
                        .append(t.rows() - t.headerRows()).append(" rows, ")
                        .append(t.columnCount()).append(" columns</span><br><span class=\"pick\">query with: ");
                appendColumnLinks(b, t);
                b.append("</span></li>\n");
            }
            b.append("</ol>\n");
        } else {
            b.append("<p class=\"intro\">Find a table by its Wikipedia page and pick one of its "
                    + "columns, or type some values: MergeList returns the k columns that share "
                    + "the most values with the query.</p>\n");
        }
        return page("Joinable table search", b.toString(), new Forms(words, null, DEFAULT_K,
                true));
    }

    /** Preview of one table; each column header is a link that runs it as a query. */
    public synchronized String table(String id) throws IOException, BadRequest {
        Table t = id == null ? null : store.get(id);
        if (t == null) {
            throw new BadRequest(404, "No table with id " + id + " in the index.");
        }
        StringBuilder b = new StringBuilder();
        b.append("<section class=\"panel doc\">\n<h2 class=\"title\">").append(wikiLink(t.page()))
                .append("</h2>\n<p class=\"meta\">table ").append(esc(t.id())).append(", ")
                .append(t.rows() - t.headerRows()).append(" rows, ").append(t.columnCount())
                .append(" columns</p>\n");
        b.append("<p>Pick the query column: ");
        appendColumnLinks(b, t);
        b.append("</p>\n");
        appendPreview(b, t, -1, Set.of(), TABLE_ROWS);
        b.append("</section>\n");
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
            b.append("<section class=\"panel doc\">\n<form class=\"again\" action=\"/query\" method=\"get\"><input type=\"hidden\" "
                    + "name=\"column\" value=\"").append(esc(columnKey)).append("\">")
                    .append(kField(k)).append(" <button>Search again</button></form>\n");
            b.append("<h2 class=\"title\">Query: column ")
                    .append(esc(label(c))).append(" of ")
                    .append(wikiLink(t.page())).append("</h2>\n");
            b.append("<p class=\"meta\">").append(query.size())
                    .append(" distinct values; the other columns of this table are excluded. "
                            + "Query column highlighted.</p>\n");
            appendPreview(b, t, c.index(), Set.of(), QUERY_ROWS);
        } else {
            query = QueryCommand.parseValues(values);
            exclude = null;
            title = "Joinable with typed values";
            b.append("<section class=\"panel doc\">\n<h2 class=\"title\">Query: ")
                    .append(query.size()).append(" typed values</h2>\n<p>");
            List<String> shown = new ArrayList<>();
            for (String v : query) {
                shown.add("<span class=\"hit\">" + esc(v) + "</span>");
            }
            b.append(String.join(" | ", shown)).append("</p>\n");
        }
        b.append("</section>\n");

        List<JoinResult> results = searcher.search(query, k, exclude);
        SearchStats st = searcher.lastStats();
        b.append(String.format(Locale.ROOT, "<p class=\"time\">MergeList: <b>%.2f ms</b> "
                        + "&middot; %d of %d query values in the index (lists read) &middot; "
                        + "%,d postings read &middot; %,d candidate columns &middot; top %d of "
                        + "%,d columns</p>\n", st.nanos() / 1e6, st.listsRead(), st.queryValues(),
                st.postingsRead(), st.candidates(), k, searcher.columns()));
        b.append("<div class=\"panel results\">\n");
        if (results.isEmpty()) {
            b.append("<p class=\"none\">No column shares a value with the query.</p>\n");
        }
        int rank = 0;
        for (JoinResult r : results) {
            String key = r.columnKey();
            int hash = key.lastIndexOf('#');
            Table t = store.get(key.substring(0, hash));
            int col = Integer.parseInt(key.substring(hash + 1));
            Column c = columnAt(t, col);
            b.append("<div class=\"result\" data-key=\"").append(esc(key))
                    .append("\" data-overlap=\"").append(r.overlap()).append("\">\n<h3>"
                            + "<span class=\"rank\">").append(++rank).append("</span>")
                    .append(esc(label(c))).append(" &middot; ").append(wikiLink(t.page()))
                    .append("</h3>\n<p class=\"facts\">overlap <b>").append(r.overlap())
                    .append("</b> <span class=\"meta\">(|X| = ").append(c.values().size())
                    .append(") &middot; <a href=\"/query?column=").append(url(key))
                    .append("&amp;k=").append(k).append("\">use as query</a></span></p>\n");
            appendPreview(b, t, col, query, PREVIEW_ROWS);
            b.append("</div>\n");
        }
        b.append("</div>\n");
        return page(title, b.toString(), new Forms(null, byColumn ? null : values, k, false));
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

    /** What the two forms of the header show: page words, typed values, k, cursor in the first. */
    private record Forms(String words, String values, int k, boolean focus) {
    }

    /** A whole page with empty search forms. */
    String page(String title, String content) {
        return page(title, content, new Forms(null, null, DEFAULT_K, false));
    }

    /** A whole page: the content inside the common frame, with the search forms in the header. */
    private String page(String title, String content, Forms f) {
        return "<!DOCTYPE html>\n<html lang=\"en\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<title>" + esc(title) + "</title>\n<style>\n" + CSS + "</style></head>\n"
                + "<body><header><div class=\"wrap\">\n"
                + "<h1><a href=\"/\">Joinable table search</a></h1>\n<p class=\"tagline\">"
                + "MergeList on " + esc(indexDir.toString()) + ": "
                + String.format(Locale.ROOT, "%,d", searcher.columns()) + " columns of "
                + String.format(Locale.ROOT, "%,d", store.size()) + " Wikipedia tables</p>\n"
                + "<div class=\"frame\">\n<form action=\"/\" method=\"get\">"
                + "<input type=\"search\" name=\"q\" value=\"" + esc(f.words())
                + "\" placeholder=\"Wikipedia page\" aria-label=\"Wikipedia page\""
                + (f.focus() ? " autofocus" : "") + "><button>Find tables</button></form>\n"
                + "<form action=\"/query\" method=\"get\">"
                + "<input type=\"search\" name=\"values\" value=\"" + esc(f.values())
                + "\" placeholder=\"or values separated by |\" aria-label=\"Values separated by |\">"
                + kField(f.k()) + "<button>Search</button></form>\n</div></div></header>\n"
                + "<main class=\"wrap\">\n" + content + "</main>\n"
                + "<footer><div class=\"wrap\">Tables from the English Wikipedia (dataset of the "
                + "Mentor project, Roma Tre); each result links to its page. Homework 5, "
                + "Ingegneria dei Dati, Roma Tre.</div></footer></body></html>\n";
    }

    /** Error page for a {@link BadRequest}. */
    String error(BadRequest e) {
        return page("Error", "<p class=\"error\">" + esc(e.getMessage())
                + "</p><p><a href=\"/\">Back</a></p>\n");
    }

    private static final String CSS = """
            :root { --page: #f1f1f1; --paper: #fff; --ink: #181818; --muted: #6b7275; --line: #d6d9da;
                    --night: #141414; --slate: #23373b; --orange: #eb811b; --soft: #fdf1e5; --mark: #fbe3cb;
                    --mono: "SF Mono", Menlo, Consolas, "Courier New", monospace; }
            * { box-sizing: border-box; }
            body { margin: 0; background: var(--page); color: var(--ink);
                   font: 15px/1.5 Inter, "Helvetica Neue", Helvetica, Arial, sans-serif;
                   -webkit-font-smoothing: antialiased; }
            .wrap { max-width: 1200px; margin: 0 auto; padding: 0 24px; }
            a { color: var(--ink); text-underline-offset: 3px; }
            a:hover { text-decoration-color: var(--orange); }

            header { background: var(--night); color: #fff; padding: 24px 0 26px; }
            h1 { margin: 0 0 4px; font-size: 34px; font-weight: 300; letter-spacing: -0.02em;
                 line-height: 1.1; }
            h1 a { color: #fff; text-decoration: none; }
            .tagline { margin: 0 0 22px; color: #a7adb0; font-size: 14px; font-weight: 300; }
            .frame { position: relative; padding: 14px; display: grid; gap: 10px 28px;
                     grid-template-columns: minmax(0, 5fr) minmax(0, 6fr); }
            .frame::before, .frame::after { content: ""; position: absolute; width: 14px; height: 14px;
                 border: 0 solid #8b9295; pointer-events: none; }
            .frame::before { top: 0; left: 0; border-top-width: 1px; border-left-width: 1px; }
            .frame::after { right: 0; bottom: 0; border-right-width: 1px; border-bottom-width: 1px; }
            form { display: flex; gap: 10px; align-items: center; }
            label { display: inline-flex; align-items: center; gap: 8px; font-size: 14px; }
            input, button { font-family: inherit; border-radius: 0; }
            input { height: 44px; padding: 0 12px; font-size: 15px; color: var(--ink); background: #fff;
                    border: 1px solid #fff; outline: none; -webkit-appearance: none; appearance: none; }
            input[type="search"] { flex: 1; min-width: 0; font-size: 17px; }
            input:focus { border-color: var(--orange); box-shadow: inset 0 0 0 1px var(--orange); }
            input[name="k"] { width: 56px; text-align: center; }
            button { height: 44px; padding: 0 22px; white-space: nowrap; font-size: 15px; color: #fff;
                     background: var(--orange); border: 1px solid var(--orange); cursor: pointer; }
            button:hover { background: #d4700e; border-color: #d4700e; }
            .again { float: right; margin-left: 16px; }
            .again input { height: 34px; border-color: var(--line); }
            .again button { height: 34px; padding: 0 16px; font-size: 13px;
                            color: var(--ink); background: var(--paper); border-color: var(--ink); }
            .again button:hover { color: #fff; background: var(--ink); border-color: var(--ink); }

            main.wrap { margin-top: 28px; min-height: 40vh; }
            .intro { max-width: 68ch; color: var(--muted); }
            h2 { margin: 0 0 10px; font-size: 13px; font-weight: 500; letter-spacing: 0.01em; }
            h2.title { margin: 0 0 4px; font-size: 24px; font-weight: 300; letter-spacing: -0.01em;
                       line-height: 1.25; }
            .panel { margin: 0 0 24px; background: var(--paper); border: 1px solid var(--line); }
            .doc { padding: 22px 24px; }
            .doc p { margin: 0 0 12px; }
            .meta { color: var(--muted); font-size: 13px; }
            .meta a { color: var(--muted); }
            .error { color: #a40000; }
            .found { list-style: none; padding: 0; counter-reset: n; }
            .found li { position: relative; padding: 14px 18px 14px 54px;
                        border-bottom: 1px solid var(--line); counter-increment: n; }
            .found li:last-child { border-bottom: none; }
            .found li::before { content: counter(n); position: absolute; left: 0; top: 18px; width: 36px;
                        color: var(--muted); font: 12px var(--mono); text-align: right; }
            .found li > a { font-size: 18px; text-decoration: none; }
            .found li > a:hover { text-decoration: underline; text-decoration-color: var(--orange); }
            .pick { font-size: 14px; color: var(--muted); }

            .time { margin: 0; padding: 10px 18px; color: #fff; background: var(--slate);
                    font-size: 14px; }
            .time b { color: #ffb066; font-size: 16px; }
            .none { margin: 0; padding: 16px 18px; color: var(--muted); }
            .result { padding: 16px 18px 10px 54px; border-bottom: 1px solid var(--line); }
            .result:last-child { border-bottom: none; }
            h3 { position: relative; margin: 0; font-size: 18px; font-weight: 400; line-height: 1.3;
                 letter-spacing: -0.01em; }
            .rank { position: absolute; left: -54px; top: 5px; width: 36px; color: var(--muted);
                    font: 12px var(--mono); letter-spacing: 0; text-align: right; }
            .facts { margin: 2px 0 10px; font-size: 14px; }
            .facts b { color: #b85c06; font-size: 16px; }
            .scroll { overflow-x: auto; }
            .scroll + .meta { margin: 6px 0 4px; font-size: 12.5px; }
            table { border-collapse: collapse; font-size: 13px; }
            th, td { padding: 4px 10px; border: 1px solid var(--line); text-align: left;
                     vertical-align: top; white-space: nowrap; }
            th { height: 29px; font-weight: 500; color: #3d4447; background: var(--page); }
            td.join { background: var(--soft); }
            th.join { color: #fff; background: var(--orange); }
            .hit { font-weight: 700; }
            td.hit { background: var(--mark); }
            span.hit { padding: 0 5px; background: var(--mark); }

            footer { margin-top: 48px; padding: 18px 0 28px; border-top: 1px solid var(--line);
                     color: var(--muted); font-size: 12px; }
            @media (max-width: 760px) {
              .wrap { padding: 0 16px; }
              h1 { font-size: 28px; }
              .frame { grid-template-columns: minmax(0, 1fr); }
              .again { float: none; margin: 0 0 12px; }
              button { padding: 0 14px; }
              .doc { padding: 16px; }
              .result { padding-left: 40px; }
              .rank { left: -40px; width: 28px; }
            }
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
