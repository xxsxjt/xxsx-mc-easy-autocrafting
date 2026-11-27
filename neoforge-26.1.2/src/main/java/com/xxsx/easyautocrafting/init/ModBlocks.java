package com.xxsx.easyautocrafting.init;

import com.xxsx.easyautocrafting.XxsxEasyAutocrafting;
import com.xxsx.easyautocrafting.block.AutocraftingTerminalBlock;
import com.xxsx.easyautocrafting.block.ContainerConnectorBlock;
import com.xxsx.easyautocrafting.block.NetworkCableBlock;
import java.util.function.Function;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS =
        DeferredRegister.createBlocks(XxsxEasyAutocrafting.MOD_ID);

    public static final DeferredBlock<Block> AUTOCRAFTING_TERMINAL = registerBlock("autocrafting_terminal",
        id -> new AutocraftingTerminalBlock(blockProperties(id)
            .strength(3.0f, 6.0f)
            .sound(SoundType.METAL)
            .requiresCorrectToolForDrops()));

    public static final DeferredBlock<Block> NETWORK_CABLE = registerBlock("network_cable",
        id -> new NetworkCableBlock(blockProperties(id)
            .strength(1.2f, 3.0f)
            .sound(SoundType.METAL)
            .noOcclusion()));

    public static final DeferredBlock<Block> CONTAINER_CONNECTOR = registerBlock("container_connector",
        id -> new ContainerConnectorBlock(blockProperties(id)
            .strength(2.0f, 4.0f)
            .sound(SoundType.METAL)
            .requiresCorrectToolForDrops()));

    private static <T extends Block> DeferredBlock<T> registerBlock(String name, Function<Identifier, T> factory) {
        DeferredBlock<T> block = BLOCKS.register(name, factory);
        ModItems.ITEMS.register(name, id -> new BlockItem(block.get(),
            ModItems.itemProperties(id).useBlockDescriptionPrefix()));
        return block;
    }

    private static BlockBehaviour.Properties blockProperties(Identifier id) {
        return BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, id));
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }

    private ModBlocks() {
    }
}
