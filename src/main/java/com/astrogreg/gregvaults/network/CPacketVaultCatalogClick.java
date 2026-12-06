package com.astrogreg.gregvaults.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import com.astrogreg.gregvaults.common.data.screen.AbstractVaultMenu;

import java.util.function.Supplier;

public record CPacketVaultCatalogClick(ItemStack clicked, int button, boolean shiftDown) {

    public CPacketVaultCatalogClick {
        clicked = clicked.isEmpty() ? ItemStack.EMPTY : clicked.copyWithCount(1);
    }

    public static void encode(CPacketVaultCatalogClick packet, FriendlyByteBuf buf) {
        buf.writeItem(packet.clicked);
        buf.writeByte(packet.button);
        buf.writeBoolean(packet.shiftDown);
    }

    public static CPacketVaultCatalogClick decode(FriendlyByteBuf buf) {
        ItemStack clicked = buf.readItem();
        int button = buf.readUnsignedByte();
        if (button > 1) throw new IllegalArgumentException("Invalid catalog mouse button: " + button);
        return new CPacketVaultCatalogClick(clicked, button, buf.readBoolean());
    }

    public static void handle(CPacketVaultCatalogClick packet, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> {
            ServerPlayer player = context.get().getSender();
            if (player == null || player.isSpectator()) return;
            if (!(player.containerMenu instanceof AbstractVaultMenu menu) || !menu.stillValid(player)) return;
            menu.handleCatalogClick(player, packet.clicked, packet.button, packet.shiftDown);
        });
        context.get().setPacketHandled(true);
    }
}
