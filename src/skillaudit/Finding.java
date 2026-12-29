package skillaudit;

/** 单条审查发现及其定位证据。 */
public record Finding(String id, Severity severity, String category, int line, String evidence,
               String risk, String recommendation, double confidence) {}
