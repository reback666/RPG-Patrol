package local.rpgpatrol;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class PatrolLogicCheck {
    public static void main(String[] args) throws Exception {
        checkDetectionModes();
        checkHealthThreshold();
        RouteProgress loop = new RouteProgress();
        int[] loopExpected = {1, 2, 3, 0, 1, 2, 3};
        for (int expected : loopExpected) check(loop.advance(4, PatrolMode.LOOP) == expected,
                "loop route advances to " + expected);
        RouteProgress pingPong = new RouteProgress();
        int[] pingPongExpected = {1, 2, 3, 2, 1, 0, 1, 2, 3};
        for (int expected : pingPongExpected) check(pingPong.advance(4, PatrolMode.PING_PONG) == expected,
                "ping-pong route advances to " + expected);
        RouteProgress singlePoint = new RouteProgress();
        check(singlePoint.advance(1, PatrolMode.PING_PONG) == 0
                && singlePoint.advance(1, PatrolMode.PING_PONG) == 0, "single-point ping-pong stays on its point");
        pingPong.reset();
        check(pingPong.advance(4, PatrolMode.PING_PONG) == 1, "route progress resets at the first point");
        RouteProgress skippedPingPong = new RouteProgress();
        skippedPingPong.advance(4, PatrolMode.PING_PONG);
        skippedPingPong.advance(4, PatrolMode.PING_PONG);
        skippedPingPong.advance(4, PatrolMode.PING_PONG);
        check(skippedPingPong.advance(4, PatrolMode.PING_PONG) == 2,
                "skipping a point at the route end keeps ping-pong direction");
        PatrolClock clock = new PatrolClock();
        clock.beginTravel(100);
        check(!clock.travelExpired(30099), "travel timeout before 30 seconds");
        check(clock.travelExpired(30100), "travel timeout at 30 seconds");
        check(!clock.clearForDuration(500, false, 5), "empty timer starts");
        check(!clock.clearForDuration(9000, true, 5), "occupied area resets timer");
        check(!clock.clearForDuration(9001, false, 5), "empty timer restarts");
        check(!clock.clearForDuration(13999, false, 5), "custom duration before timeout");
        check(clock.clearForDuration(14001, false, 5), "custom duration timeout");
        check(clock.remainingSeconds(14001, 5) == 0, "duration countdown reaches zero");
        clock.clearForDuration(15000, true, 0);
        check(clock.clearForDuration(15000, false, 0), "zero duration advances immediately");
        double[] away = EscapeDirection.awayFrom(Arrays.asList(new double[] {1, 0}, new double[] {0, 2}),
                new double[] {1, 0}, 0);
        check(Math.abs(away[0] + Math.sqrt(0.5)) < 1.0E-9
                && Math.abs(away[1] + Math.sqrt(0.5)) < 1.0E-9, "escape direction combines nearby targets");
        double[] fallback = EscapeDirection.awayFrom(Arrays.asList(new double[] {1, 0}, new double[] {-1, 0}),
                new double[] {1, 0}, 0);
        check(fallback[0] == -1 && fallback[1] == 0, "opposing targets fall back away from the nearest target");
        check(EscapeDirection.awayFrom(Arrays.asList(new double[] {0, 0}), new double[] {0, 0}, 0)[1] == -1,
                "overlapping target falls back behind the player");

        Path dir = Files.createTempDirectory("rpgpatrol-check");
        Path file = dir.resolve("routes.json");
        RouteStore store = new RouteStore(file);
        store.bind("server:example.test", 20);
        store.create("主线");
        store.add(1, 64, 2, 0);
        store.add(3, 65, 4, 0);
        store.movePoint(1, -1);
        check(store.selected().points.get(0).x == 3, "point reorder");
        store.rename("挂机");
        store.radius = 7.5;
        store.idleSeconds = 37;
        store.detectionMode = DetectionMode.NONE;
        store.patrolMode = PatrolMode.PING_PONG;
        store.autoReconnectEnabled = false;
        AutomationRule login = AutomationRule.loginPreset();
        login.enabled = true;
        login.actions.get(0).value = "/register pass pass";
        login.actions.add(new AutomationRule.Action(AutomationRule.Type.COMMAND, "/login pass", ""));
        store.automationRules.add(login);
        store.autoRespawnEnabled = true;
        store.emergencyEscapeEnabled = true;
        store.emergencyHealthPercent = 25.75;
        store.emergencyDistance = 7;
        store.emergencyWaitSeconds = 9;
        String shareCode = RouteShareCode.encode(store.selected());
        RouteStore.Route decoded = RouteShareCode.decode(shareCode);
        check("挂机".equals(decoded.name), "route share name round-trip");
        check(decoded.points.size() == 2 && decoded.points.get(0).x == 3
                && decoded.points.get(1).dimension == 0, "route share points round-trip");
        check("挂机 (2)".equals(store.importRoute(decoded)), "duplicate import gets a new name");
        check(store.selected().points.size() == 2, "import selects the copied route");
        store.select("挂机");
        store.save();
        RouteStore loaded = new RouteStore(file);
        loaded.load();
        loaded.bind("server:example.test", 20);
        check("挂机".equals(loaded.selected().name), "route name persisted");
        check(loaded.selected().points.size() == 2, "points persisted");
        check(loaded.radius == 7.5, "radius persisted");
        check(loaded.idleSeconds == 37, "custom idle duration persisted");
        check(loaded.detectionMode == DetectionMode.NONE, "detection mode persisted");
        check(loaded.patrolMode == PatrolMode.PING_PONG, "patrol mode persisted");
        check(!loaded.autoReconnectEnabled, "auto reconnect toggle persisted");
        check(loaded.automationRules.size() == 1 && loaded.automationRules.get(0).enabled
                && loaded.automationRules.get(0).trigger == AutomationRule.Trigger.JOIN
                && loaded.automationRules.get(0).actions.get(0).value.equals("/register pass pass")
                && loaded.automationRules.get(0).actions.get(1).value.equals("/login pass"),
                "login rule and command order persisted");
        check(loaded.autoRespawnEnabled, "auto respawn toggle persisted");
        check(loaded.emergencyEscapeEnabled && loaded.emergencyHealthPercent == 25.75
                && loaded.emergencyDistance == 7 && loaded.emergencyWaitSeconds == 9,
                "percentage emergency health threshold persists");
        for (DetectionMode mode : DetectionMode.values()) {
            loaded.detectionMode = mode;
            loaded.save();
            RouteStore reloaded = new RouteStore(file);
            reloaded.load();
            reloaded.bind("server:example.test", 200);
            check(reloaded.detectionMode == mode, "detection mode round-trip: " + mode);
            check(reloaded.emergencyHealthPercent == 25.75, "saved percentage is independent of max health");
            check(reloaded.patrolMode == PatrolMode.PING_PONG, "patrol mode round-trip");
        }
        loaded.bind("server:other.test", 200);
        check(loaded.selected() == null, "routes are isolated per server");
        check(loaded.idleSeconds == 10, "idle duration is isolated per server");
        check(loaded.detectionMode == DetectionMode.MONSTERS, "detection defaults to monsters per server");
        check(loaded.emergencyHealthPercent == 50, "new server defaults to 50 percent at any max health");
        check(loaded.patrolMode == PatrolMode.LOOP, "patrol mode defaults to loop per server");
        check(loaded.autoReconnectEnabled && loaded.automationRules.isEmpty() && !loaded.autoRespawnEnabled
                && !loaded.emergencyEscapeEnabled, "automation toggles default per server");
        Files.write(file, "{\"servers\":{\"existing\":{\"includePlayers\":false,\"routes\":[]}}}"
                .getBytes(StandardCharsets.UTF_8));
        RouteStore existing = new RouteStore(file);
        existing.load();
        existing.bind("existing", 20);
        check(existing.detectionMode == DetectionMode.MONSTERS, "existing config defaults to monster detection");
        checkLegacySettings(file);
        try {
            RouteShareCode.decode("RPGP1:invalid");
            throw new AssertionError("malformed route share code rejected");
        } catch (IllegalArgumentException expected) {
            // Invalid share codes must fail without changing stored routes.
        }
        Files.delete(file);
        Files.delete(dir);
        System.out.println("Patrol logic checks passed");
    }

    private static void checkDetectionModes() {
        boolean[][] expected = {
            {false, false, false, false},
            {false, true, false, true},
            {false, false, true, true},
            {false, true, true, true},
            {false, false, false, true}
        };
        check(DetectionMode.values().length == 5, "five detection choices available");
        for (DetectionMode mode : DetectionMode.values()) {
            for (int presence = 0; presence < 4; presence++) {
                boolean players = (presence & 2) != 0;
                boolean monsters = (presence & 1) != 0;
                boolean hit = expected[mode.ordinal()][presence];
                check(mode.matches(players, monsters) == hit, "mode truth table: " + mode + "/" + presence);
                TargetScan scan = new TargetScan(mode, 4);
                if (players) scan.add(true, 1, 0, 0);
                if (monsters) scan.add(false, 0, 0, 1);
                check(scan.matches() == hit, "scan aggregation: " + mode + "/" + presence);
                check((scan.escapeDirection(0) != null) == hit, "escape only follows a matching scan");
            }
            check(mode.next() == DetectionMode.values()[(mode.ordinal() + 1) % 5], "UI cycles " + mode);
        }
        TargetScan conjunction = new TargetScan(DetectionMode.PLAYERS_AND_MONSTERS, 4);
        conjunction.add(true, 1, 0, 0);
        conjunction.add(false, 0, 4.01, 0);
        check(!conjunction.matches(), "monster outside spherical radius does not complete AND");
        conjunction.add(false, 0, 4, 0);
        check(conjunction.matches(), "monster on radius boundary completes AND");
        TargetScan nextTick = new TargetScan(DetectionMode.PLAYERS_AND_MONSTERS, 4);
        nextTick.add(false, 1, 0, 0);
        check(!nextTick.matches(), "AND never combines player and monster from different scans");
        TargetScan overlapping = new TargetScan(DetectionMode.MONSTERS, 4);
        overlapping.add(false, 0, 0, 0);
        check(overlapping.escapeDirection(0)[1] == -1, "overlapping target preserves direction fallback");
    }

    private static void checkHealthThreshold() {
        check(HealthThreshold.parsePercent(" 25.5 ") == 25.5, "decimal percentage input");
        for (String invalid : new String[] {"", "abc", "-1", "100.01", "NaN", "Infinity"}) {
            try {
                HealthThreshold.parsePercent(invalid);
                throw new AssertionError("invalid percentage accepted: " + invalid);
            } catch (IllegalArgumentException expected) {
                // Invalid UI values must never reach saved settings.
            }
        }
        check(HealthThreshold.parsePercent("0") == 0 && HealthThreshold.parsePercent("100") == 100,
                "percentage endpoints accepted");
        check(!HealthThreshold.isBelow(50, 200, 25), "equal threshold keeps strict lower-than behavior");
        check(HealthThreshold.isBelow(49.9, 200, 25), "200 max health triggers below 50 at 25 percent");
        check(!HealthThreshold.isBelow(100, 200, 50) && HealthThreshold.isBelow(99.9, 200, 50),
                "200 max health triggers below 100 at 50 percent");
        check(HealthThreshold.isBelow(4.99, 20, 25), "normalized health follows the same percentage");
        check(!HealthThreshold.isBelow(1, 20, 0), "zero percent never triggers for living players");
        check(!HealthThreshold.isBelow(20, 20, 100) && HealthThreshold.isBelow(19.9, 20, 100),
                "100 percent triggers only below full health");
        check(!HealthThreshold.isBelow(1, 0, 50) && !HealthThreshold.isBelow(1, Double.NaN, 50),
                "invalid max health does not trigger");
        double migrated = HealthThreshold.fromHearts(5, 40);
        check(migrated == 25, "legacy hearts converted using client max health");
        for (double health : new double[] {0, 9.99, 10, 10.01, 40}) {
            check(HealthThreshold.isBelow(health, 40, migrated) == (health < 5 * 2),
                    "heart migration preserves the old threshold");
        }
    }

    private static void checkLegacySettings(Path file) throws Exception {
        Files.write(file, ("{\"servers\":{\"legacy\":{\"emergencyHealthHearts\":5,"
                + "\"playerDetection\":\"ALL\",\"routes\":[]},"
                + "\"other\":{\"emergencyHealthHearts\":5,\"playerDetection\":\"NONE\",\"routes\":[]}}}")
                .getBytes(StandardCharsets.UTF_8));
        RouteStore migrated = new RouteStore(file);
        migrated.load();
        migrated.bind("legacy", 40);
        check(migrated.emergencyHealthPercent == 25, "legacy server percent migrated");
        check(migrated.detectionMode == DetectionMode.PLAYERS_OR_MONSTERS, "legacy ALL becomes OR");
        migrated.save();
        RouteStore reloaded = new RouteStore(file);
        reloaded.load();
        reloaded.bind("legacy", 200);
        check(reloaded.emergencyHealthPercent == 25, "migration only converts hearts once");
        reloaded.bind("other", 20);
        check(reloaded.emergencyHealthPercent == 50, "unvisited servers retain their legacy unit until bound");
        check(reloaded.detectionMode == DetectionMode.MONSTERS, "old player exclusion maps to monster detection");
        reloaded.save();
        String saved = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        check(!saved.contains("emergencyHealthHearts") && !saved.contains("playerDetection"),
                "visited servers save only current percentage and detection fields");
        for (double percent : new double[] {0, 100}) {
            reloaded.emergencyHealthPercent = percent;
            reloaded.save();
            RouteStore endpoints = new RouteStore(file);
            endpoints.load();
            endpoints.bind("other", 20);
            check(endpoints.emergencyHealthPercent == percent, "percentage endpoint persists");
        }
        reloaded.emergencyHealthPercent = 101;
        try {
            reloaded.save();
            throw new AssertionError("out-of-range percentage saved");
        } catch (IllegalArgumentException expected) {
            // Save validates the business range independently of the UI.
        }
    }
    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
