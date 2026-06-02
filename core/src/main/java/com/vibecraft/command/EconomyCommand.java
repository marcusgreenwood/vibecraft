package com.vibecraft.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.vibecraft.rating.EconomyManager;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class EconomyCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("balance")
            .executes(context -> showBalanceSelf(context.getSource()))
            .then(Commands.literal("withdraw")
                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                    .executes(context -> withdrawMoney(
                        context.getSource(),
                        IntegerArgumentType.getInteger(context, "amount")
                    ))))
            .then(Commands.literal("admin").requires(source -> source.hasPermission(2))
                .then(Commands.literal("give")
                    .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("amount", IntegerArgumentType.integer(0))
                            .executes(context -> giveMoneyAdmin(
                                context.getSource(),
                                EntityArgument.getPlayer(context, "player"),
                                IntegerArgumentType.getInteger(context, "amount")
                            )))))
                .then(Commands.literal("take")
                    .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("amount", IntegerArgumentType.integer(0))
                            .executes(context -> takeMoneyAdmin(
                                context.getSource(),
                                EntityArgument.getPlayer(context, "player"),
                                IntegerArgumentType.getInteger(context, "amount")
                            )))))
                .then(Commands.literal("set")
                    .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("amount", IntegerArgumentType.integer(0))
                            .executes(context -> setMoneyAdmin(
                                context.getSource(),
                                EntityArgument.getPlayer(context, "player"),
                                IntegerArgumentType.getInteger(context, "amount")
                            )))))
                .then(Commands.literal("shop")
                    .then(Commands.literal("reload")
                        .executes(context -> reloadShopsAdmin(context.getSource()))))));
    }

    private static int reloadShopsAdmin(CommandSourceStack source) {
        boolean success = com.vibecraft.rating.ShopMenu.reloadConfigWithResult();
        if (success) {
            source.sendSuccess(() -> Component.literal("[Shop Reload] JSON config (config/vibecraft_shops_config.json) reloaded successfully!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            return 1;
        } else {
            source.sendSuccess(() -> Component.literal("[Reload Failed] JSON syntax error detected. Previous valid config is preserved.").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);
            return 0;
        }
    }

    private static int showBalanceSelf(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        int balance = EconomyManager.getInstance().getBalance(player.getUUID());
        source.sendSuccess(() -> Component.literal("[ My Balance ] ")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
            .append(Component.literal("Current Gold: ").withStyle(ChatFormatting.WHITE))
            .append(Component.literal(String.format("%,d Gold", balance)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)), false);
        return 1;
    }

    private static int withdrawMoney(CommandSourceStack source, int amount) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        EconomyManager economyManager = EconomyManager.getInstance();
        int currentBalance = economyManager.getBalance(player.getUUID());

        if (currentBalance < amount) {
            source.sendSuccess(() -> Component.literal("Insufficient gold to withdraw! (Current balance: " + String.format("%,d", currentBalance) + " Gold)").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        Inventory inventory = player.getInventory();
        if (inventory.getFreeSlot() == -1) {
            source.sendSuccess(() -> Component.literal("Inventory is full! Please make room before withdrawing.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        // Deduct the money from the player's account
        boolean success = economyManager.subtractBalance(player.getUUID(), amount);
        if (!success) {
            source.sendSuccess(() -> Component.literal("Withdrawal processing failed.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        // Create the physical cash paper item
        ItemStack voucher = new ItemStack(Items.PAPER, 1);

        // Generate secure unique voucherId (Proposal B!)
        String voucherId = "VB-" + UUID.randomUUID().toString().substring(0, 13).toUpperCase();

        // Store custom voucher data inside NBT CUSTOM_DATA
        CompoundTag customNbt = new CompoundTag();
        customNbt.putInt("voucherAmount", amount);
        customNbt.putString("voucherIssuer", player.getName().getString());
        customNbt.putString("voucherId", voucherId);

        String timeStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        customNbt.putString("voucherTime", timeStr);
        voucher.set(DataComponents.CUSTOM_DATA, CustomData.of(customNbt));

        // Determine grade names, color formatting, and glint (shining) effects based on value
        String name;
        ChatFormatting nameColor;
        boolean enableGlint = false;

        if (amount < 1000) {
            name = "Gold Voucher";
            nameColor = ChatFormatting.WHITE;
        } else if (amount < 10000) {
            name = "Silver Gold Note";
            nameColor = ChatFormatting.AQUA;
        } else {
            name = "Golden High-Value Note";
            nameColor = ChatFormatting.GOLD;
            enableGlint = true; // Enables golden shimmering effect override!
        }

        // Apply visual custom name and glint components (compliant with 1.20.5+ / 1.21.1)
        voucher.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(nameColor, ChatFormatting.BOLD));
        if (enableGlint) {
            voucher.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        }

        // Format signature description lore in natural Korean! (System B)
        List<Component> loreLines = new ArrayList<>();
        loreLines.add(Component.literal(""));
        loreLines.add(Component.literal(" Amount: ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(String.format("%,d Gold", amount)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)));
        loreLines.add(Component.literal(" Issuer: ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(player.getName().getString()).withStyle(ChatFormatting.WHITE)));
        loreLines.add(Component.literal(" Issued: ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(timeStr).withStyle(ChatFormatting.WHITE)));
        loreLines.add(Component.literal(" Voucher ID: ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(voucherId).withStyle(ChatFormatting.WHITE)));
        loreLines.add(Component.literal(""));
        loreLines.add(Component.literal("Right-click to deposit into your account.").withStyle(ChatFormatting.LIGHT_PURPLE).withStyle(ChatFormatting.ITALIC));

        voucher.set(DataComponents.LORE, new ItemLore(loreLines));

        // Insert into player's inventory with safety drop fallback
        if (!inventory.add(voucher)) {
            player.drop(voucher, false);
            player.sendSystemMessage(Component.literal("Inventory was full — voucher was dropped on the ground.").withStyle(ChatFormatting.YELLOW));
        }

        source.sendSuccess(() -> Component.literal("[ Withdrawal Complete ] ")
            .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
            .append(Component.literal(String.format("%,d Gold", amount)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
            .append(Component.literal(" voucher has been issued to your inventory.").withStyle(ChatFormatting.WHITE)), false);

        return 1;
    }

    private static int giveMoneyAdmin(CommandSourceStack source, ServerPlayer target, int amount) {
        EconomyManager.getInstance().addBalance(target.getUUID(), amount);
        source.sendSuccess(() -> Component.literal("[Admin] ")
            .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
            .append(Component.literal(target.getName().getString() + " received ").withStyle(ChatFormatting.WHITE))
            .append(Component.literal(String.format("%,d Gold", amount)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
            .append(Component.literal(" successfully.").withStyle(ChatFormatting.WHITE)), true);

        target.sendSystemMessage(Component.literal("[ Bonus Gold ] ")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
            .append(Component.literal("From admin: ").withStyle(ChatFormatting.WHITE))
            .append(Component.literal(String.format("%,d Gold", amount)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
            .append(Component.literal(" has been given to you!").withStyle(ChatFormatting.WHITE)));
        return 1;
    }

    private static int takeMoneyAdmin(CommandSourceStack source, ServerPlayer target, int amount) {
        boolean success = EconomyManager.getInstance().subtractBalance(target.getUUID(), amount);
        if (success) {
            source.sendSuccess(() -> Component.literal("[Admin] ")
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
                .append(Component.literal(target.getName().getString() + "'s gold ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal(String.format("%,d Gold", amount)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                .append(Component.literal(" deducted.").withStyle(ChatFormatting.WHITE)), true);

            target.sendSystemMessage(Component.literal("[Gold Deducted] ")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                .append(Component.literal("By admin: ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal(String.format("%,d Gold", amount)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                .append(Component.literal(" has been deducted.").withStyle(ChatFormatting.WHITE)));
            return 1;
        } else {
            source.sendSuccess(() -> Component.literal("Target's balance is less than the deduction amount. Deduction failed.").withStyle(ChatFormatting.RED), false);
            return 0;
        }
    }

    private static int setMoneyAdmin(CommandSourceStack source, ServerPlayer target, int amount) {
        EconomyManager.getInstance().setBalance(target.getUUID(), amount);
        source.sendSuccess(() -> Component.literal("[Admin] ")
            .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
            .append(Component.literal(target.getName().getString() + "'s gold set to ").withStyle(ChatFormatting.WHITE))
            .append(Component.literal(String.format("%,d Gold", amount)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
            .append(Component.literal(".").withStyle(ChatFormatting.WHITE)), true);

        target.sendSystemMessage(Component.literal("[Gold Changed] ")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
            .append(Component.literal("Your gold was set to ").withStyle(ChatFormatting.WHITE))
            .append(Component.literal(String.format("%,d Gold", amount)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
            .append(Component.literal(" by admin.").withStyle(ChatFormatting.WHITE)));
        return 1;
    }
}
