package com.xxsx.easyautocrafting.network;

import com.xxsx.easyautocrafting.menu.AutocraftingTerminalMenu;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class ModNetwork {
    private static volatile Consumer<TerminalSyncPayload> clientSyncHandler = p -> {};

    public static void setClientSyncHandler(Consumer<TerminalSyncPayload> handler) {
        clientSyncHandler = handler != null ? handler : p -> {};
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("2")
            .playToServer(TerminalSearchPayload.TYPE, TerminalSearchPayload.CODEC, ModNetwork::handleSearch)
            .playToServer(TerminalActionPayload.TYPE, TerminalActionPayload.CODEC, ModNetwork::handleAction)
            .playToServer(JeiTransferPayload.TYPE, JeiTransferPayload.CODEC, ModNetwork::handleJeiTransfer)
            .playToClient(TerminalSyncPayload.TYPE, TerminalSyncPayload.CODEC, ModNetwork::handleSync);
    }

    public static void sendSync(ServerPlayer player, TerminalSyncPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    private static void handleSearch(TerminalSearchPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp
                && sp.containerMenu instanceof AutocraftingTerminalMenu menu
                && menu.containerId == payload.containerId()
                && menu.stillValid(sp)) {
                menu.setSearchQuery(payload.query());
            }
        });
    }

    private static void handleAction(TerminalActionPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp
                && sp.containerMenu instanceof AutocraftingTerminalMenu menu
                && menu.containerId == payload.containerId()
                && menu.stillValid(sp)) {
                menu.handleClientAction(sp, payload);
            }
        });
    }

    private static void handleJeiTransfer(JeiTransferPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp
                && sp.containerMenu instanceof AutocraftingTerminalMenu menu
                && menu.containerId == payload.containerId()
                && menu.stillValid(sp)) {
                menu.handleJeiRecipeTransfer(sp, payload.recipeId(), payload.outputItemId(), payload.maxTransfer());
            }
        });
    }

    private static void handleSync(TerminalSyncPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> clientSyncHandler.accept(payload));
    }

    private ModNetwork() {
    }
}
