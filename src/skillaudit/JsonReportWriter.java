package skillaudit;

import java.util.*;

/** JSON 报告输出。 */
final class JsonReportWriter implements ReportWriter {
    @Override
    public String write(List<SkillFile> results) {
        StringBuilder b = new StringBuilder("{\n  \"tool\": \"SkillAudit\",\n  \"version\": ")
            .append(TextFormats.json(AuditConfig.RULE_VERSION)).append(",\n  \"scan_status\": ")
            .append(TextFormats.json(ScanService.incompleteCount(results) == 0 ? "completed" : "partial"))
            .append(",\n  \"incomplete_count\": ").append(ScanService.incompleteCount(results))
            .append(",\n  \"sample_inventory\": ").append(SampleInventory.json(results))
            .append(",\n  \"results\": [\n");
        for (int i = 0; i < results.size(); i++) {
            SkillFile r = results.get(i);
            b.append("    {\"file\": ").append(TextFormats.json(r.path().toString())).append(", \"findings\": [");
            for (int j = 0; j < r.findings().size(); j++) {
                Finding f = r.findings().get(j);
                if (j > 0) b.append(", ");
                b.append("{\"id\":").append(TextFormats.json(f.id())).append(",\"severity\":").append(TextFormats.json(f.severity().name())).append(",\"category\":").append(TextFormats.json(f.category()))
                    .append(",\"record_type\":").append(TextFormats.json(FindingClassification.recordType(f)))
                    .append(",\"line\":").append(f.line()).append(",\"evidence\": ").append(TextFormats.json(f.evidence())).append(",\"risk\":").append(TextFormats.json(f.risk()))
                    .append(",\"recommendation\":").append(TextFormats.json(f.recommendation())).append(",\"confidence\":").append(String.format(Locale.ROOT, "%.2f", f.confidence()))
                    .append(",\"coverage_status\":");
                String coverage = FindingClassification.coverageStatus(f);
                b.append(coverage.isBlank() ? "null" : TextFormats.json(coverage));
                ReviewState review = ReviewRepository.reviewFor(r, f);
                if (review.verdict().isBlank()) b.append(",\"review\":null");
                else b.append(",\"review\":{\"verdict\":").append(TextFormats.json(review.verdict()))
                    .append(",\"reason\":").append(TextFormats.json(review.reason())).append(",\"follow_up\":").append(TextFormats.json(review.followUp())).append("}");
                b.append("}");
            }
            b.append("],\"related_files\":{");
            boolean firstRelated=true;
            for(var entry:new TreeMap<>(r.relatedFiles()).entrySet()) {
                if(!firstRelated)b.append(',');firstRelated=false;
                b.append(TextFormats.json(entry.getKey())).append(':').append(TextFormats.json(entry.getValue()));
            }
            b.append("}}").append(i + 1 < results.size() ? "," : "").append("\n");
        }
        return b.append("  ]\n}\n").toString();
    }
}
