package com.vibecraft.event;

import com.vibecraft.rating.ShopMenu;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public class NpcInteractListener {

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide()) {
            if (event.getTarget() instanceof Villager villager && villager.getTags().contains("vibecraft_shop")) {
                event.setCanceled(true);
            }
            return;
        }

        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        if (event.getTarget() instanceof Villager villager && villager.getTags().contains("vibecraft_shop")) {
            ServerPlayer serverPlayer = (ServerPlayer) event.getEntity();

            String shopType = "buy";
            for (String tag : villager.getTags()) {
                if (tag.startsWith("shop_") && !tag.equals("shop_npc")) {
                    shopType = tag.substring(5);
                    break;
                }
            }

            final String finalShopType = shopType;
            final String npcName = villager.hasCustomName()
                ? villager.getCustomName().getString()
                : (finalShopType.equals("sell") ? "[ Default Sell Shop ]" : "[ Default Buy Shop ]");

            serverPlayer.getServer().execute(() -> {
                ShopMenu.open(serverPlayer, finalShopType, npcName);
            });

            event.setCanceled(true);
        }
    }
}
