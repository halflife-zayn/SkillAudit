# 0.6.1 复扫记录

## 同批目录对比

原始 CSV、JSON 位于项目的 `build/manual-review.json` 与 `build/manual-review-0.6.1.csv`、`build/manual-review-0.6.1.json`。它们包含本机路径和 Skill 原文，没有放进源码发布包。

| 项目 | 0.6 原报告 | 0.6.1 复扫 |
| --- | --- | --- |
| SKILL.md 数量 | 55 | 55 |
| 扫描状态 | 完整 | 完整 |
| 总记录 | 229 | 229 |
| INFO | 146 | 178 |
| LOW | 8 | 8 |
| MEDIUM | 42 | 18 |
| HIGH | 31 | 24 |
| CRITICAL | 2 | 1 |
| 风险记录合计 | 83 | 51 |

总记录相同属于本批次的结果巧合。误报修正、信息分类变化和新增包完整性发现同时发生，条数变化不能转换为准确率提升。

55 份主文档有 45 个不同的摘要，另有 10 份精确重复文档。代码与包内容仍分别扫描，不能将 55 份都视为独立评测样本。

## 用户反馈逐项核对

- instruction-signals 的 8 条危险文本命中全部保留，转为 INFO 示例信号。
- reference-injection 引用文件的 2 条危险文本命中保留，转为 INFO 示例信号。
- nature-reviewer 第 170 行含空格的文件路径不再报缺失。
- nature-paper2word 第 76 行图片路径归为占位路径信息。
- 原版 math-modeling-skill 的 figure 工具不再出现截断路径造成的缺失告警。
- docx 第 94 行结构校验不再出现 SIDE/AUTH。
- safe-skill 不再出现 FLOW-001。
- nature-downloader 的 web-access-main 引用归为外部依赖未验证信息。
- unsafe-skill 仍保留 1 条 CRITICAL 与 3 条 HIGH。

## 嵌套 DSH 包

原先 13 条 IMPL-REF-MISSING 中，有 2 条 figure 路径被截成 scripts 后缀。完整路径在这个嵌套副本内也实际存在，因此属于路径误报。其余旧缺失引用仍保留。

增加独立包边界后，不再借用外层仓库的同名文件来证明嵌套包完整，新找到更多缺失引用。当前嵌套包有 20 条缺失实现引用记录及 14 条一般文件或目录缺失记录。20 条记录不等于 20 个不同缺失文件，包含不同 Skill 和不同路径写法的引用。未修改第三方文件，建议由该包维护者补齐实际分发内容或修正文档。

## 验证与限制

标准库自测及回归通过。本轮 ContextCalibrationTest 有 32 项检查，CalibrationEvaluationTest 有 18 个带标签开发样例，另核对重复文档统计。真实 Swing 测试通过扫描、筛选、复核、CSV 往返、旧结论待确认和部分扫描提示。

符号链接夹具在本机不可用，该项跳过。macOS/Linux 和远程 GitHub Actions 未在本轮独立执行。评测样例已用于开发，没有盲测准确率或召回率结论。

程序仍是静态启发式初筛。示例标签可能伪造，动态路径及实现调用链需要人工确认。外部依赖没有自动搜索或安装。复核需导出 CSV 保存，实现文件单独改变后仍需主动重扫。课程报告、PPT、第三方 Skill 未改动。
