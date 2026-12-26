package local.rpgpatrol;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGameOver;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextFormatting;

final class MinecraftAutomation implements AutomationEngine.Environment {
    private final PatrolMod mod;
    private final Minecraft mc = Minecraft.getMinecraft();
    private Object menu;
    private int menuHash;
    private long menuSince;
    private Object alivePlayer, aliveWorld;
    private long aliveSince;

    MinecraftAutomation(PatrolMod mod) { this.mod = mod; }
    public Object connection() { return mc.getConnection(); }
    public String server() { return mod.serverKey(); }
    public boolean present() { return mc.world != null && mc.player != null; }
    public boolean dead() {
        boolean dead = present() && (mc.player.isDead || mc.player.getHealth() <= 0);
        if (dead) { alivePlayer = null; aliveWorld = null; }
        return dead;
    }
    public double healthPercent() {
        return present() && mc.player.getMaxHealth() > 0 ? mc.player.getHealth() * 100.0 / mc.player.getMaxHealth() : 100;
    }
    public boolean aliveReady() {
        long now = System.nanoTime() / 1000000;
        if (!present() || dead() || mc.currentScreen instanceof GuiGameOver
                || !mc.world.isBlockLoaded(mc.player.getPosition())) {
            alivePlayer = null; aliveWorld = null; return false;
        }
        if (alivePlayer != mc.player || aliveWorld != mc.world) {
            alivePlayer = mc.player; aliveWorld = mc.world; aliveSince = now;
        }
        return now - aliveSince >= 500;
    }
    public boolean editing() {
        return mc.currentScreen instanceof PatrolScreen || mc.currentScreen instanceof AutomationScreen
                || mc.currentScreen instanceof AutomationRulesScreen || mc.currentScreen instanceof AutomationRuleScreen
                || mc.currentScreen instanceof ShareCodeScreen;
    }
    public void begin() {
        mod.emergencyEscape.stop();
        mod.controller.pauseForAutomation();
    }
    public void message(String text) { mod.message(text); }
    public void finish(boolean completed) {
        if (!completed) mod.controller.pauseForAutomation();
    }

