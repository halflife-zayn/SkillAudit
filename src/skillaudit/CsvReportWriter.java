package skillaudit;

import java.util.*;

/** CSV 报告输出。 */
final class CsvReportWriter implements ReportWriter {
    @Override
    public String write(List<SkillFile> results) {
        StringBuilder b = new StringBuilder("\uFEFFreview_key,file,finding_id,severity,category,line,evidence,risk,recommendation,confidence,coverage_status,record_type,document_hash,rule_version,review_verdict,review_reason,follow_up\r\n");
        for (SkillFile result : results) for (Finding finding : result.findings()) {
            String key = ReviewRepository.reviewKey(result.path(), finding.id(), finding.evidence());
            ReviewState review = ReviewRepository.reviewFor(result, finding);
            b.append(TextFormats.csv(key)).append(',').append(TextFormats.csv(result.path().toString())).append(',')
                .append(TextFormats.csv(finding.id())).append(',').append(TextFormats.csv(finding.severity().name())).append(',')
                .append(TextFormats.csv(finding.category())).append(',').append(finding.line()).append(',')
                .append(TextFormats.csv(finding.evidence())).append(',').append(TextFormats.csv(finding.risk())).append(',')
                .append(TextFormats.csv(finding.recommendation())).append(',')
                .append(String.format(Locale.ROOT, "%.2f", finding.confidence())).append(',').append(TextFormats.csv(FindingClassification.coverageStatus(finding.id()))).append(',').append(TextFormats.csv(FindingClassification.recordType(finding))).append(',')
                .append(TextFormats.csv(result.documentHash())).append(',').append(TextFormats.csv(AuditConfig.RULE_VERSION)).append(',')
                .append(TextFormats.csv(review.verdict())).append(',').append(TextFormats.csv(review.reason())).append(',').append(TextFormats.csv(review.followUp())).append("\r\n");
        }
        return b.toString();
    }
}
