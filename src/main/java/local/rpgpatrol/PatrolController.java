package local.rpgpatrol;

import baritone.api.BaritoneAPI;
import baritone.api.Settings;
import baritone.api.pathing.goals.GoalBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiDisconnected;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.client.multiplayer.ServerData;

public final class PatrolController {
    private enum State { STOPPED, PAUSED, TRAVEL, WAIT, DEAD, RECONNECT }
    private final PatrolMod mod;
    private final Minecraft mc = Minecraft.getMinecraft();
    private final PatrolClock clock = new PatrolClock();
    private State state = State.STOPPED;
    private final RouteProgress progress = new RouteProgress();
    private long retryAt;
    private boolean guiHeld;
    private ServerData reconnectServer;
    private String activeServer;
    private String detail = "";
    private Integer originalHotbarSlot;
    public PatrolController(PatrolMod mod) { this.mod = mod; }
    private long now() { return System.nanoTime()/1000000; }
    public boolean enabled() { return state != State.STOPPED && state != State.PAUSED; }
    public void toggle() {
        if (mod.emergencyEscape.active()) { mod.message("紧急脱战中，暂不能启停巡逻"); return; }
        if (enabled()) {
            cancel();
            state = State.PAUSED;
            restoreHotbarSlot();
            detail = "";
            mod.message("巡逻已暂停；恢复时继续第 " + (progress.index() + 1) + " 站");
            return;
        }
        if (mc.player == null || mc.world == null) { mod.message("请先进入世界"); return; }
        RouteStore.Route route = mod.store.selected();
        if (route == null || route.points.isEmpty()) { mod.message("请先创建路线并添加点位"); return; }
        boolean resuming = state == State.PAUSED && progress.index() < route.points.size();
        if (!resuming) progress.reset();
        if (originalHotbarSlot == null) originalHotbarSlot = mc.player.inventory.currentItem;
        activeServer = mod.serverKey();
        reconnectServer = mc.getCurrentServerData();
        configureMovement();
        beginTravel();
        if (resuming) {
            mod.message("巡逻已恢复，继续前往第 " + (progress.index() + 1) + " 站");
        } else {
            mod.message(mod.store.autoRespawnEnabled ? "巡逻已启动；死亡后将自动重生" : "巡逻已启动；死亡后请手动复活");
        }
    }
    public boolean canSkipCurrentPoint() {
        RouteStore.Route route = mod.store.selected();
        return !mod.emergencyEscape.active() && route != null && !route.points.isEmpty()
                && progress.index() < route.points.size()
                && (state == State.TRAVEL || state == State.WAIT || state == State.PAUSED);
    }
    public void skipCurrentPoint() {
        if (!canSkipCurrentPoint()) return;
        boolean paused = state == State.PAUSED;
        cancel();
        progress.advance(mod.store.selected().points.size(), mod.store.patrolMode);
        detail = "";
        if (paused) {
            mod.message("已跳过，恢复时前往第 " + (progress.index() + 1) + " 站");
        } else {
            beginTravel();
            mod.message("已跳过本站，正在前往第 " + (progress.index() + 1) + " 站");
        }
    }
    public void stop() { cancel(); restoreHotbarSlot(); originalHotbarSlot=null; state=State.STOPPED; progress.reset(); detail=""; reconnectServer=null; activeServer=null; guiHeld=false; }
    void pauseForAutomation() {
        if (!enabled()) return;
        cancel(); restoreHotbarSlot(); state = State.PAUSED; detail = ""; guiHeld = false;
    }
    private void restoreHotbarSlot() {
        if (originalHotbarSlot != null && mc.player != null) mc.player.inventory.currentItem = originalHotbarSlot;
    }
    void configureMovement() {
        Settings s = BaritoneAPI.getSettings();
        s.allowBreak.value=false; s.allowPlace.value=false; s.allowSprint.value=true;
        s.allowParkour.value=true; s.allowParkourPlace.value=false; s.allowWaterBucketFall.value=false;
        s.allowInventory.value=false; s.allowDownward.value=false; s.maxFallHeightNoWater.value=3;
        s.chatControl.value=false; s.chatControlAnyway.value=false;
    }
    private void cancel() {
        if (mod.emergencyEscape != null && mod.emergencyEscape.active()) return;
        BaritoneAPI.getProvider().getPrimaryBaritone().getPathingBehavior().cancelEverything();
    }
    private RouteStore.Point point() { return mod.store.selected().points.get(progress.index()); }
    private void path() {
        RouteStore.Point p=point();
        if (p.dimension == mc.player.dimension)
            BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoalAndPath(new GoalBlock(p.x,p.y,p.z));
    }
    private void beginTravel() {
        cancel(); state=State.TRAVEL; detail=""; clock.beginTravel(now());
        if (mc.player != null) mc.player.inventory.currentItem=mod.store.walkingHotbarSlot-1;
        guiHeld=mc.currentScreen!=null;
        if (!guiHeld && mc.player != null && !mc.player.isDead) path();
    }
    private void next(boolean failed) {
        if (failed) mod.message("第 " + (progress.index()+1) + " 站超时，跳过");
        progress.advance(mod.store.selected().points.size(), mod.store.patrolMode);
        beginTravel();
    }
    public void tick() {
        if (!enabled()) return;
        if (mod.automation != null && mod.automation.busy()) return;
        if (mc.player == null || mc.world == null) {
            if (reconnectServer == null || !mod.store.autoReconnectEnabled) { stop(); return; }
            if (mc.currentScreen instanceof GuiMainMenu || mc.currentScreen instanceof GuiMultiplayer) { stop(); return; }
            if (state != State.RECONNECT) { cancel(); state=State.RECONNECT; retryAt=now()+30000; }
            if (mc.currentScreen instanceof GuiDisconnected && now()>=retryAt) {
                retryAt=now()+30000;
                mc.displayGuiScreen(new GuiConnecting(new GuiMultiplayer(new GuiMainMenu()), mc, reconnectServer));
            }
            return;
        }
        if (!mod.serverKey().equals(activeServer)) { stop(); mod.message("服务器已变化，巡逻停止"); return; }
        RouteStore.Route r=mod.store.selected();
        if (r == null || r.points.isEmpty() || progress.index()>=r.points.size()) { stop(); return; }
        if (mc.player.isDead || mc.player.getHealth()<=0) {
            if (state != State.DEAD) { cancel(); restoreHotbarSlot(); state=State.DEAD; mod.message(mod.store.autoRespawnEnabled ? "已死亡，正在自动重生；复活后从第一站开始" : "已死亡，等待手动复活；复活后从第一站开始"); }
            return;
        }
        if (state == State.DEAD || state == State.RECONNECT) { progress.reset(); beginTravel(); }
        if (mod.emergencyEscape.active()) return;
        if (mc.currentScreen != null) {
            if (!guiHeld) { cancel(); guiHeld=true; }
            return;
        }
        if (guiHeld) { guiHeld=false; beginTravel(); }
        RouteStore.Point p=point();
        double dx=mc.player.posX-(p.x+0.5), dy=mc.player.posY-p.y, dz=mc.player.posZ-(p.z+0.5);
        boolean arrived=p.dimension==mc.player.dimension && dx*dx+dz*dz<=0.85*0.85 && Math.abs(dy)<1.0;
        if (state==State.TRAVEL) {
            if (arrived) { cancel(); state=State.WAIT; }
            else if (clock.travelExpired(now())) { next(true); return; }
            else return;
        }
        if (state==State.WAIT) {
            if (!arrived) { beginTravel(); return; }
            boolean occupied = PatrolTargets.scan(mc.world.loadedEntityList, mc.player,
                    mod.store.detectionMode, mc.getConnection(), p.x + 0.5, p.y, p.z + 0.5,
                    mod.store.radius).matches();
            mc.player.inventory.currentItem = (occupied
                    ? mod.store.combatHotbarSlot : mod.store.walkingHotbarSlot) - 1;
            if (clock.clearForDuration(now(), occupied, mod.store.idleSeconds)) { next(false); return; }
            detail=occupied ? "附近有活体，停留" : "空闲 " + clock.remainingSeconds(now(), mod.store.idleSeconds) + " 秒后换站";
        }
    }
    void resumeAfterEmergency() {
        if (state == State.TRAVEL || state == State.WAIT) beginTravel();
    }
    public String status() {
        if (mod.emergencyEscape != null && mod.emergencyEscape.active()) return mod.emergencyEscape.status();
        switch(state) {
            case PAUSED: return "已暂停";
            case TRAVEL: return guiHeld ? "界面打开，暂停移动" : "正在前往站点";
            case WAIT: return guiHeld ? "界面打开，暂停巡逻" : detail;
            case DEAD: return "等待手动复活";
            case RECONNECT: return "等待重连（"+Math.max(0,(retryAt-now()+999)/1000)+" 秒）";
            default: return "已停止";
        }
    }
    public String station() {
        RouteStore.Route r=mod.store.selected();
        return r==null ? "未选择路线" : r.name + " · " + (r.points.isEmpty()?0:progress.index()+1) + "/" + r.points.size();
    }
}
