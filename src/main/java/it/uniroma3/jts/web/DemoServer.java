package it.uniroma3.jts.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * {@code jts serve <indexDir> [--port 8080]}: the demo page, served by the JDK's built-in
 * {@link HttpServer} (no dependency) on this computer only (loopback address), so it works
 * offline and is not reachable from the network of the classroom.
 *
 * <p>Routes: {@code /} (find a table by page, or type values), {@code /table?id=...},
 * {@code /query?column=<tableId#index>&k=10} and {@code /query?values=a|b|c&k=10}. The pages
 * are built by {@link DemoPages}.
 */
public final class DemoServer implements AutoCloseable {

    private final HttpServer server;
    private final DemoPages pages;

    private DemoServer(HttpServer server, DemoPages pages) {
        this.server = server;
        this.pages = pages;
    }

    /** Opens the index and starts serving on {@code port} (0: any free port). */
    public static DemoServer start(Path indexDir, int port) throws IOException {
        DemoPages pages = DemoPages.open(indexDir);
        HttpServer server;
        try {
            server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        } catch (IOException e) {
            pages.close();
            throw e;
        }
        DemoServer demo = new DemoServer(server, pages);
        server.createContext("/", demo::handle);
        server.start();
        return demo;
    }

    /** The port actually used. */
    public int port() {
        return server.getAddress().getPort();
    }

    private void handle(HttpExchange ex) throws IOException {
        int status = 200;
        String html;
        try {
            if (!"GET".equals(ex.getRequestMethod())) {
                throw new DemoPages.BadRequest(405, "Only GET is supported.");
            }
            URI uri = ex.getRequestURI();
            Map<String, String> p = params(uri.getRawQuery());
            html = switch (uri.getPath()) {
                case "/" -> pages.home(p.get("q"));
                case "/table" -> pages.table(p.get("id"));
                case "/query" -> pages.query(p.get("column"), p.get("values"), p.get("k"));
                default -> throw new DemoPages.BadRequest(404, "No page " + uri.getPath());
            };
        } catch (DemoPages.BadRequest e) {
            status = e.status;
            html = pages.error(e);
        } catch (RuntimeException | IOException e) {
            status = 500;
            html = pages.error(new DemoPages.BadRequest(500, "Error: " + e));
            e.printStackTrace();
        }
        byte[] body = html.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        ex.sendResponseHeaders(status, body.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(body);
        }
    }

    /** Parameters of a query string ("+" and %XX decoded as UTF-8); the first of a name wins. */
    static Map<String, String> params(String rawQuery) {
        Map<String, String> p = new HashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return p;
        }
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            String name = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq),
                    StandardCharsets.UTF_8);
            String value = eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1),
                    StandardCharsets.UTF_8);
            p.putIfAbsent(name, value);
        }
        return p;
    }

    @Override
    public void close() throws IOException {
        server.stop(0);
        pages.close();
    }

    /** {@code jts serve <indexDir> [--port 8080]} */
    public static void main(String[] args) throws IOException {
        if (args.length < 1 || args.length % 2 == 0) {
            System.out.println("Usage: jts serve <indexDir> [--port 8080]");
            System.exit(2);
        }
        Path indexDir = Path.of(args[0]);
        int port = 8080;
        for (int a = 1; a < args.length; a += 2) {
            if (!args[a].equals("--port")) {
                System.out.println("Unknown option " + args[a]);
                System.exit(2);
            }
            port = Integer.parseInt(args[a + 1]);
        }
        if (!Files.isDirectory(indexDir.resolve("tables"))) {
            System.out.println("No index in " + indexDir + " (build it with jts index).");
            System.exit(2);
        }
        long start = System.nanoTime();
        DemoServer demo = start(indexDir, port);
        System.out.printf(java.util.Locale.ROOT, "Index %s opened in %.1f s.%nOpen http://localhost:%d/ in the browser "
                + "(Ctrl+C to stop).%n", indexDir, (System.nanoTime() - start) / 1e9, demo.port());
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                demo.close();
            } catch (IOException e) {
                // stopping anyway
            }
        }));
    }
}
