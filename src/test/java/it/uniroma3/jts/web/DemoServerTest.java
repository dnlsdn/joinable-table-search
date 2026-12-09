package it.uniroma3.jts.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.uniroma3.jts.data.TableReader;
import it.uniroma3.jts.index.ColumnIndexer;
import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;
import it.uniroma3.jts.search.JoinResult;
import it.uniroma3.jts.verify.ToyCases;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The demo server on the index of {@code data/toy}, through real HTTP requests: the ranking on
 * the page must be the one computed by hand in {@code data/toy/expected.json} (D2); the marked
 * cells must be the ones counted by hand in the CSV files; data from the tables must be escaped.
 */
class DemoServerTest {

    @TempDir
    static Path dir;

    static DemoServer server;
    static final HttpClient HTTP = HttpClient.newHttpClient();

    @BeforeAll
    static void start() throws IOException {
        Path index = dir.resolve("toy");
        try (TableReader r = TableReader.open(Path.of("data", "toy"))) {
            ColumnIndexer.build(r, index, 1.0, 42);
        }
        server = DemoServer.start(index, 0);
    }

    @AfterAll
    static void stop() throws IOException {
        server.close();
    }

    record Page(int status, String html) {
    }

    static Page get(DemoServer s, String pathAndQuery) throws IOException, InterruptedException {
        HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(
                        URI.create("http://localhost:" + s.port() + pathAndQuery)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertTrue(r.headers().firstValue("Content-Type").orElse("").contains("utf-8"));
        return new Page(r.statusCode(), r.body());
    }

    static Page get(String pathAndQuery) throws IOException, InterruptedException {
        return get(server, pathAndQuery);
    }

    static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static final Pattern RESULT = Pattern.compile(
            "<div class=\"result\" data-key=\"([^\"]+)\" data-overlap=\"(\\d+)\">");

    /** The ranking shown on a result page. */
    static List<JoinResult> ranking(String html) {
        List<JoinResult> out = new ArrayList<>();
        Matcher m = RESULT.matcher(html);
        while (m.find()) {
            out.add(new JoinResult(m.group(1).replace("&quot;", "\"").replace("&amp;", "&"),
                    Integer.parseInt(m.group(2))));
        }
        return out;
    }

    /** The HTML of the result block of one column. */
    static String block(String html, String key) {
        int start = html.indexOf("data-key=\"" + key + "\"");
        assertTrue(start >= 0, "no result " + key);
        int end = html.indexOf("<div class=\"result\"", start);
        return html.substring(start, end < 0 ? html.length() : end);
    }

    static int count(String s, String what) {
        int n = 0;
        for (int i = s.indexOf(what); i >= 0; i = s.indexOf(what, i + 1)) {
            n++;
        }
        return n;
    }

    @Test
    void rankingIsTheHandMadeOne() throws Exception {
        int checked = 0;
        for (ToyCases.Case c : ToyCases.load()) {
            String q;
            if (c.column() != null) {
                if (c.values().isEmpty()) {
                    continue; // E2: not in the index, see errorsAreGivenAsPages
                }
                q = "/query?column=" + enc(c.column()) + "&k=" + c.k();
            } else if (c.exclude() == null) {
                q = "/query?values=" + enc(String.join("|", c.values())) + "&k=" + c.k();
            } else {
                continue; // a value query with exclusion cannot be asked from the page
            }
            Page p = get(q);
            assertEquals(200, p.status(), c.id());
            assertEquals(c.expected(), ranking(p.html()), c.id());
            checked++;
        }
        assertTrue(checked >= 15, "cases checked: " + checked);
    }

    @Test
    void previewMarksTheMatchingCells() throws Exception {
        // slide-x01.csv: header X1, rows Roma, La Spezia, Milano, Torino; the query has
        // Roma, La Spezia, Milano, Vienna, so 3 of its 4 rows are marked, and they come first
        Page p = get("/query?values=" + enc("Roma|La Spezia|Milano|Vienna") + "&k=4");
        String x1 = block(p.html(), "slide-x01#0");
        assertEquals(3, count(x1, "<td class=\"join hit\">"));
        assertEquals(1, count(x1, "<td class=\"join\">"));
        assertEquals(1, count(x1, "<th class=\"join\">X1</th>"));
        assertTrue(x1.indexOf(">Milano<") < x1.indexOf(">Torino<"), "matching rows first");
        assertTrue(x1.contains("4 of 4 rows shown, 3 with a query value"));
        assertTrue(p.html().contains("3 of 4 query values in the index"));
        assertTrue(p.html().contains("24 postings read"));
    }

    @Test
    void columnQueryExcludesItsTableAndHighlightsTheQueryColumn() throws Exception {
        // self-a has two columns; F1 (expected.json) says self-a#1 must not be returned
        Page p = get("/query?column=" + enc("self-a#0") + "&k=3");
        assertEquals(200, p.status());
        assertFalse(p.html().contains("data-key=\"self-a#"), "own table excluded");
        String query = p.html().substring(0, p.html().indexOf("<div class=\"result\""));
        assertEquals(1, count(query, "<th class=\"join\">"), "query column highlighted");
    }

    @Test
    void tablesAreFoundByPageWords() throws Exception {
        // data/toy has norm-a.csv .. norm-d.csv; a CSV table's page is its file name
        Page p = get("/?q=norm");
        assertEquals(200, p.status());
        for (String id : List.of("norm-a", "norm-b", "norm-c", "norm-d")) {
            assertTrue(p.html().contains("href=\"/table?id=" + id + "\""), id);
        }
        assertEquals(4, count(p.html(), "href=\"/table?id="));
        assertTrue(p.html().contains("href=\"/query?column=norm-a%230\""), "column link");
        assertTrue(get("/?q=no+such+page").html().contains("No table whose page"));

        Page t = get("/table?id=ex1");
        assertEquals(200, t.status());
        assertTrue(t.html().contains("href=\"/query?column=ex1%230\""));
    }

    @Test
    void errorsAreGivenAsPages() throws Exception {
        Map<String, Integer> expected = Map.of(
                "/table?id=no-such-table", 404,
                "/query?column=" + enc("nulls-c#0"), 404,
                "/query?column=" + enc("ex1#99"), 404,
                "/query?values=roma&k=0", 400,
                "/query?values=roma&k=abc", 400,
                "/query?values=roma&k=101", 400,
                "/query?column=" + enc("ex1#0") + "&values=roma", 400,
                "/query", 400,
                "/nowhere", 404);
        for (var e : expected.entrySet()) {
            Page p = get(e.getKey());
            assertEquals(e.getValue(), p.status(), e.getKey());
            assertTrue(p.html().contains("class=\"error\""), e.getKey());
        }
    }

    @Test
    void textFromTheDataIsEscaped() throws Exception {
        String evil = "<script>alert(1)</script>";
        Set<String> values = Set.of("roma", "a & b");
        Table t = new Table("t\"1", "Page_<b>", 3, 1, -1, List.of(
                new Column("t\"1", 0, evil, List.of("Roma", "a & b"), values)));
        Path idx = dir.resolve("evil");
        ColumnIndexer.build(List.of(t).iterator(), idx, 1.0, 42);
        try (DemoServer s = DemoServer.start(idx, 0)) {
            for (String q : List.of("/?q=page", "/table?id=" + enc("t\"1"),
                    "/query?values=" + enc("Roma|a & b"))) {
                String html = get(s, q).html();
                assertFalse(html.contains("<script>"), q);
                assertFalse(html.contains("Page <b>"), q);
                assertTrue(html.contains("Page &lt;b&gt;"), q);
            }
            String html = get(s, "/query?values=" + enc("Roma|a & b")).html();
            assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
            assertTrue(html.contains(">a &amp; b<"));
            assertEquals(List.of(new JoinResult("t\"1#0", 2)),
                    ranking(html));
        }
    }

    @Test
    void queryStringIsDecoded() {
        assertEquals(Map.of("values", "a|b c", "k", "5"),
                DemoServer.params("values=a%7Cb+c&k=5&k=7"));
        assertEquals(Map.of("column", "x#0"), DemoServer.params("column=x%230"));
        assertEquals(Map.of(), DemoServer.params(null));
    }
}
