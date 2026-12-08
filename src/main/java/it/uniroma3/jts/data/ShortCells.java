package it.uniroma3.jts.data;

import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * {@code jts shortcells <input> [--top 80] [--max-length 6]}: the most frequent short cell texts
 * after {@link Normalizer#clean} (placeholders not yet removed), with the number of cells and of
 * distinct tables. Used once on the sample to choose {@link Normalizer#PLACEHOLDERS}
 * (docs/dataset-format.md, "Null values").
 */
public final class ShortCells {

    public static void main(String[] args) throws IOException {
        int top = 80;
        int maxLength = 6;
        for (int a = 1; a < args.length - 1; a += 2) {
            switch (args[a]) {
                case "--top" -> top = Integer.parseInt(args[a + 1]);
                case "--max-length" -> maxLength = Integer.parseInt(args[a + 1]);
                default -> throw new IllegalArgumentException("Unknown option " + args[a]);
            }
        }
        Map<String, long[]> counts = new HashMap<>(); // text -> {cells, tables}
        long cells = 0;
        try (TableReader reader = TableReader.open(Path.of(args[0]))) {
            for (Table t : reader) {
                Set<String> inTable = new HashSet<>();
                for (Column c : t.columns()) {
                    for (String cell : c.cells()) {
                        cells++;
                        String v = Normalizer.clean(cell);
                        if (v.codePointCount(0, v.length()) > maxLength) {
                            continue;
                        }
                        long[] n = counts.computeIfAbsent(v, x -> new long[2]);
                        n[0]++;
                        if (inTable.add(v)) {
                            n[1]++;
                        }
                    }
                }
            }
        }
        System.out.printf("%d data cells; most frequent texts of at most %d characters:%n",
                cells, maxLength);
        System.out.println("     cells   tables  placeholder  text");
        final long total = cells;
        counts.entrySet().stream()
                .sorted((x, y) -> Long.compare(y.getValue()[0], x.getValue()[0]))
                .limit(top)
                .forEach(e -> System.out.printf("%10d %8d  %-11s  \"%s\" %s%n", e.getValue()[0],
                        e.getValue()[1], Normalizer.PLACEHOLDERS.contains(e.getKey()) ? "yes" : "",
                        e.getKey(), codePoints(e.getKey())));
    }

    private static String codePoints(String s) {
        StringBuilder b = new StringBuilder("[");
        s.codePoints().forEach(cp -> b.append(b.length() > 1 ? " " : "")
                .append(String.format("U+%04X", cp)));
        return b.append(']').toString();
    }

    private ShortCells() {
    }
}
