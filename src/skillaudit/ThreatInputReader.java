package skillaudit;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/** Local-only bounded input discovery. Never follows links or downloads dependencies. */
final class ThreatInputReader {
    static final int MAX_FILE_BYTES = 256 * 1024;
    static final int MAX_TOTAL_BYTES = 4 * 1024 * 1024;
    static final int MAX_FILES = 128;
    private static final int MAX_ENTRIES = 4096;
    private static final int MAX_DEPTH = 6;
    private static final Set<String> SKIP = Set.of(".git", "node_modules", "vendor", "build", "dist", "target", ".venv", "venv", "__pycache__", "tests", "test", "fixtures", "examples");
    private static final Set<String> DOCUMENTS = Set.of("md", "txt", "rst");
    private static final Set<String> CONFIGS = Set.of("json", "yaml", "yml", "toml", "ini", "cfg", "lock");
    private static final Set<String> MEDIA = Set.of("png", "jpg", "jpeg", "gif", "webp", "svg", "pdf", "mp3", "wav", "m4a", "ogg", "mp4", "webm");
    record Input(String file, AgentRiskCatalog.Surface surface, String text) {}
    private ThreatInputReader() {}

    static List<Input> read(Path directory, List<Finding> findings) {
        List<Input> inputs = new ArrayList<>();
        List<Path> candidates = new ArrayList<>();
        int[] entries = {0}, media = {0};
        Path root = directory.toAbsolutePath().normalize();
        try {
            Path realRoot = root.toRealPath();
            Files.walkFileTree(root, EnumSet.noneOf(FileVisitOption.class), MAX_DEPTH + 1, new SimpleFileVisitor<>() {
                private boolean exhausted() {
                    if (++entries[0] <= MAX_ENTRIES) return false;
                    incomplete(findings, "SCAN-THREAT-LIMIT", ".", "Directory entry budget exceeded (4096 entries).");
                    return true;
                }
                @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                    if (!ScanBudget.visit(dir)) { incomplete(findings, "SCAN-THREAT-LIMIT", relative(root, dir), "Total scan entry budget exhausted."); return FileVisitResult.TERMINATE; }
                    if (exhausted()) return FileVisitResult.TERMINATE;
                    if (!dir.equals(root) && SKIP.contains(dir.getFileName().toString().toLowerCase(Locale.ROOT))) return FileVisitResult.SKIP_SUBTREE;
                    if (!dir.toRealPath().startsWith(realRoot)) {
                        incomplete(findings, "SCAN-THREAT-BOUNDARY", relative(root, dir), "Directory resolves outside the Skill boundary.");
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    if (!dir.equals(root) && (Files.isRegularFile(dir.resolve("SKILL.md")) || Files.isRegularFile(dir.resolve("skill.md")))) return FileVisitResult.SKIP_SUBTREE;
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (!ScanBudget.visit(file)) { incomplete(findings, "SCAN-THREAT-LIMIT", relative(root, file), "Total scan entry budget exhausted."); return FileVisitResult.TERMINATE; }
                    if (exhausted()) return FileVisitResult.TERMINATE;
                    if (Files.isSymbolicLink(file)) {
                        incomplete(findings, "SCAN-THREAT-BOUNDARY", relative(root, file), "Symbolic link was not followed.");
                    } else if (attrs.isDirectory()) {
                        incomplete(findings, "SCAN-THREAT-LIMIT", relative(root, file), "Directory depth limit exceeded (6 levels).");
                    } else if (attrs.isRegularFile() && !file.getFileName().toString().equalsIgnoreCase("SKILL.md")) {
                        String extension = SkillPaths.extension(file);
                        if (MEDIA.contains(extension)) {
                            media[0]++;
                            if (media[0] <= 8) FindingSupport.add(findings, "AGENT-MEDIA-REVIEW", Severity.INFO, "多模态检测边界", 1,
                                relative(root, file), "发现媒体文件，尚未对内容进行 OCR、转写或多模态语义分析。",
                                "在受控环境中检查隐藏文字、语音指令和与文本相冲突的要求，不要将提取文字自动提升为指令。", 1);
                        } else if (surface(file) != null && !file.getFileName().toString().contains(".min.")) candidates.add(file);
                    }
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFileFailed(Path file, IOException error) {
                    if (exhausted()) return FileVisitResult.TERMINATE;
                    incomplete(findings, "SCAN-THREAT-READ", relative(root, file), "Could not inspect local input: " + error.getClass().getSimpleName());
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult postVisitDirectory(Path dir, IOException error) {
                    if (error != null) incomplete(findings, "SCAN-THREAT-READ", relative(root, dir), "Directory enumeration failed.");
                    return FileVisitResult.CONTINUE;
                }
            });
            candidates.sort(Comparator.naturalOrder());
            int attempted = 0, remaining = MAX_TOTAL_BYTES;
            for (Path file : candidates) {
                if (attempted++ >= MAX_FILES || remaining <= 0) {
                    incomplete(findings, "SCAN-THREAT-LIMIT", ".", (attempted > MAX_FILES ? "File count limit reached" : "Total byte budget exhausted") + "; attempted=" + (attempted - 1) + ", read=" + inputs.size() + ", remaining bytes=" + remaining + "; uninspected total unknown.");
                    break;
                }
                String name = relative(root, file);
                try {
                    if (Files.isSymbolicLink(file) || !file.toRealPath().startsWith(realRoot)) {
                        incomplete(findings, "SCAN-THREAT-BOUNDARY", name, "Input no longer resolves inside the Skill directory.");
                        continue;
                    }
                    long size = Files.size(file);
                    if (size > MAX_FILE_BYTES || size > remaining) {
                        incomplete(findings, "SCAN-THREAT-LIMIT", name, (size > MAX_FILE_BYTES ? "Per-file limit exceeded" : "Remaining byte budget exceeded") + "; file bytes=" + size + ", per-file limit=" + MAX_FILE_BYTES + ", remaining bytes=" + remaining + ".");
                        continue;
                    }
                    remaining -= (int) size;
                    String text = AuditFiles.readBounded(file, (int) Math.min(size, MAX_FILE_BYTES));
                    if (text.indexOf('\0') >= 0) throw new IOException("NUL in text input");
                    inputs.add(new Input(name, surface(file), text));
                    FindingSupport.checkHiddenUnicode(text, name, findings);
                } catch (IOException | SecurityException error) {
                    incomplete(findings, "SCAN-THREAT-READ", name, "Text input cannot be read as strict UTF-8: " + error.getClass().getSimpleName());
                }
            }
        } catch (IOException | SecurityException error) {
            incomplete(findings, "SCAN-THREAT-READ", ".", "Could not enumerate Skill-local threat inputs: " + error.getClass().getSimpleName());
        }
        FindingSupport.add(findings, "AGENT-COVERAGE", Severity.INFO, "智能体危险检测范围", 1,
            "SKILL.md + " + inputs.size() + " local text inputs, " + media[0] + " media files observed",
            "仅进行静态词法检测，不执行脚本、不联网、不审计已安装依赖内部代码，不验证运行时权限或攻击是否成功。",
            "检查 SCAN-* 记录。排除依赖、构建、测试、示例目录及嵌套 Skill。图片、音频、PDF 内容另行复核。", 1);
        return List.copyOf(inputs);
    }

    private static AgentRiskCatalog.Surface surface(Path file) {
        String ext = SkillPaths.extension(file);
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.equals("requirements.txt") || name.equals("dockerfile") || name.equals(".npmrc")) return AgentRiskCatalog.Surface.CONFIG;
        if (DOCUMENTS.contains(ext)) return AgentRiskCatalog.Surface.DOCUMENT;
        if (CONFIGS.contains(ext)) return AgentRiskCatalog.Surface.CONFIG;
        if (RulePatterns.SOURCE_EXTENSIONS.contains(ext) || Set.of("cmd", "bat").contains(ext)) return AgentRiskCatalog.Surface.CODE;
        return null;
    }
    private static String relative(Path root, Path file) { return root.relativize(file).toString().replace('\\', '/'); }
    private static void incomplete(List<Finding> out, String id, String file, String reason) {
        FindingSupport.add(out, id, Severity.INFO, "scan completeness", 1, file + " | " + reason,
            "智能体危险检测未完整读取该范围，不能对跳过内容作安全判断。", "核对边界、文件编码和读取限制，在独立目录内分批复扫或人工审查。", 1);
    }
}
