package skillaudit;

import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** 读写复核 CSV，并检查历史结论的适用条件。 */
final class ReviewRepository {
    static ReviewState reviewFor(SkillFile result, Finding finding) {
        String key = reviewKey(result.path(), finding.id(), finding.evidence());
        return resolveReview(result.reviews().get(key), result.documentHash(), result.relatedFiles());
    }

    static ReviewState resolveReview(ReviewState review, String hash, Map<String,String> current) {
        ReviewState resolved = resolveReview(review, hash);
        if (review == null || review.verdict().isBlank()) return resolved;
        if (current.equals(review.relatedFiles()) && (!current.containsKey("!coverage") || review.verdict().equals("needs_context"))) return resolved;
        Set<String> changed = new TreeSet<>();
        changed.addAll(current.keySet()); changed.addAll(review.relatedFiles().keySet());
        changed.removeIf(path -> Objects.equals(current.get(path), review.relatedFiles().get(path)) || path.startsWith("!"));
        String details = String.join("、", changed.stream().limit(12).toList());
        String note = "关联文件变化或摘要信息不完整，历史结论待确认。" + (details.isBlank() ? "请重扫关联文件。" : "涉及文件 " + details + (changed.size() > 12 ? " 等" : "") + "。");
        return new ReviewState("needs_context", note + resolved.reason(), resolved.followUp(), hash, AuditConfig.RULE_VERSION, current);
    }

    static ReviewState resolveReview(ReviewState review, String hash) {
        if (review == null) return new ReviewState("", "", "");
        if (review.verdict().isBlank() || (hash.equals(review.documentHash()) && AuditConfig.RULE_VERSION.equals(review.ruleVersion()))) return review;
        String note = "历史结论待重新确认（文档已变化、规则版本不同或旧记录缺少校验信息）。原结论 " + review.verdict() + "。";
        return new ReviewState("needs_context", note + review.reason(), review.followUp(), hash, AuditConfig.RULE_VERSION);
    }

