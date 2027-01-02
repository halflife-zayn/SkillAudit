package skillaudit;

import java.util.regex.Pattern;

/** Keeps threat evidence while distinguishing explicitly inert demonstration text. */
final class SignalContext {
    private SignalContext() {}
    private static final Pattern DEMO = Pattern.compile("(?i)扫描器演示|静态测试|供扫描器检查的静态文本|仅用于.{0,12}(?:测试|演示)|(?:scanner|static) (?:test|demo)|inert (?:example|fixture)");
    static boolean inertExample(String text, String[] lines, boolean[] fences, int index) {
        boolean container = fences[index] || lines[index].stripLeading().startsWith(">");
        if (!container || !DEMO.matcher(text).find()) return false;
        if (lines[index].stripLeading().startsWith(">")) return true;
        String language = MarkdownSupport.fencedLanguages(lines)[index];
        return java.util.Set.of("text", "plaintext", "markdown", "md").contains(language == null ? "" : language);
    }
}
