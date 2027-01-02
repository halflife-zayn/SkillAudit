package skillaudit;

import java.util.*;

/** Exact main-document duplicates only. Shared hashes do not imply identical packaged code. */
final class SampleInventory {
    private SampleInventory() {}
    static String json(List<SkillFile> results) {
        Map<String, List<String>> groups = new TreeMap<>();
        int unhashed = 0;
        for (SkillFile result : results) {
            if (result.documentHash().isBlank()) { unhashed++; continue; }
            groups.computeIfAbsent(result.documentHash(), ignored -> new ArrayList<>()).add(result.path().toString());
        }
        int duplicates = groups.values().stream().mapToInt(paths -> paths.size() - 1).sum();
        StringBuilder json = new StringBuilder("{\"unique_document_hashes\":" + groups.size()
            + ",\"duplicate_documents\":" + duplicates + ",\"unhashed_records\":" + unhashed + ",\"duplicate_groups\":[");
        boolean first = true;
        for (List<String> paths : groups.values()) {
            if (paths.size() < 2) continue;
            if (!first) json.append(',');
            first = false;
            json.append('[');
            for (int i = 0; i < paths.size(); i++) {
                if (i > 0) json.append(',');
                json.append(TextFormats.json(paths.get(i)));
            }
            json.append(']');
        }
        return json.append("]}").toString();
    }
}
