package it.uniroma3.jts.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

/** Step D5: the statistics of the efficiency reports, against values worked out by hand. */
class MeasuresTest {

    private static double[] oneTo(int n) {
        return IntStream.rangeClosed(1, n).asDoubleStream().toArray();
    }

    @Test
    void medianOddEvenAndUnsorted() {
        assertEquals(2.0, Measures.median(new double[]{3, 1, 2}));
        assertEquals(2.5, Measures.median(new double[]{4, 1, 3, 2}));
        assertEquals(7.0, Measures.median(new double[]{7}));
        // five repetitions: the third smallest, whatever the outliers
        assertEquals(1.1, Measures.median(new double[]{1.1, 90, 1.0, 1.2, 0.9}));
        assertThrows(IllegalArgumentException.class, () -> Measures.median(new double[0]));
    }

    @Test
    void percentileByNearestRank() {
        // 20 values: p95 = the value of rank ceil(0.95 * 20) = 19 (not 20: floating 0.95*20)
        assertEquals(19.0, Measures.percentile(oneTo(20), 95));
        // 10 values: rank ceil(9.5) = 10, the maximum
        assertEquals(10.0, Measures.percentile(oneTo(10), 95));
        assertEquals(5.0, Measures.percentile(oneTo(10), 50));
        assertEquals(95.0, Measures.percentile(oneTo(100), 95));
        assertEquals(190.0, Measures.percentile(oneTo(200), 95));
        assertEquals(5.0, Measures.percentile(new double[]{5}, 95));
        // order of the input does not matter
        assertEquals(19.0, Measures.percentile(new double[]{20, 3, 19, 1, 2, 4, 5, 6, 7, 8, 9,
                10, 11, 12, 13, 14, 15, 16, 17, 18}, 95));
        assertThrows(IllegalArgumentException.class, () -> Measures.percentile(oneTo(3), 0));
    }

    @Test
    void linearFitOnPointsWorkedOutByHand() {
        // on a line: y = 1 + 2x, R² = 1
        Measures.Fit exact = Measures.linearFit(new double[]{0, 1, 2}, new double[]{1, 3, 5});
        assertEquals(1.0, exact.intercept(), 1e-12);
        assertEquals(2.0, exact.slope(), 1e-12);
        assertEquals(1.0, exact.r2(), 1e-12);
        // (0,0) (1,1) (2,0) (3,1): mean x 1.5, mean y 0.5, Sxy = 1, Sxx = 5 -> slope 0.2,
        // intercept 0.2; residuals -0.2 0.6 -0.6 0.2 -> SSres 0.8, SStot 1 -> R² = 0.2
        Measures.Fit f = Measures.linearFit(new double[]{0, 1, 2, 3}, new double[]{0, 1, 0, 1});
        assertEquals(0.2, f.slope(), 1e-12);
        assertEquals(0.2, f.intercept(), 1e-12);
        assertEquals(0.2, f.r2(), 1e-12);
        assertEquals(4, f.n());
        assertThrows(IllegalArgumentException.class,
                () -> Measures.linearFit(new double[]{1, 1}, new double[]{0, 2}));
    }
}
