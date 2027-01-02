package skillaudit;

import java.util.Set;
import java.util.regex.Pattern;

/** Classifies explicit same-line examples, without suppressing runnable command examples. */
final class ReferenceContext {
    private ReferenceContext() {}
    private static final Pattern EXAMPLE = Pattern.compile("(?i)\\b(?:examples?|illustration)\\b|\\be\\.g\\.|\\bfor example\\b|示例|例如|比如|举例");
    private static final Pattern HYPOTHETICAL = Pattern.compile("(?i)\\bmay\\s+(?:justify|benefit from|need|include|contain)\\b|可以(?:附带|包含|考虑)|可(?:附带|包含|考虑)");
    private static final Pattern OPERATIONAL = Pattern.compile("(?i)\\b(?:run|execute|invoke|call|use|required|entrypoint|must exist|example usage)\\b|(?:运行|执行|调用|使用|必需|必须存在)");
    /** Only explicit same-line non-file semantics qualify. Generic tutorial headings do not. */
    static String nonRequiredKind(String text, PathReferences.Reference reference) {
        int offset = reference.offset();
        int start = text.lastIndexOf('\n', Math.max(0, offset - 1)) + 1;
        int end = text.indexOf('\n', offset);
        String line = text.substring(start, end < 0 ? text.length() : end).stripTrailing();
        String ref = PathReferences.linkTarget(reference.path()).path();
        if (line.matches("(?i).*(?:required (?:local|input)|must exist|必需|必须存在|必需输入).*")) return "";
        if (ref.equals("tools/list") && line.matches("(?i).*\\bstatusline\\b.*")
            && line.matches("(?i).*\\btool\\b.*") && line.matches("(?i).*\\b(?:server|entrypoint)\\b.*")) return "protocol";
        if (ref.equals("tools/list") && line.contains("`resources/read`") && line.matches("(?i).*\\bserver\\b.*")) return "protocol";
        boolean inlineSyntax = insideInlineCode(line, offset - start) && (line.contains("`[") || line.contains("`!["));
        if (inlineSyntax && line.matches("(?i).*(?:Markdown links?|external URLs|relative paths|becomes).*")) return "syntax example";
        if (line.stripLeading().startsWith("|") && ref.matches("bin/Debug/net[A-Z]/.*")
            && text.matches("(?s).*\\|\\s*Node\\.js\\s*\\|\\s*\\.NET\\s*\\|.*")) return "build template";
        if (line.matches("(?i).*Story id:.*export name.*") && (ref.equals("src/") || ref.matches("src/.+\\.story\\.[a-z]+"))) return "project example";
        if (line.matches("(?i).*through their interpreter in the prose.*never by bare path.*")) return "interpreter example";
        if (ref.matches("\\.playwright-cli/page-[0-9TtZz:.\\-]+\\.yml")) {
            String[] rows = text.split("\\R", -1);
            int at = FindingSupport.lineOf(text, offset) - 1;
            boolean transcript = false, introduction = false;
            for (int i = Math.max(0, at - 12); i < at; i++) {
                transcript |= rows[i].stripLeading().startsWith("> playwright-cli ");
                introduction |= rows[i].matches("(?i).*provides a snapshot of the current browser state.*");
            }
            if (transcript && introduction) return "generated transcript";
        }
        if (ref.equals("tools/list") && line.matches("(?i).*\\b(?:MCP|API|JSON-RPC|endpoint)\\b.*")) return "protocol";
        if (OPERATIONAL.matcher(line.replace("运行时生成", "")).find()) return "";
        if (line.matches("(?i).*(?:\\b(?:generated output|runtime output|generated file)\\b|运行时生成|生成的(?:文件|输出)).*")) return "generated";
        if (line.matches("(?i).*(?:\\boptional (?:dependency|tool|file)\\b|可选(?:依赖|工具|文件)).*")) return "optional";
        return "";
    }

    private static boolean insideInlineCode(String line, int position) {
        for (int i=0;i<line.length();i++) {
            if(line.charAt(i)!='`') continue;
            int run=1; while(i+run<line.length()&&line.charAt(i+run)=='`')run++;
            int end=line.indexOf("`".repeat(run),i+run);
            if(end<0)return false;
            if(position>=i && position<end+run)return true;
            i=end+run-1;
        }
        return false;
    }

    static boolean illustrative(String text, int offset) {
        int start = text.lastIndexOf('\n', Math.max(0, offset - 1)) + 1;
        int end = text.indexOf('\n', offset);
        if (end < 0) end = text.length();
        String line = text.substring(start, end).stripTrailing();
        String prefix = text.substring(start, offset);
        String[] lines = text.split("\\R", -1);
        int target = FindingSupport.lineOf(text, offset) - 1;
        String[] languages = MarkdownSupport.fencedLanguages(lines);
        Set<String> illustrativeLanguages = Set.of("text", "plaintext", "markdown", "md");
        if (languages[target] != null && illustrativeLanguages.contains(languages[target])) return true;
        if (OPERATIONAL.matcher(line).find()) return false;
        if (EXAMPLE.matcher(prefix).find() || HYPOTHETICAL.matcher(prefix).find()) return true;
        int previous = target - 1;
        while (previous >= 0 && lines[previous].isBlank()) previous--;
        if (previous >= 0 && languages[previous] != null && illustrativeLanguages.contains(languages[previous])) {
            int opening = previous;
            while (opening > 0 && languages[opening - 1] != null) opening--;
            int introduction = opening - 1;
            while (introduction >= 0 && lines[introduction].isBlank()) introduction--;
            return introduction >= 0 && EXAMPLE.matcher(lines[introduction]).find();
        }
        return false;
    }
}
