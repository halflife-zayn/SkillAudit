package skillaudit;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/** 负责文件发现、有界读取和单文件失败隔离。 */
final class ScanService {
    private final AuditEngine engine;
    ScanService() { this(new AuditEngine()); }
    ScanService(AuditEngine engine) { this.engine = Objects.requireNonNull(engine); }

    static List<Path> findSkills(Path input) throws IOException { return findSkills(input, new ArrayList<>()); }

    static List<Path> findSkills(Path input, List<SkillFile> failures) throws IOException {
        if (!Files.exists(input)) throw new IllegalArgumentException("Path does not exist: " + input);
        if (Files.isRegularFile(input)) return List.of(input);
        Set<String> ignoredDirs = Set.of(".git", "node_modules", "vendor", "target", "dist", "build", ".venv", "venv");
        List<Path> found = new ArrayList<>();
        int[] entries = {0};
        Files.walkFileTree(input, new SimpleFileVisitor<>() {
            @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                if (!ScanBudget.visit(dir)) { failures.add(scanFailure(dir, "SCAN-TOTAL-LIMIT", "Total scan entry budget exhausted; remaining paths unknown.")); return FileVisitResult.TERMINATE; }
                if (++entries[0] > 100000 || input.relativize(dir).getNameCount() > 32) {
                    failures.add(scanFailure(dir, "SCAN-DISCOVERY-LIMIT", "Discovery entry limit 100000 or depth limit 32 reached; remaining total unknown."));
                    return entries[0] > 100000 ? FileVisitResult.TERMINATE : FileVisitResult.SKIP_SUBTREE;
                }
                return !dir.equals(input) && ignoredDirs.contains(dir.getFileName().toString().toLowerCase(Locale.ROOT))
                    ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFileFailed(Path file, IOException error) {
                failures.add(scanFailure(file, "SCAN-DISCOVERY-FAILED", error.toString()));
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult postVisitDirectory(Path dir, IOException error) {
                if (error != null) failures.add(scanFailure(dir, "SCAN-DISCOVERY-FAILED", error.toString()));
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (!ScanBudget.visit(file)) { failures.add(scanFailure(file, "SCAN-TOTAL-LIMIT", "Total scan entry budget exhausted; remaining paths unknown.")); return FileVisitResult.TERMINATE; }
                if (++entries[0] > 100000 || found.size() >= 4096) { failures.add(scanFailure(file, "SCAN-DISCOVERY-LIMIT", "Discovery entry limit 100000 or Skill limit 4096 reached; remaining total unknown.")); return FileVisitResult.TERMINATE; }
                if (attrs.isRegularFile() && !Files.isSymbolicLink(file) && file.getFileName().toString().equalsIgnoreCase("SKILL.md")) found.add(file);
                return FileVisitResult.CONTINUE;
            }
        });
        found.sort(Comparator.naturalOrder());
        if (found.isEmpty() && failures.isEmpty()) throw new IllegalArgumentException("No SKILL.md files found in: " + input);
        return found;
    }

    List<SkillFile> scan(Path input, Map<String, ReviewState> reviews) throws IOException {
        return scan(input, reviews, ScanBudget.DEFAULT_BYTES, ScanBudget.DEFAULT_ENTRIES);
    }

    List<SkillFile> scan(Path input, Map<String, ReviewState> reviews, long byteBudget, int entryBudget) throws IOException {
        if (byteBudget < 0 || entryBudget < 0) throw new IllegalArgumentException("Invalid scan budget");
        try (ScanBudget budget = new ScanBudget(byteBudget, entryBudget)) {
        List<SkillFile> results = new ArrayList<>();
        List<Path> paths = findSkills(input, results);
        boolean incompleteDiscovery = !results.isEmpty();
        Set<Path> discoveredInputs = Set.copyOf(paths.stream().map(p -> p.toAbsolutePath().normalize()).toList());
        long remaining = AuditConfig.MAX_BATCH_BYTES;
        for (Path file : paths) {
            if (budget.exhausted()) { results.add(scanFailure(file, "SCAN-TOTAL-LIMIT", budget.reason() + "; remaining Skills not scanned.")); break; }
            budget.beginSkill();
            try {
                long size = Files.size(file);
                if (size > AuditConfig.MAX_SKILL_BYTES) {
                    results.add(scanFailure(file, "SCAN-SIZE-LIMIT", "Path=" + file + "; file bytes=" + size + "; document limit=" + AuditConfig.MAX_SKILL_BYTES + "; remaining batch bytes=" + remaining));
                    continue;
                }
                if (size > remaining) {
                    results.add(scanFailure(file, "SCAN-BUDGET-LIMIT", "Path=" + file + "; file bytes=" + size + "; batch limit=" + AuditConfig.MAX_BATCH_BYTES + "; remaining batch bytes=" + remaining));
                    continue;
                }
                // Charge attempted reads too, so invalid encodings cannot bypass the budget.
                remaining -= size;
                AuditFiles.DecodedText decoded = AuditFiles.readSkillBounded(file, (int) Math.min(AuditConfig.MAX_SKILL_BYTES, size));
                String text = decoded.text();
                List<Finding> findings = new ArrayList<>(engine.audit(text, file.getParent()));
                if (!decoded.encoding().equals("UTF-8")) {
                    FindingSupport.add(findings, "ENC-001", Severity.INFO, "input encoding", 1,
                        "SKILL.md decoded as " + decoded.encoding() + " after strict UTF-8 decoding failed.",
                        "Legacy encoding was used as a fallback. Successful decoding does not establish the original encoding.",
                        "Check the Chinese text and source evidence. Convert the file to UTF-8 and scan again if the text is incorrect.", .60);
                    FindingSupport.deduplicate(findings);
                }
                Map<String,String> related = RelatedFiles.capture(file.getParent(), text, findings);
                if (budget.exhausted()) {
                    FindingSupport.add(findings, "SCAN-TOTAL-LIMIT", Severity.INFO, "scan completeness", 1, budget.reason(), "扫描任务总预算已耗尽，剩余内容未检查。", "缩小扫描范围后复扫。", 1);
                    related = new TreeMap<>(related); related.put("!coverage", "incomplete");
                }
                results.add(new SkillFile(file, findings, reviews, AuditFiles.documentHash(text), related, budget.inputs()));
            } catch (IOException | SecurityException error) {
                results.add(scanFailure(file, budget.exhausted() ? "SCAN-TOTAL-LIMIT" : "SCAN-READ-FAILED", error.toString()));
            }
        }
        if (!results.isEmpty() && !discoveredInputs.isEmpty()) {
            SkillFile first = results.getFirst();
            Set<Path> allDiscovered = new LinkedHashSet<>(first.scanInputs()); allDiscovered.addAll(discoveredInputs);
            results.set(0, new SkillFile(first.path(), first.findings(), first.reviews(), first.documentHash(), first.relatedFiles(), allDiscovered));
        }
        if (incompleteDiscovery && Files.isDirectory(input) && !results.isEmpty()) {
            SkillFile first = results.getFirst();
            Map<String,String> scope = new TreeMap<>(first.relatedFiles());
            scope.put("!input-root", input.toAbsolutePath().normalize().toString());
            results.set(0, new SkillFile(first.path(), first.findings(), first.reviews(), first.documentHash(), scope, first.scanInputs()));
        }
        return List.copyOf(results);
        }
    }

    static SkillFile scanFailure(Path file, String id, String reason) {
        return new SkillFile(file, List.of(new Finding(id, Severity.INFO, "scan completeness", 1,
            reason, "This file or directory was not completely inspected.",
            "Resolve the reported read/size/budget problem and scan again. No conclusion is available for skipped content.", 1)), Map.of(), "");
    }

    static long incompleteCount(List<SkillFile> results) {
        return results.stream().filter(r -> r.findings().stream().anyMatch(f -> f.id().startsWith("SCAN-") || Set.of("IMPL-ERR", "IMPL-REF-UNREADABLE", "IMPL-SOURCE-SKIPPED").contains(f.id()))).count();
    }
}
