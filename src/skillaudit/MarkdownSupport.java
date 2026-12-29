package skillaudit;

import java.util.*;

/** Markdown 元数据与文本位置辅助方法。 */
final class MarkdownSupport {
    private MarkdownSupport() {}
    static String frontmatterDescription(String frontmatter) {
        String[] rows = frontmatter.split("\\R", -1);
        StringBuilder value = new StringBuilder();
        boolean inDescription = false;
        for (String row : rows) {
            if (row.matches("(?i)^description\\s*:.*")) {
                inDescription = true;
                String firstValue = row.replaceFirst("(?i)^description\\s*:", "").trim();
                if (firstValue.equals("|") || firstValue.equals(">") || firstValue.matches("[|>][-+0-9]*")) firstValue = "";
                value.append(firstValue).append(' ');
            } else if (inDescription && !row.isBlank() && !row.matches("^\\s+.*")) break;
            else if (inDescription) value.append(row.strip()).append(' ');
        }
        return yamlScalar(value.toString());
    }

    static String yamlScalar(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.length() >= 2 && ((trimmed.startsWith("\"") && trimmed.endsWith("\"")) || (trimmed.startsWith("'") && trimmed.endsWith("'"))))
            return trimmed.substring(1, trimmed.length() - 1).trim();
        if (trimmed.startsWith("#")) return "";
        return trimmed;
    }

    static String firstLine(String text) {
        int end = text.indexOf('\n');
        return end < 0 ? text : text.substring(0, end).replace("\r", "");
    }

    static int firstLineEnd(String text) {
        int end = text.indexOf('\n');
        return end < 0 ? text.length() : end + 1;
    }

    static int closingFrontmatterOffset(String text) {
        int lineStart = firstLineEnd(text);
        while (lineStart < text.length()) {
            int lineEnd = text.indexOf('\n', lineStart);
            if (lineEnd < 0) lineEnd = text.length();
            if (text.substring(lineStart, lineEnd).strip().equals("---")) return lineStart;
            if (lineEnd == text.length()) break;
            lineStart = lineEnd + 1;
        }
        return -1;
    }

    static String slug(String value) { return value.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "-").replaceAll("^-|-$", ""); }

    static int bodyStartLine(String text) {
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        if (!text.startsWith("---") || !firstLine(text).strip().equals("---")) return 1;
        int close = closingFrontmatterOffset(text);
        if (close < 0) return 1;
        int end = text.indexOf('\n', close);
        if (end < 0) end = text.length();
        return (int) text.substring(0, end).chars().filter(c -> c == '\n').count() + 2;
    }
}
