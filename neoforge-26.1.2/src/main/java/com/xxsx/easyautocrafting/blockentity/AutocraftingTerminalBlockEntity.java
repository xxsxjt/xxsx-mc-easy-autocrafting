package com.xxsx.easyautocrafting.blockentity;

import com.xxsx.easyautocrafting.init.ModBlockEntities;
import com.xxsx.easyautocrafting.item.BoundTarget;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public final class AutocraftingTerminalBlockEntity extends BlockEntity {
    public static final int CRAFTING_GRID_SIZE = 9;

    private final NonNullList<ItemStack> craftingGrid = NonNullList.withSize(CRAFTING_GRID_SIZE, ItemStack.EMPTY);
    private @Nullable BoundTarget boundTarget;

    public AutocraftingTerminalBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AUTOCRAFTING_TERMINAL.get(), pos, state);
    }

    public NonNullList<ItemStack> getCraftingGrid() {
        return craftingGrid;
    }

    public Optional<BoundTarget> getBoundTarget() {
        return Optional.ofNullable(boundTarget);
    }

    public void setBoundTarget(@Nullable BoundTarget target) {
        this.boundTarget = target;
        setChanged();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level != null && !level.isClientSide()) {
            Containers.dropContents(level, pos, craftingGrid);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        craftingGrid.clear();
        ContainerHelper.loadAllItems(input, craftingGrid);
        boundTarget = BoundTarget.readFromValue(input).orElse(null);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, craftingGrid);
        BoundTarget.writeToValue(output, boundTarget);
    }
}
