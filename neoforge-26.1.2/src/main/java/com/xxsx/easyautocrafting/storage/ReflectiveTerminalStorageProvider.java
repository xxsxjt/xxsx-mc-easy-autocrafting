package com.xxsx.easyautocrafting.storage;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/**
 * Zero-hard-dependency reflective bridge for storage terminal block entities (AE2, Refined Storage,
 * Tom's Simple Storage) that may not expose all network items through Capabilities.Item.BLOCK directly.
 */
public final class ReflectiveTerminalStorageProvider {
    private ReflectiveTerminalStorageProvider() {
    }

    public static Optional<StorageBridge> tryCreate(@Nullable BlockEntity be) {
        if (be == null) {
            return Optional.empty();
        }
        String className = be.getClass().getName();
        if (className.startsWith("com.refinedmods.refinedstorage.")) {
            return Optional.of(new ReflectiveBridge(be, Kind.REFINED_STORAGE));
        }
        if (className.startsWith("appeng.")) {
            return Optional.of(new ReflectiveBridge(be, Kind.AE2));
        }
        if (className.startsWith("com.tom.storagemod.")) {
            return Optional.of(new ReflectiveBridge(be, Kind.TOMS));
        }
        return Optional.empty();
    }

    private enum Kind {
        REFINED_STORAGE,
        AE2,
        TOMS
    }

    private static final class ReflectiveBridge implements StorageBridge {
        private final BlockEntity host;
        private final Kind kind;

        private ReflectiveBridge(BlockEntity host, Kind kind) {
            this.host = host;
            this.kind = kind;
        }

        @Override
        public Map<String, Integer> snapshotItemCounts() {
            Map<String, Integer> counts = new LinkedHashMap<>();
            if (kind == Kind.REFINED_STORAGE) {
                scanRefinedStorage(counts, null);
            } else if (kind == Kind.AE2) {
                scanAe2(counts, null);
            } else if (kind == Kind.TOMS) {
                scanToms(counts, null);
            }
            return counts;
        }

        @Override
        public Map<String, ItemStack> snapshotSampleStacks() {
            Map<String, Integer> counts = new LinkedHashMap<>();
            Map<String, ItemStack> samples = new LinkedHashMap<>();
            if (kind == Kind.REFINED_STORAGE) {
                scanRefinedStorage(counts, samples);
            } else if (kind == Kind.AE2) {
                scanAe2(counts, samples);
            } else if (kind == Kind.TOMS) {
                scanToms(counts, samples);
            }
            return samples;
        }

