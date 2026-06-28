package com.vibecraft.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.vibecraft.rating.EconomyManager;
import com.vibecraft.rating.HudBalanceManager;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

import java.util.Map;
import java.util.Set;

/**
 * Unified server command class for managing title system, HUD toggle, and HUD position settings.
 */
public class TitleCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("title")
            // 1. [Admin] /title create <titleId> <text>
            .then(Commands.literal("create")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("titleId", StringArgumentType.word())
                    .then(Commands.argument("text", StringArgumentType.greedyString())
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            String titleId = StringArgumentType.getString(context, "titleId").toLowerCase();
                            String text = StringArgumentType.getString(context, "text");

                            // Length validation (max 12 visible chars excluding color codes)
                            String stripped = text.replaceAll("&[0-9a-fk-orxX]", "");
                            if (stripped.length() > 12) {
                                source.sendFailure(Component.literal("Title text (excluding color codes) must be 12 characters or fewer."));
                                return 0;
                            }

                            EconomyManager.getInstance().createSystemTitle(titleId, text);
                            source.sendSuccess(() -> Component.literal("[Title System] ")
                                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                                .append(Component.literal("New title '").withStyle(ChatFormatting.WHITE))
                                .append(Component.literal(titleId).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
                                .append(Component.literal("' (display: '").withStyle(ChatFormatting.WHITE))
                                .append(parseColorCodes(text))
                                .append(Component.literal("') has been created.").withStyle(ChatFormatting.WHITE)), true);

                            return 1;
                        })
                    )
                )
            )
            // 2. [Admin] /title delete <titleId>
            .then(Commands.literal("delete")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("titleId", StringArgumentType.word())
                    .executes(context -> {
                        CommandSourceStack source = context.getSource();
                        String titleId = StringArgumentType.getString(context, "titleId").toLowerCase();

                        if (!EconomyManager.getInstance().getSystemTitles().containsKey(titleId)) {
                            source.sendFailure(Component.literal("This title ID does not exist."));
                            return 0;
                        }

                        EconomyManager.getInstance().deleteSystemTitle(titleId);
                        source.sendSuccess(() -> Component.literal("[Title System] ")
                            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                            .append(Component.literal("Title '").withStyle(ChatFormatting.WHITE))
                            .append(Component.literal(titleId).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD))
                            .append(Component.literal("' has been permanently deleted.").withStyle(ChatFormatting.WHITE)), true);

                        return 1;
                    })
                )
            )
            // 3. [Admin] /title give <player> <titleId>
            .then(Commands.literal("give")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("player", EntityArgument.player())
                    .then(Commands.argument("titleId", StringArgumentType.word())
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            ServerPlayer target = EntityArgument.getPlayer(context, "player");
                            String titleId = StringArgumentType.getString(context, "titleId").toLowerCase();

                            Map<String, String> systemTitles = EconomyManager.getInstance().getSystemTitles();
                            if (!systemTitles.containsKey(titleId)) {
                                source.sendFailure(Component.literal("This title ID is not registered. Please create it first."));
                                return 0;
                            }

                            EconomyManager.getInstance().grantPlayerTitle(target.getUUID(), titleId);
                            source.sendSuccess(() -> Component.literal("[Title Gift] ")
                                .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
                                .append(Component.literal(target.getName().getString()).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
                                .append(Component.literal(" received '").withStyle(ChatFormatting.WHITE))
                                .append(parseColorCodes(systemTitles.get(titleId)))
                                .append(Component.literal("' permanently!").withStyle(ChatFormatting.WHITE)), true);

                            // Notify the receiving player
                            target.sendSystemMessage(Component.literal("[New Title Unlocked!] ")
                                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)
                                .append(Component.literal("New title '").withStyle(ChatFormatting.WHITE))
                                .append(parseColorCodes(systemTitles.get(titleId)))
                                .append(Component.literal("' gifted by admin! (Check /title list)").withStyle(ChatFormatting.WHITE)));

                            return 1;
                        })
                    )
                )
            )
            // 4. [Admin] /title revoke <player> <titleId>
            .then(Commands.literal("revoke")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("player", EntityArgument.player())
                    .then(Commands.argument("titleId", StringArgumentType.word())
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            ServerPlayer target = EntityArgument.getPlayer(context, "player");
                            String titleId = StringArgumentType.getString(context, "titleId").toLowerCase();

                            EconomyManager.getInstance().revokePlayerTitle(target.getUUID(), titleId);
                            source.sendSuccess(() -> Component.literal("[Title Revoked] ")
                                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
                                .append(Component.literal(target.getName().getString()).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
                                .append(Component.literal(" had title '").withStyle(ChatFormatting.WHITE))
                                .append(Component.literal(titleId).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                                .append(Component.literal("' forcibly revoked.").withStyle(ChatFormatting.WHITE)), true);

                            return 1;
                        })
                    )
                )
            )
            // 5. [Player] /title list
            .then(Commands.literal("list")
                .executes(context -> {
                    CommandSourceStack source = context.getSource();
                    ServerPlayer player = source.getPlayerOrException();

                    EconomyManager economy = EconomyManager.getInstance();
                    Set<String> unlocked = economy.getPlayerUnlockedTitles(player.getUUID());
                    Map<String, String> systemTitles = economy.getSystemTitles();
                    String equippedId = economy.getEquippedTitleId(player.getUUID());

                    source.sendSuccess(() -> Component.literal("=== [ My Titles ] ===").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);

                    if (unlocked.isEmpty()) {
                        source.sendSuccess(() -> Component.literal(" No titles owned yet.").withStyle(ChatFormatting.GRAY), false);
                        source.sendSuccess(() -> Component.literal(" Earn ELO or collect gold to get titles!").withStyle(ChatFormatting.GRAY), false);
                        source.sendSuccess(() -> Component.literal("===========================").withStyle(ChatFormatting.GOLD), false);
                        return 1;
                    }

                    for (String titleId : unlocked) {
                        String text = systemTitles.get(titleId);
                        if (text == null) continue;

                        boolean isEquipped = titleId.equals(equippedId);
                        var itemMessage = Component.literal(" > ").withStyle(ChatFormatting.GRAY)
                            .append(parseColorCodes(text))
                            .append(Component.literal(" "));

                        if (isEquipped) {
                            itemMessage.append(Component.literal("[Equipped]").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC, ChatFormatting.BOLD));
                        } else {
                            // Clickable button to equip (/title equip <ID>)
                            var button = Component.literal("[Equip]")
                                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                                .setStyle(Style.EMPTY.withClickEvent(
                                    new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/title equip " + titleId)
                                ));
                            itemMessage.append(button);
                        }

                        source.sendSuccess(() -> itemMessage, false);
                    }

                    source.sendSuccess(() -> Component.literal("===========================").withStyle(ChatFormatting.GOLD), false);
                    return 1;
                })
            )
            // 6. [Player] /title equip <titleId>
            .then(Commands.literal("equip")
                .then(Commands.argument("titleId", StringArgumentType.word())
                    .executes(context -> {
                        CommandSourceStack source = context.getSource();
                        ServerPlayer player = source.getPlayerOrException();
                        String titleId = StringArgumentType.getString(context, "titleId").toLowerCase();

                        EconomyManager economy = EconomyManager.getInstance();
                        boolean success = economy.equipTitle(player, titleId);

                        if (!success) {
                            source.sendFailure(Component.literal("You don't own or this title ID does not exist. (Check /title list)"));
                            return 0;
                        }

                        source.sendSuccess(() -> Component.literal("[Title Equipped] ")
                            .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                            .append(Component.literal("Title '").withStyle(ChatFormatting.WHITE))
                            .append(parseColorCodes(economy.getEquippedTitleText(player.getUUID())))
                            .append(Component.literal("' equipped successfully!").withStyle(ChatFormatting.WHITE)), false);

                        // Trigger HUD refresh
                        HudBalanceManager.triggerUpdate(player.getUUID(), 0);
                        return 1;
                    })
                )
            )
            // 7. [Player] /title remove
            .then(Commands.literal("remove")
                .executes(context -> {
                    CommandSourceStack source = context.getSource();
                    ServerPlayer player = source.getPlayerOrException();

                    EconomyManager.getInstance().unequipTitle(player);
                    source.sendSuccess(() -> Component.literal("[Title Removed] ")
                        .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
                        .append(Component.literal("Your equipped title has been unequipped.").withStyle(ChatFormatting.WHITE)), false);

                    // Trigger HUD refresh
                    HudBalanceManager.triggerUpdate(player.getUUID(), 0);
                    return 1;
                })
            )
        );

        // /hud command handling
        dispatcher.register(Commands.literal("hud")
            // 1. /hud toggle
            .then(Commands.literal("toggle")
                .executes(context -> {
                    CommandSourceStack source = context.getSource();
                    ServerPlayer player = source.getPlayerOrException();

                    boolean current = EconomyManager.getInstance().isHudEnabled(player.getUUID());
                    boolean nextState = !current;
                    EconomyManager.getInstance().setHudEnabled(player.getUUID(), nextState);

                    source.sendSuccess(() -> Component.literal("[HUD Setting] ")
                        .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
                        .append(Component.literal("Premium HUD has been ").withStyle(ChatFormatting.WHITE))
                        .append(Component.literal(nextState ? "Enabled (ON)" : "Disabled (OFF)").withStyle(nextState ? ChatFormatting.GREEN : ChatFormatting.RED, ChatFormatting.BOLD))
                        .append(Component.literal(".").withStyle(ChatFormatting.WHITE)), false);

                    HudBalanceManager.triggerUpdate(player.getUUID(), 0);
                    return 1;
                })
            )
            // 2. /hud position <X> <Y>
            .then(Commands.literal("position")
                // /hud position reset
                .then(Commands.literal("reset")
                    .executes(context -> {
                        CommandSourceStack source = context.getSource();
                        ServerPlayer player = source.getPlayerOrException();

                        EconomyManager.getInstance().setHudOffset(player.getUUID(), 8, 8);
                        source.sendSuccess(() -> Component.literal("[HUD Reset] ")
                            .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                            .append(Component.literal("HUD position reset to default: ").withStyle(ChatFormatting.WHITE))
                            .append(Component.literal("X: 8, Y: 8").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                            .append(Component.literal(".").withStyle(ChatFormatting.WHITE)), false);

                        HudBalanceManager.triggerUpdate(player.getUUID(), 0);
                        return 1;
                    })
                )
                // /hud position <X> <Y>
                .then(Commands.argument("posX", IntegerArgumentType.integer(0, 1000))
                    .then(Commands.argument("posY", IntegerArgumentType.integer(0, 1000))
                        .executes(context -> {
                            CommandSourceStack source = context.getSource();
                            ServerPlayer player = source.getPlayerOrException();
                            int x = IntegerArgumentType.getInteger(context, "posX");
                            int y = IntegerArgumentType.getInteger(context, "posY");

                            EconomyManager.getInstance().setHudOffset(player.getUUID(), x, y);
                            source.sendSuccess(() -> Component.literal("[HUD Position] ")
                                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
                                .append(Component.literal("HUD position set to X: ").withStyle(ChatFormatting.WHITE))
                                .append(Component.literal(String.valueOf(x)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                                .append(Component.literal(", Y: ").withStyle(ChatFormatting.WHITE))
                                .append(Component.literal(String.valueOf(y)).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                                .append(Component.literal(" (applied!).").withStyle(ChatFormatting.WHITE)), false);

                            // Trigger immediate HUD packet update
                            HudBalanceManager.triggerUpdate(player.getUUID(), 0);
                            return 1;
                        })
                    )
                )
            )
        );
    }

    /**
     * Replaces Minecraft color codes (&) with the section sign format (§) to build a Component.
     */
    public static Component parseColorCodes(String text) {
        if (text == null) return Component.literal("");
        return Component.literal(text.replace('&', '§'));
    }
}
