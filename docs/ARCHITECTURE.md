# 面向对象结构说明

项目使用 Java 21 和标准库，采用 `src/skillaudit` 源码目录与明确的 `skillaudit` 包。当前规模使用单一业务包，内部服务采用包级可见性，CLI、GUI 和数据记录保留公开入口。后续需要作为第三方 Java 库集成时，再设计稳定的公共 API 和更细的包边界。

## 调用关系

```mermaid
classDiagram
    SkillAudit --> ScanService
    SkillAuditGui --> ScanService
    SkillAudit --> ReportService
    SkillAuditGui --> ReportService
    SkillAudit --> ReviewRepository
    SkillAuditGui --> ReviewRepository
    ScanService --> AuditEngine
    AuditEngine --> AuditRule
    AuditRule <|.. DocumentRule
    AuditRule <|.. ReferenceRule
    AuditRule <|.. ImplementationRule
    AuditRule <|.. AgentThreatRule
    AgentThreatRule --> AgentRiskCatalog
    AgentThreatRule --> ThreatInputReader
    AgentThreatRule --> ThreatText
    ReportService --> ReportWriter
    ReportWriter <|.. MarkdownReportWriter
    ReportWriter <|.. JsonReportWriter
    ReportWriter <|.. CsvReportWriter
```

## 各类负责什么

| 类或接口 | 职责 |
| --- | --- |
| SkillAudit | 解析命令行参数，调度服务，设置退出码 |
| SkillAuditGui | Swing 窗口、用户事件与后台任务 |
| ScanService | 发现文件、有界读取、批量失败隔离，持有 AuditEngine |
| AuditEngine | 保存规则集合，逐项检查，再去重和排序 |
| AuditRule | 定义单项检查的统一方法 |
| DocumentRule | 元数据、正文指令、授权、失败条件 |
| ReferenceRule | 本地引用存在性与路径检查 |
| ImplementationRule | 脚本引用和文档、源码能力比对 |
| AgentThreatRule | 文档、源码、配置中的智能体危险线索 |
| AgentRiskCatalog | 规则编号、范围、模式、中文说明与建议 |
| ThreatInputReader | 本地关联输入有界读取、媒体提示与范围声明 |
| ThreatText | 有限语境处理、注释剥离与配置指令字段提取 |
| ReferenceContext | 示意路径与实际运行依赖的语境分类 |
| AuthorizationContext | 文档章节和操作授权的关联 |
| ReviewRepository | CSV 复核读取、匹配、失效判断与统计 |
| RelatedFiles | 有界收集关联文件摘要，编码 CSV 快照与解析旧快照 |
| ReportService | 选择报告格式，保护被审查文件，保存报告 |
| ReportWriter | 定义报告输出的统一方法 |
| MarkdownReportWriter、JsonReportWriter、CsvReportWriter | 分别实现三种报告格式 |
| SkillDocument、Finding、ReviewState、SkillFile、Severity | 输入、发现、复核、扫描结果和等级 |
| AuditFiles、SkillPaths | 文件读写、摘要、路径边界 |
| MarkdownSupport、TextFormats | 文档解析辅助和报告转义 |
| FindingSupport、FindingClassification | 发现记录去重与风险、信息分类 |
| AuditConfig、RulePatterns | 资源上限、规则版本和词法特征 |
| ScannerSelfTest | 内置自检，与正式规则实现分开维护 |

## 面向对象体现在哪里

### 封装

扫描引擎持有私有规则列表，扫描服务持有私有引擎，报告服务持有私有格式映射。构造时复制集合，外部修改原集合不会改变服务配置。SkillFile 对发现和复核集合做防御性复制，避免 GUI 或调用者修改同一集合影响已保存快照。

### 接口与多态

AuditEngine 面向 AuditRule 调用 check，不需要区分具体规则类型。三种现有规则分别实现接口。ReportService 面向 ReportWriter 调用 write，根据格式选择具体实现。新增规则或输出格式可以通过构造方法注入，并独立测试。

### 对象组合

ScanService 通过构造方法接收 AuditEngine，AuditEngine 接收规则列表。GUI 和 CLI 使用同一组服务类。服务之间通过组合建立关系，Swing 表格模型仍保留继承 AbstractTableModel 的设计。没有为了增加继承层数引入没有业务职责的父类。

### 静态方法的范围

文件摘要、字符串转义和分类等无会话状态的辅助方法保留为静态方法。规则执行、批量扫描与报告分派由对象承担。核心审查服务不依赖 CLI 或 GUI。

