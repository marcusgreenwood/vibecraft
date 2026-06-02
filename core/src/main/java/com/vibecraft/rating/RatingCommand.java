package com.vibecraft.rating;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;
import net.minecraft.commands.arguments.EntityArgument;
import com.mojang.brigadier.arguments.IntegerArgumentType;

import java.util.*;
import com.vibecraft.Vibecraft;

public class RatingCommand {

    private static final String WILD_SPAWN_FILE = "config/vibecraft_wild_spawn.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static class WildSpawnConfig {
        public double x = 0.5;
        public double y = 80.0;
        public double z = 0.5;
        public float yaw = 0.0f;
        public float pitch = 0.0f;
    }

    private static WildSpawnConfig wildSpawnConfig = new WildSpawnConfig();

    static {
        loadWildSpawn();
    }

    private static void loadWildSpawn() {
        try {
            java.io.File file = new java.io.File(WILD_SPAWN_FILE);
            if (file.exists()) {
                try (java.io.FileReader reader = new java.io.FileReader(file)) {
                    WildSpawnConfig loaded = GSON.fromJson(reader, WildSpawnConfig.class);
                    if (loaded != null) {
                        wildSpawnConfig = loaded;
                    }
                }
            } else {
                saveWildSpawn();
            }
        } catch (Exception e) {
            com.vibecraft.Vibecraft.LOGGER.error("Failed to load wild spawn configuration", e);
        }
    }

    private static void saveWildSpawn() {
        try {
            java.io.File file = new java.io.File(WILD_SPAWN_FILE);
            file.getParentFile().mkdirs();
            try (java.io.FileWriter writer = new java.io.FileWriter(file)) {
                GSON.toJson(wildSpawnConfig, writer);
            }
        } catch (Exception e) {
            com.vibecraft.Vibecraft.LOGGER.error("Failed to save wild spawn configuration", e);
        }
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        // Base admin systems (spawn npc, remove npc, reload config, set wild spawn)
        dispatcher.register(Commands.literal("rating")
            .then(Commands.literal("setwild").requires(source -> source.hasPermission(2))
                .executes(context -> setWildSpawn(context.getSource())))
            .then(Commands.literal("removenpc").requires(source -> source.hasPermission(2))
                .executes(context -> removeShopNpc(context.getSource())))
            .then(Commands.literal("reloadshops").requires(source -> source.hasPermission(2))
                .executes(context -> reloadShops(context.getSource())))
            .then(Commands.literal("spawnprotect").requires(source -> source.hasPermission(2))
                .then(Commands.literal("setcenter")
                    .executes(context -> setSpawnProtectCenter(context.getSource())))
                .then(Commands.literal("setradius")
                    .then(Commands.argument("radius", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0))
                        .executes(context -> setSpawnProtectRadius(context.getSource(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "radius")))))
                .then(Commands.literal("toggle")
                    .executes(context -> toggleSpawnProtect(context.getSource())))
                .then(Commands.literal("info")
                    .executes(context -> showSpawnProtectInfo(context.getSource())))));

        // Spawn protection command (English)
        dispatcher.register(Commands.literal("spawnprotect").requires(source -> source.hasPermission(2))
            .then(Commands.literal("setcenter")
                .executes(context -> setSpawnProtectCenter(context.getSource())))
            .then(Commands.literal("setradius")
                .then(Commands.argument("radius", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0))
                    .executes(context -> setSpawnProtectRadius(context.getSource(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "radius")))))
            .then(Commands.literal("toggle")
                .executes(context -> toggleSpawnProtect(context.getSource())))
            .then(Commands.literal("info")
                .executes(context -> showSpawnProtectInfo(context.getSource()))));

        // Spawn commands (English and Korean)
        dispatcher.register(Commands.literal("spawn")
            .executes(context -> teleportToSpawn(context.getSource())));
        dispatcher.register(Commands.literal("gotoSpawn")
            .executes(context -> teleportToSpawn(context.getSource())));

        // Wild commands
        dispatcher.register(Commands.literal("wild")
            .executes(context -> teleportToWild(context.getSource())));
        dispatcher.register(Commands.literal("wildtp")
            .executes(context -> teleportToWild(context.getSource())));

        // Land purchase confirmation command
        dispatcher.register(Commands.literal("land_purchase_confirm")
            .then(Commands.argument("chunkX", com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                .then(Commands.argument("chunkZ", com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                    .executes(context -> confirmLandPurchase(
                        context.getSource(),
                        com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "chunkX"),
                        com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "chunkZ")
                    )))));

        // Land purchase cancel command
        dispatcher.register(Commands.literal("land_purchase_cancel")
            .executes(context -> cancelLandPurchase(context.getSource())));

        // Admin land deed give command
        dispatcher.register(Commands.literal("land_deed_give").requires(source -> source.hasPermission(2))
            .then(Commands.argument("player", EntityArgument.player())
                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                    .executes(context -> giveLandDeed(
                        context.getSource(),
                        EntityArgument.getPlayer(context, "player"),
                        IntegerArgumentType.getInteger(context, "amount")
                    )))));

        dispatcher.register(Commands.literal("deed_give").requires(source -> source.hasPermission(2))
            .then(Commands.argument("player", EntityArgument.player())
                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                    .executes(context -> giveLandDeed(
                        context.getSource(),
                        EntityArgument.getPlayer(context, "player"),
                        IntegerArgumentType.getInteger(context, "amount")
                    )))));

        // Unified Admin shop config and npc management commands
        dispatcher.register(Commands.literal("shop_admin").requires(source -> source.hasPermission(2))
            .then(Commands.literal("spawn_villager")
                .then(Commands.argument("type", StringArgumentType.word())
                    .then(Commands.argument("name", StringArgumentType.greedyString())
                        .executes(context -> spawnShopNpc(context.getSource(),
                            StringArgumentType.getString(context, "type"),
                            StringArgumentType.getString(context, "name"))))))
            .then(Commands.literal("spawn_player")
                .then(Commands.argument("type", StringArgumentType.word())
                    .then(Commands.argument("skinOwner", StringArgumentType.string())
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                            .executes(context -> spawnPlayerNpc(context.getSource(),
                                StringArgumentType.getString(context, "type"),
                                StringArgumentType.getString(context, "skinOwner"),
                                StringArgumentType.getString(context, "name")))))))
            .then(Commands.literal("add")
                .then(Commands.argument("shopName", StringArgumentType.string())
                    .then(Commands.argument("price", IntegerArgumentType.integer(0))
                        .then(Commands.argument("slot", IntegerArgumentType.integer(0, 53))
                            .executes(context -> addShopItem(
                                context.getSource(),
                                StringArgumentType.getString(context, "shopName"),
                                IntegerArgumentType.getInteger(context, "price"),
                                IntegerArgumentType.getInteger(context, "slot")
                            ))))))
            .then(Commands.literal("remove")
                .then(Commands.argument("shopName", StringArgumentType.string())
                    .then(Commands.argument("slot", IntegerArgumentType.integer(0, 53))
                        .executes(context -> removeShopItem(
                            context.getSource(),
                            StringArgumentType.getString(context, "shopName"),
                            IntegerArgumentType.getInteger(context, "slot")
                        )))))
            .then(Commands.literal("delete_npc")
                .executes(context -> removeShopNpc(context.getSource()))));

        dispatcher.register(Commands.literal("shopadmin").requires(source -> source.hasPermission(2))
            .then(Commands.literal("spawn_villager")
                .then(Commands.argument("type", StringArgumentType.word())
                    .then(Commands.argument("name", StringArgumentType.greedyString())
                        .executes(context -> spawnShopNpc(context.getSource(),
                            StringArgumentType.getString(context, "type"),
                            StringArgumentType.getString(context, "name"))))))
            .then(Commands.literal("spawn_player")
                .then(Commands.argument("type", StringArgumentType.word())
                    .then(Commands.argument("skinOwner", StringArgumentType.string())
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                            .executes(context -> spawnPlayerNpc(context.getSource(),
                                StringArgumentType.getString(context, "type"),
                                StringArgumentType.getString(context, "skinOwner"),
                                StringArgumentType.getString(context, "name")))))))
            .then(Commands.literal("add")
                .then(Commands.argument("shopName", StringArgumentType.string())
                    .then(Commands.argument("price", IntegerArgumentType.integer(0))
                        .then(Commands.argument("slot", IntegerArgumentType.integer(0, 53))
                            .executes(context -> addShopItem(
                                context.getSource(),
                                StringArgumentType.getString(context, "shopName"),
                                IntegerArgumentType.getInteger(context, "price"),
                                IntegerArgumentType.getInteger(context, "slot")
                            ))))))
            .then(Commands.literal("remove")
                .then(Commands.argument("shopName", StringArgumentType.string())
                    .then(Commands.argument("slot", IntegerArgumentType.integer(0, 53))
                        .executes(context -> removeShopItem(
                            context.getSource(),
                            StringArgumentType.getString(context, "shopName"),
                            IntegerArgumentType.getInteger(context, "slot")
                        )))))
            .then(Commands.literal("delete_npc")
                .executes(context -> removeShopNpc(context.getSource()))));
    }

    private static int confirmLandPurchase(CommandSourceStack source, int chunkX, int chunkZ) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        player.getServer().execute(() -> {
            ItemStack stack = player.getMainHandItem();
            if (!isLandDeed(stack)) {
                player.sendSystemMessage(Component.literal("[Deed] You must hold a valid land deed in your main hand.").withStyle(ChatFormatting.RED));
                return;
            }

            // Check world: Must be Overworld
            String worldId = player.level().dimension().location().toString();
            if (!worldId.equals(net.minecraft.world.level.Level.OVERWORLD.location().toString())) {
                player.sendSystemMessage(Component.literal("[Deed] Land cannot be purchased in the wild or other dimensions!").withStyle(ChatFormatting.RED));
                return;
            }

            // Check if chunk is already owned
            if (LandManager.getInstance().isOwned(worldId, chunkX, chunkZ)) {
                player.sendSystemMessage(Component.literal("[Deed] This chunk is already owned by another player!").withStyle(ChatFormatting.RED));
                return;
            }

            // 1. Strict stand chunk check
            net.minecraft.world.level.ChunkPos playerChunk = new net.minecraft.world.level.ChunkPos(player.blockPosition());
            if (playerChunk.x != chunkX || playerChunk.z != chunkZ) {
                player.sendSystemMessage(Component.literal("[Deed] You must stand on the chunk you wish to purchase.").withStyle(ChatFormatting.RED));
                return;
            }

            // 2. Spawn protection check with target block coords center
            net.minecraft.core.BlockPos targetPos = new net.minecraft.core.BlockPos(chunkX * 16 + 8, player.blockPosition().getY(), chunkZ * 16 + 8);
            if (SpawnProtectionManager.isProtected(player.level(), targetPos, null)) {
                player.sendSystemMessage(Component.literal("[Deed] Cannot purchase land within the central spawn protection zone!").withStyle(ChatFormatting.RED));
                return;
            }

            // All checks passed! Proceed with purchase.
            stack.shrink(1);
            boolean success = LandManager.getInstance().claimChunk(worldId, chunkX, chunkZ, player.getUUID(), player.getName().getString());
            if (success) {
                // Play particle and sound effects
                net.minecraft.server.level.ServerLevel level = player.serverLevel();
                double px = player.getX();
                double py = player.getY() + 1.0;
                double pz = player.getZ();

                level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, px, py, pz, 30, 0.5, 0.5, 0.5, 0.15);
                level.playSound(null, px, py, pz, net.minecraft.sounds.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);

                player.sendSystemMessage(
                    Component.literal(String.format("[Land Purchase Complete] Chunk (X: %d, Z: %d) has been claimed as your protected zone!", chunkX, chunkZ))
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                );
            } else {
                player.sendSystemMessage(Component.literal("[Error] Purchase failed. Ownership may have changed.").withStyle(ChatFormatting.RED));
            }
        });

        return 1;
    }

    private static boolean isLandDeed(ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() != net.minecraft.world.item.Items.PAPER) {
            return false;
        }
        net.minecraft.world.item.component.CustomData customData = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (customData != null) {
            return customData.copyTag().getBoolean("isLandDeed");
        }
        return false;
    }

    private static int cancelLandPurchase(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        player.sendSystemMessage(Component.literal("Purchase cancelled.").withStyle(ChatFormatting.GRAY));
        return 1;
    }

    public static ItemStack createLandDeedStack(int count) {
        ItemStack stack = new ItemStack(net.minecraft.world.item.Items.PAPER, count);

        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
            Component.literal("[ Land Ownership Deed ]").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));

        List<Component> lore = new ArrayList<>();
        lore.add(Component.literal(""));
        lore.add(Component.literal(" Purpose: Document to claim land outside spawn").withStyle(ChatFormatting.GRAY));
        lore.add(Component.literal(" Usage: Stand on the chunk and right-click.").withStyle(ChatFormatting.YELLOW)
            .append(Component.literal(" (Right-click)").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)));
        lore.add(Component.literal("").withStyle(ChatFormatting.RED));
        lore.add(Component.literal(""));
        stack.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(lore));

        try {
            net.minecraft.nbt.CompoundTag nbt = new net.minecraft.nbt.CompoundTag();
            nbt.putBoolean("isLandDeed", true);
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.of(nbt));
        } catch (Exception e) {
            // Log fallback
        }

        return stack;
    }

    private static int giveLandDeed(CommandSourceStack source, ServerPlayer targetPlayer, int amount) {
        ItemStack stack = createLandDeedStack(amount);
        if (!targetPlayer.getInventory().add(stack)) {
            targetPlayer.drop(stack, false);
            targetPlayer.sendSystemMessage(Component.literal("Inventory was full — deed was dropped on the ground.").withStyle(ChatFormatting.YELLOW));
        }

        source.sendSuccess(() -> Component.literal("[Give] ")
            .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
            .append(Component.literal(targetPlayer.getName().getString()).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD))
            .append(Component.literal(" received " + amount + " land deed(s).").withStyle(ChatFormatting.GREEN)), true);

        targetPlayer.sendSystemMessage(Component.literal("[Received] Admin gave you " + amount + " land deed(s)!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));

        return 1;
    }

    private static boolean isNpcNameExists(net.minecraft.server.level.ServerLevel level, String name) {
        if (name == null || name.trim().isEmpty()) return false;
        String cleanName = name.replace('&', '§').trim();
        for (net.minecraft.world.entity.Entity entity : level.getAllEntities()) {
            if (entity.getTags().contains("vibecraft_shop") && entity.hasCustomName()) {
                String entName = entity.getCustomName().getString().replace('&', '§');
                if (entName.equalsIgnoreCase(cleanName)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int addShopItem(CommandSourceStack source, String shopName, int price, int slot) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            source.sendSuccess(() -> Component.literal("Hold the item you want to add to the shop in your main hand.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        String itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        int count = stack.getCount();

        String tempDisplayName = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME) != null
            ? stack.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME).getString()
            : stack.getHoverName().getString();

        if (!tempDisplayName.contains(" x") && !tempDisplayName.contains("x")) {
            tempDisplayName = tempDisplayName + " x" + count;
        }

        final String finalDisplayName = tempDisplayName;

        String description = "";
        net.minecraft.world.item.component.ItemLore lore = stack.get(net.minecraft.core.component.DataComponents.LORE);
        if (lore != null && !lore.lines().isEmpty()) {
            description = lore.lines().get(0).getString();
        }
        if (description.isEmpty()) {
            description = "An item available for trade at this shop.";
        }

        String nbtStr = "";
        try {
            net.minecraft.nbt.Tag nbtElement = stack.save(player.registryAccess());
            if (nbtElement instanceof net.minecraft.nbt.CompoundTag) {
                nbtStr = ((net.minecraft.nbt.CompoundTag) nbtElement).toString();
            }
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to serialize item stack to NBT", e);
        }

        boolean success = ShopMenu.addOrUpdateShopItem(shopName, slot, itemId, count, price, finalDisplayName, description, nbtStr);
        if (success) {
            source.sendSuccess(() -> Component.literal(String.format("[Shop Config] Item ID: %s, Name: %s added to shop [%s] slot %d (price: %d gold) successfully!", itemId, finalDisplayName, shopName, slot, price)).withStyle(ChatFormatting.GREEN), true);
            return 1;
        } else {
            source.sendSuccess(() -> Component.literal("Failed to add shop item. Check server logs.").withStyle(ChatFormatting.RED), false);
            return 0;
        }
    }

    private static int removeShopItem(CommandSourceStack source, String shopName, int slot) {
        boolean success = ShopMenu.removeShopItemAtSlot(shopName, slot);
        if (success) {
            source.sendSuccess(() -> Component.literal(String.format("[Shop Config] Item at slot %d in shop [%s] removed successfully!", slot, shopName)).withStyle(ChatFormatting.GREEN), true);
            return 1;
        } else {
            source.sendSuccess(() -> Component.literal("No registered item found at that slot, or removal failed.").withStyle(ChatFormatting.RED), false);
            return 0;
        }
    }

    private static int teleportToSpawn(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        if (isPlayerInBattle(player)) {
            source.sendSuccess(() -> Component.literal("Cannot teleport to spawn while in a battle!").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        player.getServer().execute(() -> {
            net.minecraft.server.level.ServerLevel spawnLevel = player.getServer().getLevel(net.minecraft.world.level.Level.OVERWORLD);
            if (spawnLevel != null) {
                net.minecraft.core.BlockPos spawnPos = spawnLevel.getSharedSpawnPos();
                player.teleportTo(spawnLevel, spawnPos.getX() + 0.5, (double) spawnPos.getY(), spawnPos.getZ() + 0.5, player.getYRot(), player.getXRot());

                sendTitle(player, "[ Spawn ]", ChatFormatting.AQUA, "Welcome to spawn!", ChatFormatting.GRAY);
                player.sendSystemMessage(Component.literal("Teleported to spawn!").withStyle(ChatFormatting.GREEN));
            }
        });
        return 1;
    }

    private static int teleportToWild(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        if (isPlayerInBattle(player)) {
            source.sendSuccess(() -> Component.literal("Cannot teleport to wild while in a battle!").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        player.getServer().execute(() -> {
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> wildKey =
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, net.minecraft.resources.ResourceLocation.parse("vibecraft:wild"));

            net.minecraft.server.level.ServerLevel wildLevel = player.getServer().getLevel(wildKey);
            if (wildLevel == null) {
                player.sendSystemMessage(Component.literal("Wild dimension not found. Contact server admin.").withStyle(ChatFormatting.RED));
                return;
            }

            double x = wildSpawnConfig.x;
            double y = wildSpawnConfig.y;
            double z = wildSpawnConfig.z;
            float yaw = wildSpawnConfig.yaw;
            float pitch = wildSpawnConfig.pitch;

            player.teleportTo(wildLevel, x, y, z, yaw, pitch);

            sendTitle(player, "[ Wild Adventure Zone ]", ChatFormatting.GREEN, "Catch wild Pokemon and explore!", ChatFormatting.GRAY);
            player.sendSystemMessage(Component.literal("Teleported to wild zone! Wild Pokemon await you.").withStyle(ChatFormatting.GREEN));
        });
        return 1;
    }

    private static int setWildSpawn(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> wildKey =
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, net.minecraft.resources.ResourceLocation.parse("vibecraft:wild"));

        if (player.level().dimension() != wildKey) {
            source.sendSuccess(() -> Component.literal("You must be in the wild dimension to set the wild spawn point!").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        wildSpawnConfig.x = player.getX();
        wildSpawnConfig.y = player.getY();
        wildSpawnConfig.z = player.getZ();
        wildSpawnConfig.yaw = player.getYRot();
        wildSpawnConfig.pitch = player.getXRot();

        saveWildSpawn();

        source.sendSuccess(() -> Component.literal("Wild spawn point set to your current location!").withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static void sendTitle(ServerPlayer player, String titleText, ChatFormatting titleColor, String subtitleText, ChatFormatting subtitleColor) {
        try {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(10, 40, 10));
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(
                Component.literal(subtitleText).withStyle(subtitleColor)
            ));
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(
                Component.literal(titleText).withStyle(titleColor, ChatFormatting.BOLD)
            ));
        } catch (Exception e) {
            com.vibecraft.Vibecraft.LOGGER.error("Failed to send Title packets to player " + player.getName().getString(), e);
        }
    }

    private static int spawnShopNpc(CommandSourceStack source, String type, String customName) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        String typeLower = type.toLowerCase();
        if (typeLower.equals("buy")) {
            typeLower = "buy";
        } else if (typeLower.equals("sell")) {
            typeLower = "sell";
        } else {
            source.sendSuccess(() -> Component.literal("Type must be 'buy' or 'sell'!").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        final String finalType = typeLower;

        if (customName == null || customName.trim().isEmpty()) {
            source.sendSuccess(() -> Component.literal("Please enter a unique name for this shop NPC.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        net.minecraft.server.level.ServerLevel level = player.serverLevel();
        if (isNpcNameExists(level, customName)) {
            source.sendSuccess(() -> Component.literal("[Spawn Failed] An NPC with that name already exists. Please use a unique name.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        net.minecraft.world.entity.npc.Villager villager = net.minecraft.world.entity.EntityType.VILLAGER.create(level);
        if (villager != null) {
            float spawnYaw = player.getYRot() + 180f;
            villager.moveTo(player.getX(), player.getY(), player.getZ(), spawnYaw, 0.0f);
            villager.setYRot(spawnYaw);
            villager.setYHeadRot(spawnYaw);
            villager.yBodyRot = spawnYaw;

            villager.setNoAi(true);
            villager.setInvulnerable(true);
            villager.setSilent(true);
            villager.addTag("vibecraft_shop");
            villager.addTag("shop_" + finalType);

            String formattedName = customName.replace('&', '§');
            villager.setCustomName(Component.literal(formattedName));
            villager.setCustomNameVisible(true);

            // Assign profession (buy = CLERIC, sell = FARMER)
            net.minecraft.world.entity.npc.VillagerProfession profession = finalType.equals("buy")
                ? net.minecraft.world.entity.npc.VillagerProfession.CLERIC
                : net.minecraft.world.entity.npc.VillagerProfession.FARMER;
            net.minecraft.world.entity.npc.VillagerType biomeType = net.minecraft.world.entity.npc.VillagerType.PLAINS;
            net.minecraft.world.entity.npc.VillagerData data = villager.getVillagerData();
            villager.setVillagerData(data.setProfession(profession).setType(biomeType).setLevel(5));

            level.addFreshEntity(villager);

            // Prevent collision / pushing via Scoreboard Team NEVER CollisionRule
            try {
                net.minecraft.world.scores.Scoreboard scoreboard = level.getServer().getScoreboard();
                String teamName = "unpushable_npcs";
                net.minecraft.world.scores.PlayerTeam team = scoreboard.getPlayerTeam(teamName);
                if (team == null) {
                    team = scoreboard.addPlayerTeam(teamName);
                    team.setCollisionRule(net.minecraft.world.scores.Team.CollisionRule.NEVER);
                }
                scoreboard.addPlayerToTeam(villager.getStringUUID(), team);
            } catch (Exception e) {
                // Ignore fallback
            }

            source.sendSuccess(() -> Component.literal("Villager NPC [" + formattedName + "] spawned successfully!").withStyle(ChatFormatting.GREEN), true);
        }
        return 1;
    }

    private static int removeShopNpc(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        net.minecraft.world.phys.AABB box = player.getBoundingBox().inflate(3.0);
        List<net.minecraft.world.entity.LivingEntity> list = player.level().getEntitiesOfClass(
            net.minecraft.world.entity.LivingEntity.class,
            box,
            entity -> entity.getTags().contains("vibecraft_shop")
        );

        if (list.isEmpty()) {
            source.sendSuccess(() -> Component.literal("No shop NPC found within 3 blocks.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        net.minecraft.world.entity.LivingEntity closest = list.get(0);
        double minDistance = player.distanceToSqr(closest);
        for (net.minecraft.world.entity.LivingEntity npc : list) {
            double dist = player.distanceToSqr(npc);
            if (dist < minDistance) {
                minDistance = dist;
                closest = npc;
            }
        }

        double x = closest.getX();
        double y = closest.getY() + 1.0;
        double z = closest.getZ();

        net.minecraft.server.level.ServerLevel level = player.serverLevel();
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, x, y, z, 15, 0.3, 0.3, 0.3, 0.05);
        level.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.ITEM_PICKUP, net.minecraft.sounds.SoundSource.NEUTRAL, 1.0f, 0.5f);

        closest.discard();

        source.sendSuccess(() -> Component.literal("Nearest shop NPC removed successfully!").withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int spawnPlayerNpc(CommandSourceStack source, String type, String skinOwner, String customName) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        String typeLower = type.toLowerCase();
        if (!typeLower.equals("buy") && !typeLower.equals("sell")) {
            source.sendSuccess(() -> Component.literal("Type must be 'buy' or 'sell'!").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        final String finalType = typeLower.equals("buy") ? "buy" : "sell";

        if (customName == null || customName.trim().isEmpty()) {
            source.sendSuccess(() -> Component.literal("Please enter a unique name for this shop NPC.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        net.minecraft.server.level.ServerLevel level = player.serverLevel();
        if (isNpcNameExists(level, customName)) {
            source.sendSuccess(() -> Component.literal("[Spawn Failed] An NPC with that name already exists. Please use a unique name.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        String parsedSkinOwner;
        boolean isDirect = false;
        if (skinOwner.startsWith("url:") || skinOwner.startsWith("base64:")) {
            parsedSkinOwner = skinOwner;
            isDirect = true;
        } else if (skinOwner.startsWith("http://") || skinOwner.startsWith("https://")) {
            parsedSkinOwner = "url:" + skinOwner;
            isDirect = true;
        } else if (skinOwner.length() > 36) {
            parsedSkinOwner = "base64:" + skinOwner;
            isDirect = true;
        } else {
            parsedSkinOwner = null;
        }

        if (isDirect) {
            player.getServer().execute(() -> {
                PlayerNpcEntity npc = Vibecraft.PLAYER_NPC.get().create(level);
                if (npc != null) {
                    float spawnYaw = player.getYRot() + 180f;
                    npc.moveTo(player.getX(), player.getY(), player.getZ(), spawnYaw, 0.0f);
                    npc.setYRot(spawnYaw);
                    npc.setYHeadRot(spawnYaw);
                    npc.yBodyRot = spawnYaw;

                    npc.setNoAi(true);
                    npc.setInvulnerable(true);
                    npc.setSilent(true);
                    npc.addTag("vibecraft_shop");
                    npc.addTag("shop_" + finalType);

                    String formattedName = customName.replace('&', '§');
                    npc.setCustomName(Component.literal(formattedName));
                    npc.setCustomNameVisible(true);

                    npc.setSkinOwner(parsedSkinOwner);
                    npc.setShopType(finalType);

                    level.addFreshEntity(npc);

                    // Prevent collision / pushing via Scoreboard Team NEVER CollisionRule
                    try {
                        net.minecraft.world.scores.Scoreboard scoreboard = level.getServer().getScoreboard();
                        String teamName = "unpushable_npcs";
                        net.minecraft.world.scores.PlayerTeam team = scoreboard.getPlayerTeam(teamName);
                        if (team == null) {
                            team = scoreboard.addPlayerTeam(teamName);
                            team.setCollisionRule(net.minecraft.world.scores.Team.CollisionRule.NEVER);
                        }
                        scoreboard.addPlayerToTeam(npc.getStringUUID(), team);
                    } catch (Exception e) {
                        // Ignore fallback
                    }

                    source.sendSuccess(() -> Component.literal("Custom skin player NPC [" + formattedName + "] spawned successfully!").withStyle(ChatFormatting.GREEN), true);
                }
            });
        } else {
            new Thread(() -> {
                UUID skinUuid = lookupMojangUuid(skinOwner);
                if (skinUuid == null) {
                    skinUuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + skinOwner).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }

                final UUID finalUuid = skinUuid;
                player.getServer().execute(() -> {
                    PlayerNpcEntity npc = Vibecraft.PLAYER_NPC.get().create(level);
                    if (npc != null) {
                        float spawnYaw = player.getYRot() + 180f;
                        npc.moveTo(player.getX(), player.getY(), player.getZ(), spawnYaw, 0.0f);
                        npc.setYRot(spawnYaw);
                        npc.setYHeadRot(spawnYaw);
                        npc.yBodyRot = spawnYaw;

                        npc.setNoAi(true);
                        npc.setInvulnerable(true);
                        npc.setSilent(true);
                        npc.addTag("vibecraft_shop");
                        npc.addTag("shop_" + finalType);

                        String formattedName = customName.replace('&', '§');
                        npc.setCustomName(Component.literal(formattedName));
                        npc.setCustomNameVisible(true);

                        npc.setSkinOwner(skinOwner + ":" + finalUuid.toString());
                        npc.setShopType(finalType);

                        level.addFreshEntity(npc);

                        // Prevent collision / pushing via Scoreboard Team NEVER CollisionRule
                        try {
                            net.minecraft.world.scores.Scoreboard scoreboard = level.getServer().getScoreboard();
                            String teamName = "unpushable_npcs";
                            net.minecraft.world.scores.PlayerTeam team = scoreboard.getPlayerTeam(teamName);
                            if (team == null) {
                                team = scoreboard.addPlayerTeam(teamName);
                                team.setCollisionRule(net.minecraft.world.scores.Team.CollisionRule.NEVER);
                            }
                            scoreboard.addPlayerToTeam(npc.getStringUUID(), team);
                        } catch (Exception e) {
                            // Ignore fallback
                        }

                        source.sendSuccess(() -> Component.literal("Custom skin player NPC [" + formattedName + "] spawned successfully!").withStyle(ChatFormatting.GREEN), true);
                    }
                });
            }).start();
        }

        return 1;
    }

    private static UUID lookupMojangUuid(String username) {
        try {
            java.net.URL url = new java.net.URL("https://api.mojang.com/users/profiles/minecraft/" + username);
            java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            if (conn.getResponseCode() == 200) {
                try (java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(conn.getInputStream()))) {
                    StringBuilder response = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        response.append(line);
                    }
                    com.google.gson.JsonObject json = com.google.gson.JsonParser.parseString(response.toString()).getAsJsonObject();
                    String uuidStr = json.get("id").getAsString();
                    String formatted = uuidStr.replaceFirst(
                        "(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{12})",
                        "$1-$2-$3-$4-$5"
                    );
                    return UUID.fromString(formatted);
                }
            }
        } catch (Exception e) {
            // Fallback
        }
        return null;
    }

    private static int reloadShops(CommandSourceStack source) {
        boolean success = com.vibecraft.rating.ShopMenu.reloadConfigWithResult();
        if (success) {
            source.sendSuccess(() -> Component.literal("[Shop Reload] Shop config (config/vibecraft_shops_config.json) reloaded successfully!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            return 1;
        } else {
            source.sendSuccess(() -> Component.literal("[Load Failed] JSON syntax error detected — reload failed! Previous valid config is preserved.").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);
            return 0;
        }
    }

    private static int setSpawnProtectCenter(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("This command can only be used by a player.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        String worldId = player.level().dimension().location().toString();
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();

        SpawnProtectionManager.setCenter(x, y, z, worldId);

        source.sendSuccess(() -> Component.literal("Spawn protection center set to your current position!").withStyle(ChatFormatting.GREEN), true);
        source.sendSuccess(() -> Component.literal(String.format("   World: %s / Coords: X: %.1f, Y: %.1f, Z: %.1f", worldId, x, y, z)).withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int setSpawnProtectRadius(CommandSourceStack source, int radius) {
        SpawnProtectionManager.setRadius(radius);
        source.sendSuccess(() -> Component.literal("Spawn protection radius set to " + radius + " blocks!").withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int toggleSpawnProtect(CommandSourceStack source) {
        boolean nextState = !SpawnProtectionManager.isEnabled();
        SpawnProtectionManager.setEnabled(nextState);
        String stateStr = nextState ? "Enabled (ON)" : "Disabled (OFF)";
        source.sendSuccess(() -> Component.literal("Spawn protection system is now " + stateStr + ".").withStyle(ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int showSpawnProtectInfo(CommandSourceStack source) {
        boolean enabled = SpawnProtectionManager.isEnabled();
        int radius = SpawnProtectionManager.getRadius();
        double cx = SpawnProtectionManager.getCenterX();
        double cy = SpawnProtectionManager.getCenterY();
        double cz = SpawnProtectionManager.getCenterZ();
        String worldId = SpawnProtectionManager.getWorldId();

        source.sendSuccess(() -> Component.literal("=== [ Spawn Protection Info ] ===").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        source.sendSuccess(() -> Component.literal(" Status: ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(enabled ? "Enabled (ON)" : "Disabled (OFF)").withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED)), false);
        source.sendSuccess(() -> Component.literal(" Radius: ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(radius + " blocks").withStyle(ChatFormatting.AQUA)), false);
        source.sendSuccess(() -> Component.literal(String.format(" Center: X: %.1f, Y: %.1f, Z: %.1f", cx, cy, cz)).withStyle(ChatFormatting.GRAY), false);
        source.sendSuccess(() -> Component.literal(" World: ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(worldId).withStyle(ChatFormatting.WHITE)), false);
        source.sendSuccess(() -> Component.literal("=======================================").withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    public static boolean isPlayerInBattle(ServerPlayer player) {
        try {
            Class<?> registryClass = Class.forName("com.cobblemon.mod.common.battles.BattleRegistry");
            java.lang.reflect.Method method = registryClass.getMethod("getBattleByParticipatingPlayer", net.minecraft.server.level.ServerPlayer.class);
            Object battle = method.invoke(null, player);
            return battle != null;
        } catch (Exception e) {
            return false;
        }
    }
}
