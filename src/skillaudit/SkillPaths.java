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
        catch (IOException ignored) { return false; }
    }

    static Path resolveImplementationReference(Path skillDir, String ref) {
        Path normalizedSkill = skillDir.toAbsolutePath().normalize();
        Path projectRoot = findProjectRoot(normalizedSkill);
        Path cursor = normalizedSkill;
        while (cursor != null && cursor.startsWith(projectRoot)) {
            Path candidate = cursor.resolve(ref).normalize();
            if (candidate.startsWith(projectRoot) && Files.isRegularFile(candidate)) return candidate;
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
            boolean skillRepositoryLayout = Files.isDirectory(cursor.resolve("skills"))
                && (Files.isRegularFile(cursor.resolve("README.md")) || Files.isRegularFile(cursor.resolve("README_EN.md")));
            boolean scriptsRepositoryLayout = Files.isDirectory(cursor.resolve("scripts"))
                && (Files.isRegularFile(cursor.resolve("README.md")) || Files.isRegularFile(cursor.resolve("README_EN.md")));
            if (repositoryMarker || skillRepositoryLayout || scriptsRepositoryLayout) return cursor;
        }
        return skillDir;
    }

    static String extension(Path path) {
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
