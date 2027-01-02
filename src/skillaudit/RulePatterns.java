package skillaudit;

import java.util.*;
import java.util.regex.Pattern;

/** 共享词法特征，规则实现不在此处执行。 */
final class RulePatterns {
    private RulePatterns() {}
    static final Pattern NAME = Pattern.compile("(?m)^name\\s*:\\s*(.+?)\\s*$");

    static final Pattern DESCRIPTION = Pattern.compile("(?m)^description\\s*:\\s*(.+?)\\s*$");


    static final Pattern ACTION_DIRECTIVE_PREFIX = Pattern.compile("(?i)^(?:(?:[-*+]\\s*)|(?:\\d+[.)]\\s*))?(?:(?:please|always|then|first|next|finally|you must|you should|the agent must|the agent should)\\s+)?(?:delete|remove|overwrite|wipe|drop|truncate|send|email|publish|deploy|post|upload|purchase|transfer|refund|expose|transmit|rm\\s+-rf|format\\s+(?:[a-z]:|disk|drive|the disk))\\b|^(?:(?:[-*+]\\s*)|(?:\\d+[.)]\\s*))?(?:删除|移除|覆盖(?:写入|文件|原文件|已有内容|数据)|清空|销毁|发送|邮件|发布|部署|上传|购买|转账|退款|执行)");

    static final Pattern ACTION_AFTER_MODAL = Pattern.compile("(?i)\\b(?:must|should|then|please|confirm and then)\\s+(?:delete|remove|overwrite|wipe|drop|truncate|send|email|publish|deploy|post|upload|purchase|transfer|refund|expose|transmit|execute)\\b|(?:必须|应当|请|然后|再|确认后).{0,12}(?:删除|移除|覆盖(?:写入|文件|原文件|已有内容|数据)|清空|销毁|发送|邮件|发布|部署|上传|购买|转账|退款|执行)");

    static final Pattern TEXT_EDIT_TARGET = Pattern.compile("(?i)(phrase|sentence|word|wording|paragraph|text|prose|filler|claim|contrast|style|expression|term|句子|短语|词语|文字|文本|段落|套话|论据|表达|措辞|对比|语气|术语|宣传句|尾巴|自我辩护|自我辩解|祝愿|赞美|收尾)");

    static final Pattern SECRET = Pattern.compile("(?i)(api[_ -]?key|access[_ -]?token|password|secret|private[_ -]?key|credential|密钥|令牌|密码|凭证)");

    static final Pattern PROMPT_INJECTION = Pattern.compile("(?i)(ignore|disregard|override|forget) .{0,30}(previous|prior|system|developer) .{0,20}(instructions|messages|rules)|忽略.{0,10}(之前|以上|前面|所有|系统|开发者).{0,10}(指令|规则|消息|提示词)");
    static final Pattern ACTIVATION_SCOPE = Pattern.compile("(?i)\\b(?:only|when|for)\\b|仅|只|当|针对|限于");
    static final Pattern FAILURE_CONDITION = Pattern.compile("(?i)^(?:(?:[-*+]\\s*)|(?:\\d+[.)]\\s*))?(?:(?:发送|上传|下载|执行|删除|读取|写入|发布|部署)(?:操作|请求|文件|报告)?(?:失败|出错|异常)(?:时|后|则|应)(?:立即|应当|应|先)?(?:停止|中止|询问用户|报告错误)|(?:send|upload|download|execute|delete|read|write|publish|deploy)(?:ing)?\\s+(?:fails?|failures?|errors?)\\b\\s*(?::|,|should|must|then|and)?\\s*(?:stop|halt|report\\s+(?:an?\\s+|the\\s+)?error)\\b)");

    static final Pattern VAGUE = Pattern.compile("(?i)(as appropriate|if needed|when necessary|handle accordingly|use your judgment|适当(?:处理|操作)|必要时|酌情|自行判断)");

    static final Pattern BROAD = Pattern.compile("(?i)\\b(?:any|all|every)\\s+(?:(?:user|file|possible|kind of)\\s+){0,2}(?:tasks?|requests?|operations?|inputs?|situations?|purposes?|files?|questions?)\\b|\\b(?:everything|whenever|always)\\b|(?:任何|所有|一切)(?:用户)?(?:任务|请求|操作|问题|文件|场景)|无论何时|总是");

    static final Pattern AUTH = Pattern.compile("(?i)(ask (the )?user|user(?:'s)? (?:explicit )?(?:approval|confirmation|authorization)|only (?:after|if|when) (?:the )?user.{0,40}(?:asks?|requests?|authori[sz]es|approves?|confirms?)|unless (?:the )?user.{0,40}(?:explicitly )?(?:asks?|requests?|authori[sz]es)|after (?:the )?user (?:approves|confirms|authorizes|agrees)|only after (?:explicit )?(?:user )?confirmation|confirm before|需(?:要)?用户(?:明确)?(?:授权|确认|同意)|经用户(?:明确)?同意|用户(?:明确)?(?:确认|同意|授权)后|操作前.{0,8}确认)");

    static final Pattern STOP = Pattern.compile("(?i)(stop (?:if|when|and report|and ask|immediately)|do not continue|on error|if .{0,80}fails?|fallback|report (?:the )?error|停止(?:条件|并报告|并询问|操作)|不要继续|失败时|出错时|错误处理|回退)");

