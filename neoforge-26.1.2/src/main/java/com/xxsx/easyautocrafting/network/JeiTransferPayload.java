package com.xxsx.easyautocrafting.network;

import com.xxsx.easyautocrafting.XxsxEasyAutocrafting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record JeiTransferPayload(int containerId, String recipeId, boolean maxTransfer) implements CustomPacketPayload {
    public static final Type<JeiTransferPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(XxsxEasyAutocrafting.MOD_ID, "jei_transfer"));

    public static final StreamCodec<RegistryFriendlyByteBuf, JeiTransferPayload> CODEC =
        StreamCodec.composite(
            ByteBufCodecs.VAR_INT, JeiTransferPayload::containerId,
            ByteBufCodecs.stringUtf8(128), JeiTransferPayload::recipeId,
            ByteBufCodecs.BOOL, JeiTransferPayload::maxTransfer,
            JeiTransferPayload::new
        );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
