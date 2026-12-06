package com.astrogreg.gregvaults.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import com.astrogreg.gregvaults.common.data.screen.AbstractVaultMenu;
import com.astrogreg.gregvaults.common.data.screen.VaultSortMode;

import java.util.function.Supplier;

public class CPacketVaultAction {

    public enum Type {
        SCROLL,
        SEARCH,
        SORT,
        FREEZE
    }

    private final Type type;

    private final int scrollRow;
    private final String query;
    private final VaultSortMode sortMode;
    // Doubles as the "frozen" flag for FREEZE packets.
    private final boolean sortReversed;

    private CPacketVaultAction(Type type, int scrollRow, String query,
                               VaultSortMode sortMode, boolean sortReversed) {
        this.type = type;
        this.scrollRow = scrollRow;
        this.query = query;
        this.sortMode = sortMode;
        this.sortReversed = sortReversed;
    }

    public static CPacketVaultAction scroll(int row) {
        return new CPacketVaultAction(Type.SCROLL, row, "", VaultSortMode.NAME, false);
    }

    public static CPacketVaultAction search(String query) {
        return new CPacketVaultAction(Type.SEARCH, 0, query == null ? "" : query, VaultSortMode.NAME, false);
    }

    public static CPacketVaultAction sort(VaultSortMode mode, boolean reversed) {
        return new CPacketVaultAction(Type.SORT, 0, "", mode, reversed);
    }

    public static CPacketVaultAction freeze(boolean frozen) {
        return new CPacketVaultAction(Type.FREEZE, 0, "", VaultSortMode.NAME, frozen);
    }

    public static void encode(CPacketVaultAction packet, FriendlyByteBuf buf) {
        buf.writeEnum(packet.type);
        switch (packet.type) {
            case SCROLL -> buf.writeVarInt(packet.scrollRow);
            case SEARCH -> buf.writeUtf(packet.query, 64);
            case SORT -> {
                buf.writeEnum(packet.sortMode);
                buf.writeBoolean(packet.sortReversed);
            }
            case FREEZE -> buf.writeBoolean(packet.sortReversed);
        }
    }

    public static CPacketVaultAction decode(FriendlyByteBuf buf) {
        Type type = buf.readEnum(Type.class);
        return switch (type) {
            case SCROLL -> scroll(buf.readVarInt());
            case SEARCH -> search(buf.readUtf(64));
            case SORT -> sort(buf.readEnum(VaultSortMode.class), buf.readBoolean());
            case FREEZE -> freeze(buf.readBoolean());
        };
    }

    public static void handle(CPacketVaultAction packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null || player.isSpectator()) return;
            if (!(player.containerMenu instanceof AbstractVaultMenu menu) || !menu.stillValid(player)) return;

            switch (packet.type) {
                case SCROLL -> menu.setScrollRow(packet.scrollRow, player);
                case SEARCH -> menu.setSearch(packet.query, player);
                case SORT -> menu.setSort(packet.sortMode, packet.sortReversed, player);
                case FREEZE -> menu.setCatalogFrozen(packet.sortReversed, player);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
