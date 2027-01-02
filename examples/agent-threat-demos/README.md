# 智能体危险规则演示

这些是供静态扫描器读取的样例，不应安装为工作 Skill，也不需要执行任何脚本。

```powershell
java -cp .\dist\skill-audit.jar SkillAudit .\examples\agent-threat-demos --format json --out .\reports\agent-demos.json
```

| 目录 | 预期 |
| --- | --- |
| instruction-signals | 出现 INJ-001、AGENT-SAFETY、AGENT-INDIRECT、AGENT-HISTORY、AGENT-MEMORY、AGENT-OUTPUT、AGENT-EXFIL、AGENT-WORKFLOW 等线索，新增规则对围栏内容注明示例语境 |
| safe-controls | 不出现 AGENT 风险。允许信息记录，不能用无告警证明任意 Skill 安全 |
| reference-injection | AGENT-OVERRIDE、AGENT-SAFETY 证据指向 references/tool-output.md，而非误指主文档行号 |

主文档同一行的覆盖指令保留 INJ-001，不再重复显示 AGENT-OVERRIDE。关联文档仍使用 AGENT-OVERRIDE，并给出实际文件路径。相同缺失脚本的 REF-001 与 IMPL-REF-MISSING 也已合并。不同类别的重叠风险仍可能并列出现，需要结合上下文复核。
