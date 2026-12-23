package com.instancescale.a2a.constant;

/**
 * A2A 协议常量：Agent Card 字段、JSON-RPC 方法、参数 key 的统一集中定义。
 *
 * <p>避免字符串硬编码散落在各处，保证 A2A 协议字段名的一致性。
 * 所有 Agent 间通信的 JSON 字段名均在此定义。</p>
 *
 * <p>常量分类：</p>
 * <ul>
 *   <li>Agent Card 字段：name、description、url、version、skills 等；</li>
 *   <li>JSON-RPC 通用字段：jsonrpc、method、params、id、result、error；</li>
 *   <li>RPC 方法名：tasks/send、tasks/get、tasks/cancel；</li>
 *   <li>RPC 参数 key：id、sessionId、skillId、history；</li>
 *   <li>路由相关：agentName、reason；</li>
 *   <li>Task/Message 结构字段：state、statusMessage、parts、text、type 等。</li>
 * </ul>
 */
public final class AgentConstants {
    private AgentConstants() {}

    // Agent card 字段
    public static final String NAME = "name";
    public static final String DESCRIPTION = "description";
    public static final String URL = "url";
    public static final String VERSION = "version";
    public static final String STREAMING = "streaming";
    public static final String PUSH_NOTIFICATIONS = "pushNotifications";
    public static final String DEFAULT_INPUT_MODES = "defaultInputModes";
    public static final String DEFAULT_OUTPUT_MODES = "defaultOutputModes";
    public static final String SKILLS = "skills";

    // Skill 字段
    public static final String ID = "id";
    public static final String TAGS = "tags";
    public static final String EXAMPLES = "examples";
    public static final String INPUT_MODES = "inputModes";
    public static final String OUTPUT_MODES = "outputModes";

    // JSON-RPC 通用字段
    public static final String JSONRPC = "jsonrpc";
    public static final String METHOD = "method";
    public static final String PARAMS = "params";
    public static final String RPC_ID = "id";
    public static final String ERROR = "error";
    public static final String MESSAGE = "message";
    public static final String RESULT = "result";

    // RPC 方法名
    public static final String TASKS_SEND = "tasks/send";
    public static final String TASKS_GET = "tasks/get";
    public static final String TASKS_CANCEL = "tasks/cancel";

    // RPC 参数 key
    public static final String TASK_ID = "id";
    public static final String SESSION_ID = "sessionId";
    public static final String SKILL_ID = "skillId";
    public static final String HISTORY = "history";

    // 路由相关
    public static final String AGENT_NAME = "agentName";
    public static final String REASON = "reason";

    // Agent列表API返回字段
    public static final String COUNT = "count";
    public static final String AGENTS = "agents";
    public static final String CARD = "card";

    // Task / Message 结构
    public static final String STATE = "state";
    public static final String STATUS_MESSAGE = "statusMessage";
    public static final String PARTS = "parts";
    public static final String TEXT = "text";
    public static final String TYPE = "type";
    public static final String ROLE = "role";
    public static final String DATA = "data";

    // Skill路由入参
    public static final String SKILL_IDS = "skillIds";
}