    public AutomationEngine.Result perform(AutomationRule.Action action, boolean firstAttempt, long elapsed) {
        switch (action.type) {
            case WAIT:
                return result(elapsed >= Double.parseDouble(action.value.trim()) * 1000);
            case RESPAWN:
                if (dead()) mc.player.respawnPlayer();
                return AutomationEngine.Result.DONE;
            case WAIT_ALIVE:
                return result(aliveReady());
            default:
                if (!aliveReady()) return AutomationEngine.Result.WAIT;
        }
        switch (action.type) {
            case COMMAND:
                mc.player.sendChatMessage(action.value.trim());
                break;
            case SELECT_HOTBAR:
                selectSlot(action.value); break;
            case USE_ITEM:
                int selected = Integer.parseInt(action.value.trim()) - 1;
                ItemStack held = mc.player.inventory.getStackInSlot(selected);
                if (held.isEmpty() || !normalize(held.getDisplayName()).equals(normalize(action.context)))
                    throw new IllegalStateException("指定快捷栏中没有匹配的菜单道具");
                if (mc.currentScreen != null) return AutomationEngine.Result.WAIT;
                selectSlot(action.value);
                if (mc.playerController.processRightClick(mc.player, mc.world, EnumHand.MAIN_HAND) == EnumActionResult.FAIL)
                    throw new IllegalStateException("道具右键操作失败");
                break;
            case WAIT_MENU:
                return result(matchingMenu(action.value) != null);
            case CLICK_ITEM: case CLICK_SLOT:
                ContainerChest chest = matchingMenu(action.context);
                if (chest == null) return AutomationEngine.Result.WAIT;
                if (!mc.player.inventory.getItemStack().isEmpty())
                    throw new IllegalStateException("鼠标上持有物品，请先放回后重试");
                Slot target = action.type == AutomationRule.Type.CLICK_ITEM
                        ? findItem(chest, action.value) : findSlot(chest, Integer.parseInt(action.value.trim()));
                if (target == null || target.getStack().isEmpty()) return AutomationEngine.Result.WAIT;
                mc.playerController.windowClick(chest.windowId, target.slotNumber, 0, ClickType.PICKUP, mc.player);
                break;
            case CLOSE_MENU:
                if (mc.player.openContainer != mc.player.inventoryContainer) mc.player.closeScreen();
                break;
            case WAIT_POSITION:
                double[] location = AutomationRule.position(action.value);
                double dx = mc.player.posX - location[1], dy = mc.player.posY - location[2], dz = mc.player.posZ - location[3];
                return result(mc.player.dimension == (int) location[0]
                        && dx * dx + dy * dy + dz * dz <= location[4] * location[4]);
            case START_PATROL:
                if (mc.currentScreen != null) return AutomationEngine.Result.WAIT;
                if (!mod.controller.enabled()) mod.controller.toggle();
                if (!mod.controller.enabled()) throw new IllegalStateException("巡逻未能启动，请检查所选路线");
                break;
            case STOP_PATROL:
                mod.controller.stop(); break;
            default: throw new IllegalArgumentException("不支持的操作");
        }
        return AutomationEngine.Result.DONE;
    }
    private void selectSlot(String value) {
        mc.player.inventory.currentItem = Integer.parseInt(value.trim()) - 1;
        mc.playerController.updateController();
    }
    public String waitingReason(AutomationRule.Action action) {
        if (!present()) return "世界尚未加载";
        if (action.type == AutomationRule.Type.WAIT_MENU || action.type == AutomationRule.Type.CLICK_ITEM
                || action.type == AutomationRule.Type.CLICK_SLOT) {
            ContainerChest chest = mc.player.openContainer instanceof ContainerChest
                    ? (ContainerChest) mc.player.openContainer : null;
            String expected = action.type == AutomationRule.Type.WAIT_MENU ? action.value : action.context;
            String problem = menuProblem(chest, expected);
            if (!problem.isEmpty()) return problem;
            if (action.type == AutomationRule.Type.CLICK_ITEM && findItem(chest, action.value) == null)
                return "当前菜单未找到物品「" + action.value + "」";
            if (action.type == AutomationRule.Type.CLICK_SLOT
                    && findSlot(chest, Integer.parseInt(action.value.trim())).getStack().isEmpty())
                return "当前菜单第 " + action.value + " 格为空";
            return "菜单内容尚未稳定或人物尚未准备就绪";
        }
        return "";
    }
    static String menuProblem(ContainerChest chest, String expected) {
        if (chest == null) return "等待菜单「" + expected + "」，当前未打开箱子式菜单";
        String actual = normalize(chest.getLowerChestInventory().getDisplayName().getUnformattedText());
        return actual.contains(normalize(expected)) ? ""
                : "需要当前菜单标题包含「" + expected + "」，实际为「" + actual + "」";
    }
    private ContainerChest matchingMenu(String title) {
        if (!(mc.player.openContainer instanceof ContainerChest)) { menu = null; return null; }
        ContainerChest chest = (ContainerChest) mc.player.openContainer;
        if (!menuProblem(chest, title).isEmpty()) { menu = null; return null; }
        int hash = 1;
        for (Slot slot : chest.inventorySlots) {
            if (slot.inventory == chest.getLowerChestInventory()) {
                ItemStack stack = slot.getStack();
                hash = hash * 31 + (stack.isEmpty() ? 0 : stack.writeToNBT(new NBTTagCompound()).hashCode());
            }
        }
        long now = System.nanoTime() / 1000000;
        if (menu != chest || hash != menuHash) { menu = chest; menuHash = hash; menuSince = now; }
        return now - menuSince >= 300 ? chest : null;
    }
    static Slot findItem(ContainerChest chest, String name) {
        Slot found = null;
        for (Slot slot : chest.inventorySlots) {
            if (slot.inventory == chest.getLowerChestInventory() && !slot.getStack().isEmpty()
                    && normalize(slot.getStack().getDisplayName()).equals(normalize(name))) {
                if (found != null) throw new IllegalStateException("菜单中存在多个同名物品，请改用指定格子");
                found = slot;
            }
        }
        return found;
    }
    static Slot findSlot(ContainerChest chest, int position) {
        int index = 0;
        for (Slot slot : chest.inventorySlots) {
            if (slot.inventory == chest.getLowerChestInventory() && ++index == position) return slot;
        }
        throw new IllegalStateException("指定格子超出当前菜单范围");
    }
    static String normalize(String text) {
        String value = TextFormatting.getTextWithoutFormattingCodes(text == null ? "" : text);
        return value == null ? "" : value.trim();
    }
    private static AutomationEngine.Result result(boolean done) {
        return done ? AutomationEngine.Result.DONE : AutomationEngine.Result.WAIT;
    }
}
