package local.rpgpatrol;

import baritone.api.IBaritone;
import baritone.api.behavior.IPathingBehavior;
import baritone.api.cache.IWorldData;
import baritone.api.pathing.calc.IPathFinder;
import baritone.api.pathing.goals.Goal;
import baritone.api.process.ICustomGoalProcess;
import baritone.api.utils.BetterBlockPos;
import baritone.api.utils.IPlayerContext;
import baritone.api.utils.IPlayerController;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeMap;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.World;

public final class EmergencyEscapeCheck {
    private static final BlockPos ORIGIN = new BlockPos(0, 64, 0);

    public static void main(String[] args) throws Exception {
        Fixture arrival = new Fixture();
        arrival.startReturn();
        arrival.player.posX = 0.5;
        arrival.player.posZ = 0.5;
        arrival.player.posY = 64.625;
        check(!arrival.player.getPosition().equals(ORIGIN), "reproduce entity position rounding mismatch");
        arrival.tick(1);
        check(!arrival.escape.active() && arrival.cancels == 2, "arrival uses pathfinder feet and releases movement");
        check(arrival.escape.status().isEmpty(), "arrival clears emergency HUD");

        Fixture retry = new Fixture();
        retry.startReturn();
        check(retry.cancels == 1 && retry.goals.size() == 1, "return releases escape path before submitting goal");
        check(retry.events.get(0).equals("cancel") && retry.events.get(1).equals("goal"), "cancel precedes return goal");
        check(retry.goals.get(0).isInGoal(ORIGIN) && !retry.goals.get(0).isInGoal(new BlockPos(0, 65, 0)),
                "return preserves vertical destination");
        retry.tick(1999);
        check(retry.goals.size() == 1, "stopped path has a retry delay");
        retry.tick(2000);
        check(retry.goals.size() == 2 && retry.escape.active(), "stopped path retries after two seconds");
        retry.tick(2001);
        check(retry.goals.size() == 2, "retries are throttled");
        for (long time = 4000; time < 30000; time += 2000) retry.tick(time);
        int beforeTimeout = retry.goals.size();
        retry.tick(30000);
        check(!retry.escape.active() && retry.goals.size() == beforeTimeout, "retries never extend the return deadline");
        check(retry.player.messages.size() == 1 && retry.player.messages.get(0).contains("30 秒"),
                "timeout reports an incomplete return");
        retry.tick(31000);
        check(retry.player.messages.size() == 1 && retry.goals.size() == beforeTimeout, "timeout is handled once");
        check(!(Boolean)get(retry.escape, "armed"), "failed return stays disarmed while health remains low");

        Fixture moving = new Fixture();
        moving.startReturn();
        moving.pathing = true;
        moving.tick(2000);
        check(moving.goals.size() == 1, "active paths are not interrupted by retry");
        moving.tick(29999);
        check(moving.escape.active(), "return remains active before deadline");
        moving.tick(30000);
        check(!moving.escape.active(), "stuck active paths also have a finite deadline");

        Fixture calculating = new Fixture();
        calculating.startReturn();
        calculating.calculating = true;
        calculating.tick(2000);
        check(calculating.goals.size() == 1, "path calculation is not interrupted");
        calculating.calculating = false;
        calculating.tick(2001);
        check(calculating.goals.size() == 2, "failed calculation restarts pathing");

        Fixture boundary = new Fixture();
        boundary.startReturn();
        boundary.player.posX = 0.5;
        boundary.player.posZ = 0.5;
        boundary.tick(30000);
        check(!boundary.escape.active() && boundary.player.messages.isEmpty(), "arrival wins over timeout at deadline");

        Fixture floor = new Fixture();
        floor.startReturn();
        floor.player.posX = 0.5;
        floor.player.posZ = 0.5;
        floor.player.posY = 65;
        floor.tick(1);
        check(floor.escape.active(), "same horizontal position on another floor is not arrival");
        floor.escape.cancelManually(false);
        check(!floor.escape.active() && floor.cancels == 2, "manual cancellation releases return path");

        Fixture dimension = new Fixture();
        dimension.startReturn();
        dimension.player.dimension = 1;
        dimension.tick(1);
        check(!dimension.escape.active() && dimension.goals.size() == 1, "dimension change cancels without retry");
        Fixture death = new Fixture();
        death.startReturn();
        death.player.isDead = true;
        death.tick(1);
        check(!death.escape.active(), "death clears return state");
        Fixture disconnected = new Fixture();
        disconnected.startReturn();
        disconnected.mc.world = null;
        disconnected.tick(1);
        check(!disconnected.escape.active(), "disconnect clears return state");

        Fixture wait = new Fixture();
        wait.prepare("ESCAPE");
        set(wait.escape, "originX", 0.5);
        set(wait.escape, "originZ", 0.5);
        set(wait.escape, "escapeDistance", 5);
        wait.tick(1000);
        check(wait.escape.status().contains("等待返回"), "reaching escape distance starts wait");
        wait.tick(5999);
        check(wait.goals.isEmpty(), "wait lasts configured duration");
        wait.tick(6000);
        check(wait.goals.size() == 1 && wait.escape.status().contains("返回原位"), "wait starts return");
        wait.tick(36000);
        check(!wait.escape.active(), "return deadline starts after wait");

        Fixture escapeTimeout = new Fixture();
        escapeTimeout.prepare("ESCAPE");
        set(escapeTimeout.escape, "escapeDistance", 100);
        escapeTimeout.tick(30000);
        check(escapeTimeout.goals.size() == 1 && escapeTimeout.escape.status().contains("返回原位"),
                "escape timeout starts a return");
        escapeTimeout.tick(60000);
        check(!escapeTimeout.escape.active(), "escape and return timeouts cannot loop forever");
        System.out.println("Emergency escape return checks passed");
    }

