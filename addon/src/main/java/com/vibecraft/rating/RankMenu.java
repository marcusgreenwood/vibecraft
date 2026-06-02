package com.vibecraft.rating;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

import java.util.ArrayList;
import java.util.List;

public class RankMenu {

    public static void open(ServerPlayer player) {
        int elo = RatingManager.getInstance().getElo(player.getUUID());
        var rating = RatingManager.getInstance().getOrCreateRating(player.getUUID());
        int wins = rating.getWins();
        int losses = rating.getLosses();
        int total = wins + losses;
        double winRate = total > 0 ? ((double) wins / total) * 100.0 : 0.0;

        SimpleContainer inv = new SimpleContainer(27);

        // Fill background with Gray Stained Glass Panes
        ItemStack bg = new ItemStack(Items.GRAY_STAINED_GLASS_PANE);
        bg.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, bg.copy());
        }

        // Slot 11: Join Queue Button
        ItemStack joinItem = new ItemStack(Items.EMERALD_BLOCK);
        joinItem.set(DataComponents.CUSTOM_NAME, Component.literal("Join Ranked Queue").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
        List<Component> joinLore = new ArrayList<>();
        joinLore.add(Component.literal(""));
        joinLore.add(Component.literal("Click to enter the ranked matchmaking queue.").withStyle(ChatFormatting.GRAY));
        joinLore.add(Component.literal("You will be matched when an opponent is found.").withStyle(ChatFormatting.LIGHT_PURPLE));
        joinLore.add(Component.literal(""));
        joinLore.add(Component.literal("Current ELO: " + elo).withStyle(ChatFormatting.YELLOW));
        joinItem.set(DataComponents.LORE, new ItemLore(joinLore));
        inv.setItem(11, joinItem);

        // Slot 13: Profile Information
        ItemStack profileItem = new ItemStack(Items.PLAYER_HEAD);
        profileItem.set(DataComponents.CUSTOM_NAME, Component.literal("My Profile").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        List<Component> profileLore = new ArrayList<>();
        profileLore.add(Component.literal(""));
        profileLore.add(Component.literal("Player: " + player.getName().getString()).withStyle(ChatFormatting.WHITE));
        profileLore.add(Component.literal("ELO: " + elo).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
        profileLore.add(Component.literal("W/L: " + wins + "W/" + losses + "L").withStyle(ChatFormatting.GRAY));
        profileLore.add(Component.literal(String.format("Win Rate: %.1f%%", winRate)).withStyle(ChatFormatting.AQUA));

        // Add ELO match history display!
        profileLore.add(Component.literal(""));
        profileLore.add(Component.literal("Recent 5 matches:").withStyle(ChatFormatting.LIGHT_PURPLE));
        java.util.List<RatingManager.MatchRecord> history = rating.getHistory();
        if (history.isEmpty()) {
            profileLore.add(Component.literal("  (No match history)").withStyle(ChatFormatting.GRAY));
        } else {
            for (int i = history.size() - 1; i >= 0; i--) {
                RatingManager.MatchRecord record = history.get(i);
                String outcomeStr = record.isVictory() ? "Win" : "Loss";
                String eloPrefix = record.isVictory() ? "+" : "";

                profileLore.add(Component.literal("  - vs " + record.getOpponentName() + ": " + outcomeStr + " (" + eloPrefix + record.getEloChange() + " ELO)")
                    .withStyle(record.isVictory() ? ChatFormatting.GREEN : ChatFormatting.RED));
            }
        }

        profileItem.set(DataComponents.LORE, new ItemLore(profileLore));
        inv.setItem(13, profileItem);

        // Slot 15: Leave Queue Button
        ItemStack leaveItem = new ItemStack(Items.REDSTONE_BLOCK);
        leaveItem.set(DataComponents.CUSTOM_NAME, Component.literal("Leave Queue").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        List<Component> leaveLore = new ArrayList<>();
        leaveLore.add(Component.literal(""));
        leaveLore.add(Component.literal("Click to leave the ranked matchmaking queue.").withStyle(ChatFormatting.GRAY));
        leaveItem.set(DataComponents.LORE, new ItemLore(leaveLore));
        inv.setItem(15, leaveItem);

        player.openMenu(new SimpleMenuProvider(
            (syncId, playerInv, p) -> new RankMenuScreenHandler(syncId, playerInv, inv, player),
            Component.literal("Ranked Matchmaking")
        ));
    }

    private static class RankMenuScreenHandler extends ChestMenu {
        private final ServerPlayer player;

        public RankMenuScreenHandler(int syncId, Inventory playerInventory, SimpleContainer inventory, ServerPlayer player) {
            super(MenuType.GENERIC_9x3, syncId, playerInventory, inventory, 3);
            this.player = player;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public void clicked(int slotIndex, int button, ClickType actionType, Player playerEntity) {
            // Only process inside the menu grid
            if (slotIndex >= 0 && slotIndex < 27) {
                if (slotIndex == 11) {
                    // Close UI & Join
                    player.closeContainer();
                    player.getServer().execute(() -> {
                        MatchmakingQueue.joinQueue(player);
                    });
                } else if (slotIndex == 15) {
                    // Close UI & Leave
                    player.closeContainer();
                    player.getServer().execute(() -> {
                        MatchmakingQueue.leaveQueue(player);
                    });
                }
            }
            sendAllDataToRemote();
        }
    }
}
