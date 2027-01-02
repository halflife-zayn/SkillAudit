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
        List<Path> inputs = new ArrayList<>();
        for (SkillFile result : results) {
            inputs.add(result.path());
            inputs.addAll(result.scanInputs());
            String incompleteRoot = result.relatedFiles().get("!input-root");
            if (incompleteRoot != null && Files.exists(output) && output.toRealPath().startsWith(Path.of(incompleteRoot).toRealPath()))
                throw new IllegalArgumentException("Cannot safely overwrite a file under an incompletely discovered scan root: " + output);
            Path base = result.path().toAbsolutePath().normalize().getParent();
            for (String path : result.relatedFiles().keySet()) if (!path.startsWith("!")) inputs.add(base.resolve(path).normalize());
            if (result.relatedFiles().containsKey("!coverage") && Files.exists(output)) {
                Path project = SkillPaths.findProjectRoot(base).toRealPath();
                Path target = output.toRealPath();
                if (target.startsWith(project)) throw new IllegalArgumentException("Cannot safely overwrite a file in a project with incomplete input coverage: " + output);
            }
        }
        AuditFiles.ensureOutputDoesNotOverwriteSkill(output, inputs);
        String content = render(format, results);
        if (format.equals("csv") && content.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > AuditConfig.MAX_REVIEW_BYTES)
            throw new IOException("CSV exceeds the review import limit; export a smaller selection so the saved review can be restored.");
        AuditFiles.writeReport(output, content);
    }
}
