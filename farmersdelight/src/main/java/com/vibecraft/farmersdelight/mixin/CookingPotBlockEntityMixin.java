package com.vibecraft.farmersdelight.mixin;

import com.vibecraft.farmersdelight.accessor.CookingPotStateAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vectorwing.farmersdelight.common.block.entity.CookingPotBlockEntity;

@Mixin(CookingPotBlockEntity.class)
public abstract class CookingPotBlockEntityMixin extends BlockEntity implements CookingPotStateAccessor {

    @Shadow private int cookTime;
    @Shadow private int cookTimeTotal;

    public CookingPotBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState);
    }

    @Override
    public int getCookTime() {
        return this.cookTime;
    }

    @Override
    public int getCookTimeTotal() {
        return this.cookTimeTotal;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Inject(method = "getUpdateTag", at = @At("RETURN"))
    private void onGetUpdateTag(HolderLookup.Provider registryLookup, CallbackInfoReturnable<CompoundTag> cir) {
        CompoundTag nbt = cir.getReturnValue();
        nbt.putInt("CookTime", this.cookTime);
        nbt.putInt("CookTimeTotal", this.cookTimeTotal);
    }

    @Inject(method = "cookingTick", at = @At("TAIL"))
    private static void onCookingTick(Level level, BlockPos pos, BlockState state, CookingPotBlockEntity blockEntity, CallbackInfo ci) {
        if (!level.isClientSide()) {
            if (level.getGameTime() % 10 == 0) {
                level.sendBlockUpdated(pos, state, state, 3);
            }
        }
    }
}