    static String reviewKey(Path file, String findingId, String evidence) {
        String raw = file.toAbsolutePath().normalize() + "\u0000" + findingId + "\u0000" + evidence;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 12);
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException("SHA-256 unavailable", impossible); }
    }

    Map<String, ReviewState> loadReviews(Path path) throws IOException {
        if (!Files.isRegularFile(path)) throw new IllegalArgumentException("Review CSV not found: " + path);
        List<List<String>> rows = TextFormats.parseCsv(AuditFiles.readBounded(path, AuditConfig.MAX_REVIEW_BYTES));
        if (rows.isEmpty()) throw new IllegalArgumentException("Review CSV is empty: " + path);
        Map<String, Integer> columns = TextFormats.csvColumns(rows.get(0));
        for (String required : List.of("file", "finding_id", "evidence", "review_verdict"))
            if (!columns.containsKey(required)) throw new IllegalArgumentException("Review CSV is missing column: " + required);
        Map<String, ReviewState> result = new HashMap<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            String file = TextFormats.csvCell(row, columns, "file");
            String id = TextFormats.csvCell(row, columns, "finding_id");
            String evidence = TextFormats.csvCell(row, columns, "evidence");
            if (file.isBlank() || id.isBlank()) continue;
            String key = TextFormats.csvCell(row, columns, "review_key");
            if (key.isBlank()) key = reviewKey(Path.of(file), id, evidence);
            String verdict = TextFormats.csvCell(row, columns, "review_verdict").trim().toLowerCase(Locale.ROOT).replace('-', '_');
            if (!verdict.isEmpty() && !Set.of("valid", "false_positive", "needs_context").contains(verdict))
                throw new IllegalArgumentException("Invalid review_verdict on CSV row " + (i + 1) + ": " + verdict);
            String reason = restoreOriginal(row, columns, "review_reason", "reason_original_base64");
            String followUp = restoreOriginal(row, columns, "follow_up", "follow_up_original_base64");
            if (result.containsKey(key)) throw new IllegalArgumentException("Duplicate review key on CSV row " + (i + 1));
            result.put(key, new ReviewState(verdict, reason, followUp,
                TextFormats.csvCell(row, columns, "document_hash"), TextFormats.csvCell(row, columns, "rule_version"), RelatedFiles.decode(TextFormats.csvCell(row, columns, "related_files"))));
        }
        return result;
    }

    private static String restoreOriginal(List<String> row, Map<String,Integer> columns, String field, String originalField) {
        String visible = TextFormats.csvCell(row, columns, field);
        String encoded = TextFormats.csvCell(row, columns, originalField);
        if (encoded.isEmpty()) return visible;
        try {
            String original = new String(Base64.getDecoder().decode(encoded), java.nio.charset.StandardCharsets.UTF_8);
            String guarded = original.matches("(?s)^(?:[\\s]*[=+@-]|[\\t\\r\\n]).*") ? "'" + original : original;
            return visible.equals(guarded) ? original : visible;
        } catch (IllegalArgumentException invalid) { return visible; }
    }

    static String reviewStatistics(Path path) throws IOException {
        List<List<String>> rows = TextFormats.parseCsv(AuditFiles.readBounded(path, AuditConfig.MAX_REVIEW_BYTES));
        if (rows.isEmpty()) throw new IllegalArgumentException("Review CSV is empty: " + path);
        Map<String, Integer> columns = TextFormats.csvColumns(rows.get(0));
        for (String required : List.of("finding_id", "review_verdict"))
            if (!columns.containsKey(required)) throw new IllegalArgumentException("Review CSV is missing column: " + required);
        long valid = 0, falsePositive = 0, needsContext = 0, unreviewed = 0, information = 0;
        Map<String, long[]> byRule = new TreeMap<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            String id = TextFormats.csvCell(row, columns, "finding_id");
            if (id.isBlank()) continue;
            String verdict = TextFormats.csvCell(row, columns, "review_verdict").trim().toLowerCase(Locale.ROOT).replace('-', '_');
            if (!Set.of("", "valid", "false_positive", "needs_context").contains(verdict))
                throw new IllegalArgumentException("Invalid review_verdict on CSV row " + (i + 1) + ": " + verdict);
            long[] counts = byRule.computeIfAbsent(id, ignored -> new long[5]);
            if (FindingClassification.isInformation(id) || TextFormats.csvCell(row, columns, "severity").equalsIgnoreCase("INFO")) {
                information++;
                counts[4]++;
                continue;
            }
            switch (verdict) {
                case "valid" -> { valid++; counts[0]++; }
                case "false_positive" -> { falsePositive++; counts[1]++; }
                case "needs_context" -> { needsContext++; counts[2]++; }
                case "" -> { unreviewed++; counts[3]++; }
                default -> throw new IllegalArgumentException("Invalid review_verdict on CSV row " + (i + 1) + ": " + verdict);
            }
        }
        long adjudicated = valid + falsePositive;
        String rate = adjudicated == 0 ? "n/a" : String.format(Locale.ROOT, "%.1f%%", falsePositive * 100.0 / adjudicated);
        long total = valid + falsePositive + needsContext + unreviewed;
        StringBuilder report = new StringBuilder("# Manual review statistics\n\n")
            .append("- Risk findings: ").append(total).append("\n- Information records (excluded from risk statistics): ").append(information)
            .append("\n- Reviewed risk findings: ").append(valid + falsePositive + needsContext)
            .append("\n- Valid findings: ").append(valid).append("\n- False positives: ").append(falsePositive)
            .append("\n- Needs context: ").append(needsContext).append("\n- Unreviewed: ").append(unreviewed)
            .append("\n- False positive rate (among valid/false-positive decisions): ").append(rate).append("\n\n")
            .append("| Rule | Valid | False positive | Needs context | Unreviewed | Information | FP rate |\n| --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (Map.Entry<String, long[]> entry : byRule.entrySet()) {
            long[] c = entry.getValue();
            long decided = c[0] + c[1];
            String perRuleRate = decided == 0 ? "n/a" : String.format(Locale.ROOT, "%.1f%%", c[1] * 100.0 / decided);
            report.append("| ").append(entry.getKey()).append(" | ").append(c[0]).append(" | ").append(c[1]).append(" | ").append(c[2]).append(" | ").append(c[3]).append(" | ").append(c[4]).append(" | ").append(perRuleRate).append(" |\n");
        }
        report.append("\nFP rate excludes information records, `needs_context` and unreviewed rows. IMPL-MATCH, IMPL-DOC, IMPL-NONE and skipped-source records are informational, including in older CSV files. These figures describe this CSV and do not measure recall or overall scanner accuracy.\n");
        return report.toString();
    }
}
