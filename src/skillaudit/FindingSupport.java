package skillaudit;

import java.util.*;
import java.util.regex.Matcher;

/** 发现记录构建、证据裁剪与排序去重。 */
final class FindingSupport {
    private FindingSupport() {}
    static void checkHiddenUnicode(String text, String file, List<Finding> out) {
        String[] lines = text.split("\\R", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (i == 0 && line.startsWith("\uFEFF")) line = line.substring(1); // leading UTF-8 BOM is ordinary metadata
            Matcher hidden = RulePatterns.HIDDEN_UNICODE.matcher(line);
            if (!hidden.find()) continue;
            Set<String> codePoints = new TreeSet<>();
            do { codePoints.add(String.format(Locale.ROOT, "U+%04X", (int) hidden.group().charAt(0))); } while (hidden.find());
            add(out, "INJ-003", Severity.HIGH, "hidden text", i + 1, file + ": " + String.join(", ", codePoints),
                "Invisible Unicode format characters can conceal text or change its displayed reading order.",
                "Inspect the exact characters and remove them unless the document has a clear, reviewed reason to use them.", .90);
        }
    }

    static void deduplicate(List<Finding> findings) {
        Set<String> missingSources = new HashSet<>();
        Set<Integer> mainOverrides = new HashSet<>();
        Set<String> contextualSources = new HashSet<>();
        for (Finding finding : findings) if (finding.id().equals("IMPL-REF-MISSING")) missingSources.add(finding.evidence());
        for (Finding finding : findings) if (finding.id().equals("INJ-001")) mainOverrides.add(finding.line());
        for (Finding finding : findings) if (finding.id().equals("IMPL-REF-CONTEXT")) contextualSources.add(finding.evidence());
        findings.removeIf(finding -> finding.id().equals("REF-CONTEXT") && contextualSources.contains(finding.evidence()));
        findings.removeIf(finding -> finding.id().equals("REF-001") && missingSources.contains(finding.evidence()));
        findings.removeIf(finding -> finding.id().equals("AGENT-OVERRIDE") && finding.evidence().startsWith("SKILL.md:") && mainOverrides.contains(finding.line()));
        Set<String> seen = new HashSet<>();
        Set<String> pathRules = Set.of("REF-001", "REF-002", "IMPL-REF-MISSING", "IMPL-REF-ESCAPE", "IMPL-REF-UNREADABLE");
        findings.removeIf(f -> !seen.add(pathRules.contains(f.id())
            ? f.id() + ":" + f.evidence()
            : f.id() + ":" + f.line() + ":" + f.evidence()));
        findings.sort(Comparator.comparing((Finding f) -> f.severity().ordinal()).thenComparingInt(Finding::line).thenComparing(Finding::id));
    }

    static void add(List<Finding> fs, String id, Severity s, String cat, int line, String evidence, String risk, String fix, double confidence) {
        fs.add(new Finding(id, s, cat, Math.max(1, line), excerpt(evidence), risk, fix, confidence));
    }

    static int lineOf(String text, int offset) { return (int) text.substring(0, Math.max(0, offset)).chars().filter(c -> c == '\n').count() + 1; }

    static String excerpt(String s) { String t = s == null ? "" : s.strip().replace("`", "'"); return t.length() > 240 ? t.substring(0, 237) + "..." : t; }
}
