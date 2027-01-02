package skillaudit;

/** 统一风险和信息记录的分类约定。 */
final class FindingClassification {
    private FindingClassification() {}
    static String coverageStatus(Finding finding) {
        return finding.category().equals("example signal") ? "illustrative_threat_signal" : coverageStatus(finding.id());
    }
    static String coverageStatus(String findingId) {
        if (findingId.equals("REF-CONTEXT") || findingId.equals("IMPL-REF-CONTEXT")) return "contextual_reference_not_required";
        if (findingId.equals("FLOW-001")) return "workflow_completeness_hint";
        if (findingId.equals("REF-ANCHOR-MISSING")) return "local_markdown_anchor_missing";
        if (findingId.equals("REF-PLACEHOLDER")) return "placeholder_reference";
        if (findingId.equals("IMPL-EXTERNAL-DEPENDENCY")) return "external_dependency_not_verified";
        if (findingId.startsWith("SCAN-")) return "scan_incomplete";
        if (findingId.equals("AGENT-MEDIA-REVIEW")) return "media_content_not_inspected";
        if (findingId.equals("AGENT-COVERAGE")) return "static_scope_disclosure";
        if (findingId.startsWith("AGENT-")) return "heuristic_threat_signal";
        if (findingId.startsWith("IMPL-MATCH-")) return "documented_and_lexical_source_signal";
        if (findingId.startsWith("IMPL-DOC-")) return "documented_but_unverified_in_source";
        if (findingId.startsWith("IMPL-CODE-")) return "source_signal_not_documented";
        if (findingId.equals("IMPL-NONE")) return "no_local_source_to_compare";
        if (findingId.equals("IMPL-REF-MISSING")) return "referenced_source_missing";
        if (findingId.equals("IMPL-REF-EXAMPLE")) return "illustrative_reference_not_required";
        if (findingId.equals("IMPL-REF-UNREADABLE")) return "referenced_source_unreadable";
        if (findingId.equals("IMPL-SYMLINK-ESCAPE")) return "source_outside_project_boundary";
        if (findingId.equals("IMPL-ERR")) return "source_scan_failed";
        if (findingId.equals("IMPL-SOURCE-SKIPPED")) return "source_scan_incomplete";
        return "";
    }

    static boolean isInformation(String id) {
        if (id.equals("AGENT-COVERAGE") || id.equals("AGENT-MEDIA-REVIEW") || id.equals("IMPL-REF-EXAMPLE")) return true;
        return id.startsWith("SCAN-") || id.startsWith("IMPL-MATCH-") || id.startsWith("IMPL-DOC-")
            || id.equals("IMPL-NONE") || id.equals("IMPL-SOURCE-SKIPPED");
    }

    static String recordType(Finding finding) {
        return finding.severity() == Severity.INFO || isInformation(finding.id()) ? "information" : "risk";
    }
}
