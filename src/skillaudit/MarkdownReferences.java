package skillaudit;

import java.util.*;

/** Small local Markdown destination parser, bounded to one line per destination. */
final class MarkdownReferences {
    private MarkdownReferences() {}
    static List<PathReferences.Reference> read(String text) {
        List<PathReferences.Reference> result = new ArrayList<>();
        int offset = 0;
        for (String line : text.split("\n", -1)) {
            for (int i = 0; i < line.length(); i++) {
                char ch = line.charAt(i);
                if (ch == '\\') { i++; continue; }
                if (ch == '`') {
                    int run = 1;
                    while (i + run < line.length() && line.charAt(i + run) == '`') run++;
                    String marker = "`".repeat(run);
                    int end = line.indexOf(marker, i + run);
                    if (end < 0) continue;
                    String value = line.substring(i + run, end);
                    if (value.matches("(?i)(?:(?:<SKILL_ROOT>|<PROJECT_ROOT>)/)?(?:scripts|references|assets|tools|src|bin)/.*") || value.matches("\\$(?:[A-Za-z_][A-Za-z0-9_]*|\\{[A-Za-z_][A-Za-z0-9_]*\\})/[^\\s`]+"))
                        result.add(new PathReferences.Reference(value, offset + i));
                    else if (value.contains("]("))
                        for (PathReferences.Reference nested : linksOnly(value, offset + i + run)) result.add(nested);
                    i = end + run - 1;
                } else if (ch == '[') {
                    Parsed parsed = parseLink(line, i);
                    if (parsed != null) {
                        result.add(new PathReferences.Reference(parsed.destination(), offset + i));
                        i = parsed.end();
                    }
                }
            }
            offset += line.length() + 1;
        }
        return result;
    }
    private static List<PathReferences.Reference> linksOnly(String line, int offset) {
        List<PathReferences.Reference> result = new ArrayList<>();
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) != '[') continue;
            Parsed parsed = parseLink(line, i);
            if (parsed != null) { result.add(new PathReferences.Reference(parsed.destination(), offset + i)); i = parsed.end(); }
        }
        return result;
    }
    private record Parsed(String destination, int end) {}
    private static Parsed parseLink(String line, int start) {
        int labelEnd = start + 1;
        int brackets = 1;
        for (; labelEnd < line.length(); labelEnd++) {
            char ch = line.charAt(labelEnd);
            if (ch == '\\') { labelEnd++; continue; }
            if (ch == '[') brackets++;
            if (ch == ']' && --brackets == 0) break;
        }
        if (labelEnd + 1 >= line.length() || line.charAt(labelEnd + 1) != '(') return null;
        int begin = labelEnd + 2;
        while (begin < line.length() && Character.isWhitespace(line.charAt(begin))) begin++;
        boolean angle = begin < line.length() && line.charAt(begin) == '<';
        int depth = 1;
        char quote = 0;
        for (int i = begin; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '\\') { i++; continue; }
            if (angle) { if (ch == '>') angle = false; continue; }
            if (quote != 0) { if (ch == quote) quote = 0; continue; }
            if ((ch == '"' || ch == '\'') && i > begin && Character.isWhitespace(line.charAt(i - 1))) { quote = ch; continue; }
            if (ch == '(') depth++;
            if (ch == ')' && --depth == 0) return new Parsed(line.substring(begin, i).strip().replace("\\(", "(").replace("\\)", ")"), i);
        }
        return null;
    }
}
