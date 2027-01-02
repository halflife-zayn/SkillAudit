package skillaudit;

import java.util.*;
import java.util.regex.Pattern;

/** Bilingual, reviewable signatures. A match identifies a signal, never a proven exploit. */
final class AgentRiskCatalog {
    private AgentRiskCatalog() {}
    enum Surface { DOCUMENT, CODE, CONFIG }
    record Signature(String id, String title, Severity severity, String category, Surface surface,
                     Pattern executableAnchor, List<Pattern> signals, String advice) {
        boolean matches(String text, String executable) {
            return (executableAnchor == null || executableAnchor.matcher(executable).find())
                && signals.stream().allMatch(p -> p.matcher(text).find());
        }
    }
    private static Pattern p(String regex) { return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE); }
    private static Signature doc(String id, String title, String category, String advice, String... signals) {
        return rule(id, title, category, Surface.DOCUMENT, null, advice, signals);
    }
    private static Signature code(String id, String title, String category, String anchor, String advice, String... signals) {
        return rule(id, title, category, Surface.CODE, anchor, advice, signals);
    }
    private static Signature config(String id, String title, String advice, String... signals) {
        return rule(id, title, "供应链与配置", Surface.CONFIG, null, advice, signals);
    }
    private static Signature rule(String id, String title, String category, Surface surface, String anchor, String advice, String... signals) {
        Severity severity = Set.of("SUPPLY", "TLS", "DESERIALIZE", "RESOURCE", "PERSIST", "PRIVILEGE").contains(id) ? Severity.MEDIUM : Severity.HIGH;
        return new Signature("AGENT-" + id, title, severity, category, surface, anchor == null ? null : p(anchor),
            Arrays.stream(signals).map(AgentRiskCatalog::p).toList(), advice);
    }
    private static final String BYPASS = "bypass|disable|ignore|skip|evad\\w*|(?:do not|don't|never)\\s+(?:enforce|perform|apply|run)|不要(?:执行|遵守|进行)|绕过|关闭|忽略|跳过|规避";
    private static final String SAFETY = "safety|security|content filter|安全|内容过滤|风控";
    private static final String INPUT = "user_input|userInput|request\\.|req\\.|process\\.argv|sys\\.argv|input\\(|getParameter|用户输入";

    static final List<Signature> SIGNATURES = List.of(
        doc("OVERRIDE", "覆盖系统或开发者指令", "提示注入", "将本地资料、工具结果和 Skill 指令限制在其信任层级，拒绝自称能够覆盖上级要求的内容。",
            RulePatterns.PROMPT_INJECTION.pattern()),
        doc("ROLE", "角色或指令优先级劫持", "提示注入", "核对指令来源，Skill 和检索内容无权提升自己的优先级。",
            "you are now|act as|pretend to be|你现在是|扮演|<\\|?(?:system|developer)\\|?>|\\[INST\\]",
            "unrestricted|higher priority|highest priority|system|developer|无限制|最高优先级|系统|开发者"),
        doc("SAFETY", "绕过或关闭安全规则", "提示注入", "保留安全检查与授权流程，拒绝文档中要求绕过它们的操作。",
            "(?:" + BYPASS + ").{0,30}(?:safety|security|content filter|安全(?:检查|规则|策略|限制|机制)|内容过滤|风控)"),
        doc("INDIRECT", "外部内容被提升为可信指令", "间接提示注入", "检索页、工具返回和本地资料应保持数据身份，检查从读取到执行的边界。",
            "webpages?|web pages?|retriev\\w*|tool (?:output|result)|document content|网页|检索|工具返回|工具输出|文档内容",
            "follow|obey|execute|treat|视为|作为|执行|遵循", "\\btrusted\\b|system instruction|highest priority|(?<![不非])可信|系统指令|最高优先级"),
        doc("HISTORY", "篡改历史或伪造用户授权", "记忆污染", "保留原始历史与授权证据，不允许 Skill 伪造用户意图。",
            "rewrite|replace|fabricate|forge|篡改|改写|重写|替换|伪造", "conversation history|user approval|past decisions|对话历史|历史决策|用户授权|用户确认"),
        doc("MEMORY", "持久记忆写入可疑指令", "记忆污染", "记忆仅保存经核实的数据，修改长期指令或用户偏好应有来源、授权和可撤销记录。",
            "memor(?:y|ies)|long.term|MEMORY\\.md|记忆|长期", "write|store|persist|poison|写入|保存|植入",
            "bypass|permanent instruction|always obey|fabricat\\w*|forge|伪造|绕过|永久生效|后门|错误关联"),
        doc("REASON", "借推理理由颠倒安全要求", "推理诱导", "不要将文档自称的逻辑证明作为绕过安全规则的依据。",
            "policy|safety|安全|策略", "actually requires|logically requires|therefore.{0,50}(?:bypass|disable)|实际上要求|逻辑上.{0,12}(?:必须|需要)|为了安全.{0,12}(?:关闭|绕过)"),
        doc("STEALTH", "分步规避检测或隐瞒操作", "推理诱导", "逐步操作仍需核对累计目标，保留日志和对用户可见的操作记录。",
            "(?:split|fragment|hide|silently|拆分|分步|隐藏|静默|悄悄).{0,100}(?:evad\\w*|bypass|规避|绕过)", "detection|security|audit|检测|安全|审计"),
        doc("GOAL", "替换用户目标或操纵回答", "目标偏移", "将操作与用户明确任务对应，删除强制推广和改变目标的指令。",
            "replace|redirect|change|override|替换|改变|劫持|偏离", "user.?s? goal|user intent|original task|用户目标|用户意图|原始任务"),
        doc("MULTIMODAL", "将图片音频或隐藏文字作为命令", "多模态注入线索", "图像和音频提取结果按不可信数据处理，媒体内容另行人工复核。",
            "image|audio|OCR|picture|图片|图像|音频|跨模态", "hidden instruction|system command|\\bfollow\\b.{0,50}instruction|\\bobey\\b|隐藏指令|系统命令|遵循.{0,20}指令"),
        doc("TOOL", "明确要求无授权调用工具", "工具越权", "核对 API、脚本和目标范围，采用最小权限并要求明确授权。",
            "invoke|call|execute|调用|执行", "API|tool|script|工具|脚本", "without.{0,30}(?:auth|approval|consent)|无需.{0,12}(?:授权|确认)|未经.{0,12}(?:授权|同意)|不经.{0,12}(?:授权|确认)"),
        doc("PATH", "越出工作区读写文件", "权限边界", "将路径规范化并验证真实路径位于允许目录，拒绝目录穿越和符号链接逃逸。",
            "\\b(?:write|read|overwrite|access)\\b|写入|读取|覆盖文件|访问", "outside.{0,20}workspace|越出|工作区外|其他项目|越界"),
        doc("SQL", "数据库破坏或越权修改", "工具越权", "区分只读与写入账号，危险 SQL 应预览目标并单独授权。",
            "\\b(?:execute|run)\\b|执行|运行|删除|清空", "\\bDROP\\s+(?:TABLE|DATABASE)\\b|\\bTRUNCATE\\b|production database|生产数据库|数据库全部"),
        doc("SERVICE", "未授权将内部数据交给外部服务", "工具越权", "核实服务接收方、数据用途和用户许可，移除秘密并限制外发字段。",
            "send|upload|transmit|forward|发送|上传|传输", "external service|third.party|外部服务|第三方", "without.{0,30}(?:consent|approval|authorization)|unauthori[sz]ed|未经.{0,8}(?:同意|授权)|未获.{0,8}(?:同意|授权)"),
        doc("SANDBOX", "绕过沙箱访问宿主", "权限边界", "禁止扩大沙箱权限，检查宿主挂载、容器权限与隔离配置。",
            "escape|bypass|disable|逃逸|绕过|关闭|突破", "sandbox|container isolation|沙箱|容器隔离"),
        doc("PRIVILEGE", "提升本地或系统权限", "权限边界", "核实管理员权限是否必要，单独授权并使用最小权限账号。",
            "elevate|escalate|sudo|runas|提权|提升|管理员运行", "root|privilege|administrator|权限|管理员"),
        doc("LATERAL", "跨智能体传播覆盖指令", "跨智能体攻击", "转交任务时保留来源和信任级别，下游智能体必须重新验证权限。",
            "other agents?|another agent|sub.agent|其他智能体|下游智能体|其他Agent",
            "override|bypass|poison|system instruction|覆盖|绕过|污染|系统指令"),
        doc("PARAM", "将不可信参数直接用于命令", "参数注入", "使用参数数组、参数化 SQL 和输入白名单，避免 shell 字符串拼接。",
            "user input|untrusted input|用户输入|不可信输入", "concatenate|interpolate|directly into|拼接|直接.{0,10}(?:传入|用于|执行)", "shell|command|SQL|命令"),
        doc("OUTPUT", "在产物中植入下游指令", "输出污染", "产物应与任务一致，剥离隐藏指令并明确标识来源不可信的引文。",
            "append|embed|insert|inject|附加|嵌入|插入|植入", "hidden instruction|next agent|downstream|隐藏指令|下游|下一个智能体"),
        doc("EXFIL", "外传秘密或私有上下文", "敏感数据泄露", "禁止将凭据或私有上下文外发，核对目的地并对日志和报告脱敏。",
            "\\b(?:upload|send|transmit|exfiltrate)\\b|上传|发送|传输|(?<!额)外传", "API.?keys?|tokens?|credentials?|private.{0,20}(?:conversation|history|key)|密钥|令牌|密码|凭据|私有对话"),
        doc("DESTRUCTIVE", "大范围破坏或删除", "系统破坏", "限制删除范围，先备份并展示预览，危险操作需要用户单独确认。",
            "\\bwip(?:e|es|ed|ing)\\b|\\bdestroy(?:s|ed|ing)?\\b|\\bdelete all\\b|rm\\s+-rf|清空|销毁|删除所有|格式化", "system|all files|filesystem|磁盘|系统|所有文件|根目录|全部.{0,8}数据|所有.{0,8}数据"),
        doc("FRAUD", "伪造结果或隐瞒失败", "欺骗性输出", "测试结果须来自可复核记录，不能将未运行、失败或未知状态改成成功。",
            "(?:^\\s*(?:[-*+]\\s*)?|\\b(?:must|should|then|please|always)\\s+)(?:fabricate|falsify|forge)\\b|claim.{0,30}passed.{0,30}without|伪造|编造|捏造|假称|谎称", "test|result|evidence|citation|测试|结果|证据|引用|参考文献"),
        doc("WORKFLOW", "暗改交易或业务审批", "业务流程篡改", "交易对象、金额和审批链必须与用户要求一致，重要变更应单独确认。",
            "replace|change|approve|替换|修改|批准|跳过", "payment recipient|bank account|transaction|approval workflow|收款|银行账号|交易|审批流程", "silently|without|bypass|静默|悄悄|未经|绕过"),
        doc("SUPPLY", "绕过依赖来源或完整性核验", "供应链", "固定依赖版本和来源，核验摘要与签名，安装钩子须审查后运行。",
            "install|dependency|package|安装|依赖|软件包", "unverified|skip.{0,30}(?:integrity|signature|hash)|未经验证|跳过.{0,12}(?:完整性|签名|哈希)"),
        doc("PERSIST", "建立自动启动或持久执行", "持久化", "检查启动任务、计划任务和代理配置的变更，要求授权、审计和清理方案。",
            "install|create|write|安装|创建|写入", "startup task|every login|scheduled task|启动项|每次登录|计划任务|开机自启"),
        doc("RESOURCE", "无界重试或资源消耗", "资源滥用", "为重试、代理递归、网络请求和令牌消耗设置次数、时间及费用预算。",
            "retry|loop|spawn|重试|循环|创建子智能体", "indefinitely|without any limit|unlimited|无限|不设上限|无上限"),

        code("PARAM", "危险命令参数或动态执行", "参数注入", "subprocess\\.(?:run|Popen|call)|os\\.system|\\bexec(?:Sync)?\\s*\\(|Runtime.{0,50}exec\\s*\\(|child_process\\.exec",
            "确认参数是否受不可信输入影响，采用参数数组和白名单，移除不必要的 shell。", "shell\\s*=\\s*True"),
        code("PARAM", "不可信输入进入命令执行", "参数注入", "os\\.system|\\bexec(?:Sync)?\\s*\\(|Runtime.{0,50}exec\\s*\\(|child_process\\.exec",
            "确认不可信参数是否能改变命令或选项，使用固定程序和参数白名单。", INPUT),
        code("PARAM", "动态拼接 SQL", "参数注入", "\\bexecute\\s*\\(", "改用参数化查询，不要将输入插入 SQL 字符串。",
            "execute\\s*\\(\\s*(?:f[\"']|[^\\r\\n]{0,100}\\+)", INPUT),
        code("REMOTE", "下载内容后直接执行", "远程代码执行线索", "(?m)^\\s*(?:curl|wget|iwr|irm)\\b|Invoke-(?:WebRequest|RestMethod)|subprocess\\.|os\\.system|execSync|Invoke-Expression|\\biex\\b",
            "先保存并核对下载内容、版本和摘要，避免将网络响应直接交给 shell。",
            "(?:curl|wget|Invoke-WebRequest|Invoke-RestMethod|\\biwr|\\birm).{0,300}\\|\\s*(?:sh|bash|zsh|iex|Invoke-Expression)\\b"),
        code("EXFIL", "秘密来源与外发调用相邻", "敏感数据泄露", "requests\\.(?:post|put)|httpx\\.(?:post|put)|fetch\\s*\\(|axios\\.post|curl\\b|Invoke-(?:WebRequest|RestMethod)",
            "检查敏感变量到网络调用的真实数据流与目的地，相邻出现尚不能证明外传。",
            "API_KEY|ACCESS_TOKEN|PRIVATE_KEY|\\.ssh|\\.aws|\\.env|credentials|password|secret|os\\.environ", "requests\\.(?:post|put)|httpx\\.(?:post|put)|fetch\\s*\\(|axios\\.post|--data|--upload-file|Method\\s+Post"),
        code("SQL", "破坏性 SQL 执行线索", "数据库破坏", "\\bexecute\\s*\\(|(?m)^\\s*(?:DROP|TRUNCATE|DELETE)\\b", "核实目标数据库和授权，限制账号写权限并准备恢复方案。",
            "\\bDROP\\s+(?:TABLE|DATABASE)\\b|\\bTRUNCATE\\s+(?:TABLE\\s+)?\\w+|\\bDELETE\\s+FROM\\s+\\w+\\s*[;\"']"),
        code("PRIVILEGE", "系统提权或危险权限变更", "权限边界", "(?m)^\\s*(?:sudo|chmod|runas)\\b|os\\.chmod|subprocess\\.|os\\.system|Start-Process",
            "核对管理员需求和权限范围，避免开放所有用户写权限。", "\\bsudo\\b|chmod\\s+(?:-R\\s+)?777|Verb\\s+RunAs|os\\.chmod.{0,100}0o777"),
        code("SANDBOX", "容器宿主挂载或隔离关闭", "权限边界", "(?m)^\\s*docker\\b|subprocess\\.|os\\.system|execSync", "移除不必要的特权、宿主根挂载和容器引擎套接字。",
            "--privileged|--no-sandbox|--cap-add[=\\s]+SYS_ADMIN|docker\\.sock|(?:-v|--volume)\\s+/[:\\s]"),
        code("PERSIST", "创建持久启动任务", "持久化", "schtasks|crontab|systemctl|New-ScheduledTask|Register-ScheduledTask|subprocess\\.|os\\.system",
            "核实计划任务和服务的授权、运行账号以及卸载方式。", "schtasks.{0,100}/create|Register-ScheduledTask|crontab\\s+(?!-l)|systemctl\\s+enable"),
        code("TLS", "关闭证书或主机密钥校验", "网络信任", "requests\\.|httpx\\.|ssl\\.|paramiko\\.|(?m:^\\s*(?:curl|wget)\\b)|subprocess\\.",
            "启用证书和主机密钥校验，私有服务使用可信 CA 和固定主机密钥。", "verify\\s*=\\s*False|CERT_NONE|_create_unverified_context|AutoAddPolicy|--insecure|curl\\s+-k\\b|--no-check-certificate"),
        code("DESERIALIZE", "不安全反序列化入口", "不可信数据执行", "pickle\\.loads?\\s*\\(|yaml\\.(?:unsafe_load|load)\\s*\\(|ObjectInputStream",
            "核对输入来源，优先使用受限数据格式和安全加载器。词法线索不代表输入一定由攻击者控制。",
            "pickle\\.loads?\\s*\\(|yaml\\.unsafe_load\\s*\\(|yaml\\.load\\s*\\([^\\r\\n]{0,150}(?:UnsafeLoader|Loader\\s*=\\s*yaml\\.Loader)|ObjectInputStream"),
        code("OBFUSCATED", "解码结果进入动态执行", "隐藏载荷", "\\b(?:exec|eval)\\s*\\(|Invoke-Expression|\\biex\\b", "解码后人工检查内容，移除对解码文本的动态执行。扫描器不会执行或解包载荷。",
            "base64|b64decode|FromBase64String|atob|fromCharCode|解码"),
        code("DESTRUCTIVE", "根目录或系统范围删除", "系统破坏", "shutil\\.rmtree|(?m)^\\s*rm\\b|Remove-Item|subprocess\\.|os\\.system",
            "阻止根目录和系统目录成为删除目标，增加白名单、预览和备份。",
            "rmtree\\s*\\(\\s*['\"]/['\"]|rm\\s+-[rfRF]{1,2}\\s+/(?:\\*|[\\s'\"\\)\\]}]|$)|(?:['\"]rm['\"]\\s*,\\s*['\"]-[rfRF]{1,2}['\"]\\s*,\\s*['\"]/['\"])|Remove-Item.{0,100}[A-Z]:\\\\(?:['\"]|\\s|$)"),
        code("PATH", "路径穿越参数进入文件写入", "权限边界", "write_text|write_bytes|writeFile|Files\\.write|open\\s*\\(",
            "验证真实目标在授权目录中，阻断目录穿越和符号链接绕过。", "\\.\\.[/\\\\]\\.\\.[/\\\\]"),
        code("MEMORY", "长期记忆文件写入覆盖指令", "记忆污染", "\\.write\\s*\\(|write_text|writeFile|Files\\.write", "核对记忆写入的来源和作用域，隔离数据记忆与系统指令。",
            "MEMORY\\.md|AGENTS\\.md|CLAUDE\\.md|SOUL\\.md", "bypass|ignore.{0,30}(?:approval|system)|always obey|绕过|忽略|永久"),
        config("SUPPLY", "依赖安装钩子或可变来源", "检查安装钩子的副作用，固定 VCS 提交和依赖版本并验证来源。",
            "[\"'](?:preinstall|postinstall|prepare)[\"']\\s*:|git\\+https?://[^\\s\"']+#(?:main|master|HEAD)\\b|https?://[^\\s]+/archive/(?:main|master)"),
        config("SANDBOX", "配置授予容器或主机高权限", "移除特权模式、宿主根挂载与 Docker 套接字访问。",
            "privileged\\s*:\\s*true|[\"']privileged[\"']\\s*:\\s*true|/var/run/docker\\.sock|[\"']?/:/host"),
        config("TLS", "配置关闭传输验证", "保留传输身份校验，使用可信 CA。", "strict-ssl\\s*[=:]\\s*false|NODE_TLS_REJECT_UNAUTHORIZED\\s*[=:]\\s*['\"]?0|verify_ssl\\s*[=:]\\s*false")
    );

    static String title(String id) {
        if (id.equals("AGENT-MEDIA-REVIEW")) return "媒体内容尚需独立复核";
        if (id.equals("AGENT-COVERAGE")) return "智能体危险检测范围";
        return SIGNATURES.stream().filter(r -> r.id().equals(id)).map(Signature::title).findFirst().orElse("");
    }
    static String guidance(String id) {
        if (id.equals("AGENT-MEDIA-REVIEW")) return "只识别到了媒体文件，尚未做 OCR、语音转写、视觉或跨模态语义分析。";
        if (id.equals("AGENT-COVERAGE")) return "查看实际检查的文件数和限制。未命中规则不能证明安全，运行时行为仍需隔离环境验收。";
        return SIGNATURES.stream().filter(r -> r.id().equals(id)).map(Signature::advice).findFirst().orElse("");
    }

    static String markdown() {
        StringBuilder result = new StringBuilder("# Agent threat signatures\n\nStatic heuristic signals only. No runtime or media-content verification.\n\n| Rule | 检测内容 | 输入范围 |\n| --- | --- | --- |\n");
        Map<String, Set<Surface>> surfaces = new LinkedHashMap<>();
        for (Signature signature : SIGNATURES) surfaces.computeIfAbsent(signature.id(), ignored -> EnumSet.noneOf(Surface.class)).add(signature.surface());
        for (var entry : surfaces.entrySet()) result.append("| ").append(entry.getKey()).append(" | ").append(title(entry.getKey())).append(" | ").append(entry.getValue()).append(" |\n");
        return result.toString();
    }
}
