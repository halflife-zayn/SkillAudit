# SkillAudit 0.6.3 误报维护

## 范围

本轮保留 0.6.2 发布归档，以 0.6.3 作为新的规则版本。继续使用 Java 21 和标准库，没有运行被扫描 Skill 的命令，没有修改第三方 Skill 或上传 GitHub。

保留用户已完成的 Python os.system、subprocess 删除检测和中文路径授权规范修复。AgentThreatTest 的 140 项检查保持通过。

## 这轮修改

### 明确符号根目录

支持在 SKILL.md 顶层 frontmatter 中添加可选的扫描器声明。

```yaml
skill-root: repository
```

这只改变 `<SKILL_ROOT>/...` 的检查基准，指向扫描器识别到的最近仓库或包根。它不是 Skill 平台的通用标准字段，也不会改变智能体运行时的真实路径。

- `repository` 指向已识别包根，不越过更近的 pom.xml、package.json 等包标记。
- `current` 指向当前 SKILL.md 目录，即使外层有另一份 SKILL.md，也不会借用它的符号根。
- 没有声明时保持已有解析行为，减少兼容性变化。
- 未知值或重复字段在路径解析中按 current 保守处理。重复字段同时保留 META-003。
- 声明不会授权执行、允许越界或证明依赖可信。实际文件缺失时仍保留缺失告警。
- `external-tools: allowed` 不会全局降低缺失告警。外部工具需要说明具体依赖与位置，扫描器不会自动安装或搜索用户目录。

实现引用、本地链接及被引用文档的符号根读取共用这项解析。已有包根识别仍属于启发式，文档声明和下载快照都需要人工核对。

### 教程和规范用语

针对整句的 Delete means delete 和 Remove what the language does not have，识别为术语或文本编辑说明，不再产生 SIDE/AUTH。支持常见列表前缀。

匹配范围限定在整句。后面附加删除文件、上传等操作时保留告警。Tutorial、Terminology、Specification 章节中的真实删除步骤也继续检测，没有按章节批量忽略危险内容。

### 引用用途分流

在明确同一行上下文中区分以下引用，并以 REF-CONTEXT 或 IMPL-REF-CONTEXT INFO 留下证据。

- MCP、API、JSON-RPC 或 endpoint 语境中的 tools/list。
- 明确标为 generated output、runtime output、generated file 或运行时生成的路径。
- 明确标为 optional dependency、optional tool、optional file 或中文可选依赖等的路径。

出现 required、must exist、运行、执行、调用等实际依赖或调用线索时继续检查。文件名含 foo、images 或 timestamp 本身不会让真实输入自动通过。示例图片仍使用原有示例上下文判断。

同一个可选脚本同时被两条引用规则识别时，合并为一条实现上下文 INFO。导出 coverage_status 为 contextual_reference_not_required。此分类由声明驱动，可能被伪造，不证明依赖已存在或可安全执行。

### GUI

原界面已经默认显示风险问题并隐藏 INFO，本轮保留该行为。新增引用分类有独立中文标题，可以在全部记录或信息提示中查看。

## 同轮本机复扫

使用保留的 0.6.2 JAR 和本轮 0.6.3 JAR，读取当前同一份本机 89 个 Skill。没有改写这些 Skill。

| 指标 | 0.6.2 基线 | 0.6.3 |
| --- | --- | --- |
| SKILL.md | 89 | 89 |
| 总记录 | 350 | 346 |
| HIGH | 30 | 26 |
| MEDIUM | 39 | 39 |
| LOW | 20 | 20 |
| INFO | 261 | 261 |

减少的 4 条 HIGH 是 test-driven-development 和 writing-skills 两份文档中 Delete means delete 各自的 SIDE-001 与 AUTH-001。

没有给第三方嵌套 Skill 自动补 skill-root 声明，因此原有模糊根目录和真实缺失引用仍可能保留。不能将这 4 条减少换算为真实准确率或笼统声称路径误报已全部消除。

原 14 个外部路径当前快照仍为 111 条，其中 HIGH 5、MEDIUM 72、LOW 1、INFO 33。examples 的 55 份主文档仍为 229 条，其中 CRITICAL 1、HIGH 24、MEDIUM 18、LOW 8、INFO 178。

## 验证

完整可运行回归通过。新增 PrecisionMaintenanceTest 有 39 项正反对照，覆盖符号根声明、包边界、术语说明、真实危险后缀、教程中的删除、协议路径、生成路径、可选依赖和实际调用保留。

原有各项检查保持通过，包括 AgentThreat 140、ExternalFeedback 37、ContextCalibration 42 和 CalibrationEvaluation 的 27 个带标签开发样例。开发回归集不属于独立盲测。

符号链接夹具仍因本机环境限制跳过。未独立验收 Linux、macOS、远程 CI 或其他用户电脑。

## 保留的限制与未实现项

没有实现完整 Markdown、AST、数据流、可达性或动态依赖分析。跨行的引用用途、隐式生成路径、远距离语义和复杂自然语言仍可能判断错误。新识别的源码用于能力比较，不扩大原有危险源码扫描的目录范围。

没有按相邻窗口合并所有危险记录，不同目标、不同动作与不同证据需要保留，后续应先定义可验证的合并条件。

扫描取消、复核自动保存、移动项目后的路径迁移、实现脚本变化导致历史复核失效、独立盲测、多模态注入分析和许可证选择仍未完成。0.6.2 的复核结论在新规则版本下需要重新确认。

没有更新课程报告或 PPT，没有授予新的开源许可证。
