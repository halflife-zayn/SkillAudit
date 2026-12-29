package skillaudit;

import java.util.*;

/** 审查规则契约，只分析输入并追加证据，不执行 Skill。 */
interface AuditRule {
    void check(SkillDocument document, List<Finding> findings);
}
