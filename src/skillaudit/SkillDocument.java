package skillaudit;

import java.nio.file.*;
import java.util.*;

/** 供规则共享的文档输入，统一 BOM 和基础路径。 */
record SkillDocument(String text, Path baseDir) {
    SkillDocument {
        Objects.requireNonNull(text);
        baseDir = baseDir.toAbsolutePath().normalize();
        if (text.startsWith("\uFEFF")) text = text.substring(1);
    }
}
