package com.xxsx.easyautocrafting.init;

import com.xxsx.easyautocrafting.XxsxEasyAutocrafting;
import com.xxsx.easyautocrafting.menu.AutocraftingTerminalMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
        DeferredRegister.create(Registries.MENU, XxsxEasyAutocrafting.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<AutocraftingTerminalMenu>> AUTOCRAFTING_TERMINAL =
        MENUS.register("autocrafting_terminal", () -> IMenuTypeExtension.create(AutocraftingTerminalMenu::new));

    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
    }

    private ModMenus() {
    }
}
