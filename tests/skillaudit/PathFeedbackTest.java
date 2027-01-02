package skillaudit;
import java.nio.file.*;
import java.util.*;

public final class PathFeedbackTest {
 private static int checks;
 private static final List<String> errors=new ArrayList<>();
 private static List<Finding> scan(Path dir,String body){return new AuditEngine().audit("---\nname: paths\ndescription: Inspect documents when requested.\n---\n"+body,dir);}
 private static void check(boolean ok,String label){checks++;if(!ok)errors.add(label);}
 private static boolean missing(List<Finding> fs){return fs.stream().anyMatch(f->Set.of("REF-001","IMPL-REF-MISSING").contains(f.id()));}
 public static void main(String[] args)throws Exception{
  Path dir=Files.createTempDirectory("path-feedback-");
  try{
   String variable = "$UNSET_SKILLAUDIT_TEST/skills/playwright/scripts/playwright_cli.sh";
   check(PathReferences.implementations("Save `$JOB/generation-prompt.md`.").isEmpty(), "Markdown extension is not truncated into source extension");
   List<Finding> symbolic = scan(dir, "Run `" + variable + "`.");
   check(!missing(symbolic) && symbolic.stream().anyMatch(f -> f.id().equals("IMPL-REF-UNVERIFIED") && f.evidence().contains(variable)), "Unknown variable preserved and unverified");
   Files.createDirectory(dir.resolve(".git"));
   Path codex = Files.createDirectories(dir.resolve("codex/skills/playwright/scripts"));
   Files.writeString(codex.resolve("playwright_cli.sh"), "echo test");
   String known = "$CODEX_HOME/skills/playwright/scripts/playwright_cli.sh";
   check(PathReferences.variableStatus(known, "", dir, Map.of("CODEX_HOME", dir.resolve("codex").toString())).equals("exists"), "Configured variable within project resolves");
   check(PathReferences.variableStatus(known, "", dir, Map.of("CODEX_HOME", dir.resolve("missing").toString())).equals("missing"), "Configured missing dependency within project");
   check(PathReferences.variableStatus(known, "", dir, Map.of("CODEX_HOME", dir.getParent().toString())).equals("unverified"), "External variable root remains unverified");
   Files.createDirectories(dir.resolve(".codex/skills/playwright/scripts"));
   Files.writeString(dir.resolve(".codex/skills/playwright/scripts/playwright_cli.sh"), "echo test");
   check(PathReferences.variableStatus(known, "${CODEX_HOME:-$HOME/.codex}", dir, Map.of("HOME", dir.toString())).equals("exists"), "Documented default within boundary resolves");
   check(PathReferences.variableStatus(known, "", dir, Map.of("HOME", dir.toString())).equals("unverified"), "Undeclared default is not assumed");
   for(String body:List.of(
    "Advertise exactly one valid statusline entrypoint per tool in `tools/list`. Use the stable server and tool names for the saved selection.",
    "When choosing between wikilinks and Markdown links: use `[[wikilinks]]` for notes and `[text](url)` for external URLs only.",
    "- Link other docs pages with relative paths: `[test locks](./test-parallel.md#test-locks)`.",
    "- An image `![alt](./images/foo.png)` becomes `![alt](https://example.test/foo.png)` in every language.",
    "| Node.js | .NET |\n|---|---|\n| `npx playwright install --no-remove` | `pwsh bin/Debug/netX/playwright.ps1 install --no-remove` |",
    "## Snapshots\nAfter each command, playwright-cli provides a snapshot of the current browser state.\n```bash\n> playwright-cli goto https://example.com\n### Snapshot\n[Snapshot](.playwright-cli/page-2026-02-14T19-22-42-679Z.yml)\n```",
    "- Story id: path under `src/` without the `.story.*` extension, plus the export name — `src/components/Button.story.tsx` export `Primary` → `components/Button/Primary`.",
    "Invoke bundled scripts through their interpreter in the prose (`bash scripts/tool.sh`, `node scripts/tool.js`), never by bare path: some harness plugin packagers strip executable bits, and a bare `scripts/tool.sh` fails there with `Permission denied`."))
    check(!missing(scan(dir,body)),"Explicit protocol or documentation example: "+body);
   Files.createDirectories(dir.resolve("scripts"));Files.writeString(dir.resolve("scripts/task-start"),"echo ok\n");
   check(!missing(scan(dir,"Run this skill's `scripts/task-start PLAN_FILE N` by its absolute path.")),"Existing extensionless command separates arguments");
   for(String body:List.of("Read required local file `tools/list`.","Run `scripts/tool.sh`.","Run `scripts/tool.js`.","Read [note](./test-parallel.md).","Required image [image](./images/foo.png).","Read required input [snapshot](.playwright-cli/page-2026-02-14T19-22-42-679Z.yml).","Run `pwsh bin/Debug/netX/playwright.ps1 install --no-remove`.","Required local source `src/components/Button.story.tsx`.","Run `scripts/missing-task PLAN_FILE N`."))
    check(missing(scan(dir,body)),"Actual dependency remains checked: "+body);
   Files.writeString(dir.resolve("scripts/file with spaces"),"echo ok\n");
   check(!missing(scan(dir,"Read `scripts/file with spaces`.")),"Existing extensionless filename with spaces remains whole");
   check(missing(scan(dir,"Read [input](scripts/task-start%20PLAN_FILE%20N).")),"Markdown destination is a filename, not a shell command");
   check(missing(scan(dir,"Use Markdown links like `[x](url)`; read [real](assets/missing.json).")),"Inline syntax sample cannot suppress adjacent real link");
   check(missing(scan(dir,"Run `scripts/task-start missing filename`.")),"Ambiguous lowercase words do not truncate missing spaced filenames");
   check(!missing(scan(dir,"Advertise exactly one valid statusline entrypoint per tool in `tools/list`. Use stable server and tool names.\r\n")),"CRLF protocol context matches LF behavior");
   check(!missing(scan(dir,"Exercise `tools/list` and `resources/read` with a representative snapshot. After adding the server, start a new conversation. Check the entrypoint metadata in `tools/list`.\r\n")),"Tool discovery exercise remains protocol context");
   if(!errors.isEmpty())throw new AssertionError(String.join("\n",errors));
   System.out.println("Path feedback checks passed: "+checks);
  }finally{try(var files=Files.walk(dir)){for(Path f:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(f);}}
 }
}
