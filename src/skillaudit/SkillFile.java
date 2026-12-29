package skillaudit;

import java.nio.file.*;
import java.util.*;

/** 单份 Skill 的扫描结果与不可变复核快照。 */
public record SkillFile(Path path, List<Finding> findings, Map<String, ReviewState> reviews, String documentHash) {
    public SkillFile {
        Objects.requireNonNull(path);
        findings = List.copyOf(findings);
        reviews = Map.copyOf(reviews);
        Objects.requireNonNull(documentHash);
    }
    public SkillFile(Path path, List<Finding> findings, Map<String, ReviewState> reviews) { this(path, findings, reviews, ""); }
}
