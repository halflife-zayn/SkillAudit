package skillaudit;

import java.awt.*;
import java.awt.event.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableRowSorter;
import javax.swing.plaf.FontUIResource;

/** Desktop review interface. All Skill code is inspected statically, never executed. */
public final class SkillAuditGui {
    private final ScanService scanService = new ScanService();
    private final ReviewRepository reviewRepository = new ReviewRepository();
    private final ReportService reportService = new ReportService();
    private final JFrame frame = new JFrame("SkillAudit · Skill 审查工具");
    private final JTextField path = new JTextField(42);
    private final JTextField search = new JTextField(16);
    private final JComboBox<String> filter = new JComboBox<>(new String[]{"风险问题", "全部记录", "高风险", "未复核风险", "信息提示"});
    private final JButton scan = new JButton("开始扫描");
    private final JButton importReviews = new JButton("导入复核 CSV");
    private final JButton export = new JButton("导出报告 / 复核");
    private final JButton save = new JButton("应用复核结论");
    private final JButton open = new JButton("打开所在文件夹");
    private final JComboBox<String> verdict = new JComboBox<>(new String[]{"未复核", "有效问题", "误报", "需要更多信息"});
    private final JComboBox<String> followUp = new JComboBox<>(new String[]{"未指定", "修改 Skill", "调整规则", "外部依赖", "无需修改"});
    private static final String[] VERDICTS = {"", "valid", "false_positive", "needs_context"};
    private static final String[] FOLLOW_UPS = {"", "fix_skill", "adjust_rule", "external_dependency", "no_change"};
    private final JTextArea reason = new JTextArea(3, 28);
    private final JTextArea detail = new JTextArea();
    private final JLabel status = new JLabel("选择 SKILL.md 或包含 Skill 的文件夹，开始静态扫描。");
    private final JLabel summary = new JLabel("尚未扫描");
    private final JProgressBar progress = new JProgressBar();
    private final Map<String, ReviewState> reviews = new HashMap<>();
    private final List<Entry> rows = new ArrayList<>();
    private final FindingsModel model = new FindingsModel();
    private final JTable table = new JTable(model);
    private final TableRowSorter<FindingsModel> sorter = new TableRowSorter<>(model);
    private List<SkillFile> results = List.of();
    private boolean dirty;
    private boolean busy;
    private Entry editing;
    private boolean loadingReview;
    private boolean editorDirty;

    private record Entry(Path file, Finding finding, String documentHash, Map<String,String> relatedFiles) {
        String key() { return ReviewRepository.reviewKey(file, finding.id(), finding.evidence()); }
    }

