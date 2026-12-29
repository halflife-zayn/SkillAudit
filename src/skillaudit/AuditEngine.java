package skillaudit;

import java.nio.file.*;
import java.util.*;

/** 按规则接口组合检查，并统一去重和排序。 */
final class AuditEngine {
    private final List<AuditRule> rules;
    AuditEngine() { this(List.of(new DocumentRule(), new ReferenceRule(), new ImplementationRule())); }
    AuditEngine(List<AuditRule> rules) { this.rules = List.copyOf(rules); }
    List<Finding> audit(String text, Path baseDir) {
        SkillDocument document = new SkillDocument(text, baseDir);
        List<Finding> findings = new ArrayList<>();
        for (AuditRule rule : rules) rule.check(document, findings);
        FindingSupport.deduplicate(findings);
        return List.copyOf(findings);
    }
}
