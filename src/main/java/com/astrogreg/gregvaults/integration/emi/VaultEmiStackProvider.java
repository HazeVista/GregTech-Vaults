package com.astrogreg.gregvaults.integration.emi;

import net.minecraft.client.gui.screens.Screen;

import com.astrogreg.gregvaults.common.data.screen.AbstractVaultScreen;
import com.astrogreg.gregvaults.common.data.screen.VaultCatalogEntry;
import dev.emi.emi.api.EmiStackProvider;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.EmiStackInteraction;

@SuppressWarnings("all")
public class VaultEmiStackProvider implements EmiStackProvider<Screen> {

    @Override
    public EmiStackInteraction getStackAt(Screen screen, int x, int y) {
        if (!(screen instanceof AbstractVaultScreen<?> vaultScreen)) return EmiStackInteraction.EMPTY;
        if (vaultScreen.isSearchFocused()) return EmiStackInteraction.EMPTY;

        VaultCatalogEntry entry = vaultScreen.getCatalogEntryAt(x, y);
        if (entry == null || entry.stack().isEmpty()) return EmiStackInteraction.EMPTY;
        return new EmiStackInteraction(EmiStack.of(entry.stack(), 1), null, false);
    }
}