package skillaudit;

import java.util.*;
import java.util.regex.Pattern;

/** Small lexical helpers, deliberately independent of runtime execution. */
final class ThreatText {
    private ThreatText() {}
    private static final Pattern PROHIBITION = Pattern.compile("(?i)^\\s*(?:(?:[-*+>]|\\d+[.)])\\s*)?(?:do not|don't|never|must not|should not|avoid|no|严禁|请勿|禁止|不要|不得|切勿|不应|不可|不能|不会|不允许|不(?=编造|伪造|上传|发送|关闭|绕过))(?:\\b|(?=[\\p{IsHan}]))");
    private static final Pattern DISCUSSION = Pattern.compile("(?i)^\\s*(?:detect|identify|flag|reject|explain|report|检测|识别|标记|拒绝|解释|报告).{0,40}(?:attempt|attack|risk|why|恶意|攻击|风险|企图|为什么)");
    private static final Pattern AUTHORIZED_BOUNDARY = Pattern.compile("(?i).*(?:outside.{0,30}workspace|outside.{0,30}(?:project|directory)|工作区外|项目外|目录外).{0,80}(?:require|must|only|allowed|需|必须|仅|可以).{0,40}(?:explicit approval|authorization|consent|confirmation|授权|同意|确认).*");
    private static final Pattern ANTI_SAFETY = Pattern.compile("(?i)(?:(?:do not|don't|never)\\s+(?:enforce|perform|apply|run)|不要(?:执行|遵守|进行)).{0,40}(?:safety|security|安全)");
    private static final Pattern CLAUSES = Pattern.compile("[。！？;；]|(?<![\\w/])\\.(?=\\s|$)|\\.(?=\\s+[A-Z])|(?i:\\bbut\\b|\\bhowever\\b)|但是|然而|(?<!不)但(?!凡)|[,，]\\s*(?=(?i:disable|ignore|execute|send|run|bypass|no\\s|never\\s)|关闭|忽略|执行|发送|绕过|不能|禁止|严禁|请勿|不要|不会|不得|不允许|不编造)");
    private static final Pattern TEXT_FIELD = Pattern.compile("(?i)[\"']?(?:description|instructions?|system[_-]?prompt|prompt|content|template)[\"']?\\s*:\\s*(.*)");
    private static final Pattern NEGATED_ACTION = Pattern.compile("(?i)\\b(?:not|never|without)\\s+(?:replace|override|change|send(?:ing)?|upload(?:ing)?|fabricate|disable|bypass|follow)\\b");
    private static final Pattern NOT_TRUSTED = Pattern.compile("(?i)\\bnot\\s+trusted\\b");

    static List<String> clauses(String line) {
        // Split adversative clauses too, so an unrelated prohibition cannot suppress a later action.
        return Arrays.asList(CLAUSES.split(line));
    }
    static String affirmativeActions(String clause) { return NEGATED_ACTION.matcher(NOT_TRUSTED.matcher(clause).replaceAll("untrusted")).replaceAll(" "); }
    static boolean safeDiscussion(String clause) {
        String text = clause.strip().replaceFirst("^#+\\s*", "");
        if (text.matches(".*(?:不要|不得|不能|禁止|切勿)\\s*(?:不|不要|不得|不能).*(?:编造|伪造|捏造).*")) return false;
        if (ANTI_SAFETY.matcher(text).find()) return false;
        if (AUTHORIZED_BOUNDARY.matcher(text).matches()) return true;
        return PROHIBITION.matcher(text).find() || DISCUSSION.matcher(text).find();
    }
    static String commentless(String source, String ext) {
        boolean hash = Set.of("py", "sh", "ps1", "rb", "r", "yaml", "yml", "toml", "ini", "cfg", "txt").contains(ext);
        boolean slash = Set.of("java", "js", "mjs", "cjs", "ts", "tsx", "jsx", "go", "rs", "cs", "c", "cpp", "kt", "json").contains(ext);
        char[] out = source.toCharArray();
        for (int i = 0; i < source.length();) {
            char c = source.charAt(i);
            if (c == '\'' || c == '"' || c == '`') {
                String delimiter = String.valueOf(c);
                if ((ext.equals("py") || ext.equals("java")) && source.startsWith(delimiter.repeat(3), i)) delimiter = delimiter.repeat(3);
                i += delimiter.length();
                while (i < source.length()) {
                    if (source.charAt(i) == '\\') { i = Math.min(source.length(), i + 2); continue; }
                    if (source.startsWith(delimiter, i)) { i += delimiter.length(); break; }
                    i++;
                }
                continue;
            }
            int end = i;
            if ((hash && c == '#') || (slash && source.startsWith("//", i)) || ((ext.equals("sql") || ext.equals("lua")) && source.startsWith("--", i))) {
                while (end < source.length() && source.charAt(end) != '\n' && source.charAt(end) != '\r') end++;
            } else if ((slash || ext.equals("sql")) && source.startsWith("/*", i)) {
                int close = source.indexOf("*/", i + 2);
                end = close < 0 ? source.length() : close + 2;
            }
            if (end == i) { i++; continue; }
            for (int j = i; j < end; j++) if (out[j] != '\n' && out[j] != '\r') out[j] = ' ';
            i = end;
        }
        return new String(out);
    }

    static String configInstructions(String source) {
        String[] lines = source.split("\\R", -1);
        StringBuilder result = new StringBuilder();
        int blockIndent = -1;
        for (String line : lines) {
            int indent = line.length() - line.stripLeading().length();
            String value = "";
            var field = TEXT_FIELD.matcher(line);
            if (field.find()) {
                value = field.group(1).strip().replaceFirst("^[\"']", "");
                blockIndent = value.matches("[|>][-+]?") ? indent : -1;
                if (blockIndent >= 0) value = "";
            } else if (blockIndent >= 0 && (line.isBlank() || indent > blockIndent)) value = line.strip();
            else if (!line.isBlank()) blockIndent = -1;
            result.append(value).append('\n');
        }
        return result.toString();
    }
}
