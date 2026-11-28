package com.xxsx.easyautocrafting.network;

import com.xxsx.easyautocrafting.XxsxEasyAutocrafting;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record TerminalSyncPayload(
    int containerId,
    int scrollRow,
    int totalRows,
    int stationMask,
    int storageNodeCount,
    String hostLabel,
    boolean directCraftMode,
    List<VisibleEntry> entries,
    Map<String, Integer> storedCounts
) implements CustomPacketPayload {
    public record VisibleEntry(String itemId, int storedCount, boolean craftable) {
    }

    public static final Type<TerminalSyncPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(XxsxEasyAutocrafting.MOD_ID, "terminal_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TerminalSyncPayload> CODEC =
        StreamCodec.of(TerminalSyncPayload::encode, TerminalSyncPayload::decode);

    private static void encode(RegistryFriendlyByteBuf buf, TerminalSyncPayload payload) {
        buf.writeVarInt(payload.containerId);
        buf.writeVarInt(payload.scrollRow);
        buf.writeVarInt(payload.totalRows);
        buf.writeVarInt(payload.stationMask);
        buf.writeVarInt(payload.storageNodeCount);
        buf.writeUtf(payload.hostLabel, 64);
        buf.writeBoolean(payload.directCraftMode);

        buf.writeVarInt(payload.entries.size());
        for (VisibleEntry e : payload.entries) {
            buf.writeUtf(e.itemId(), 128);
            buf.writeVarInt(e.storedCount());
            buf.writeBoolean(e.craftable());
        }

        int maxStockEntries = Math.min(2048, payload.storedCounts.size());
        buf.writeVarInt(maxStockEntries);
        int written = 0;
        for (Map.Entry<String, Integer> e : payload.storedCounts.entrySet()) {
            if (written++ >= maxStockEntries) {
                break;
            }
            buf.writeUtf(e.getKey(), 128);
            buf.writeVarInt(e.getValue());
        }
    }

    private static TerminalSyncPayload decode(RegistryFriendlyByteBuf buf) {
        int cid = buf.readVarInt();
        int scrollRow = buf.readVarInt();
        int totalRows = buf.readVarInt();
        int stationMask = buf.readVarInt();
        int storageCount = buf.readVarInt();
        String host = buf.readUtf(64);
        boolean directMode = buf.readBoolean();

        int len = Math.min(27, Math.max(0, buf.readVarInt()));
        List<VisibleEntry> entries = new ArrayList<>(len);
        for (int i = 0; i < len; i++) {
            entries.add(new VisibleEntry(buf.readUtf(128), buf.readVarInt(), buf.readBoolean()));
        }

        int stockLen = Math.min(2048, Math.max(0, buf.readVarInt()));
        Map<String, Integer> stock = new LinkedHashMap<>(stockLen);
        for (int i = 0; i < stockLen; i++) {
            stock.put(buf.readUtf(128), buf.readVarInt());
        }
        return new TerminalSyncPayload(cid, scrollRow, totalRows, stationMask, storageCount, host,
            directMode, List.copyOf(entries), Map.copyOf(stock));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
