package com.vibecraft.rating;

import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.battles.BattleVictoryEvent;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.battles.actor.PlayerBattleActor;
import com.vibecraft.Vibecraft;
import com.vibecraft.rating.RatingManager.PlayerRating;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BattleEventsHandler {

    // Track players currently engaged in a Rated (Matchmaking) battle
    private static final Set<UUID> activeRatedPlayers = ConcurrentHashMap.newKeySet();

    public static void register() {
        // Subscribe using Cobblemon's standard java.util.function.Consumer subscribe interface!
        CobblemonEvents.BATTLE_VICTORY.subscribe(BattleEventsHandler::onBattleVictory);
    }

    public static void addRatedPlayers(UUID p1, UUID p2) {
        activeRatedPlayers.add(p1);
        activeRatedPlayers.add(p2);
        Vibecraft.LOGGER.info("Registered rated players: {} and {}", p1, p2);
    }

    public static void removePlayer(UUID uuid) {
        if (uuid == null) return;
        activeRatedPlayers.remove(uuid);
        Vibecraft.LOGGER.info("Cleared rated player state for: {}", uuid);
    }

    private static void onBattleVictory(BattleVictoryEvent event) {
        try {
            // Find all player UUIDs in winners and losers
            Set<UUID> winners = new HashSet<>();
            Set<UUID> losers = new HashSet<>();

            for (BattleActor actor : event.getWinners()) {
                if (actor instanceof PlayerBattleActor) {
                    for (UUID uuid : ((PlayerBattleActor) actor).getPlayerUUIDs()) {
                        winners.add(uuid);
                    }
                }
            }

            for (BattleActor actor : event.getLosers()) {
                if (actor instanceof PlayerBattleActor) {
                    for (UUID uuid : ((PlayerBattleActor) actor).getPlayerUUIDs()) {
                        losers.add(uuid);
                    }
                }
            }

            // Identify if this is a rated 1v1 match we are tracking
            UUID winnerUuid = null;
            UUID loserUuid = null;

            for (UUID w : winners) {
                if (activeRatedPlayers.contains(w)) {
                    winnerUuid = w;
                    break;
                }
            }

            for (UUID l : losers) {
                if (activeRatedPlayers.contains(l)) {
                    loserUuid = l;
                    break;
                }
            }

            boolean isRated = false;
            boolean eloAbuseDetected = false;

            // If we matched both tracked rated players, process ELO changes!
            if (winnerUuid != null && loserUuid != null) {
                isRated = true;
                activeRatedPlayers.remove(winnerUuid);
                activeRatedPlayers.remove(loserUuid);

                RatingManager ratingManager = RatingManager.getInstance();
                int oldWinnerElo = ratingManager.getElo(winnerUuid);
                int oldLoserElo = ratingManager.getElo(loserUuid);

                // Fetch names safely
                String winnerName = "";
                String loserName = "Unknown";
                var server = com.vibecraft.Vibecraft.server;
                if (server != null) {
                    var wPlayer = server.getPlayerList().getPlayer(winnerUuid);
                    if (wPlayer != null) winnerName = wPlayer.getName().getString();
                    var lPlayer = server.getPlayerList().getPlayer(loserUuid);
                    if (lPlayer != null) loserName = lPlayer.getName().getString();
                }

                // Perform Elo updates with names logging!
                ratingManager.updateRatings(winnerUuid, loserUuid, winnerName, loserName);

                int newWinnerElo = ratingManager.getElo(winnerUuid);
                int newLoserElo = ratingManager.getElo(loserUuid);

                int winnerGain = newWinnerElo - oldWinnerElo;
                int loserLoss = oldLoserElo - newLoserElo;

                if (winnerGain <= 0) {
                    eloAbuseDetected = true;
                }

                // Send announcements
                announceEloChanges(event, winnerUuid, loserUuid, winnerGain, loserLoss, newWinnerElo, newLoserElo);
            }

            // --- Battle Economy Reward System ---
            String battleType = "WILD";
            if (!losers.isEmpty()) {
                battleType = isRated ? "RATED_PVP" : "FRIENDLY_PVP";
            } else {
                boolean isTrainer = false;
                for (BattleActor actor : event.getLosers()) {
                    if (actor != null) {
                        String className = actor.getClass().getSimpleName();
                        if (className.contains("Trainer") || className.contains("NPC") || className.contains("Npc")) {
                            isTrainer = true;
                            break;
                        }
                    }
                }
                battleType = isTrainer ? "TRAINER" : "WILD";
            }

            // Calculate opponent average level (safely)
            double sumLevels = 0;
            int countPokemon = 0;
            for (BattleActor actor : event.getLosers()) {
                if (actor != null) {
                    try {
                        java.util.List<com.cobblemon.mod.common.battles.pokemon.BattlePokemon> team = actor.getPokemonList();
                        if (team != null) {
                            for (com.cobblemon.mod.common.battles.pokemon.BattlePokemon bp : team) {
                                if (bp != null && bp.getOriginalPokemon() != null) {
                                    sumLevels += bp.getOriginalPokemon().getLevel();
                                    countPokemon++;
                                }
                            }
                        }
                    } catch (Throwable t) {
                        // Fallback to manual Player check if PlayerBattleActor
                        if (actor instanceof PlayerBattleActor) {
                            for (UUID uuid : ((PlayerBattleActor) actor).getPlayerUUIDs()) {
                                var server = com.vibecraft.Vibecraft.server;
                                if (server != null) {
                                    var pEntity = server.getPlayerList().getPlayer(uuid);
                                    if (pEntity != null) {
                                        var party = com.cobblemon.mod.common.Cobblemon.INSTANCE.getStorage().getParty(pEntity);
                                        for (int i = 0; i < 6; i++) {
                                            var pk = party.get(i);
                                            if (pk != null) {
                                                sumLevels += pk.getLevel();
                                                countPokemon++;
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            double averageLevel = 1.0;
            if (countPokemon > 0) {
                averageLevel = sumLevels / countPokemon;
            } else {
                averageLevel = 50.0; // Fallback level
            }

            // Award all player winners
            for (UUID wUuid : winners) {
                var server = com.vibecraft.Vibecraft.server;
                if (server != null) {
                    ServerPlayer player = server.getPlayerList().getPlayer(wUuid);
                    if (player != null) {
                        if (eloAbuseDetected && "RATED_PVP".equals(battleType)) {
                            player.sendSystemMessage(Component.literal("[Notice] ")
                                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                                .append(Component.literal("No reward given due to ELO abuse detection.").withStyle(ChatFormatting.WHITE)));
                        } else {
                            EconomyManager.getInstance().giveLevelBasedReward(player, battleType, averageLevel);
                        }
                    }
                }
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to process rated battle victory event", e);
        }
    }

    private static void announceEloChanges(BattleVictoryEvent event, UUID winnerUuid, UUID loserUuid, int winnerGain, int loserLoss, int newWinnerElo, int newLoserElo) {
        try {
            // Fetch online player entities to send messages
            ServerPlayer winnerPlayer = null;
            ServerPlayer loserPlayer = null;

            // Get MinecraftServer instance statically from Vibecraft.server
            var server = com.vibecraft.Vibecraft.server;
            if (server != null) {
                winnerPlayer = server.getPlayerList().getPlayer(winnerUuid);
                loserPlayer = server.getPlayerList().getPlayer(loserUuid);
            }

            String winnerName = winnerPlayer != null ? winnerPlayer.getName().getString() : "";
            String loserName = loserPlayer != null ? loserPlayer.getName().getString() : "Unknown";

            Component winMsg = Component.literal("[Rated Victory!] ")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal(winnerName + " gained ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal("+" + winnerGain + " ELO").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
                .append(Component.literal(" (Current: " + newWinnerElo + " ELO)").withStyle(ChatFormatting.GRAY));

            Component loseMsg = Component.literal("[Ranked Defeat...] ")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                .append(Component.literal(loserName + " lost the rated battle and dropped ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal("-" + loserLoss + " ELO").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD))
                .append(Component.literal(" (Current: " + newLoserElo + " ELO)").withStyle(ChatFormatting.GRAY));

            if (winnerPlayer != null) {
                winnerPlayer.sendSystemMessage(winMsg);
            }
            if (loserPlayer != null) {
                loserPlayer.sendSystemMessage(loseMsg);
            }

            Vibecraft.LOGGER.info("Rated Match finished! Winner: {} (+{}), Loser: {} (-{})", winnerName, winnerGain, loserName, loserLoss);
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to announce Elo changes", e);
        }
    }
}
