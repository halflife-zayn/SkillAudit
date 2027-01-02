package skillaudit;

import java.nio.file.*;
import java.util.*;

/** 按规则接口组合检查，并统一去重和排序。 */
final class AuditEngine {
    private final List<AuditRule> rules;
    AuditEngine() { this(List.of(new DocumentRule(), new ReferenceRule(), new ImplementationRule(), new AgentThreatRule())); }
    AuditEngine(List<AuditRule> rules) { this.rules = List.copyOf(rules); }
    List<Finding> audit(String text, Path baseDir) {
        SkillDocument document = new SkillDocument(text, baseDir);
        List<Finding> findings = new ArrayList<>();
        for (AuditRule rule : rules) {
            try { rule.check(document, findings); }
            catch (InvalidPathException error) {
                FindingSupport.add(findings, "SCAN-INVALID-PATH", Severity.INFO, "scan completeness", 1, error.getInput(),
                    "路径格式无效，该检查阶段未完整执行。", "检查该引用并重扫。", 1);
            }
        }
        FindingSupport.deduplicate(findings);
        return List.copyOf(findings);
    }
}
