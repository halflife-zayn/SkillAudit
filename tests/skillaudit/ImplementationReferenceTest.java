package skillaudit;

import java.nio.file.*;
import java.util.*;

/** Distinguishes illustrative filenames from runnable or required dependencies. */
public final class ImplementationReferenceTest {
    private static final String HEADER = "---\nname: reference-test\ndescription: Create a Skill when requested.\n---\n";
    private static int checks;
    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
    private static List<Finding> audit(Path root, String body) { return new AuditEngine().audit(HEADER + body, root); }
    private static boolean missing(List<Finding> fs) { return fs.stream().anyMatch(f -> Set.of("IMPL-REF-MISSING", "REF-001").contains(f.id())); }
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("reference-context-");
        try {
            String screenshot = "- **Example:** `scripts/rotate_pdf.py` for a PDF operation that would otherwise require recreating the same code.\n";
            check(!missing(audit(root, screenshot)), "skill-creator illustrative script must not be reported as missing dependency");
            check(audit(root, screenshot).stream().anyMatch(f -> f.id().equals("IMPL-REF-EXAMPLE") && f.severity() == Severity.INFO && f.line() == 5), "Illustrative reference classification is visible with original location");
            for (String example : List.of("例如：`scripts/demo.py` 可以作为可复用代码的例子。", "For example, `scripts/demo.py` can describe a possible future helper.", "e.g. `scripts/demo.py` for a possible helper.", "A repeated PDF transformation may justify a `scripts/rotate_pdf.py` helper.", "- **Examples:** `references/schema.md` for database tables.", "```markdown\n- For document internals, read [references/schema.md](references/schema.md).\n```", "For example, a deployment Skill can separate provider details:\n\n```text\nreferences/aws.md\n```\n\nWhen the user chooses AWS, read `references/aws.md`."))
                check(!missing(audit(root, example)), "Illustrative filename should not require a file: " + example);
            for (String actual : List.of("Run `python scripts/rotate_pdf.py input.pdf`.", "Use `scripts/rotate_pdf.py` to process the input.", "Example: run `python scripts/rotate_pdf.py input.pdf`.", "Example: use `scripts/rotate_pdf.py` to process this task.", "示例：使用 `scripts/rotate_pdf.py` 处理文件。", "```sh\npython scripts/rotate_pdf.py input.pdf\n```", "示例：执行 `scripts/rotate_pdf.py`。", "Example: `scripts/rotate_pdf.py` is required to run this Skill.", "Read [schema](references/schema.md)."))
                check(missing(audit(root, actual)), "Runnable or required reference still needs a file: " + actual);
            check(missing(audit(root, screenshot + "Run `python scripts/rotate_pdf.py` after receiving the input.")), "An illustrative mention must not suppress a later real dependency on the same path");
            Files.createDirectory(root.resolve("scripts"));
            Files.writeString(root.resolve("scripts/rotate_pdf.py"), "print('ready')\n");
            check(!missing(audit(root, "Run `python scripts/rotate_pdf.py`.")), "Existing runnable source still resolves normally");
            check(new JsonReportWriter().write(List.of(new SkillFile(root.resolve("SKILL.md"), audit(root, screenshot), Map.of(), "hash"))).contains("IMPL-REF-EXAMPLE"), "Reference classification remains in reports");
            System.out.println("Implementation reference checks passed: " + checks);
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
    }
}
