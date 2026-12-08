package it.uniroma3.jts.data;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;

import it.uniroma3.jts.model.Column;
import it.uniroma3.jts.model.Table;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Our cleaned format (docs/contracts.md section 6): one JSON object per line,
 * {@code {"id","page","rows","headerRows","keyColumn","columns":[{"index","header","cells":[..]}]}}.
 * The set X of each column is not stored: it is recomputed with the {@link Normalizer} when the
 * file is read, so a change of the normalizer never leaves stale values in the sample.
 */
public final class SampleFormat {

    /** Writes one table as one line (the caller writes the line break). */
    public static void write(JsonGenerator g, Table t) throws IOException {
        g.writeStartObject();
        g.writeStringField("id", t.id());
        g.writeStringField("page", t.page());
        g.writeNumberField("rows", t.rows());
        g.writeNumberField("headerRows", t.headerRows());
        g.writeNumberField("keyColumn", t.keyColumn());
        g.writeArrayFieldStart("columns");
        for (Column c : t.columns()) {
            g.writeStartObject();
            g.writeNumberField("index", c.index());
            g.writeStringField("header", c.header());
            g.writeArrayFieldStart("cells");
            for (String cell : c.cells()) {
                g.writeString(cell);
            }
            g.writeEndArray();
            g.writeEndObject();
        }
        g.writeEndArray();
        g.writeEndObject();
    }

    /** Reads one table; the parser is on its START_OBJECT. */
    static Table read(JsonParser p) throws IOException {
        if (p.currentToken() != JsonToken.START_OBJECT) {
            throw new IOException("Expected a table object at " + p.currentLocation());
        }
        String id = null;
        String page = "";
        int rows = 0;
        int headerRows = 0;
        int keyColumn = -1;
        List<Object[]> raw = new ArrayList<>(); // index, header, cells
        while (p.nextToken() == JsonToken.FIELD_NAME) {
            String f = p.currentName();
            p.nextToken();
            switch (f) {
                case "id" -> id = p.getText();
                case "page" -> page = p.getText();
                case "rows" -> rows = p.getIntValue();
                case "headerRows" -> headerRows = p.getIntValue();
                case "keyColumn" -> keyColumn = p.getIntValue();
                case "columns" -> {
                    while (p.nextToken() == JsonToken.START_OBJECT) {
                        int index = -1;
                        String header = "";
                        List<String> cells = new ArrayList<>();
                        while (p.nextToken() == JsonToken.FIELD_NAME) {
                            String cf = p.currentName();
                            p.nextToken();
                            switch (cf) {
                                case "index" -> index = p.getIntValue();
                                case "header" -> header = p.getText();
                                case "cells" -> {
                                    while (p.nextToken() == JsonToken.VALUE_STRING) {
                                        cells.add(p.getText());
                                    }
                                }
                                default -> p.skipChildren();
                            }
                        }
                        raw.add(new Object[] {index, header, cells});
                    }
                }
                default -> p.skipChildren();
            }
        }
        List<Column> columns = new ArrayList<>(raw.size());
        for (Object[] r : raw) {
            @SuppressWarnings("unchecked")
            List<String> cells = (List<String>) r[2];
            columns.add(Grid.column(id, (Integer) r[0], (String) r[1], cells));
        }
        return new Table(id, page, rows, headerRows, keyColumn, List.copyOf(columns));
    }

    private SampleFormat() {
    }
}