## 如何新增检查规则

在 `src/skillaudit` 新建 Java 文件，声明 `package skillaudit` 并实现 AuditRule。check 接收已经规范化的 SkillDocument 和本次可追加的发现列表。规则应保持只读，不能执行 Skill 中的命令。

实现后把对象加入 AuditEngine 默认规则列表，或在测试中传入自定义列表。ObjectOrientedDesignTest 展示了通过接口注入规则、报告输出策略和扫描引擎的方法。默认构造仍只包含已完成回归的三类规则。

## 编译和运行

在项目根目录执行以下命令。

```powershell
.\scripts\build.ps1
java -cp .\dist\skill-audit.jar SkillAudit .\examples
java -jar .\dist\skill-audit.jar
.\scripts\test.ps1
java -cp ".\dist\skill-audit.jar;.\build\tests" skillaudit.SkillAuditGuiSmokeTest
```

Linux/macOS 使用 `sh scripts/build.sh` 和 `sh scripts/test.sh`。GUI 测试需要桌面会话，类路径分隔符改为冒号。

根目录的 SkillAudit.java 和 SkillAuditGui.java 仅保留启动转发，JAR 内仍可使用原主类名。多文件项目需要先整体编译，原来的 `java SkillAudit.java` 单文件启动方式不再适用。

## 本轮验证和边界

原自检、37 项可靠性回归、12 项对象组合与封装检查，以及真实 Swing 窗口测试均已通过。同批 52 个 Skill 的 124 条记录与重构前 JSON 逐字相同。规则版本保持 0.4，避免仅因类拆分使历史复核失效。

本轮集中调整结构，扫描能力和资源限制沿用 0.4。复杂授权语义、脚本变化的复核失效、扫描取消和自动保存仍需后续实现。GUI 目前继续集中在一个窗口类中，可以在界面功能继续增加时再拆分控制器和面板。课程报告已按当前服务、规则接口和报告策略结构更新。


## 0.5 输入修复

DocumentRule 与 AuthorizationContext 共享 MarkdownSupport.fencedLines，副作用及其授权告警跳过反引号和波浪号围栏。注入及隐藏字符检查继续读取围栏内容。该处理不证明代码块中的命令安全，明确要求执行的代码块仍需人工核对。

主 SKILL.md 严格 UTF-8 失败后尝试严格 GBK，保留原字节读取上限，并追加 ENC-001 信息记录。解码成功不能确认原始编码，需核对中文后建议转成 UTF-8。源码、引用文档和复核 CSV 继续采用 UTF-8。两种解码均失败时仍标记部分扫描。

规则行为变化后版本升至 0.5，导入 0.4 复核时会转为待确认。新增19项输入回归，测试入口仍使用标准库断言辅助方法，尚未迁移JUnit。发布目录工作流新增Linux的Xvfb GUI测试步骤，本地真实桌面通过，远程CI待运行验证。

## 0.6 扩展

新增规则实现沿用AuditRule接口，CLI和GUI共用引擎。规则目录、输入读取和文本语境分别封装，避免将新规则继续堆入DocumentRule。MarkdownSupport共用围栏状态与语言信息。新增规则会明确标记检查范围与部分完成。完整风险映射见[THREAT-COVERAGE.md](THREAT-COVERAGE.md)。本轮未修改课程Word报告和答辩PPT，其中的0.5及更早测试数字属于旧版。

## 0.6.1 语境与路径职责

SignalContext 负责明确静态演示的分类，PathReferences 提取完整路径并区分参数、占位符与外部依赖，SkillPaths 负责路径作用域与包边界。FindingClassification 同时接收完整 Finding，使 JSON、CSV、Markdown 和界面使用一致的示例证据状态。SampleInventory 只统计主文档摘要的精确重复，不跳过重复包的扫描。新增回归测试和带标签开发评测均使用 Java 标准库。

## 0.6.2 链接与可执行围栏

MarkdownReferences 负责本地行内链接的逐字符解析，PathReferences.linkTarget 分离查询参数和锚点，ReferenceRule 分别检查文件边界与标题锚点。ExecutableActions 识别可执行围栏内的删除、变更型网络请求、部署和部分配置变更，并排除读取命令、打印字符串和注释。AuthorizationContext 接收激活描述，关联同类操作授权，同时单独核对生产部署条件。以上属于有界静态词法检查，没有执行目标程序。
