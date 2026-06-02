package com.vibecraft.event;

import com.vibecraft.rating.EconomyManager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public class VoucherUseHandler {

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        Level level = event.getLevel();
        InteractionHand hand = event.getHand();

        if (level.isClientSide) {
            return;
        }

        ItemStack stack = player.getItemInHand(hand);
        if (hand == InteractionHand.MAIN_HAND && EconomyManager.isGoldVoucher(stack)) {
            ServerPlayer serverPlayer = (ServerPlayer) player;
            CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
            if (customData != null) {
                CompoundTag nbt = customData.copyTag();
                int amount = nbt.getInt("voucherAmount");
                String voucherId = nbt.getString("voucherId");

                // Used Voucher Verification
                if (EconomyManager.getInstance().isVoucherUsed(voucherId)) {
                    serverPlayer.sendSystemMessage(Component.literal("[Security Warning] This voucher has already been used or is flagged as a duplicate. It has been automatically destroyed.").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
                    stack.shrink(1); // Auto destroy
                    event.setCanceled(true);
                    return;
                }

                // Mark the voucher as used
                EconomyManager.getInstance().markVoucherUsed(voucherId);

                // Add balance
                EconomyManager.getInstance().addBalance(serverPlayer.getUUID(), amount);
                stack.shrink(1);

                // Play visual sparks & satisfying ding sounds!
                ServerLevel serverLevel = serverPlayer.serverLevel();
                double x = serverPlayer.getX();
                double y = serverPlayer.getY() + 1.0;
                double z = serverPlayer.getZ();

                serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, y, z, 15, 0.4, 0.4, 0.4, 0.1);
                serverLevel.playSound(null, x, y, z, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0f, 1.2f);

                int newBalance = EconomyManager.getInstance().getBalance(serverPlayer.getUUID());
                serverPlayer.sendSystemMessage(Component.literal("[Gold Voucher] ")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                    .append(Component.literal("Gold voucher deposited to your account: ").withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(String.format("%,d Gold", amount)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                    .append(Component.literal(" (Balance: " + String.format("%,d", newBalance) + " Gold)").withStyle(ChatFormatting.WHITE)));

                event.setCanceled(true);
            }
        }
    }
}
