package com.fms.hr_crm.tenant.export;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads and writes CSV (RFC 4180: commas, double quotes, quoted line breaks). Written cells that a spreadsheet would
 * run as a formula (starting with =, +, -, @, tab or carriage return) get a leading apostrophe.
 */
public final class Csv {

    private Csv() {
    }

    /** All rows of a CSV text; a byte-order mark and blank lines are skipped. */
    public static List<List<String>> parse(String text) {
        var rows = new ArrayList<List<String>>();
        if (text == null) {
            return rows;
        }
        var s = text.startsWith("\uFEFF") ? text.substring(1) : text;
        var row = new ArrayList<String>();
        var cell = new StringBuilder();
        boolean quoted = false;
        boolean cellStarted = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < s.length() && s.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    cell.append(c);
                }
            } else if (c == '"' && cell.isEmpty() && !cellStarted) {
                quoted = true;
                cellStarted = true;
            } else if (c == ',') {
                row.add(cell.toString());
                cell.setLength(0);
                cellStarted = false;
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < s.length() && s.charAt(i + 1) == '\n') {
                    i++;
                }
                row.add(cell.toString());
                addRow(rows, row);
                row = new ArrayList<>();
                cell.setLength(0);
                cellStarted = false;
            } else {
                cell.append(c);
                cellStarted = true;
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("The file ends inside a quoted value");
        }
        if (!cell.isEmpty() || !row.isEmpty() || cellStarted) {
            row.add(cell.toString());
            addRow(rows, row);
        }
        return rows;
    }

    private static void addRow(List<List<String>> rows, List<String> row) {
        if (!(row.size() == 1 && row.get(0).isBlank())) {
            rows.add(row);
        }
    }

    /** One CSV line (with a trailing CRLF) from these values; null is an empty cell. */
    public static String line(List<?> values) {
        var out = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(cell(values.get(i) == null ? "" : values.get(i).toString()));
        }
        return out.append("\r\n").toString();
    }

    static String cell(String value) {
        var v = value;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
