package com.xxsx.easyautocrafting.storage;

import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Unified storage abstraction bridging vanilla containers, NeoForge Capabilities.Item.BLOCK
 * (Void Vault, AE2 Interface/Storage, RS External/Grid, Sophisticated/Functional Storage, Tom's Storage)
 * and optional reflective storage-network APIs.
 */
public interface StorageBridge {
    Map<String, Integer> snapshotItemCounts();

    Map<String, ItemStack> snapshotSampleStacks();

    ItemStack extractItem(Item item, int maxCount, boolean simulate);

    ItemStack insertItem(ItemStack stack, boolean simulate);
}
