package com.xxsx.easyautocrafting.crafting;

import com.xxsx.easyautocrafting.engine.PlanStep;
import com.xxsx.easyautocrafting.engine.RecipeSpec;
import com.xxsx.easyautocrafting.engine.StationType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import org.jspecify.annotations.Nullable;

/**
 * Builds the live multi-station RecipeSpec catalog from ServerLevel.recipeAccess() across:
 * - Vanilla Crafting (Shaped + Shapeless, automatically detecting tool/container remainders!)
 * - Stonecutter
 * - Smithing Table
 * - Furnace / Blast Furnace / Smoker
 * - Reflective Artisan Worktables (工匠作坊) adapter for modpacks containing artisanworktables
 */
public final class StationRecipeCatalog {
    private final List<RecipeSpec> specs;
    private final Map<String, StationRecipeAdapter.LiveRecipe> byRecipeId;

    private StationRecipeCatalog(List<RecipeSpec> specs, Map<String, StationRecipeAdapter.LiveRecipe> byRecipeId) {
        this.specs = List.copyOf(specs);
        this.byRecipeId = Map.copyOf(byRecipeId);
    }

    public List<RecipeSpec> specs() {
        return specs;
    }

    public StationRecipeAdapter.@Nullable LiveRecipe lookup(String recipeId) {
        return byRecipeId.get(recipeId);
    }

    public static StationRecipeCatalog build(ServerLevel level, Set<StationType> activeStations) {
        EnumSet<StationType> stations = activeStations == null || activeStations.isEmpty()
            ? EnumSet.of(StationType.CRAFTING)
            : EnumSet.copyOf(activeStations);

        List<RecipeSpec> specs = new ArrayList<>();
        Map<String, StationRecipeAdapter.LiveRecipe> map = new LinkedHashMap<>();

        List<StationRecipeAdapter> adapters = List.of(
            new VanillaCraftingAdapter(),
            new StonecuttingAdapter(),
            new SmithingAdapter(),
            new CookingAdapter<>(StationType.SMELTING, RecipeType.SMELTING),
            new CookingAdapter<>(StationType.BLASTING, RecipeType.BLASTING),
            new CookingAdapter<>(StationType.SMOKING, RecipeType.SMOKING),
            new ArtisanWorktableAdapter()
        );

        for (StationRecipeAdapter adapter : adapters) {
            if (!stations.contains(adapter.stationType())) {
                continue;
            }
            for (StationRecipeAdapter.LiveRecipe live : adapter.collectRecipes(level)) {
                if (live != null && live.spec() != null && !map.containsKey(live.spec().recipeId())) {
                    specs.add(live.spec());
                    map.put(live.spec().recipeId(), live);
                }
            }
        }
        return new StationRecipeCatalog(specs, map);
    }

    static List<String> ingredientAlternatives(Ingredient ingredient) {
        if (ingredient == null || ingredient.isEmpty()) {
            return List.of();
        }
        List<String> keys = new ArrayList<>();
        ingredient.items().forEach((Holder<Item> holder) -> {
            String key = BuiltInRegistries.ITEM.getKey(holder.value()).toString();
            if (!keys.contains(key)) {
                keys.add(key);
            }
        });
        return keys;
    }

