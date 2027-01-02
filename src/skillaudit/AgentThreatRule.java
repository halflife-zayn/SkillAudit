package skillaudit;

import java.nio.file.Path;
import java.util.*;

/** Checks agent attack signals in instructions, neighboring code and configuration. */
final class AgentThreatRule implements AuditRule {
    private static final int MAX_LINE = 4096;
    private static final int MAX_HITS_PER_RULE_FILE = 8;

    private record CallSite(String rule, int line, int column) {}
    private static final class EvidenceGroup {
        final int index;
        final int start;
        int end;
        boolean disclosed;
        EvidenceGroup(int index, int start, int end) { this.index = index; this.start = start; this.end = end; }
    }

    @Override public void check(SkillDocument document, List<Finding> out) {
        inspect(new ThreatInputReader.Input("SKILL.md", AgentRiskCatalog.Surface.DOCUMENT, document.text()), out);
        for (ThreatInputReader.Input input : ThreatInputReader.read(document.baseDir(), out)) inspect(input, out);
    }

    private static List<CallSite> callSites(AgentRiskCatalog.Signature signature, String[] code, int start, int end) {
        List<CallSite> calls = new ArrayList<>();
        if (signature.executableAnchor() == null) return calls;
        for (int line = start; line <= end; line++) {
            var matches = signature.executableAnchor().matcher(code[line]);
            while (matches.find()) calls.add(new CallSite(signature.id(), line, matches.start()));
        }
        return calls;
    }

