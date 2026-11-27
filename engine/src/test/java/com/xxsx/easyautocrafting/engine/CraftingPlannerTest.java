package com.xxsx.easyautocrafting.engine;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CraftingPlannerTest {
    @Test
    void craftsTechPackToolChainPreservingHammerAndCutters() {
        // User's signature scenario:
        // Ingot + Hammer -> Plate (returns Hammer)
        // Plate + Cutters -> Wire (returns Cutters)
        // Wire + Rubber -> Insulated Wire
        // Insulated Wire x2 + Plate -> Circuit
        // Plate x4 + Circuit -> Machine Casing
        List<RecipeSpec> recipes = List.of(
            RecipeSpec.withRemainders("tech:plate", StationType.CRAFTING, "tech:plate", 1,
                List.of(List.of("minecraft:copper_ingot"), List.of("tech:hammer")),
                List.of("tech:hammer")),
            RecipeSpec.withRemainders("tech:wire", StationType.CRAFTING, "tech:wire", 2,
                List.of(List.of("tech:plate"), List.of("tech:wire_cutters")),
                List.of("tech:wire_cutters")),
            RecipeSpec.crafting("tech:insulated_wire", "tech:insulated_wire", 1,
                List.of(List.of("tech:wire"), List.of("tech:rubber"))),
            RecipeSpec.crafting("tech:circuit", "tech:circuit", 1,
                List.of(List.of("tech:insulated_wire"), List.of("tech:insulated_wire"), List.of("tech:plate"))),
            RecipeSpec.crafting("tech:machine_casing", "tech:machine_casing", 1,
                List.of(List.of("tech:plate"), List.of("tech:plate"), List.of("tech:plate"),
                    List.of("tech:plate"), List.of("tech:circuit")))
        );

        CraftingPlanner planner = new CraftingPlanner(recipes);
        // Only ONE hammer and ONE wire_cutters in stock, plus 6 copper ingots and 2 rubber!
        Map<String, Integer> stock = Map.of(
            "tech:hammer", 1,
            "tech:wire_cutters", 1,
            "minecraft:copper_ingot", 6,
            "tech:rubber", 2
        );

        PlanResult result = planner.plan("tech:machine_casing", 1, stock, false);
        assertTrue(result.success(), "Expected tech chain with reusable tools to succeed: " + result.missingMaterials());
        assertFalse(result.steps().isEmpty());
        assertEquals("tech:machine_casing", result.steps().get(result.steps().size() - 1).outputItem());
    }

    @Test
    void backtracksAcrossAlternativeIngredients() {
        List<RecipeSpec> recipes = List.of(
            RecipeSpec.crafting("mc:oak_planks", "mc:oak_planks", 4, List.of(List.of("mc:oak_log"))),
            RecipeSpec.crafting("mc:birch_planks", "mc:birch_planks", 4, List.of(List.of("mc:birch_log"))),
            RecipeSpec.crafting("mc:stick", "mc:stick", 4, List.of(
                List.of("mc:oak_planks", "mc:birch_planks"),
                List.of("mc:oak_planks", "mc:birch_planks")))
        );
        CraftingPlanner planner = new CraftingPlanner(recipes);
        PlanResult res = planner.plan("mc:stick", 4, Map.of("mc:birch_log", 1), false);
        assertTrue(res.success());
        assertEquals(2, res.steps().size());
        assertEquals("mc:birch_planks", res.steps().get(0).outputItem());
    }

    @Test
    void fallsBackAcrossMultipleRecipesForSameOutput() {
        List<RecipeSpec> recipes = List.of(
            RecipeSpec.crafting("r:torch_coal", "mc:torch", 4, List.of(List.of("mc:coal"), List.of("mc:stick"))),
            RecipeSpec.crafting("r:torch_charcoal", "mc:torch", 4, List.of(List.of("mc:charcoal"), List.of("mc:stick")))
        );
        CraftingPlanner planner = new CraftingPlanner(recipes);
        PlanResult res = planner.plan("mc:torch", 4, Map.of("mc:charcoal", 1, "mc:stick", 1), false);
        assertTrue(res.success());
        assertEquals("r:torch_charcoal", res.steps().get(0).recipeId());
    }

    @Test
    void reusesSurplusIntermediatesAcrossSubsequentSteps() {
        List<RecipeSpec> recipes = List.of(
            RecipeSpec.crafting("mc:planks", "mc:planks", 4, List.of(List.of("mc:log"))),
            RecipeSpec.crafting("mc:chest", "mc:chest", 1, List.of(
                List.of("mc:planks"), List.of("mc:planks"), List.of("mc:planks"), List.of("mc:planks"),
                List.of("mc:planks"), List.of("mc:planks"), List.of("mc:planks"), List.of("mc:planks")))
        );
        CraftingPlanner planner = new CraftingPlanner(recipes);
        PlanResult res = planner.plan("mc:chest", 1, Map.of("mc:log", 2), false);
        assertTrue(res.success());
        assertEquals(2, res.steps().get(0).crafts());
    }

    @Test
    void detectsCyclesWithoutStackOverflow() {
        List<RecipeSpec> recipes = List.of(
            RecipeSpec.crafting("r:block", "mc:iron_block", 1,
                List.of(List.of("mc:iron_ingot"), List.of("mc:iron_ingot"), List.of("mc:iron_ingot"))),
            RecipeSpec.crafting("r:ingot", "mc:iron_ingot", 9, List.of(List.of("mc:iron_block")))
        );
        CraftingPlanner planner = new CraftingPlanner(recipes);
        PlanResult res = planner.plan("mc:iron_block", 1, Map.of(), false);
        assertFalse(res.success());
        assertFalse(res.missingMaterials().isEmpty());
    }

    @Test
    void batchCraftBinarySearchesMaximumCraftableAmount() {
        List<RecipeSpec> recipes = List.of(
            RecipeSpec.crafting("mc:planks", "mc:planks", 4, List.of(List.of("mc:log"))),
            RecipeSpec.crafting("mc:table", "mc:crafting_table", 1, List.of(
                List.of("mc:planks"), List.of("mc:planks"), List.of("mc:planks"), List.of("mc:planks")))
        );
        CraftingPlanner planner = new CraftingPlanner(recipes);
        PlanResult res = planner.planBatch("mc:crafting_table", 64, Map.of("mc:log", 5));
        assertTrue(res.success());
        assertEquals(5, res.craftableCount());
    }

    @Test
    void reportsExactMissingLeafMaterialsWhenInsufficient() {
        List<RecipeSpec> recipes = List.of(
            RecipeSpec.crafting("mc:stick", "mc:stick", 4, List.of(List.of("mc:planks"), List.of("mc:planks"))),
            RecipeSpec.crafting("mc:pick", "mc:iron_pickaxe", 1, List.of(
                List.of("mc:iron_ingot"), List.of("mc:iron_ingot"), List.of("mc:iron_ingot"),
                List.of("mc:stick"), List.of("mc:stick")))
        );
        CraftingPlanner planner = new CraftingPlanner(recipes);
        PlanResult res = planner.plan("mc:iron_pickaxe", 1, Map.of("mc:iron_ingot", 1, "mc:planks", 2), false);
        assertFalse(res.success());
        assertEquals(2, res.missingMaterials().get("mc:iron_ingot"));
    }

    @Test
    void multiStationRecipesUnlockOnlyWhenStationPresent() {
        List<RecipeSpec> recipes = List.of(
            new RecipeSpec("smelt:iron", StationType.SMELTING, "mc:iron_ingot", 1,
                List.of(List.of("mc:raw_iron")), List.of()),
            new RecipeSpec("artisan:gear", StationType.ARTISAN_WORKTABLE, "tech:gear", 1,
                List.of(List.of("mc:iron_ingot"), List.of("mc:iron_ingot"), List.of("tech:hammer")),
                List.of("tech:hammer"))
        );
        CraftingPlanner craftingOnly = new CraftingPlanner(recipes, EnumSet.of(StationType.CRAFTING));
        assertFalse(craftingOnly.hasRecipe("tech:gear"));

        CraftingPlanner fullStations = new CraftingPlanner(
            recipes, EnumSet.of(StationType.CRAFTING, StationType.SMELTING, StationType.ARTISAN_WORKTABLE));
        PlanResult res = fullStations.plan("tech:gear", 1, Map.of("mc:raw_iron", 2, "tech:hammer", 1), false);
        assertTrue(res.success());
        assertEquals(StationType.SMELTING, res.steps().get(0).station());
        assertEquals(StationType.ARTISAN_WORKTABLE, res.steps().get(1).station());
    }

    @Test
    void allowUsingExistingTargetReducesRequiredCrafts() {
        List<RecipeSpec> recipes = List.of(
            RecipeSpec.crafting("mc:torch", "mc:torch", 4, List.of(List.of("mc:coal"), List.of("mc:stick")))
        );
        CraftingPlanner planner = new CraftingPlanner(recipes);
        PlanResult alreadyHave = planner.plan("mc:torch", 1, Map.of("mc:torch", 3), true);
        assertTrue(alreadyHave.success());
        assertTrue(alreadyHave.steps().isEmpty());

        PlanResult freshCraft = planner.plan("mc:torch", 1, Map.of("mc:torch", 3), false);
        assertFalse(freshCraft.success());
    }

    @Test
    void rejectsInvalidTargetOrNonPositiveCount() {
        CraftingPlanner planner = new CraftingPlanner(List.of());
        assertFalse(planner.plan("", 1, Map.of(), false).success());
        assertFalse(planner.plan("mc:stick", 0, Map.of(), false).success());
        assertFalse(planner.planBatch("mc:stick", -1, Map.of()).success());
    }
}
