package skillaudit;

import java.nio.file.*;
import java.util.*;

/** 单份 Skill 的扫描结果与不可变复核快照。 */
public record SkillFile(Path path, List<Finding> findings, Map<String, ReviewState> reviews, String documentHash, Map<String,String> relatedFiles, Set<Path> scanInputs) {
    public SkillFile {
        Objects.requireNonNull(path);
        findings = List.copyOf(findings);
        reviews = Map.copyOf(reviews);
        Objects.requireNonNull(documentHash);
        relatedFiles = Map.copyOf(relatedFiles);
        scanInputs = Set.copyOf(scanInputs);
    }
    public SkillFile(Path path, List<Finding> findings, Map<String, ReviewState> reviews, String documentHash, Map<String,String> relatedFiles) { this(path, findings, reviews, documentHash, relatedFiles, Set.of()); }
    public SkillFile(Path path, List<Finding> findings, Map<String, ReviewState> reviews, String documentHash) { this(path, findings, reviews, documentHash, Map.of()); }
    public SkillFile(Path path, List<Finding> findings, Map<String, ReviewState> reviews) { this(path, findings, reviews, ""); }
}
