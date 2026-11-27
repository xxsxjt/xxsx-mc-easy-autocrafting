package com.xxsx.easyautocrafting.init;

import com.xxsx.easyautocrafting.XxsxEasyAutocrafting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModCreativeTab {
    public static final DeferredRegister<CreativeModeTab> TABS =
        DeferredRegister.create(Registries.CREATIVE_MODE_TAB, XxsxEasyAutocrafting.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN_TAB = TABS.register("main", () ->
        CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.xxsx_easy_autocrafting"))
            .icon(() -> new ItemStack(ModItems.AUTOCRAFTING_UPGRADE.get()))
            .displayItems((params, output) -> {
                output.accept(ModItems.AUTOCRAFTING_UPGRADE.get());
                output.accept(ModBlocks.AUTOCRAFTING_TERMINAL.get());
                output.accept(ModBlocks.NETWORK_CABLE.get());
                output.accept(ModBlocks.CONTAINER_CONNECTOR.get());
            })
            .build());

    public static void register(IEventBus modBus) {
        TABS.register(modBus);
    }

    private ModCreativeTab() {
    }
}
