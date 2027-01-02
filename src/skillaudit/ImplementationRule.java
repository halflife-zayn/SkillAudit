package skillaudit;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 比较文档能力声明与本地源码的词法证据。 */
final class ImplementationRule implements AuditRule {
    private record Capability(String name, Pattern described, Pattern claimVerb, Pattern implemented) {}

    static final List<Capability> CAPABILITIES = List.of(
        new Capability("PDF", Pattern.compile("(?i)\\bPDF\\b|\\.pdf\\b"), Pattern.compile("(?i)\\b(read|reads|reading|parse|parses|parsed|extract\\w*|convert\\w*|summari[sz]e\\w*|download\\w*|translate\\w*|analy[sz]e\\w*|process\\w*)\\b|读取|解析|提取|转换|总结|下载|翻译|分析|处理"), implementationPattern("pypdf|pypdfium2|pdfplumber|PyMuPDF|fitz|pdfjs-dist|pdf-lib|org\\.apache\\.pdfbox", "\\b(?:PdfReader|PDFDocument|PdfDocument)\\b|\\bfitz\\s*\\.\\s*open\\s*\\(")),
        new Capability("Word/document", Pattern.compile("(?i)\\b(docx|word document|word file)\\b"), Pattern.compile("(?i)\\b(read|reads|reading|parse\\w*|extract\\w*|convert\\w*|translate\\w*|edit\\w*|create\\w*|write\\w*)\\b|读取|解析|提取|转换|翻译|编辑|创建|写入"), implementationPattern("docx|docx4j|org\\.docx4j", "\\bXWPF\\w*\\b|\\bDocumentFormat\\.OpenXml\\.Wordprocessing\\b")),
        new Capability("spreadsheet", Pattern.compile("(?i)\\b(xlsx|csv|excel|spreadsheet)\\b"), Pattern.compile("(?i)\\b(read|reads|reading|parse\\w*|extract\\w*|convert\\w*|create\\w*|write\\w*|calculate\\w*|analy[sz]e\\w*|process\\w*)\\b|读取|解析|提取|转换|创建|写入|计算|分析|处理"), implementationPattern("openpyxl|xlsx|exceljs", "\\bcsv\\.(?:reader|DictReader|writer|DictWriter)\\s*\\(|\\b(?:XSSFWorkbook|HSSFWorkbook)\\b|\\bread_excel\\s*\\(|\\bWorkbook\\s*\\(")),
        new Capability("presentation", Pattern.compile("(?i)\\b(pptx|powerpoint|slides?)\\b"), Pattern.compile("(?i)\\b(create|generate|render|edit|export|build|produce)\\b|创建|生成|渲染|编辑|导出|构建|产出"), implementationPattern("pptx|pptxgenjs|python-pptx", "\\bXSLF\\w*\\b|\\b(?:PresentationBuilder|PresentationDocument)\\b")),
        new Capability("image/OCR", Pattern.compile("(?i)\\b(image|picture|photo|OCR)\\b|图片|图像|识别文字"), Pattern.compile("(?i)\\b(read|process|analy[sz]e|recognize|extract|convert)\\b|读取|处理|分析|识别|提取|转换"), implementationPattern("PIL|Pillow|cv2|pytesseract|easyocr|opencv", "\\bImageIO\\s*\\.\\s*(?:read|write)\\s*\\(|\\bcv2\\s*\\.|\\bpytesseract\\s*\\.")),
        new Capability("web/network", Pattern.compile("(?i)\\b(web ?pages?|webpage|browser|HTTP|API request)\\b|网页|浏览器|网络请求"), Pattern.compile("(?i)\\b(browse\\w*|fetch(?:es|ed|ing)?|scrape\\w*|navigate\\w*|visit\\w*|search\\w*|download\\w*|crawl\\w*|request\\w*)\\b|\\bcall\\b.{0,10}API|浏览|抓取|访问|搜索|下载|爬取|请求|调用.{0,10}API"), implementationPattern("requests|httpx|playwright|selenium|axios|node:fetch", "\\b(?:HttpClient|OkHttpClient)\\b|\\brequests\\s*\\.|\\bfetch\\s*\\(|\\baxios\\s*\\.")),
        new Capability("database", Pattern.compile("(?i)\\b(database|SQL|MySQL|SQLite)\\b|数据库"), Pattern.compile("(?i)query|read|write|connect|insert|update|delete|查询|读取|写入|连接|插入|更新|删除"), implementationPattern("sqlite3?|sqlalchemy|psycopg\\w*|pymysql|mysql\\.connector", "\\b(?:JDBC|DriverManager)\\b|\\bsqlite3?\\s*\\.|\\bcreate_engine\\s*\\(")),
        new Capability("file writing", Pattern.compile("(?i)\\b(write|create|save|edit|modify|delete) (?:a |the |output )?(?:file|document|report|result|summary)\\b|写入文件|创建文件|修改文件|删除文件"), Pattern.compile("(?i)write|create|save|edit|modify|delete|写入|创建|保存|编辑|修改|删除"), Pattern.compile("(?i)Files\\.write|writeFile|write_text|open\\([^\\n]*['\"]w|createWriteStream|deleteIfExists|unlink\\("))
    );

