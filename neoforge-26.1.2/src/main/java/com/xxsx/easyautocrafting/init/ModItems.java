package com.xxsx.easyautocrafting.init;

import com.xxsx.easyautocrafting.XxsxEasyAutocrafting;
import com.xxsx.easyautocrafting.item.AutocraftingUpgradeItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS =
        DeferredRegister.createItems(XxsxEasyAutocrafting.MOD_ID);

    public static final DeferredItem<AutocraftingUpgradeItem> AUTOCRAFTING_UPGRADE =
        ITEMS.register("autocrafting_upgrade", id -> new AutocraftingUpgradeItem(
            itemProperties(id).stacksTo(1)));

    public static Item.Properties itemProperties(Identifier id) {
        return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id));
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }

    private ModItems() {
    }
}
