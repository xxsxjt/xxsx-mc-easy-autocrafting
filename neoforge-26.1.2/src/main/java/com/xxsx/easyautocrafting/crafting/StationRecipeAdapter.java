package com.xxsx.easyautocrafting.crafting;

import com.xxsx.easyautocrafting.engine.PlanStep;
import com.xxsx.easyautocrafting.engine.RecipeSpec;
import com.xxsx.easyautocrafting.engine.StationType;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * Extensible station adapter SPI allowing both vanilla crafting blocks and modded worktables
 * (such as Artisan Worktables / 工匠作坊) to plug into the recursive crafting tree.
 */
public interface StationRecipeAdapter {
    StationType stationType();

    record LiveRecipe(RecipeSpec spec, ExecutionHandler executor) {
    }

    @FunctionalInterface
    interface ExecutionHandler {
        CraftOutcome execute(ServerLevel level, List<ItemStack> suppliedInputs, PlanStep step);
    }

    record CraftOutcome(boolean success, ItemStack output, List<ItemStack> remainders) {
        public static CraftOutcome failed() {
            return new CraftOutcome(false, ItemStack.EMPTY, List.of());
        }
    }

    List<LiveRecipe> collectRecipes(ServerLevel level);
}
