package com.vibecraft.event;

import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.starter.StarterChosenEvent;
import com.cobblemon.mod.common.pokemon.Pokemon;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;

public class StarterChosenListener {

    public static void register() {
        // Subscribe to Cobblemon Kotlin observable event StarterChosenEvent!
        CobblemonEvents.STARTER_CHOSEN.subscribe(StarterChosenListener::onStarterChosen);
    }

    private static void onStarterChosen(StarterChosenEvent event) {
        try {
            ServerPlayer player = event.getPlayer();
            Pokemon pokemon = event.getPokemon();
            if (player == null || pokemon == null) return;

            // Resolve Species translated name
            String translationKey = "cobblemon.species." + pokemon.getSpecies().getName().toLowerCase() + ".name";
            String speciesName = Component.translatable(translationKey).getString();

            // Give the custom starter kit recommended by Antigravity!
            // 1. 10x Poke Balls
            net.minecraft.world.item.Item ballItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse("cobblemon:poke_ball"));
            if (ballItem == null || ballItem == Items.AIR) {
                ballItem = Items.HEART_OF_THE_SEA; // Fallback
            }
            giveItem(player, ballItem, 10);

            // 2. 5x Potions
            net.minecraft.world.item.Item potionItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse("cobblemon:potion"));
            if (potionItem == null || potionItem == Items.AIR) {
                potionItem = Items.HONEY_BOTTLE; // Fallback
            }
            giveItem(player, potionItem, 5);

            // 3. 2x Revives
            net.minecraft.world.item.Item reviveItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse("cobblemon:revive"));
            if (reviveItem == null || reviveItem == Items.AIR) {
                reviveItem = Items.GOLDEN_APPLE; // Fallback
            }
            giveItem(player, reviveItem, 2);

            // 4. 10x Apples
            giveItem(player, Items.APPLE, 10);

            // 5. Initial adventure money reward of 1,000 gold (Recommendation B!)
            com.vibecraft.rating.EconomyManager.getInstance().addBalance(player.getUUID(), 1000);

            // Send celebratory message
            Component msg = Component.literal("[ Starter Pokemon Chosen! ] ")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal(player.getName().getString() + " has chosen ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal(speciesName).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
                .append(Component.literal(" as their starter Pokemon!\n").withStyle(ChatFormatting.WHITE))
                .append(Component.literal("Poke Ball x10, Potion x5, Revive x2, Apple x10 and 1,000 gold have been given!").withStyle(ChatFormatting.YELLOW));

            player.sendSystemMessage(msg);
        } catch (Exception e) {
            com.vibecraft.Vibecraft.LOGGER.error("Failed to process starter chosen event", e);
        }
    }

    private static void giveItem(ServerPlayer player, net.minecraft.world.item.Item item, int count) {
        if (item != null && item != Items.AIR) {
            ItemStack stack = new ItemStack(item, count);
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
    }
}
