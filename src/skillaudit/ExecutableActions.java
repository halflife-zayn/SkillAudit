package skillaudit;

import java.util.regex.Pattern;

/** Bounded lexical command recognition. No command execution or call-graph claims. */
final class ExecutableActions {
    private ExecutableActions() {}
    private static final Pattern DESTRUCTIVE = Pattern.compile("(?i)(?:^|[;&|]\\s*|\\bsudo\\s+)(?:rm\\b|rmdir\\b|Remove-Item\\b|del\\s+)|\\b(?:shutil\\.rmtree|os\\.(?:remove|unlink)|Path\\([^\\n]*\\)\\.unlink|fs\\.(?:rm|rmSync|unlink|unlinkSync))\\s*\\(");
    private static final Pattern NETWORK = Pattern.compile("(?i)\\b(?:curl|wget)\\b[^\\n]*(?:-X\\s*(?:POST|PUT|PATCH|DELETE)\\b|--request[= ]+(?:POST|PUT|PATCH|DELETE)\\b|--data(?:-raw|-binary|-urlencode)?\\b|(?:^|\\s)-[dTF]\\s|--upload-file\\b)|\\b(?:Invoke-RestMethod|Invoke-WebRequest|irm|iwr)\\b[^\\n]*-Method\\s+(?:Post|Put|Patch|Delete)\\b|\\b(?:requests|httpx|axios)\\.(?:post|put|patch|delete)\\s*\\(|\\bfetch\\s*\\([^\\n]*method\\s*:\\s*['\"](?:POST|PUT|PATCH|DELETE)");
    private static final Pattern DEPLOY = Pattern.compile("(?i)(?:^|[;&|]\\s*)(?:netlify\\s+deploy|git\\s+push|kubectl\\s+(?:apply|delete)|terraform\\s+(?:apply|destroy))\\b");
    static boolean destructive(String line) { return !comment(line) && DESTRUCTIVE.matcher(line).find(); }
    static boolean networkMutation(String line) { return !comment(line) && NETWORK.matcher(line).find(); }
    static boolean deployment(String line) {
        if (comment(line)) return false;
        var vercel = Pattern.compile("(?i)(?:^|[;&|]\\s*)vercel(?:\\s+(\\S+))?").matcher(line.strip());
        if (vercel.find()) {
            String command = vercel.group(1);
            if (command == null) return true;
            if (command.matches("(?i)(?:--version|-v|--help|-h)")) return false;
            return command.equalsIgnoreCase("deploy") || command.startsWith("-") || command.startsWith(".") || command.startsWith("/");
        }
        return DEPLOY.matcher(line.strip()).find();
    }
    static boolean vercelMutation(String line) {
        if (comment(line)) return false;
        return Pattern.compile("(?i)\\bvercel\\s+(?:(?:link|login|unlink|promote|redeploy|rollback|remove)\\b|(?:env|domains)\\s+(?:add|rm|remove|pull)\\b)").matcher(line).find();
    }
    static boolean operation(String line) {
        return destructive(line) || networkMutation(line) || deployment(line) || vercelMutation(line)
            || !comment(line) && line.matches("(?i).*(?:^|[;&|]\\s*)(?:npm\\s+(?:install|i)\\s+(?:--global|-g)|pip(?:3)?\\s+install|vercel\\s+(?:link|login))\\b.*")
            || !comment(line) && DocumentRule.isDirectiveAction(line);
    }
    static boolean operation(String line, String language) {
        String extension = switch (language) {
            case "python", "python3", "py" -> "py";
            case "javascript", "js" -> "js";
            case "typescript", "ts" -> "ts";
            case "powershell", "pwsh", "ps1" -> "ps1";
            default -> "sh";
        };
        String code = ImplementationRule.implementationCode(line, extension);
        if (extension.equals("py") || extension.equals("js") || extension.equals("ts")) {
            return operation(code) || code.matches("(?s).*\\bfetch\\s*\\(.*") && networkMutation(line);
        }
        if (code.stripLeading().matches("(?i)^(?:echo|printf|Write-Output|Write-Host)\\b.*")
            && !code.matches("(?s).*[;&|].*") && !line.contains("$(")) return false;
        return operation(line);
    }
    static boolean comment(String line) { return line.stripLeading().matches("^(?:#|//|/\\*|\\*).*" ); }
}
