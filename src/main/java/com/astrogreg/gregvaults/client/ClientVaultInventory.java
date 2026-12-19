package com.astrogreg.gregvaults.client;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import com.astrogreg.gregvaults.common.data.screen.AbstractVaultMenu;
import com.astrogreg.gregvaults.common.data.screen.VaultScreenState;
import com.astrogreg.gregvaults.common.data.storage.VaultStorage;
import com.astrogreg.gregvaults.network.CPacketVaultEmiSync;
import com.astrogreg.gregvaults.network.SPacketVaultInventory;
import com.astrogreg.gregvaults.network.VaultNetwork;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@OnlyIn(Dist.CLIENT)
public final class ClientVaultInventory {

    private static final Map<VaultStorage.StackKey, Long> COUNTS = new HashMap<>();
    private static AbstractVaultMenu subscribedMenu;
    private static boolean synced;
    private static int version;

    private ClientVaultInventory() {}

    public static void ensureSubscribed(AbstractVaultMenu menu) {
        if (subscribedMenu == menu) return;
        subscribedMenu = menu;
        synced = false;
        COUNTS.clear();
        version++;
        VaultNetwork.CHANNEL.sendToServer(new CPacketVaultEmiSync(menu.containerId, true));
    }

    public static boolean isEmiSyncEnabled() {
        return VaultScreenState.get().emiSync;
    }

    public static void setEmiSyncEnabled(boolean enabled) {
        VaultScreenState.setEmiSync(enabled);
    }

    public static void apply(int containerId, boolean reset, List<SPacketVaultInventory.Entry> entries) {
        if (subscribedMenu == null || subscribedMenu.containerId != containerId) return;
        if (reset) COUNTS.clear();
        for (SPacketVaultInventory.Entry entry : entries) {
            if (entry.count() <= 0) COUNTS.remove(entry.key());
            else COUNTS.put(entry.key(), entry.count());
        }
        synced = true;
        version++;
    }

    public static boolean isSynced(AbstractVaultMenu menu) {
        return synced && subscribedMenu == menu;
    }

    public static int version() {
        return version;
    }

    public static Map<VaultStorage.StackKey, Long> counts() {
        return COUNTS;
    }
}
