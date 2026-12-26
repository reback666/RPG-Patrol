package local.rpgpatrol;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;

public final class MenuAutomationCheck {
    public static void main(String[] args) {
        Bootstrap.register();
        InventoryPlayer player = new InventoryPlayer(null);
        InventoryBasic menu = new InventoryBasic("世界传送", true, 27);
        player.setInventorySlotContents(0, new ItemStack(Items.DIAMOND_SWORD).setStackDisplayName("T6"));
        menu.setInventorySlotContents(0, new ItemStack(Items.DIAMOND_SWORD).setStackDisplayName("T60"));
        menu.setInventorySlotContents(8, new ItemStack(Items.DIAMOND_SWORD).setStackDisplayName("§bT6"));
        ContainerChest chest = new ContainerChest(player, menu, null);
        check(MinecraftAutomation.menuProblem(chest, "世界").isEmpty(), "menu title uses contains matching");
        String mismatch = MinecraftAutomation.menuProblem(chest, "t2");
        check(mismatch.contains("t2") && mismatch.contains("世界传送"), "mismatch reports expected and actual titles");
        check(!MinecraftAutomation.menuProblem(null, "主菜单").isEmpty(), "missing menu has a diagnostic");
        check(MinecraftAutomation.findItem(chest, "T6").slotNumber == 8,
                "matches colored exact name and excludes T60 and player inventory");
        check(MinecraftAutomation.findSlot(chest, 9).slotNumber == 8, "one-based menu position maps to container slot");
        check(MinecraftAutomation.findSlot(chest, 27).slotNumber == 26, "last menu slot excludes player inventory");
        menu.setInventorySlotContents(9, new ItemStack(Items.DIAMOND_SWORD).setStackDisplayName("T6"));
        boolean duplicate = false;
        try { MinecraftAutomation.findItem(chest, "T6"); } catch (IllegalStateException e) { duplicate = true; }
        check(duplicate, "duplicate item names require explicit slot choice");
        boolean outside = false;
        try { MinecraftAutomation.findSlot(chest, 28); } catch (IllegalStateException e) { outside = true; }
        check(outside, "out-of-menu slot cannot click player inventory");
        menu.setInventorySlotContents(8, ItemStack.EMPTY); menu.setInventorySlotContents(9, ItemStack.EMPTY);
        check(MinecraftAutomation.findItem(chest, "T6") == null, "missing menu item waits without clicking");
        System.out.println("Menu item matching and container slot checks passed");
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
