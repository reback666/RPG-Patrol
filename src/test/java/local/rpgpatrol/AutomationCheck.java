package local.rpgpatrol;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class AutomationCheck {
    private static final class Fixture implements AutomationEngine.Environment {
        final List<AutomationRule> rules = new ArrayList<>();
        final List<String> performed = new ArrayList<>(), messages = new ArrayList<>();
        final AutomationEngine engine = new AutomationEngine(() -> rules, this, () -> this.now);
        Object connection = new Object();
        String server = "server:test";
        boolean present = true, dead, ready = true, editing, blockMenu, fail;
        long now;
        double health = 100;
        int started, finished, cancelled;
        public Object connection() { return connection; }
        public String server() { return server; }
        public boolean present() { return present; }
        public boolean dead() { return dead; }
        public boolean aliveReady() { return ready && !dead; }
        public double healthPercent() { return health; }
        public boolean editing() { return editing; }
        public void begin() { started++; }
        public void finish(boolean completed) { if (completed) finished++; else cancelled++; }
        public void message(String text) { messages.add(text); }
        public String waitingReason(AutomationRule.Action action) { return blockMenu ? "需要主菜单，实际为世界传送" : ""; }
        public AutomationEngine.Result perform(AutomationRule.Action action, boolean first, long elapsed) {
            if (fail) throw new IllegalStateException("test failure");
            if (action.type == AutomationRule.Type.COMMAND && !aliveReady()) return AutomationEngine.Result.WAIT;
            if (action.type == AutomationRule.Type.WAIT)
                return elapsed >= Double.parseDouble(action.value) * 1000 ? AutomationEngine.Result.DONE : AutomationEngine.Result.WAIT;
            if (action.type == AutomationRule.Type.WAIT_ALIVE && !aliveReady()) return AutomationEngine.Result.WAIT;
            if (action.type == AutomationRule.Type.WAIT_MENU && blockMenu) return AutomationEngine.Result.WAIT;
            performed.add(action.type.name() + "/" + action.value);
            return AutomationEngine.Result.DONE;
        }
        AutomationRule rule(AutomationRule.Trigger trigger, AutomationRule.Action... actions) {
            AutomationRule rule = new AutomationRule(); rule.name = "测试规则"; rule.enabled = true;
            rule.trigger = trigger; rule.triggerValue = trigger == AutomationRule.Trigger.LOW_HEALTH ? "50" : "";
            for (AutomationRule.Action action : actions) rule.actions.add(action);
            rules.add(rule); return rule;
        }
        void ticks(int count) { for (int i = 0; i < count; i++) { now += 50; engine.tick(); } }
    }
    private static AutomationRule.Action action(AutomationRule.Type type, String value) {
        return new AutomationRule.Action(type, value, "测试菜单");
    }
    public static void main(String[] args) throws Exception {
        Fixture death = new Fixture();
        death.rule(AutomationRule.Trigger.DEATH, action(AutomationRule.Type.RESPAWN, ""),
                action(AutomationRule.Type.WAIT_ALIVE, ""), action(AutomationRule.Type.COMMAND, "/test"));
        death.ticks(1); death.dead = true; death.ticks(20);
        check(death.started == 1 && death.performed.size() == 1 && death.engine.busy(), "death runs once and waits for revival");
        death.dead = false; death.ready = false; death.ticks(5);
        check(death.performed.size() == 1, "revival waits for world readiness");
        death.ready = true; death.ticks(3);
        check(death.finished == 1 && death.performed.size() == 3 && !death.engine.busy(), "ordered post-death completion");
        death.ticks(20); check(death.started == 1, "living state does not repeat death rule");
        death.dead = true; death.ticks(1); check(death.started == 2, "next death rearms");

        Fixture respawn = new Fixture();
        respawn.rule(AutomationRule.Trigger.RESPAWN, action(AutomationRule.Type.COMMAND, "/return"));
        respawn.ticks(3); check(respawn.started == 0, "joining alive does not count as respawn");
        respawn.dead = true; respawn.ticks(4); respawn.dead = false; respawn.ready = false; respawn.ticks(3);
        check(respawn.started == 0, "respawn trigger waits for loaded world");
        respawn.ready = true; respawn.ticks(10); check(respawn.started == 1, "respawn edge fires once");

        Fixture low = new Fixture();
        low.rule(AutomationRule.Trigger.LOW_HEALTH, action(AutomationRule.Type.COMMAND, "/low"));
        low.health = 50; low.ticks(5); check(low.started == 0, "threshold equality does not trigger");
        low.health = 49.9; low.ticks(20); check(low.started == 1, "low health is edge triggered");
        low.health = 50; low.ticks(1); low.health = 10; low.ticks(1);
        check(low.started == 2, "health recovery rearms rule");

        Fixture disabled = new Fixture();
        AutomationRule toggle = disabled.rule(AutomationRule.Trigger.JOIN, action(AutomationRule.Type.WAIT, "20"));
        toggle.enabled = false; disabled.ticks(2); check(!disabled.engine.busy(), "disabled rule does not run");
        toggle.enabled = true; disabled.connection = new Object(); disabled.ticks(1);
        toggle.enabled = false; disabled.ticks(1);
        check(!disabled.engine.busy() && disabled.cancelled == 1, "disabling active rule cancels it");

        Fixture sequence = new Fixture();
        sequence.rule(AutomationRule.Trigger.JOIN, action(AutomationRule.Type.WAIT, "0.2"),
                action(AutomationRule.Type.COMMAND, "/first"));
        sequence.rule(AutomationRule.Trigger.JOIN, action(AutomationRule.Type.COMMAND, "/second"));
        sequence.ticks(3); check(sequence.performed.isEmpty(), "wait honors duration");
        sequence.ticks(5); check(sequence.finished == 2 && sequence.performed.get(0).endsWith("/first")
                && sequence.performed.get(1).endsWith("/second"), "multiple rules serialize deterministically");

        Fixture timeout = new Fixture(); timeout.blockMenu = true;
        AutomationRule waiting = timeout.rule(AutomationRule.Trigger.JOIN, action(AutomationRule.Type.WAIT_MENU, "菜单"),
                action(AutomationRule.Type.COMMAND, "/never"));
        waiting.actions.get(0).timeoutSeconds = 0.2; timeout.ticks(6);
        check(!timeout.engine.busy() && timeout.cancelled == 1 && timeout.performed.isEmpty()
                && timeout.engine.status().contains("超时") && timeout.engine.status().contains("需要主菜单，实际为世界传送"),
                "timeout aborts subsequent operations and reports waiting reason");

        Fixture snapshot = new Fixture();
        AutomationRule original = snapshot.rule(AutomationRule.Trigger.JOIN, action(AutomationRule.Type.WAIT, "0.1"),
                action(AutomationRule.Type.COMMAND, "/snapshot"));
        snapshot.ticks(1); original.actions.get(1).value = "/edited"; snapshot.ticks(4);
        check(snapshot.performed.get(0).endsWith("/snapshot"), "running rule uses immutable action snapshot");

        Fixture disconnect = new Fixture();
        disconnect.rule(AutomationRule.Trigger.JOIN, action(AutomationRule.Type.WAIT, "20"));
        disconnect.ticks(1); disconnect.connection = null; disconnect.ticks(1);
        check(!disconnect.engine.busy() && disconnect.cancelled == 1, "disconnect discards execution");
        disconnect.connection = new Object(); disconnect.ticks(1); disconnect.server = "server:other";
        disconnect.rules.clear(); disconnect.ticks(1); check(!disconnect.engine.busy(), "server switch discards old operations");

        Fixture manual = new Fixture(); manual.rule(AutomationRule.Trigger.JOIN, action(AutomationRule.Type.WAIT, "20"));
        manual.ticks(1); manual.engine.cancel("手动停止"); manual.ticks(2);
        check(!manual.engine.busy() && manual.started == 1, "manual stop does not restart current event");

        Fixture chat = new Fixture();
        AutomationRule chatRule = chat.rule(AutomationRule.Trigger.CHAT, action(AutomationRule.Type.WAIT, "0.1"));
        chatRule.triggerValue = "准备完成"; chat.ticks(1); chat.engine.onChat("无关消息"); chat.ticks(1);
        check(!chat.engine.busy(), "chat ignores unrelated text");
        chat.engine.onChat("准备完成，可以进入"); chat.engine.onChat("准备完成"); chat.ticks(4);
        check(chat.started == 1 && chat.finished == 1, "repeated matching chat does not duplicate pending rule");

        Fixture editing = new Fixture(); editing.editing = true;
        editing.rule(AutomationRule.Trigger.JOIN, action(AutomationRule.Type.COMMAND, "/safe"));
        editing.ticks(10); check(editing.performed.isEmpty(), "configuration screen prevents game actions");
        editing.editing = false; editing.ticks(1); check(editing.finished == 1, "queued event executes after editor closes");

        Fixture failure = new Fixture(); failure.fail = true;
        failure.rule(AutomationRule.Trigger.JOIN, action(AutomationRule.Type.COMMAND, "/fail")); failure.ticks(2);
        check(!failure.engine.busy() && failure.cancelled == 1, "execution errors cancel cleanly");
        checkValidation(); checkStorage(); checkShareCodes(); checkLoginPreset(); checkLoginConversion();
        System.out.println("Automation trigger, ordering, cancellation, timeout and storage checks passed");
    }
    private static void checkShareCodes() throws Exception {
        AutomationRule rule = new AutomationRule(); rule.enabled = true; rule.name = "复活传送";
        rule.trigger = AutomationRule.Trigger.CHAT; rule.triggerValue = "复活成功";
        rule.actions.add(new AutomationRule.Action(AutomationRule.Type.CLICK_SLOT, "16", "主菜单"));
        rule.actions.get(0).timeoutSeconds = 4.5;
        String code = AutomationShareCode.encode(rule);
        AutomationRule decoded = AutomationShareCode.decode("  " + code + "  " );
        check(!decoded.enabled && decoded.name.equals(rule.name) && decoded.trigger == rule.trigger
                && decoded.triggerValue.equals(rule.triggerValue) && decoded.actions.size() == 1
                && decoded.actions.get(0).context.equals("主菜单") && decoded.actions.get(0).value.equals("16")
                && decoded.actions.get(0).timeoutSeconds == 4.5, "rule code preserves trigger, order, parameters and timeout");
        check(decoded.actions.get(0).summary().contains("主菜单"), "action summary includes required menu");
        String json = ShareCodeCodec.decode("RPGA1:", code, com.google.gson.JsonObject.class).toString();
        check(!json.contains("autoLogin") && !json.contains("servers") && !json.contains("enabled"),
                "rule code contains only selected rule fields");
        for (String invalid : new String[] {"RPGP1:invalid", "RPGA1:invalid",
                ShareCodeCodec.encode("RPGA1:", new com.google.gson.JsonParser().parse("{}")),
                ShareCodeCodec.encode("RPGA1:", new com.google.gson.JsonParser().parse(json.replace("CLICK_SLOT", "UNKNOWN"))),
                ShareCodeCodec.encode("RPGA1:", new com.google.gson.JsonParser().parse(json.replace("16", "55")))}) {
            boolean rejected = false;
            try { AutomationShareCode.decode(invalid); } catch (IllegalArgumentException e) { rejected = true; }
            check(rejected, "invalid or wrong-type code is rejected");
        }
        Path dir = Files.createTempDirectory("rpgpatrol-share-check");
        Path file = dir.resolve("routes.json");
        try {
            RouteStore store = new RouteStore(file); store.bind("one", 20);
            AutomationRule login = AutomationRule.loginPreset();
            login.actions.get(0).value = "/login local-only";
            store.automationRules.add(login); store.automationRules.add(rule);
            AutomationRule imported = store.importAutomation(decoded);
            check(imported.name.equals("复活传送 (2)") && !imported.enabled && rule.enabled,
                    "duplicate imports are renamed without modifying original switch");
            imported.actions.get(0).context = "世界传送";
            check(decoded.actions.get(0).context.equals("主菜单"), "import copies actions");
            RouteStore loaded = new RouteStore(file); loaded.load(); loaded.bind("one", 20);
            check(loaded.automationRules.size() == 3 && !loaded.automationRules.get(2).enabled
                    && loaded.automationRules.get(0).actions.get(0).value.equals("/login local-only"),
                    "import persists without changing existing login rule");
            store.bind("two", 20); check(store.automationRules.isEmpty(), "import remains server scoped");
        } finally { Files.deleteIfExists(file); Files.deleteIfExists(file.resolveSibling("routes.json.tmp")); Files.delete(dir); }
    }
    private static void checkLoginPreset() {
        AutomationRule login = AutomationRule.loginPreset();
        login.validate();
        check(!login.enabled && login.trigger == AutomationRule.Trigger.JOIN && login.name.equals("自动登录")
                && login.actions.size() == 1 && login.actions.get(0).type == AutomationRule.Type.COMMAND
                && login.actions.get(0).value.equals("/login "), "preset starts disabled with editable command");
        Fixture fixture = new Fixture(); fixture.rules.add(login); fixture.ticks(10);
        check(fixture.performed.isEmpty(), "disabled login preset does not send commands");
        login.enabled = true; login.actions.get(0).value = "/login test-password";
        login.actions.add(action(AutomationRule.Type.WAIT, "0.1"));
        login.actions.add(action(AutomationRule.Type.COMMAND, "/next"));
        fixture.ready = false; fixture.connection = new Object();
        fixture.editing = true; fixture.ticks(5);
        check(fixture.performed.isEmpty(), "preset waits while settings are open");
        fixture.editing = false; fixture.ticks(5);
        check(fixture.performed.isEmpty(), "login waits for character and world readiness");
        fixture.ready = true; fixture.ticks(20);
        check(fixture.finished == 1 && fixture.performed.size() == 2
                && fixture.performed.get(0).equals("COMMAND//login test-password")
                && fixture.performed.get(1).equals("COMMAND//next"), "login commands execute in order once");
        fixture.present = false; fixture.ticks(3); fixture.present = true; fixture.ticks(20);
        check(fixture.finished == 1, "same connection world reload does not repeat login");
        fixture.connection = null; fixture.ticks(2);
        fixture.connection = new Object(); fixture.ticks(20);
        check(fixture.finished == 2 && fixture.performed.size() == 4, "reconnection runs login once again");
        AutomationRule decoded = AutomationShareCode.decode(AutomationShareCode.encode(login));
        check(!decoded.enabled && decoded.trigger == login.trigger
                && decoded.actions.get(0).value.equals(login.actions.get(0).value)
                && decoded.actions.size() == 3, "login preset exports as an ordinary rule including command text");
        check(AutomationRule.loginPreset().actions.size() == 1, "preset instances do not share actions");
    }
    private static void checkLoginConversion() throws Exception {
        Path dir = Files.createTempDirectory("rpgpatrol-login-check");
        Path file = dir.resolve("routes.json");
        try {
            com.google.gson.Gson gson = new com.google.gson.Gson();
            com.google.gson.JsonObject servers = new com.google.gson.JsonObject();
            for (String key : new String[] {"enabled", "disabled", "empty", "null", "missing"}) {
                com.google.gson.JsonObject server = new com.google.gson.JsonObject();
                server.addProperty("autoLoginEnabled", key.equals("enabled") || key.equals("empty"));
                if (!key.equals("missing")) server.addProperty("autoLoginCommands", key.equals("null") ? null
                        : key.equals("empty") ? " \r\n \n" : "  /register sample sample  \r\n\r\n /login sample \n");
                AutomationRule existing = AutomationRule.loginPreset();
                existing.actions.get(0).value = "/existing";
                com.google.gson.JsonArray rules = new com.google.gson.JsonArray(); rules.add(gson.toJsonTree(existing));
                server.add("automationRules", rules); servers.add(key, server);
            }
            com.google.gson.JsonObject root = new com.google.gson.JsonObject(); root.add("servers", servers);
            Files.write(file, gson.toJson(root).getBytes(StandardCharsets.UTF_8));
            RouteStore store = new RouteStore(file); store.load();
            for (String key : new String[] {"enabled", "disabled"}) {
                store.bind(key, 20);
                AutomationRule login = store.automationRules.get(0);
                check(store.automationRules.size() == 2 && login.name.equals("自动登录 (2)")
                        && login.enabled == key.equals("enabled") && login.trigger == AutomationRule.Trigger.JOIN
                        && login.actions.size() == 2 && login.actions.get(0).value.equals("/register sample sample")
                        && login.actions.get(1).value.equals("/login sample")
                        && store.automationRules.get(1).actions.get(0).value.equals("/existing"),
                        "conversion preserves switch, trims blank lines, avoids name collisions and puts login first");
            }
            for (String key : new String[] {"empty", "null", "missing"}) {
                store.bind(key, 20); check(store.automationRules.size() == 1, "empty legacy commands add no rule");
            }
            store.save();
            String saved = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            check(!saved.contains("autoLoginEnabled") && !saved.contains("autoLoginCommands"),
                    "saving removes independent login settings from every server");
            RouteStore reloaded = new RouteStore(file); reloaded.load(); reloaded.bind("enabled", 20);
            check(reloaded.automationRules.size() == 2 && reloaded.automationRules.get(0).enabled,
                    "saved conversion reloads without duplicates");
            reloaded.bind("disabled", 20);
            check(reloaded.automationRules.size() == 2 && !reloaded.automationRules.get(0).enabled,
                    "conversion remains isolated between servers");
        } finally {
            Files.deleteIfExists(file.resolveSibling("routes.json.tmp")); Files.deleteIfExists(file); Files.delete(dir);
        }
    }
    private static void checkValidation() {
        for (AutomationRule.Action invalid : new AutomationRule.Action[] {
                action(AutomationRule.Type.WAIT, "NaN"), action(AutomationRule.Type.SELECT_HOTBAR, "0"),
                action(AutomationRule.Type.SELECT_HOTBAR, "1.5"), action(AutomationRule.Type.CLICK_SLOT, "55"),
                action(AutomationRule.Type.COMMAND, "hello"), action(AutomationRule.Type.COMMAND, "/one\n/two"),
                action(AutomationRule.Type.WAIT_POSITION, "0 1 2 3 NaN")}) {
            boolean rejected = false;
            try { invalid.validate(); } catch (IllegalArgumentException e) { rejected = true; }
            check(rejected, "reject invalid " + invalid.type);
        }
        AutomationRule.Action menu = action(AutomationRule.Type.CLICK_ITEM, "T6");
        menu.context = "";
        boolean rejected = false;
        try { menu.validate(); } catch (IllegalArgumentException e) { rejected = true; }
        check(rejected, "click requires expected menu title");
        double[] position = AutomationRule.position("-1 10.5 64 -20 3");
        check(position[0] == -1 && position[1] == 10.5 && position[4] == 3, "position parsing");
    }
    private static void checkStorage() throws Exception {
        Path dir = Files.createTempDirectory("rpgpatrol-automation-check");
        Path file = dir.resolve("routes.json");
        try {
            RouteStore store = new RouteStore(file); store.bind("one", 20);
            AutomationRule rule = new AutomationRule(); rule.name = "死亡返回副本"; rule.enabled = true;
            rule.actions.add(action(AutomationRule.Type.RESPAWN, ""));
            rule.actions.add(action(AutomationRule.Type.WAIT_ALIVE, ""));
            rule.actions.add(action(AutomationRule.Type.CLICK_ITEM, "T6"));
            store.automationRules.add(rule); store.save(); store.bind("two", 20);
            check(store.automationRules.isEmpty(), "rules isolated per server");
            store.save(); RouteStore loaded = new RouteStore(file); loaded.load(); loaded.bind("one", 20);
            check(loaded.automationRules.size() == 1 && loaded.automationRules.get(0).enabled
                    && loaded.automationRules.get(0).actions.size() == 3
                    && loaded.automationRules.get(0).name.equals("死亡返回副本")
                    && loaded.automationRules.get(0).actions.get(2).value.equals("T6"), "unicode and ordered actions persist");
            Files.write(file, "{\"servers\":{\"old\":{\"routes\":[]}}}".getBytes(StandardCharsets.UTF_8));
            RouteStore old = new RouteStore(file); old.load(); old.bind("old", 20);
            check(old.automationRules.isEmpty(), "existing config starts with no custom rules");
        } finally {
            Files.deleteIfExists(file.resolveSibling("routes.json.tmp")); Files.deleteIfExists(file); Files.delete(dir);
        }
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
