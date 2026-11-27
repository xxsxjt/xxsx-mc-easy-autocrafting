package com.xxsx.easyautocrafting.storage;

import com.xxsx.easyautocrafting.block.AutocraftingTerminalBlock;
import com.xxsx.easyautocrafting.block.ContainerConnectorBlock;
import com.xxsx.easyautocrafting.block.NetworkCableBlock;
import com.xxsx.easyautocrafting.engine.StationType;
import com.xxsx.easyautocrafting.engine.TerminalHostCatalog;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Discovers all connected storage inventories and crafting stations around a terminal or bound host
 * via BFS (up to 256 nodes), unifying:
 * - NeoForge Capabilities.Item.BLOCK (Temple of Nihility Void Vault, AE2 Interface, RS External,
 *   Sophisticated/Functional Storage, Tom's Connector, vanilla chests/barrels/shulkers/hoppers)
 * - Vanilla Container fallback & double-chest deduplication
 * - Reflective storage-network provider fallback (AE2/RS/Tom's)
 * - Adjacent/networked crafting station auto-detection (Crafting Table, Stonecutter, Smithing Table,
 *   Furnace, Blast Furnace, Smoker, Artisan Worktables)
 */
public final class ContainerNetwork implements StorageBridge {
    public static final int MAX_NODES = 256;

    private final ServerLevel level;
    private final List<ResourceHandler<ItemResource>> handlers;
    private final List<Container> vanillaContainers;
    private final List<StorageBridge> reflectiveBridges;
    private final EnumSet<StationType> detectedStations;
    private final int connectedStorageCount;

    private ContainerNetwork(ServerLevel level,
                             List<ResourceHandler<ItemResource>> handlers,
                             List<Container> vanillaContainers,
                             List<StorageBridge> reflectiveBridges,
                             EnumSet<StationType> detectedStations,
                             int connectedStorageCount) {
        this.level = level;
        this.handlers = handlers;
        this.vanillaContainers = vanillaContainers;
        this.reflectiveBridges = reflectiveBridges;
        this.detectedStations = detectedStations;
        this.connectedStorageCount = connectedStorageCount;
    }

    public static boolean isStorageHostOrContainer(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        if (TerminalHostCatalog.isKnownStorageHost(blockId)) {
            return true;
        }
        if (level.getCapability(Capabilities.Item.BLOCK, pos, null) != null) {
            return true;
        }
        for (Direction dir : Direction.values()) {
            if (level.getCapability(Capabilities.Item.BLOCK, pos, dir) != null) {
                return true;
            }
        }
        return level.getBlockEntity(pos) instanceof Container;
    }

    public static ContainerNetwork scan(ServerLevel level, BlockPos origin) {
        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        Set<BlockPos> handledStoragePos = new HashSet<>();
        List<ResourceHandler<ItemResource>> handlers = new ArrayList<>();
        List<Container> vanillaContainers = new ArrayList<>();
        List<StorageBridge> reflectiveBridges = new ArrayList<>();
        EnumSet<StationType> stations = EnumSet.of(StationType.CRAFTING);
        int storageCount = 0;

        BlockPos start = origin.immutable();
        queue.add(start);
        visited.add(start);

        while (!queue.isEmpty() && visited.size() < MAX_NODES) {
            BlockPos pos = queue.poll();
            if (!level.isLoaded(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            Block block = state.getBlock();
            String blockId = BuiltInRegistries.BLOCK.getKey(block).toString();

            // Detect crafting stations (vanilla + Artisan Worktables)
            TerminalHostCatalog.detectCraftingStation(blockId).ifPresent(stations::add);

            boolean isNetworkPipe = block instanceof NetworkCableBlock
                || block instanceof ContainerConnectorBlock
                || block instanceof AutocraftingTerminalBlock;

            boolean isOrigin = pos.equals(start);
            boolean isKnownHost = TerminalHostCatalog.isKnownStorageHost(blockId);

            // Check storage capability (deduplicating double chests)
            BlockPos canonicalPos = canonicalChestPos(pos, state);
            boolean hasStorage = false;
            if (!handledStoragePos.contains(canonicalPos) && !(block instanceof AutocraftingTerminalBlock)) {
                ResourceHandler<ItemResource> cap = findItemHandler(level, pos);
                if (cap != null) {
                    handledStoragePos.add(canonicalPos);
                    handlers.add(cap);
                    storageCount++;
                    hasStorage = true;
                } else {
                    BlockEntity be = level.getBlockEntity(pos);
                    Optional<StorageBridge> reflective = ReflectiveTerminalStorageProvider.tryCreate(be);
                    if (reflective.isPresent()) {
                        handledStoragePos.add(canonicalPos);
                        reflectiveBridges.add(reflective.get());
                        storageCount++;
                        hasStorage = true;
                    } else if (be instanceof Container container) {
                        handledStoragePos.add(canonicalPos);
                        vanillaContainers.add(container);
                        storageCount++;
                        hasStorage = true;
                    }
                }
            }

            // Expand BFS from origin, network cables/connectors/terminals, and connected storage hosts
            if (isOrigin || isNetworkPipe || hasStorage || isKnownHost) {
                for (Direction dir : Direction.values()) {
                    BlockPos next = pos.relative(dir);
                    if (visited.size() >= MAX_NODES || visited.contains(next) || !level.isLoaded(next)) {
                        continue;
                    }
                    BlockState nextState = level.getBlockState(next);
                    Block nextBlock = nextState.getBlock();
                    String nextId = BuiltInRegistries.BLOCK.getKey(nextBlock).toString();
                    boolean nextInteresting = nextBlock instanceof NetworkCableBlock
                        || nextBlock instanceof ContainerConnectorBlock
                        || nextBlock instanceof AutocraftingTerminalBlock
                        || TerminalHostCatalog.isKnownStorageHost(nextId)
                        || TerminalHostCatalog.detectCraftingStation(nextId).isPresent()
                        || findItemHandler(level, next) != null
                        || level.getBlockEntity(next) instanceof Container;
                    if (nextInteresting) {
                        visited.add(next);
                        queue.add(next);
                    }
                }
            }
        }

        return new ContainerNetwork(level, handlers, vanillaContainers, reflectiveBridges, stations, storageCount);
    }

    private static @org.jspecify.annotations.Nullable ResourceHandler<ItemResource> findItemHandler(ServerLevel level, BlockPos pos) {
        ResourceHandler<ItemResource> direct = level.getCapability(Capabilities.Item.BLOCK, pos, null);
        if (direct != null) {
            return direct;
        }
        for (Direction dir : Direction.values()) {
            ResourceHandler<ItemResource> sided = level.getCapability(Capabilities.Item.BLOCK, pos, dir);
            if (sided != null) {
                return sided;
            }
        }
        return null;
    }

    private static BlockPos canonicalChestPos(BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)) {
            ChestType type = state.getValue(ChestBlock.TYPE);
            if (type == ChestType.RIGHT) {
                Direction connected = ChestBlock.getConnectedDirection(state);
                return pos.relative(connected).immutable();
            }
        }
        return pos.immutable();
    }

    public EnumSet<StationType> detectedStations() {
        return EnumSet.copyOf(detectedStations);
    }

    public int connectedStorageCount() {
        return connectedStorageCount;
    }

    @Override
    public Map<String, Integer> snapshotItemCounts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (ResourceHandler<ItemResource> handler : handlers) {
            int size = handler.size();
            for (int i = 0; i < size; i++) {
                ItemResource res = handler.getResource(i);
                long amount = handler.getAmountAsLong(i);
                if (!res.isEmpty() && amount > 0) {
                    String key = BuiltInRegistries.ITEM.getKey(res.getItem()).toString();
                    int capped = (int) Math.min(Integer.MAX_VALUE, amount);
                    counts.merge(key, capped, (a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
                }
            }
        }
        for (Container container : vanillaContainers) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack stack = container.getItem(i);
                if (!stack.isEmpty()) {
                    String key = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                    counts.merge(key, stack.getCount(), (a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
                }
            }
        }
        for (StorageBridge bridge : reflectiveBridges) {
            for (Map.Entry<String, Integer> e : bridge.snapshotItemCounts().entrySet()) {
                counts.merge(e.getKey(), e.getValue(), (a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
            }
        }
        return counts;
    }

    @Override
    public Map<String, ItemStack> snapshotSampleStacks() {
        Map<String, ItemStack> samples = new LinkedHashMap<>();
        for (ResourceHandler<ItemResource> handler : handlers) {
            int size = handler.size();
            for (int i = 0; i < size; i++) {
                ItemResource res = handler.getResource(i);
                long amount = handler.getAmountAsLong(i);
                if (!res.isEmpty() && amount > 0) {
                    String key = BuiltInRegistries.ITEM.getKey(res.getItem()).toString();
                    samples.putIfAbsent(key, res.toStack(1));
                }
            }
        }
        for (Container container : vanillaContainers) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack stack = container.getItem(i);
                if (!stack.isEmpty()) {
                    String key = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                    samples.putIfAbsent(key, stack.copyWithCount(1));
                }
            }
        }
        for (StorageBridge bridge : reflectiveBridges) {
            for (Map.Entry<String, ItemStack> e : bridge.snapshotSampleStacks().entrySet()) {
                samples.putIfAbsent(e.getKey(), e.getValue());
            }
        }
        return samples;
    }

    @Override
    public ItemStack extractItem(Item item, int maxCount, boolean simulate) {
        if (maxCount <= 0) {
            return ItemStack.EMPTY;
        }
        int remaining = maxCount;
        ItemStack accumulated = ItemStack.EMPTY;

        for (ResourceHandler<ItemResource> handler : handlers) {
            if (remaining <= 0) {
                break;
            }
            int size = handler.size();
            for (int i = 0; i < size && remaining > 0; i++) {
                ItemResource res = handler.getResource(i);
                if (res.isEmpty() || res.getItem() != item) {
                    continue;
                }
                if (!accumulated.isEmpty() && !ItemStack.isSameItemSameComponents(accumulated, res.toStack(1))) {
                    continue;
                }
                try (Transaction tx = Transaction.openRoot()) {
                    int extracted = handler.extract(i, res, remaining, tx);
                    if (extracted > 0) {
                        if (!simulate) {
                            tx.commit();
                        }
                        if (accumulated.isEmpty()) {
                            accumulated = res.toStack(extracted);
                        } else {
                            accumulated.grow(extracted);
                        }
                        remaining -= extracted;
                    }
                }
            }
        }

        for (Container container : vanillaContainers) {
            if (remaining <= 0) {
                break;
            }
            for (int i = 0; i < container.getContainerSize() && remaining > 0; i++) {
                ItemStack stack = container.getItem(i);
                if (stack.isEmpty() || stack.getItem() != item) {
                    continue;
                }
                if (!accumulated.isEmpty() && !ItemStack.isSameItemSameComponents(accumulated, stack)) {
                    continue;
                }
                int take = Math.min(remaining, stack.getCount());
                if (accumulated.isEmpty()) {
                    accumulated = stack.copyWithCount(take);
                } else {
                    accumulated.grow(take);
                }
                if (!simulate) {
                    stack.shrink(take);
                    if (stack.isEmpty()) {
                        container.setItem(i, ItemStack.EMPTY);
                    }
                    container.setChanged();
                }
                remaining -= take;
            }
        }

        for (StorageBridge bridge : reflectiveBridges) {
            if (remaining <= 0) {
                break;
            }
            ItemStack got = bridge.extractItem(item, remaining, simulate);
            if (!got.isEmpty()) {
                if (accumulated.isEmpty()) {
                    accumulated = got.copy();
                } else if (ItemStack.isSameItemSameComponents(accumulated, got)) {
                    accumulated.grow(got.getCount());
                }
                remaining -= got.getCount();
            }
        }

        return accumulated;
    }

    @Override
    public ItemStack insertItem(ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack remaining = stack.copy();
        ItemResource resource = ItemResource.of(remaining);

        for (ResourceHandler<ItemResource> handler : handlers) {
            if (remaining.isEmpty()) {
                break;
            }
            try (Transaction tx = Transaction.openRoot()) {
                int inserted = handler.insert(resource, remaining.getCount(), tx);
                if (inserted > 0) {
                    if (!simulate) {
                        tx.commit();
                    }
                    remaining.shrink(inserted);
                }
            }
        }

        for (Container container : vanillaContainers) {
            if (remaining.isEmpty()) {
                break;
            }
            // Merge into existing stacks first
            for (int i = 0; i < container.getContainerSize() && !remaining.isEmpty(); i++) {
                ItemStack slot = container.getItem(i);
                if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, remaining)) {
                    int space = Math.min(container.getMaxStackSize(), slot.getMaxStackSize()) - slot.getCount();
                    int add = Math.min(space, remaining.getCount());
                    if (add > 0) {
                        if (!simulate) {
                            slot.grow(add);
                            container.setChanged();
                        }
                        remaining.shrink(add);
                    }
                }
            }
            // Fill empty slots
            for (int i = 0; i < container.getContainerSize() && !remaining.isEmpty(); i++) {
                if (container.getItem(i).isEmpty() && container.canPlaceItem(i, remaining)) {
                    int add = Math.min(container.getMaxStackSize(), Math.min(remaining.getMaxStackSize(), remaining.getCount()));
                    if (add > 0) {
                        if (!simulate) {
                            container.setItem(i, remaining.copyWithCount(add));
                            container.setChanged();
                        }
                        remaining.shrink(add);
                    }
                }
            }
        }

        for (StorageBridge bridge : reflectiveBridges) {
            if (remaining.isEmpty()) {
                break;
            }
            remaining = bridge.insertItem(remaining, simulate);
        }

        return remaining;
    }

    public ServerLevel level() {
        return level;
    }
}
