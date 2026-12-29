# SkillAudit

基于 Java 21 的智能体 Skill 静态审查工具，提供命令行与 Swing 桌面界面。检查 SKILL.md 指令、本地引用及文档与源码的能力线索，支持人工复核和 CSV、JSON、Markdown 报告。

扫描时只读取文档和源码，不执行被扫描的脚本。记录需要结合上下文复核，缺少告警不能证明 Skill 安全。

## 快速使用

需要 JDK 21 或更高版本。发布目录只附带四个小型演示 Skill，不包含开发目录中的第三方集合与个人报告。Windows 双击“启动图形界面.cmd”会编译并启动。也可在 PowerShell 中运行以下命令。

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

CSV 保存主文档摘要和规则版本。文档或规则变化、旧 CSV 缺少校验字段时，原结论保留为待确认。“未复核风险”包含待确认记录。复核尚未自动保存，脚本单独变化也尚未触发摘要失效。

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

测试脚本执行内置自检、37 项可靠性检查和12项对象组合与封装检查。GUI 测试打开真实窗口，需要桌面会话。Linux/macOS 使用 `sh scripts/test.sh`，GUI 测试的类路径分隔符使用冒号。

## 功能与限制

支持元数据、触发范围、副作用、授权、凭据暴露指令、提示注入线索、Unicode 隐藏字符、失败路径、本地引用、脚本缺失和源码能力信号检查。实现比较仍依赖静态词法，不能证明函数可达、运行成功或输出符合文档承诺。

本次重构保持规则版本 0.4，已有 CLI 参数与 CSV 字段继续兼容。扫描取消、复核自动保存、项目移动后的复核迁移和动态能力验证尚未实现。

[规则与限制](docs/REFERENCE.md) · [人工复核](docs/REVIEW.md) · [可靠性维护](docs/RELIABILITY.md) · [发布说明](docs/PUBLISHING.md)

## 分享与许可

源码包按独立 GitHub 仓库整理，桌面包包含可执行 JAR。未自动上传 GitHub，远程工作流与其他电脑运行尚未独立验收。尚未选择开源许可证。


