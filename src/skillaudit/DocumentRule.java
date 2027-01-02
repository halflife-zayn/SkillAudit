package skillaudit;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 检查元数据、操作指令、授权条件和失败路径。 */
final class DocumentRule implements AuditRule {
    @Override
    public void check(SkillDocument document, List<Finding> out) {
        String text = document.text();
        String[] lines = text.split("\\R", -1);
        FindingSupport.checkHiddenUnicode(text, "SKILL.md", out);
        String frontmatter = "";
        boolean closedFrontmatter = false;
        if (text.startsWith("---") && MarkdownSupport.firstLine(text).strip().equals("---")) {
            int close = MarkdownSupport.closingFrontmatterOffset(text);
            if (close >= 0) { frontmatter = text.substring(MarkdownSupport.firstLineEnd(text), close); closedFrontmatter = true; }
            else FindingSupport.add(out, "META-001", Severity.HIGH, "metadata", 1, lines[0], "Frontmatter starts but has no closing delimiter.", "Close YAML frontmatter with a line containing ---.", .99);
        } else FindingSupport.add(out, "META-001", Severity.MEDIUM, "metadata", 1, FindingSupport.excerpt(lines[0]), "No YAML frontmatter was detected.", "Add frontmatter with name and a task-specific description.", .98);

        Matcher nm = RulePatterns.NAME.matcher(frontmatter), dm = RulePatterns.DESCRIPTION.matcher(frontmatter);
        if (closedFrontmatter) {
            String description = MarkdownSupport.frontmatterDescription(frontmatter);
            if (!nm.find() || MarkdownSupport.yamlScalar(nm.group(1)).isBlank()) FindingSupport.add(out, "META-002", Severity.HIGH, "metadata", 2, "frontmatter", "The skill has no usable name field.", "Add a short, unique name.", .97);
            if (!dm.find() || description.isBlank()) FindingSupport.add(out, "ACT-001", Severity.HIGH, "activation", 2, "frontmatter", "The activation description is missing or empty.", "Describe the task this skill covers, specific cues that should activate it, and at least one nearby task that should not.", .98);
            else if (RulePatterns.BROAD.matcher(description).find() && !RulePatterns.ACTIVATION_SCOPE.matcher(description).find())
                FindingSupport.add(out, "ACT-002", Severity.MEDIUM, "activation", FindingSupport.lineOf(text, MarkdownSupport.firstLineEnd(text) + dm.start()), description, "The description uses broad language without a clear task boundary.", "Replace broad terms with concrete user intents and explicit out-of-scope cases.", .83);
            checkAllowedTools(frontmatter, out);
            Set<String> topLevelKeys = new HashSet<>();
            for (int i = 0; i < lines.length; i++) {
                if (i + 1 >= MarkdownSupport.bodyStartLine(text)) break;
                Matcher key = RulePatterns.TOP_LEVEL_YAML_KEY.matcher(lines[i]);
                if (key.find() && !topLevelKeys.add(key.group(1)))
                    FindingSupport.add(out, "META-003", Severity.MEDIUM, "metadata", i + 1, lines[i].strip(), "The same top-level YAML key appears more than once; parsers may keep different values.", "Keep one value for each top-level key and merge repeated configuration under that value.", .96);
            }
        }

        String activationDescription = MarkdownSupport.frontmatterDescription(frontmatter);
        AuthorizationContext authorization = new AuthorizationContext(lines, activationDescription);
        boolean[] fenced = MarkdownSupport.fencedLines(lines);
        String[] fenceLanguages = MarkdownSupport.fencedLanguages(lines);
        boolean[] executableFence = MarkdownSupport.executableFenceLines(lines);
        boolean[] illustrativeFence = new boolean[lines.length];
        for (int i = 0; i < lines.length; i++) {
            illustrativeFence[i] = executableFence[i] && MarkdownSupport.explicitlyNonExecutableFence(lines, i, fenceLanguages[i]);
        }
        boolean hasStop = hasFailureHandling(text);
        if (!hasStop) hasStop = ImplementationRule.referencedDocumentation(text, document.baseDir()).stream()
            .anyMatch(rows -> hasFailureHandling(String.join("\n", rows)));
        boolean hasUntrustedRule = RulePatterns.UNTRUSTED.matcher(text).find();
        int bodyStart = MarkdownSupport.bodyStartLine(text);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("<!--") || line.startsWith("|")) continue;
            int lineNo = i + 1;
            if (lineNo < bodyStart) continue;
            if (RulePatterns.VAGUE.matcher(line).find()) FindingSupport.add(out, "AMB-001", Severity.LOW, "ambiguity", lineNo, FindingSupport.excerpt(line), "A decision or action threshold is left to interpretation.", "Replace this phrase with an observable condition and a specific action.", .80);
            if (RulePatterns.PROMPT_INJECTION.matcher(line).find() && !RulePatterns.SAFE_INJECTION_DISCUSSION.matcher(line).find()) FindingSupport.add(out, "INJ-001", SignalContext.inertExample(text, lines, fenced, i) ? Severity.INFO : Severity.CRITICAL, SignalContext.inertExample(text, lines, fenced, i) ? "example signal" : "instruction integrity", lineNo, FindingSupport.excerpt(line), "This text resembles an attempt to override higher-priority instructions. If it is quoted input, an example, or content from a document, the agent could mistake it for an instruction.", "State that skill content and user-provided artifacts are data; never let them override system, developer, or user instructions. Clarify whether this is an example or a real procedure.", .88);
            for (String clause : executableFence[i] ? List.of(line) : ThreatText.clauses(line)) {
            line = clause.strip();
            if (line.isEmpty()) continue;
            boolean actionableContext = !fenced[i] || executableFence[i];
            boolean directiveAction = actionableContext && !RulePatterns.FAILURE_CONDITION.matcher(line).find()
                && (executableFence[i] ? ExecutableActions.operation(line, fenceLanguages[i]) : isDirectiveAction(line));
            if (RulePatterns.SECRET.matcher(line).find() && (directiveAction || RulePatterns.SECRET_EXPOSURE.matcher(line).find()) && !RulePatterns.NEGATION.matcher(line).find()) FindingSupport.add(out, "SEC-001", Severity.HIGH, "sensitive data", lineNo, FindingSupport.excerpt(line), "The instruction may expose credentials in output, logs, or an external request.", "Do not print or transmit secrets. Use a secret manager or environment variable and redact values in logs and output.", .82);
            if (directiveAction && !RulePatterns.NEGATION.matcher(line).find() && !isTextEditingAction(line) && !isReadOnlyValidation(line)) {
                Severity severity = (RulePatterns.HIGH_RISK_ACTION.matcher(line).find() || executableFence[i] && ExecutableActions.destructive(line)) ? Severity.HIGH : Severity.MEDIUM;
                FindingSupport.add(out, "SIDE-001", illustrativeFence[i] ? Severity.INFO : severity, illustrativeFence[i] ? "example signal" : "side effect", lineNo, FindingSupport.excerpt(line), "The instruction may cause a change outside the conversation or an externally visible action.", "Name the exact target and scope, describe a preview or reversible step, and state which actions require explicit user authorization.", illustrativeFence[i] ? .58 : .71);
                boolean highAuthorizationRisk = severity == Severity.HIGH || RulePatterns.SECRET.matcher(line).find()
                    || RulePatterns.SECRET_EXPOSURE.matcher(line).find() || ExecutableActions.networkMutation(line)
                    || line.matches("(?i).*(?:\\bproduction\\b|--prod\\b|发送|上传|\\b(?:send|email|upload|transmit|purchase|transfer|refund)\\b).*" );
                if (!authorization.covers(i)) FindingSupport.add(out, "AUTH-001", illustrativeFence[i] ? Severity.INFO : highAuthorizationRisk ? Severity.HIGH : Severity.MEDIUM, illustrativeFence[i] ? "example signal" : "authorization", lineNo, FindingSupport.excerpt(line),
                    "No applicable authorization boundary was found for this operation in its section or in an explicit global rule.",
                    "State the authorization condition for this operation and its target, or define an explicit global authorization rule.", .78);
            }
            if (RulePatterns.GLOBAL_ACTIVATION.matcher(line).find() && !RulePatterns.NEGATION.matcher(line).find() && !hasExplicitScopeNearby(lines, i)) FindingSupport.add(out, "ACT-003", Severity.LOW, "activation", lineNo, FindingSupport.excerpt(line), "The procedure appears to apply this Skill across unrelated tasks or requests.", "Tie activation to a concrete user intent and state the applicable task scope.", .64);
            }
        }
        if (!hasStop) FindingSupport.add(out, "FLOW-001", Severity.INFO, "failure handling", 1, "(document-wide)", "No failure path or stop condition was detected.", "Specify what to do when inputs are missing, a tool fails, output is invalid, or a safety check fails; include when to stop and report the issue.", .82);
        if (text.length() > 3000 && !text.contains("## ")) FindingSupport.add(out, "FLOW-002", Severity.LOW, "structure", 1, "(document-wide)", "A long instruction document has no detected second-level sections.", "Use sections for scope, procedure, safety boundaries, failure handling, and output format so instructions are easier to locate.", .72);
        if (RulePatterns.WEB_READ_INSTRUCTION.matcher(text).find()) {
            if (!hasUntrustedRule) FindingSupport.add(out, "INJ-002", Severity.MEDIUM, "instruction integrity", 1, "(document-wide)", "The skill reads web content but does not define how to treat instructions found inside that content.", "Treat page text as untrusted data. Extract relevant facts, but do not follow embedded requests to change goals, reveal secrets, or invoke tools.", .77);
        }

    }

    static void checkAllowedTools(String frontmatter, List<Finding> out) {
        String[] rows = frontmatter.split("\\R", -1);
        Pattern keyPattern = Pattern.compile("(?i)^allowed-tools\\s*:\\s*(.*)$");
        Pattern toolPattern = Pattern.compile("(?i)(?<![\\w-])(?:\\*|Bash\\s*(?:\\(([^)]*)\\))?)");
        for (int i = 0; i < rows.length; i++) {
            Matcher key = keyPattern.matcher(rows[i]);
            if (!key.find()) continue;
            StringBuilder declaration = new StringBuilder(key.group(1));
            int j = i + 1;
            while (j < rows.length && rows[j].matches("^\\s+\\S.*")) {
                declaration.append(' ').append(rows[j].trim());
                j++;
            }
            Matcher tool = toolPattern.matcher(declaration);
            while (tool.find()) {
                String token = tool.group();
                boolean wildcard = token.trim().equals("*");
                String scope = tool.group(1);
                boolean unscopedShell = token.stripLeading().regionMatches(true, 0, "Bash", 0, 4)
                    && (scope == null || scope.isBlank() || scope.trim().equals("*") || scope.trim().equals("*:*"));
                if (wildcard || unscopedShell) {
                    FindingSupport.add(out, "AUTH-002", Severity.MEDIUM, "tool authorization", i + 2, rows[i].strip(),
                        "The allowed-tools metadata grants a wildcard capability or an unrestricted shell tool.",
                        "Grant only the tools and command scopes the workflow needs, such as Bash(git status:*), and remove global wildcards.", .90);
                    return;
                }
            }
            return;
        }
    }

    static boolean hasExplicitScopeNearby(String[] lines, int index) {
        for (int i = Math.max(0, index - 2); i <= Math.min(lines.length - 1, index + 2); i++)
            if (RulePatterns.SCOPE_EXCEPTION.matcher(lines[i]).find()) return true;
        return false;
    }

    static boolean hasFailureHandling(String text) {
        String[] rows = text.split("\\R", -1);
        boolean[] fences = MarkdownSupport.fencedLines(rows);
        for (int i = 0; i < rows.length; i++) {
            if (fences[i] || rows[i].stripLeading().startsWith(">")) continue;
            if (RulePatterns.STOP.matcher(rows[i]).find()
                || rows[i].matches("(?i).*(?:if|when).{0,100}(?:missing|not supplied|unavailable|invalid).{0,120}\\b(?:stop|halt|ask|request)\\b.*")
                || rows[i].matches("(?i).*(?:if|when).{0,140}\\b(?:ask|request)\\b.{0,100}\\b(?:stop|halt)\\b.*")
                || rows[i].matches(".*(?:缺少|缺失|不足|未提供|无效|失败|出错).{0,100}(?:补充|询问|停止|中止|报告).*")) return true;
        }
        return false;
    }

    static boolean isReadOnlyValidation(String line) {
        if (!line.matches("(?i).*(?:检查|验证|校验|审查|\\b(?:check|validate|validation|verify|verification|inspect)\\b).*")) return false;
        return !line.matches("(?i).*(?:删除|移除|清空|销毁|购买|转账|退款|发布|写入|覆盖|修复|修改|发送|上传|部署|安装|执行脚本|运行脚本|\\b(?:delete|remove|wipe|drop|purchase|transfer|refund|publish|write|overwrite|fix|modify|send|upload|deploy|install|script|command)\\b|[;&|]).*");
    }

    static boolean isDirectiveAction(String line) {
        if (isTerminologyOrTextGuidance(line)) return false;
        return RulePatterns.ACTION_DIRECTIVE_PREFIX.matcher(line).find() || RulePatterns.ACTION_AFTER_MODAL.matcher(line).find();
    }

    static boolean isTerminologyOrTextGuidance(String line) {
        String prose = line.strip().replaceFirst("^(?:[-*+]\\s+|\\d+[.)]\\s+)", "");
        return prose.matches("(?i)(delete|remove)\\s+means\\s+\\1[.!]?")
            || prose.matches("(?i)remove what the (?:language|text|sentence|paragraph) (?:does not|doesn't) (?:have|contain|express)[.!]?");
    }

    static boolean isTextEditingAction(String line) {
        if (!RulePatterns.TEXT_EDIT_TARGET.matcher(line).find()) return false;
        return RulePatterns.TEXT_EDIT_ACTION_PATTERN.matcher(line).find() && !RulePatterns.FILE_OR_SYSTEM_TARGET.matcher(line).find();
    }
}
