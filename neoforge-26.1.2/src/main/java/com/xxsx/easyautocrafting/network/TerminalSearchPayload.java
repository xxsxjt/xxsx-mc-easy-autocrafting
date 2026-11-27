package com.xxsx.easyautocrafting.network;

import com.xxsx.easyautocrafting.XxsxEasyAutocrafting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record TerminalSearchPayload(int containerId, String query) implements CustomPacketPayload {
    public static final Type<TerminalSearchPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(XxsxEasyAutocrafting.MOD_ID, "terminal_search"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TerminalSearchPayload> CODEC =
        StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TerminalSearchPayload::containerId,
            ByteBufCodecs.stringUtf8(64), TerminalSearchPayload::query,
            TerminalSearchPayload::new
        );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
