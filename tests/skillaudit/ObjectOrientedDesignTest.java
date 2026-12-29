package skillaudit;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/** Verifies rule composition and report strategies through their interfaces. */
public final class ObjectOrientedDesignTest {
    private static int checks;
    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("skillaudit-oop-");
        try {
            AtomicInteger calls = new AtomicInteger();
            Finding example = new Finding("TEST-RULE", Severity.LOW, "test", 1, "evidence", "risk", "fix", 1);
            AuditRule first = (document, findings) -> {
                check(!document.text().startsWith("\uFEFF"), "Rules must receive normalized text");
                check(document.baseDir().isAbsolute(), "Rules must receive an absolute base path");
                findings.add(example); calls.incrementAndGet();
            };
            AuditRule second = (document, findings) -> { findings.add(example); calls.incrementAndGet(); };
            List<AuditRule> configured = new ArrayList<>(List.of(first, second));
            AuditEngine engine = new AuditEngine(configured);
            configured.clear();
            List<Finding> results = engine.audit("\uFEFFbody", root);
            check(calls.get() == 2 && results.size() == 1, "Engine must compose injected rules and deduplicate findings");
            boolean immutable = false;
            try { results.clear(); } catch (UnsupportedOperationException expected) { immutable = true; }
            check(immutable, "Engine result must be immutable");
            Files.writeString(root.resolve("SKILL.md"), "body");
            List<SkillFile> scanned = new ScanService(engine).scan(root, Map.of());
            check(scanned.size() == 1 && scanned.getFirst().findings().equals(results), "Scanner must use its injected engine");
            ReportWriter custom = files -> "custom " + files.size();
            Map<String, ReportWriter> formats = new HashMap<>(Map.of("custom", custom));
            ReportService service = new ReportService(formats); formats.clear();
            check(service.render("custom", scanned).equals("custom 1"), "Report service must dispatch through writer interface");
            Path report = root.resolve("result.txt"); service.save(report, "custom", scanned);
            check(Files.readString(report).equals("custom 1"), "Injected writer must work in save flow");
            boolean refused = false;
            try { service.save(root.resolve("SKILL.md"), "custom", scanned); } catch (IllegalArgumentException expected) { refused = true; }
            check(refused && Files.readString(root.resolve("SKILL.md")).equals("body"), "Every writer must share overwrite protection");
            boolean unknown = false;
            try { service.render("missing", scanned); } catch (IllegalArgumentException expected) { unknown = true; }
            check(unknown, "Unknown format must fail clearly");
            List<Finding> mutableFindings = new ArrayList<>(results);
            Map<String, ReviewState> mutableReviews = new HashMap<>();
            SkillFile snapshot = new SkillFile(root.resolve("SKILL.md"), mutableFindings, mutableReviews, "hash");
            mutableFindings.clear(); mutableReviews.put("test", new ReviewState("valid", "", ""));
            check(snapshot.findings().size() == 1 && snapshot.reviews().isEmpty(), "Data model must retain independent collection snapshots");
            System.out.println("Object-oriented design checks passed: " + checks);
        } finally {
            try (Stream<Path> paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
}