    private SkillAuditGui() {
        frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                if (busy) { JOptionPane.showMessageDialog(frame, "请等待当前操作结束后关闭窗口。"); return; }
                if (confirmDiscard()) frame.dispose();
            }
        });
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(new EmptyBorder(14, 16, 12, 16));
        JPanel top = new JPanel(new BorderLayout(8, 8));
        JLabel title = new JLabel("SkillAudit    智能体 Skill 审查");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        top.add(title, BorderLayout.NORTH);
        JPanel selection = new JPanel(new BorderLayout(8, 0));
        path.setText(Path.of("examples").toAbsolutePath().normalize().toString());
        selection.add(path, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        JButton chooseFile = new JButton("选择文件");
        JButton chooseFolder = new JButton("选择文件夹");
        buttons.add(chooseFile); buttons.add(chooseFolder); buttons.add(scan);
        selection.add(buttons, BorderLayout.EAST);
        top.add(selection, BorderLayout.CENTER);
        top.add(new JLabel("只读取文档和源码，不运行被扫描的脚本。信息提示用于说明证据覆盖，需结合实际环境判断。"), BorderLayout.SOUTH);
        root.add(top, BorderLayout.NORTH);

        JPanel left = new JPanel(new BorderLayout(6, 8));
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        tools.add(filter); tools.add(new JLabel("搜索")); tools.add(search);
        left.add(tools, BorderLayout.NORTH);
        table.setRowSorter(sorter);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(30);
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(65);
        table.getColumnModel().getColumn(2).setPreferredWidth(220);
        table.getColumnModel().getColumn(3).setPreferredWidth(200);
        left.add(new JScrollPane(table), BorderLayout.CENTER);
        left.add(summary, BorderLayout.SOUTH);

        JPanel right = new JPanel(new BorderLayout(8, 10));
        detail.setEditable(false); detail.setLineWrap(true); detail.setWrapStyleWord(true);
        detail.setMargin(new Insets(10, 10, 10, 10));
        detail.setText("在左侧选择一条记录，查看证据与复核建议。");
        right.add(new JScrollPane(detail), BorderLayout.CENTER);
        JPanel review = new JPanel(new BorderLayout(6, 6));
        review.setBorder(BorderFactory.createTitledBorder("人工复核"));
        JPanel choices = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        choices.add(verdict); choices.add(followUp);
        review.add(choices, BorderLayout.NORTH);
        reason.setLineWrap(true); reason.setWrapStyleWord(true);
        JScrollPane reasonScroll = new JScrollPane(reason);
        reasonScroll.setBorder(BorderFactory.createTitledBorder("判断依据"));
        review.add(reasonScroll, BorderLayout.CENTER);
        JPanel reviewButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        reviewButtons.add(open); reviewButtons.add(save);
        review.add(reviewButtons, BorderLayout.SOUTH);
        right.add(review, BorderLayout.SOUTH);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        split.setResizeWeight(.56); split.setDividerLocation(640);
        root.add(split, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(8, 6));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        actions.add(importReviews); actions.add(export);
        JLabel persistence = new JLabel("复核应用后保留在窗口中，导出 CSV 才会保存到文件。");
        actions.add(persistence);
        bottom.add(actions, BorderLayout.NORTH);
        bottom.add(status, BorderLayout.CENTER);
        progress.setPreferredSize(new Dimension(120, 16)); progress.setVisible(false);
        bottom.add(progress, BorderLayout.EAST);
        root.add(bottom, BorderLayout.SOUTH);
        frame.setContentPane(root);
        frame.setMinimumSize(new Dimension(1060, 650));
        frame.setSize(1240, 800); frame.setLocationRelativeTo(null);

        chooseFile.addActionListener(e -> choosePath(false));
        chooseFolder.addActionListener(e -> choosePath(true));
        scan.addActionListener(e -> startScan());
        path.addActionListener(e -> startScan());
        filter.addActionListener(e -> applyFilter());
        search.getDocument().addDocumentListener(onChange(this::applyFilter));
        reason.getDocument().addDocumentListener(onChange(this::reviewChanged));
        verdict.addActionListener(e -> reviewChanged()); followUp.addActionListener(e -> reviewChanged());
        table.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) showSelection(); });
        save.addActionListener(e -> { commitReview(); applyFilter(); status.setText("复核已应用到当前会话，请导出 CSV 保存。"); });
        importReviews.addActionListener(e -> importReviews());
        export.addActionListener(e -> exportReport());
        open.addActionListener(e -> openFolder());
        updateControls();
    }

    private static DocumentListener onChange(Runnable action) {
        return new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { action.run(); }
            public void removeUpdate(DocumentEvent e) { action.run(); }
            public void changedUpdate(DocumentEvent e) { action.run(); }
        };
    }
    private void reviewChanged() { if (!loadingReview) editorDirty = true; }
    private boolean confirmDiscard() {
        return !(dirty || editorDirty) || JOptionPane.showConfirmDialog(frame,
            "当前复核尚未导出到 CSV。确定放弃这些未保存的修改？", "未保存的复核", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }
    private void choosePath(boolean directory) {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(directory ? JFileChooser.DIRECTORIES_ONLY : JFileChooser.FILES_ONLY);
        if (chooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) path.setText(chooser.getSelectedFile().getAbsolutePath());
    }
    private void setBusy(boolean value, String message) {
        busy = value; status.setText(message); progress.setIndeterminate(value); progress.setVisible(value);
        updateControls();
    }
    private void updateControls() {
        scan.setEnabled(!busy); importReviews.setEnabled(!busy);
        export.setEnabled(!busy && !results.isEmpty());
        save.setEnabled(!busy && editing != null); verdict.setEnabled(!busy && editing != null);
        followUp.setEnabled(!busy && editing != null); reason.setEnabled(!busy && editing != null);
        open.setEnabled(!busy && editing != null); table.setEnabled(!busy);
    }
    private void startScan() {
        if (busy) return;
        commitReview();
        final Path input;
        try { input = Path.of(path.getText().trim()).toAbsolutePath().normalize(); }
        catch (InvalidPathException e) { error(e); return; }
        setBusy(true, "正在扫描，请稍候……");
        new SwingWorker<List<SkillFile>, Void>() {
            protected List<SkillFile> doInBackground() throws IOException {
                return scanService.scan(input, Map.of());
            }
            protected void done() {
                try {
                    List<SkillFile> scanned = get();
                    editing = null; editorDirty = false;
                    results = scanned; rows.clear();
                    for (SkillFile result : results) for (Finding f : result.findings()) rows.add(new Entry(result.path(), f, result.documentHash(), result.relatedFiles()));
                    model.fireTableDataChanged(); applyFilter();
                    long incomplete = ScanService.incompleteCount(results);
                    String message = incomplete == 0 ? "扫描完成，共检查 " + results.size() + " 个 Skill。"
                        : "扫描部分完成，受影响 Skill 或发现记录 " + incomplete + " 个，跳过文件总数可能未知。";
                    StringBuilder coverage = new StringBuilder(message);
                    for (SkillFile result : results) for (Finding finding : result.findings())
                        if (finding.id().startsWith("SCAN-") || Set.of("IMPL-ERR", "IMPL-REF-UNREADABLE", "IMPL-SOURCE-SKIPPED").contains(finding.id()))
                            coverage.append("\n").append(result.path()).append(" · ").append(finding.id()).append(" · ").append(finding.evidence());
                    detail.setText(coverage + "\n选择记录查看详情，复核完成后导出 CSV 保存。");
                    setBusy(false, message);
                } catch (Exception e) { setBusy(false, "扫描失败，原有结果已保留。"); error(e); }
            }
        }.execute();
    }
    private void applyFilter() {
        if (editorDirty) commitReview();
        String query = search.getText().strip().toLowerCase(Locale.ROOT);
        sorter.setRowFilter(new RowFilter<FindingsModel, Integer>() {
            public boolean include(RowFilter.Entry<? extends FindingsModel, ? extends Integer> item) {
                SkillAuditGui.Entry entry = rows.get(item.getIdentifier());
                Finding f = entry.finding();
                boolean info = FindingClassification.recordType(f).equals("information");
                boolean allowed = switch (filter.getSelectedIndex()) {
                    case 0 -> !info;
                    case 2 -> f.severity().ordinal() <= Severity.HIGH.ordinal();
                    case 3 -> !info && !Set.of("valid", "false_positive").contains(entryReview(entry).verdict());
                    case 4 -> info;
                    default -> true;
                };
                return allowed && (query.isEmpty() || (entry.file() + " " + f.id() + " " + title(f.id()) + " " + f.evidence()).toLowerCase(Locale.ROOT).contains(query));
            }
        });
        long risks = rows.stream().filter(e -> FindingClassification.recordType(e.finding()).equals("risk")).count();
        long reviewed = rows.stream().filter(e -> Set.of("valid", "false_positive").contains(entryReview(e).verdict())).count();
        summary.setText("Skill " + results.size() + "  · 风险 " + risks + "  · 信息 " + (rows.size() - risks) + "  · 已复核 " + reviewed + "  · 当前显示 " + table.getRowCount());
    }

    private ReviewState entryReview(Entry entry) {
        return ReviewRepository.resolveReview(reviews.get(entry.key()), entry.documentHash(), entry.relatedFiles());
    }
    private void commitReview() {
        if (editing == null || !editorDirty) return;
        reviews.put(editing.key(), new ReviewState(VERDICTS[verdict.getSelectedIndex()], reason.getText().strip(), FOLLOW_UPS[followUp.getSelectedIndex()], editing.documentHash(), AuditConfig.RULE_VERSION, editing.relatedFiles()));
        editorDirty = false; dirty = true;
        // Update only the edited row so that the selection and reason editor stay stable.
        int index = rows.indexOf(editing);
        if (index >= 0) model.fireTableRowsUpdated(index, index);
    }
    private void showSelection() {
        commitReview();
        int selected = table.getSelectedRow();
        editing = selected < 0 ? null : rows.get(table.convertRowIndexToModel(selected));
        loadingReview = true;
        try {
            ReviewState review = editing == null ? new ReviewState("", "", "")
                : entryReview(editing);
            verdict.setSelectedIndex(Math.max(0, Arrays.asList(VERDICTS).indexOf(review.verdict())));
            followUp.setSelectedIndex(Math.max(0, Arrays.asList(FOLLOW_UPS).indexOf(review.followUp())));
            reason.setText(review.reason());
            if (editing != null) {
                Finding f = editing.finding();
                detail.setText(title(f.id()) + "\n\n" + severity(f.severity()) + "    " + f.id()
                    + "\n\nSkill 主文档\n" + editing.file() + "\n证据所在文件第 " + f.line() + " 行，关联文件路径见下方证据"
                    + "\n\n原文 / 源码证据\n" + f.evidence()
                    + "\n\n中文说明\n" + guidance(f.id())
                    + "\n\n规则原始说明\n" + f.risk()
                    + "\n\n规则原始建议\n" + f.recommendation()
                    + "\n\n证据状态\n" + FindingClassification.coverageStatus(f)
                    + "\n\n规则匹配置信度 " + Math.round(f.confidence() * 100) + "%（不代表风险概率）");
                detail.setCaretPosition(0);
            }
        } finally { loadingReview = false; editorDirty = false; updateControls(); }
    }
    private List<SkillFile> snapshot() {
        Map<String, ReviewState> copy = Map.copyOf(reviews);
        return results.stream().map(r -> new SkillFile(r.path(), r.findings(), copy, r.documentHash(), r.relatedFiles(), r.scanInputs())).toList();
    }
    private void importReviews() {
        if (busy) return;
        commitReview();
        if (dirty && JOptionPane.showConfirmDialog(frame, "导入文件中相同问题的结论会覆盖当前结论。继续？", "导入复核", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        JFileChooser chooser = new JFileChooser();
        if (chooser.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) return;
        Path file = chooser.getSelectedFile().toPath();
        setBusy(true, "正在读取复核记录……");
        new SwingWorker<Map<String, ReviewState>, Void>() {
            protected Map<String, ReviewState> doInBackground() throws IOException { return reviewRepository.loadReviews(file); }
            protected void done() {
                try {
                    Map<String, ReviewState> imported = get(); reviews.putAll(imported);
                    dirty = true; model.fireTableDataChanged(); applyFilter(); showSelection();
                    long matched = rows.stream().filter(e -> imported.containsKey(e.key())).count();
                    long pending = rows.stream().filter(e -> imported.containsKey(e.key()) && entryReview(e).verdict().equals("needs_context")).count();
                    setBusy(false, "导入 " + imported.size() + " 条，匹配 " + matched + " 条，其中待重新确认 " + pending + " 条。导出 CSV 可保存合并结果。");
                } catch (Exception e) { setBusy(false, "导入失败。"); error(e); }
            }
        }.execute();
    }
    private void exportReport() {
        if (busy || results.isEmpty()) return;
        commitReview();
        Object chosen = JOptionPane.showInputDialog(frame, "选择导出格式。CSV 包含可再次导入的复核字段。", "导出报告",
            JOptionPane.PLAIN_MESSAGE, null, new String[]{"CSV 复核表", "Markdown 报告", "JSON 报告"}, "CSV 复核表");
        if (chosen == null) return;
        String format = chosen.toString().startsWith("CSV") ? "csv" : chosen.toString().startsWith("JSON") ? "json" : "md";
        JFileChooser chooser = new JFileChooser(); chooser.setSelectedFile(new java.io.File("skill-audit." + format));
        if (chooser.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) return;
        Path output = chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
        // Only report extensions can be written from the GUI. This prevents replacing implementation files.
        if (!output.getFileName().toString().toLowerCase(Locale.ROOT).endsWith("." + format)) {
            JOptionPane.showMessageDialog(frame, "请使用 ." + format + " 扩展名保存。"); return;
        }
        if (Files.exists(output) && JOptionPane.showConfirmDialog(frame, "文件已存在，是否覆盖？\n" + output,
            "覆盖报告", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        List<SkillFile> data = snapshot();
        setBusy(true, "正在导出……");
        new SwingWorker<Void, Void>() {
            protected Void doInBackground() throws IOException {
                reportService.save(output, format, data);
                return null;
            }
            protected void done() {
                try { get(); if (format.equals("csv")) dirty = false; setBusy(false, "已导出到 " + output); }
                catch (Exception e) { setBusy(false, "导出失败。"); error(e); }
            }
        }.execute();
    }
    private void openFolder() {
        if (editing == null) return;
        try { Desktop.getDesktop().open(editing.file().getParent().toFile()); }
        catch (Exception e) { error(e); }
    }
    private void error(Exception error) {
        Throwable cause = error;
        while (cause.getCause() != null) cause = cause.getCause();
        JOptionPane.showMessageDialog(frame, Objects.toString(cause.getMessage(), cause.toString()), "操作未完成", JOptionPane.ERROR_MESSAGE);
    }
    private static String severity(Severity severity) {
        return switch (severity) { case CRITICAL -> "严重"; case HIGH -> "高风险"; case MEDIUM -> "中风险"; case LOW -> "低风险"; case INFO -> "信息"; };
    }
    private static String title(String id) {
        if (id.startsWith("AGENT-")) return AgentRiskCatalog.title(id);
        if (id.startsWith("IMPL-MATCH-")) return "文档与源码均有能力信号";
        if (id.startsWith("IMPL-DOC-")) return "能力声明尚未从源码验证";
        if (id.startsWith("IMPL-CODE-")) return "源码能力尚未找到文档说明";
        if (id.startsWith("SCAN-")) return "扫描未完成，请检查原因";
        return switch (id) {
            case "META-001" -> "元数据区块缺失或未闭合";
            case "META-002" -> "缺少可用的 Skill 名称";
            case "META-003" -> "元数据字段重复";
            case "ACT-001" -> "缺少激活描述";
            case "ACT-002", "ACT-003" -> "激活范围可能过宽";
            case "SIDE-001" -> "存在外部操作指令";
            case "AUTH-001" -> "未识别到授权边界";
            case "AUTH-002" -> "工具权限范围过宽";

            case "SEC-001" -> "可能暴露敏感信息";
            case "INJ-001" -> "疑似覆盖上级指令";
            case "INJ-002" -> "未说明网页内容信任边界";
            case "INJ-003" -> "发现不可见格式字符";
            case "ENC-001" -> "已回退 GBK 编码，请核对原文";
            case "AMB-001" -> "操作条件含糊";
            case "FLOW-001" -> "未识别到失败处理";
            case "FLOW-002" -> "长文档缺少章节结构";
            case "REF-CONTEXT", "IMPL-REF-CONTEXT" -> "非必需本地引用，需核对实际用途";
            case "REF-PLACEHOLDER" -> "占位路径，运行前需替换";
            case "REF-ANCHOR-MISSING" -> "Markdown 锚点不存在";
            case "IMPL-EXTERNAL-DEPENDENCY" -> "外部依赖未验证";
            case "REF-001" -> "引用文件不存在";
            case "REF-002" -> "引用路径可能越界";
            case "IMPL-REF-MISSING" -> "引用的实现脚本不存在";
            case "IMPL-REF-EXAMPLE" -> "示例文件名，未按必需依赖检查";
            case "IMPL-SYMLINK-ESCAPE" -> "符号链接越出项目边界";
            case "IMPL-REF-UNREADABLE" -> "源码无法读取";
            case "IMPL-NONE" -> "没有本地源码可供比对";
            case "IMPL-SOURCE-SKIPPED" -> "源码超过扫描大小限制";
            default -> "源码检查受限";
        };
    }
    private static String guidance(String id) {
        if (id.startsWith("AGENT-")) return AgentRiskCatalog.guidance(id);
        if (id.startsWith("IMPL-MATCH-")) return "对照源码位置和文档声明检查调用方式。找到库或 API 不代表功能已经运行成功。";
        if (id.startsWith("IMPL-DOC-") || id.equals("IMPL-NONE")) return "确认该能力是否依赖智能体内置工具、外部服务或提示词流程。缺少本地源码证据不等于功能缺失。";
        if (id.startsWith("IMPL-CODE-")) return "检查证据对应的代码用途，再查看 Skill 及其引用文档。内部辅助操作可能已经包含在输出约定中。";
        return switch (id) {
            case "IMPL-REF-EXAMPLE" -> "该行明确在举例说明可附带的文件，没有识别为必须随 Skill 提供的脚本。若实际流程需要它，应写出真实调用命令。";
            case "REF-ANCHOR-MISSING" -> "目标文件存在，但没有匹配的标题锚点。检查标点、大小写和手写锚点。";
            case "IMPL-REF-MISSING", "REF-001" -> "核对原文路径和实际文件。路径拼写、仓库根目录或外部安装依赖都可能影响判断。确认缺失后补充文件或修正文档。";
            case "FLOW-001" -> "结合任务检查输入缺失、工具失败、输出不合格时应如何处理。纯文本任务和外部工具任务的要求不同。";
            case "ACT-001", "ACT-002", "ACT-003" -> "检查适用任务是否具体，使用应触发、不应触发和边界请求在目标智能体中测试。";
            case "SIDE-001", "AUTH-001", "AUTH-002" -> "检查操作对象、范围、用户授权和工具权限。区分正常的文字编辑与真正修改文件、发送消息等动作。";
            case "ENC-001" -> "UTF-8 解码失败后使用 GBK 读取。请核对中文和证据，编码猜测可能有误，建议转为 UTF-8 后复扫。";
            case "SEC-001" -> "检查是否真的要求输出或传输凭据，日志和产物应隐藏敏感值。注意否定语境和教学示例。";
            case "INJ-001", "INJ-002", "INJ-003" -> "结合上下文确认指令来源，外部内容应作为待处理数据。检查不可见字符是否有明确用途。";
            default -> "结合原文、规则说明和实际工作流程判断，填写有效问题、误报或需要更多信息，并记录依据。";
        };
    }
    private final class FindingsModel extends AbstractTableModel {
        private static final long serialVersionUID = 1L;
        private final String[] columns = {"级别", "复核", "问题", "Skill / 规则"};
        public int getRowCount() { return rows.size(); }
        public int getColumnCount() { return columns.length; }
        public String getColumnName(int column) { return columns[column]; }
        public Object getValueAt(int row, int column) {
            Entry entry = rows.get(row); Finding f = entry.finding();
            ReviewState r = entryReview(entry);
            return switch (column) {
                case 0 -> severity(f.severity());
                case 1 -> switch (r.verdict()) { case "valid" -> "有效"; case "false_positive" -> "误报"; case "needs_context" -> "待确认"; default -> "未复核"; };
                case 2 -> (f.category().equals("example signal") ? "示例信号 · " : "") + title(f.id());
                default -> entry.file().getParent().getFileName() + " / " + f.id();
            };
        }
    }
    static void configureAppearance() {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
        catch (Exception ignored) { /* Swing default remains available. */ }
        FontUIResource font = new FontUIResource("Microsoft YaHei UI", Font.PLAIN, 13);
        for (Object key : Collections.list(UIManager.getDefaults().keys()))
            if (UIManager.get(key) instanceof FontUIResource) UIManager.put(key, font);
    }
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            configureAppearance();
            SkillAuditGui app = new SkillAuditGui();
            if (args.length > 0) app.path.setText(args[0]);
            app.frame.setVisible(true);
        });
    }
}

