package it.uniroma3.jts.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.uniroma3.jts.model.Table;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

/** Reservoir sampling: sizes, order, determinism, and the probability n / N of each table. */
class SamplerTest {

    private static List<Table> tables(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> new Table("t" + i, "p", 0, 0, -1, List.of())).toList();
    }

    private static List<String> ids(List<Table> ts) {
        return ts.stream().map(Table::id).toList();
    }

    @Test
    void fewerTablesThanNKeepsAllInOrder() {
        assertEquals(List.of("t0", "t1", "t2"), ids(Sampler.sample(tables(3).iterator(), 5, 1)));
    }

    @Test
    void sizeOrderAndDeterminism() {
        List<String> a = ids(Sampler.sample(tables(1000).iterator(), 50, 42));
        assertEquals(50, a.size());
        assertEquals(50, a.stream().distinct().count());
        for (int i = 1; i < a.size(); i++) {  // archive order
            assertTrue(Integer.parseInt(a.get(i - 1).substring(1))
                    < Integer.parseInt(a.get(i).substring(1)));
        }
        assertEquals(a, ids(Sampler.sample(tables(1000).iterator(), 50, 42)));
    }

    /**
     * Independent check of uniformity: with N = 10 and n = 3, every table must be kept with
     * probability 3/10. Over 20,000 seeds each table's frequency must be within 0.3 +- 0.015
     * (the standard deviation of the frequency is sqrt(0.3 * 0.7 / 20000) = 0.0032, so 0.015 is
     * more than four of them: a correct sampler fails this with negligible probability).
     */
    @Test
    void everyTableHasTheSameProbability() {
        int runs = 20_000;
        int[] kept = new int[10];
        for (int seed = 0; seed < runs; seed++) {
            for (Table t : Sampler.sample(tables(10).iterator(), 3, seed)) {
                kept[Integer.parseInt(t.id().substring(1))]++;
            }
        }
        for (int i = 0; i < 10; i++) {
            double f = kept[i] / (double) runs;
            assertTrue(Math.abs(f - 0.3) < 0.015, "table " + i + " kept with frequency " + f);
        }
    }
}