    private static final class Fixture {
        final Minecraft mc;
        final TestPlayer player;
        final EmergencyEscapeController escape;
        final List<Goal> goals = new ArrayList<>();
        final List<String> events = new ArrayList<>();
        long time;
        int cancels;
        boolean pathing;
        boolean calculating;

        Fixture() throws Exception {
            mc = allocate(Minecraft.class);
            Field singleton = Minecraft.class.getDeclaredField("instance");
            singleton.setAccessible(true);
            singleton.set(null, mc);
            player = allocate(TestPlayer.class);
            player.messages = new ArrayList<>();
            Field data = Entity.class.getDeclaredField("dataManager");
            data.setAccessible(true);
            EntityDataManager manager = new EntityDataManager(player);
            data.set(player, manager);
            Field health = EntityLivingBase.class.getDeclaredField("HEALTH");
            health.setAccessible(true);
            @SuppressWarnings("unchecked")
            DataParameter<Float> healthParameter = (DataParameter<Float>)health.get(null);
            manager.register(healthParameter, 5.0F);
            Field attributes = EntityLivingBase.class.getDeclaredField("attributeMap");
            attributes.setAccessible(true);
            AttributeMap attributeMap = new AttributeMap();
            attributeMap.registerAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(20);
            attributes.set(player, attributeMap);
            player.posX = 10.5;
            player.posY = 64;
            player.posZ = 0.5;
            mc.player = player;
            mc.world = allocate(WorldClient.class);
            PatrolMod mod = allocate(PatrolMod.class);
            set(mod, "mc", mc);
            mod.store = new RouteStore(Paths.get("unused-return-check.json"));
            mod.store.emergencyHealthPercent = 50;
            mod.store.emergencyEscapeEnabled = true;
            mod.store.emergencyWaitSeconds = 5;
            IPlayerContext context = new TestContext(player);
            ICustomGoalProcess process = proxy(ICustomGoalProcess.class, (object, method, args) -> {
                if (method.getName().equals("setGoalAndPath")) {
                    goals.add((Goal)args[0]);
                    events.add("goal");
                    return null;
                }
                throw new AssertionError("unexpected goal call " + method.getName());
            });
            IPathingBehavior behavior = proxy(IPathingBehavior.class, (object, method, args) -> {
                switch (method.getName()) {
                    case "cancelEverything": cancels++; events.add("cancel"); return true;
                    case "isPathing": return pathing;
                    case "getInProgress":
                        return calculating ? Optional.of(proxy(IPathFinder.class, (o, m, a) -> null)) : Optional.empty();
                    default: throw new AssertionError("unexpected path call " + method.getName());
                }
            });
            IBaritone baritone = proxy(IBaritone.class, (object, method, args) -> {
                switch (method.getName()) {
                    case "getCustomGoalProcess": return process;
                    case "getPathingBehavior": return behavior;
                    case "getPlayerContext": return context;
                    default: throw new AssertionError("unexpected baritone call " + method.getName());
                }
            });
            escape = new EmergencyEscapeController(mod, () -> baritone, () -> time);
            mod.emergencyEscape = escape;
        }

        void prepare(String state) throws Exception {
            Field field = EmergencyEscapeController.class.getDeclaredField("state");
            field.setAccessible(true);
            for (Object value : field.getType().getEnumConstants()) {
                if (value.toString().equals(state)) field.set(escape, value);
            }
            set(escape, "origin", ORIGIN);
            set(escape, "originDimension", 0);
            set(escape, "armed", false);
        }

        void startReturn() throws Exception {
            prepare("WAIT");
            set(escape, "stateSince", -5000L);
            tick(0);
        }

        void tick(long now) { time = now; escape.tick(); }
    }

    private static final class TestContext implements IPlayerContext {
        private final EntityPlayerSP player;
        TestContext(EntityPlayerSP player) { this.player = player; }
        @Override public Minecraft minecraft() { return Minecraft.getMinecraft(); }
        @Override public EntityPlayerSP player() { return player; }
        @Override public IPlayerController playerController() { return null; }
        @Override public World world() { return null; }
        @Override public IWorldData worldData() { return null; }
        @Override public RayTraceResult objectMouseOver() { return null; }
        @Override public BetterBlockPos viewerPos() { return playerFeet(); }
    }

    public static final class TestPlayer extends EntityPlayerSP {
        List<String> messages;
        public TestPlayer() { super(null, null, null, null, null); }
        @Override public void sendMessage(ITextComponent message) { messages.add(message.getUnformattedText()); }
    }

    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler));
    }

    private static Object get(Object object, String name) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }

    private static void set(Object object, String name, Object value) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(object, value);
    }

    private static <T> T allocate(Class<T> type) throws Exception {
        // Exercise the controller without starting Minecraft or loading user world data.
        Class<?> unsafeType = Class.forName("sun.misc.Unsafe");
        Field singleton = unsafeType.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        return type.cast(unsafeType.getMethod("allocateInstance", Class.class).invoke(singleton.get(null), type));
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
