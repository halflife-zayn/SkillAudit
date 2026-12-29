package skillaudit;

import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** 有界读取、内容摘要与报告安全写入。 */
final class AuditFiles {
    private AuditFiles() {}
    static void ensureOutputDoesNotOverwriteSkill(Path output, List<Path> skills) throws IOException {
        Path normalizedOutput = output.toAbsolutePath().normalize();
        for (Path skill : skills) {
            Path normalizedSkill = skill.toAbsolutePath().normalize();
            boolean samePath = normalizedOutput.equals(normalizedSkill);
            boolean sameFile = Files.exists(normalizedOutput) && Files.exists(normalizedSkill)
                && Files.isSameFile(normalizedOutput, normalizedSkill);
            if (samePath || sameFile)
                throw new IllegalArgumentException("Report output would overwrite an audited SKILL.md: " + skill);
        }
    }

    static String readBounded(Path file, int limit) throws IOException {
        byte[] bytes;
        try (var stream = Files.newInputStream(file)) { bytes = stream.readNBytes(limit + 1); }
        if (bytes.length > limit) throw new IOException("Read limit exceeded: " + limit + " bytes");
        return java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
    }

    static String documentHash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    static void writeReport(Path output, String report) throws IOException {
        Path absolute = output.toAbsolutePath().normalize();
        Files.createDirectories(absolute.getParent());
        Path temporary = Files.createTempFile(absolute.getParent(), ".skillaudit-", ".tmp");
        try {
            Files.writeString(temporary, report);
            try { Files.move(temporary, absolute, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException error) { Files.move(temporary, absolute, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temporary); }
    }
}
