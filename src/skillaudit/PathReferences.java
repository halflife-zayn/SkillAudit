package skillaudit;

import java.util.*;
import java.util.regex.*;
import java.nio.file.*;
import java.io.IOException;

/** Shared extraction preserves full paths and source offsets for both reference rules. */
final class PathReferences {
    private PathReferences() {}
    record Reference(String path, int offset) {}
    record LinkTarget(String path, String fragment) {}
    record VariableResolution(String status, Path path) {}
    static String variableStatus(String ref, String document, Path skillDir, Map<String, String> environment) {
        return resolveVariable(ref, document, skillDir, environment).status();
    }
    static VariableResolution resolveVariable(String ref, String document, Path skillDir, Map<String, String> environment) {
        Matcher variable = Pattern.compile("^\\$(?:([A-Za-z_][A-Za-z0-9_]*)|\\{([A-Za-z_][A-Za-z0-9_]*)\\})/(.+)$").matcher(ref);
        if (!variable.matches()) return new VariableResolution("unverified", null);
        String name = variable.group(1) != null ? variable.group(1) : variable.group(2);
        if (!name.equals("CODEX_HOME")) return new VariableResolution("unverified", null);
        try {
            String value = environment.get(name);
            if ((value == null || value.isBlank()) && document.contains("${CODEX_HOME:-$HOME/.codex}")) {
                String home = environment.get("HOME");
                if (home != null && !home.isBlank()) value = Path.of(home).resolve(".codex").toString();
            }
            if (value == null || value.isBlank()) return new VariableResolution("unverified", null);
            Path boundary = SkillPaths.findProjectRoot(skillDir).toRealPath();
            Path candidate = Path.of(value).resolve(variable.group(3)).toAbsolutePath().normalize();
            // Resolve both sides before comparing Windows short-path aliases.
            // Missing targets inherit the real path of their nearest existing ancestor.
            Path ancestor = candidate;
            while (ancestor != null && !Files.exists(ancestor)) ancestor = ancestor.getParent();
            if (ancestor == null) return new VariableResolution("unverified", null);
            Path resolved = ancestor.toRealPath().resolve(ancestor.relativize(candidate)).normalize();
            if (!resolved.startsWith(boundary)) return new VariableResolution("unverified", null);
            if (Files.isRegularFile(resolved) && Files.isReadable(resolved)) return new VariableResolution("exists", resolved);
            if (Files.notExists(resolved)) return new VariableResolution("missing", resolved);
        } catch (IOException | SecurityException | InvalidPathException ignored) { }
        return new VariableResolution("unverified", null);
    }
    static LinkTarget linkTarget(String raw) {
        String ref = destination(raw);
        int hash = ref.indexOf('#');
        String fragment = hash < 0 ? "" : ref.substring(hash + 1).split("\\?", 2)[0];
        String pathAndQuery = hash < 0 ? ref : ref.substring(0, hash);
        int query = pathAndQuery.indexOf('?');
        String path = (query < 0 ? pathAndQuery : pathAndQuery.substring(0, query)).strip();
        try {
            path = java.net.URLDecoder.decode(path.replace("+", "%2B"), java.nio.charset.StandardCharsets.UTF_8);
            fragment = java.net.URLDecoder.decode(fragment.replace("+", "%2B"), java.nio.charset.StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ignored) { /* Malformed encoding remains literal evidence. */ }
        return new LinkTarget(path, fragment);
    }
    static String destination(String raw) {
        String ref = raw.strip();
        if (ref.startsWith("<") && ref.indexOf('>') > 0 && !ref.startsWith("<SKILL_ROOT>") && !ref.startsWith("<PROJECT_ROOT>"))
            return ref.substring(1, ref.indexOf('>'));
        Matcher command = Pattern.compile("(?i)^(.+?\\.(?:" + RulePatterns.SOURCE_EXTENSION_PATTERN + "))\\s+.+$").matcher(ref);
        if (command.matches()) return command.group(1);
        return ref.replaceFirst("\\s+[\"'][^\"']*[\"']$", "");
    }
    static List<Reference> implementations(String text) {
        Map<Integer, Reference> refs = new TreeMap<>();
        Matcher variables = Pattern.compile("\\$(?:[A-Za-z_][A-Za-z0-9_]*|\\{[A-Za-z_][A-Za-z0-9_]*\\})/[^\\s`\\\"'<>|()\\[\\]{}]+", Pattern.CASE_INSENSITIVE).matcher(text);
        List<int[]> variableSpans = new ArrayList<>();
        while (variables.find()) {
            String value = variables.group().replaceFirst("[,.!?;:]+$", "");
            if (value.matches("(?i).*\\.(?:" + RulePatterns.SOURCE_EXTENSION_PATTERN + ")(?:$|[./].*)")) refs.put(variables.start(), new Reference(value, variables.start()));
            variableSpans.add(new int[]{variables.start(), variables.end()});
        }
        Matcher inline = Pattern.compile("`([^`\\r\\n]+)`|\"([^\"\\r\\n]+)\"").matcher(text);
        List<int[]> fullPaths = new ArrayList<>();
        while (inline.find()) {
            String value = destination(inline.group(1) != null ? inline.group(1) : inline.group(2));
            if (value.matches("(?s).*(?:^|/)(?:scripts|src|tools|bin)/.*") && value.matches("(?i)(?:<SKILL_ROOT>/|<PROJECT_ROOT>/)?(?:[\\p{L}\\p{N}_.-]+/)+[^<>:*?\"|]+\\.(?:" + RulePatterns.SOURCE_EXTENSION_PATTERN + ")")) {
                refs.put(inline.start(), new Reference(value, inline.start()));
                fullPaths.add(new int[]{inline.start(), inline.end()});
            }
        }
        Matcher bare = RulePatterns.IMPLEMENTATION_REF.matcher(text);
        while (bare.find()) {
            int start = bare.start();
            if (fullPaths.stream().noneMatch(span -> start >= span[0] && start < span[1]) && variableSpans.stream().noneMatch(span -> start >= span[0] && start < span[1])) refs.put(start, new Reference(bare.group(), start));
        }
        return new ArrayList<>(refs.values());
    }
    static boolean placeholder(String ref) {
        return ref.matches("(?i)^(?:path|path/to|your[_-]path|example[_-]path)/.+")
            || ref.matches(".*<(?!SKILL_ROOT>|PROJECT_ROOT>)[^>]+>.*") || ref.contains("${") || ref.contains("...") || ref.contains("…");
    }
    static boolean expression(String ref) {
        return ref.matches(".*[\\p{L}_][\\p{L}\\p{N}_]*\\([^)]*\\).*");
    }
    static boolean externalDependency(String text, String ref) {
        int scripts = ref.indexOf("/scripts/");
        if (scripts <= 0 || ref.startsWith("<") || ref.startsWith("../")) return false;
        String prefix = ref.substring(0, scripts);
        String name = prefix.substring(prefix.lastIndexOf('/') + 1);
        return text.matches("(?is).*(?:external (?:tool|dependency)|外部(?:工具|依赖)).{0,80}" + Pattern.quote(name) + ".*")
            || text.matches("(?is).*\\.(?:claude|agents|codex)[/\\\\]skills[/\\\\]" + Pattern.quote(name) + "[/\\\\].*");
    }
}
