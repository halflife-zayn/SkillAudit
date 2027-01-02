package skillaudit;

import java.util.*;

/** 风险优先显示，信息记录默认折叠。JSON 和 CSV 仍保留全部记录。 */
final class MarkdownReportWriter implements ReportWriter {
    @Override
    public String write(List<SkillFile> results) {
        long incomplete = ScanService.incompleteCount(results);
        StringBuilder b = new StringBuilder("# SkillAudit 审查报告\n\n");
        b.append("扫描状态为 ").append(incomplete == 0 ? "completed" : "partial")
            .append("，受不完整检查影响的 Skill 或发现记录共 ").append(incomplete).append(" 个，跳过文件总数可能未知。\n\n");
        for (SkillFile result : results) for (Finding finding : result.findings())
            if (finding.id().startsWith("SCAN-") || Set.of("IMPL-ERR", "IMPL-REF-UNREADABLE", "IMPL-SOURCE-SKIPPED").contains(finding.id()))
                b.append("- ").append(TextFormats.md(result.path().toString())).append(" · ").append(TextFormats.md(finding.id())).append(" · ").append(TextFormats.md(finding.evidence())).append('\n');
        if (incomplete > 0) b.append('\n');
        long riskCount = 0, infoCount = 0, highCount = 0;
        for (SkillFile result : results) {
            b.append("## `").append(TextFormats.md(result.path().toString())).append("`\n\n");
            List<Finding> risks = result.findings().stream().filter(f -> FindingClassification.recordType(f).equals("risk")).toList();
            List<Finding> information = result.findings().stream().filter(f -> FindingClassification.recordType(f).equals("information")).toList();
            riskCount += risks.size(); infoCount += information.size();
            highCount += risks.stream().filter(f -> f.severity().ordinal() <= Severity.HIGH.ordinal()).count();
            if (risks.isEmpty()) b.append("未发现启发式风险记录。这不能证明 Skill 安全。\n\n");
            for (Finding f : risks) appendFinding(b, result, f);
            if (!information.isEmpty()) {
                b.append("<details>\n<summary>信息提示（").append(information.size()).append(" 条，点击展开）</summary>\n\n");
                for (Finding f : information) appendFinding(b, result, f);
                b.append("</details>\n\n");
            }
        }
        b.append("---\n共扫描 ").append(results.size()).append(" 份文档，风险记录 ").append(riskCount)
            .append(" 条，信息记录 ").append(infoCount).append(" 条，HIGH/CRITICAL ").append(highCount)
            .append(" 条。\n\n静态启发式检查需要结合上下文人工复核。没有告警不能证明安全。\n");
        return b.toString();
    }

    private static void appendFinding(StringBuilder b, SkillFile file, Finding f) {
        b.append("### ").append(f.severity()).append(" — ").append(f.id()).append("（第 ").append(f.line()).append(" 行）\n\n")
            .append("- 分类为 ").append(TextFormats.md(f.category()));
        String coverage = FindingClassification.coverageStatus(f);
        if (!coverage.isBlank()) b.append("\n- 覆盖状态为 `").append(coverage).append('`');
        b.append("\n- 证据为 `").append(TextFormats.md(f.evidence())).append("`\n- 判断依据为 ").append(TextFormats.md(f.risk()))
            .append("\n- 建议处理方式为 ").append(TextFormats.md(f.recommendation())).append("\n- 启发式置信度为 ")
            .append(String.format(Locale.ROOT, "%.0f%%", f.confidence() * 100));
        ReviewState review = ReviewRepository.reviewFor(file, f);
        if (!review.verdict().isBlank()) {
            b.append("\n- 人工复核结论为 `").append(TextFormats.md(review.verdict())).append("`");
            if (!review.reason().isBlank()) b.append("，依据为 ").append(TextFormats.md(review.reason()));
            if (!review.followUp().isBlank()) b.append("\n- 后续处理为 ").append(TextFormats.md(review.followUp()));
        }
        b.append("\n\n");
    }
}
