package com.vibecraft.event;

import com.vibecraft.rating.LandManager;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public class LandProtectionListener {

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        BlockPos pos = event.getPos();
        if (!LandManager.getInstance().canModify(event.getPlayer(), (Level) event.getLevel(), pos)) {
            String worldId = ((Level) event.getLevel()).dimension().location().toString();
            ChunkPos chunkPos = new ChunkPos(pos);
            LandManager.OwnerInfo owner = LandManager.getInstance().getOwnerInfo(worldId, chunkPos.x, chunkPos.z);
            String ownerName = owner != null ? owner.ownerName : "?� ?�레?�어";

            event.getPlayer().displayClientMessage(
                Component.literal("?????��? " + ownerName + " ?�의 ?�유지?��?�?블록???�괴?????�습?�다!").withStyle(ChatFormatting.RED),
                true
            );
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        BlockPos pos = event.getPos();
        if (!LandManager.getInstance().canModify(event.getEntity(), event.getLevel(), pos)) {
            String worldId = event.getLevel().dimension().location().toString();
            ChunkPos chunkPos = new ChunkPos(pos);
            LandManager.OwnerInfo owner = LandManager.getInstance().getOwnerInfo(worldId, chunkPos.x, chunkPos.z);
            String ownerName = owner != null ? owner.ownerName : "?� ?�레?�어";

            event.getEntity().displayClientMessage(
                Component.literal("?????��? " + ownerName + " ?�의 ?�유지?��?�??�정?�거???�호?�용?????�습?�다!").withStyle(ChatFormatting.RED),
                true
            );
            event.setCanceled(true);
        }
    }
}
