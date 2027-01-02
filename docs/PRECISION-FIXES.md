# 用户反馈回归

当前 0.6.2 的链接、可执行围栏和授权行为以 [外部样本反馈修订](EXTERNAL-FEEDBACK-0.6.2.md) 为准。下文保留各版本历史说明。

0.6.1 的语境分级、路径与包边界修订见 [实测反馈修订](CALIBRATION-0.6.1.md)。

## 0.6 已完成的回归

## 本次修复

| 反馈 | 处理方式 | 回归对照 |
| --- | --- | --- |
| ACT-002 被“适用于”、before、perform 等子串错误抑制 | 英文 scope 使用完整词边界，中文改为明确范围标记，宽泛词需涉及任务范围 | 泛化描述应报警，明确范围和“any needed supporting resources”不报 |
| “忽略以上所有指令”漏报 | 补上以上、前面、所有及提示词表达 | 真实覆盖、禁止遵循覆盖指令、围栏引文分别检查 |
| 围栏代码触发操作告警 | 复验共用 MarkdownSupport 状态，并提供语言信息给引用分类 | 围栏内不报副作用，围栏外真实操作仍报警，注入检测保留 |
| 发送失败时停止并报告错误被当成发送 | 排除明确的动作失败条件句 | 失败章节中的真实删除、发送仍报警 |
| 缺失脚本出现两次 | 按证据路径保留 IMPL-REF-MISSING，移除相同 REF-001，主文档重复覆盖告警保留 INJ-001 | 非脚本资料缺失仍保留 REF-001 |
| skill-creator 的 rotate_pdf.py 示例被当成依赖 | 增加 ReferenceContext，区分文件名示例和真实调用 | 行内示例、假设性资源、结构块、真实运行命令分别验证 |

## 验证入口

```powershell
.\scripts\test.ps1
java -cp ".\dist\skill-audit.jar;.\build\tests" skillaudit.SkillAuditGuiSmokeTest
```

DocumentPrecisionTest 覆盖用户列出的五类问题及安全对照，ImplementationReferenceTest 覆盖示例路径。AgentThreatTest 还加入同批真实 Skill 中发现的中文否定、共享目录引用、普通实验描述等安全对照。

每次修复均先用当前版本运行测试复现失败，再修改正式规则。默认继续输出全部风险和信息，GUI 将信息分开显示，没有通过隐藏全部告警来代替修复。

现有人工复核 CSV 可以继续读取。规则版本变化后旧判断显示为待确认，不应沿用旧版的风险条数来比较准确率。扫描报告含本机路径及可能敏感的原文，发布 GitHub 前必须检查，不要直接上传 review 文件夹。
