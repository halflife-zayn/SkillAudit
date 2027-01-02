package skillaudit;
import java.util.*;
/** 人工复核结论、主文档版本及关联文件摘要快照。 */
public record ReviewState(String verdict, String reason, String followUp, String documentHash, String ruleVersion, Map<String,String> relatedFiles) {
    public ReviewState { relatedFiles = Map.copyOf(relatedFiles); }
    public ReviewState(String verdict,String reason,String followUp,String documentHash,String ruleVersion) {this(verdict,reason,followUp,documentHash,ruleVersion,Map.of());}
    public ReviewState(String verdict,String reason,String followUp) {this(verdict,reason,followUp,"","",Map.of());}
}
