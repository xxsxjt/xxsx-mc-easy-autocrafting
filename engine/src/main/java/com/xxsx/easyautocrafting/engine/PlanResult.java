package com.xxsx.easyautocrafting.engine;

import java.util.List;
import java.util.Map;

/**
 * Outcome of recursive crafting tree planning.
 */
public record PlanResult(
    boolean success,
    String targetItem,
    int requestedCount,
    int craftableCount,
    List<PlanStep> steps,
    Map<String, Integer> missingMaterials,
    String failureReason
) {
    public PlanResult {
        steps = steps == null ? List.of() : List.copyOf(steps);
        missingMaterials = missingMaterials == null ? Map.of() : Map.copyOf(missingMaterials);
        failureReason = failureReason == null ? "" : failureReason;
    }

    public static PlanResult ok(String targetItem, int requestedCount, List<PlanStep> steps) {
        return new PlanResult(true, targetItem, requestedCount, requestedCount, steps, Map.of(), "");
    }

    public static PlanResult failed(String targetItem, int requestedCount, int craftableCount,
                                    Map<String, Integer> missingMaterials, String reason) {
        return new PlanResult(false, targetItem, requestedCount, craftableCount, List.of(), missingMaterials, reason);
    }
}
