package local.rpgpatrol;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.client.network.NetHandlerPlayClient;

public final class PatrolTargets {
    private PatrolTargets() {}

    static TargetScan scan(Iterable<Entity> entities, Entity localPlayer, DetectionMode mode,
            NetHandlerPlayClient connection, double x, double y, double z, double radius) {
        TargetScan result = new TargetScan(mode, radius);
        if (mode == DetectionMode.NONE) return result;
        for (Entity entity : entities) {
            if (!isTarget(entity, localPlayer)) continue;
            // Player-shaped NPCs without a Tab entry remain in the monster category.
            if (entity instanceof EntityPlayer && connection == null) continue;
            boolean player = entity instanceof EntityPlayer
                    && connection.getPlayerInfo(entity.getUniqueID()) != null;
            result.add(player, entity.posX - x, entity.posY - y, entity.posZ - z);
        }
        return result;
    }

    private static boolean isTarget(Entity entity, Entity localPlayer) {
        // Holograms use armor stands, which Minecraft also classifies as living entities.
        return entity instanceof EntityLivingBase
                && !(entity instanceof EntityArmorStand)
                && entity != localPlayer
                && entity.isEntityAlive()
                && ((EntityLivingBase)entity).getHealth() > 0;
    }
}
