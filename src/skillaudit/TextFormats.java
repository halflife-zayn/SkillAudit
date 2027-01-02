package skillaudit;

import java.util.*;

/** CSV、JSON、Markdown 的转义和单元格解析。 */
final class TextFormats {
    private TextFormats() {}
    static Map<String, Integer> csvColumns(List<String> header) {
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < header.size(); i++) columns.put(header.get(i).replace("\uFEFF", "").trim().toLowerCase(Locale.ROOT), i);
        return columns;
    }

    static String csvCell(List<String> row, Map<String, Integer> columns, String name) {
        Integer index = columns.get(name);
        return index == null || index >= row.size() ? "" : row.get(index);
    }

    static List<List<String>> parseCsv(String input) {
        if (input.startsWith("\uFEFF")) input = input.substring(1);
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < input.length() && input.charAt(i + 1) == '"') { cell.append('"'); i++; }
                else quoted = !quoted;
            } else if (c == ',' && !quoted) {
                row.add(cell.toString()); cell.setLength(0);
            } else if ((c == '\n' || c == '\r') && !quoted) {
                row.add(cell.toString()); cell.setLength(0);
                if (!row.isEmpty()) rows.add(row);
                row = new ArrayList<>();
                if (c == '\r' && i + 1 < input.length() && input.charAt(i + 1) == '\n') i++;
            } else cell.append(c);
        }
        if (quoted) throw new IllegalArgumentException("Malformed CSV: unterminated quoted field");
        if (cell.length() > 0 || !row.isEmpty()) { row.add(cell.toString()); rows.add(row); }
        return rows;
    }

    static String csv(String value) {
        String safe = value == null ? "" : value;
        if (safe.matches("(?s)^(?:[\\s]*[=+@-]|[\\t\\r\\n]).*")) safe = "'" + safe;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    static String json(String s) {
        StringBuilder escaped = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\b' -> escaped.append("\\b");
                case '\f' -> escaped.append("\\f");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> { if (c < 0x20) escaped.append(String.format(Locale.ROOT, "\\u%04x", (int)c)); else escaped.append(c); }
            }
        }
        return escaped.append('"').toString();
    }

    static String md(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("`", "&#96;").replace("|", "\\|").replace("\r", " ").replace("\n", " "); }
}
