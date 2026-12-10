package it.uniroma3.jts.bench;

import java.util.Arrays;

/**
 * The few statistics the efficiency experiments report, written out so that they can be checked
 * by hand ({@code MeasuresTest}) and recomputed independently in Python
 * ({@code bench/efficiency_figures.py}, with numpy/scipy).
 */
public final class Measures {

    /** Median: the middle value, or the mean of the two middle values when n is even. */
    public static double median(double[] xs) {
        if (xs.length == 0) {
            throw new IllegalArgumentException("median of nothing");
        }
        double[] s = xs.clone();
        Arrays.sort(s);
        int n = s.length;
        return n % 2 == 1 ? s[n / 2] : (s[n / 2 - 1] + s[n / 2]) / 2;
    }

    /**
     * Percentile by the nearest-rank rule: the smallest value such that at least p% of the values
     * are less than or equal to it, i.e. the value of rank ceil(p/100 * n) in sorted order. It is
     * always one of the measured values (no interpolation).
     */
    public static double percentile(double[] xs, double p) {
        if (xs.length == 0) {
            throw new IllegalArgumentException("percentile of nothing");
        }
        if (!(p > 0 && p <= 100)) {
            throw new IllegalArgumentException("p must be in (0, 100]: " + p);
        }
        double[] s = xs.clone();
        Arrays.sort(s);
        int rank = (int) Math.ceil(p / 100.0 * s.length - 1e-9); // 1-based; 1e-9: 0.95*20 = 19
        return s[Math.max(1, rank) - 1];
    }

    /** Least-squares line y = intercept + slope * x, with its coefficient of determination. */
    public record Fit(double intercept, double slope, double r2, int n) {
    }

    /** Ordinary least squares on the points (x[i], y[i]); R² = 1 - SS_res / SS_tot. */
    public static Fit linearFit(double[] x, double[] y) {
        int n = x.length;
        if (n != y.length || n < 2) {
            throw new IllegalArgumentException("need two arrays of the same length >= 2");
        }
        double mx = 0;
        double my = 0;
        for (int i = 0; i < n; i++) {
            mx += x[i];
            my += y[i];
        }
        mx /= n;
        my /= n;
        double sxy = 0;
        double sxx = 0;
        for (int i = 0; i < n; i++) {
            sxy += (x[i] - mx) * (y[i] - my);
            sxx += (x[i] - mx) * (x[i] - mx);
        }
        if (sxx == 0) {
            throw new IllegalArgumentException("all x are equal: no line");
        }
        double slope = sxy / sxx;
        double intercept = my - slope * mx;
        double ssRes = 0;
        double ssTot = 0;
        for (int i = 0; i < n; i++) {
            double r = y[i] - (intercept + slope * x[i]);
            ssRes += r * r;
            ssTot += (y[i] - my) * (y[i] - my);
        }
        double r2 = ssTot == 0 ? 1 : 1 - ssRes / ssTot;
        return new Fit(intercept, slope, r2, n);
    }

    private Measures() {
    }
}
