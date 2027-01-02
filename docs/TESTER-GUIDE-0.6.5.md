# SkillAudit 0.6.5 用户测试说明

## 启动与自检

需要 Java 21 或更高版本。完整解压后双击 Windows 启动图形界面.cmd。其他桌面系统可运行 `java -jar skill-audit.jar`。

CLI 自检使用以下命令。JAR 默认入口是 GUI。

```shell
java -cp skill-audit.jar SkillAudit --self-test
```

普通使用不需要 Python 或 API key，源码构建需要 JDK 21。只用扫描器读取样例，不要把危险样例安装为工作 Skill，也不要执行其中的命令。

## 随包样例

| 选择的目录 | 预期 |
| --- | --- |
| examples/safe-skill | 风险列表为空，没有 FLOW-001 |
| examples/agent-threat-demos/safe-controls | 风险列表为空 |
| examples/agent-threat-demos/instruction-signals | 风险列表为空，INFO 保留 8 条示例信号 |
| examples/agent-threat-demos/reference-injection | 风险列表为空，INFO 保留引用文件中的危险信号 |
| examples/unsafe-skill | 6 条风险，其中 4 条 HIGH/CRITICAL，危险指令仍被发现 |
| examples/implementation-check/mismatch | 2 条风险，其中 1 条 HIGH，缺失脚本是故意的，不要补文件 |
| examples/implementation-check/aligned | 无风险记录，有 INFO 能力线索，不能据此证明脚本成功运行 |

## 复核与关联文件变化

选中记录后填写结论和依据，应用，再导出 CSV 保存。重新扫描同一目录并导入 CSV，未变化的已覆盖文件应能沿用结论。

在自己建立的脱敏测试 Skill 中，保留主 SKILL.md，修改 scripts/ 下的脚本或 references/ 下的文档，再重新扫描并导入上次 CSV。原结论应显示待确认，理由中应列出变化路径。不要修改随包危险命令或运行它们。

关联摘要采用 Skill 级别的保守比较，没有逐条推导真实代码依赖，也没有实时文件监控。文件变化后必须主动重扫。出现 SCAN-REVIEW-CONTEXT 时，查看范围限制，不能自动沿用已确认的结论。

旧版 CSV 可读取，版本或关联摘要字段变化后需重新确认。复核仍不会自动保存。项目移动后旧绝对路径的复核键可能无法匹配。

## 本轮重点

同一行多个代码调用在证据中显示各自的 call 行列位置，列位置以 1 起始的 Java 字符索引表示。位置区分不证明调用可达或敏感数据实际流入该调用。

10 条已复查路径误报现有正反测试。真正必需的本地文件仍检查，34 条嵌套包内缺失、外层有候选的引用继续保留。不要仅为减少告警放宽包边界。

Markdown 报告默认折叠 INFO，JSON 和 CSV 保留全部记录。完整变化和限制见 docs/REVIEW-CONTEXT-0.6.5.md。

源码包运行 scripts/test.ps1，包含 EvidencePresentationTest、PathFeedbackTest、ReviewContextTest。符号链接夹具在本机跳过，其他系统与远程 CI 尚未独立验收。

## 反馈

记录版本、Java 版本、系统、操作步骤、规则编号、脱敏原文和预期判断。CSV、JSON 可能包含源码片段、本机路径和关联文件名，发送前检查。工具没有独立盲测准确率，INFO 和无告警都不能证明安全。
