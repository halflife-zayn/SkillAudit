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
        Files.walkFileTree(input, new SimpleFileVisitor<>() {
            @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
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
                if (attrs.isRegularFile() && !Files.isSymbolicLink(file) && file.getFileName().toString().equalsIgnoreCase("SKILL.md")) found.add(file);
                return FileVisitResult.CONTINUE;
            }
        });
        found.sort(Comparator.naturalOrder());
        if (found.isEmpty() && failures.isEmpty()) throw new IllegalArgumentException("No SKILL.md files found in: " + input);
        return found;
    }

    List<SkillFile> scan(Path input, Map<String, ReviewState> reviews) throws IOException {
        List<SkillFile> results = new ArrayList<>();
        List<Path> paths = findSkills(input, results);
        long remaining = AuditConfig.MAX_BATCH_BYTES;
        for (Path file : paths) {
            try {
                long size = Files.size(file);
                if (size > AuditConfig.MAX_SKILL_BYTES) {
                    results.add(scanFailure(file, "SCAN-SIZE-LIMIT", "SKILL.md exceeds the 2 MiB document limit."));
                    continue;
                }
                if (size > remaining) {
                    results.add(scanFailure(file, "SCAN-BUDGET-LIMIT", "The 32 MiB batch document budget is exhausted."));
                    continue;
                }
                // Charge attempted reads too, so invalid encodings cannot bypass the budget.
                remaining -= size;
                String text = AuditFiles.readBounded(file, (int) Math.min(AuditConfig.MAX_SKILL_BYTES, size));
                results.add(new SkillFile(file, engine.audit(text, file.getParent()), reviews, AuditFiles.documentHash(text)));
            } catch (IOException | SecurityException error) {
                results.add(scanFailure(file, "SCAN-READ-FAILED", error.toString()));
            }
        }
        return List.copyOf(results);
    }

    static SkillFile scanFailure(Path file, String id, String reason) {
        return new SkillFile(file, List.of(new Finding(id, Severity.INFO, "scan completeness", 1,
            reason, "This file or directory was not completely inspected.",
            "Resolve the reported read/size/budget problem and scan again. No conclusion is available for skipped content.", 1)), Map.of(), "");
    }

    static long incompleteCount(List<SkillFile> results) {
        return results.stream().filter(r -> r.findings().stream().anyMatch(f -> f.id().startsWith("SCAN-"))).count();
    }
}