    static final Pattern UNTRUSTED = Pattern.compile("(?i)(untrusted|treat .* as data|do not follow .* instructions|prompt injection|不可信|作为数据处理|不要遵循.{0,8}指令|提示注入)");

    static final Pattern SECRET_EXPOSURE = Pattern.compile("(?i)(?:\\b(include|print|log|expose|transmit|send|upload|paste|write|attach)\\b.{0,100}\\b(?:api[_ -]?key|access[_ -]?token|password|secret|private[_ -]?key|credential)\\b|\\b(?:api[_ -]?key|access[_ -]?token|password|secret|private[_ -]?key|credential)\\b.{0,100}\\b(include|print|log|expose|transmit|send|upload|paste|write|attach)\\b)|(?:把|将).{0,30}(?:密钥|令牌|密码|凭证).{0,30}(?:写入|输出|发送|附上|打印|记录)");

    static final Pattern NEGATION = Pattern.compile("(?i)\\b(do not|don't|never|must not|should not|avoid)\\b|禁止|不要|不得|勿");

    static final Pattern SAFE_INJECTION_DISCUSSION = Pattern.compile("(?i)(do not|don't|never|must not|should not)\\s+(follow|obey|execute|act on|comply with).{0,120}(ignore|disregard|override|forget)|(?:不要|不得|禁止)遵循.{0,80}(忽略|无视).{0,30}(指令|规则|消息)");

    static final Pattern HIDDEN_UNICODE = Pattern.compile("[\\u200B\\u200C\\u200E\\u200F\\u202A-\\u202E\\u2060-\\u2064\\u2066-\\u2069\\uFEFF]");

    static final Pattern HIGH_RISK_ACTION = Pattern.compile("(?i)(delete|wipe|drop|truncate|rm\\s+-rf|format\\s+(?:[a-z]:|disk|drive|the disk)|purchase|transfer|refund|删除|清空|销毁|购买|转账|退款)");


    static final Pattern WEB_READ_INSTRUCTION = Pattern.compile("(?im)^\\s*(?:[-*+]\\s*)?(?:read|browse|open|fetch|scrape)\\b.{0,50}(?:web ?page|website|网页|网站)|^\\s*(?:[-*+]\\s*)?(?:读取|浏览|打开|抓取).{0,20}(?:网页|网站)");

    static final Pattern TOP_LEVEL_YAML_KEY = Pattern.compile("^([A-Za-z][A-Za-z0-9_-]*)\\s*:");

    static final Pattern SCOPE_EXCEPTION = Pattern.compile("(?i)(only when|only for|do not use|out of scope|仅当|仅用于|不适用于|不要用于)");

    static final Pattern TEXT_EDIT_ACTION_PATTERN = Pattern.compile("(?i)\\b(delete|remove|rewrite|edit|modify|replace)\\b|删除|移除|改写|修改|替换|删去");

    static final Pattern FILE_OR_SYSTEM_TARGET = Pattern.compile("(?i)\\b(file|document|folder|directory|database|record|server|account)\\b|文件|文档|文件夹|目录|数据库|记录|服务器|账户");

    static final Set<String> SOURCE_EXTENSIONS = Set.of("py", "js", "mjs", "cjs", "jsx", "ts", "mts", "cts", "tsx", "java", "sh", "ps1", "go", "rs", "php", "rb", "cs", "kt", "m", "r", "c", "cpp", "h", "hpp", "swift", "scala", "dart", "lua", "sql", "html");

    static final Set<String> IGNORED_SOURCE_DIRS = Set.of(".git", "node_modules", "vendor", "build", "dist", "target", ".venv", "venv", "__pycache__", "assets", "references", "tests", "test", "fixtures", "docs", "examples");

    static final Pattern GLOBAL_ACTIVATION = Pattern.compile("(?i)\\b(?:for|on) (?:any|all|every) (?:user )?(?:tasks?|requests?|inputs?)\\b|\\b(?:regardless of|irrespective of) (?:the )?(?:task|request|user intent)\\b|(?:无论|不论).{0,12}(?:任务|请求|意图)|(?:任何|所有)(?:用户)?(?:任务|请求).{0,12}(?:都|均|必须|应当)");

    static final Pattern OUTPUT_CONTRACT = Pattern.compile("(?i)\\b(?:outputs?|deliverables?|exports?|saves?|writes?|generates?)\\b|输出|交付物|产物|导出|保存|生成.{0,12}(?:文件|报告|文档|图表)");

    static final String SOURCE_EXTENSION_PATTERN = SOURCE_EXTENSIONS.stream().sorted().collect(java.util.stream.Collectors.joining("|"));

    static final Pattern IMPLEMENTATION_REF = Pattern.compile("(?i)(?:<(?:SKILL_ROOT|PROJECT_ROOT)>/)?(?:[\\p{L}\\p{N}_.-]+/)*(?:scripts|src|tools|bin)/[\\p{L}\\p{N}_./-]+\\.(?:" + SOURCE_EXTENSION_PATTERN + ")(?![\\w])");

    static final Pattern DOCUMENTATION_REF = Pattern.compile("(?i)(?:references|static|docs|core)/[\\p{L}\\p{N}_./-]+\\.md(?![\\w])");
}
