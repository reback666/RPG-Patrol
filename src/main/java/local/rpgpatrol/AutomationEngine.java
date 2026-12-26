package local.rpgpatrol;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

final class AutomationEngine {
    enum Result { DONE, WAIT }
    interface Environment {
        Object connection();
        String server();
        boolean present();
        boolean dead();
        boolean aliveReady();
        double healthPercent();
        boolean editing();
        void begin();
        default void finish(boolean completed) {}
        default String waitingReason(AutomationRule.Action action) { return ""; }
        Result perform(AutomationRule.Action action, boolean firstAttempt, long elapsedMillis);
        void message(String text);
    }
    private static final class Run {
        final AutomationRule source, rule;
        Run(AutomationRule source) { this.source = source; this.rule = source.copy(); }
    }
    private final Supplier<List<AutomationRule>> rules;
    private final Environment environment;
    private final LongSupplier clock;
    private final ArrayDeque<Run> pending = new ArrayDeque<>();
    private final Set<AutomationRule> low = Collections.newSetFromMap(new IdentityHashMap<AutomationRule, Boolean>());
    private Object connection;
    private String server;
    private boolean wasDead, observed;
    private Run active;
    private int step;
    private long stepSince;
    private boolean attempted;
    private String status = "";
    AutomationEngine(Supplier<List<AutomationRule>> rules, Environment environment, LongSupplier clock) {
        this.rules = rules; this.environment = environment; this.clock = clock;
    }
    boolean busy() { return active != null || !pending.isEmpty(); }
    String status() { return status; }
    void cancel(String reason) {
        boolean running = busy();
        pending.clear(); active = null; attempted = false;
        if (running) { status = reason; environment.finish(false); environment.message(reason); }
    }
    private void reset() {
        cancel("连接已变化，自动化已取消");
        connection = null; server = null; observed = false; wasDead = false; low.clear();
    }
    private boolean available(AutomationRule rule) { return rule.enabled && rules.get().contains(rule); }
    private void enqueue(AutomationRule rule) {
        if (!available(rule) || rule.actions.isEmpty()) return;
        if (active != null && active.source == rule) return;
        for (Run run : pending) if (run.source == rule) return;
        try { rule.validate(); pending.add(new Run(rule)); }
        catch (IllegalArgumentException e) { environment.message("自动化配置无效，" + e.getMessage()); }
    }
    private void fire(AutomationRule.Trigger trigger) {
        for (AutomationRule rule : rules.get()) if (rule.trigger == trigger) enqueue(rule);
    }
    void onChat(String text) {
        if (connection == null || environment.connection() != connection || !environment.server().equals(server)) return;
        for (AutomationRule rule : rules.get()) {
            if (rule.enabled && rule.trigger == AutomationRule.Trigger.CHAT
                    && rule.triggerValue != null && !rule.triggerValue.trim().isEmpty()
                    && text.contains(rule.triggerValue.trim())) enqueue(rule);
        }
    }
    void tick() {
        Object current = environment.connection();
        if (current == null) { reset(); return; }
        String currentServer = environment.server();
        if (current != connection || !currentServer.equals(server)) {
            reset(); connection = current; server = currentServer;
        }
        if (!environment.present()) {
            if (active != null && clock.getAsLong() - stepSince >= 30000) fail("世界加载超时");
            return;
        }
        if (!observed) { observed = true; fire(AutomationRule.Trigger.JOIN); }
        boolean dead = environment.dead();
        if (dead && !wasDead) {
            cancel("角色死亡，当前自动化已取消");
            wasDead = true; fire(AutomationRule.Trigger.DEATH);
        } else if (!dead && wasDead && environment.aliveReady()) {
            wasDead = false; fire(AutomationRule.Trigger.RESPAWN);
        }
        low.removeIf(rule -> !rules.get().contains(rule));
        for (AutomationRule rule : rules.get()) {
            if (!rule.enabled || rule.trigger != AutomationRule.Trigger.LOW_HEALTH) { low.remove(rule); continue; }
            boolean below = !dead && environment.healthPercent() < AutomationRule.number(
                    rule.triggerValue, "触发血量百分比", 0, 100);
            if (below && low.add(rule)) enqueue(rule);
            if (!below) low.remove(rule);
        }
        pending.removeIf(run -> !available(run.source));
        if (active != null && !available(active.source)) {
            status = "规则已关闭或删除，本次执行已取消";
            environment.finish(false); environment.message(status); active = null;
        }
        if (environment.editing()) return;
        long now = clock.getAsLong();
        if (active == null) {
            active = pending.poll();
            if (active == null) return;
            step = 0; attempted = false; stepSince = now;
            environment.begin();
        }
        AutomationRule.Action action = active.rule.actions.get(step);
        status = active.rule.name + " · " + (step + 1) + "/" + active.rule.actions.size() + " " + action.type.label;
        long elapsed = now - stepSince;
        long limit = (long) (action.timeoutSeconds * 1000);
        if (action.type == AutomationRule.Type.WAIT)
            limit = Math.max(limit, (long) (Double.parseDouble(action.value.trim()) * 1000) + 1000);
        try {
            if (elapsed >= limit) {
                String reason = environment.waitingReason(action);
                fail("等待超时" + (reason.isEmpty() ? "" : "，" + reason)); return;
            }
            Result result = environment.perform(action, !attempted, elapsed);
            attempted = true;
            if (result == Result.DONE) {
                step++; attempted = false; stepSince = now;
                if (step == active.rule.actions.size()) {
                    status = active.rule.name + " 执行完成";
                    active = null; environment.finish(true); environment.message(status);
                }
            }
        } catch (RuntimeException e) { fail(e.getMessage() == null ? "操作失败" : e.getMessage()); }
    }
    private void fail(String reason) {
        String message = status + "，" + reason + "，本次执行已停止";
        active = null; pending.clear(); status = message; environment.finish(false); environment.message(message);
    }
}
