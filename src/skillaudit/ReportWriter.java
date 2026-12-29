package skillaudit;

import java.util.*;

/** 报告输出策略，所有格式接收相同的数据模型。 */
interface ReportWriter {
    String write(List<SkillFile> results);
}
