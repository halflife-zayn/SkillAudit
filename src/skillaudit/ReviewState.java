package skillaudit;

/** 人工复核结论及其对应的文档和规则版本。 */
public record ReviewState(String verdict, String reason, String followUp, String documentHash, String ruleVersion) {
    public ReviewState(String verdict, String reason, String followUp) { this(verdict, reason, followUp, "", ""); }
}
