package local.rpgpatrol;

import java.util.ArrayList;
import java.util.List;

public final class AutomationRule {
    public enum Trigger {
        DEATH("死亡时", "无需参数"), RESPAWN("复活后", "无需参数"),
        JOIN("进入服务器", "无需参数"), LOW_HEALTH("血量低于", "百分比 0～100"),
        CHAT("收到聊天", "消息包含的文字");
        public final String label, hint;
        Trigger(String label, String hint) { this.label = label; this.hint = hint; }
        public Trigger next() { return values()[(ordinal() + 1) % values().length]; }
        public boolean needsValue() { return this == LOW_HEALTH || this == CHAT; }
    }
    public enum Type {
        WAIT("等待时间", "秒数", "无需填写", "1"),
        RESPAWN("请求重生", "无需填写", "无需填写", ""),
        WAIT_ALIVE("等待复活", "无需填写", "无需填写", ""),
        COMMAND("发送命令", "完整命令，以 / 开头", "无需填写", ""),
        SELECT_HOTBAR("切换栏位", "快捷栏 1～9", "无需填写", "1"),
        USE_ITEM("右键道具", "快捷栏 1～9", "道具名称，必填", "1"),
        WAIT_MENU("等待菜单", "菜单标题，必填", "无需填写", ""),
        CLICK_ITEM("点击菜单物品", "物品完整名称，必填", "当前菜单标题，必填", ""),
        CLICK_SLOT("点击菜单格子", "菜单格子，从 1 开始", "当前菜单标题，必填", "1"),
        CLOSE_MENU("关闭菜单", "无需填写", "无需填写", ""),
        WAIT_POSITION("等待到达", "维度 x y z 半径，以空格分隔", "无需填写", "0 0 64 0 5"),
        START_PATROL("启动巡逻", "无需填写", "无需填写", ""),
        STOP_PATROL("停止巡逻", "无需填写", "无需填写", "");
        public final String label, valueHint, contextHint, initialValue;
        Type(String label, String valueHint, String contextHint, String initialValue) {
            this.label = label; this.valueHint = valueHint; this.contextHint = contextHint;
            this.initialValue = initialValue;
        }
        public Type next() { return values()[(ordinal() + 1) % values().length]; }
        public boolean needsValue() {
            return this == WAIT || this == COMMAND || this == SELECT_HOTBAR || this == USE_ITEM
                    || this == WAIT_MENU || this == CLICK_ITEM || this == CLICK_SLOT || this == WAIT_POSITION;
        }
        public boolean needsContext() { return this == USE_ITEM || this == CLICK_ITEM || this == CLICK_SLOT; }
    }
    public static final class Action {
        public Type type = Type.WAIT;
        public String value = "1", context = "";
        public double timeoutSeconds = 30;
        public Action() {}
        public Action(Type type, String value, String context) {
            this.type = type; this.value = value; this.context = context;
        }
        public Action copy() {
            Action result = new Action(type, value, context);
            result.timeoutSeconds = timeoutSeconds; return result;
        }
        public String summary() {
            return type.label + (type.needsContext() ? " [" + context + "]" : "")
                    + (type.needsValue() ? "  " + value : "");
        }
        public void validate() {
            if (type == null) throw new IllegalArgumentException("请选择操作类型");
            seconds(timeoutSeconds, "操作超时", 0.1, 3600);
            if (type.needsValue()) required(value, type.valueHint);
            if (type.needsContext()) required(context, type.contextHint);
            switch (type) {
                case WAIT: number(value, "等待秒数", 0, 3600); break;
                case SELECT_HOTBAR: case USE_ITEM: integer(value, "快捷栏位", 1, 9); break;
                case CLICK_SLOT: integer(value, "菜单格子", 1, 54); break;
                case COMMAND:
                    if (!value.trim().startsWith("/") || value.trim().length() > 256
                            || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0)
                        throw new IllegalArgumentException("请输入一条以 / 开头的命令，最多 256 字符");
                    break;
                case WAIT_POSITION: position(value); break;
                default: break;
            }
        }
    }
    public boolean enabled;
    public String name = "新自动化";
    public Trigger trigger = Trigger.DEATH;
    public String triggerValue = "";
    public List<Action> actions = new ArrayList<>();
    public static AutomationRule loginPreset() {
        AutomationRule rule = new AutomationRule();
        rule.name = "自动登录";
        rule.trigger = Trigger.JOIN;
        rule.actions.add(new Action(Type.COMMAND, "/login ", ""));
        return rule;
    }
    public AutomationRule copy() {
        AutomationRule result = new AutomationRule();
        result.enabled = enabled; result.name = name; result.trigger = trigger;
        result.triggerValue = triggerValue;
        for (Action action : actions) result.actions.add(action.copy());
        return result;
    }
    public void validate() {
        required(name, "规则名称");
        if (name.length() > 40) throw new IllegalArgumentException("规则名称最多 40 字符");
        if (trigger == null) throw new IllegalArgumentException("请选择触发条件");
        if (trigger == Trigger.LOW_HEALTH) number(triggerValue, "触发血量百分比", 0, 100);
        if (trigger == Trigger.CHAT) required(triggerValue, "聊天触发文字");
        if (actions == null || actions.contains(null)) throw new IllegalArgumentException("操作列表无效");
        if (enabled && actions.isEmpty()) throw new IllegalArgumentException("启用规则前请添加操作");
        for (int i = 0; i < actions.size(); i++) {
            try { actions.get(i).validate(); } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("第 " + (i + 1) + " 个操作，" + e.getMessage());
            }
        }
    }
    static void required(String value, String label) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException(label + "不能为空");
    }
    static double number(String text, String label, double minimum, double maximum) {
        try { return seconds(Double.parseDouble(text.trim()), label, minimum, maximum); }
        catch (NullPointerException | NumberFormatException e) { throw new IllegalArgumentException(label + "请输入数字"); }
    }
    static double seconds(double value, String label, double minimum, double maximum) {
        if (!Double.isFinite(value) || value < minimum || value > maximum)
            throw new IllegalArgumentException(label + "需为 " + minimum + "～" + maximum);
        return value;
    }
    static int integer(String text, String label, int minimum, int maximum) {
        final int value;
        try { value = Integer.parseInt(text.trim()); }
        catch (NullPointerException | NumberFormatException e) { throw new IllegalArgumentException(label + "请输入整数"); }
        if (value < minimum || value > maximum) throw new IllegalArgumentException(label + "需为 " + minimum + "～" + maximum);
        return value;
    }
    static double[] position(String value) {
        String[] parts = value.trim().split("\\s+");
        if (parts.length != 5) throw new IllegalArgumentException("到达位置需填写维度、x、y、z、半径，共五个数字");
        return new double[] { integer(parts[0], "维度", Integer.MIN_VALUE, Integer.MAX_VALUE),
                number(parts[1], "x", -30000000, 30000000), number(parts[2], "y", -4096, 4096),
                number(parts[3], "z", -30000000, 30000000), number(parts[4], "半径", 0.1, 1024) };
    }
}
