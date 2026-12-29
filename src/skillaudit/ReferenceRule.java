package skillaudit;

import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;

/** 核对文档中本地引用的路径。 */
final class ReferenceRule implements AuditRule {
    @Override
    public void check(SkillDocument document, List<Finding> out) {
        String text = document.text();
        Path baseDir = document.baseDir();
        Matcher m = RulePatterns.LINK.matcher(text);
        while (m.find()) {
            String ref = m.group(1) != null ? m.group(1) : m.group(2).split("\\s+", 2)[0];
            if (ref.startsWith("<") && ref.endsWith(">")) ref = ref.substring(1, ref.length() - 1);
            if (ref.matches("(?i)^(https?|mailto):.*") || ref.startsWith("#") || ref.contains("${") || ref.matches(".*<[^>]+>.*")) continue;
            if (ref.matches(".*[*?{}\\[\\]].*")) {
                String prefix = ref.split("[*?{\\[]", 2)[0];
                Path parent = prefix.isBlank() ? baseDir : baseDir.resolve(prefix).normalize();
                if (!parent.startsWith(baseDir.normalize())) {
                    FindingSupport.add(out, "REF-002", Severity.HIGH, "reference", FindingSupport.lineOf(text, m.start()), ref, "The referenced glob path escapes the Skill directory.", "Keep referenced files inside the Skill directory.", .97);
                } else if (!Files.exists(parent)) {
                    FindingSupport.add(out, "REF-001", Severity.MEDIUM, "reference", FindingSupport.lineOf(text, m.start()), ref, "No local files match the referenced pattern's base path.", "Add the referenced files or correct the pattern.", .90);
                }
                continue;
            }
            Path resolved = baseDir.resolve(ref).normalize();
            if (!resolved.startsWith(baseDir.normalize()) && !Files.exists(resolved)) FindingSupport.add(out, "REF-002", Severity.HIGH, "reference", FindingSupport.lineOf(text, m.start()), ref, "The relative reference escapes the Skill directory and does not resolve to an existing local file.", "Check the relative path. If the reference intentionally targets a shared file in the same repository, run the audit from the repository and verify that destination exists.", .91);
            else if (!Files.exists(resolved)) FindingSupport.add(out, "REF-001", Severity.MEDIUM, "reference", FindingSupport.lineOf(text, m.start()), ref, "A referenced local file was not found relative to this SKILL.md.", "Add the referenced file or correct the relative path.", .95);
        }
    }
}
