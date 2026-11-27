package com.xxsx.easyautocrafting.item;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public record BoundTarget(String dimension, BlockPos pos, String hostName) {
    private static final String KEY_DIM = "BoundDim";
    private static final String KEY_POS = "BoundPos";
    private static final String KEY_NAME = "BoundName";

    public static void writeToStack(ItemStack stack, BoundTarget target) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putString(KEY_DIM, target.dimension());
        tag.putLong(KEY_POS, target.pos().asLong());
        tag.putString(KEY_NAME, target.hostName());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static void clearFromStack(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.remove(KEY_DIM);
        tag.remove(KEY_POS);
        tag.remove(KEY_NAME);
        if (tag.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    public static Optional<BoundTarget> readFromStack(ItemStack stack) {
        CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        if (!data.contains(KEY_POS)) {
            return Optional.empty();
        }
        CompoundTag tag = data.copyTag();
        String dim = tag.getStringOr(KEY_DIM, "");
        if (dim.isEmpty()) {
            return Optional.empty();
        }
        BlockPos pos = BlockPos.of(tag.getLongOr(KEY_POS, 0L));
        String name = tag.getStringOr(KEY_NAME, "");
        return Optional.of(new BoundTarget(dim, pos, name));
    }

    public static void writeToValue(ValueOutput output, BoundTarget target) {
        if (target == null) {
            return;
        }
        output.putString(KEY_DIM, target.dimension());
        output.putLong(KEY_POS, target.pos().asLong());
        output.putString(KEY_NAME, target.hostName());
    }

    public static Optional<BoundTarget> readFromValue(ValueInput input) {
        String dim = input.getStringOr(KEY_DIM, "");
        if (dim.isEmpty()) {
            return Optional.empty();
        }
        long posLong = input.getLongOr(KEY_POS, Long.MIN_VALUE);
        if (posLong == Long.MIN_VALUE) {
            return Optional.empty();
        }
        String name = input.getStringOr(KEY_NAME, "");
        return Optional.of(new BoundTarget(dim, BlockPos.of(posLong), name));
    }
}
