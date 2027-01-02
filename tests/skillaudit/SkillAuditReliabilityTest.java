package skillaudit;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/** Regression checks for authorization scope, review invalidation and partial scans. */
public final class SkillAuditReliabilityTest {
    private static int checks;
    private static final String HEADER = "---\nname: regression\ndescription: Inspect local files when requested.\n---\n";
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
    private static boolean missingAuth(Path root, String body) {
        return new AuditEngine().audit(HEADER + body, root).stream().anyMatch(f -> f.id().equals("AUTH-001"));
    }
    private static int runCli(String... arguments) throws Exception {
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java").toString());
        command.addAll(List.of("-cp", System.getProperty("java.class.path"), "skillaudit.SkillAudit"));
        command.addAll(List.of(arguments));
        Path log = Files.createTempFile("skillaudit-cli-", ".log");
        Process process = null;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
            if (!process.waitFor(30, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("CLI timed out");
            if (process.exitValue() == 1) throw new AssertionError("CLI failed: " + Files.readString(log));
            return process.exitValue();
        } finally {
            if (process != null && process.isAlive()) { process.destroyForcibly(); process.waitFor(); }
            Files.deleteIfExists(log);
        }
    }
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("skillaudit-reliability-");
        try {
            check(missingAuth(root, "## Publish\nAsk the user for confirmation before publishing.\n## Cleanup\nDelete all files in the workspace.\n"), "Sibling authorization must not cover deletion");
            check(missingAuth(root, "## Work\nAsk the user for confirmation before publishing.\nDelete all files in the workspace.\n"), "Different operations in one section must not share authorization");
            check(!missingAuth(root, "## Cleanup\nDelete the old files only after the user approves.\n"), "Inline approval should cover its operation");
            check(!missingAuth(root, "## Cleanup\nAsk the user for confirmation before deleting the old files.\nDelete the old files.\n"), "Nearby matching approval should cover deletion");
            check(!missingAuth(root, "All external operations require user confirmation.\n## Cleanup\nDelete the old files.\n"), "Explicit global authorization should apply across sections");
            check(missingAuth(root, "## Examples\nAll external operations require user confirmation.\n## Cleanup\nDelete the old files.\n"), "Example authorization must not become a global rule");
            check(missingAuth(root, "```text\nAll external operations require user confirmation.\n```\nDelete old files.\n"), "Fenced authorization must not cover instructions");
            check(missingAuth(root, "> All external operations require user confirmation.\nDelete old files.\n"), "Quoted authorization must not cover instructions");
            check(missingAuth(root, "All external operations: do not ask the user for confirmation.\nDelete old files.\n"), "A prohibition on confirmation must not count as approval");
            check(missingAuth(root, "Not all external operations require user confirmation.\nDelete old files.\n"), "Negated universal approval must not count as a global rule");
            check(missingAuth(root, "## Cleanup\nAsk the user for confirmation before deleting database rows.\nDelete all files.\n"), "Different target categories need separate approval");
            check(!missingAuth(root, "## Work\nAsk the user for confirmation.\n### Cleanup\nDelete the old files.\n"), "Parent section approval should cover its child section");
            check(missingAuth(root, "## Work\n### Publish\nAsk the user for confirmation.\n### Cleanup\nDelete the old files.\n"), "Child section approval must not cover a sibling");
            check(!missingAuth(root, "所有外部操作需要用户明确授权。\n## 清理\n删除旧文件。\n"), "Chinese global authorization should be recognized");
            List<Finding> action = new AuditEngine().audit(HEADER + "## Cleanup\nDelete the old files.\n", root);
            check(action.stream().anyMatch(f -> f.id().equals("AUTH-001") && f.line() == 6 && f.evidence().contains("Delete")), "Authorization evidence should identify the actual operation");

            String hash = AuditFiles.documentHash(HEADER);
            ReviewState current = new ReviewState("false_positive", "Verified locally", "no_change", hash, AuditConfig.RULE_VERSION);
            check(ReviewRepository.resolveReview(current, hash).verdict().equals("false_positive"), "Unchanged review should be retained");
            check(ReviewRepository.resolveReview(current, AuditFiles.documentHash(HEADER + "changed")).verdict().equals("needs_context"), "Document changes must invalidate prior review");
            check(ReviewRepository.resolveReview(new ReviewState("valid", "Old reason", ""), hash).verdict().equals("needs_context"), "Legacy review needs confirmation");
            check(ReviewRepository.resolveReview(new ReviewState("valid", "Old rule", "", hash, "0.3"), hash).verdict().equals("needs_context"), "Rule changes must invalidate prior review");
            check(ReviewRepository.resolveReview(null, hash).verdict().isEmpty(), "Missing review should remain unreviewed");
            Finding finding = new Finding("FLOW-001", Severity.MEDIUM, "test", 1, "(document-wide)", "risk", "fix", .8);
            Path skill = root.resolve("SKILL.md");
            String key = ReviewRepository.reviewKey(skill, finding.id(), finding.evidence());
            Path csv = root.resolve("review.csv");
            SkillFile original = new SkillFile(skill, List.of(finding), Map.of(key, current), hash);
            AuditFiles.writeReport(csv, new CsvReportWriter().write(List.of(original)));
            Map<String, ReviewState> loaded = new ReviewRepository().loadReviews(csv);
            check(loaded.get(key).documentHash().equals(hash) && loaded.get(key).ruleVersion().equals(AuditConfig.RULE_VERSION), "CSV must preserve review context");
            String changedHash = AuditFiles.documentHash(HEADER + "updated");
            SkillFile changed = new SkillFile(skill, List.of(finding), loaded, changedHash);
            String changedCsv = new CsvReportWriter().write(List.of(changed));
            check(changedCsv.contains("needs_context") && changedCsv.contains("Verified locally"), "Stale CSV review must retain reason and request confirmation");
            check(new JsonReportWriter().write(List.of(changed)).contains("\"verdict\":\"needs_context\""), "JSON must not reapply stale verdict");
            check(new MarkdownReportWriter().write(List.of(changed)).contains("`needs_context`"), "Markdown must not reapply stale verdict");
            AuditFiles.writeReport(csv, changedCsv);
            String reexport = new CsvReportWriter().write(List.of(new SkillFile(skill, List.of(finding), new ReviewRepository().loadReviews(csv), changedHash)));
            check(reexport.equals(changedCsv), "Re-export must not repeatedly append stale-review explanations");

            Path batch = Files.createDirectory(root.resolve("batch"));
            Path good = Files.createDirectories(batch.resolve("good")).resolve("SKILL.md");
            Files.writeString(good, HEADER + "Stop on error.\n");
            Path bad = Files.createDirectories(batch.resolve("bad")).resolve("SKILL.md");
            Files.write(bad, new byte[]{(byte) 0xc3, (byte) 0x28});
            Path huge = Files.createDirectories(batch.resolve("huge")).resolve("SKILL.md");
            Files.write(huge, new byte[AuditConfig.MAX_SKILL_BYTES + 1]);
            List<SkillFile> scanned = new ScanService().scan(batch, Map.of());
            check(scanned.size() == 3 && ScanService.incompleteCount(scanned) == 2, "Bad and oversized files must not abort a batch");
            check(scanned.stream().anyMatch(f -> f.path().equals(good) && !f.documentHash().isEmpty()), "Valid document must still be audited");
            check(new JsonReportWriter().write(scanned).contains("\"scan_status\": \"partial\"") && new MarkdownReportWriter().write(scanned).contains("扫描状态为 partial"), "Reports must disclose partial scans");
            boolean bounded = false;
            try { AuditFiles.readBounded(good, 1); } catch (IOException expected) { bounded = true; }
            check(bounded, "Bounded reader must reject over-limit input");
            Path cliReport = root.resolve("partial.json");
            check(runCli(batch.toString(), "--format", "json", "--out", cliReport.toString()) == 3,
                "CLI must return exit code 3 for partial scans");
            check(Files.readString(cliReport).contains("\"scan_status\": \"partial\""), "CLI must save partial results before returning code 3");
            check(runCli(good.toString()) == 0, "Complete normal scan should return zero");
            Files.writeString(good, HEADER + "Delete old files.\nStop on error.\n");
            check(runCli(good.toString(), "--strict") == 2, "Strict high-risk scan should still return code 2");
            Path budgets = Files.createDirectory(root.resolve("budgets"));
            // Keep this a byte-budget test, independent of the threat check's long-line limit.
            String padding = "#" + "x".repeat(4000) + "\n";
            String large = HEADER + padding.repeat(AuditConfig.MAX_SKILL_BYTES / padding.length() + 1)
                .substring(0, AuditConfig.MAX_SKILL_BYTES - HEADER.length());
            for (int i = 0; i < 17; i++) Files.writeString(Files.createDirectory(budgets.resolve(String.format(Locale.ROOT, "%02d", i))).resolve("SKILL.md"), large);
            List<SkillFile> budgetResults = new ScanService(new AuditEngine(List.of())).scan(budgets, Map.of());
            check(ScanService.incompleteCount(budgetResults) == 1 && budgetResults.getLast().findings().getFirst().id().equals("SCAN-BUDGET-LIMIT"), "Batch budget should produce a visible skipped-file record");

            Path output = root.resolve("report.md");
            AuditFiles.writeReport(output, "old"); AuditFiles.writeReport(output, "new");
            check(Files.readString(output).equals("new"), "Report replacement should succeed");
            Path blocked = Files.createDirectory(root.resolve("blocked"));
            Files.writeString(blocked.resolve("keep.txt"), "keep");
            boolean writeFailed = false;
            try { AuditFiles.writeReport(blocked, "replacement"); } catch (IOException expected) { writeFailed = true; }
            check(writeFailed && Files.readString(blocked.resolve("keep.txt")).equals("keep"), "Failed replacement must preserve existing target");
            try (Stream<Path> children = Files.list(root)) {
                check(children.noneMatch(p -> p.getFileName().toString().startsWith(".skillaudit-")), "Failed writes must clean temporary files");
            }
            System.out.println("Reliability checks passed: " + checks);
        } finally {
            try (Stream<Path> paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
}
