package local.rpgpatrol;

import java.util.ArrayList;
import java.util.List;

public final class AutomationShareCode {
    private static final String PREFIX = "RPGA1:";
    private AutomationShareCode() {}

    public static String encode(AutomationRule rule) {
        if (rule == null) throw new IllegalArgumentException("请先选择要复制的规则");
        rule.validate();
        if (rule.actions.isEmpty()) throw new IllegalArgumentException("请先添加操作");
        Share share = new Share();
        share.version = 1; share.name = rule.name; share.trigger = rule.trigger;
        share.triggerValue = rule.trigger.needsValue() ? rule.triggerValue : "";
        share.actions = new ArrayList<>();
        for (AutomationRule.Action action : rule.actions) {
            Step step = new Step();
            step.type = action.type; step.value = action.type.needsValue() ? action.value : "";
            step.context = action.type.needsContext() ? action.context : "";
            step.timeoutSeconds = action.timeoutSeconds; share.actions.add(step);
        }
        return ShareCodeCodec.encode(PREFIX, share);
    }

    public static AutomationRule decode(String code) {
        Share share = ShareCodeCodec.decode(PREFIX, code, Share.class);
        if (share == null || share.version == null || share.version != 1 || share.name == null
                || share.trigger == null || share.actions == null || share.actions.isEmpty())
            throw new IllegalArgumentException("规则码内容无效");
        AutomationRule rule = new AutomationRule();
        rule.name = share.name.trim(); rule.trigger = share.trigger;
        rule.triggerValue = share.triggerValue == null ? "" : share.triggerValue;
        for (Step step : share.actions) {
            if (step == null || step.type == null || step.timeoutSeconds == null)
                throw new IllegalArgumentException("规则码中的操作无效");
            AutomationRule.Action action = new AutomationRule.Action(step.type,
                    step.value == null ? "" : step.value, step.context == null ? "" : step.context);
            action.timeoutSeconds = step.timeoutSeconds; rule.actions.add(action);
        }
        rule.validate();
        return rule;
    }

    private static final class Share {
        Integer version;
        String name, triggerValue;
        AutomationRule.Trigger trigger;
        List<Step> actions;
    }
    private static final class Step {
        AutomationRule.Type type;
        String value, context;
        Double timeoutSeconds;
    }
}
