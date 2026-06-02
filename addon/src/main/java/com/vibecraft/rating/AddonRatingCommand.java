package com.vibecraft.rating;

import com.mojang.brigadier.CommandDispatcher;
import com.vibecraft.rating.RatingManager.PlayerRating;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

import java.util.*;

public class AddonRatingCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rating")
            .then(Commands.literal("queue")
                .then(Commands.literal("join")
                    .executes(context -> joinQueue(context.getSource())))
                .then(Commands.literal("leave")
                    .executes(context -> leaveQueue(context.getSource()))))
            .then(Commands.literal("show")
                .executes(context -> showRatingSelf(context.getSource()))
                .then(Commands.argument("player", EntityArgument.player())
                    .executes(context -> showRatingOther(context.getSource(), EntityArgument.getPlayer(context, "player")))))
            .then(Commands.literal("top")
                .executes(context -> showLeaderboard(context.getSource())))
            .then(Commands.literal("arena").requires(source -> source.hasPermission(2))
                .then(Commands.literal("setA")
                    .executes(context -> setArenaA(context.getSource())))
                .then(Commands.literal("setB")
                    .executes(context -> setArenaB(context.getSource())))));
    }

    private static int joinQueue(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        boolean success = MatchmakingQueue.joinQueue(player);
        if (!success) {
            source.sendSuccess(() -> Component.literal("Already in queue or cannot join!").withStyle(ChatFormatting.RED), false);
            return 0;
        }
        return 1;
    }

    private static int leaveQueue(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        boolean success = MatchmakingQueue.leaveQueue(player);
        if (!success) {
            source.sendSuccess(() -> Component.literal("Not currently in queue.").withStyle(ChatFormatting.RED), false);
            return 0;
        }
        return 1;
    }

    private static int showRatingSelf(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        renderPlayerStats(source, player.getUUID(), player.getName().getString());
        return 1;
    }

    private static int showRatingOther(CommandSourceStack source, ServerPlayer target) {
        renderPlayerStats(source, target.getUUID(), target.getName().getString());
        return 1;
    }

    private static void renderPlayerStats(CommandSourceStack source, UUID uuid, String name) {
        PlayerRating rating = RatingManager.getInstance().getOrCreateRating(uuid);

        MutableComponent header = Component.literal("=== " + name + " Rating Stats ===").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        Component eloText = Component.literal(" ELO: ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(rating.getElo() + " ELO").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
        Component winLossText = Component.literal(" W/L: ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(rating.getWins() + "W").withStyle(ChatFormatting.GREEN))
            .append(Component.literal(" / ").withStyle(ChatFormatting.GRAY))
            .append(Component.literal(rating.getLosses() + "L").withStyle(ChatFormatting.RED));

        double winRate = 0.0;
        int total = rating.getWins() + rating.getLosses();
        if (total > 0) {
            winRate = ((double) rating.getWins() / total) * 100.0;
        }
        Component rateText = Component.literal(" Win Rate: ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(String.format("%.1f%%", winRate)).withStyle(ChatFormatting.AQUA));

        source.sendSuccess(() -> header, false);
        source.sendSuccess(() -> eloText, false);
        source.sendSuccess(() -> winLossText, false);
        source.sendSuccess(() -> rateText, false);

        MutableComponent historyHeader = Component.literal(" Recent Match History (last 5):").withStyle(ChatFormatting.LIGHT_PURPLE);
        source.sendSuccess(() -> historyHeader, false);

        java.util.List<RatingManager.MatchRecord> history = rating.getHistory();
        if (history.isEmpty()) {
            source.sendSuccess(() -> Component.literal("  (No match history)").withStyle(ChatFormatting.GRAY), false);
        } else {
            for (int i = history.size() - 1; i >= 0; i--) {
                RatingManager.MatchRecord record = history.get(i);
                String outcomeStr = record.isVictory() ? "Win" : "Loss";
                ChatFormatting outcomeColor = record.isVictory() ? ChatFormatting.GREEN : ChatFormatting.RED;
                String eloPrefix = record.isVictory() ? "+" : "";

                Component recordLine = Component.literal("  - vs " + record.getOpponentName() + ": ")
                    .withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(outcomeStr).withStyle(outcomeColor, ChatFormatting.BOLD))
                    .append(Component.literal(" (" + eloPrefix + record.getEloChange() + " ELO)").withStyle(ChatFormatting.YELLOW));
                source.sendSuccess(() -> recordLine, false);
            }
        }
    }

    private static int showLeaderboard(CommandSourceStack source) {
        Map<UUID, PlayerRating> all = RatingManager.getInstance().getAllRatings();
        if (all.isEmpty()) {
            source.sendSuccess(() -> Component.literal("No rating data available yet.").withStyle(ChatFormatting.GRAY), false);
            return 1;
        }

        List<Map.Entry<UUID, PlayerRating>> sorted = new ArrayList<>(all.entrySet());
        sorted.sort((e1, e2) -> Integer.compare(e2.getValue().getElo(), e1.getValue().getElo()));

        MutableComponent header = Component.literal("=== ELO Leaderboard (TOP 10) ===").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        source.sendSuccess(() -> header, false);

        int limit = Math.min(10, sorted.size());
        for (int i = 0; i < limit; i++) {
            Map.Entry<UUID, PlayerRating> entry = sorted.get(i);
            UUID uuid = entry.getKey();
            PlayerRating rating = entry.getValue();

            String name = "Unknown Player";
            if (source.getServer() != null) {
                ServerPlayer player = source.getServer().getPlayerList().getPlayer(uuid);
                if (player != null) {
                    name = player.getName().getString();
                } else {
                    name = uuid.toString().substring(0, 8);
                }
            }

            int rank = i + 1;
            ChatFormatting rankColor = ChatFormatting.GRAY;
            String medal = "";
            switch (rank) {
                case 1:
                    rankColor = ChatFormatting.GOLD;
                    medal = "1st ";
                    break;
                case 2:
                    rankColor = ChatFormatting.WHITE;
                    medal = "2nd ";
                    break;
                case 3:
                    rankColor = ChatFormatting.DARK_RED;
                    medal = "3rd ";
                    break;
            }

            int finalRank = rank;
            ChatFormatting finalRankColor = rankColor;
            String finalMedal = medal;
            String finalName = name;

            Component lineText = Component.literal(" " + finalMedal + finalRank + ". ").withStyle(finalRankColor, ChatFormatting.BOLD)
                .append(Component.literal(finalName).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" (" + rating.getElo() + " ELO) ").withStyle(ChatFormatting.YELLOW))
                .append(Component.literal("- " + rating.getWins() + "W/" + rating.getLosses() + "L").withStyle(ChatFormatting.GRAY));

            source.sendSuccess(() -> lineText, false);
        }
        return 1;
    }

    private static int setArenaA(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }
        ArenaManager.getInstance().setPositionA(player);
        return 1;
    }

    private static int setArenaB(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }
        ArenaManager.getInstance().setPositionB(player);
        return 1;
    }
}
