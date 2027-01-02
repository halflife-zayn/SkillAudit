# SkillAudit

当前规则版本为 1.0。此版本按 Windows 环境验收，历史修订参见 [0.6.5 修订说明](docs/REVIEW-CONTEXT-0.6.5.md)。

项目内共享源码仅执行部分引用和能力检查，危险检测未覆盖时会输出 `SCAN-THREAT-SHARED` 并标记扫描不完整。复核 CSV 超过导入上限时会拒绝导出，避免生成无法恢复的存档。请把报告保存到扫描输入目录之外。

基于 Java 21 的智能体 Skill 静态审查工具，提供命令行与 Swing 桌面界面。检查 SKILL.md 指令、本地引用及文档与源码的能力线索，支持人工复核和 CSV、JSON、Markdown 报告。

扫描时只读取文档和源码，不执行被扫描的脚本。记录需要结合上下文复核，缺少告警不能证明 Skill 安全。

## 快速使用

需要 JDK 21 或更高版本。发布目录只附带七个小型演示 Skill，不包含开发目录中的第三方集合与个人报告。Windows 双击“启动图形界面.cmd”会编译并启动。也可在 PowerShell 中运行以下命令。

```powershell
.\scripts\build.ps1
java -jar .\dist\skill-audit.jar
java -cp .\dist\skill-audit.jar SkillAudit .\examples
java -cp .\dist\skill-audit.jar SkillAudit .\examples --format json --out .\reports\audit.json
java -cp .\dist\skill-audit.jar SkillAudit .\examples --format csv --out .\reports\review.csv
```

macOS/Linux 执行 `sh scripts/build.sh` 后，使用相同的 java 命令启动。已经取得桌面 ZIP 的使用者只需要 Java 21，解压后按包内说明运行。

## 桌面复核

选择 SKILL.md 或 Skill 文件夹后开始扫描，点击结果查看原文和源码证据。选择有效问题、误报或需要更多信息，写明理由并应用，最后导出 CSV 保存。可再次导入 CSV 复用历史结论。

CSV 保存主文档摘要、规则版本和有界关联文件摘要。重扫后，文档、已覆盖脚本或参考资料变化时，原结论保留为待确认，并列出变化文件。旧 CSV 缺少摘要字段时也需重新确认。“未复核风险”包含待确认记录。复核尚未自动保存，也没有实时文件监控。

扫描部分完成时，在信息提示中查看 SCAN-* 记录。主文档默认每份限 2 MiB，批次限 32 MiB，复核 CSV 限 16 MiB。CLI 会先保存可用报告，再以退出码 3 结束。完整严格扫描有 HIGH/CRITICAL 时返回 2，普通错误返回 1，完整普通扫描返回 0。

## 项目结构

```text
src/skillaudit/
  SkillAudit.java                 命令行入口
  SkillAuditGui.java              桌面界面
  AuditEngine.java                规则组合
  AuditRule.java                  规则接口
  DocumentRule.java               文档规则
  ReferenceRule.java              引用规则
  ImplementationRule.java         文档与源码比对
  AgentThreatRule.java            智能体危险规则
  AgentRiskCatalog.java           中英文规则目录
  ThreatInputReader.java          有界本地输入读取
  ReferenceContext.java           示例与实际依赖分类
  ScanService.java                批量扫描服务
  ReviewRepository.java           复核存储与失效检查
  ReportService.java               报告服务
  ReportWriter.java                输出接口
  *ReportWriter.java               三种报告格式
  Finding.java、ReviewState.java等  数据模型与辅助类
tests/skillaudit/                  独立回归测试
scripts/                          编译与测试脚本
docs/                             架构、使用与复核说明
examples/                         演示 Skill
SkillAudit.java                    兼容主类名的启动转发
SkillAuditGui.java                 桌面启动转发
```

详细类关系、接口扩展方式和面向对象设计说明见 [架构说明](docs/ARCHITECTURE.md)。多文件项目需要整体编译，原来的 `java SkillAudit.java` 单文件运行方式已改为构建后运行 JAR。

## 测试

```powershell
.\scripts\test.ps1
java -cp ".\dist\skill-audit.jar;.\build\tests" skillaudit.SkillAuditGuiSmokeTest
```

测试脚本执行内置自检和规则、路径、复核及覆盖范围回归。符号链接测试取决于本机权限，不能执行时会明确显示跳过。GUI 测试打开真实窗口，需要桌面会话。Linux/macOS 构建脚本已提供，尚未完成独立平台验收。

## 功能与限制

支持元数据、触发范围、副作用、授权、凭据暴露指令、提示注入线索、Unicode 隐藏字符、失败路径、本地引用、脚本缺失和源码能力信号检查。实现比较仍依赖静态词法，不能证明函数可达、运行成功或输出符合文档承诺。

规则版本改变后旧版复核需重新确认。旧 CSV 缺少可逆编码字段时，无法可靠恢复此前公式防护添加的前缀。扫描取消、复核自动保存、项目移动后的复核迁移和动态能力验证尚未实现。

[规则与限制](docs/REFERENCE.md) · [人工复核](docs/REVIEW.md) · [可靠性维护](docs/RELIABILITY.md) · [发布说明](docs/PUBLISHING.md)

## 分享与许可

源码包按独立 GitHub 仓库整理，桌面包包含可执行 JAR。未自动上传 GitHub，远程工作流与其他电脑运行尚未独立验收。尚未选择开源许可证。


## 0.5 输入兼容修复

0.6.2 对可执行语言围栏检查副作用和授权，明确不可执行的示例保留 INFO 证据。数据围栏跳过操作检查，注入与隐藏字符仍检查。主SKILL.md支持严格UTF-8失败后回退GBK，并通过ENC-001信息提示要求核对原文。源码、引用文档与CSV不自动回退编码。

测试脚本另运行19项围栏与编码回归。测试保持Java标准库实现，暂未迁移JUnit。GitHub工作流配置Linux虚拟桌面GUI测试，远程执行结果需在Actions查看。

## 0.6 智能体危险检测与精度修复

新增30个AGENT风险规则编号，检查主文档、本地资料、脚本和配置中的提示注入、记忆污染、工具参数注入、外传、提权、持久化、依赖安装钩子、输出污染等线索。纯静态扫描，不执行目标、不下载依赖、不读取媒体语义。界面提供中文风险名称和复核建议。

修复激活范围子串误判、中文指令覆盖漏报、失败条件句误报、缺失脚本重复告警及skill-creator示例文件名误报。新增危险规则对否定语境、代码注释、安全API与示例内容提供对照。

```powershell
java -cp .\dist\skill-audit.jar SkillAudit --list-agent-rules
java -cp .\dist\skill-audit.jar SkillAudit .\examples\agent-threat-demos
```

详见[风险图覆盖与边界](docs/THREAT-COVERAGE.md)、[用户反馈修复](docs/PRECISION-FIXES.md)和[演示预期](examples/agent-threat-demos/README.md)。关联输入超过大小、数量、深度或行长限制时显示SCAN-*并返回部分完成。AGENT-COVERAGE和媒体提示属于信息，缺少告警不代表安全。当前没有用盲测数据验证真实准确率或召回率。

CLI 自检使用 `java -cp dist/skill-audit.jar SkillAudit --self-test`。用户测试包在解压目录使用 `java -cp skill-audit.jar SkillAudit --self-test`。`java -jar skill-audit.jar` 的默认入口为 GUI。
