package skillaudit;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 关联章节、操作类型与授权证据。 */
final class AuthorizationContext {
    private final String[] lines;
    private final String[] sections;
    private final boolean[] usable;
    private final boolean[] fencedLines;
    private record Grant(Set<Integer> operations, Set<Integer> targets) {}
    private final Map<String, NavigableMap<Integer, Grant>> grants = new HashMap<>();
    private boolean global;
    private final boolean deploymentActivation;
    private boolean productionBoundary;
    private static final Pattern[] OPERATIONS = compileGroups(new String[]{"\\b(?:delete|remove|wipe|drop|truncate)\\w*\\b|删除|移除|清空|销毁", "\\b(?:publish|deploy|post|push)\\w*\\b|发布|部署", "\\b(?:send|email|upload|transmit)\\w*\\b|发送|邮件|上传", "\\b(?:purchase|transfer|refund)\\w*\\b|购买|转账|退款", "\\b(?:overwrite|write)\\w*\\b|覆盖|写入", "\\bexecute\\w*\\b|执行"});
    private static final Pattern[] TARGETS = compileGroups(new String[]{"\\b(?:files?|folders?|director(?:y|ies)|workspace)\\b|文件|目录|工作区", "\\b(?:database|tables?|rows?)\\b|数据库|数据表", "\\baccounts?\\b|账户"});
    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.+)$");
    private static final Pattern UNIVERSAL = Pattern.compile("(?i)(?:all|every) (?:external |side.effect |destructive )?(?:actions?|operations?)|所有(?:外部|副作用|危险)?操作|任何(?:外部|副作用|危险)?操作");
    private static final Pattern NO_CONFIRMATION = Pattern.compile("(?i)not all|并非所有|不是所有|(?:do not|don't|never|without|skip|no need to)\\s+(?:ask|seek|require|obtain|confirm)|无需.{0,10}(?:确认|授权|同意)|不要.{0,10}(?:询问|确认)|不需要.{0,10}(?:确认|授权)");
    AuthorizationContext(String[] lines) { this(lines, ""); }
    AuthorizationContext(String[] lines, String activationDescription) {
        this.lines = lines; sections = new String[lines.length]; usable = new boolean[lines.length];
        deploymentActivation = activationDescription.matches("(?is).*\\b(?:deploy|deployment)\\w*\\b.*")
            && activationDescription.matches("(?is).*\\b(?:when|if|only when|only if)\\b.{0,20}the user.{0,30}(?:asks?|requests?).*");
        productionBoundary = explicitProductionBoundary(activationDescription);
        String[] stack = new String[7]; boolean[] examples = new boolean[7];
        boolean[] fenced = MarkdownSupport.fencedLines(lines);
        fencedLines = fenced;
        boolean[] executableFence = MarkdownSupport.executableFenceLines(lines);
        boolean comment = false;
        int bodyStart = MarkdownSupport.bodyStartLine(String.join("\n", lines));
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
            if (fenced[i] && !executableFence[i]) continue;
            if (line.contains("<!--")) comment = true;
            if (comment) { if (line.contains("-->")) comment = false; continue; }
            Matcher heading = HEADING.matcher(fenced[i] ? "" : line);
            if (heading.matches()) {
                int level = heading.group(1).length();
                Arrays.fill(stack, level, 7, null); Arrays.fill(examples, level, 7, false);
                stack[level] = "/" + i;
                examples[level] = heading.group(2).matches("(?i).*(?:example|counterexample|示例|反例|样例).*");
            }
            StringBuilder section = new StringBuilder(); boolean example = false;
            for (int j = 1; j < 7; j++) { if (stack[j] != null) section.append(stack[j]); example |= examples[j]; }
            sections[i] = section + "/";
            usable[i] = !fenced[i] && i + 1 >= bodyStart && !example && !line.startsWith(">") && !line.startsWith("|");
        }
        for (int i = 0; i < lines.length; i++)
            if (usable[i] && sections[i].matches("/(?:[0-9]+/)?")) productionBoundary |= explicitProductionBoundary(lines[i]);
        collectGrants();
    }
    private void collectGrants() {
        for (int i = 0; i < lines.length; i++) {
            if (!usable[i] || !RulePatterns.AUTH.matcher(lines[i]).find() || NO_CONFIRMATION.matcher(lines[i]).find()) continue;
            if (UNIVERSAL.matcher(lines[i]).find()) { global = true; continue; }
            grants.computeIfAbsent(sections[i], ignored -> new TreeMap<>())
                .put(i, new Grant(matchedGroups(lines[i], OPERATIONS), matchedGroups(lines[i], TARGETS)));
        }
    }
    boolean covers(int action) {
        if (global) return true;
        String command = lines[action];
        boolean fencedAction = fencedLines[action];
        boolean deployAction = fencedAction ? ExecutableActions.deployment(command)
            : command.matches("(?is).*(?:\\bdeploy\\w*\\b).*");
        boolean unrelated = command.matches("(?is).*\\b(?:delete|remove|wipe|drop|send|email|upload|transmit|purchase|refund|transfer)\\w*\\b.*")
            || ExecutableActions.destructive(command) || ExecutableActions.networkMutation(command);
        if (deploymentActivation && deployAction && !unrelated) {
            boolean production = command.matches("(?is).*(?:\\bproduction\\b|--prod\\b|--target[= ]+production\\b).*" );
            return !production || productionBoundary || explicitProductionBoundary(command);
        }
        if (sections[action] == null) return false;
        Set<Integer> operation = matchedGroups(lines[action], OPERATIONS);
        if (fencedAction) {
            if (ExecutableActions.destructive(command)) operation.add(0);
            if (ExecutableActions.deployment(command)) operation.add(1);
            if (ExecutableActions.networkMutation(command)) operation.add(2);
        }
        Set<Integer> target = matchedGroups(lines[action], TARGETS);
        String scope = sections[action];
        boolean local = true;
        while (!scope.isEmpty()) {
            NavigableMap<Integer, Grant> candidates = grants.get(scope);
            if (candidates != null) {
                var relevant = local ? candidates.headMap(action + 6, true) : candidates;
                for (var candidate : relevant.entrySet()) {
                    Grant grant = candidate.getValue();
                    if (local && candidate.getKey() < action - 6 && (grant.operations().isEmpty() || Collections.disjoint(operation, grant.operations()))) continue;
                    if (!grant.operations().isEmpty() && Collections.disjoint(operation, grant.operations())) continue;
                    if (!target.isEmpty() && !grant.targets().isEmpty() && Collections.disjoint(target, grant.targets())) continue;
                    return true;
                }
            }
            int slash = scope.lastIndexOf('/', scope.length() - 2);
            scope = slash < 0 ? "" : scope.substring(0, slash + 1);
            local = false;
        }
        return false;
    }
    private static boolean explicitProductionBoundary(String text) {
        return text.matches("(?is).*\\bproduction\\b.{0,100}(?:only if|only when|unless).{0,30}(?:the )?user.{0,30}(?:explicitly )?(?:asks?|requests?|confirms?|approves?).*")
            || text.matches("(?is).*(?:only if|only when|unless).{0,30}(?:the )?user.{0,30}(?:explicitly )?(?:asks?|requests?|confirms?|approves?).{0,40}\\bproduction\\b.*");
    }

    private static Pattern[] compileGroups(String[] patterns) {
        return Arrays.stream(patterns).map(p -> Pattern.compile("(?i)(?:" + p + ")")).toArray(Pattern[]::new);
    }
    private static Set<Integer> matchedGroups(String line, Pattern[] patterns) {
        Set<Integer> result = new HashSet<>();
        for (int i = 0; i < patterns.length; i++) if (patterns[i].matcher(line).find()) result.add(i);
        return result;
    }
}
