package com.vibecraft.rating;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.storage.party.PartyStore;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.api.moves.Move;
import com.vibecraft.Vibecraft;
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
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

public class TeamPreviewScreen {

    private static final List<PreviewSession> activePreviews = new CopyOnWriteArrayList<>();

    public static PreviewSession getSessionForPlayer(java.util.UUID uuid) {
        for (PreviewSession session : activePreviews) {
            if (session.getPlayerA().getUUID().equals(uuid) || session.getPlayerB().getUUID().equals(uuid)) {
                return session;
            }
        }
        return null;
    }

    public static class PreviewSession {
        private final ServerPlayer playerA;
        private final ServerPlayer playerB;
        private int secondsRemaining = 5;

        public PreviewSession(ServerPlayer playerA, ServerPlayer playerB) {
            this.playerA = playerA;
            this.playerB = playerB;
        }

        public ServerPlayer getPlayerA() { return playerA; }
        public ServerPlayer getPlayerB() { return playerB; }
        public int getSecondsRemaining() { return secondsRemaining; }
        public void decrementTime() { this.secondsRemaining--; }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Pre event) {
        for (PreviewSession session : activePreviews) {
            // Cancel if either player disconnected
            if (session.getPlayerA() == null || session.getPlayerB() == null ||
                session.getPlayerA().hasDisconnected() || session.getPlayerB().hasDisconnected()) {
                cancelSession(session);
                continue;
            }

            session.decrementTime();

            int remaining = session.getSecondsRemaining();
            if (remaining > 0) {
                // Send ticking sound or titles
                Component title = Component.literal("Team Preview!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
                Component subtitle = Component.literal("Battle starts in: " + remaining).withStyle(ChatFormatting.AQUA);

                session.getPlayerA().displayClientMessage(title, true);
                session.getPlayerB().displayClientMessage(subtitle, true);
            } else {
                activePreviews.remove(session);
                // Safe execution on Server Thread
                event.getServer().execute(() -> startBattle(session.getPlayerA(), session.getPlayerB()));
            }
        }
    }

    public static void startPreview(ServerPlayer playerA, ServerPlayer playerB) {
        PreviewSession session = new PreviewSession(playerA, playerB);
        activePreviews.add(session);

        // 1. Save original player positions before warping (Proposal C!)
        ArenaManager.getInstance().savePosition(playerA);
        ArenaManager.getInstance().savePosition(playerB);

        // 2. Warp both players to their respective Arena coordinates (Proposal C!)
        ArenaManager.getInstance().warpPlayersToArena(playerA, playerB);

        // Generate inventories
        SimpleContainer invA = createPreviewInventory(playerA, playerB);
        SimpleContainer invB = createPreviewInventory(playerB, playerA);

        // Open custom non-clickable Esports screens for both players
        playerA.openMenu(new SimpleMenuProvider(
            (syncId, inv, p) -> new LockedScreenHandler(syncId, inv, invA),
            Component.literal("Team Preview - Esports Match")
        ));

        playerB.openMenu(new SimpleMenuProvider(
            (syncId, inv, p) -> new LockedScreenHandler(syncId, inv, invB),
            Component.literal("Team Preview - Esports Match")
        ));
    }

    private static SimpleContainer createPreviewInventory(ServerPlayer playerSelf, ServerPlayer playerOpponent) {
        SimpleContainer inv = new SimpleContainer(54);

        // Fill background with Gray Stained Glass Panes
        ItemStack bg = new ItemStack(Items.GRAY_STAINED_GLASS_PANE);
        bg.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
        for (int i = 0; i < 54; i++) {
            inv.setItem(i, bg.copy());
        }

        // Fill Row 2 (Slots 9-17) with Blue Glass Panes for Player A (Self)
        ItemStack selfBg = new ItemStack(Items.BLUE_STAINED_GLASS_PANE);
        selfBg.set(DataComponents.CUSTOM_NAME, Component.literal("Your Team (Blue)").withStyle(ChatFormatting.BLUE, ChatFormatting.BOLD));
        for (int i = 9; i <= 17; i++) {
            inv.setItem(i, selfBg.copy());
        }

        // Fill Row 5 (Slots 36-44) with Red Glass Panes for Player B (Opponent)
        ItemStack oppBg = new ItemStack(Items.RED_STAINED_GLASS_PANE);
        oppBg.set(DataComponents.CUSTOM_NAME, Component.literal("Opponent Team (Red)").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        for (int i = 36; i <= 44; i++) {
            inv.setItem(i, oppBg.copy());
        }

        // Add Player Self Profile Head in Slot 8
        ItemStack selfHead = new ItemStack(Items.PLAYER_HEAD);
        selfHead.set(DataComponents.CUSTOM_NAME, Component.literal("You: " + playerSelf.getName().getString()).withStyle(ChatFormatting.BLUE, ChatFormatting.BOLD));
        inv.setItem(8, selfHead);

        // Add Player Opponent Profile Head in Slot 53
        ItemStack oppHead = new ItemStack(Items.PLAYER_HEAD);
        oppHead.set(DataComponents.CUSTOM_NAME, Component.literal("Opponent: " + playerOpponent.getName().getString()).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        inv.setItem(53, oppHead);

        // Populate Player A (Self) Pokemon in Slots 0-5
        populateTeamSlots(playerSelf, inv, 0);

        // Populate Player B (Opponent) Pokemon in Slots 45-50
        populateTeamSlots(playerOpponent, inv, 45);

        return inv;
    }

    private static void populateTeamSlots(ServerPlayer player, SimpleContainer inv, int startSlot) {
        try {
            PartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
            for (int i = 0; i < 6; i++) {
                Pokemon pokemon = party.get(i);
                if (pokemon == null) {
                    // Empty slot item
                    ItemStack emptyItem = new ItemStack(Items.BARRIER);
                    emptyItem.set(DataComponents.CUSTOM_NAME, Component.literal("Empty Slot").withStyle(ChatFormatting.DARK_GRAY));
                    inv.setItem(startSlot + i, emptyItem);
                    continue;
                }

                // Render Poke Ball representing the Pokemon for competitive fair preview!
                net.minecraft.world.item.Item ballItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse("cobblemon:poke_ball"));
                ItemStack pokeItem;
                if (ballItem != null && ballItem != net.minecraft.world.item.Items.AIR) {
                    pokeItem = new ItemStack(ballItem);
                } else {
                    pokeItem = new ItemStack(net.minecraft.world.item.Items.HEART_OF_THE_SEA);
                }

                boolean isShiny = pokemon.getShiny();
                String shinyPrefix = isShiny ? "* " : "";
                ChatFormatting color = isShiny ? ChatFormatting.GOLD : ChatFormatting.AQUA;
                String translationKey = "cobblemon.species." + pokemon.getSpecies().getName().toLowerCase() + ".name";
                MutableComponent speciesName = Component.translatable(translationKey);

                pokeItem.set(DataComponents.CUSTOM_NAME, Component.literal(shinyPrefix + speciesName.getString()).withStyle(color, ChatFormatting.BOLD));

                List<Component> loreLines = new ArrayList<>();
                loreLines.add(Component.literal(""));

                // Gender Translation
                String genderStr = "Unknown";
                ChatFormatting genderColor = ChatFormatting.GRAY;
                switch (pokemon.getGender().toString().toUpperCase()) {
                    case "MALE":
                        genderStr = "Male";
                        genderColor = ChatFormatting.BLUE;
                        break;
                    case "FEMALE":
                        genderStr = "Female";
                        genderColor = ChatFormatting.LIGHT_PURPLE;
                        break;
                }
                loreLines.add(Component.literal("Gender: " + genderStr).withStyle(genderColor));
                loreLines.add(Component.literal("Level: Lv. " + pokemon.getLevel()).withStyle(ChatFormatting.YELLOW));
                if (isShiny) {
                    loreLines.add(Component.literal("Shiny!").withStyle(ChatFormatting.GOLD));
                }

                pokeItem.set(DataComponents.LORE, new ItemLore(loreLines));
                inv.setItem(startSlot + i, pokeItem);
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to populate preview slot for " + player.getName().getString(), e);
        }
    }

    private static void startBattle(ServerPlayer p1, ServerPlayer p2) {
        try {
            // Close preview screens
            p1.closeContainer();
            p2.closeContainer();

            // Auto-heal both parties right before battle! (Requested)
            MatchmakingQueue.healPlayerParty(p1);
            MatchmakingQueue.healPlayerParty(p2);

            // Teleport to arena coordinates if configured
            if (MatchmakingQueue.arenaAY > 0.0) {
                p1.teleportTo(p1.serverLevel(), MatchmakingQueue.arenaAX, MatchmakingQueue.arenaAY, MatchmakingQueue.arenaAZ, p1.getYRot(), p1.getXRot());
                p2.teleportTo(p2.serverLevel(), MatchmakingQueue.arenaBX, MatchmakingQueue.arenaBY, MatchmakingQueue.arenaBZ, p2.getYRot(), p2.getXRot());
            }

            // Register rated players to track ELO results in BattleEventsHandler!
            BattleEventsHandler.addRatedPlayers(p1.getUUID(), p2.getUUID());

            // Launch Cobblemon forced 1v1 PvP battle using BattleBuilder!
            com.cobblemon.mod.common.battles.BattleBuilder.INSTANCE.pvp1v1(p1, p2);

            p1.sendSystemMessage(Component.literal("Battle has begun! Good luck!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            p2.sendSystemMessage(Component.literal("Battle has begun! Good luck!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to start rating battle programmatically", e);
            p1.sendSystemMessage(Component.literal("Failed to start the rated battle. Please contact an admin.").withStyle(ChatFormatting.RED));
            p2.sendSystemMessage(Component.literal("Failed to start the rated battle. Please contact an admin.").withStyle(ChatFormatting.RED));
        }
    }

    // Custom Locked screen handler to prevent any item manipulation
    private static class LockedScreenHandler extends ChestMenu {
        public LockedScreenHandler(int syncId, Inventory playerInventory, SimpleContainer inventory) {
            super(MenuType.GENERIC_9x6, syncId, playerInventory, inventory, 6);
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY; // Completely disable shift-clicking
        }

        @Override
        public void clicked(int slotIndex, int button, ClickType actionType, Player player) {
            // Do absolutely nothing to completely prevent dragging, picking, or swapping items!
            sendAllDataToRemote();
        }
    }

    public static void cancelSession(PreviewSession session) {
        if (session == null) return;
        activePreviews.remove(session);

        ServerPlayer pA = session.getPlayerA();
        ServerPlayer pB = session.getPlayerB();

        if (pA != null) {
            pA.getServer().execute(() -> {
                try {
                    pA.closeContainer();
                } catch (Throwable ignored) {}
                ArenaManager.getInstance().restorePosition(pA);
            });
        }
        if (pB != null) {
            pB.getServer().execute(() -> {
                try {
                    pB.closeContainer();
                } catch (Throwable ignored) {}
                ArenaManager.getInstance().restorePosition(pB);
            });
        }
    }
}
