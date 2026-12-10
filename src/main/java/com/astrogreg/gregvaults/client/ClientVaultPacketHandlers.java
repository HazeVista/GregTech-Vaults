package com.astrogreg.gregvaults.client;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import com.astrogreg.gregvaults.common.data.screen.AbstractVaultMenu;
import com.astrogreg.gregvaults.common.data.screen.AbstractVaultScreen;
import com.astrogreg.gregvaults.network.SPacketVaultCatalog;
import com.astrogreg.gregvaults.network.SPacketVaultInventory;

@OnlyIn(Dist.CLIENT)
public final class ClientVaultPacketHandlers {

    private static int inventoryContainerId = -1;
    private static int inventoryEpoch = -1;

    private ClientVaultPacketHandlers() {}

    public static void handleCatalog(SPacketVaultCatalog packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;
        if (!(minecraft.player.containerMenu instanceof AbstractVaultMenu menu)) return;
        if (menu.containerId != packet.containerId()) return;
        menu.applyCatalogPage(packet.scrollRow(), packet.totalEntries(), packet.entries());
        if (minecraft.screen instanceof AbstractVaultScreen<?> screen && screen.getMenu() == menu) {
            screen.syncScrollFromServer(packet.scrollRow());
        }
    }

    public static void handleInventory(SPacketVaultInventory packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;
        if (!(minecraft.player.containerMenu instanceof AbstractVaultMenu menu)) return;
        if (menu.containerId != packet.containerId()) return;

        if (packet.reset()) {
            if (packet.containerId() == inventoryContainerId && packet.epoch() < inventoryEpoch) return;
            inventoryContainerId = packet.containerId();
            inventoryEpoch = packet.epoch();
        } else if (packet.containerId() != inventoryContainerId || packet.epoch() != inventoryEpoch) {
            return;
        }
        ClientVaultInventory.apply(packet.containerId(), packet.reset(), packet.entries());
    }
}
