package com.vibecraft.event;

import com.vibecraft.rating.ArenaManager;
import com.vibecraft.rating.MatchmakingQueue;
import com.vibecraft.rating.TeamPreviewScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

public class PlayerConnectionListener {

    @SubscribeEvent
    public void onPlayerDisconnect(PlayerEvent.PlayerLoggedOutEvent event) {
        try {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;

            // 1. Remove player from matchmaking queue if registered
            MatchmakingQueue.leaveQueue(player);
            MatchmakingQueue.clearRecentOpponent(player.getUUID());

            // 2. Clean up ELO active rated player state to prevent leaks
            com.vibecraft.rating.BattleEventsHandler.removePlayer(player.getUUID());

            // 3. Check if player was in an active Team Preview session (before battle start)
            TeamPreviewScreen.PreviewSession session = TeamPreviewScreen.getSessionForPlayer(player.getUUID());
            if (session != null) {
                TeamPreviewScreen.cancelSession(session);

                // Alert the remaining player
                ServerPlayer opponent = session.getPlayerA().getUUID().equals(player.getUUID()) ? session.getPlayerB() : session.getPlayerA();
                if (opponent != null) {
                    opponent.sendSystemMessage(Component.literal("[Match Cancelled] The opponent disconnected. The ranked match has been cancelled. No ELO changes applied.").withStyle(ChatFormatting.YELLOW));
                }
            }

            // 4. Clean up position backups on disconnect
            if (ArenaManager.getInstance().hasSavedPosition(player.getUUID())) {
                ArenaManager.getInstance().restorePosition(player);
            }

        } catch (Exception e) {
            com.vibecraft.Vibecraft.LOGGER.error("Failed to process player disconnect event", e);
        }
    }

    @SubscribeEvent
    public void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        try {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;

            // Clear ELO active rated player state upon join to prevent residual stuck status
            com.vibecraft.rating.BattleEventsHandler.removePlayer(player.getUUID());

            // Double check: if they join and somehow still have a saved position, restore them
            if (ArenaManager.getInstance().hasSavedPosition(player.getUUID())) {
                ArenaManager.getInstance().restorePosition(player);
            }
        } catch (Exception e) {
            com.vibecraft.Vibecraft.LOGGER.error("Failed to process player join event", e);
        }
    }
}
