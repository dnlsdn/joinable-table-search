package it.uniroma3.jts.data;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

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
 *   <li>image size markers left by Wikipedia icons removed ({@link #IMAGE_SIZE}): "23x15px
 *       spain" becomes "spain", so a column of nations with flags joins one without flags
 *       (issue #6; 7% of the cells of the sample);</li>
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
     * Image size markers of Wikipedia icons (flags, small pictures), counted on the 322,980
     * non-empty cells of the sample: "23x15px" (width x height, anywhere in the cell, also glued
     * to a word: about 26,000 cells), "x20px" (height only, not glued to a letter or digit before
     * it, so the "x" of "18px12px" is not taken for one) and "40px" (width only, not glued to a
     * letter or digit on either side: 1,213 cells). Applied after lower case, so "PX" is matched too.
     */
    static final Pattern IMAGE_SIZE = Pattern.compile(
            "\\d+[x\u00d7]\\d+px"
            + "|(?<![\\p{L}\\p{N}])[x\u00d7]\\d+px"
            + "|(?<![\\p{L}\\p{N}])\\d+px(?![\\p{L}\\p{N}])");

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
     * Rules 1-5 only (NFKC, lower case, format characters, spaces, image sizes), without turning placeholders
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
        String result = out.toString();
        if (result.contains("px")) {
            result = IMAGE_SIZE.matcher(result).replaceAll("").replaceAll(" {2,}", " ").strip();
        }
        return result;
    }

    private Normalizer() {
    }
}
