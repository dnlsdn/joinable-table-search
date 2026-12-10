package it.uniroma3.jts;

import java.util.Arrays;

/**
 * Command-line entry point: {@code java -jar target/jts.jar <command> [options]}. Each command is
 * owned by one person (see the "Commands" table of CLAUDE.md); add yours to the switch.
 */
public final class Main {

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            usage();
            return;
        }
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        switch (args[0]) {
            case "sample" -> it.uniroma3.jts.data.Sampler.main(rest);
            case "shortcells" -> it.uniroma3.jts.data.ShortCells.main(rest);
            case "index" -> it.uniroma3.jts.index.ColumnIndexer.main(rest);
            case "query" -> it.uniroma3.jts.search.QueryCommand.main(rest);
            case "serve" -> it.uniroma3.jts.web.DemoServer.main(rest);
            case "stats" -> it.uniroma3.jts.stats.StatsExporter.main(rest);
            case "dump" -> it.uniroma3.jts.stats.TableDump.main(rest);
            case "verify" -> it.uniroma3.jts.verify.CorrectnessExperiments.main(rest);
            case "bench" -> it.uniroma3.jts.bench.EfficiencyExperiments.main(rest);
            default -> usage();
        }
    }

    private static void usage() {
        System.out.println("""
                Usage: java -jar target/jts.jar <command> [options]
                Commands are listed in CLAUDE.md, section "Commands".""");
    }

    private Main() {
    }
}
