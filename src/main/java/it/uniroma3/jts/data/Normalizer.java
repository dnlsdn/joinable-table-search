package it.uniroma3.jts.data;

import java.util.Locale;
import java.util.Set;

/**
 * Turns the text of a cell into a value of the set X (docs/contracts.md section 2), or into
 * {@code null} when the cell holds no value. The same function is applied to the cells when
 * indexing and to the query values: that is what makes two cells written slightly differently
 * ("Roma", " ROMA ") count as the same value in the overlap.
 *
 * <p>Rules, in this order:
 * <ol>
 *   <li>Unicode NFKC (compatibility forms become their plain equivalent: the ligature "ﬁ"
 *       becomes "fi", the full-width "Ｒ" becomes "R", the non-breaking space becomes a space);</li>
 *   <li>lower case with {@link Locale#ROOT} (the same result on every machine);</li>
 *   <li>invisible format characters (Unicode category Cf: zero-width space, soft hyphen,
 *       left-to-right marks) removed;</li>
 *   <li>every run of whitespace collapsed to one space, then the string trimmed;</li>
 *   <li>null for the empty string and for the placeholders of {@link #PLACEHOLDERS}, chosen by
 *       counting the most frequent short cells of the sample (docs/dataset-format.md).</li>
 * </ol>
 */
public final class Normalizer {

    /**
     * Normalized texts that mean "no value" in Wikipedia tables, chosen on the sample with
     * {@code jts shortcells} (docs/dataset-format.md, "Null values"): a text is here only if it
     * means "missing, unknown or not yet known" and is used so in at least 5 tables of the
     * sample. Short texts with a meaning stay values: "x" and "✔" (marks of presence), "0",
     * "no", "vacant".
     */
    public static final Set<String> PLACEHOLDERS = Set.of(
            "-", "--", "\u2013", "\u2014", "?", "n/a", "none", "unknown", "tba", "tbd");

    /**
     * Normalized value of a cell, or null when the cell holds no value (empty, only spaces, or a
     * placeholder). Also null for a null argument.
     */
    public static String normalize(String text) {
        if (text == null) {
            return null;
        }
        String value = clean(text);
        return value.isEmpty() || PLACEHOLDERS.contains(value) ? null : value;
    }

    /**
     * Rules 1-4 only (NFKC, lower case, format characters, spaces), without turning placeholders
     * into null: used to count the most frequent short cells when choosing the placeholders.
     */
    public static String clean(String text) {
        String s = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(s.length());
        boolean pendingSpace = false;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.getType(cp) == Character.FORMAT) {
                continue;
            }
            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) {
                pendingSpace = out.length() > 0;
                continue;
            }
            if (pendingSpace) {
                out.append(' ');
                pendingSpace = false;
            }
            out.appendCodePoint(cp);
        }
        return out.toString();
    }

    private Normalizer() {
    }
}
