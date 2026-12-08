package it.uniroma3.jts.data;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal RFC 4180 reader for the hand-made tables: fields separated by commas, a field in double
 * quotes may hold commas, line breaks and doubled quotes ({@code ""} = one quote). Lines end with
 * {@code \n} or {@code \r\n}. A blank line at the end of the file is ignored.
 */
final class CsvParser {

    static List<List<String>> parse(Reader in) throws IOException {
        List<List<String>> lines = new ArrayList<>();
        List<String> line = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        boolean any = false; // something read on the current line
        int c;
        while ((c = in.read()) != -1) {
            if (quoted) {
                if (c == '"') {
                    int d = in.read();
                    if (d == '"') {
                        field.append('"');
                    } else {
                        quoted = false;
                        if (d == -1) {
                            break;
                        }
                        c = d; // fall through to the unquoted handling of d
                        if (handle(c, line, field, lines)) {
                            any = false;
                        }
                        continue;
                    }
                } else {
                    field.append((char) c);
                }
                continue;
            }
            any = true;
            if (c == '"' && field.isEmpty()) {
                quoted = true;
            } else if (handle(c, line, field, lines)) {
                any = false;
            }
        }
        if (any || !field.isEmpty() || !line.isEmpty()) {
            line.add(field.toString());
            lines.add(line);
        }
        return lines;
    }

    /** Handles one unquoted character; returns true at the end of a line. */
    private static boolean handle(int c, List<String> line, StringBuilder field,
                                  List<List<String>> lines) {
        if (c == ',') {
            line.add(field.toString());
            field.setLength(0);
        } else if (c == '\n') {
            line.add(field.toString());
            field.setLength(0);
            lines.add(new ArrayList<>(line));
            line.clear();
            return true;
        } else if (c != '\r') {
            field.append((char) c);
        }
        return false;
    }

    private CsvParser() {
    }
}
