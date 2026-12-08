package it.uniroma3.jts.data;

import com.fasterxml.jackson.core.JsonGenerator;

import it.uniroma3.jts.model.Table;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.zip.GZIPOutputStream;

/**
 * Uniform random sample of n tables in one pass, with reservoir sampling (algorithm R): the first
 * n tables fill the reservoir; table number i (from 0) then replaces a random slot with
 * probability n / (i + 1). At the end every table of the collection has had the same probability
 * n / N of being kept, without knowing N in advance and with only n tables in memory. The sample
 * is written in the order of the archive, so the output depends only on the seed.
 */
public final class Sampler {

    private record Kept(long position, Table table) {
    }

    /** The sample, in the order in which the tables appear in {@code tables}. */
    public static List<Table> sample(Iterator<Table> tables, int n, long seed) {
        Random random = new Random(seed);
        List<Kept> reservoir = new ArrayList<>(n);
        long i = 0;
        while (tables.hasNext()) {
            Table t = tables.next();
            if (i < n) {
                reservoir.add(new Kept(i, t));
            } else {
                long j = random.nextLong(i + 1);
                if (j < n) {
                    reservoir.set((int) j, new Kept(i, t));
                }
            }
            i++;
        }
        reservoir.sort(Comparator.comparingLong(Kept::position));
        return reservoir.stream().map(Kept::table).toList();
    }

    /** Writes tables in our sample format, gzip-compressed if the name ends with ".gz". */
    public static void write(List<Table> tables, Path out) throws IOException {
        Path parent = out.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (OutputStream raw = new BufferedOutputStream(Files.newOutputStream(out), 1 << 16);
             OutputStream os = out.toString().endsWith(".gz") ? new GZIPOutputStream(raw) : raw;
             JsonGenerator g = TableReader.JSON.createGenerator(os)) {
            g.setRootValueSeparator(null);
            for (Table t : tables) {
                SampleFormat.write(g, t);
                g.writeRaw('\n');
            }
        }
    }

    /** {@code jts sample <input> <output> [--n 5000] [--seed 42]} */
    public static void main(String[] args) throws IOException {
        if (args.length < 2) {
            System.out.println("Usage: jts sample <input> <output.jsonl.gz> [--n 5000] [--seed 42] [--limit N]");
            return;
        }
        int n = 5000;
        long seed = 42;
        long limit = Long.MAX_VALUE; // read only the first tables: for quick checks, not the sample
        for (int a = 2; a < args.length - 1; a += 2) {
            switch (args[a]) {
                case "--n" -> n = Integer.parseInt(args[a + 1]);
                case "--seed" -> seed = Long.parseLong(args[a + 1]);
                case "--limit" -> limit = Long.parseLong(args[a + 1]);
                default -> throw new IllegalArgumentException("Unknown option " + args[a]);
            }
        }
        long start = System.nanoTime();
        List<Table> sample;
        ReadStats stats;
        try (TableReader reader = TableReader.open(Path.of(args[0]))) {
            final long max = limit;
            Iterator<Table> input = new Iterator<>() {
                long read;

                public boolean hasNext() {
                    return read < max && reader.hasNext();
                }

                public Table next() {
                    read++;
                    return reader.next();
                }
            };
            sample = sample(input, n, seed);
            stats = reader.stats();
        }
        write(sample, Path.of(args[1]));
        System.out.printf("Sampled %d tables (seed %d) into %s in %.1f s%n", sample.size(), seed,
                args[1], (System.nanoTime() - start) / 1e9);
        System.out.println("Peculiarities met while reading (zero unless reading the archive):");
        System.out.println(stats);
    }

    private Sampler() {
    }
}
