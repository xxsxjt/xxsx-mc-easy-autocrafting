package com.xxsx.easyautocrafting.client;

import com.xxsx.easyautocrafting.XxsxEasyAutocrafting;
import com.xxsx.easyautocrafting.client.screen.AutocraftingTerminalScreen;
import com.xxsx.easyautocrafting.init.ModMenus;
import com.xxsx.easyautocrafting.menu.AutocraftingTerminalMenu;
import com.xxsx.easyautocrafting.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = XxsxEasyAutocrafting.MOD_ID, value = Dist.CLIENT)
public final class ModClientEvents {
    @SubscribeEvent
    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.AUTOCRAFTING_TERMINAL.get(), AutocraftingTerminalScreen::new);
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        ModNetwork.setClientSyncHandler(payload -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.player.containerMenu instanceof AutocraftingTerminalMenu menu) {
                menu.applyClientSync(payload);
            }
        });
    }

    private ModClientEvents() {
    }
}
