package skillaudit;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.*;

/** Bounded, conservative Skill-wide review snapshot. Never follows links or executes inputs. */
final class RelatedFiles {
    private RelatedFiles() {}
    private static final Set<String> SKIP=Set.of(".git","node_modules","vendor","build","dist","target",".venv","venv","__pycache__","tests","test","fixtures","examples");
    static Map<String,String> capture(Path directory, String text, List<Finding> findings) {
        return capture(directory, text, findings, System.getenv());
    }
    static Map<String,String> capture(Path directory, String text, List<Finding> findings, Map<String,String> environment) {
        // Variable resolution returns real paths. Use the same identity for the
        // snapshot root so Windows 8.3 aliases do not change relative keys.
        Path root=snapshotRoot(directory);
        Map<String,String> result=new TreeMap<>();
        Set<Path> files=new TreeSet<>();
        boolean[] incomplete={false};
        List<String> reasons=new ArrayList<>();
        int[] entries={0};
        try {
            Files.walkFileTree(root,EnumSet.noneOf(FileVisitOption.class),7,new SimpleFileVisitor<>() {
                @Override public FileVisitResult preVisitDirectory(Path dir,BasicFileAttributes attrs) {
                    if (!ScanBudget.visit(dir)) { incomplete[0]=true; reasons.add(dir+" | total scan entry budget exhausted"); return FileVisitResult.TERMINATE; }
                    if(++entries[0]>4096){incomplete[0]=true;reasons.add(dir+" | directory entry limit 4096 reached");return FileVisitResult.TERMINATE;}
                    if(!dir.equals(root) && (SKIP.contains(dir.getFileName().toString().toLowerCase(Locale.ROOT)) || Files.isRegularFile(dir.resolve("SKILL.md")) || Files.isRegularFile(dir.resolve("skill.md"))))return FileVisitResult.SKIP_SUBTREE;
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path file,BasicFileAttributes attrs) {
                    if (!ScanBudget.visit(file)) { incomplete[0]=true; reasons.add(file+" | total scan entry budget exhausted"); return FileVisitResult.TERMINATE; }
                    if(++entries[0]>4096){incomplete[0]=true;reasons.add(file+" | directory entry limit 4096 reached");return FileVisitResult.TERMINATE;}
                    if(attrs.isDirectory()){incomplete[0]=true;reasons.add(file+" | directory depth limit 6 exceeded");return FileVisitResult.CONTINUE;}
                    if(!file.getFileName().toString().equalsIgnoreCase("SKILL.md") && relevant(file)) {
                        if(files.size()<256)files.add(file);else {incomplete[0]=true;reasons.add(file+" | related-file count limit 256 reached");}
                    }
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFileFailed(Path file,IOException ex){incomplete[0]=true;reasons.add(file+" | enumeration failed: "+ex.getClass().getSimpleName());return FileVisitResult.CONTINUE;}
            });
        }catch(IOException|SecurityException ex){incomplete[0]=true;reasons.add(root+" | enumeration failed: "+ex.getClass().getSimpleName());}
        Map<Path,String> documents=new LinkedHashMap<>();documents.put(root.resolve("SKILL.md"),text);
        Set<Path> visited=new HashSet<>();
        int documentBytes=4*1024*1024;
        while(!documents.isEmpty() && visited.size()<25) {
            Path doc=documents.keySet().iterator().next();String content=documents.remove(doc);
            if(!visited.add(doc))continue;
            if(!content.contains("/") && !content.contains("]("))continue;
            List<PathReferences.Reference> refs=new ArrayList<>(MarkdownReferences.read(content));refs.addAll(PathReferences.implementations(content));
            for(var ref:refs) {
                String name=PathReferences.linkTarget(ref.path()).path();
                Path resolved;
                if(name.startsWith("$")) {
                    var variable=PathReferences.resolveVariable(name,text,root,environment);
                    if(variable.status().equals("unverified")) { incomplete[0]=true; reasons.add(name+" | variable target could not be verified within project boundary"); continue; }
                    if(!variable.status().equals("exists")) continue;
                    resolved=variable.path();
                } else {
                if(name.isBlank()||name.contains(":")||PathReferences.placeholder(name)
                    ||name.replace("<SKILL_ROOT>", "").replace("<PROJECT_ROOT>", "").matches(".*[<>*?{}\\[\\]\"|].*"))continue;
                boolean symbolic=name.startsWith("<SKILL_ROOT>/")||name.startsWith("<PROJECT_ROOT>/");
                try { resolved=SkillPaths.resolveReference(symbolic?root:doc.getParent(),name,false,text);
                if(resolved==null&&!symbolic)resolved=SkillPaths.resolveReference(root,name,false,text);
                } catch(InvalidPathException ex) { incomplete[0]=true; reasons.add(name+" | invalid path"); continue; }
                }
                if(resolved==null || SkillPaths.isOutsideProjectRoot(root,resolved) || Files.isSymbolicLink(resolved))continue;
                resolved=resolved.toAbsolutePath().normalize();
                if(resolved.equals(root.resolve("SKILL.md")))continue;
                if(files.size()<256)files.add(resolved);else if(!files.contains(resolved)){incomplete[0]=true;reasons.add(resolved+" | related-file count limit 256 reached");}
                if(SkillPaths.extension(resolved).equals("md")&&!visited.contains(resolved)) {
                    if (documents.containsKey(resolved)) continue;
                    if (visited.size()+documents.size()>=25 || documentBytes<=0) {incomplete[0]=true;reasons.add(resolved+" | "+(visited.size()+documents.size()>=25 ? "document count limit 25 reached" : "document byte budget exhausted")+", remaining bytes="+documentBytes);continue;}
                    try {
                        long bytes=Files.size(resolved);
                        if(bytes>1_000_000||bytes>documentBytes){incomplete[0]=true;reasons.add(resolved+" | document bytes="+bytes+", limit=1000000, remaining="+documentBytes);continue;}
                        documentBytes-=(int)bytes;
                        documents.put(resolved,AuditFiles.readBounded(resolved,1_000_000));
                    }
                    catch(IOException|SecurityException ex){incomplete[0]=true;reasons.add(resolved+" | document read failed: "+ex.getClass().getSimpleName());}
                }
            }
        }
        if(!documents.isEmpty()){incomplete[0]=true;reasons.add(documents.keySet().iterator().next()+" | document count limit 25 reached");}
        int remaining=16*1024*1024;
        for(Path file:files) {
            String key=root.relativize(file.toAbsolutePath().normalize()).toString().replace('\\','/');
            try {
                if(Files.isSymbolicLink(file)||SkillPaths.isOutsideProjectRoot(root,file)){result.put(key,"uninspected-link");incomplete[0]=true;reasons.add(key+" | symbolic link or outside project boundary");continue;}
                long size=Files.size(file);
                if(size>1_000_000||size>remaining){result.put(key,"uninspected-size");incomplete[0]=true;reasons.add(key+" | bytes="+size+", per-file limit=1000000, remaining="+remaining);continue;}
                remaining-=(int)size;
                byte[] bytes = AuditFiles.readBytesBounded(file,(int)size);
                if(bytes.length!=size)throw new IOException("File changed while hashing");
                result.put(key,HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
            }catch(IOException|SecurityException ex){result.put(key,"unreadable");incomplete[0]=true;reasons.add(key+" | hash read failed: "+ex.getClass().getSimpleName());}
            catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
        }
        if(incomplete[0]) {
            result.put("!coverage","incomplete");
            if(reasons.isEmpty())reasons.add("Related-file snapshot incomplete; reason unavailable");
            for(String reason:reasons.stream().distinct().limit(32).toList()) FindingSupport.add(findings,"SCAN-REVIEW-CONTEXT",Severity.INFO,"review context",1,reason,
                "关联文件摘要未完整取得，不能自动沿用已确认的历史结论。","核对文件权限、符号链接与大小和数量限制后重扫。",1);
            if(reasons.size()>32) FindingSupport.add(findings,"SCAN-REVIEW-CONTEXT",Severity.INFO,"review context",1,"Additional snapshot diagnostics omitted; total="+reasons.size(),
                "关联文件摘要未完整取得，诊断记录已截断。","缩小扫描范围后重扫。",1);
        }
        result.put("!schema","1");
        return Map.copyOf(result);
    }
    private static Path snapshotRoot(Path directory) {
        try { return directory.toRealPath(); }
        catch (IOException | SecurityException ex) {
            // Enumeration below records unavailable roots as incomplete coverage.
            return directory.toAbsolutePath().normalize();
        }
    }
    private static boolean relevant(Path file) {
        return RulePatterns.SOURCE_EXTENSIONS.contains(SkillPaths.extension(file))
            || Set.of("md","txt","rst","json","yaml","yml","toml","ini","cfg","lock","cmd","bat").contains(SkillPaths.extension(file))
            || Set.of("Dockerfile",".npmrc").contains(file.getFileName().toString());
    }
    static String encode(Map<String,String> snapshot) {
        StringBuilder out=new StringBuilder();
        for(var entry:new TreeMap<>(snapshot).entrySet()) out.append(Base64.getUrlEncoder().withoutPadding().encodeToString(entry.getKey().getBytes(java.nio.charset.StandardCharsets.UTF_8))).append(':').append(entry.getValue()).append('\n');
        return out.toString();
    }
    static Map<String,String> decode(String encoded) {
        if(encoded.isBlank())return Map.of();
        if(encoded.length()>200_000)throw new IllegalArgumentException("Related-file snapshot exceeds limit");
        Map<String,String> result=new TreeMap<>();
        for(String line:encoded.split("\n")) {
            int split=line.indexOf(':');if(split<1)throw new IllegalArgumentException("Invalid related-file snapshot");
            String name=new String(Base64.getUrlDecoder().decode(line.substring(0,split)),java.nio.charset.StandardCharsets.UTF_8);
            if(result.size()>=300||name.length()>4096||result.put(name,line.substring(split+1))!=null)throw new IllegalArgumentException("Invalid related-file snapshot");
        }
        return Map.copyOf(result);
    }
}
