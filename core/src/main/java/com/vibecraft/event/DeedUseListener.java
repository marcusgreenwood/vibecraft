package com.vibecraft.event;

import com.vibecraft.rating.LandManager;
import com.vibecraft.rating.SpawnProtectionManager;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public class DeedUseListener {

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        Level level = event.getLevel();
        InteractionHand hand = event.getHand();

        if (level.isClientSide) {
            return;
        }

        ItemStack stack = player.getItemInHand(hand);

        // Only run on Server and Main hand, and check if it's the custom Land Deed
        if (hand == InteractionHand.MAIN_HAND && isLandDeed(stack)) {
            ServerPlayer serverPlayer = (ServerPlayer) player;

            // Check world: Must be Overworld
            String worldId = level.dimension().location().toString();
            if (!worldId.equals(Level.OVERWORLD.location().toString())) {
                serverPlayer.sendSystemMessage(
                    Component.literal("[Land Deed] Land can only be purchased in the Overworld dimension!")
                        .withStyle(ChatFormatting.RED)
                );
                event.setCanceled(true);
                return;
            }

            BlockPos pos = serverPlayer.blockPosition();

            // Check if inside protected spawn area (indestructible zone)
            if (SpawnProtectionManager.isProtected(level, pos, null)) {
                serverPlayer.sendSystemMessage(
                    Component.literal("[Land Deed] You cannot purchase land inside the protected spawn zone!")
                        .withStyle(ChatFormatting.RED)
                );
                event.setCanceled(true);
                return;
            }

            ChunkPos chunkPos = new ChunkPos(pos);

            // Check if chunk is already owned
            LandManager.OwnerInfo owner = LandManager.getInstance().getOwnerInfo(worldId, chunkPos.x, chunkPos.z);
            if (owner != null) {
                String ownerDisplay = owner.ownerName != null ? owner.ownerName : "Unknown Player";
                serverPlayer.sendSystemMessage(
                    Component.literal("[Land Deed] This chunk is already owned! (Owner: " + ownerDisplay + ")")
                        .withStyle(ChatFormatting.RED)
                );
                event.setCanceled(true);
                return;
            }

            // Send private confirmation message to player
            sendConfirmationPrompt(serverPlayer, chunkPos.x, chunkPos.z);
            event.setCanceled(true);
        }
    }

    private static boolean isLandDeed(ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() != Items.PAPER) {
            return false;
        }
        net.minecraft.world.item.component.CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null) {
            return customData.copyTag().getBoolean("isLandDeed");
        }
        return false;
    }

    private static void sendConfirmationPrompt(ServerPlayer player, int chunkX, int chunkZ) {
        player.sendSystemMessage(Component.literal(""));
        player.sendSystemMessage(Component.literal("========================================").withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.literal("[ Land Deed Confirmation ]").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
        player.sendSystemMessage(Component.literal("Would you like to purchase and claim the chunk you are standing in?").withStyle(ChatFormatting.WHITE));
        player.sendSystemMessage(Component.literal(String.format(" Chunk Coordinates: (X: %d, Z: %d)", chunkX, chunkZ)).withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.literal(" Confirming will consume 1 Land Deed from your inventory.").withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.literal(""));

        MutableComponent confirmBtn = Component.literal("  [ Confirm ]  ").withStyle(style -> style
            .withColor(ChatFormatting.GREEN)
            .withBold(true)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, String.format("/land_purchase_confirm %d %d", chunkX, chunkZ)))
            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to immediately purchase and claim this chunk.")))
        );

        MutableComponent cancelBtn = Component.literal("  [ Cancel ]  ").withStyle(style -> style
            .withColor(ChatFormatting.RED)
            .withBold(true)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/land_purchase_cancel"))
            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to cancel the purchase.")))
        );

        player.sendSystemMessage(confirmBtn.append(cancelBtn));
        player.sendSystemMessage(Component.literal("========================================").withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.literal(""));
    }
}
