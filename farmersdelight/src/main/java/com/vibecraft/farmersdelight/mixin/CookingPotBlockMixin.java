package com.vibecraft.farmersdelight.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vectorwing.farmersdelight.common.block.CookingPotBlock;
import vectorwing.farmersdelight.common.block.entity.CookingPotBlockEntity;
import vectorwing.farmersdelight.common.crafting.CookingPotRecipe;
import vectorwing.farmersdelight.common.registry.ModRecipeTypes;

import java.util.ArrayList;
import java.util.List;

@Mixin(CookingPotBlock.class)
public class CookingPotBlockMixin {

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void onUseItemOn(ItemStack heldItem, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<ItemInteractionResult> cir) {
        cir.setReturnValue(ItemInteractionResult.SUCCESS);

        if (level.isClientSide()) {
            return;
        }

        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof CookingPotBlockEntity)) {
            return;
        }
        CookingPotBlockEntity pot = (CookingPotBlockEntity) be;

        // 1. Check if a completed meal is ready
        ItemStack mealStack = pot.getInventory().getStackInSlot(8);
        if (!mealStack.isEmpty()) {
            if (heldItem.is(Items.BOWL) || heldItem.is(Items.GLASS_BOTTLE)) {
                ItemStack mealCopy = mealStack.copy();
                mealCopy.setCount(1);

                if (!player.getAbilities().instabuild) {
                    heldItem.shrink(1);
                }

                if (!player.getInventory().add(mealCopy)) {
                    player.drop(mealCopy, false);
                }

                mealStack.shrink(1);
                pot.getInventory().setStackInSlot(8, mealStack.isEmpty() ? ItemStack.EMPTY : mealStack);

                pot.setChanged();
                level.sendBlockUpdated(pos, state, state, 3);
                level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 1.0f, 1.0f);
                return;
            }
        }

        // 2. Try cooking when bowl/bottle is used with ingredients present
        if (!heldItem.isEmpty() && mealStack.isEmpty()) {
            if (heldItem.is(Items.BOWL) || heldItem.is(Items.GLASS_BOTTLE)) {
                RecipeHolder<CookingPotRecipe> match = findMatchingRecipe(pot, level, heldItem);
                if (match != null) {
                    CookingPotRecipe recipe = match.value();
                    ItemStack result = recipe.getResultItem(level.registryAccess()).copy();

                    // Clear ingredient slots 0-5
                    for (int i = 0; i < 6; i++) {
                        pot.getInventory().setStackInSlot(i, ItemStack.EMPTY);
                    }

                    // Consume player's bowl/bottle
                    if (!player.getAbilities().instabuild) {
                        heldItem.shrink(1);
                    }

                    // Store completed meal in slot 8
                    pot.getInventory().setStackInSlot(8, result);
                    pot.setChanged();
                    level.sendBlockUpdated(pos, state, state, 3);

                    level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1.0f, 1.0f);
                    if (level instanceof ServerLevel serverLevel) {
                        serverLevel.sendParticles(
                            ParticleTypes.HAPPY_VILLAGER,
                            pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5,
                            10, 0.3, 0.2, 0.3, 0.02
                        );
                    }
                    return;
                } else {
                    // No matching recipe: clear all ingredients
                    List<ItemStack> currentInputs = getCurrentInputs(pot);
                    if (!currentInputs.isEmpty()) {
                        for (int i = 0; i < 6; i++) {
                            pot.getInventory().setStackInSlot(i, ItemStack.EMPTY);
                        }
                        pot.setChanged();
                        level.sendBlockUpdated(pos, state, state, 3);

                        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0f, 1.0f);
                        if (level instanceof ServerLevel serverLevel) {
                            serverLevel.sendParticles(
                                ParticleTypes.SMOKE,
                                pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                                15, 0.15, 0.15, 0.15, 0.02
                            );
                        }
                        player.sendSystemMessage(Component.literal("No matching recipe found. Ingredients cleared."));
                    }
                    return;
                }
            }
        }

        // 3. Insert ingredient on normal right-click
        if (!heldItem.isEmpty()) {
            ItemStack currentMeal = pot.getInventory().getStackInSlot(8);
            if (!currentMeal.isEmpty()) {
                return; // Cannot add ingredients while a completed meal is waiting
            }

            // Find an empty slot (0-5)
            int emptySlot = -1;
            for (int i = 0; i < 6; i++) {
                if (pot.getInventory().getStackInSlot(i).isEmpty()) {
                    emptySlot = i;
                    break;
                }
            }

            if (emptySlot != -1) {
                ItemStack insertStack = heldItem.copy();
                insertStack.setCount(1);
                pot.getInventory().setStackInSlot(emptySlot, insertStack);

                if (!player.getAbilities().instabuild) {
                    heldItem.shrink(1);
                }

                level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0f, 1.0f);
                pot.setChanged();

                sendIngredientsMessage(pot, player);
            } else {
                player.sendSystemMessage(Component.literal("The cooking pot is full!"));
            }
        } else {
            // Empty-hand click: show current ingredients message
            sendIngredientsMessage(pot, player);
        }
    }

    private List<ItemStack> getCurrentInputs(CookingPotBlockEntity pot) {
        List<ItemStack> inputs = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            ItemStack stack = pot.getInventory().getStackInSlot(i);
            if (!stack.isEmpty()) {
                inputs.add(stack);
            }
        }
        return inputs;
    }

    private void sendIngredientsMessage(CookingPotBlockEntity pot, Player player) {
        List<ItemStack> currentInputs = getCurrentInputs(pot);
        List<String> ingredientNames = new ArrayList<>();
        for (ItemStack stack : currentInputs) {
            ingredientNames.add(stack.getHoverName().getString() + " x" + stack.getCount());
        }
        String msg = "Current ingredients: " + (ingredientNames.isEmpty() ? "None" : String.join(", ", ingredientNames));
        player.sendSystemMessage(Component.literal(msg));
    }

    private RecipeHolder<CookingPotRecipe> findMatchingRecipe(CookingPotBlockEntity pot, Level level, ItemStack containerStack) {
        List<ItemStack> currentInputs = getCurrentInputs(pot);
        if (currentInputs.isEmpty()) {
            return null;
        }

        List<RecipeHolder<?>> allRecipes = (List) level.getRecipeManager().getAllRecipesFor(ModRecipeTypes.COOKING.get());
        for (RecipeHolder<?> entry : allRecipes) {
            if (entry.value() instanceof CookingPotRecipe) {
                CookingPotRecipe recipe = (CookingPotRecipe) entry.value();
                ItemStack recipeContainer = recipe.getOutputContainer();

                // Check if the recipe's required container matches what the player is holding
                if (recipeContainer.isEmpty() || recipeContainer.is(containerStack.getItem())) {
                    if (isExactMatch(recipe, currentInputs)) {
                        return (RecipeHolder<CookingPotRecipe>) entry;
                    }
                }
            }
        }
        return null;
    }

    private boolean isExactMatch(CookingPotRecipe recipe, List<ItemStack> inputs) {
        List<Ingredient> recipeIngredients = recipe.getIngredients();
        if (inputs.size() != recipeIngredients.size()) {
            return false;
        }
        boolean[] recipeUsed = new boolean[recipeIngredients.size()];
        return canMatch(inputs, 0, recipeIngredients, recipeUsed);
    }

    private boolean isRecipePrefix(CookingPotRecipe recipe, List<ItemStack> inputs) {
        List<Ingredient> recipeIngredients = recipe.getIngredients();
        if (inputs.size() > recipeIngredients.size()) {
            return false;
        }
        boolean[] recipeUsed = new boolean[recipeIngredients.size()];
        return canMatch(inputs, 0, recipeIngredients, recipeUsed);
    }

    private boolean canMatch(List<ItemStack> inputs, int inputIndex, List<Ingredient> recipeIngredients, boolean[] recipeUsed) {
        if (inputIndex >= inputs.size()) {
            return true;
        }
        ItemStack inputStack = inputs.get(inputIndex);
        for (int i = 0; i < recipeIngredients.size(); i++) {
            if (!recipeUsed[i] && recipeIngredients.get(i).test(inputStack)) {
                recipeUsed[i] = true;
                if (canMatch(inputs, inputIndex + 1, recipeIngredients, recipeUsed)) {
                    return true;
                }
                recipeUsed[i] = false;
            }
        }
        return false;
    }
}
