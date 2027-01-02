package skillaudit;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** 实现文件的引用解析与项目边界判断。 */
final class SkillPaths {
    private SkillPaths() {}
    static void checkSkillSymlink(Path skillDir, Path link, List<Finding> out) {
        try {
            Path target = link.toRealPath();
            if (isOutsideProjectRoot(skillDir, link)) FindingSupport.add(out, "IMPL-SYMLINK-ESCAPE", Severity.HIGH, "implementation boundary", 1,
                skillDir.relativize(link) + " -> " + target,
                "A symbolic link resolves outside the detected project root and can expose files the Skill package does not contain.",
                "Replace the link with a reviewed file inside the project, or document and review the external dependency explicitly.", .88);
        } catch (IOException ignored) { /* dangling or unreadable links are not followed or used as source evidence */ }
    }

    static boolean isOutsideProjectRoot(Path skillDir, Path path) {
        try { return !path.toRealPath().startsWith(findProjectRoot(skillDir).toRealPath()); }
        catch (IOException | SecurityException ignored) { return true; }
    }

    static Path resolveImplementationReference(Path skillDir, String ref) {
        return resolveReference(skillDir, ref, false);
    }

    /** A declaration changes a symbolic root, never the detected package boundary. */
    static Path resolveReference(Path skillDir, String ref, boolean directoryAllowed, String document) {
        if (!ref.startsWith("<SKILL_ROOT>/")) return resolveReference(skillDir, ref, directoryAllowed);
        String declaration = declaredRoot(document);
        if (declaration == null) return resolveReference(skillDir, ref, directoryAllowed);
        if (declaration.equals("repository"))
            return resolveReference(skillDir, "<PROJECT_ROOT>/" + ref.substring("<SKILL_ROOT>/".length()), directoryAllowed);
        Path scope = skillDir.toAbsolutePath().normalize();
        Path candidate = scope.resolve(ref.substring("<SKILL_ROOT>/".length())).normalize();
        return candidate.startsWith(scope) && (Files.isRegularFile(candidate) || directoryAllowed && Files.isDirectory(candidate)) ? candidate : null;
    }

    private static String declaredRoot(String document) {
        int close = MarkdownSupport.closingFrontmatterOffset(document);
        if (close < 0 || !MarkdownSupport.firstLine(document).strip().equals("---")) return null;
        String metadata = document.substring(MarkdownSupport.firstLineEnd(document), close);
        String declared = null;
        for (String line : metadata.split("\\R", -1)) {
            if (!line.startsWith("skill-root:")) continue;
            if (declared != null) return "current";
            declared = MarkdownSupport.yamlScalar(line.substring("skill-root:".length()).strip());
        }
        return declared == null || declared.equals("repository") ? declared : "current";
    }

    static Path resolveReference(Path skillDir, String ref, boolean directoryAllowed) {
        Path normalizedSkill = skillDir.toAbsolutePath().normalize();
        Path projectRoot = findProjectRoot(normalizedSkill);
        if (ref.startsWith("SKILL_DIR/")) ref = ref.substring("SKILL_DIR/".length());
        String qualified = "skills/" + normalizedSkill.getFileName() + "/";
        if (ref.startsWith(qualified)) ref = ref.substring(qualified.length());
        if (ref.startsWith("<SKILL_ROOT>/") || ref.startsWith("<PROJECT_ROOT>/")) {
            Path scope = projectRoot;
            if (ref.startsWith("<SKILL_ROOT>/")) {
                for (Path parent = normalizedSkill; parent != null && parent.startsWith(projectRoot); parent = parent.getParent()) {
                    if (Files.isRegularFile(parent.resolve("SKILL.md"))) scope = parent;
                    if (parent.equals(projectRoot)) break;
                }
            }
            String relative = ref.substring(ref.indexOf('>') + 2);
            Path candidate = scope.resolve(relative).normalize();
            return candidate.startsWith(scope) && (Files.isRegularFile(candidate) || directoryAllowed && Files.isDirectory(candidate)) ? candidate : null;
        }
        Path cursor = normalizedSkill;
        while (cursor != null && cursor.startsWith(projectRoot)) {
            Path candidate = cursor.resolve(ref).normalize();
            if (candidate.startsWith(projectRoot) && (Files.isRegularFile(candidate) || directoryAllowed && Files.isDirectory(candidate))) return candidate;
            if (cursor.equals(projectRoot)) break;
            cursor = cursor.getParent();
        }
        return null;
    }

    static Path findProjectRoot(Path skillDir) {
        Path cursor = skillDir;
        for (int depth = 0; cursor != null && depth <= 12; depth++, cursor = cursor.getParent()) {
            boolean repositoryMarker = Files.exists(cursor.resolve(".git"))
                || Files.isRegularFile(cursor.resolve("package.json"))
                || Files.isRegularFile(cursor.resolve("pyproject.toml"))
                || Files.isRegularFile(cursor.resolve("pom.xml"))
                || Files.isRegularFile(cursor.resolve("Cargo.toml"))
                || Files.isRegularFile(cursor.resolve("go.mod"));
            boolean agentPackage = Files.isDirectory(cursor.resolve("skills"))
                && (Files.isRegularFile(cursor.resolve("agent.cordis.yml"))
                    || Files.isRegularFile(cursor.resolve(".claude-plugin/plugin.json")));
            boolean skillRepositoryLayout = Files.isDirectory(cursor.resolve("skills"))
                && (Files.isRegularFile(cursor.resolve("README.md")) || Files.isRegularFile(cursor.resolve("README_EN.md")));
            boolean scriptsRepositoryLayout = Files.isDirectory(cursor.resolve("scripts"))
                && (Files.isRegularFile(cursor.resolve("README.md")) || Files.isRegularFile(cursor.resolve("README_EN.md")));
            if (repositoryMarker || agentPackage || skillRepositoryLayout || scriptsRepositoryLayout) return cursor;
        }
        return skillDir;
    }

    static String extension(Path path) {
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
