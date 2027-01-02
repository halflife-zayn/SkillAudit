# 人工复核

先选择你自己的 Skill 目录并扫描。默认查看风险问题，高风险优先。信息提示用于解释静态证据，单独查看。

## 每条问题如何判断

1. 查看文档原文和源码证据，核对所在文件与上下文。
2. 判断是实际操作、示例、否定要求还是内部辅助流程。
3. 有效问题填写 valid，误报填写 false_positive，依赖运行环境或外部工具的情况填写 needs_context。图形界面有对应中文选项。
4. 写明具体依据，再导出 CSV 保存。导入旧复核时使用文件路径、规则和证据产生的稳定键，移动文件或修改证据可能导致结论无法复用。

## 运行验证

以 aligned 示例为例，需要 Python。创建 UTF-8 文件 input.csv。

```csv
name,score
Alice,80
Bob,90
```

运行下面的命令。

```shell
python examples/implementation-check/aligned/scripts/summarize_csv.py input.csv output.txt
```

预期 output.txt 包含以下内容。

```text
Rows: 2
Columns: name, score
```

在 Windows PowerShell 中用 `Get-Content -LiteralPath output.txt -Encoding UTF8` 读取，避免显示编码错误。

对 mismatch 示例扫描应发现 IMPL-REF-MISSING，指向 scripts/translate_docx.py。该文件故意缺失，不需要补建。

## 自动触发验证

在目标智能体中安装并确认加载 Skill，为每个 Skill 准备应该触发、不应该触发和边界场景。先观察实际选择，再比较预期。明确点名 Skill 只能验证功能，不能证明自动选择正确。

可使用 activation-results-template.csv 记录模型、版本、请求、结果和复核依据。报告仅给出启发式线索，置信度不能视为安全概率。

## 历史复核的有效性

CSV 同时保存扫描时的主文档摘要、规则版本和有界关联文件摘要。导入后，内容或规则变化的记录显示为“待确认”，原结论和理由保留在判断依据中。旧 CSV 缺少摘要字段时也会要求重新确认。核对新内容后重新选择结论并应用，再导出 CSV。

“未复核风险”筛选同时包含未判定和需要更多信息的风险。移走项目后，原绝对路径产生的复核键可能无法匹配。重新扫描后，已覆盖脚本和参考文件的变化也会使结论待确认，判断依据中列出变化路径。关联摘要以 Skill 为单位保守比较，可能使没有直接受影响的发现也待确认。没有实时文件监控，修改脚本后仍应重扫。

遇到“扫描部分完成”时，切换到“信息提示”搜索 SCAN-，查看具体文件、编码或大小限制。处理后重新扫描。跳过的内容没有形成审查结论。

关联快照有独立的文件数、大小与遍历上限。出现 SCAN-REVIEW-CONTEXT 时，不能自动沿用已确认的旧结论。完整限制见 [0.6.5 修订说明](REVIEW-CONTEXT-0.6.5.md)。
