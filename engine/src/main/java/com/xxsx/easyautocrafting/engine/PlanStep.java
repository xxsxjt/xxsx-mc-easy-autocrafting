package com.xxsx.easyautocrafting.engine;

import java.util.List;
import java.util.Objects;

/**
 * A single concrete crafting invocation in execution order (dependencies first).
 */
public record PlanStep(
    String recipeId,
    StationType station,
    String outputItem,
    int outputCount,
    int crafts,
    List<String> chosenInputs,
    List<String> expectedRemainders
) {
    public PlanStep {
        Objects.requireNonNull(recipeId, "recipeId");
        Objects.requireNonNull(station, "station");
        Objects.requireNonNull(outputItem, "outputItem");
        chosenInputs = chosenInputs == null ? List.of() : List.copyOf(chosenInputs);
        expectedRemainders = expectedRemainders == null ? List.of() : List.copyOf(expectedRemainders);
    }

    public int totalProduced() {
        return outputCount * crafts;
    }
}
