package com.xxsx.easyautocrafting.engine;

import java.util.List;
import java.util.Objects;

/**
 * Pure, loader-independent recipe definition for recursive planning.
 * Each ingredient slot lists one or more acceptable alternative item keys (e.g. any log tag).
 * {@code preservedToolSlots} marks 0-based ingredient indices whose input item is a reusable
 * tool or container (hammer, wire cutters, bucket) that returns after each craft operation.
 */
public record RecipeSpec(
    String recipeId,
    StationType station,
    String outputItem,
    int outputCount,
    List<List<String>> ingredientSlots,
    List<String> guaranteedRemainders
) {
    public RecipeSpec {
        Objects.requireNonNull(recipeId, "recipeId");
        Objects.requireNonNull(station, "station");
        Objects.requireNonNull(outputItem, "outputItem");
        if (outputCount <= 0) {
            throw new IllegalArgumentException("outputCount must be > 0");
        }
        ingredientSlots = ingredientSlots == null ? List.of() : ingredientSlots.stream()
            .map(alts -> alts == null ? List.<String>of() : List.copyOf(alts))
            .toList();
        guaranteedRemainders = guaranteedRemainders == null ? List.of() : List.copyOf(guaranteedRemainders);
    }

    public static RecipeSpec crafting(String recipeId, String outputItem, int outputCount,
                                      List<List<String>> ingredientSlots) {
        return new RecipeSpec(recipeId, StationType.CRAFTING, outputItem, outputCount, ingredientSlots, List.of());
    }

    public static RecipeSpec withRemainders(String recipeId, StationType station, String outputItem,
                                            int outputCount, List<List<String>> ingredientSlots,
                                            List<String> remainders) {
        return new RecipeSpec(recipeId, station, outputItem, outputCount, ingredientSlots, remainders);
    }
}
