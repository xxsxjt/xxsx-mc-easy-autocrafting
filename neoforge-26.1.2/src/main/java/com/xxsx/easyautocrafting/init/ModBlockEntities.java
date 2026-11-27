package com.xxsx.easyautocrafting.init;

import com.xxsx.easyautocrafting.XxsxEasyAutocrafting;
import com.xxsx.easyautocrafting.blockentity.AutocraftingTerminalBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, XxsxEasyAutocrafting.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AutocraftingTerminalBlockEntity>> AUTOCRAFTING_TERMINAL =
        BLOCK_ENTITIES.register("autocrafting_terminal", () -> new BlockEntityType<>(
            AutocraftingTerminalBlockEntity::new,
            ModBlocks.AUTOCRAFTING_TERMINAL.get()));

    public static void register(IEventBus modBus) {
        BLOCK_ENTITIES.register(modBus);
    }

    private ModBlockEntities() {
    }
}
