package local.rpgpatrol;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public final class RouteStore {
    private final Path file;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private Data data = new Data();
    private Server server;
    public double radius = 4;
    public int idleSeconds = 10;
    public DetectionMode detectionMode = DetectionMode.MONSTERS;
    public PatrolMode patrolMode = PatrolMode.LOOP;
    public int walkingHotbarSlot = 2;
    public int combatHotbarSlot = 1;
    public boolean autoReconnectEnabled = true;
    public boolean autoRespawnEnabled;
    public List<AutomationRule> automationRules = new ArrayList<>();
    public boolean emergencyEscapeEnabled;
    public double emergencyHealthPercent = 50;
    public int emergencyDistance = 5;
    public int emergencyWaitSeconds = 5;
    public RouteStore(Path file) { this.file = file; }
    public void load() throws IOException {
        if (Files.exists(file)) {
            try {
                JsonObject root = new JsonParser().parse(new String(
                        Files.readAllBytes(file), StandardCharsets.UTF_8)).getAsJsonObject();
                Data loaded = gson.fromJson(root, Data.class);
                if (loaded == null || loaded.servers == null) throw new IllegalArgumentException("配置为空");
                for (Map.Entry<String, Server> entry : loaded.servers.entrySet()) {
                    Server s = entry.getValue();
                    if (s == null || s.routes == null) throw new IllegalArgumentException("路线数据损坏");
                    if (s.automationRules == null) s.automationRules = new ArrayList<>();
                    convertLogin(root.getAsJsonObject("servers").getAsJsonObject(entry.getKey()), s);
                    for (AutomationRule rule : s.automationRules) {
                        if (rule == null) throw new IllegalArgumentException("自动化规则损坏");
                        rule.validate();
                    }
                    for (Route r : s.routes) {
                        if (r == null || r.name == null || r.points == null || r.points.contains(null))
                            throw new IllegalArgumentException("点位数据损坏");
                    }
                }
                data = loaded;
            } catch (RuntimeException e) { throw new IOException("配置无法读取，原文件已保留", e); }
        }
    }
    private static void convertLogin(JsonObject source, Server target) {
        JsonElement commands = source.get("autoLoginCommands");
        if (commands == null || commands.isJsonNull()) return;
        AutomationRule rule = AutomationRule.loginPreset();
        rule.actions.clear();
        for (String line : commands.getAsString().split("\\R")) {
            String command = line.trim();
            if (!command.isEmpty()) rule.actions.add(new AutomationRule.Action(
                    AutomationRule.Type.COMMAND, command, ""));
        }
        if (rule.actions.isEmpty()) return;
        JsonElement enabled = source.get("autoLoginEnabled");
        rule.enabled = enabled != null && !enabled.isJsonNull() && enabled.getAsBoolean();
        rule.name = automationName(target.automationRules, rule.name);
        // Login must precede existing join rules that may require authentication.
        target.automationRules.add(0, rule);
    }
    public void bind(String key, double maxHealth) {
        if (!Double.isFinite(maxHealth) || maxHealth <= 0) {
            throw new IllegalArgumentException("角色最大血量必须大于 0");
        }
        server = data.servers.computeIfAbsent(key, k -> new Server());
        radius = Double.isFinite(server.radius) ? Math.max(0.5, Math.min(64, server.radius)) : 4;
        idleSeconds = Math.max(0, Math.min(3600, server.idleSeconds));
        detectionMode = server.detectionMode == null
                ? DetectionMode.fromLegacy(server.playerDetection) : server.detectionMode;
        patrolMode = server.patrolMode == null ? PatrolMode.LOOP : server.patrolMode;
        walkingHotbarSlot = validHotbarSlot(server.walkingHotbarSlot, 2);
        combatHotbarSlot = validHotbarSlot(server.combatHotbarSlot, 1);
        autoReconnectEnabled = server.autoReconnectEnabled;
        autoRespawnEnabled = server.autoRespawnEnabled;
        automationRules = server.automationRules;
        emergencyEscapeEnabled = server.emergencyEscapeEnabled;
        emergencyHealthPercent = server.emergencyHealthPercent != null
                ? HealthThreshold.validatePercent(server.emergencyHealthPercent)
                : server.emergencyHealthHearts == null ? 50
                : HealthThreshold.fromHearts(server.emergencyHealthHearts, maxHealth);
        server.emergencyHealthPercent = emergencyHealthPercent;
        server.emergencyHealthHearts = null;
        server.detectionMode = detectionMode;
        server.playerDetection = null;
        emergencyDistance = Math.max(1, Math.min(64, server.emergencyDistance));
        emergencyWaitSeconds = Math.max(0, Math.min(3600, server.emergencyWaitSeconds));
    }
    public List<Route> routes() { return server == null ? Collections.emptyList() : server.routes; }
    public Route selected() {
        if (server == null) return null;
        for (Route r : server.routes) if (r.name.equals(server.selected)) return r;
        return null;
    }
    public void select(String name) { requireServer(); server.selected = name; save(); }
    public void create(String name) {
        name = validName(name); requireServer();
        for (Route r : routes()) if (r.name.equals(name)) throw new IllegalArgumentException("已有同名路线");
        Route r = new Route(); r.name = name; server.routes.add(r); server.selected = name; save();
    }
    public void rename(String name) {
        name = validName(name); Route current = requireRoute();
        for (Route r : routes()) if (r != current && r.name.equals(name)) throw new IllegalArgumentException("已有同名路线");
        current.name = name; server.selected = name; save();
    }
    public void delete() {
        Route current = requireRoute(); server.routes.remove(current);
        server.selected = routes().isEmpty() ? null : routes().get(0).name; save();
    }
    public void movePoint(int index, int delta) {
        List<Point> points = requireRoute().points; int target = index + delta;
        if (index >= 0 && index < points.size() && target >= 0 && target < points.size()) {
            Collections.swap(points, index, target); save();
        }
    }
    public void deletePoint(int index) { requireRoute().points.remove(index); save(); }
    public void add(int x, int y, int z, int dimension) {
        requireRoute().points.add(new Point(x, y, z, dimension)); save();
    }
    public String importRoute(Route route) {
        requireServer();
        if (route == null || route.name == null || route.points == null || route.points.contains(null))
            throw new IllegalArgumentException("路线内容无效");
        String base = validName(route.name);
        String name = base;
        int suffix = 2;
        while (containsRoute(name)) {
            String ending = " (" + suffix++ + ")";
            name = base.substring(0, Math.min(base.length(), 40 - ending.length())) + ending;
        }
        Route imported = new Route();
        imported.name = name;
        for (Point point : route.points) imported.points.add(new Point(point.x, point.y, point.z, point.dimension));
        server.routes.add(imported);
        server.selected = name;
        save();
        return name;
    }
    public AutomationRule importAutomation(AutomationRule source) {
        requireServer();
        if (source == null) throw new IllegalArgumentException("规则内容无效");
        source.validate();
        AutomationRule imported = source.copy();
        imported.enabled = false;
        imported.name = automationName(automationRules, imported.name.trim());
        automationRules.add(imported);
        try { save(); }
        catch (RuntimeException e) { automationRules.remove(imported); throw e; }
        return imported;
    }
    private static String automationName(List<AutomationRule> rules, String base) {
        String name = base;
        int suffix = 2;
        while (containsAutomation(rules, name)) {
            String ending = " (" + suffix++ + ")";
            name = base.substring(0, Math.min(base.length(), 40 - ending.length())) + ending;
        }
        return name;
    }
    private static boolean containsAutomation(List<AutomationRule> rules, String name) {
        for (AutomationRule rule : rules) if (rule != null && name.equals(rule.name)) return true;
        return false;
    }
    private boolean containsRoute(String name) {
        for (Route route : server.routes) if (route.name.equals(name)) return true;
        return false;
    }
    private static int validHotbarSlot(int slot, int fallback) { return slot >= 1 && slot <= 9 ? slot : fallback; }
    public void save() {
        requireServer();
        HealthThreshold.validatePercent(emergencyHealthPercent);
        for (AutomationRule rule : automationRules) rule.validate();
        server.automationRules = automationRules;
        server.radius = radius;
        server.idleSeconds = idleSeconds;
        server.detectionMode = detectionMode;
        server.playerDetection = null;
        server.patrolMode = patrolMode;
        server.walkingHotbarSlot = validHotbarSlot(walkingHotbarSlot, 2);
        server.combatHotbarSlot = validHotbarSlot(combatHotbarSlot, 1);
        server.autoReconnectEnabled = autoReconnectEnabled;
        server.autoRespawnEnabled = autoRespawnEnabled;
        server.emergencyEscapeEnabled = emergencyEscapeEnabled;
        server.emergencyHealthPercent = emergencyHealthPercent;
        server.emergencyHealthHearts = null;
        server.emergencyDistance = Math.max(1, Math.min(64, emergencyDistance));
        server.emergencyWaitSeconds = Math.max(0, Math.min(3600, emergencyWaitSeconds));
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(tmp, gson.toJson(data).getBytes(StandardCharsets.UTF_8));
            try { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException e) { throw new IllegalStateException("路线保存失败：" + e.getMessage(), e); }
    }
    private String validName(String name) {
        if (name == null || name.trim().isEmpty() || name.trim().length() > 40)
            throw new IllegalArgumentException("路线名需为 1～40 个字符");
        return name.trim();
    }
    private void requireServer() { if (server == null) throw new IllegalStateException("请先进入世界"); }
    private Route requireRoute() { Route r = selected(); if (r == null) throw new IllegalStateException("请先创建或选择路线"); return r; }
    private static final class Data { Map<String, Server> servers = new LinkedHashMap<>(); }
    private static final class Server {
        List<Route> routes = new ArrayList<>();
        String selected;
        double radius = 4;
        int idleSeconds = 10;
        DetectionMode detectionMode;
        String playerDetection;
        PatrolMode patrolMode = PatrolMode.LOOP;
        int walkingHotbarSlot = 2;
        int combatHotbarSlot = 1;
        boolean autoReconnectEnabled = true;
        boolean autoRespawnEnabled;
        List<AutomationRule> automationRules = new ArrayList<>();
        boolean emergencyEscapeEnabled;
        Double emergencyHealthPercent;
        Double emergencyHealthHearts;
        int emergencyDistance = 5;
        int emergencyWaitSeconds = 5;
    }
    public static final class Route { public String name; public List<Point> points = new ArrayList<>(); }
    public static final class Point {
        public int x, y, z, dimension;
        public Point(int x, int y, int z, int dimension) { this.x=x; this.y=y; this.z=z; this.dimension=dimension; }
    }
}
