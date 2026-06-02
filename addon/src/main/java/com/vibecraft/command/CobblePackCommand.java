package com.vibecraft.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.storage.party.PartyStore;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.api.moves.Move;
import com.vibecraft.Vibecraft;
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
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

import java.util.ArrayList;
import java.util.List;

public class CobblePackCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        // English Commands
        dispatcher.register(Commands.literal("packpokemon")
            .then(Commands.argument("slot", IntegerArgumentType.integer(1, 6))
                .executes(context -> packPokemon(context.getSource(), IntegerArgumentType.getInteger(context, "slot")))));

        dispatcher.register(Commands.literal("unpackpokemon")
            .executes(context -> unpackPokemon(context.getSource())));
    }

    // Safely check how many pokemon are actually in the party (fixed size list contains nulls)
    public static int getPartyCount(PartyStore party) {
        int count = 0;
        for (int i = 0; i < 6; i++) {
            if (party.get(i) != null) {
                count++;
            }
        }
        return count;
    }

    // Safety Upgrade: Check if the player is currently participating in an active Pokemon battle
    public static boolean isPlayerInBattle(ServerPlayer player) {
        try {
            return com.cobblemon.mod.common.battles.BattleRegistry.getBattleByParticipatingPlayer(player) != null;
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to check battle state for player: " + player.getName().getString(), e);
            return false;
        }
    }

    private static int packPokemon(CommandSourceStack source, int slot) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("Only players can use this command.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        // Safety check: Block packaging during battles
        if (isPlayerInBattle(player)) {
            source.sendSuccess(() -> Component.literal("You cannot pack a Pokemon during battle!").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        PartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
        Pokemon pokemon = party.get(slot - 1);

        if (pokemon == null) {
            source.sendSuccess(() -> Component.literal("No Pokemon in party slot " + slot + "!").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        // Create the Token item (Nether Star as approved by user)
        ItemStack token = new ItemStack(Items.NETHER_STAR, 1);

        // Serialize Pokemon to NBT (using saveToNBT with registry manager)
        CompoundTag pokemonNbt = pokemon.saveToNBT(player.registryAccess(), new CompoundTag());

        // Store inside CustomData component (compliant with 1.20.5+)
        CompoundTag customNbt = new CompoundTag();
        customNbt.put("pokemonNbt", pokemonNbt);
        token.set(DataComponents.CUSTOM_DATA, CustomData.of(customNbt));

        // Format names & lore (passing false to getDisplayName in Kotlin JVM call)
        boolean isShiny = pokemon.getShiny();
        String shinyPrefix = isShiny ? "★ " : "";
        ChatFormatting color = isShiny ? ChatFormatting.GOLD : ChatFormatting.AQUA;

        // Translates species name automatically based on client language!
        String translationKey = "cobblemon.species." + pokemon.getSpecies().getName().toLowerCase() + ".name";
        MutableComponent speciesName = Component.translatable(translationKey);
        String nameStr = shinyPrefix + speciesName.getString() + " Token";

        token.set(DataComponents.CUSTOM_NAME, Component.literal(nameStr).withStyle(color).withStyle(ChatFormatting.BOLD));

        List<Component> loreLines = new ArrayList<>();
        loreLines.add(Component.literal(""));

        // 1. Show status (Fainted or HP/MaxHP)
        if (pokemon.isFainted()) {
            loreLines.add(Component.literal("Status: [Fainted]").withStyle(ChatFormatting.RED).withStyle(ChatFormatting.BOLD));
        } else {
            loreLines.add(Component.literal("HP: " + pokemon.getCurrentHealth() + " / " + pokemon.getMaxHealth()).withStyle(ChatFormatting.GREEN));
        }

        // 2. Gender
        String genderStr = "Gender: ?";
        ChatFormatting genderColor = ChatFormatting.GRAY;
        switch (pokemon.getGender().toString().toUpperCase()) {
            case "MALE":
                genderStr = "Gender: Male";
                genderColor = ChatFormatting.BLUE;
                break;
            case "FEMALE":
                genderStr = "Gender: Female";
                genderColor = ChatFormatting.LIGHT_PURPLE;
                break;
        }
        loreLines.add(Component.literal(genderStr).withStyle(genderColor));

        // 3. Level
        loreLines.add(Component.literal("Level: Lv. " + pokemon.getLevel()).withStyle(ChatFormatting.YELLOW));

        // 4. Nature
        String natureKey = pokemon.getNature().getName().getPath();
        String translatedNature = translateNature(natureKey);
        loreLines.add(Component.literal("Nature: " + translatedNature + " (" + natureKey + ")").withStyle(ChatFormatting.GOLD));

        // 5. Current Stats display
        loreLines.add(Component.literal("Stats:").withStyle(ChatFormatting.DARK_GREEN).withStyle(ChatFormatting.BOLD));
        loreLines.add(Component.literal("  - Attack: " + pokemon.getAttack()).withStyle(ChatFormatting.GRAY));
        loreLines.add(Component.literal("  - Defense: " + pokemon.getDefence()).withStyle(ChatFormatting.GRAY));
        loreLines.add(Component.literal("  - Sp. Atk: " + pokemon.getSpecialAttack()).withStyle(ChatFormatting.GRAY));
        loreLines.add(Component.literal("  - Sp. Def: " + pokemon.getSpecialDefence()).withStyle(ChatFormatting.GRAY));
        loreLines.add(Component.literal("  - Speed: " + pokemon.getSpeed()).withStyle(ChatFormatting.GRAY));

        // 6. Learned Moves
        loreLines.add(Component.literal("Moves:").withStyle(ChatFormatting.DARK_PURPLE).withStyle(ChatFormatting.BOLD));
        int moveCount = 0;
        for (Move move : pokemon.getMoveSet()) {
            if (move != null) {
                loreLines.add(Component.literal("  - ").withStyle(ChatFormatting.GRAY).append(move.getDisplayName().copy().withStyle(ChatFormatting.WHITE)));
                moveCount++;
            }
        }
        if (moveCount == 0) {
            loreLines.add(Component.literal("  (No moves learned)").withStyle(ChatFormatting.GRAY));
        }

        loreLines.add(Component.literal(""));
        loreLines.add(Component.literal("Right-click to unpack!").withStyle(ChatFormatting.LIGHT_PURPLE).withStyle(ChatFormatting.ITALIC));

        token.set(DataComponents.LORE, new ItemLore(loreLines));

        // Attempt to give to player
        Inventory inventory = player.getInventory();
        if (inventory.getFreeSlot() == -1) {
            source.sendSuccess(() -> Component.literal("Your inventory is full!").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        // Remove from Cobblemon party
        party.remove(pokemon);

        // Give the token item to the player
        inventory.add(token);

        source.sendSuccess(() -> Component.literal("Successfully packed " + speciesName.getString() + " into a token!").withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    public static int unpackPokemon(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSuccess(() -> Component.literal("Only players can use this command.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        // Safety check: Block unpacking during battles
        if (isPlayerInBattle(player)) {
            source.sendSuccess(() -> Component.literal("You cannot unpack a Pokemon during battle!").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        ItemStack heldItem = player.getMainHandItem();
        if (!isPokemonToken(heldItem)) {
            source.sendSuccess(() -> Component.literal("You are not holding a valid Pokemon token!").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        PartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
        if (getPartyCount(party) >= 6) {
            source.sendSuccess(() -> Component.literal("Party is full! Please release a Pokemon first.").withStyle(ChatFormatting.RED), false);
            return 0;
        }

        boolean success = unpackItem(player, heldItem, party);
        if (success) {
            source.sendSuccess(() -> Component.literal("Successfully unpacked the Pokemon!").withStyle(ChatFormatting.GREEN), false);
            return 1;
        } else {
            source.sendSuccess(() -> Component.literal("Failed to unpack the Pokemon from the token.").withStyle(ChatFormatting.RED), false);
            return 0;
        }
    }

    public static boolean isPokemonToken(ItemStack stack) {
        if (stack.isEmpty() || !stack.is(Items.NETHER_STAR)) return false;
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) return false;
        CompoundTag nbt = customData.copyTag();
        return nbt.contains("pokemonNbt");
    }

    public static boolean unpackItem(ServerPlayer player, ItemStack stack, PartyStore party) {
        try {
            CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
            if (customData == null) return false;
            CompoundTag nbt = customData.copyTag();
            CompoundTag pokemonNbt = nbt.getCompound("pokemonNbt");

            // Reconstruct Pokemon from NBT (passing player's registry manager as required in 1.20.5+/1.21.1)
            Pokemon pokemon = Pokemon.Companion.loadFromNBT(player.registryAccess(), pokemonNbt);
            if (pokemon == null) return false;

            // Add back to Cobblemon party
            party.add(pokemon);

            // Play Spawn Visual & Audio Effects!
            try {
                net.minecraft.server.level.ServerLevel world = player.serverLevel();
                double x = player.getX();
                double y = player.getY() + 0.5;
                double z = player.getZ();

                // Spawn beautiful magical particles (POOF, HAPPY_VILLAGER, and PORTAL)
                world.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, x, y, z, 20, 0.5, 0.5, 0.5, 0.15);
                world.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, x, y, z, 15, 0.5, 0.5, 0.5, 0.1);
                world.sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL, x, y, z, 30, 0.3, 0.3, 0.3, 0.5);

                // Play satisfying firework twinkling and evoker spell sounds!
                world.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_TWINKLE, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
                world.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.EVOKER_CAST_SPELL, net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1.2f);
            } catch (Exception e) {
                Vibecraft.LOGGER.error("Failed to play spawn effects", e);
            }

            // Consume the Token item
            stack.shrink(1);
            return true;
        } catch (Exception e) {
            Vibecraft.LOGGER.error("Failed to unpack Pokemon from token", e);
            return false;
        }
    }

    // Nature Translation
    private static String translateNature(String natureKey) {
        switch (natureKey.toLowerCase()) {
            case "hardy": return "Hardy";
            case "lonely": return "Lonely";
            case "brave": return "Brave";
            case "adamant": return "Adamant";
            case "naughty": return "Naughty";
            case "bold": return "Bold";
            case "docile": return "Docile";
            case "relaxed": return "Relaxed";
            case "impish": return "Impish";
            case "lax": return "Lax";
            case "timid": return "Timid";
            case "hasty": return "Hasty";
            case "serious": return "Serious";
            case "jolly": return "Jolly";
            case "naive": return "Naive";
            case "modest": return "Modest";
            case "mild": return "Mild";
            case "quiet": return "Quiet";
            case "bashful": return "Bashful";
            case "rash": return "Rash";
            case "calm": return "Calm";
            case "gentle": return "Gentle";
            case "sassy": return "Sassy";
            case "careful": return "Careful";
            case "quirky": return "Quirky";
            default: return natureKey;
        }
    }
}
