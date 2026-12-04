package com.astrogreg.gregvaults.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import com.astrogreg.gregvaults.screen.AbstractVaultMenu;

import java.util.function.Supplier;

public record CPacketVaultCatalogClick(int entryIndex, int button, boolean shiftDown) {

    public static void encode(CPacketVaultCatalogClick packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.entryIndex);
        buf.writeByte(packet.button);
        buf.writeBoolean(packet.shiftDown);
    }

    public static CPacketVaultCatalogClick decode(FriendlyByteBuf buf) {
        int entryIndex = buf.readVarInt();
        int button = buf.readUnsignedByte();
        if (button > 1) throw new IllegalArgumentException("Invalid catalog mouse button: " + button);
        return new CPacketVaultCatalogClick(entryIndex, button, buf.readBoolean());
    }

    public static void handle(CPacketVaultCatalogClick packet, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> {
            ServerPlayer player = context.get().getSender();
            if (player == null || player.isSpectator()) return;
            if (!(player.containerMenu instanceof AbstractVaultMenu menu) || !menu.stillValid(player)) return;
            menu.handleCatalogClick(player, packet.entryIndex, packet.button, packet.shiftDown);
        });
        context.get().setPacketHandled(true);
    }
}
