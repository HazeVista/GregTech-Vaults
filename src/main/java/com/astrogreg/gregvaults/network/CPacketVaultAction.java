package com.astrogreg.gregvaults.network;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.network.NetworkEvent;

import com.astrogreg.gregvaults.common.data.screen.AbstractVaultMenu;
import com.astrogreg.gregvaults.common.data.screen.VaultSortMode;

import java.util.function.Supplier;

public class CPacketVaultAction {

    public enum Type {
        SCROLL,
        SEARCH,
        SORT,
        FREEZE,
        FAVORITE
    }

    private final Type type;

    private final int scrollRow;
    private final String query;
    private final VaultSortMode sortMode;
    private final boolean sortReversed;
    private final Item item;

    private CPacketVaultAction(Type type, int scrollRow, String query,
                               VaultSortMode sortMode, boolean sortReversed, Item item) {
        this.type = type;
        this.scrollRow = scrollRow;
        this.query = query;
        this.sortMode = sortMode;
        this.sortReversed = sortReversed;
        this.item = item;
    }

    public static CPacketVaultAction scroll(int row) {
        return new CPacketVaultAction(Type.SCROLL, row, "", VaultSortMode.NAME, false, Items.AIR);
    }

    public static CPacketVaultAction search(String query) {
        return new CPacketVaultAction(Type.SEARCH, 0, query == null ? "" : query, VaultSortMode.NAME, false,
                Items.AIR);
    }

    public static CPacketVaultAction sort(VaultSortMode mode, boolean reversed) {
        return new CPacketVaultAction(Type.SORT, 0, "", mode, reversed, Items.AIR);
    }

    public static CPacketVaultAction freeze(boolean frozen) {
        return new CPacketVaultAction(Type.FREEZE, 0, "", VaultSortMode.NAME, frozen, Items.AIR);
    }

    public static CPacketVaultAction favorite(Item item) {
        return new CPacketVaultAction(Type.FAVORITE, 0, "", VaultSortMode.NAME, false,
                item == null ? Items.AIR : item);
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
            case FAVORITE -> buf.writeId(BuiltInRegistries.ITEM, packet.item);
        }
    }

    public static CPacketVaultAction decode(FriendlyByteBuf buf) {
        Type type = buf.readEnum(Type.class);
        return switch (type) {
            case SCROLL -> scroll(buf.readVarInt());
            case SEARCH -> search(buf.readUtf(64));
            case SORT -> sort(buf.readEnum(VaultSortMode.class), buf.readBoolean());
            case FREEZE -> freeze(buf.readBoolean());
            case FAVORITE -> favorite(buf.readById(BuiltInRegistries.ITEM));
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
                case FAVORITE -> menu.toggleFavorite(packet.item, player);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
