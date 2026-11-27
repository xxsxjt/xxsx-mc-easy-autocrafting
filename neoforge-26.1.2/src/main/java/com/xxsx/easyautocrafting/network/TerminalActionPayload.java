package com.xxsx.easyautocrafting.network;

import com.xxsx.easyautocrafting.XxsxEasyAutocrafting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Client -> Server actions in the Autocrafting Terminal:
 * ACTION_CLICK_ENTRY: button 0 = pull stack (or craft 1 if stored==0), button 1 = pull 1 (or craft 1),
 *                     shift+left = batch craft up to 64 (when stored==0 or craftable), shift+right = craft 1.
 * ACTION_SCROLL:      scrollOffset delta (+1 / -1).
 * ACTION_CLEAR_GRID:  move 3x3 crafting grid items back to storage/player.
 */
public record TerminalActionPayload(int containerId, int actionType, String itemId, int button, boolean shiftDown)
    implements CustomPacketPayload {
    public static final int ACTION_CLICK_ENTRY = 1;
    public static final int ACTION_SCROLL = 2;
    public static final int ACTION_CLEAR_GRID = 3;

    public static final Type<TerminalActionPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(XxsxEasyAutocrafting.MOD_ID, "terminal_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TerminalActionPayload> CODEC =
        StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TerminalActionPayload::containerId,
            ByteBufCodecs.VAR_INT, TerminalActionPayload::actionType,
            ByteBufCodecs.stringUtf8(128), TerminalActionPayload::itemId,
            ByteBufCodecs.VAR_INT, TerminalActionPayload::button,
            ByteBufCodecs.BOOL, TerminalActionPayload::shiftDown,
            TerminalActionPayload::new
        );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