    static List<String> inferGuaranteedRemainders(List<List<String>> slots, List<ItemStack> sampleInputs,
                                                  @Nullable CraftingRecipe craftingRecipe, int width, int height) {
        List<String> remainders = new ArrayList<>();
        if (craftingRecipe != null && !sampleInputs.isEmpty()) {
            try {
                CraftingInput probe = CraftingInput.of(Math.max(1, width), Math.max(1, height), sampleInputs);
                NonNullList<ItemStack> rems = craftingRecipe.getRemainingItems(probe);
                for (ItemStack rem : rems) {
                    if (!rem.isEmpty()) {
                        remainders.add(BuiltInRegistries.ITEM.getKey(rem.getItem()).toString());
                    }
                }
                return remainders;
            } catch (Throwable ignored) {
            }
        }
        for (List<String> alts : slots) {
            if (alts.size() == 1) {
                Item item = BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.Identifier.tryParse(alts.get(0))).orElse(null);
                if (item != null) {
                    ItemStack sample = new ItemStack(item);
                    ItemStackTemplate rem = sample.getCraftingRemainder();
                    if (rem != null) {
                        ItemStack remStack = rem.create();
                        if (!remStack.isEmpty()) {
                            remainders.add(BuiltInRegistries.ITEM.getKey(remStack.getItem()).toString());
                        }
                    }
                }
            }
        }
        return remainders;
    }

    private static final class VanillaCraftingAdapter implements StationRecipeAdapter {
        @Override
        public StationType stationType() {
            return StationType.CRAFTING;
        }

        @Override
        public List<LiveRecipe> collectRecipes(ServerLevel level) {
            List<LiveRecipe> out = new ArrayList<>();
            RecipeMap recipeMap = level.recipeAccess().recipeMap();
            for (RecipeHolder<CraftingRecipe> holder : recipeMap.byType(RecipeType.CRAFTING)) {
                String recipeId = holder.id().identifier().toString();
                CraftingRecipe recipe = holder.value();
                if (recipe instanceof ShapedRecipe shaped) {
                    collectShaped(recipeId, shaped, out);
                } else if (recipe instanceof ShapelessRecipe shapeless) {
                    collectShapeless(recipeId, shapeless, out);
                }
            }
            return out;
        }

        private void collectShaped(String recipeId, ShapedRecipe shaped, List<LiveRecipe> out) {
            int w = shaped.getWidth();
            int h = shaped.getHeight();
            List<Optional<Ingredient>> rawIngredients = shaped.getIngredients();
            List<List<String>> slots = new ArrayList<>();
            List<Integer> nonEmptyPositions = new ArrayList<>();
            List<ItemStack> probeGrid = new ArrayList<>(w * h);

            for (int i = 0; i < w * h; i++) {
                Optional<Ingredient> opt = i < rawIngredients.size() ? rawIngredients.get(i) : Optional.empty();
                if (opt.isPresent() && !opt.get().isEmpty()) {
                    List<String> alts = ingredientAlternatives(opt.get());
                    if (alts.isEmpty()) {
                        return;
                    }
                    slots.add(alts);
                    nonEmptyPositions.add(i);
                    Item firstItem = opt.get().items().findFirst().map(Holder::value).orElse(null);
                    probeGrid.add(firstItem != null ? new ItemStack(firstItem) : ItemStack.EMPTY);
                } else {
                    probeGrid.add(ItemStack.EMPTY);
                }
            }
            if (slots.isEmpty()) {
                return;
            }
            CraftingInput probe = CraftingInput.of(w, h, probeGrid);
            ItemStack preview = shaped.assemble(probe);
            if (preview.isEmpty()) {
                return;
            }
            String outKey = BuiltInRegistries.ITEM.getKey(preview.getItem()).toString();
            List<String> remainders = inferGuaranteedRemainders(slots, probeGrid, shaped, w, h);
            RecipeSpec spec = RecipeSpec.withRemainders(recipeId, StationType.CRAFTING, outKey,
                preview.getCount(), slots, remainders);

            out.add(new LiveRecipe(spec, (lvl, supplied, step) -> {
                if (supplied.size() != nonEmptyPositions.size()) {
                    return CraftOutcome.failed();
                }
                List<ItemStack> grid = new ArrayList<>(w * h);
                for (int i = 0; i < w * h; i++) {
                    grid.add(ItemStack.EMPTY);
                }
                for (int idx = 0; idx < nonEmptyPositions.size(); idx++) {
                    grid.set(nonEmptyPositions.get(idx), supplied.get(idx).copyWithCount(1));
                }
                CraftingInput input = CraftingInput.of(w, h, grid);
                if (!shaped.matches(input, lvl)) {
                    return CraftOutcome.failed();
                }
                ItemStack result = shaped.assemble(input);
                if (result.isEmpty()) {
                    return CraftOutcome.failed();
                }
                List<ItemStack> rems = new ArrayList<>();
                for (ItemStack r : shaped.getRemainingItems(input)) {
                    if (!r.isEmpty()) {
                        rems.add(r);
                    }
                }
                return new CraftOutcome(true, result, rems);
            }));
        }

        private void collectShapeless(String recipeId, ShapelessRecipe shapeless, List<LiveRecipe> out) {
            List<Ingredient> rawIngredients = shapeless.placementInfo().ingredients();
            if (rawIngredients.isEmpty() || rawIngredients.size() > 9) {
                return;
            }
            List<List<String>> slots = new ArrayList<>(rawIngredients.size());
            List<ItemStack> probeList = new ArrayList<>(rawIngredients.size());
            for (Ingredient ing : rawIngredients) {
                List<String> alts = ingredientAlternatives(ing);
                if (alts.isEmpty()) {
                    return;
                }
                slots.add(alts);
                Item firstItem = ing.items().findFirst().map(Holder::value).orElse(null);
                probeList.add(firstItem != null ? new ItemStack(firstItem) : ItemStack.EMPTY);
            }
            int size = Math.min(3, Math.max(1, (int) Math.ceil(Math.sqrt(probeList.size()))));
            List<ItemStack> padded = new ArrayList<>(size * size);
            padded.addAll(probeList);
            while (padded.size() < size * size) {
                padded.add(ItemStack.EMPTY);
            }
            CraftingInput probe = CraftingInput.of(size, size, padded);
            ItemStack preview = shapeless.assemble(probe);
            if (preview.isEmpty()) {
                return;
            }
            String outKey = BuiltInRegistries.ITEM.getKey(preview.getItem()).toString();
            List<String> remainders = inferGuaranteedRemainders(slots, padded, shapeless, size, size);
            RecipeSpec spec = RecipeSpec.withRemainders(recipeId, StationType.CRAFTING, outKey,
                preview.getCount(), slots, remainders);

            out.add(new LiveRecipe(spec, (lvl, supplied, step) -> {
                if (supplied.size() != rawIngredients.size()) {
                    return CraftOutcome.failed();
                }
                int dim = Math.min(3, Math.max(1, (int) Math.ceil(Math.sqrt(supplied.size()))));
                List<ItemStack> grid = new ArrayList<>(dim * dim);
                for (ItemStack s : supplied) {
                    grid.add(s.copyWithCount(1));
                }
                while (grid.size() < dim * dim) {
                    grid.add(ItemStack.EMPTY);
                }
                CraftingInput input = CraftingInput.of(dim, dim, grid);
                if (!shapeless.matches(input, lvl)) {
                    return CraftOutcome.failed();
                }
                ItemStack result = shapeless.assemble(input);
                if (result.isEmpty()) {
                    return CraftOutcome.failed();
                }
                List<ItemStack> rems = new ArrayList<>();
                for (ItemStack r : shapeless.getRemainingItems(input)) {
                    if (!r.isEmpty()) {
                        rems.add(r);
                    }
                }
                return new CraftOutcome(true, result, rems);
            }));
        }
    }

    private static final class StonecuttingAdapter implements StationRecipeAdapter {
        @Override
        public StationType stationType() {
            return StationType.STONECUTTING;
        }

        @Override
        public List<LiveRecipe> collectRecipes(ServerLevel level) {
            List<LiveRecipe> out = new ArrayList<>();
            for (RecipeHolder<StonecutterRecipe> holder : level.recipeAccess().recipeMap().byType(RecipeType.STONECUTTING)) {
                StonecutterRecipe recipe = holder.value();
                List<String> alts = ingredientAlternatives(recipe.input());
                if (alts.isEmpty()) {
                    continue;
                }
                Item first = recipe.input().items().findFirst().map(Holder::value).orElse(null);
                if (first == null) {
                    continue;
                }
                ItemStack preview = recipe.assemble(new SingleRecipeInput(new ItemStack(first)));
                if (preview.isEmpty()) {
                    continue;
                }
                String outKey = BuiltInRegistries.ITEM.getKey(preview.getItem()).toString();
                RecipeSpec spec = new RecipeSpec(holder.id().identifier().toString(), StationType.STONECUTTING,
                    outKey, preview.getCount(), List.of(alts), List.of());
                out.add(new LiveRecipe(spec, (lvl, supplied, step) -> {
                    if (supplied.size() != 1) {
                        return CraftOutcome.failed();
                    }
                    SingleRecipeInput in = new SingleRecipeInput(supplied.get(0).copyWithCount(1));
                    if (!recipe.matches(in, lvl)) {
                        return CraftOutcome.failed();
                    }
                    ItemStack result = recipe.assemble(in);
                    return result.isEmpty() ? CraftOutcome.failed() : new CraftOutcome(true, result, List.of());
                }));
            }
            return out;
        }
    }

    private static final class SmithingAdapter implements StationRecipeAdapter {
        @Override
        public StationType stationType() {
            return StationType.SMITHING;
        }

        @Override
        public List<LiveRecipe> collectRecipes(ServerLevel level) {
            List<LiveRecipe> out = new ArrayList<>();
            for (RecipeHolder<SmithingRecipe> holder : level.recipeAccess().recipeMap().byType(RecipeType.SMITHING)) {
                if (!(holder.value() instanceof SmithingTransformRecipe recipe)) {
                    continue;
                }
                List<List<String>> slots = new ArrayList<>();
                boolean hasTemplate = recipe.templateIngredient().isPresent() && !recipe.templateIngredient().get().isEmpty();
                boolean hasAddition = recipe.additionIngredient().isPresent() && !recipe.additionIngredient().get().isEmpty();

                ItemStack probeTemplate = ItemStack.EMPTY;
                if (hasTemplate) {
                    List<String> tAlts = ingredientAlternatives(recipe.templateIngredient().get());
                    if (tAlts.isEmpty()) {
                        continue;
                    }
                    slots.add(tAlts);
                    Item tItem = recipe.templateIngredient().get().items().findFirst().map(Holder::value).orElse(null);
                    if (tItem != null) {
                        probeTemplate = new ItemStack(tItem);
                    }
                }
                List<String> bAlts = ingredientAlternatives(recipe.baseIngredient());
                if (bAlts.isEmpty()) {
                    continue;
                }
                slots.add(bAlts);
                Item bItem = recipe.baseIngredient().items().findFirst().map(Holder::value).orElse(null);
                ItemStack probeBase = bItem != null ? new ItemStack(bItem) : ItemStack.EMPTY;

                ItemStack probeAdd = ItemStack.EMPTY;
                if (hasAddition) {
                    List<String> aAlts = ingredientAlternatives(recipe.additionIngredient().get());
                    if (aAlts.isEmpty()) {
                        continue;
                    }
                    slots.add(aAlts);
                    Item aItem = recipe.additionIngredient().get().items().findFirst().map(Holder::value).orElse(null);
                    if (aItem != null) {
                        probeAdd = new ItemStack(aItem);
                    }
                }

                ItemStack preview = recipe.assemble(new SmithingRecipeInput(probeTemplate, probeBase, probeAdd));
                if (preview.isEmpty()) {
                    continue;
                }
                String outKey = BuiltInRegistries.ITEM.getKey(preview.getItem()).toString();
                RecipeSpec spec = new RecipeSpec(holder.id().identifier().toString(), StationType.SMITHING,
                    outKey, preview.getCount(), slots, List.of());

                final boolean fHasT = hasTemplate;
                final boolean fHasA = hasAddition;
                out.add(new LiveRecipe(spec, (lvl, supplied, step) -> {
                    int idx = 0;
                    ItemStack t = fHasT && idx < supplied.size() ? supplied.get(idx++).copyWithCount(1) : ItemStack.EMPTY;
                    ItemStack b = idx < supplied.size() ? supplied.get(idx++).copyWithCount(1) : ItemStack.EMPTY;
                    ItemStack a = fHasA && idx < supplied.size() ? supplied.get(idx).copyWithCount(1) : ItemStack.EMPTY;
                    SmithingRecipeInput in = new SmithingRecipeInput(t, b, a);
                    if (!recipe.matches(in, lvl)) {
                        return CraftOutcome.failed();
                    }
                    ItemStack result = recipe.assemble(in);
                    return result.isEmpty() ? CraftOutcome.failed() : new CraftOutcome(true, result, List.of());
                }));
            }
            return out;
        }
    }

    private static final class CookingAdapter<T extends AbstractCookingRecipe> implements StationRecipeAdapter {
        private final StationType station;
        private final RecipeType<T> recipeType;

        private CookingAdapter(StationType station, RecipeType<T> recipeType) {
            this.station = station;
            this.recipeType = recipeType;
        }

        @Override
        public StationType stationType() {
            return station;
        }

        @Override
        public List<LiveRecipe> collectRecipes(ServerLevel level) {
            List<LiveRecipe> out = new ArrayList<>();
            for (RecipeHolder<T> holder : level.recipeAccess().recipeMap().byType(recipeType)) {
                T recipe = holder.value();
                List<String> alts = ingredientAlternatives(recipe.input());
                if (alts.isEmpty()) {
                    continue;
                }
                Item first = recipe.input().items().findFirst().map(Holder::value).orElse(null);
                if (first == null) {
                    continue;
                }
                ItemStack preview = recipe.assemble(new SingleRecipeInput(new ItemStack(first)));
                if (preview.isEmpty()) {
                    continue;
                }
                String outKey = BuiltInRegistries.ITEM.getKey(preview.getItem()).toString();
                RecipeSpec spec = new RecipeSpec(holder.id().identifier().toString(), station,
                    outKey, preview.getCount(), List.of(alts), List.of());
                out.add(new LiveRecipe(spec, (lvl, supplied, step) -> {
                    if (supplied.size() != 1) {
                        return CraftOutcome.failed();
                    }
                    SingleRecipeInput in = new SingleRecipeInput(supplied.get(0).copyWithCount(1));
                    if (!recipe.matches(in, lvl)) {
                        return CraftOutcome.failed();
                    }
                    ItemStack result = recipe.assemble(in);
                    return result.isEmpty() ? CraftOutcome.failed() : new CraftOutcome(true, result, List.of());
                }));
            }
            return out;
        }
    }

    /**
     * Reflective adapter for Artisan Worktables (工匠作坊 / artisanworktables) recipes registered
     * in Minecraft's RecipeManager. Safely no-ops when the mod is not installed.
     */
    private static final class ArtisanWorktableAdapter implements StationRecipeAdapter {
        @Override
        public StationType stationType() {
            return StationType.ARTISAN_WORKTABLE;
        }

        @Override
        public List<LiveRecipe> collectRecipes(ServerLevel level) {
            List<LiveRecipe> out = new ArrayList<>();
            for (RecipeHolder<?> holder : level.recipeAccess().recipeMap().values()) {
                String idStr = holder.id().identifier().toString();
                Recipe<?> recipe = holder.value();
                String cls = recipe.getClass().getName().toLowerCase(java.util.Locale.ROOT);
                if (!idStr.startsWith("artisanworktables:") && !cls.contains("artisanworktable")) {
                    continue;
                }
                try {
                    List<Ingredient> ingredients = recipe.placementInfo().ingredients();
                    if (ingredients.isEmpty()) {
                        continue;
                    }
                    List<List<String>> slots = new ArrayList<>();
                    for (Ingredient ing : ingredients) {
                        if (!ing.isEmpty()) {
                            List<String> alts = ingredientAlternatives(ing);
                            if (!alts.isEmpty()) {
                                slots.add(alts);
                            }
                        }
                    }
                    if (slots.isEmpty()) {
                        continue;
                    }
                    ItemStack preview = extractResultReflectively(recipe);
                    if (preview.isEmpty()) {
                        continue;
                    }
                    String outKey = BuiltInRegistries.ITEM.getKey(preview.getItem()).toString();
                    List<String> remainders = inferGuaranteedRemainders(slots, List.of(), null, 0, 0);
                    RecipeSpec spec = RecipeSpec.withRemainders(idStr, StationType.ARTISAN_WORKTABLE,
                        outKey, preview.getCount(), slots, remainders);

                    final ItemStack outputProto = preview.copy();
                    out.add(new LiveRecipe(spec, (lvl, supplied, step) -> {
                        List<ItemStack> rems = new ArrayList<>();
                        for (ItemStack s : supplied) {
                            ItemStackTemplate rem = s.getCraftingRemainder();
                            if (rem != null) {
                                ItemStack remStack = rem.create();
                                if (!remStack.isEmpty()) {
                                    rems.add(remStack);
                                }
                            }
                        }
                        return new CraftOutcome(true, outputProto.copy(), rems);
                    }));
                } catch (Throwable ignored) {
                }
            }
            return out;
        }

        private static ItemStack extractResultReflectively(Recipe<?> recipe) {
            for (String methodName : List.of("getResultItem", "getOutput", "getBaseOutput", "result")) {
                try {
                    Method m = recipe.getClass().getMethod(methodName);
                    Object obj = m.invoke(recipe);
                    if (obj instanceof ItemStack stack && !stack.isEmpty()) {
                        return stack;
                    }
                    if (obj instanceof ItemStackTemplate tpl) {
                        ItemStack created = tpl.create();
                        if (!created.isEmpty()) {
                            return created;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            return ItemStack.EMPTY;
        }
    }
}
