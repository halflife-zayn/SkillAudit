package skillaudit;

import java.util.*;

/** Markdown 报告输出。 */
final class MarkdownReportWriter implements ReportWriter {
    @Override
    public String write(List<SkillFile> results) {
        StringBuilder b = new StringBuilder("# SkillAudit review\n\n");
        b.append("Scan status: ").append(ScanService.incompleteCount(results) == 0 ? "completed" : "partial")
            .append(" · Uninspected files/directories: ").append(ScanService.incompleteCount(results)).append("\n\n");
        int total = 0, information = 0;
        for (SkillFile r : results) {
            b.append("## `").append(TextFormats.md(r.path().toString())).append("`\n\n");
            if (r.findings().isEmpty()) b.append("No heuristic findings. This does not establish that the skill is safe or unambiguous.\n\n");
            for (Finding f : r.findings()) {
                total++;
                if (FindingClassification.recordType(f).equals("information")) information++;
                b.append("### ").append(f.severity()).append(" — ").append(f.id()).append(" (line ").append(f.line()).append(")\n\n")
                    .append("- **Category:** ").append(f.category());
                String coverage = FindingClassification.coverageStatus(f.id());
                if (!coverage.isBlank()) b.append("\n- **Coverage status:** `").append(coverage).append('`');
                b.append("\n- **Evidence:** `").append(TextFormats.md(f.evidence())).append("`\n- **Why it matters:** ").append(f.risk())
                    .append("\n- **Suggested fix:** ").append(f.recommendation()).append("\n- **Heuristic confidence:** ").append(String.format(Locale.ROOT, "%.0f%%", f.confidence() * 100));
                ReviewState review = ReviewRepository.reviewFor(r, f);
                if (!review.verdict().isBlank()) {
                    b.append("\n- **Human review:** `").append(TextFormats.md(review.verdict())).append("`");
                    if (!review.reason().isBlank()) b.append(" — ").append(TextFormats.md(review.reason()));
                    if (!review.followUp().isBlank()) b.append("\n- **Follow-up:** ").append(TextFormats.md(review.followUp()));
                }
                b.append("\n\n");
            }
        }
        long high = results.stream().flatMap(r -> r.findings().stream()).filter(f -> f.severity().ordinal() <= Severity.HIGH.ordinal()).count();
        b.append("---\nFiles: ").append(results.size()).append(" · Risk findings: ").append(total - information)
            .append(" · Information records: ").append(information).append(" · High/Critical: ").append(high)
            .append("\n\nThis is a static heuristic review. Findings need human/contextual review; absence of findings is not a safety guarantee.\n");
        return b.toString();
    }
}
