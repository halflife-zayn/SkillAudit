package skillaudit;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** 命令行入口，负责参数解析和服务调度。 */
public final class SkillAudit {
    public static void main(String[] args) {
        try { run(args); }
        catch (IllegalArgumentException | IOException e) {
            System.err.println("SkillAudit: " + e.getMessage());
            System.err.println("Use --help for usage.");
            System.exit(1);
        }
    }

    static void run(String[] args) throws IOException {
        if (args.length == 0 || Arrays.asList(args).contains("--help")) { usage(); return; }
        if (Arrays.asList(args).contains("--self-test")) { ScannerSelfTest.selfTest(); return; }
        if (args.length == 1 && args[0].equals("--list-agent-rules")) { System.out.print(AgentRiskCatalog.markdown()); return; }
        Path input = null, output = null;
        Path applyReviews = null, reviewStats = null;
        String format = "md";
        boolean strict = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--out" -> { if (++i == args.length) throw new IllegalArgumentException("--out requires a path"); output = Path.of(args[i]).toAbsolutePath().normalize(); }
                case "--format" -> { if (++i == args.length) throw new IllegalArgumentException("--format requires md, json, or csv"); format = args[i].toLowerCase(Locale.ROOT); }
                case "--apply-reviews" -> { if (++i == args.length) throw new IllegalArgumentException("--apply-reviews requires a CSV path"); applyReviews = Path.of(args[i]).toAbsolutePath().normalize(); }
                case "--review-stats" -> { if (++i == args.length) throw new IllegalArgumentException("--review-stats requires a reviewed CSV path"); reviewStats = Path.of(args[i]).toAbsolutePath().normalize(); }
                case "--strict" -> strict = true;
                default -> { if (args[i].startsWith("--")) throw new IllegalArgumentException("Unknown option: " + args[i]); if (input != null) throw new IllegalArgumentException("Only one input path is allowed"); input = Path.of(args[i]).toAbsolutePath().normalize(); }
            }
        }
        if (reviewStats != null) {
            if (input != null || output != null || applyReviews != null || strict) throw new IllegalArgumentException("--review-stats cannot be combined with a Skill input, --out, --apply-reviews, or --strict");
            System.out.print(ReviewRepository.reviewStatistics(reviewStats));
            return;
        }
        if (input == null) throw new IllegalArgumentException("Input path is required");
        if (!Set.of("md", "json", "csv").contains(format)) throw new IllegalArgumentException("Format must be md, json, or csv");
        Map<String, ReviewState> priorReviews = applyReviews == null ? Map.of() : new ReviewRepository().loadReviews(applyReviews);
        List<SkillFile> results = new ScanService().scan(input, priorReviews);
        ReportService reports = new ReportService();
        if (output != null) {
            reports.save(output, format, results);
            System.out.println("Report written: " + output);
        } else System.out.print(reports.render(format, results));
        long high = results.stream().flatMap(r -> r.findings().stream()).filter(f -> f.severity().ordinal() <= Severity.HIGH.ordinal()).count();
        if (ScanService.incompleteCount(results) > 0) System.exit(3);
        if (strict && high > 0) System.exit(2);
    }

    static void usage() {
        System.out.println("""
            SkillAudit — static review for agent SKILL.md files (Java 21)

            Usage:
              java -cp dist/skill-audit.jar SkillAudit <SKILL.md|directory> [--format md|json|csv] [--out report] [--apply-reviews reviewed.csv] [--strict]
              java -cp dist/skill-audit.jar SkillAudit --review-stats reviewed.csv
              java -cp dist/skill-audit.jar SkillAudit --self-test
              java -cp dist/skill-audit.jar SkillAudit --list-agent-rules

            A directory is scanned recursively for files named SKILL.md.
            Source files beside each skill are checked for documented script references and capability signals.
            Agent-threat checks also inspect local reference documents and configuration within bounded limits.
            --list-agent-rules lists the implemented threat signatures and their input surfaces.
            CSV reports include stable review keys and reviewer verdict/reason/follow-up columns.
            --apply-reviews carries matching decisions into the selected report format.
            --review-stats reports reviewed counts and false-positive rates by rule.
            --strict exits with code 2 when HIGH or CRITICAL findings exist.
            Partial scans save available results and exit with code 3 (takes precedence over --strict).
            SKILL.md limit: 2 MiB each, 32 MiB per batch. Review CSV limit: 16 MiB.
            Changed documents, changed rules and legacy reviews require confirmation.
            --out refuses to overwrite any audited SKILL.md file.
            Findings are heuristic review prompts, not safety verdicts.
            """);
    }

}
