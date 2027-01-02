package skillaudit;

/** 规则版本和默认读取预算。 */
final class AuditConfig {
    private AuditConfig() {}
    static final String RULE_VERSION = "1.0";

    static final int MAX_SKILL_BYTES = 2 * 1024 * 1024;

    static final int MAX_REVIEW_BYTES = 16 * 1024 * 1024;

    static final long MAX_BATCH_BYTES = 32L * 1024 * 1024;
}
