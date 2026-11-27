package com.xxsx.easyautocrafting;

import com.xxsx.easyautocrafting.init.ModBlockEntities;
import com.xxsx.easyautocrafting.init.ModBlocks;
import com.xxsx.easyautocrafting.init.ModCreativeTab;
import com.xxsx.easyautocrafting.init.ModItems;
import com.xxsx.easyautocrafting.init.ModMenus;
import com.xxsx.easyautocrafting.network.ModNetwork;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(XxsxEasyAutocrafting.MOD_ID)
public final class XxsxEasyAutocrafting {
    public static final String MOD_ID = "xxsx_easy_autocrafting";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public XxsxEasyAutocrafting(IEventBus modBus) {
        ModBlocks.register(modBus);
        ModItems.register(modBus);
        ModBlockEntities.register(modBus);
        ModMenus.register(modBus);
        ModCreativeTab.register(modBus);
        modBus.addListener(ModNetwork::registerPayloads);
    }
}
