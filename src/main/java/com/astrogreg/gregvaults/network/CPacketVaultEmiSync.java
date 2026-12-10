package com.astrogreg.gregvaults.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import com.astrogreg.gregvaults.common.data.screen.AbstractVaultMenu;

import java.util.function.Supplier;

public record CPacketVaultEmiSync(int containerId, boolean enabled) {

    public static void encode(CPacketVaultEmiSync msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.containerId);
        buf.writeBoolean(msg.enabled);
    }

    public static CPacketVaultEmiSync decode(FriendlyByteBuf buf) {
        return new CPacketVaultEmiSync(buf.readVarInt(), buf.readBoolean());
    }

    public static void handle(CPacketVaultEmiSync msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) return;
            if (player.containerMenu instanceof AbstractVaultMenu menu && menu.containerId == msg.containerId) {
                menu.setEmiSync(msg.enabled, player);
            }
        });
        context.setPacketHandled(true);
    }
}
