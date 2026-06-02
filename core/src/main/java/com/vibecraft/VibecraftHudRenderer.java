package com.vibecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * Vibecraft Core HUD Renderer (NeoForge EVENT_BUS registered client-side class)
 * <p>
 * Renders a compact 16x16px 2D head skin + gold balance + title prefix background
 * at the player-configured offset coordinates.
 * </p>
 */
@EventBusSubscriber(modid = Vibecraft.MOD_ID, value = Dist.CLIENT)
public class VibecraftHudRenderer {

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        renderHudOverlay(event.getGuiGraphics(), event.getPartialTick().getGameTimeDeltaPartialTick(true));
    }

    /**
     * Renders a compact 16x16px 2D head skin + gold balance + title prefix at the player-configured offset coordinates.
     */
    private static void renderHudOverlay(GuiGraphics guiGraphics, float partialTick) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.options.hideGui || !VibecraftClient.hudEnabled) {
            return;
        }

        try {
            int startX = VibecraftClient.hudX;
            int startY = VibecraftClient.hudY;
            int headSize = 16; // 16px compact head size
            // 1. Render 2D face skin (uses Minecraft client skin resource cache)
            ResourceLocation skinTexture = client.player.getSkin().texture();
            if (skinTexture != null) {
                // Draw base face layer
                guiGraphics.blit(skinTexture, startX, startY, headSize, headSize, 8.0F, 8.0F, 8, 8, 64, 64);
                // Draw hat/helmet overlay layer
                guiGraphics.blit(skinTexture, startX, startY, headSize, headSize, 40.0F, 8.0F, 8, 8, 64, 64);
            }

            int textX = startX + headSize + 4; // Right-side skin margin
            long now = System.currentTimeMillis();
            boolean isDeltaActive = VibecraftClient.delta != 0 && now < VibecraftClient.deltaExpireTime;

            // 2. Variable layout calculation
            if (VibecraftClient.hasTitle) {
                // [Has title] - 2-line split layout
                // Line 1: coin icon + balance text
                String balanceText = String.format("%,d Gold", VibecraftClient.balance);
                var text = Component.literal("$ ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(balanceText).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
                guiGraphics.drawString(client.font, text, textX, startY - 1, 0xFFFFFF, true);

                // Render delta indicator next to line 1 if active
                if (isDeltaActive) {
                    int balanceWidth = client.font.width(text);
                    String prefix = VibecraftClient.delta > 0 ? " +" : " ";
                    ChatFormatting color = VibecraftClient.delta > 0 ? ChatFormatting.GREEN : ChatFormatting.RED;
                    String deltaText = String.format("%,d", VibecraftClient.delta);
                    guiGraphics.drawString(client.font, Component.literal(prefix + deltaText).withStyle(color, ChatFormatting.BOLD), textX + balanceWidth + 4, startY - 1, 0xFFFFFF, true);
                }

                // Line 2: title prefix background + "Title: " prefix + title text
                Component parsedTitle = parseColorCodes("&7Title: &r" + VibecraftClient.title);
                int boxY = startY + 9;

                // Render title text
                guiGraphics.drawString(client.font, parsedTitle, textX, boxY - 1, 0xFFFFFF, true);

            } else {
                // [No title] - single-line centered layout
                int centerY = startY + (headSize - 8) / 2;

                String balanceText = String.format("%,d Gold", VibecraftClient.balance);
                var text = Component.literal("$ ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(balanceText).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
                guiGraphics.drawString(client.font, text, textX, centerY, 0xFFFFFF, true);

                // Render delta change if active
                if (isDeltaActive) {
                    int balanceWidth = client.font.width(text);
                    String prefix = VibecraftClient.delta > 0 ? " +" : " ";
                    ChatFormatting color = VibecraftClient.delta > 0 ? ChatFormatting.GREEN : ChatFormatting.RED;
                    String deltaText = String.format("%,d", VibecraftClient.delta);
                    guiGraphics.drawString(client.font, Component.literal(prefix + deltaText).withStyle(color, ChatFormatting.BOLD), textX + balanceWidth + 4, centerY, 0xFFFFFF, true);
                }
            }

        } catch (Exception e) {
            // Defensive catch for HUD render exceptions
        }
    }

    /**
     * Replaces Minecraft color codes (&) with the section sign (§) and returns a Component object.
     */
    private static Component parseColorCodes(String text) {
        if (text == null) return Component.literal("");
        return Component.literal(text.replace('&', '§'));
    }
}
