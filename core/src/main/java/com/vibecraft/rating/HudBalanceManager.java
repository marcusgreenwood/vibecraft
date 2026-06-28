package com.vibecraft.rating;

import com.vibecraft.Vibecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side HUD state manager and scheduler.
 * <p>
 * Sends HUD packets to players with the custom skin HUD renderer,
 * or falls back to vanilla action bar messages.
 * </p>
 */
public class HudBalanceManager {

    private static final Map<UUID, HudState> hudStates = new ConcurrentHashMap<>();
    private static int tickCounter = 0;

    public static class HudState {
        public int lastBalance;
        public int delta;
        public long deltaExpireTime;

        public HudState(int balance) {
            this.lastBalance = balance;
            this.delta = 0;
            this.deltaExpireTime = 0;
        }
    }

    /**
     * Background HUD state sync scheduler running once per second (20 ticks).
     */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Pre event) {
        tickCounter++;
        if (tickCounter % 20 == 0) {
            updateAllOnlinePlayersHud();
        }
    }

    /**
     * Triggers an immediate HUD update and audio-visual feedback when a transaction occurs.
     *
     * @param uuid  UUID of the player whose balance changed
     * @param delta transaction delta (positive = deposit, negative = withdrawal)
     */
    public static void triggerUpdate(UUID uuid, int delta) {
        if (Vibecraft.server == null) return;
        ServerPlayer player = Vibecraft.server.getPlayerList().getPlayer(uuid);
        if (player == null) return;

        EconomyManager economy = EconomyManager.getInstance();
        int currentBalance = economy.getBalance(uuid);

        HudState state = hudStates.computeIfAbsent(uuid, k -> new HudState(currentBalance));
        state.lastBalance = currentBalance;
        state.delta = delta;
        state.deltaExpireTime = System.currentTimeMillis() + 3000; // Show delta for 3 seconds

        // 1. Audio-visual transaction feedback
        playTransactionEffects(player, delta);

        // 2. Force immediate HUD packet send
        sendHudUpdate(player, state);
    }

    /**
     * Checks and syncs HUD for all online players.
     */
    private static void updateAllOnlinePlayersHud() {
        if (Vibecraft.server == null) return;

        for (ServerPlayer player : Vibecraft.server.getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            int currentBalance = EconomyManager.getInstance().getBalance(uuid);
            HudState state = hudStates.computeIfAbsent(uuid, k -> new HudState(currentBalance));

            // Reset delta if expired
            if (System.currentTimeMillis() > state.deltaExpireTime) {
                state.delta = 0;
            }

            state.lastBalance = currentBalance;
            sendHudUpdate(player, state);
        }
    }

    /**
     * Sends a HUD packet or vanilla action bar message to an individual player.
     */
    public static void sendHudUpdate(ServerPlayer player, HudState state) {
        EconomyManager economy = EconomyManager.getInstance();
        UUID uuid = player.getUUID();

        String rawTitle = economy.getEquippedTitleText(uuid);
        boolean hasTitle = rawTitle != null && !rawTitle.isEmpty();
        boolean hudEnabled = economy.isHudEnabled(uuid);

        PacketDistributor.sendToPlayer(player, new BalanceSyncPayload(
            state.lastBalance,
            rawTitle == null ? "" : rawTitle,
            hasTitle,
            state.delta,
            state.deltaExpireTime,
            hudEnabled,
            economy.getHudOffsetX(uuid),
            economy.getHudOffsetY(uuid)
        ));
    }

    /**
     * Vanilla action bar fallback sender.
     */
    private static void sendVanillaActionBar(ServerPlayer player, HudState state) {
        String balanceStr = String.format("%,d", state.lastBalance);
        var message = Component.literal("Gold: ").withStyle(ChatFormatting.GOLD)
            .append(Component.literal(balanceStr).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
            .append(Component.literal(" G").withStyle(ChatFormatting.GOLD));

        long now = System.currentTimeMillis();
        if (state.delta != 0 && now < state.deltaExpireTime) {
            String prefix = state.delta > 0 ? " +" : " ";
            ChatFormatting color = state.delta > 0 ? ChatFormatting.GREEN : ChatFormatting.RED;
            String deltaStr = String.format("%,d", state.delta);
            message.append(Component.literal(prefix + deltaStr).withStyle(color, ChatFormatting.BOLD));
        }

        // Equipped title display
        String rawTitle = EconomyManager.getInstance().getEquippedTitleText(player.getUUID());
        if (rawTitle != null && !rawTitle.isEmpty()) {
            message.append(Component.literal(" [").withStyle(ChatFormatting.GRAY))
                .append(parseColorCodes(rawTitle))
                .append(Component.literal("]").withStyle(ChatFormatting.GRAY));
        }

        player.displayClientMessage(message, true); // true = action bar
    }

    /**
     * Replaces Minecraft color codes (&) with the section sign format (§) to build a Component.
     */
    private static Component parseColorCodes(String text) {
        if (text == null) return Component.literal("");
        return Component.literal(text.replace('&', '§'));
    }

    /**
     * Plays audio-visual transaction feedback effects.
     */
    private static void playTransactionEffects(ServerPlayer player, int delta) {
        try {
            if (delta > 0) {
                // Deposit: bright XP orb pickup sound + happy villager particles
                player.serverLevel().playSound(
                    null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS,
                    0.5f, 1.2f
                );
                player.serverLevel().sendParticles(
                    ParticleTypes.HAPPY_VILLAGER,
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    8, 0.4, 0.4, 0.4, 0.1
                );
            } else if (delta < 0) {
                // Withdrawal: light anvil sound
                player.serverLevel().playSound(
                    null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS,
                    0.2f, 1.8f
                );
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to play transaction aesthetic effects", e);
        }
    }
}
