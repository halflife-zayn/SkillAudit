package skillaudit;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** 选择输出策略，并在保存前执行源文件保护。 */
final class ReportService {
    private final Map<String, ReportWriter> writers;
    ReportService() {
        this(Map.of("md", new MarkdownReportWriter(), "json", new JsonReportWriter(), "csv", new CsvReportWriter()));
    }
    ReportService(Map<String, ReportWriter> writers) { this.writers = Map.copyOf(writers); }
    String render(String format, List<SkillFile> results) {
        ReportWriter writer = writers.get(format);
        if (writer == null) throw new IllegalArgumentException("Unknown report format: " + format);
        return writer.write(results);
    }
    void save(Path output, String format, List<SkillFile> results) throws IOException {
        AuditFiles.ensureOutputDoesNotOverwriteSkill(output, results.stream().map(SkillFile::path).toList());
        AuditFiles.writeReport(output, render(format, results));
    }
}
