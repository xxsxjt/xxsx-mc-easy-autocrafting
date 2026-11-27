package com.xxsx.easyautocrafting.crafting;

import com.xxsx.easyautocrafting.engine.CraftingPlanner;
import com.xxsx.easyautocrafting.engine.PlanResult;
import com.xxsx.easyautocrafting.engine.PlanStep;
import com.xxsx.easyautocrafting.storage.ContainerNetwork;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Executes recursive multi-station crafting plans safely and transactionally:
 * 1. Snapshots combined stock across connected ContainerNetwork + Player Inventory (main 36 slots).
 * 2. Plans the full recursive dependency tree via pure-Java CraftingPlanner.
 * 3. Executes each PlanStep in dependency order using real MC recipes & CraftingRecipe.getRemainingItems,
 *    preserving hammers/wire-cutters/buckets and reusing surplus intermediates.
 * 4. Rolls back all extracted inputs if any runtime mismatch occurs.
 */
public final class AutocraftingService {
    private AutocraftingService() {
    }

    public static Map<String, Integer> buildCombinedStock(ContainerNetwork network, Inventory playerInv) {
        Map<String, Integer> stock = new LinkedHashMap<>(network.snapshotItemCounts());
        for (int i = 0; i < 36; i++) {
            ItemStack stack = playerInv.getItem(i);
            if (!stack.isEmpty()) {
                String key = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                stock.merge(key, stack.getCount(), (a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
            }
        }
        return stock;
    }

    public static boolean craft(ServerPlayer player, ServerLevel level, ContainerNetwork network,
                                StationRecipeCatalog catalog, String targetItemId, int requestedCount,
                                boolean batchMode) {
        Map<String, Integer> combinedStock = buildCombinedStock(network, player.getInventory());
        CraftingPlanner planner = new CraftingPlanner(catalog.specs(), network.detectedStations());

        PlanResult plan = batchMode
            ? planner.planBatch(targetItemId, requestedCount, combinedStock)
            : planner.plan(targetItemId, requestedCount, combinedStock, false);

        if (!plan.success()) {
            sendMissingMessage(player, plan);
            return false;
        }

        List<ItemStack> intermediatePool = new ArrayList<>();
        List<ItemStack> extractedFromStorage = new ArrayList<>();
        List<ItemStack> extractedFromPlayer = new ArrayList<>();
        List<ItemStack> finalOutputs = new ArrayList<>();

        try {
            for (PlanStep step : plan.steps()) {
                StationRecipeAdapter.LiveRecipe live = catalog.lookup(step.recipeId());
                if (live == null) {
                    throw new IllegalStateException("Recipe unavailable: " + step.recipeId());
                }

                for (int c = 0; c < step.crafts(); c++) {
                    List<ItemStack> supplied = new ArrayList<>(step.chosenInputs().size());
                    for (String inputKey : step.chosenInputs()) {
                        if (inputKey == null || inputKey.isEmpty()) {
                            continue;
                        }
                        ItemStack one = pullOne(inputKey, intermediatePool, network, player.getInventory(),
                            extractedFromStorage, extractedFromPlayer);
                        if (one.isEmpty()) {
                            throw new IllegalStateException("Missing runtime input: " + inputKey);
                        }
                        supplied.add(one);
                    }

                    StationRecipeAdapter.CraftOutcome outcome = live.executor().execute(level, supplied, step);
                    if (!outcome.success() || outcome.output().isEmpty()) {
                        // Return supplied stacks back to intermediate pool so rollback handles them
                        intermediatePool.addAll(supplied);
                        throw new IllegalStateException("Recipe execution failed: " + step.recipeId());
                    }

                    for (ItemStack rem : outcome.remainders()) {
                        if (!rem.isEmpty()) {
                            addToPool(intermediatePool, rem);
                        }
                    }
                    addToPool(intermediatePool, outcome.output());
                }
            }

            // Deliver requested target items from intermediatePool directly to player
            int remainingToDeliver = plan.craftableCount();
            for (int i = 0; i < intermediatePool.size() && remainingToDeliver > 0; i++) {
                ItemStack s = intermediatePool.get(i);
                if (s.isEmpty()) {
                    continue;
                }
                String key = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
                if (!key.equals(targetItemId)) {
                    continue;
                }
                int take = Math.min(remainingToDeliver, s.getCount());
                finalOutputs.add(s.copyWithCount(take));
                s.shrink(take);
                remainingToDeliver -= take;
            }

            for (ItemStack delivered : finalOutputs) {
                giveToPlayerOrStorage(player, network, delivered);
            }

            // Return all reusable tools, remainders, and surplus intermediates back to storage (or player)
            for (ItemStack leftover : intermediatePool) {
                if (!leftover.isEmpty()) {
                    ItemStack rem = network.insertItem(leftover, false);
                    if (!rem.isEmpty()) {
                        giveToPlayerOrDrop(player, rem);
                    }
                }
            }

            Item targetItem = BuiltInRegistries.ITEM.getOptional(Identifier.tryParse(targetItemId)).orElse(null);
            Component targetName = targetItem != null
                ? new ItemStack(targetItem).getHoverName()
                : Component.literal(targetItemId);
            player.sendOverlayMessage(Component.translatable("message.xxsx_easy_autocrafting.crafted_ok",
                plan.craftableCount(), targetName, plan.steps().size()).withStyle(ChatFormatting.GREEN));
            return true;
        } catch (Exception ex) {
            // Full transactional rollback: restore everything we pulled!
            for (ItemStack s : extractedFromStorage) {
                ItemStack rem = network.insertItem(s, false);
                if (!rem.isEmpty()) {
                    giveToPlayerOrDrop(player, rem);
                }
            }
            for (ItemStack s : extractedFromPlayer) {
                giveToPlayerOrDrop(player, s);
            }
            player.sendOverlayMessage(Component.translatable("message.xxsx_easy_autocrafting.craft_failed")
                .withStyle(ChatFormatting.RED));
            return false;
        }
    }

    private static ItemStack pullOne(String itemKey, List<ItemStack> pool, ContainerNetwork network,
                                     Inventory playerInv, List<ItemStack> storageLog, List<ItemStack> playerLog) {
        Identifier id = Identifier.tryParse(itemKey);
        if (id == null) {
            return ItemStack.EMPTY;
        }
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item == null) {
            return ItemStack.EMPTY;
        }

        // 1. Intermediate pool (newly crafted sub-components & returned reusable tools)
        for (int i = 0; i < pool.size(); i++) {
            ItemStack s = pool.get(i);
            if (!s.isEmpty() && s.getItem() == item) {
                ItemStack taken = s.split(1);
                if (s.isEmpty()) {
                    pool.remove(i);
                }
                return taken;
            }
        }

        // 2. Connected storage network
        ItemStack fromStorage = network.extractItem(item, 1, false);
        if (!fromStorage.isEmpty()) {
            storageLog.add(fromStorage.copy());
            return fromStorage;
        }

        // 3. Player inventory (main 36 slots, never armor/offhand)
        for (int i = 0; i < 36; i++) {
            ItemStack s = playerInv.getItem(i);
            if (!s.isEmpty() && s.getItem() == item) {
                ItemStack taken = s.split(1);
                if (s.isEmpty()) {
                    playerInv.setItem(i, ItemStack.EMPTY);
                }
                playerLog.add(taken.copy());
                return taken;
            }
        }
        return ItemStack.EMPTY;
    }

    private static void addToPool(List<ItemStack> pool, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        for (ItemStack existing : pool) {
            if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, stack)) {
                existing.grow(stack.getCount());
                return;
            }
        }
        pool.add(stack.copy());
    }

    private static void giveToPlayerOrStorage(ServerPlayer player, ContainerNetwork network, ItemStack stack) {
        ItemStack copy = stack.copy();
        if (!player.getInventory().add(copy)) {
            ItemStack rem = network.insertItem(copy, false);
            if (!rem.isEmpty()) {
                player.drop(rem, false);
            }
        }
    }

    private static void giveToPlayerOrDrop(ServerPlayer player, ItemStack stack) {
        ItemStack copy = stack.copy();
        if (!player.getInventory().add(copy)) {
            player.drop(copy, false);
        }
    }

    private static void sendMissingMessage(ServerPlayer player, PlanResult plan) {
        if (plan.missingMaterials().isEmpty()) {
            player.sendOverlayMessage(Component.translatable("message.xxsx_easy_autocrafting.no_recipe")
                .withStyle(ChatFormatting.YELLOW));
            return;
        }
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (Map.Entry<String, Integer> e : plan.missingMaterials().entrySet()) {
            if (shown >= 3) {
                sb.append(" ...");
                break;
            }
            if (shown > 0) {
                sb.append(", ");
            }
            Identifier id = Identifier.tryParse(e.getKey());
            Item item = id != null ? BuiltInRegistries.ITEM.getOptional(id).orElse(null) : null;
            String name = item != null ? new ItemStack(item).getHoverName().getString() : e.getKey();
            sb.append(name).append(" x").append(e.getValue());
            shown++;
        }
        player.sendOverlayMessage(Component.translatable("message.xxsx_easy_autocrafting.missing_materials",
            sb.toString()).withStyle(ChatFormatting.RED));
    }
}
