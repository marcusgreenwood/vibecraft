package com.vibecraft.rating;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.storage.party.PartyStore;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.vibecraft.Vibecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

public class MatchmakingQueue {

    private static final List<QueuedPlayer> queue = new CopyOnWriteArrayList<>();
    private static int tickCounter = 0;
    private static final java.util.Map<UUID, List<UUID>> recentOpponents = new java.util.concurrent.ConcurrentHashMap<>();

    // Configurable Arena Coordinates (0,0,0 means disabled/no teleport)
    public static double arenaAX = 0.0;
    public static double arenaAY = 0.0;
    public static double arenaAZ = 0.0;
    public static double arenaBX = 0.0;
    public static double arenaBY = 0.0;
    public static double arenaBZ = 0.0;

    public static class QueuedPlayer {
        private final ServerPlayer player;
        private final UUID uuid;
        private final int elo;
        private final long joinTime;
        private int secondsWaiting = 0;

        public QueuedPlayer(ServerPlayer player, int elo) {
            this.player = player;
            this.uuid = player.getUUID();
            this.elo = elo;
            this.joinTime = System.currentTimeMillis();
        }

        public ServerPlayer getPlayer() { return player; }
        public UUID getUuid() { return uuid; }
        public int getElo() { return elo; }
        public int getSecondsWaiting() { return secondsWaiting; }
        public void incrementWaitTime() { this.secondsWaiting++; }

        // Dynamic ELO Search Range: +-50 starting, grows by +-10 per second spent waiting
        public int getSearchRange() {
            return 50 + (secondsWaiting * 10);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Pre event) {
        onServerTickLogic(event.getServer());
    }

    public static synchronized boolean joinQueue(ServerPlayer player) {
        // Enforce ELO Ranked battles solely in Spawn World (Overworld)
        if (player.level().dimension() != Level.OVERWORLD) {
            player.sendSystemMessage(Component.literal("You must be in the Overworld to join the ranked queue! (/spawn)").withStyle(ChatFormatting.RED));
            return false;
        }

        if (isQueued(player.getUUID())) {
            return false;
        }

        // Auto-heal party upon joining queue! (User requested)
        healPlayerParty(player);

        int elo = RatingManager.getInstance().getElo(player.getUUID());
        queue.add(new QueuedPlayer(player, elo));

        player.sendSystemMessage(Component.literal("[Ranked Queue] You have joined the matchmaking queue!").withStyle(ChatFormatting.GREEN));
        return true;
    }

    public static synchronized boolean leaveQueue(ServerPlayer player) {
        Iterator<QueuedPlayer> iterator = queue.iterator();
        while (iterator.hasNext()) {
            QueuedPlayer qp = iterator.next();
            if (qp.getUuid().equals(player.getUUID())) {
                queue.remove(qp);
                // Clear action bar
                player.displayClientMessage(Component.literal(""), true);
                player.sendSystemMessage(Component.literal("[Ranked Queue] You have left the matchmaking queue.").withStyle(ChatFormatting.YELLOW));
                return true;
            }
        }
        return false;
    }

    public static boolean isQueued(UUID uuid) {
        for (QueuedPlayer qp : queue) {
            if (qp.getUuid().equals(uuid)) return true;
        }
        return false;
    }

    public static void healPlayerParty(ServerPlayer player) {
        try {
            PartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
            int healCount = 0;
            for (int i = 0; i < 6; i++) {
                Pokemon pokemon = party.get(i);
                if (pokemon != null) {
                    pokemon.heal();
                    healCount++;
                }
            }
            if (healCount > 0) {
                player.sendSystemMessage(Component.literal("[Queue] Your party has been fully healed!").withStyle(ChatFormatting.LIGHT_PURPLE));
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to heal party for player: " + player.getName().getString(), e);
        }
    }

    private static void onServerTickLogic(MinecraftServer server) {
        tickCounter++;
        if (tickCounter % 20 != 0) {
            return; // Runs only once per second (20 ticks)
        }

        // 1. Update queue timers & action bar messages
        for (QueuedPlayer qp : queue) {
            ServerPlayer player = server.getPlayerList().getPlayer(qp.getUuid());
            if (player == null) {
                queue.remove(qp); // Clean up disconnected players
                continue;
            }

            qp.incrementWaitTime();

            int waitSec = qp.getSecondsWaiting();
            String timeStr = String.format("%02d:%02d", waitSec / 60, waitSec % 60);

            // Sleek dynamic ELO queue action bar
            Component actionBarText = Component.literal(" [ Ranked Queue ] ")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal("Searching... ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal("(Wait: " + timeStr + ") ").withStyle(ChatFormatting.AQUA))
                .append(Component.literal("| ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal("ELO: " + qp.getElo()).withStyle(ChatFormatting.YELLOW));

            player.displayClientMessage(actionBarText, true);
        }

        // 2. Perform Matchmaking pairing
        List<QueuedPlayer> copyQueue = new ArrayList<>(queue);
        List<QueuedPlayer> matchedPlayers = new ArrayList<>();

        for (int i = 0; i < copyQueue.size(); i++) {
            QueuedPlayer p1 = copyQueue.get(i);
            if (matchedPlayers.contains(p1)) continue;

            for (int j = i + 1; j < copyQueue.size(); j++) {
                QueuedPlayer p2 = copyQueue.get(j);
                if (matchedPlayers.contains(p2)) continue;

                // 1. IP Matching Abuse Protection (blocks same IP self-farming)
                String ip1 = p1.getPlayer().getIpAddress();
                String ip2 = p2.getPlayer().getIpAddress();
                if (ip1 != null && ip2 != null && ip1.equalsIgnoreCase(ip2)) {
                    continue; // Same computer/network self-farming block!
                }

                // 2. Match History Cooldown (prevents repeat matching against recent opponents)
                List<UUID> p1History = recentOpponents.get(p1.getUuid());
                if (p1History != null && p1History.contains(p2.getUuid())) {
                    continue; // Matched too recently, skip!
                }

                // Matchmaking conditions: ELO difference must be within both players' search ranges
                int eloDiff = Math.abs(p1.getElo() - p2.getElo());
                if (eloDiff <= p1.getSearchRange() && eloDiff <= p2.getSearchRange()) {
                    matchedPlayers.add(p1);
                    matchedPlayers.add(p2);

                    queue.remove(p1);
                    queue.remove(p2);

                    // Record matchup in history
                    recordRecentOpponent(p1.getUuid(), p2.getUuid());

                    // Clear Action Bar
                    p1.getPlayer().displayClientMessage(Component.literal(""), true);
                    p2.getPlayer().displayClientMessage(Component.literal(""), true);

                    // Start the Esports Team Preview Screen!
                    TeamPreviewScreen.startPreview(p1.getPlayer(), p2.getPlayer());
                    break;
                }
            }
        }
    }

    private static void recordRecentOpponent(UUID p1, UUID p2) {
        List<UUID> p1List = recentOpponents.computeIfAbsent(p1, k -> new CopyOnWriteArrayList<>());
        p1List.add(p2);
        if (p1List.size() > 2) {
            p1List.remove(0); // Keep last 2 opponents only
        }

        List<UUID> p2List = recentOpponents.computeIfAbsent(p2, k -> new CopyOnWriteArrayList<>());
        p2List.add(p1);
        if (p2List.size() > 2) {
            p2List.remove(0); // Keep last 2 opponents only
        }
    }

    public static void clearRecentOpponent(UUID uuid) {
        recentOpponents.remove(uuid);
    }
}