        @Override
        public ItemStack extractItem(Item item, int maxCount, boolean simulate) {
            // NeoForge Capabilities.Item.BLOCK handles extraction natively for RS Interface/External,
            // AE2 Interface/Storage, Temple Void Vault, and Tom's Inventory Connector.
            // Reflective fallback extraction is invoked only when capability is absent.
            try {
                if (kind == Kind.REFINED_STORAGE) {
                    Object network = invokeNoArg(host, "getNetwork");
                    if (network == null) {
                        Object node = invokeNoArg(host, "getNode");
                        network = invokeNoArg(node, "getNetwork");
                    }
                    if (network != null) {
                        for (Method m : network.getClass().getMethods()) {
                            if (m.getName().equals("extractItem") && m.getParameterCount() == 3
                                && m.getParameterTypes()[0] == ItemStack.class
                                && m.getParameterTypes()[1] == int.class) {
                                Object action = resolveActionEnum(m.getParameterTypes()[2], simulate);
                                if (action != null) {
                                    Object out = m.invoke(network, new ItemStack(item, maxCount), maxCount, action);
                                    if (out instanceof ItemStack stack && !stack.isEmpty()) {
                                        return stack;
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(ItemStack stack, boolean simulate) {
            if (stack.isEmpty()) {
                return ItemStack.EMPTY;
            }
            try {
                if (kind == Kind.REFINED_STORAGE) {
                    Object network = invokeNoArg(host, "getNetwork");
                    if (network == null) {
                        Object node = invokeNoArg(host, "getNode");
                        network = invokeNoArg(node, "getNetwork");
                    }
                    if (network != null) {
                        for (Method m : network.getClass().getMethods()) {
                            if (m.getName().equals("insertItem") && m.getParameterCount() == 3
                                && m.getParameterTypes()[0] == ItemStack.class
                                && m.getParameterTypes()[1] == int.class) {
                                Object action = resolveActionEnum(m.getParameterTypes()[2], simulate);
                                if (action != null) {
                                    Object rem = m.invoke(network, stack.copy(), stack.getCount(), action);
                                    if (rem instanceof ItemStack remStack) {
                                        return remStack;
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            return stack;
        }

        private void scanRefinedStorage(Map<String, Integer> counts, @Nullable Map<String, ItemStack> samples) {
            try {
                Object network = invokeNoArg(host, "getNetwork");
                if (network == null) {
                    Object node = invokeNoArg(host, "getNode");
                    network = invokeNoArg(node, "getNetwork");
                }
                Object cache = invokeNoArg(network, "getItemStorageCache");
                Object list = invokeNoArg(cache, "getList");
                Object entries = invokeNoArg(list, "getStacks");
                if (entries instanceof Collection<?> col) {
                    for (Object entry : col) {
                        Object stackObj = invokeNoArg(entry, "getStack");
                        if (stackObj instanceof ItemStack stack && !stack.isEmpty()) {
                            recordStack(stack, stack.getCount(), counts, samples);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        private void scanAe2(Map<String, Integer> counts, @Nullable Map<String, ItemStack> samples) {
            try {
                Object gridNode = invokeNoArg(host, "getGridNode");
                Object grid = invokeNoArg(gridNode, "getGrid");
                Object storage = invokeNoArg(grid, "getStorageService");
                Object cached = invokeNoArg(storage, "getCachedInventory");
                if (cached instanceof Iterable<?> iterable) {
                    for (Object entry : iterable) {
                        Object key = invokeNoArg(entry, "getKey");
                        Object val = invokeNoArg(entry, "getLongValue");
                        if (key != null && val instanceof Number n && n.longValue() > 0) {
                            Object itemObj = invokeNoArg(key, "getItem");
                            if (itemObj instanceof Item item) {
                                int amt = (int) Math.min(Integer.MAX_VALUE, n.longValue());
                                recordStack(new ItemStack(item), amt, counts, samples);
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        private void scanToms(Map<String, Integer> counts, @Nullable Map<String, ItemStack> samples) {
            try {
                Object stored = invokeNoArg(host, "getStoredItems");
                if (stored instanceof Map<?, ?> map) {
                    for (Map.Entry<?, ?> e : map.entrySet()) {
                        if (e.getKey() != null && e.getValue() instanceof Number n && n.longValue() > 0) {
                            Object stackObj = invokeNoArg(e.getKey(), "getStack");
                            if (stackObj instanceof ItemStack stack && !stack.isEmpty()) {
                                int amt = (int) Math.min(Integer.MAX_VALUE, n.longValue());
                                recordStack(stack, amt, counts, samples);
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        private static void recordStack(ItemStack stack, int count, Map<String, Integer> counts,
                                        @Nullable Map<String, ItemStack> samples) {
            String key = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            counts.merge(key, count, (a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
            if (samples != null) {
                samples.putIfAbsent(key, stack.copyWithCount(1));
            }
        }

        private static @Nullable Object invokeNoArg(@Nullable Object target, String methodName) {
            if (target == null) {
                return null;
            }
            try {
                Method m = target.getClass().getMethod(methodName);
                return m.invoke(target);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static @Nullable Object resolveActionEnum(Class<?> enumType, boolean simulate) {
            if (!enumType.isEnum()) {
                return null;
            }
            String want = simulate ? "SIMULATE" : "PERFORM";
            for (Object c : enumType.getEnumConstants()) {
                if (c.toString().equalsIgnoreCase(want)) {
                    return c;
                }
            }
            return null;
        }
    }
}
