package com.vibecraft.rating;

import net.minecraft.world.entity.EntityType;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;

public class PlayerNpcEntity extends PathfinderMob {

    private static final EntityDataAccessor<String> SKIN_OWNER = SynchedEntityData.defineId(PlayerNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> SHOP_TYPE = SynchedEntityData.defineId(PlayerNpcEntity.class, EntityDataSerializers.STRING);

    public PlayerNpcEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.setNoAi(true);
        this.setInvulnerable(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SKIN_OWNER, "Steve");
        builder.define(SHOP_TYPE, "balls");
    }

    public void setSkinOwner(String skinOwner) {
        this.entityData.set(SKIN_OWNER, skinOwner);
    }

    public String getSkinOwner() {
        return this.entityData.get(SKIN_OWNER);
    }

    public void setShopType(String shopType) {
        this.entityData.set(SHOP_TYPE, shopType);
    }

    public String getShopType() {
        return this.entityData.get(SHOP_TYPE);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!this.level().isClientSide() && hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer) {
            ServerPlayer serverPlayer = (ServerPlayer) player;
            String shop = this.getShopType();
            final String npcName = this.hasCustomName() ? this.getCustomName().getString() : null;
            serverPlayer.getServer().execute(() -> {
                ShopMenu.open(serverPlayer, shop, npcName);
            });
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide());
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean isPersistenceRequired() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canCollideWith(net.minecraft.world.entity.Entity other) {
        return false;
    }
}