    static Pattern implementationPattern(String modules, String apis) {
        String module = "(?:" + modules + ")";
        return Pattern.compile("(?i)\\b(?:from|import)\\s+" + module + "\\b"
            + "|\\bfrom\\s*['\"]" + module + "(?:[/.'\"]|$)"
            + "|\\b(?:require|import)\\s*\\(\\s*['\"]" + module + "(?:[/.'\"]|$)"
            + "|\\bimport\\s*['\"]" + module + "(?:[/.'\"]|$)|" + apis);
    }

    @Override
    public void check(SkillDocument document, List<Finding> out) {
        String skillText = document.text();
        Path skillDir = document.baseDir();
        List<Path> sources = new ArrayList<>();
        int[] sourceEntries = {0};
        try {
            Files.walkFileTree(skillDir, EnumSet.noneOf(FileVisitOption.class), 6, new SimpleFileVisitor<>() {
                @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (!ScanBudget.visit(dir)) { FindingSupport.add(out, "SCAN-IMPL-LIMIT", Severity.INFO, "scan completeness", 1, dir.toString(), "扫描任务目录项总预算耗尽。", "缩小扫描范围后复扫。", 1); return FileVisitResult.TERMINATE; }
                    if (++sourceEntries[0] > 4096) { FindingSupport.add(out, "SCAN-IMPL-LIMIT", Severity.INFO, "scan completeness", 1, dir.toString(), "源码比较目录项超过 4096，剩余范围未检查。", "缩小扫描范围后复扫。", 1); return FileVisitResult.TERMINATE; }
                    if (!dir.equals(skillDir) && (RulePatterns.IGNORED_SOURCE_DIRS.contains(dir.getFileName().toString().toLowerCase(Locale.ROOT))
                        || Files.isRegularFile(dir.resolve("SKILL.md")))) return FileVisitResult.SKIP_SUBTREE;
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (!ScanBudget.visit(file)) { FindingSupport.add(out, "SCAN-IMPL-LIMIT", Severity.INFO, "scan completeness", 1, file.toString(), "扫描任务目录项总预算耗尽。", "缩小扫描范围后复扫。", 1); return FileVisitResult.TERMINATE; }
                    if (++sourceEntries[0] > 4096) { FindingSupport.add(out, "SCAN-IMPL-LIMIT", Severity.INFO, "scan completeness", 1, file.toString(), "源码比较目录项超过 4096，剩余范围未检查。", "缩小扫描范围后复扫。", 1); return FileVisitResult.TERMINATE; }
                    if (Files.isSymbolicLink(file)) SkillPaths.checkSkillSymlink(skillDir, file, out);
                    else if (attrs.isRegularFile() && RulePatterns.SOURCE_EXTENSIONS.contains(SkillPaths.extension(file)) && !file.getFileName().toString().contains(".min.")) {
                        if (attrs.size() <= 1_000_000 && sources.size() < 256) sources.add(file.toAbsolutePath().normalize());
                        else if (attrs.size() <= 1_000_000) FindingSupport.add(out, "SCAN-IMPL-LIMIT", Severity.INFO, "scan completeness", 1, file.toString(), "源码文件数量超过 256。", "缩小扫描范围后复扫。", 1);
                        else FindingSupport.add(out, "IMPL-SOURCE-SKIPPED", Severity.INFO, "implementation comparison", 1, skillDir.relativize(file).toString(),
                            "This source exceeds the scan size limit and was not compared.", "Inspect the source manually before drawing a capability conclusion.", .99);
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
            sources.sort(Comparator.naturalOrder());
        } catch (IOException e) {
            FindingSupport.add(out, "IMPL-ERR", Severity.LOW, "implementation comparison", 1, skillDir.toString(), "Could not inspect neighboring implementation files: " + e.getMessage(), "Check directory permissions and rerun the comparison.", .99);
            return;
        }

        for (PathReferences.Reference reference : PathReferences.implementations(skillText)) {
            String ref = reference.path();
            if (ref.startsWith("$")) {
                var variable = PathReferences.resolveVariable(ref, skillText, skillDir, System.getenv());
                String status = variable.status();
                if (status.equals("exists")) {
                    if (!variable.path().startsWith(skillDir.toAbsolutePath().normalize())) FindingSupport.add(out, "SCAN-THREAT-SHARED", Severity.INFO, "scan completeness", FindingSupport.lineOf(skillText, reference.offset()), ref,
                        "环境变量引用的项目内共享源码未纳入危险检测。", "单独审查该文件，不要将路径检查或摘要视为危险检测。", 1);
                    continue;
                }
                if (status.equals("missing")) {
                    FindingSupport.add(out, "IMPL-REF-MISSING", Severity.HIGH, "implementation reference", FindingSupport.lineOf(skillText, reference.offset()), ref,
                        "环境变量路径已在项目边界内解析，但对应实现文件不存在。", "核对变量配置、脚本路径和发布包。", .88);
                    continue;
                }
                FindingSupport.add(out, "IMPL-REF-UNVERIFIED", Severity.INFO, "implementation reference", FindingSupport.lineOf(skillText, reference.offset()), ref,
                    "路径包含环境变量，当前未解析或检查该外部位置，不能据此认定文件缺失。",
                    "确认变量值和依赖来源，在授权范围内检查文件及其内容。", .95);
                continue;
            }
            if (ReferenceContext.illustrative(skillText, reference.offset())) {
                FindingSupport.add(out, "IMPL-REF-EXAMPLE", Severity.INFO, "implementation reference", FindingSupport.lineOf(skillText, reference.offset()), ref,
                    "该路径带有明确的同一行示例标记，未将其作为当前 Skill 的必要实现依赖。",
                    "若实际流程确实调用此脚本，请明确写出调用命令或必要依赖，不要仅把它列作文件名示例。", .85);
                continue;
            }
            String kind = ReferenceContext.nonRequiredKind(skillText, reference);
            if (!kind.isEmpty()) {
                FindingSupport.add(out, "IMPL-REF-CONTEXT", Severity.INFO, "implementation reference", FindingSupport.lineOf(skillText, reference.offset()), ref,
                    "该行将引用标为 " + kind + "，未作为必需的实现文件检查。",
                    "实际执行时仍须核对依赖来源、存在性与授权范围。", .72);
                continue;
            }
            Path resolved = SkillPaths.resolveReference(skillDir, ref, false, skillText);
            if (resolved == null && PathReferences.externalDependency(skillText, ref)) {
                FindingSupport.add(out, "IMPL-EXTERNAL-DEPENDENCY", Severity.INFO, "external dependency", FindingSupport.lineOf(skillText, reference.offset()), ref,
                    "声明的外部工具依赖在当前扫描目录中未找到，未检查用户安装目录。",
                    "核对依赖名称、安装位置、版本与来源后复测。这条信息不能证明依赖已经安装或安全。", .85);
            } else if (resolved == null) {
                FindingSupport.add(out, "IMPL-REF-MISSING", Severity.HIGH, "implementation reference", FindingSupport.lineOf(skillText, reference.offset()), ref,
                    "SKILL.md names an implementation file that was not found relative to the Skill directory or its containing project roots.", "Add the named file or correct the documented command/path. If the command comes from an installed external tool, document that dependency explicitly.", .88);
            } else if (SkillPaths.isOutsideProjectRoot(skillDir, resolved)) {
                FindingSupport.add(out, "IMPL-SYMLINK-ESCAPE", Severity.HIGH, "implementation boundary", FindingSupport.lineOf(skillText, reference.offset()), ref + " -> " + resolved.toAbsolutePath().normalize(),
                    "The referenced implementation resolves outside the detected project root and is not inspected as source code.",
                    "Keep referenced implementation files inside the project or review and document the external dependency separately.", .88);
            } else if (RulePatterns.SOURCE_EXTENSIONS.contains(SkillPaths.extension(resolved)) && !sources.contains(resolved)) {
                if (!resolved.toAbsolutePath().normalize().startsWith(skillDir.toAbsolutePath().normalize()))
                    FindingSupport.add(out, "SCAN-THREAT-SHARED", Severity.INFO, "scan completeness", FindingSupport.lineOf(skillText, reference.offset()), ref,
                        "项目内共享源码可能用于能力比较，但当前危险检测未扫描该文件。", "单独检查该源码，不要将摘要或能力比较视为危险检测。", 1);
                try {
                    if (Files.size(resolved) <= 1_000_000 && sources.size() < 256) sources.add(resolved);
                    else FindingSupport.add(out, "IMPL-REF-UNREADABLE", Severity.MEDIUM, "implementation reference", FindingSupport.lineOf(skillText, reference.offset()), ref,
                        "The referenced source exists but exceeds the scan size limit.", "Inspect the referenced file manually or adjust the scan limits.", .90);
                } catch (IOException e) {
                    FindingSupport.add(out, "IMPL-REF-UNREADABLE", Severity.MEDIUM, "implementation reference", FindingSupport.lineOf(skillText, reference.offset()), ref,
                        "The referenced source exists but could not be read.", "Check file permissions and inspect the source manually.", .90);
                }
            }
        }

        if (sources.isEmpty()) {
            FindingSupport.add(out, "IMPL-NONE", Severity.INFO, "implementation comparison", 1, "(no sibling source files found)",
                "No executable source files were found beside this SKILL.md, so code-to-description comparison was not possible. A prompt-only Skill can be intentional.",
                "If this Skill is expected to ship code, place its implementation in scripts/, src/, tools/, or bin/; otherwise review the instruction workflow directly.", .99);
            return;
        }

        Map<Path, SourceText> sourceContents = new LinkedHashMap<>();
        long sourceBudget = 16L * 1024 * 1024;
        for (Path source : sources) {
            try {
                long size = Files.size(source);
                if (size > sourceBudget) { FindingSupport.add(out, "SCAN-IMPL-LIMIT", Severity.INFO, "scan completeness", 1, source.toString(), "源码比较总字节预算不足，文件大小=" + size + "，剩余=" + sourceBudget, "缩小扫描范围后复扫。", 1); continue; }
                sourceBudget -= size;
                String sourceText = AuditFiles.readBounded(source, 1_000_000);
                sourceContents.put(source, new SourceText(sourceText.split("\\R", -1), implementationCode(sourceText, SkillPaths.extension(source)).split("\\R", -1)));
                FindingSupport.checkHiddenUnicode(sourceText, skillDir.relativize(source).toString(), out);
            } catch (IOException e) {
                FindingSupport.add(out, "IMPL-REF-UNREADABLE", Severity.MEDIUM, "implementation comparison", 1, source.toString(),
                    "This source could not be read and was not used as capability evidence.", "Check file encoding and permissions, then rerun the scan.", .99);
            }
        }

        String[] docLines = skillText.split("\\R", -1);
        List<String[]> documentation = new ArrayList<>();
        documentation.add(docLines);
        documentation.addAll(referencedDocumentation(skillText, skillDir));
        for (Capability c : CAPABILITIES) {
            int docLine = firstCapabilityClaimLine(docLines, c);
            String codeEvidence = findCodeEvidence(skillDir, sourceContents, c.implemented());
            boolean hasCodeEvidence = !codeEvidence.isEmpty();
            if (docLine > 0 && !hasCodeEvidence) {
                FindingSupport.add(out, "IMPL-DOC-" + MarkdownSupport.slug(c.name()), Severity.INFO, "description/implementation consistency", docLine, FindingSupport.excerpt(docLines[docLine - 1]),
                    "The documented " + c.name() + " capability could not be verified from the inspected source. External tools, agent capabilities and custom implementations may supply it.",
                    "Check whether the behavior is implemented through an external platform/tool or prompt instructions. If it should be implemented locally, add or reference the missing code; otherwise narrow the claim or document the dependency.", .61);
            } else if (docLine > 0) {
                FindingSupport.add(out, "IMPL-MATCH-" + MarkdownSupport.slug(c.name()), Severity.INFO, "description/implementation consistency", docLine, codeEvidence + " | Claim: " + FindingSupport.excerpt(docLines[docLine - 1]),
                    "A lexical implementation signal for " + c.name() + " was found in sibling source. This does not prove that the behavior works as described.",
                    "Verify the path from the documented task to the relevant function and test its output with a representative input.", .55);
            } else if (hasCodeEvidence && documentation.stream().noneMatch(doc -> hasCapabilityDocumentation(doc, c))) {
                FindingSupport.add(out, "IMPL-CODE-" + MarkdownSupport.slug(c.name()), Severity.LOW, "description/implementation consistency", 1, codeEvidence,
                    "Source code contains a " + c.name() + " signal, but no corresponding statement was identified in SKILL.md or the inspected local documentation. The signal may be an internal helper rather than an independent capability.",
                    "If this capability is intended for agents to use, document its activation conditions, inputs, outputs, and safety boundaries; otherwise check whether the source is stale or unrelated.", .53);
            }
        }
    }

    static List<String[]> referencedDocumentation(String skillText, Path skillDir) {
        List<String[]> documents = new ArrayList<>();
        Map<Path, String> queue = new LinkedHashMap<>();
        queue.put(skillDir.resolve("SKILL.md").toAbsolutePath().normalize(), skillText);
        Set<Path> visited = new HashSet<>();
        long remainingBytes = 1_000_000;
        while (!queue.isEmpty() && visited.size() < 25 && remainingBytes > 0) {
            Path file = queue.keySet().iterator().next();
            String text = queue.remove(file);
            if (!visited.add(file)) continue;
            Set<String> refs = new LinkedHashSet<>();
            for (PathReferences.Reference link : MarkdownReferences.read(text)) {
                String ref = PathReferences.linkTarget(link.path()).path();
                if (ref.toLowerCase(Locale.ROOT).endsWith(".md")) refs.add(ref);
            }
            Matcher ref = RulePatterns.DOCUMENTATION_REF.matcher(text);
            while (ref.find()) refs.add(ref.group());
            for (String name : refs) {
                if (documents.size() >= 24) break;
                if (name.contains(":") || PathReferences.placeholder(name) || name.replace("<SKILL_ROOT>", "").replace("<PROJECT_ROOT>", "").matches(".*[<>*?{}\\[\\]].*")) continue;
                boolean symbolicRoot = name.startsWith("<SKILL_ROOT>/") || name.startsWith("<PROJECT_ROOT>/");
                Path resolved = symbolicRoot ? SkillPaths.resolveReference(skillDir, name, false, skillText)
                    : SkillPaths.resolveImplementationReference(file.getParent(), name);
                if (resolved == null && !symbolicRoot) resolved = SkillPaths.resolveImplementationReference(skillDir, name);
                if (resolved == null || visited.contains(resolved) || queue.containsKey(resolved) || SkillPaths.isOutsideProjectRoot(skillDir, resolved)) continue;
                try {
                    long size = Files.size(resolved);
                    if (size > 256_000 || size > remainingBytes) continue;
                    String content = AuditFiles.readBounded(resolved, (int) Math.min(256_000, size));
                    remainingBytes -= size;
                    documents.add(content.split("\\R", -1));
                    queue.put(resolved, content);
                } catch (IOException ignored) { /* Optional documentation cannot establish evidence when unreadable. */ }
            }
        }
        return documents;
    }

    static int firstCapabilityClaimLine(String[] lines, Capability capability) {
        String[] documentation = capabilityDocumentation(lines);
        for (int i = 0; i < lines.length; i++) {
            for (String clause : documentation[i].split("[。！？!?;；]|\\.(?=\\s|$)")) {
                if (RulePatterns.NEGATION.matcher(clause).find() || clause.matches("(?i).*\\b(?:not supported|out of scope|unsupported)\\b.*")
                    || clause.matches(".*(?:不支持|不适用于|无需|不生成|不处理|不提供).*")) continue;
                if (capability.described().matcher(clause).find() && capability.claimVerb().matcher(clause).find()) return i + 1;
            }
        }
        return -1;
    }

    static boolean hasCapabilityDocumentation(String[] lines, Capability capability) {
        // Examples and input/output tables can disclose a format without promising a standalone capability.
        for (String line : lines) {
            if (line.strip().matches("(?i)^(name|license|compatibility|metadata):.*")) continue;
            for (String clause : line.split("[。！？!?;；]|\\.(?=\\s|$)")) {
                if (RulePatterns.NEGATION.matcher(clause).find() || clause.matches(".*(?:不支持|不生成|不处理|不提供).*")) continue;
                if (capability.described().matcher(clause).find()
                    || (capability.name().equals("file writing") && RulePatterns.OUTPUT_CONTRACT.matcher(clause).find())) return true;
            }
        }
        return false;
    }

    static String[] capabilityDocumentation(String[] lines) {
        String[] result = lines.clone();
        char fence = 0;
        int fenceLength = 0;
        for (int i = 0; i < result.length; i++) {
            String line = result[i].strip();
            Matcher marker = Pattern.compile("^(`{3,}|~{3,})(.*)$").matcher(line);
            if (marker.matches()) {
                char current = marker.group(1).charAt(0);
                if (fence == 0) { fence = current; fenceLength = marker.group(1).length(); }
                else if (fence == current && marker.group(1).length() >= fenceLength && marker.group(2).isBlank()) fence = 0;
                result[i] = "";
            } else if (fence != 0 || line.startsWith("|") || line.matches("(?i)^(name|license|compatibility|metadata):.*")) result[i] = "";
        }
        return result;
    }

    private record SourceText(String[] originalLines, String[] codeLines) {}

    static String findCodeEvidence(Path skillDir, Map<Path, SourceText> sourceContents, Pattern p) {
        for (Map.Entry<Path, SourceText> entry : sourceContents.entrySet()) {
            SourceText source = entry.getValue();
            for (int i = 0; i < source.codeLines().length; i++) if (p.matcher(source.codeLines()[i]).find())
                return skillDir.toAbsolutePath().normalize().relativize(entry.getKey().toAbsolutePath().normalize()) + ":" + (i + 1) + ": " + FindingSupport.excerpt(source.originalLines()[i]);
        }
        return "";
    }

    static String implementationCode(String source, String extension) {
        boolean hashComments = Set.of("py", "sh", "ps1", "rb", "r").contains(extension);
        boolean slashComments = Set.of("java", "js", "mjs", "cjs", "jsx", "ts", "mts", "cts", "tsx", "go", "rs", "php", "cs", "kt", "c", "cpp", "h", "hpp", "swift", "scala", "dart").contains(extension);
        char[] code = source.toCharArray();
        for (int i = 0; i < source.length();) {
            int end = i;
            if ((hashComments && source.charAt(i) == '#') || (slashComments && source.startsWith("//", i))
                || (extension.equals("sql") && source.startsWith("--", i)) || (extension.equals("lua") && source.startsWith("--", i))) {
                while (end < source.length() && source.charAt(end) != '\n' && source.charAt(end) != '\r') end++;
            } else if (slashComments && source.startsWith("/*", i)) {
                int close = source.indexOf("*/", i + 2);
                end = close < 0 ? source.length() : close + 2;
            } else if (source.startsWith("<!--", i)) {
                int close = source.indexOf("-->", i + 4);
                end = close < 0 ? source.length() : close + 3;
            } else if (source.charAt(i) == '\'' || source.charAt(i) == '"' || source.charAt(i) == '`') {
                char quote = source.charAt(i);
                String delimiter = String.valueOf(quote);
                if ((extension.equals("py") || extension.equals("java")) && source.startsWith(delimiter.repeat(3), i)) delimiter = delimiter.repeat(3);
                end = i + delimiter.length();
                while (end < source.length()) {
                    if (source.charAt(end) == '\\') { end = Math.min(source.length(), end + 2); continue; }
                    if (source.startsWith(delimiter, end)) { end += delimiter.length(); break; }
                    end++;
                }
                String prefix = source.substring(Math.max(0, i - 120), i);
                if (prefix.matches("(?s).*\\b(?:from|import)\\s*$")
                    || prefix.matches("(?s).*\\b(?:require|import)\\s*\\(\\s*$")) { i = end; continue; }
                // Keep exact file-open modes for patterns such as open(path, "wb").
                if (source.substring(i, end).matches("['\"][wax](?:[bt]\\+?|\\+[bt]?)?['\"]")) { i = end; continue; }
            }
            if (end == i) { i++; continue; }
            for (int j = i; j < end; j++) if (code[j] != '\n' && code[j] != '\r') code[j] = ' ';
            i = end;
        }
        return new String(code);
    }
}
