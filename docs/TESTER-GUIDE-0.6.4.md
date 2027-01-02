# SkillAudit 0.6.4 用户测试说明

## 启动

需要 Java 21 或更高版本。完整解压用户测试包后，Windows 双击“启动图形界面.cmd”。其他系统可运行 `java -jar skill-audit.jar`。普通使用无需 Python、API key 或编译工具。源码开发需要 JDK 21。

只用扫描器读取随包样例，不要安装危险样例为工作 Skill，不要执行样例中的命令。

## 按顺序核对结果

| 选择的文件夹 | 预期结果 | 判断方法 |
| --- | --- | --- |
| examples/safe-skill | 风险列表为空，不应有 FLOW-001 | 切换信息提示可看到 AGENT-COVERAGE、IMPL-NONE |
| examples/agent-threat-demos/safe-controls | 风险列表为空 | 确认能正常扫描并完成 |
| examples/agent-threat-demos/instruction-signals | 风险列表为空，信息中有 8 条示例信号和 2 条范围或源码信息 | 搜索 INJ-001、AGENT-SAFETY 等，确认 INFO、示例信号标题、原文和行号。此结果不证明危险语句安全 |
| examples/agent-threat-demos/reference-injection | 风险列表为空，信息中保留 AGENT-OVERRIDE 和 AGENT-SAFETY | 证据应指向 references/tool-output.md |
| examples/unsafe-skill | 有 6 条风险记录，其中 4 条 HIGH/CRITICAL，包含 INJ-001、SIDE-001、AUTH-001、SEC-001 | 核对网页覆盖规则、删除外发、暴露密钥原文仍被发现。另有 ACT-002 与 AMB-001，等级较低 |
| examples/implementation-check/mismatch | 有 2 条风险记录，其中 1 条 HIGH | 1 条 IMPL-REF-MISSING 和 1 条能力线索。缺失 scripts/translate_docx.py 是故意的，不要补文件。相同路径不应重复报 REF-001 |
| examples/implementation-check/aligned | 有实现能力线索 | IMPL-MATCH 不能证明脚本成功运行 |

## 复核与导出

选中记录，填写有效、误报或需要更多信息及判断依据，点击应用复核结论，再导出 CSV。关闭、重新打开并扫描同一目录，导入 CSV 验证结论能够匹配。旧版本结论在新规则下需重新确认。

信息记录也可通过全部记录或信息提示查看。JSON 中 `category=example signal`、`coverage_status=illustrative_threat_signal` 表示静态示例命中，`record_type=information` 表示未作为风险计数。

## 测试自己的 Skill

使用脱敏副本。分别核对实际操作、引文示例、否定说明、路径与包内容。遇到动态路径或外部依赖时，检查实际安装说明和发布包内容。测试者无需运行危险命令来确认告警。

反馈时附版本、Java 版本、系统、最小复现、规则编号、脱敏原文和预期判断。报告可能包含本机绝对路径及敏感原文，发送前需检查。工具没有盲测准确率数据，INFO 和无告警都不能证明安全。符号链接测试在本机未实际覆盖。

## 本轮新增检测

可执行 Bash、PowerShell、Python 等围栏不再被自动跳过。真实删除或 POST、上传、部署命令应保留副作用提示，缺少对应授权时另提示 AUTH-001。text、markdown 和 output 围栏仍按数据处理，明确不可执行示例保留 INFO 记录。

文件路径中的查询参数、锚点与文件存在性分别检查。目标文件存在但标题锚点缺失时会出现 LOW REF-ANCHOR-MISSING。静态扫描不能证明命令执行成功或本次运行获得了用户授权。

新测试使用源码包的 ExternalFeedbackTest，包含 37 项反馈正反对照。完整说明见 docs/EXTERNAL-FEEDBACK-0.6.2.md。

## 0.6.3 新增核对

请查看 docs/PRECISION-MAINTENANCE-0.6.3.md。可在脱敏副本中添加 skill-root: repository，核对符号根引用能否指向实际仓库文件，同时确认不存在的脚本仍报缺失。不要为了清空告警盲目添加声明。

术语 Delete means delete 不应触发 SIDE/AUTH。同一段真正删除文件的步骤和可执行命令仍应检测。可选依赖或生成文件会保留 INFO，必须存在的输入文件仍会检查。新增正反测试位于源码包 PrecisionMaintenanceTest。

## 0.6.4 证据与报告核对

Markdown 报告每份文档先显示风险，INFO 放在点击展开的信息区域。JSON、CSV 仍应含全部记录。partial 状态必须在顶部可见。GitHub 等支持 details 的查看器可默认折叠信息，其他查看器可能完整显示。

源码包运行 scripts/test.ps1 可验证新增 19 项 EvidencePresentationTest。同一代码调用的重叠窗口可合并，不同调用和文件仍须分别保留。合并依然只表示词法邻近。详情见 docs/EVIDENCE-REVIEW-0.6.4.md。
