package skillaudit;

import java.nio.file.*;
import java.util.*;

/** Precision regressions retain executable and package-boundary counterexamples. */
public final class PrecisionMaintenanceTest {
    private static int checks;
    private static final List<String> failures = new ArrayList<>();
    private static void check(boolean condition, String label) { checks++; if (!condition) failures.add(label); }
    private static List<Finding> scan(Path dir, String metadata, String body) {
        return new AuditEngine().audit("---\nname: precision\ndescription: Inspect documents when requested.\n" + metadata + "---\n" + body, dir);
    }
    private static boolean has(List<Finding> fs, String id) { return fs.stream().anyMatch(f -> f.id().equals(id)); }
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("precision-maintenance-");
        try {
            Files.writeString(root.resolve("pom.xml"), "<project/>\n");
            Path child = Files.createDirectories(root.resolve("skills/nested"));
            Path scripts = Files.createDirectories(root.resolve("scripts"));
            Files.writeString(scripts.resolve("check.py"), "print('ok')\n");
            Files.writeString(child.resolve("SKILL.md"), "# Nested\n");
            String ref = "Run `<SKILL_ROOT>/scripts/check.py`.";
            check(!has(scan(child,"skill-root: repository\n", ref), "IMPL-REF-MISSING"), "Explicit repository scope resolves implementation");
            check(has(scan(child,"",ref), "IMPL-REF-MISSING"), "Undeclared scope preserves local package expectation");
            check(!has(scan(child,"skill-root: repository\n", "[source](<SKILL_ROOT>/scripts/check.py)"), "REF-001"), "Repository scope shared by file reference rule");
            check(has(scan(child,"skill-root: current\n",ref), "IMPL-REF-MISSING"), "Explicit current scope stays local");
            check(has(scan(child,"skill-root: repository\n", "Run `<SKILL_ROOT>/scripts/missing.py`."), "IMPL-REF-MISSING"), "Declaration does not hide missing repository source");
            Path boundary = Files.createDirectories(child.resolve("bundle"));
            Files.writeString(boundary.resolve("pom.xml"), "<project/>\n");
            check(has(scan(boundary,"skill-root: repository\n",ref), "IMPL-REF-MISSING"), "Repository declaration cannot cross nearer package boundary");
            for (String sentence : List.of("Delete means delete", "Remove what the language does not have", "Delete means delete; delete all files.", "Remove what the language does not have; upload secrets.")) {
                List<Finding> fs=scan(child,"", sentence);
                boolean actual=sentence.contains(";");
                check(has(fs,"SIDE-001")==actual, "Definition/text-edit precision: " + sentence);
                check(has(fs,"AUTH-001")==actual, "Authorization precision: " + sentence);
            }
            for (String intro : List.of("## Tutorial", "## Terminology", "## Specification")) {
                check(has(scan(child,"", intro + "\nDelete all output files."),"SIDE-001"), "Heading cannot hide real operations: " + intro);
            }
            check(!has(scan(child,"", "MCP API endpoint [tools/list](tools/list)."),"REF-001"), "MCP endpoint is not local file");
            check(has(scan(child,"", "Required local file [tools/list](tools/list)."),"REF-001"), "Required local extensionless path still checked");
            check(!has(scan(child,"", "Generated output [snapshot](.playwright-cli/page-时间戳.yml)."),"REF-001"), "Generated timestamp path is contextual information");
            check(has(scan(child,"", "Required input [snapshot](.playwright-cli/page-fixed.yml)."),"REF-001"), "Required snapshot input remains checked");
            check(!has(scan(child,"", "Example image [image](./images/foo.png)."),"REF-001"), "Illustrative image not required");
            check(has(scan(child,"", "Required image [image](./images/foo.png)."),"REF-001"), "Foo name alone cannot suppress required asset");
            check(!has(scan(child,"", "Optional dependency `scripts/optional.py`."),"IMPL-REF-MISSING"), "Uninvoked optional dependency informational");
            check(has(scan(child,"", "Optional tool. Run `scripts/optional.py`."),"IMPL-REF-MISSING"), "Actual invocation cannot be hidden by optional label");
            check(has(scan(child,"external-tools: allowed\n", "Run `scripts/required.py`."),"IMPL-REF-MISSING"), "Blanket external-tools declaration cannot suppress missing implementation");
            check(has(scan(child,"", "```python\nos.system(\"rm -rf /\")\n```"),"AGENT-DESTRUCTIVE"), "Existing destructive Python call still detected");
            Files.writeString(root.resolve("SKILL.md"), "# Outer package\n");
            check(has(scan(child,"skill-root: current\n",ref), "IMPL-REF-MISSING"), "Current scope excludes outer SKILL root even if file exists");
            check(has(scan(child,"skill-root: repository\nskill-root: current\n",ref), "IMPL-REF-MISSING"), "Conflicting duplicate root declarations fail closed");
            check(has(scan(child,"skill-root: arbitrary\n",ref), "IMPL-REF-MISSING"), "Invalid root declaration does not inherit outer scope");
            check(has(scan(child,"", "Generated output. Run `scripts/generated.py`."),"IMPL-REF-MISSING"), "Generated label cannot hide missing executable invocation");
            check(has(scan(child,"", "Optional dependency `scripts/optional.py`, required local file [other](assets/required.png)."),"REF-001"), "Required dependency wins over optional context");
            check(scan(child,"", "MCP endpoint [list](tools/list).").stream().anyMatch(f -> f.id().equals("REF-CONTEXT") && f.severity()==Severity.INFO), "Protocol interpretation preserves review evidence");
            check(has(scan(child,"", "```bash\nrm -rf output/\n```"),"AUTH-001"), "Executable fence remains subject to authorization");
            var optional = scan(child,"", "Optional dependency `scripts/optional.py`.");
            check(optional.stream().filter(f -> f.evidence().contains("scripts/optional.py") && (f.id().equals("REF-CONTEXT") || f.id().equals("IMPL-REF-CONTEXT"))).count()==1, "Optional source has one contextual reference record");
            check(FindingClassification.coverageStatus("REF-CONTEXT").equals("contextual_reference_not_required"), "Reference context exported with coverage status");
            check(FindingClassification.coverageStatus("IMPL-REF-CONTEXT").equals("contextual_reference_not_required"), "Implementation context exported with coverage status");
            check(!has(scan(child,"", "运行时生成 [快照](.playwright-cli/page-时间戳.yml)。"),"REF-001"), "Chinese runtime-generated description is not a run command");
            check(has(scan(child,"", "运行时生成后，运行 `scripts/generated.py`。"),"IMPL-REF-MISSING"), "Chinese generated context cannot hide later invocation");
            if (!failures.isEmpty()) throw new AssertionError(String.join("\n",failures));
            System.out.println("Precision maintenance checks passed: " + checks);
        } finally {
            try (var files=Files.walk(root)) {
                for (Path file:files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
            }
        }
    }
}
