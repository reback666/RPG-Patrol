package local.rpgpatrol;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.pathing.goals.GoalBlock;
import baritone.api.pathing.goals.GoalXZ;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;

final class EmergencyEscapeController {
    private enum State { IDLE, ESCAPE, WAIT, RETURN }
    private static final long RETURN_TIMEOUT_MILLIS = 30000;
    private static final long RETURN_RETRY_MILLIS = 2000;

    private final PatrolMod mod;
    private final Minecraft mc = Minecraft.getMinecraft();
    private final Supplier<IBaritone> baritone;
    private final LongSupplier clock;
    private State state = State.IDLE;
    private BlockPos origin;
    private BlockPos escapeGoal;
    private double originX;
    private double originZ;
    private int escapeDistance;
    private int originDimension;
    private long stateSince;
    private long returnRetryAt;
    private boolean armed = true;
    private boolean resumePatrol;

    EmergencyEscapeController(PatrolMod mod) {
        this(mod, () -> BaritoneAPI.getProvider().getPrimaryBaritone(),
                () -> System.nanoTime() / 1000000);
    }

    EmergencyEscapeController(PatrolMod mod, Supplier<IBaritone> baritone, LongSupplier clock) {
        this.mod = mod;
        this.baritone = baritone;
        this.clock = clock;
    }

    boolean active() {
        return state != State.IDLE;
    }

    String status() {
        switch (state) {
            case ESCAPE: return "紧急脱战：正在撤离";
            case WAIT: return "紧急脱战：等待返回";
            case RETURN: return "紧急脱战：返回原位";
            default: return "";
        }
    }

    void stop() {
        cancel();
    }

    void cancelManually(boolean resumePatrol) {
        if (state == State.IDLE) return;
        boolean shouldResume = resumePatrol && this.resumePatrol;
        cancel();
        if (shouldResume) mod.controller.resumeAfterEmergency();
    }

    void tick() {
        if (mc.player == null || mc.world == null || mc.player.isDead || mc.player.getHealth() <= 0) {
            cancel();
            return;
        }
        boolean lowHealth = HealthThreshold.isBelow(mc.player.getHealth(), mc.player.getMaxHealth(),
                mod.store.emergencyHealthPercent);
        if (!lowHealth) armed = true;
        if (state != State.IDLE && mc.player.dimension != originDimension) {
            cancel();
            return;
        }
        if (state == State.IDLE) {
            if (!mod.store.emergencyEscapeEnabled || !armed || !lowHealth) return;
            TargetScan scan = PatrolTargets.scan(mc.world.loadedEntityList, mc.player,
                    mod.store.detectionMode, mc.getConnection(), mc.player.posX, mc.player.posY,
                    mc.player.posZ, mod.store.radius);
            if (!scan.matches()) {
                armed = false;
                return;
            }
            double[] direction = scan.escapeDirection(mc.player.rotationYaw);
            beginEscape(direction[0], direction[1]);
            return;
        }
        if (state == State.ESCAPE) {
            if (reachedEscapeDistance()) {
                baritone.get().getPathingBehavior().cancelEverything();
                state = State.WAIT;
                stateSince = now();
            } else if (now() - stateSince >= 30000) {
                beginReturn();
            }
        } else if (state == State.WAIT) {
            if (!mod.store.emergencyEscapeEnabled
                    || now() - stateSince >= mod.store.emergencyWaitSeconds * 1000L) beginReturn();
        } else if (state == State.RETURN) {
            if (at(origin)) finish();
            else if (now() - stateSince >= RETURN_TIMEOUT_MILLIS) {
                finish();
                mod.message("返回原位超过 30 秒，本轮脱战已结束");
            } else if (now() >= returnRetryAt
                    && !baritone.get().getPathingBehavior().isPathing()
                    && !baritone.get().getPathingBehavior().getInProgress().isPresent()) {
                setGoal(origin);
                returnRetryAt = now() + RETURN_RETRY_MILLIS;
            }
        }
    }

    private void beginEscape(double awayX, double awayZ) {
        mod.controller.configureMovement();
        // Use the pathfinder's feet position for both the return goal and arrival check.
        origin = baritone.get().getPlayerContext().playerFeet();
        originX = mc.player.posX;
        originZ = mc.player.posZ;
        originDimension = mc.player.dimension;
        escapeDistance = mod.store.emergencyDistance;
        double goalDistance = escapeDistance + 2.0;
        escapeGoal = new BlockPos(mc.player.posX + awayX * goalDistance,
                mc.player.posY, mc.player.posZ + awayZ * goalDistance);
        resumePatrol = mod.controller.enabled();
        armed = false;
        state = State.ESCAPE;
        stateSince = now();
        baritone.get().getCustomGoalProcess()
                .setGoalAndPath(new GoalXZ(escapeGoal.getX(), escapeGoal.getZ()));
    }

    private void beginReturn() {
        if (state == State.RETURN || origin == null) return;
        state = State.RETURN;
        stateSince = now();
        returnRetryAt = stateSince + RETURN_RETRY_MILLIS;
        baritone.get().getPathingBehavior().cancelEverything();
        setGoal(origin);
    }

    private void setGoal(BlockPos goal) {
        baritone.get().getCustomGoalProcess()
                .setGoalAndPath(new GoalBlock(goal));
    }

    private boolean at(BlockPos goal) {
        return goal != null && mc.player.dimension == originDimension
                && goal.equals(baritone.get().getPlayerContext().playerFeet());
    }

    private boolean reachedEscapeDistance() {
        double dx = mc.player.posX - originX;
        double dz = mc.player.posZ - originZ;
        return mc.player.dimension == originDimension
                && dx * dx + dz * dz >= (double) escapeDistance * escapeDistance;
    }

    private void finish() {
        baritone.get().getPathingBehavior().cancelEverything();
        boolean shouldResume = resumePatrol;
        reset();
        if (shouldResume) mod.controller.resumeAfterEmergency();
    }

    private void cancel() {
        if (state != State.IDLE) {
            baritone.get().getPathingBehavior().cancelEverything();
            reset();
        }
    }

    private void reset() {
        state = State.IDLE;
        origin = null;
        escapeGoal = null;
        originX = 0;
        originZ = 0;
        escapeDistance = 0;
        originDimension = 0;
        returnRetryAt = 0;
        resumePatrol = false;
    }

    private long now() {
        return clock.getAsLong();
    }
}
