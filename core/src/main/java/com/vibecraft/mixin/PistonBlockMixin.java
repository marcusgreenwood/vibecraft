package com.vibecraft.mixin;

import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PistonBaseBlock.class)
public class PistonBlockMixin {

    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void onMove(Level level, BlockPos pos, Direction dir, boolean retract, CallbackInfoReturnable<Boolean> cir) {
        if (level.isClientSide()) return;

        try {
            PistonStructureResolver resolver = new PistonStructureResolver(level, pos, dir, retract);
            if (resolver.resolve()) {
                java.util.List<BlockPos> moved = resolver.getToPush();
                java.util.List<BlockPos> broken = resolver.getToDestroy();

                String worldId = level.dimension().location().toString();
                net.minecraft.world.level.ChunkPos pistonChunk = new net.minecraft.world.level.ChunkPos(pos);
                com.vibecraft.rating.LandManager landManager = com.vibecraft.rating.LandManager.getInstance();
                com.vibecraft.rating.LandManager.OwnerInfo pistonOwner = landManager.getOwnerInfo(worldId, pistonChunk.x, pistonChunk.z);
                String pistonOwnerUuid = pistonOwner != null ? pistonOwner.ownerUuid : null;

                // Check all moved blocks
                for (BlockPos target : moved) {
                    net.minecraft.world.level.ChunkPos targetChunk = new net.minecraft.world.level.ChunkPos(target);
                    // Also check the destination pos!
                    net.minecraft.world.level.ChunkPos destChunk = new net.minecraft.world.level.ChunkPos(target.relative(dir));

                    if (!isPistonMovementAllowed(landManager, worldId, pistonOwnerUuid, targetChunk) ||
                        !isPistonMovementAllowed(landManager, worldId, pistonOwnerUuid, destChunk)) {
                        cir.setReturnValue(false);
                        return;
                    }
                }

                // Check all broken blocks
                for (BlockPos target : broken) {
                    net.minecraft.world.level.ChunkPos targetChunk = new net.minecraft.world.level.ChunkPos(target);
                    if (!isPistonMovementAllowed(landManager, worldId, pistonOwnerUuid, targetChunk)) {
                        cir.setReturnValue(false);
                        return;
                    }
                }
            }
        } catch (Exception e) {
            // Ignore/allow fallback if any mapping issues
        }
    }

    private boolean isPistonMovementAllowed(com.vibecraft.rating.LandManager landManager, String worldId, String pistonOwnerUuid, net.minecraft.world.level.ChunkPos targetChunk) {
        com.vibecraft.rating.LandManager.OwnerInfo targetOwner = landManager.getOwnerInfo(worldId, targetChunk.x, targetChunk.z);
        String targetOwnerUuid = targetOwner != null ? targetOwner.ownerUuid : null;

        if (targetOwnerUuid == null) {
            // Destination/target chunk is unowned: allowed!
            return true;
        }

        // If target chunk is owned, piston must be in a chunk owned by the EXACT same player!
        return targetOwnerUuid.equalsIgnoreCase(pistonOwnerUuid);
    }
}
