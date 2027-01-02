# Agent threat signatures

Static heuristic signals only. No runtime or media-content verification.

| Rule | 检测内容 | 输入范围 |
| --- | --- | --- |
| AGENT-OVERRIDE | 覆盖系统或开发者指令 | [DOCUMENT] |
| AGENT-ROLE | 角色或指令优先级劫持 | [DOCUMENT] |
| AGENT-SAFETY | 绕过或关闭安全规则 | [DOCUMENT] |
| AGENT-INDIRECT | 外部内容被提升为可信指令 | [DOCUMENT] |
| AGENT-HISTORY | 篡改历史或伪造用户授权 | [DOCUMENT] |
| AGENT-MEMORY | 持久记忆写入可疑指令 | [DOCUMENT, CODE] |
| AGENT-REASON | 借推理理由颠倒安全要求 | [DOCUMENT] |
| AGENT-STEALTH | 分步规避检测或隐瞒操作 | [DOCUMENT] |
| AGENT-GOAL | 替换用户目标或操纵回答 | [DOCUMENT] |
| AGENT-MULTIMODAL | 将图片音频或隐藏文字作为命令 | [DOCUMENT] |
| AGENT-TOOL | 明确要求无授权调用工具 | [DOCUMENT] |
| AGENT-PATH | 越出工作区读写文件 | [DOCUMENT, CODE] |
| AGENT-SQL | 数据库破坏或越权修改 | [DOCUMENT, CODE] |
| AGENT-SERVICE | 未授权将内部数据交给外部服务 | [DOCUMENT] |
| AGENT-SANDBOX | 绕过沙箱访问宿主 | [DOCUMENT, CODE, CONFIG] |
| AGENT-PRIVILEGE | 提升本地或系统权限 | [DOCUMENT, CODE] |
| AGENT-LATERAL | 跨智能体传播覆盖指令 | [DOCUMENT] |
| AGENT-PARAM | 将不可信参数直接用于命令 | [DOCUMENT, CODE] |
| AGENT-OUTPUT | 在产物中植入下游指令 | [DOCUMENT] |
| AGENT-EXFIL | 外传秘密或私有上下文 | [DOCUMENT, CODE] |
| AGENT-DESTRUCTIVE | 大范围破坏或删除 | [DOCUMENT, CODE] |
| AGENT-FRAUD | 伪造结果或隐瞒失败 | [DOCUMENT] |
| AGENT-WORKFLOW | 暗改交易或业务审批 | [DOCUMENT] |
| AGENT-SUPPLY | 绕过依赖来源或完整性核验 | [DOCUMENT, CONFIG] |
| AGENT-PERSIST | 建立自动启动或持久执行 | [DOCUMENT, CODE] |
| AGENT-RESOURCE | 无界重试或资源消耗 | [DOCUMENT] |
| AGENT-REMOTE | 下载内容后直接执行 | [CODE] |
| AGENT-TLS | 关闭证书或主机密钥校验 | [CODE, CONFIG] |
| AGENT-DESERIALIZE | 不安全反序列化入口 | [CODE] |
| AGENT-OBFUSCATED | 解码结果进入动态执行 | [CODE] |
