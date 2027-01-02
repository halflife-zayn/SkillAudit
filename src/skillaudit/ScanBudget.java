package skillaudit;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

/** One bounded scan on the current worker thread. Standalone rule tests remain unbounded here. */
final class ScanBudget implements AutoCloseable {
    private static final ThreadLocal<ScanBudget> ACTIVE = new ThreadLocal<>();
    static final long DEFAULT_BYTES = 128L * 1024 * 1024;
    static final int DEFAULT_ENTRIES = 100_000;
    private long remainingBytes;
    private int remainingEntries;
    private String exhausted = "";
    private final Set<Path> inputs = new LinkedHashSet<>();
    ScanBudget(long bytes, int entries) { remainingBytes = bytes; remainingEntries = entries; ACTIVE.set(this); }
    static boolean visit(Path file) {
        ScanBudget b = ACTIVE.get();
        if (b == null) return true;
        if (b.remainingEntries <= 0) { b.exhausted = "total directory-entry limit reached at " + file; return false; }
        b.remainingEntries--;
        return true;
    }
    static void read(Path file, long bytes) throws IOException {
        ScanBudget b = ACTIVE.get();
        if (b == null) return;
        b.inputs.add(file.toAbsolutePath().normalize());
        if (bytes > b.remainingBytes) {
            b.exhausted = "total read-byte limit reached at " + file + "; requested=" + bytes + ", remaining=" + b.remainingBytes;
            throw new IOException(b.exhausted);
        }
        b.remainingBytes -= bytes;
    }
    void beginSkill() { inputs.clear(); }
    Set<Path> inputs() { return Set.copyOf(inputs); }
    boolean exhausted() { return !exhausted.isEmpty(); }
    String reason() { return exhausted; }
    @Override public void close() { ACTIVE.remove(); }
}
