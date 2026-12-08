package it.uniroma3.jts.stats;

import java.io.IOException;
import java.io.Writer;

/**
 * Minimal RFC 4180 CSV writing: a field is quoted only when it contains a comma, a double quote,
 * a carriage return or a line feed; double quotes inside are doubled. Lines end with "\n" on
 * every platform, so the files are identical on macOS and Windows.
 */
final class Csv {

    static String escape(String field) {
        if (field == null) {
            return "";
        }
        boolean quote = field.indexOf(',') >= 0 || field.indexOf('"') >= 0
                || field.indexOf('\n') >= 0 || field.indexOf('\r') >= 0;
        if (!quote) {
            return field;
        }
        return '"' + field.replace("\"", "\"\"") + '"';
    }

    static void writeRow(Writer out, Object... fields) throws IOException {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                out.write(',');
            }
            out.write(escape(fields[i] == null ? null : fields[i].toString()));
        }
        out.write('\n');
    }

    private Csv() {
    }
}