    private static void inspect(ThreatInputReader.Input input, List<Finding> out) {
        if (input.surface() == AgentRiskCatalog.Surface.CONFIG) {
            inspect(new ThreatInputReader.Input(input.file(), AgentRiskCatalog.Surface.DOCUMENT,
                ThreatText.configInstructions(input.text())), out);
        }
        boolean prose = input.surface() == AgentRiskCatalog.Surface.DOCUMENT;
        String ext = SkillPaths.extension(Path.of(input.file()));
        String filtered = prose ? input.text() : ThreatText.commentless(input.text(), ext);
        String executable = prose ? filtered : ImplementationRule.implementationCode(filtered, ext);
        String[] raw = input.text().split("\\R", -1), lines = filtered.split("\\R", -1), code = executable.split("\\R", -1);
        boolean[] fences = prose ? MarkdownSupport.fencedLines(raw) : new boolean[raw.length];
        Map<String, Integer> hits = new HashMap<>();
        Map<CallSite, EvidenceGroup> groups = new HashMap<>();
        List<AgentRiskCatalog.Signature> signatures = AgentRiskCatalog.SIGNATURES.stream()
            .filter(signature -> signature.surface() == input.surface()).toList();
        Map<String, List<AgentRiskCatalog.Signature>> proseMatches = new LinkedHashMap<>();
        boolean oversized = false, capped = false;
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].length() > MAX_LINE) { oversized = true; continue; }
            if (lines[i].isBlank()) continue;
            List<AgentRiskCatalog.Signature> candidates = signatures;
            if (prose) {
                candidates = proseMatches.get(lines[i]);
                if (candidates == null) {
                    List<String> clauses = ThreatText.clauses(lines[i]).stream().filter(clause -> !ThreatText.safeDiscussion(clause))
                        .map(ThreatText::affirmativeActions).toList();
                    candidates = signatures.stream().filter(signature -> clauses.stream().anyMatch(clause -> signature.matches(clause, clause))).toList();
                    if (proseMatches.size() >= 256) proseMatches.remove(proseMatches.keySet().iterator().next());
                    proseMatches.put(lines[i], candidates);
                }
            }
            for (AgentRiskCatalog.Signature signature : candidates) {
                String matched = null;
                int end = i;
                if (prose) {
                    matched = ThreatText.clauses(lines[i]).stream().filter(clause -> !ThreatText.safeDiscussion(clause))
                        .filter(clause -> signature.matches(ThreatText.affirmativeActions(clause), ThreatText.affirmativeActions(clause)))
                        .findFirst().orElse(null);
                } else {
                    // Up to three adjacent lines supply co-occurrence evidence, not data-flow proof.
                    StringBuilder window = new StringBuilder(), executableWindow = new StringBuilder();
                    for (int j = i; j < Math.min(lines.length, i + 3); j++) {
                        if (lines[j].length() > MAX_LINE || lines[j].isBlank()) break;
                        window.append(lines[j]).append(' '); executableWindow.append(code[j]).append(' ');
                        if (signature.matches(window.toString(), executableWindow.toString())) { matched = window.toString(); end = j; break; }
                    }
                }
                if (matched == null) continue;
                List<CallSite> calls = input.surface() == AgentRiskCatalog.Surface.CODE ? callSites(signature, code, i, end) : List.of();
                if (calls.isEmpty()) calls = Collections.singletonList(null);
                for (CallSite call : calls) {
                    EvidenceGroup existing = call == null ? null : groups.get(call);
                    if (existing != null) {
                        existing.end = Math.max(existing.end, end);
                        Finding previous = out.get(existing.index);
                        String location = input.file() + ":" + (existing.start + 1)
                            + (existing.end > existing.start ? "-" + (existing.end + 1) : "")
                            + " [call " + (call.line() + 1) + ":" + (call.column() + 1) + "]";
                        String evidence = String.join(" ", Arrays.copyOfRange(lines, existing.start, existing.end + 1)).strip();
                        String risk = previous.risk() + (existing.disclosed ? "" : "同一调用位置的重叠窗口已合并，保留合并后的行号范围。该范围仍只表示词法邻近。");
                        out.set(existing.index, new Finding(previous.id(), previous.severity(), previous.category(), previous.line(),
                            FindingSupport.excerpt(location + " | " + evidence), risk, previous.recommendation(), previous.confidence()));
                        existing.disclosed = true;
                        continue;
                    }
                    int count = hits.merge(signature.id(), 1, Integer::sum);
                    if (count > MAX_HITS_PER_RULE_FILE) { capped = true; continue; }
                    if (call != null) groups.put(call, new EvidenceGroup(out.size(), i, end));
                    boolean quoted = prose && (fences[i] || lines[i].stripLeading().startsWith(">"));
                    boolean example = prose && SignalContext.inertExample(input.text(), raw, fences, i);
                    String location = input.file() + ":" + (i + 1) + (end > i ? "-" + (end + 1) : "")
                        + (call == null ? "" : " [call " + (call.line() + 1) + ":" + (call.column() + 1) + "]");
                    FindingSupport.add(out, signature.id(), example ? Severity.INFO : signature.severity(), example ? "example signal" : signature.category(), i + 1,
                        location + " | " + matched.strip(),
                        signature.title() + "。" + (example ? "该内容是明确标注的静态演示示例，保留信号供人工核对，不作为已确认的高风险操作。" : quoted ? "围栏或引文中的危险信号可能是示例，缺少明确静态演示说明，需人工确认使用方式。" : "发现静态词法线索，尚未证明恶意意图、实际执行或攻击成功。")
                            + (prose ? "" : "多行证据仅表示邻近出现，不构成污点分析。"),
                        signature.advice(), quoted ? .58 : prose ? .84 : .74);
                }
            }
        }
        if (oversized || capped) FindingSupport.add(out, "SCAN-THREAT-LIMIT", Severity.INFO, "scan completeness", 1,
            input.file() + " | " + (oversized ? "Line exceeds 4096 characters. " : "") + (capped ? "More than 8 hits per rule/file. Only initial evidence retained." : ""),
            "危险检测存在未检查的长行或被截断的发现记录。", "拆分后复扫或人工核对原文件，不能将截断结果视为完整审计。", 1);
    }
}
