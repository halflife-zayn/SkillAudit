package skillaudit;
import java.nio.file.*;
import java.util.*;

public final class ReviewContextTest {
 private static int checks;
 private static final List<String> errors=new ArrayList<>();
 private static void check(boolean ok,String label){checks++;if(!ok)errors.add(label);}
 private static SkillFile scan(Path doc,Map<String,ReviewState> rs)throws Exception{return new ScanService().scan(doc,rs).getFirst();}
 private static Finding target(SkillFile f){return f.findings().stream().filter(x->x.id().equals("SIDE-001")).findFirst().orElseThrow();}
 private static Map<String,ReviewState> reviewed(Path doc,Path csv)throws Exception{
  String content=new CsvReportWriter().write(List.of(scan(doc,Map.of())));
  content=content.replace(",\"\",\"\",\"\"\r\n",",valid,checked,keep\r\n");Files.writeString(csv,content);
  return new ReviewRepository().loadReviews(csv);
 }
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory("review-context-");
  try{
   Path dir=Files.createDirectories(root.resolve("skill"));Path doc=dir.resolve("SKILL.md");
   Files.createDirectories(dir.resolve("scripts"));Files.createDirectories(dir.resolve("references"));
   Path code=dir.resolve("scripts/worker.py"),ref=dir.resolve("references/policy.md");
   Files.writeString(code,"print('one')\n");Files.writeString(ref,"# Policy\nFirst edition.\n");
   Files.writeString(doc,"---\nname: context\ndescription: Inspect files when requested.\n---\nRead [policy](references/policy.md).\nRun `scripts/worker.py`.\nDelete output files.\nStop on failure.\n");
   Path csv=root.resolve("review.csv");var rs=reviewed(doc,csv);
   var unchanged=scan(doc,rs);check(ReviewRepository.reviewFor(unchanged,target(unchanged)).verdict().equals("valid"),"Unchanged related files keep review");
   Files.writeString(code,"print('two')\n");var modified=scan(doc,rs);var stale=ReviewRepository.reviewFor(modified,target(modified));
   check(stale.verdict().equals("needs_context"),"Script changes invalidate unchanged document finding");
   check(stale.reason().contains("scripts/worker.py"),"Stale review names changed script");
   rs=reviewed(doc,csv);Files.writeString(ref,"# Policy\nSecond edition.\n");modified=scan(doc,rs);stale=ReviewRepository.reviewFor(modified,target(modified));
   check(stale.verdict().equals("needs_context") && stale.reason().contains("references/policy.md"),"Reference changes explain invalidation");
   rs=reviewed(doc,csv);Files.delete(code);modified=scan(doc,rs);stale=ReviewRepository.reviewFor(modified,target(modified));
   check(stale.verdict().equals("needs_context") && stale.reason().contains("scripts/worker.py"),"Deleted script invalidates review");
   rs=reviewed(doc,csv);Files.writeString(code,"print('restored')\n");modified=scan(doc,rs);stale=ReviewRepository.reviewFor(modified,target(modified));
   check(stale.verdict().equals("needs_context"),"Newly supplied dependency invalidates review");
   rs=reviewed(doc,csv);Files.writeString(root.resolve("unrelated.txt"),"outside\n");unchanged=scan(doc,rs);
   check(ReviewRepository.reviewFor(unchanged,target(unchanged)).verdict().equals("valid"),"Unrelated file outside Skill does not invalidate review");
   String csvContent=Files.readString(csv);check(csvContent.contains("related_files"),"CSV exports related-file snapshot");
   Files.writeString(root.resolve("pom.xml"),"<project/>\n");
   Path shared=Files.createDirectories(root.resolve("shared"));Files.writeString(shared.resolve("policy.md"),"# Shared\nOne\n");
   Path variableFile=Files.createDirectories(root.resolve("tools")).resolve("worker.py");
   Files.writeString(variableFile,"first");
   String variableDoc="Run `$CODEX_HOME/tools/worker.py`.";
   Map<String,String> env=Map.of("CODEX_HOME",root.toString());
   var before=RelatedFiles.capture(dir,variableDoc,new ArrayList<>(),env);
   check(before.equals(RelatedFiles.capture(dir.toRealPath(),variableDoc,new ArrayList<>(),env)),
     "Review snapshot keys are independent of directory aliases");
   var mixed=RelatedFiles.capture(dir,variableDoc+" Read [worker](../tools/worker.py).",new ArrayList<>(),env);
   check(mixed.keySet().stream().filter(k->k.endsWith("tools/worker.py")).count()==1,
     "Variable and relative references share one snapshot identity");
   check(before.containsKey("../tools/worker.py"),"Variable target included in review snapshot");
   Files.writeString(variableFile,"second");
   var after=RelatedFiles.capture(dir,variableDoc,new ArrayList<>(),env);
   check(!Objects.equals(before.get("../tools/worker.py"),after.get("../tools/worker.py")),"Variable target changes snapshot");
   var oldVariableReview=new ReviewState("valid","checked","","same",AuditConfig.RULE_VERSION,before);
   var changedVariableReview=ReviewRepository.resolveReview(oldVariableReview,"same",after);
   check(changedVariableReview.verdict().equals("needs_context") && changedVariableReview.reason().contains("../tools/worker.py"),"Variable target change invalidates review with path");
   List<Finding> unresolvedFindings=new ArrayList<>();
   var unresolved=RelatedFiles.capture(dir,variableDoc,unresolvedFindings,Map.of());
   check(unresolved.containsKey("!coverage") && unresolvedFindings.stream().anyMatch(f->f.evidence().contains("$CODEX_HOME")),"Unverified variable prevents silent review reuse");
   var unresolvedReview=new ReviewState("valid","checked","","same",AuditConfig.RULE_VERSION,unresolved);
   check(ReviewRepository.resolveReview(unresolvedReview,"same",unresolved).verdict().equals("needs_context"),"Incomplete variable snapshot cannot retain valid verdict");
   Files.writeString(doc,Files.readString(doc)+"Read [shared](../shared/policy.md).\n");
   rs=reviewed(doc,csv);Files.writeString(shared.resolve("policy.md"),"# Shared\nTwo\n");modified=scan(doc,rs);stale=ReviewRepository.reviewFor(modified,target(modified));
   check(stale.verdict().equals("needs_context") && stale.reason().contains("../shared/policy.md"),"Repository-local reference outside Skill invalidates review");
   rs=reviewed(doc,csv);Files.writeString(dir.resolve("scripts/new.py"),"print('new')\n");modified=scan(doc,rs);
   check(ReviewRepository.reviewFor(modified,target(modified)).verdict().equals("needs_context"),"New sibling source invalidates conservative snapshot");
   rs=reviewed(doc,csv);Files.writeString(dir.resolve("scripts/oversize.py"),"x".repeat(1_000_001));modified=scan(doc,rs);stale=ReviewRepository.reviewFor(modified,target(modified));
   check(stale.verdict().equals("needs_context") && modified.findings().stream().anyMatch(f->f.id().equals("SCAN-REVIEW-CONTEXT")),"Snapshot read limits are disclosed and prevent reuse");
   check(modified.findings().stream().anyMatch(f->f.id().equals("SCAN-REVIEW-CONTEXT") && f.evidence().contains("oversize.py") && f.evidence().contains("1000001")),"Snapshot diagnostic identifies oversized file and size");
   var oldReview=new ReviewState("valid","legacy","",modified.documentHash(),AuditConfig.RULE_VERSION);
   var legacyResult=new SkillFile(modified.path(),modified.findings(),Map.of(ReviewRepository.reviewKey(modified.path(),target(modified).id(),target(modified).evidence()),oldReview),modified.documentHash(),modified.relatedFiles());
   check(ReviewRepository.reviewFor(legacyResult,target(legacyResult)).verdict().equals("needs_context"),"Older review without related files requires reconfirmation");
   check(RelatedFiles.decode(RelatedFiles.encode(Map.of("中文/space name.py","hash"))).equals(Map.of("中文/space name.py","hash")),"Snapshot encoding preserves Unicode and spaces");
   Files.writeString(doc,Files.readString(doc)+"Read [patterns](assets/*.md).\n");
   check(!new ScanService().scan(doc,Map.of()).isEmpty(),"Glob documentation does not become a Windows filesystem exception");
   modified=scan(doc,rs);
   String firstExport=new CsvReportWriter().write(List.of(modified));Files.writeString(csv,firstExport);
   var roundTrip=scan(doc,new ReviewRepository().loadReviews(csv));String secondExport=new CsvReportWriter().write(List.of(roundTrip));
   check(firstExport.equals(secondExport),"Incomplete-context re-export does not repeat pending explanation");
   if(!errors.isEmpty())throw new AssertionError(String.join("\n",errors));
   System.out.println("Review context checks passed: "+checks);
  }finally{try(var files=Files.walk(root)){for(Path f:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(f);}}
 }
}
