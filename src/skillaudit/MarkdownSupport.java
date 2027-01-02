package skillaudit;

import java.util.*;

/** Markdown 元数据与文本位置辅助方法。 */
final class MarkdownSupport {
    private MarkdownSupport() {}
    /** Marks fences and their contents, preserving original line indexes. */
    static boolean[] fencedLines(String[] lines) {
        boolean[] result = new boolean[lines.length];
        String[] languages = fencedLanguages(lines);
        for (int i = 0; i < lines.length; i++) result[i] = languages[i] != null;
        return result;
    }

    static String[] fencedLanguages(String[] lines) {
        String[] result = new String[lines.length];
        char fence = 0; int length = 0;
        String language = "";
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].stripLeading();
            char marker = line.isEmpty() ? 0 : line.charAt(0);
            int count = 0;
            if (marker == '`' || marker == '~')
                while (count < line.length() && line.charAt(count) == marker) count++;
            if (fence != 0) {
                result[i] = language;
                if (marker == fence && count >= length && line.substring(count).isBlank()) fence = 0;
            } else if (count >= 3 && (marker != '`' || !line.substring(count).contains("`"))) {
                fence = marker; length = count;
                language = line.substring(count).strip().split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
                result[i] = language;
            }
        }
        return result;
    }

    static boolean[] executableFenceLines(String[] lines) {
        String[] languages = fencedLanguages(lines);
        boolean[] result = new boolean[lines.length];
        for (int i = 0; i < result.length; i++) result[i] = executableFenceLanguage(languages[i]);
        return result;
    }

    static boolean executableFenceLanguage(String language) {
        return language != null && Set.of("bash", "sh", "shell", "zsh", "fish", "powershell", "pwsh", "ps1",
            "python", "python3", "py", "javascript", "js", "typescript", "ts").contains(language);
    }

    static boolean explicitlyNonExecutableFence(String[] lines, int index, String language) {
        if (!executableFenceLanguage(language)) return false;
        for (int i = Math.max(0, index - 4); i < index; i++)
            if (lines[i].matches("(?i).*\\b(?:example only|do not execute|not executable|dry[- ]run only|illustrative only)\\b.*")
                || lines[i].matches(".*(?:仅供示例|示例代码|不要执行|请勿执行|不可执行|仅演练).*")) return true;
        return false;
    }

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

    static boolean hasAnchor(String markdown, String anchor) {
        String wanted = anchor.toLowerCase(Locale.ROOT);
        String[] lines = markdown.split("\\R", -1);
        Set<String> anchors = new HashSet<>();
        Map<String, Integer> duplicates = new HashMap<>();
        boolean[] fences = fencedLines(lines);
        for (int i = 0; i < lines.length; i++) {
            if (fences[i]) continue;
            String line = lines[i].strip();
            var html = java.util.regex.Pattern.compile("(?i)<(?:a|h[1-6])\\b[^>]*\\b(?:id|name)=[\"']([^\"']+)[\"']").matcher(line);
            while (html.find()) anchors.add(html.group(1).toLowerCase(Locale.ROOT));
            var explicit = java.util.regex.Pattern.compile("\\{#([^}]+)}").matcher(line);
            while (explicit.find()) if (explicit.group(1).equalsIgnoreCase(anchor)) return true;
            var heading = java.util.regex.Pattern.compile("^#{1,6}\\s+(.+?)\\s*#*\\s*$").matcher(line);
            if (!heading.find()) continue;
            String value = heading.group(1).replaceAll("`([^`]*)`", "$1").replaceAll("\\[([^]]+)]\\([^)]*\\)", "$1")
                .replaceAll("<[^>]+>", "").replaceAll("[^\\p{L}\\p{N}_ -]", "").strip().replaceAll("\\s+", "-").toLowerCase(Locale.ROOT);
            int duplicate = duplicates.merge(value, 1, Integer::sum) - 1;
            anchors.add(duplicate == 0 ? value : value + "-" + duplicate);
        }
        return anchors.contains(wanted);
    }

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
