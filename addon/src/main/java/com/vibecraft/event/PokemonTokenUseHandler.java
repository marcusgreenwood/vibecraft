package com.vibecraft.event;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.storage.party.PartyStore;
import com.vibecraft.command.CobblePackCommand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.world.InteractionHand;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public class PokemonTokenUseHandler {

    @SubscribeEvent
    public void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide()) {
            return;
        }

        if (!(event.getEntity() instanceof ServerPlayer serverPlayer)) {
            return;
        }

        ItemStack stack = event.getItemStack();
        if (event.getHand() == InteractionHand.MAIN_HAND && CobblePackCommand.isPokemonToken(stack)) {
            // Safety check: Block unpacking during battles
            if (CobblePackCommand.isPlayerInBattle(serverPlayer)) {
                serverPlayer.sendSystemMessage(Component.literal("You cannot unpack a Pokemon Token while in battle!").withStyle(ChatFormatting.RED));
                event.setCanceled(true);
                return;
            }

            PartyStore party = Cobblemon.INSTANCE.getStorage().getParty(serverPlayer);

            if (CobblePackCommand.getPartyCount(party) >= 6) {
                serverPlayer.sendSystemMessage(Component.literal("Your party is full! Please make room before unpacking.").withStyle(ChatFormatting.RED));
                event.setCanceled(true);
                return;
            }

            boolean success = CobblePackCommand.unpackItem(serverPlayer, stack, party);
            if (success) {
                serverPlayer.sendSystemMessage(Component.literal("Successfully unpacked the Pokemon Token!").withStyle(ChatFormatting.GREEN));
            } else {
                serverPlayer.sendSystemMessage(Component.literal("Failed to unpack the Pokemon Token.").withStyle(ChatFormatting.RED));
            }
            event.setCanceled(true);
        }
    }
}
