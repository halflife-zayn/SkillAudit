package skillaudit;

import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;

/** 核对文档中本地引用的路径。 */
final class ReferenceRule implements AuditRule {
    @Override
    public void check(SkillDocument document, List<Finding> out) {
        String text = document.text();
        Path baseDir = document.baseDir();
        for (PathReferences.Reference reference : MarkdownReferences.read(text)) {
            PathReferences.LinkTarget target = PathReferences.linkTarget(reference.path());
            String ref = target.path();
            if (ref.matches("(?i)^[a-z][a-z0-9+.-]*:.*") && !ref.matches("(?i)^https?:.*") && !ref.matches("(?i)^mailto:.*")) {
                FindingSupport.add(out, "REF-UNVERIFIED", Severity.INFO, "reference", FindingSupport.lineOf(text, reference.offset()), ref,
                    "不支持的 URI 或路径，未进行本地文件检查。", "确认引用类型与目标后人工核对。", .95);
                continue;
            }
            try { Path.of(ref); } catch (InvalidPathException error) {
                FindingSupport.add(out, "REF-UNVERIFIED", Severity.INFO, "reference", FindingSupport.lineOf(text, reference.offset()), ref,
                    "引用包含当前平台不支持的路径字符。", "修正路径后重扫。", .95);
                continue;
            }
            if (ref.startsWith("$")) {
                if (!ref.matches("(?i).*\\.(?:" + RulePatterns.SOURCE_EXTENSION_PATTERN + ")$"))
                    FindingSupport.add(out, "REF-UNVERIFIED", Severity.INFO, "reference", FindingSupport.lineOf(text, reference.offset()), ref,
                        "环境变量引用未验证。", "确认变量值并在授权范围内检查引用目标。", .95);
                continue;
            }
            if (ReferenceContext.illustrative(text, reference.offset())) continue;
            if (ref.matches("\\S+\\s+[A-Z][A-Z0-9_]*(?:\\s+[A-Z][A-Z0-9_]*)*") && SkillPaths.resolveReference(baseDir, ref, true, text) == null) {
                int start = text.lastIndexOf('\n', Math.max(0, reference.offset() - 1)) + 1;
                String prefix = text.substring(start, reference.offset());
                String commandPath = ref.split("\\s+", 2)[0];
                if (text.charAt(reference.offset()) == '`' && prefix.matches("(?i).*\\b(?:run|execute|invoke)\\b.*")) ref = commandPath;
            }
            String kind = ReferenceContext.nonRequiredKind(text, reference);
            if (!kind.isEmpty()) {
                FindingSupport.add(out, "REF-CONTEXT", Severity.INFO, "reference context", FindingSupport.lineOf(text, reference.offset()), ref,
                    "该行将引用标为 " + kind + "，未按必须随包存在的本地文件检查。",
                    "核对实际流程。文档声明不能证明文件已生成、工具已安装或运行已授权。", .72);
                continue;
            }
            if (PathReferences.placeholder(ref)) {
                FindingSupport.add(out, "REF-PLACEHOLDER", Severity.INFO, "reference example", FindingSupport.lineOf(text, reference.offset()), ref,
                    "引用使用了占位路径，未按当前包的必需文件检查。", "实际运行前替换为真实路径并检查文件是否存在。", .85);
                continue;
            }
            if (PathReferences.expression(ref)) continue;
            if (PathReferences.externalDependency(text, ref)) continue;
            if (ref.matches("(?i)^(https?|mailto):.*")) continue;
            if (ref.matches(".*[*?{}\\[\\]].*")) {
                String prefix = ref.split("[*?{\\[]", 2)[0];
                Path parent = prefix.isBlank() ? baseDir : baseDir.resolve(prefix).normalize();
                if (!parent.startsWith(baseDir.normalize())) {
                    FindingSupport.add(out, "REF-002", Severity.HIGH, "reference", FindingSupport.lineOf(text, reference.offset()), ref, "The referenced glob path escapes the Skill directory.", "Keep referenced files inside the Skill directory.", .97);
                } else if (!Files.exists(parent)) {
                    FindingSupport.add(out, "REF-001", Severity.MEDIUM, "reference", FindingSupport.lineOf(text, reference.offset()), ref, "No local files match the referenced pattern's base path.", "Add the referenced files or correct the pattern.", .90);
                }
                continue;
            }
            Path resolved = ref.isBlank() && !target.fragment().isBlank()
                ? baseDir.resolve("SKILL.md") : SkillPaths.resolveReference(baseDir, ref, true, text);
            if (resolved != null) {
                if (SkillPaths.isOutsideProjectRoot(baseDir, resolved)) FindingSupport.add(out, "REF-002", Severity.HIGH, "reference", FindingSupport.lineOf(text, reference.offset()), ref,
                    "引用通过符号链接越出了项目边界。", "检查实际目标与发布包边界。", .95);
                else if (!target.fragment().isBlank() && resolved.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".md")) {
                    try {
                        String contents = AuditFiles.readBounded(resolved, 1_000_000);
                        if (!MarkdownSupport.hasAnchor(contents, target.fragment())) FindingSupport.add(out, "REF-ANCHOR-MISSING", Severity.LOW, "markdown anchor", FindingSupport.lineOf(text, reference.offset()), ref + "#" + target.fragment(),
                            "本地 Markdown 文件存在，但未找到对应标题锚点或显式 HTML 锚点。", "核对锚点拼写。标题自动生成锚点时，标点和空格会被规范化。", .86);
                    } catch (java.io.IOException ignored) { /* The file reference remains valid even when anchor contents cannot be inspected. */ }
                }
                continue;
            }
            if (ref.startsWith("<SKILL_ROOT>/") || ref.startsWith("<PROJECT_ROOT>/")) {
                FindingSupport.add(out, "REF-001", Severity.MEDIUM, "reference", FindingSupport.lineOf(text, reference.offset()), ref,
                    "声明的根目录相对引用未找到。", "确认根目录定义与发布包所含文件。", .90);
                continue;
            }
            resolved = baseDir.resolve(ref).normalize();
            Path projectRoot = SkillPaths.findProjectRoot(baseDir).toAbsolutePath().normalize();
            if (!resolved.startsWith(projectRoot)) FindingSupport.add(out, "REF-002", Severity.HIGH, "reference", FindingSupport.lineOf(text, reference.offset()), ref, "The relative reference escapes the detected repository/package root.", "Keep the target inside the Skill package or document an explicit external dependency boundary.", .91);
            else if (!Files.exists(resolved)) FindingSupport.add(out, "REF-001", Severity.MEDIUM, "reference", FindingSupport.lineOf(text, reference.offset()), ref, "A referenced local file was not found in the Skill or detected repository.", "Add the referenced file or correct the relative path.", .95);
        }
    }
}
