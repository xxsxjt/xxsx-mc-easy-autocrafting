package com.xxsx.easyautocrafting.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java recursive multi-station crafting tree planner.
 * Supports:
 * - Multi-step tech/adventure crafting chains (ingot -> plate w/ hammer -> wire w/ cutter -> circuit -> machine)
 * - Tool/container remainder preservation (reusable hammers, wire-cutters, buckets, bowls)
 * - Ingredient-slot backtracking and multi-recipe fallback
 * - Surplus intermediate reuse across subsequent steps
 * - Cycle detection & depth bounding
 * - Exact total leaf missing-material reporting
 * - Binary-search batch crafting
 */
public final class CraftingPlanner {
    public static final int DEFAULT_MAX_DEPTH = 16;

    private final Map<String, List<RecipeSpec>> recipesByOutput;
    private final Set<StationType> availableStations;
    private final int maxDepth;

    public CraftingPlanner(List<RecipeSpec> allRecipes) {
        this(allRecipes, EnumSet.of(StationType.CRAFTING), DEFAULT_MAX_DEPTH);
    }

    public CraftingPlanner(List<RecipeSpec> allRecipes, Set<StationType> availableStations) {
        this(allRecipes, availableStations, DEFAULT_MAX_DEPTH);
    }

    public CraftingPlanner(List<RecipeSpec> allRecipes, Set<StationType> availableStations, int maxDepth) {
        this.availableStations = availableStations == null || availableStations.isEmpty()
            ? EnumSet.of(StationType.CRAFTING)
            : EnumSet.copyOf(availableStations);
        this.maxDepth = Math.max(1, maxDepth);

        Map<String, List<RecipeSpec>> grouped = new LinkedHashMap<>();
        if (allRecipes != null) {
            for (RecipeSpec spec : allRecipes) {
                if (spec == null || !this.availableStations.contains(spec.station())) {
                    continue;
                }
                grouped.computeIfAbsent(spec.outputItem(), k -> new ArrayList<>()).add(spec);
            }
        }
        for (List<RecipeSpec> list : grouped.values()) {
            list.sort(Comparator
                .comparingInt((RecipeSpec r) -> r.station().ordinal())
                .thenComparingInt(r -> r.ingredientSlots().size())
                .thenComparing(RecipeSpec::recipeId));
        }
        Map<String, List<RecipeSpec>> frozen = new LinkedHashMap<>();
        for (Map.Entry<String, List<RecipeSpec>> entry : grouped.entrySet()) {
            frozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        this.recipesByOutput = Collections.unmodifiableMap(frozen);
    }

    public Set<String> allCraftableOutputs() {
        return recipesByOutput.keySet();
    }

    public boolean hasRecipe(String itemId) {
        return itemId != null && recipesByOutput.containsKey(itemId);
    }

    public Set<StationType> availableStations() {
        return Collections.unmodifiableSet(availableStations);
    }

    public PlanResult plan(String targetItem, int count, Map<String, Integer> initialStock) {
        return plan(targetItem, count, initialStock, false);
    }

    public PlanResult plan(String targetItem, int count, Map<String, Integer> initialStock,
                           boolean allowUsingExistingTarget) {
        if (targetItem == null || targetItem.isBlank() || count <= 0) {
            return PlanResult.failed(targetItem == null ? "" : targetItem, count, 0, Map.of(), "Invalid target or count");
        }

        Map<String, Integer> stock = sanitizeStock(initialStock);
        int needToCraft = count;
        if (allowUsingExistingTarget) {
            int have = stock.getOrDefault(targetItem, 0);
            int take = Math.min(have, needToCraft);
            if (take > 0) {
                stock.put(targetItem, have - take);
                needToCraft -= take;
            }
            if (needToCraft <= 0) {
                return PlanResult.ok(targetItem, count, List.of());
            }
        }

        List<PlanStep> steps = new ArrayList<>();
        Set<String> visiting = new HashSet<>();
        Map<String, Integer> missing = new LinkedHashMap<>();

        boolean ok = produce(targetItem, needToCraft, stock, steps, visiting, 0, missing);
        if (!ok) {
            return PlanResult.failed(targetItem, count, 0, missing, "Missing materials for " + targetItem);
        }
        return PlanResult.ok(targetItem, count, mergeAdjacentSteps(steps));
    }

    public PlanResult planBatch(String targetItem, int maxRequested, Map<String, Integer> initialStock) {
        if (targetItem == null || targetItem.isBlank() || maxRequested <= 0) {
            return PlanResult.failed(targetItem == null ? "" : targetItem, maxRequested, 0, Map.of(), "Invalid batch target or count");
        }
        PlanResult single = plan(targetItem, 1, initialStock, false);
        if (!single.success()) {
            return single;
        }
        PlanResult full = plan(targetItem, maxRequested, initialStock, false);
        if (full.success()) {
            return full;
        }

        int lo = 1;
        int hi = maxRequested - 1;
        PlanResult best = single;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            PlanResult candidate = plan(targetItem, mid, initialStock, false);
            if (candidate.success()) {
                best = candidate;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return best;
    }

    private boolean produce(String item, int amountNeeded, Map<String, Integer> stock,
                            List<PlanStep> steps, Set<String> visiting, int depth,
                            Map<String, Integer> missingOut) {
        if (amountNeeded <= 0) {
            return true;
        }
        if (depth >= maxDepth || visiting.contains(item)) {
            missingOut.merge(item, amountNeeded, Integer::sum);
            return false;
        }
        List<RecipeSpec> candidates = recipesByOutput.get(item);
        if (candidates == null || candidates.isEmpty()) {
            missingOut.merge(item, amountNeeded, Integer::sum);
            return false;
        }

        visiting.add(item);
        Map<String, Integer> smallestMissing = null;
        try {
            for (RecipeSpec recipe : candidates) {
                int crafts = (amountNeeded + recipe.outputCount() - 1) / recipe.outputCount();
                Map<String, Integer> stockCopy = new HashMap<>(stock);
                List<PlanStep> stepsCopy = new ArrayList<>(steps);
                Map<String, Integer> attemptMissing = new LinkedHashMap<>();
                boolean allCraftsOk = true;

                for (int c = 0; c < crafts; c++) {
                    List<String> chosenInputs = new ArrayList<>(recipe.ingredientSlots().size());
                    if (!satisfySlots(recipe, 0, stockCopy, stepsCopy, chosenInputs, visiting, depth + 1, attemptMissing)) {
                        allCraftsOk = false;
                        // Keep accumulating missing counts for remaining crafts using remaining stockCopy
                        continue;
                    }
                    for (String rem : recipe.guaranteedRemainders()) {
                        if (rem != null && !rem.isEmpty()) {
                            stockCopy.merge(rem, 1, Integer::sum);
                        }
                    }
                    stepsCopy.add(new PlanStep(
                        recipe.recipeId(),
                        recipe.station(),
                        recipe.outputItem(),
                        recipe.outputCount(),
                        1,
                        chosenInputs,
                        recipe.guaranteedRemainders()
                    ));
                    stockCopy.merge(recipe.outputItem(), recipe.outputCount(), Integer::sum);
                }

                if (allCraftsOk) {
                    int cur = stockCopy.getOrDefault(item, 0);
                    if (cur >= amountNeeded) {
                        stockCopy.put(item, cur - amountNeeded);
                        stock.clear();
                        stock.putAll(stockCopy);
                        steps.clear();
                        steps.addAll(stepsCopy);
                        return true;
                    }
                }
                if (smallestMissing == null || totalCount(attemptMissing) < totalCount(smallestMissing)) {
                    smallestMissing = attemptMissing;
                }
            }
        } finally {
            visiting.remove(item);
        }

        if (smallestMissing != null && !smallestMissing.isEmpty()) {
            for (Map.Entry<String, Integer> entry : smallestMissing.entrySet()) {
                missingOut.merge(entry.getKey(), entry.getValue(), Integer::sum);
            }
        } else {
            missingOut.merge(item, amountNeeded, Integer::sum);
        }
        return false;
    }

    private boolean satisfySlots(RecipeSpec recipe, int slotIdx, Map<String, Integer> stock,
                                 List<PlanStep> steps, List<String> chosenInputs,
                                 Set<String> visiting, int depth, Map<String, Integer> missingOut) {
        List<List<String>> slots = recipe.ingredientSlots();
        if (slotIdx >= slots.size()) {
            return true;
        }
        List<String> alternatives = slots.get(slotIdx);
        if (alternatives.isEmpty()) {
            chosenInputs.add("");
            return satisfySlots(recipe, slotIdx + 1, stock, steps, chosenInputs, visiting, depth, missingOut);
        }

        List<String> ordered = new ArrayList<>(alternatives);
        ordered.sort(Comparator
            .comparingInt((String alt) -> stock.getOrDefault(alt, 0) > 0 ? 0 : (hasRecipe(alt) ? 1 : 2))
            .thenComparing(Comparator.naturalOrder()));

        Map<String, Integer> bestFailureMissing = null;
        Map<String, Integer> bestFailureStock = null;

        for (String alt : ordered) {
            if (alt == null || alt.isBlank()) {
                continue;
            }
            Map<String, Integer> stockSnap = new HashMap<>(stock);
            List<PlanStep> stepsSnap = new ArrayList<>(steps);
            List<String> chosenSnap = new ArrayList<>(chosenInputs);
            Map<String, Integer> altMissing = new LinkedHashMap<>();

            boolean obtained;
            int have = stockSnap.getOrDefault(alt, 0);
            if (have > 0) {
                stockSnap.put(alt, have - 1);
                obtained = true;
            } else {
                obtained = produce(alt, 1, stockSnap, stepsSnap, visiting, depth, altMissing);
            }

            if (obtained) {
                chosenSnap.add(alt);
                if (satisfySlots(recipe, slotIdx + 1, stockSnap, stepsSnap, chosenSnap, visiting, depth, altMissing)) {
                    stock.clear();
                    stock.putAll(stockSnap);
                    steps.clear();
                    steps.addAll(stepsSnap);
                    chosenInputs.clear();
                    chosenInputs.addAll(chosenSnap);
                    return true;
                }
            } else {
                // Evaluate remaining slots on stockSnap to report complete shortfall for this recipe attempt
                accumulateRemainingShortfall(recipe, slotIdx + 1, stockSnap, new ArrayList<>(stepsSnap), visiting, depth, altMissing);
            }

            if (bestFailureMissing == null || totalCount(altMissing) < totalCount(bestFailureMissing)) {
                bestFailureMissing = altMissing;
                bestFailureStock = stockSnap;
            }
        }

        if (bestFailureStock != null) {
            stock.clear();
            stock.putAll(bestFailureStock);
        }
        if (bestFailureMissing != null && !bestFailureMissing.isEmpty()) {
            for (Map.Entry<String, Integer> entry : bestFailureMissing.entrySet()) {
                missingOut.merge(entry.getKey(), entry.getValue(), Integer::sum);
            }
        } else {
            missingOut.merge(ordered.get(0), 1, Integer::sum);
        }
        return false;
    }

    private void accumulateRemainingShortfall(RecipeSpec recipe, int startSlot, Map<String, Integer> stock,
                                              List<PlanStep> steps, Set<String> visiting, int depth,
                                              Map<String, Integer> missingOut) {
        List<List<String>> slots = recipe.ingredientSlots();
        for (int i = startSlot; i < slots.size(); i++) {
            List<String> alternatives = slots.get(i);
            if (alternatives.isEmpty()) {
                continue;
            }
            List<String> ordered = new ArrayList<>(alternatives);
            ordered.sort(Comparator
                .comparingInt((String alt) -> stock.getOrDefault(alt, 0) > 0 ? 0 : (hasRecipe(alt) ? 1 : 2))
                .thenComparing(Comparator.naturalOrder()));
            String chosen = ordered.get(0);
            int have = stock.getOrDefault(chosen, 0);
            if (have > 0) {
                stock.put(chosen, have - 1);
            } else {
                produce(chosen, 1, stock, steps, visiting, depth, missingOut);
            }
        }
    }

    private static List<PlanStep> mergeAdjacentSteps(List<PlanStep> raw) {
        if (raw.size() <= 1) {
            return List.copyOf(raw);
        }
        List<PlanStep> merged = new ArrayList<>(raw.size());
        for (PlanStep step : raw) {
            if (!merged.isEmpty()) {
                PlanStep prev = merged.get(merged.size() - 1);
                if (prev.recipeId().equals(step.recipeId())
                    && prev.station() == step.station()
                    && prev.chosenInputs().equals(step.chosenInputs())
                    && prev.expectedRemainders().equals(step.expectedRemainders())) {
                    merged.set(merged.size() - 1, new PlanStep(
                        prev.recipeId(),
                        prev.station(),
                        prev.outputItem(),
                        prev.outputCount(),
                        prev.crafts() + step.crafts(),
                        prev.chosenInputs(),
                        prev.expectedRemainders()
                    ));
                    continue;
                }
            }
            merged.add(step);
        }
        return List.copyOf(merged);
    }

    private static Map<String, Integer> sanitizeStock(Map<String, Integer> raw) {
        Map<String, Integer> copy = new HashMap<>();
        if (raw != null) {
            for (Map.Entry<String, Integer> e : raw.entrySet()) {
                if (e.getKey() != null && e.getValue() != null && e.getValue() > 0) {
                    copy.put(e.getKey(), e.getValue());
                }
            }
        }
        return copy;
    }

    private static int totalCount(Map<String, Integer> map) {
        int sum = 0;
        for (int v : map.values()) {
            sum += Math.max(0, v);
        }
        return sum;
    }
}
